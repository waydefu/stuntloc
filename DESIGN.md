# 替身 (StuntLoc) — 設計文件

開源、免費的 Android 模擬定位測試工具。
Kotlin + Jetpack Compose，minSdk 31，target API 36，免 root。

### 為什麼 minSdk 31

三個東西同時需要 API 31：

- `isMock()` — API 31（前身 `isFromMockProvider()` 已 deprecated）
- `addTestProvider(String, ProviderProperties)` — API 31（不然要用 10 參數的舊 overload）
- `Modifier.blur()` — API 31（視覺風格需要，見 §6）

設 31 一次砍掉三個相容分支。Android 12 (2021) 起支援，對一支開發者工具來說覆蓋足夠。

## 命名由來

替身演員不隱藏自己是替身。片尾字幕一定會列名。

這支工具推送的每一筆位置都帶著 `isMock() == true`，而且我們把這件事做成畫面上最顯眼的狀態指示，不是藏在設定裡的小字。命名要承載這個設計決定。

---

## 1. 範圍

### 做

- 固定座標推送（手打 / 地圖選點）
- GPX 路線匯入與回放（含座標插值、可調速度）
- 搖桿式即時移動
- 可調 accuracy（測你的 app 怎麼處理爛訊號）
- **情境清單**：命名座標組，一鍵切換（這是跟商店那些 Fake GPS 的真正差別）
- 狀態自我驗證（推一筆讀回來，確認真的生效）

### 不做

- 隱藏 mock 標記 — 技術上非 root 做不到，而且會毀掉這工具唯一的測試價值
- 針對特定 app 的繞過
- 任何「出勤」「簽到」「打卡」方向的功能命名或文案

不做的第一項不是待辦事項，是設計。理由寫在 README 的警語裡。

---

## 2. 平台硬需求（已查證）

| 項目 | 結論 | 依據 |
|---|---|---|
| `ACCESS_MOCK_LOCATION` | **要宣告，但不靠它授權**。`signature` + `@hide`，宣告了也取不到；可是開發人員選項的「選取模擬位置應用程式」只列出有宣告它的 app，不宣告就只看得到「無」（2026-12-06 正式版實機發現；先前都用 `appops` 授權，沒走過這個清單） | AOSP `core/res/AndroidManifest.xml`、Settings `AppPicker` |
| 真正的閘門 | AppOps `OPSTR_MOCK_LOCATION` 必須 `MODE_ALLOWED`，由使用者在開發者選項授權 | `LocationManager` 文件 |
| `addTestProvider` | 用 API 31 的 `ProviderProperties` overload，不用 10 參數舊版 | `LocationManager` 文件 |
| `Location` 欄位 | 必須 `isComplete()`：provider + accuracy + `time` + `elapsedRealtimeNanos`。缺一個丟 `IllegalArgumentException` | `LocationManagerService.setTestProviderLocation` |
| FGS 類型 | `foregroundServiceType="location"` + `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_LOCATION` | Android 14 FGS types |
| FGS 順序 | **先拿 runtime `ACCESS_FINE_LOCATION`，再 `startForeground`**。順序錯 → SecurityException | Android 14 fgs-types-required |
| FGS 啟動時機 | `location` 是 while-in-use，必須從可見 activity 啟動。不要 BOOT_COMPLETED 自啟 | restrictions-bg-start |
| 執行時間上限 | `location` 類型**沒有** timeout（timeout 只針對 `dataSync` / `mediaProcessing`） | Android 15 behavior changes |
| 推送迴圈 | 用 service 內的 coroutine，**不要用 WorkManager/JobScheduler**（Android 16 配額限制） | Android 16 behavior-changes-all |
| mock flag | `MockLocationProvider` 會複製 Location 再強制 `setIsFromMockProvider(true)`，覆寫 app 傳入的值 | AOSP `MockLocationProvider.java` |

### 兩個坑

**坑 1：AppOps 被拒可能不丟 exception。**

AOSP 實作是 `if (!appOpsHelper.noteOp(OP_MOCK_LOCATION, identity)) return;` — 文件說丟 `SecurityException`，但原始碼在部分 mode 下看起來是靜默返回。

所以偵測「我有沒有被選為模擬位置 app」**不能只靠 try-catch**。必須主動驗證：

```
addTestProvider → setTestProviderEnabled → 推一筆已知座標
→ getLastKnownLocation(provider) 讀回來
→ 比對座標 + 確認 isMock()
→ 對不上就是沒被授權
```

這個 probe 是狀態機的核心，不是額外的健檢功能。

**坑 2：`Location.setMock(boolean)` 是公開 API，但沒用。**

它只影響你自己 process 裡的那個物件。system_server 遞送給其他 app 的位置是重新複製並強制標記的。這個 API 的存在會誤導人以為能關掉標記 — README 要點名這件事。

---

## 3. 檔案架構

分層原則：**純邏輯不碰 Android**。這樣 JUnit 只需要測純模組，平台邊緣交給手動驗證。

```
app/src/main/java/dev/stuntloc/
  MainActivity.kt              Compose host，單 Activity
  nav/
    StuntNav.kt                bottom nav，4 個 destination

  geo/                         ← 純 Kotlin，無 Android import
    LatLng.kt
    Haversine.kt               兩點距離（跟定位簽到專題共用）
    Interpolator.kt            兩點間依速度插值出下一個位置

  route/                       ← 純 Kotlin
    Gpx.kt                     data class: Route, TrackPoint
    GpxParser.kt               XmlPullParser，解析 <trkpt lat lon>（不開 DOCTYPE，見 §7）

  mock/                        ← 平台邊緣
    MockEngine.kt              addTestProvider / setTestProviderLocation 封裝
    MockProbe.kt               坑 1 的驗證邏輯
    MockService.kt             FGS + coroutine 推送迴圈
    MockState.kt               sealed interface（見下）

  data/
    SettingsStore.kt           DataStore：上次座標、速度、accuracy
    ScenarioStore.kt           DataStore：命名座標組

  map/
    MapPicker.kt               AndroidView wrapper（選型待定，見 §7）

  ui/
    HomeScreen.kt
    PickerScreen.kt
    RouteScreen.kt
    ScenarioScreen.kt
    SettingsScreen.kt          含「技術細節」常駐入口
    onboarding/
      WelcomeScreen.kt         白話警語，必須滑到底（§6.2）
      TechDetailSheet.kt       技術細節，要自己點（§6.3）
      PermissionScreen.kt      runtime 定位權限
      DevOptionsScreen.kt      引導去開發者選項 + probe 驗證
    components/
      StatusCard.kt            取景框四角 + 流光邊框
      FlagIndicator.kt         ← 綠燈，不是紅色警告（見 §5）
      IngredientLabel.kt       成分標示
      DigitRoll.kt             座標／計數器滾動
      ScanlineBackground.kt    網格 + 掃描線
    theme/
      Color.kt                 固定色盤，不吃 dynamic color
      Type.kt
      Motion.kt                動畫規格集中在這（綁狀態，見 §6.7）

app/src/test/java/dev/stuntloc/     ← JUnit，只測 geo/ 和 route/
  HaversineTest.kt
  InterpolatorTest.kt
  GpxParserTest.kt
```

### 為什麼這樣切

`geo/` 和 `route/` 完全不 import Android，所以能在 JVM 上跑 JUnit，不用模擬器。這兩個模組裝了這支 app 全部會算錯的東西（距離、插值、XML 解析），也就是全部值得測的東西。

`mock/` 是平台邊緣，測它需要真機 + 使用者授權 + 開發者選項，自動化測試的投報率很低。這層靠 probe 自我驗證，不寫單元測試。

這個切法同時也讓 `geo/Haversine.kt` 能直接複製到你的定位簽到專題去 — 兩邊算距離的邏輯必須一致，不然你測不出邊界行為。

---

## 4. 狀態機

```kotlin
sealed interface MockState {
    object Idle : MockState
    object NeedLocationPermission : MockState      // 沒 ACCESS_FINE_LOCATION
    object NeedDevOptionsSelection : MockState     // AppOps 沒給（probe 測出來的）
    data class Running(
        val current: LatLng,
        val source: Source,                        // Fixed / Route / Joystick / Scenario
        val accuracy: Float,
        val verified: Boolean                      // probe 讀回來對上了
    ) : MockState
    data class Failed(val reason: String) : MockState
}
```

`verified` 這個欄位是坑 1 的產物。`Running(verified = false)` 代表「我們在推，但讀不回來」— UI 要明確顯示這個中間態，不能假裝成功。

### 啟動序列

```
1. 檢查 ACCESS_FINE_LOCATION      → 沒有 → NeedLocationPermission
2. 檢查定位服務是否開啟            → 沒開 → 引導去設定
3. MockProbe.run()                → 失敗 → NeedDevOptionsSelection
4. startForeground(TYPE_LOCATION)  ← 必須在 1 之後
5. coroutine 迴圈，每 1s 推一筆
6. 每 10s 跑一次 probe，更新 verified
```

步驟 4 必須在 1 之後，否則 SecurityException。這個順序不是風格問題，是 Android 14 起的硬規定。

---

## 5. UI/UX

### 核心設計決定：flag 是綠燈，不是警告

畫面上永遠有一個 `isMock() = true` 的指示器。它是**綠色的**。

理由：這支工具正常運作時 flag 就該是 true。把它畫成紅色警告會傳達「這是個待修的缺陷」，而它不是 — 它是功能規格。使用者需要一眼確認「標記有在運作」，因為如果他在測自己系統的 anti-mock 路徑，flag 沒亮才是壞掉。

這個決定把整個 UX 的敘事從「我在偷偷做壞事，希望沒人發現」翻轉成「我在測試，標記正常」。

### 導航

單 Activity + bottom nav，4 個 tab。不用 drawer，不用嵌套導航。

```
╔═════════════════════════════════╗
║  替身  STUNTLOC            ⚙   ║
╠═════════════════════════════════╣
║                                 ║
║  ┌─                         ─┐  ║  ← 取景框四角刻度
║                                 ║     邊框跑流光（推送中）
║     25.033000                   ║  ← 等寬大字，digit roll
║     121.565400                  ║     長按複製
║                                 ║
║     固定座標          ±5.0 m    ║  ← 單位標籤，次要色
║     ├───────────────────────┤   ║  ← 細線 + 端點刻度
║                                 ║
║     ◉  標記正常                 ║  ← 呼吸光，青綠
║        isMock = true            ║  ← 小號等寬，給工程師
║                                 ║
║  └─                         ─┘  ║
║                                 ║
║      ┌───────────────────┐      ║
║      │    ■  停止推送    │      ║  ← 單一主要動作
║      └───────────────────┘      ║
║                                 ║
║   推送          1,247  次       ║  ← +1 時脈衝
║   執行          20:47  s        ║
║                                 ║
╠═════════════════════════════════╣
║   首頁   選點   路線   情境      ║
╚═════════════════════════════════╝
      ↑ 背景極淡網格 + 緩慢下移掃描線（推送中）
```

狀態燈的文字是**白話在上、技術在下**：主行寫「標記正常」，下面一行小號等寬寫 `isMock = true`。
白話版給所有人，一行 token 給工程師，不需要切換開關。

### 四個畫面

**首頁** — 狀態卡 + 一個大開關。資訊密度刻意壓低，因為這個畫面的工作是「讓你一眼知道現在有沒有在騙、騙到哪裡、標記有沒有亮」。

**選點** — 地圖 + 固定在中心的十字準心 + 底部座標輸入框（可手打、可貼上、可從剪貼簿偵測）。「設為目前位置」一個按鈕。準心設計比「點地圖放 pin」好，因為手指不會遮住目標。

**路線** — GPX 匯入、速度滑桿（1–200 km/h）、進度條、loop 開關、暫停/繼續。進度條可拖曳跳到路線任一點。

**情境** — 一組命名座標，一鍵套用。這個畫面是給開發者的，預設帶四個範例：

| 名稱 | 用途 |
|---|---|
| 目標中心 | geofence 正中心，應該通過 |
| 邊界內 1m | 半徑減 1 公尺，應該通過 |
| 邊界外 1m | 半徑加 1 公尺，應該被拒 |
| 瞬移點 | 距離 50 km，測你的瞬移偵測 |

使用者可以新增自己的情境組（名稱 + 座標 + accuracy）。這是整支 app 最有用的功能，也是商店那些 Fake GPS 都沒有的 — 它們的客群不需要測試，只需要一個假座標。

### 首次啟動流程

權限是這類 app 最容易卡死人的地方，所以 onboarding 要做滿：

```
1. 歡迎 + 白話警語  必須滑到底才能繼續（§6.2）
                   底部次要按鈕「技術細節 →」（§6.3）
2. 定位權限         runtime request，說明為什麼需要（FGS 硬規定）
3. 開發者選項引導   大按鈕 → Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
                   配示意圖：「選擇模擬位置資訊應用程式 → 替身」
4. probe 驗證      成功才進主畫面；失敗回到 3，附診斷訊息
```

第 3 步失敗時不能只說「失敗」。要分辨：開發者選項沒開 / 開了但沒選 / 選了別的 app。這三種的解法不一樣。

### 視覺

完整規格見 **§6.7 動態未來科技工業風**。此處只記跟畫面結構相關的：

- **不支援 dynamic color。** 工業風靠固定的單一強調色，讓系統配色進來會毀掉整個色彩邏輯
- 不用 splash screen
- 推送中時通知常駐（FGS 強制），通知顯示當前座標，可直接停止
- 通知也要吃狀態色：運作中青綠、待授權琥珀

---

## 6. 文案與視覺

### 6.1 文案分兩層

**預設只看到白話版。技術細節在一個按鈕後面，使用者要自己點。**

理由：99% 的人不需要知道 `MockLocationProvider` 做了什麼，他只需要知道「藏不住」。
把 AOSP 原始碼路徑放在第一頁會讓人直接跳過整段警語 — 那就白寫了。

技術層不是另一個警告，是**同一個事實加上證據**。白話版說「撕不掉」，技術版說「AOSP 的哪一行讓它撕不掉」。

---

### 6.2 第一層：白話版（首次啟動，必須滑到底）

```
   這支 App 會讓你的手機以為它在別的地方。


   先講一件事，講完你再決定要不要用：


        它 不 會 讓 你 隱 形


   你每丟一個假位置出去，Android 就順手
   在上面貼一張貼紙，寫著「這個是假的」。

   貼紙不是我貼的。
   我也撕不掉。

   課金撕不掉。
   換一支 App 撕不掉。
   拜拜也撕不掉。


   ┌───────────────────────────┐
   │   成   分   標   示        │
   ├───────────────────────────┤
   │   正規管道 .......... 100% │
   │   黑魔法 .............. 0% │
   │   隱形效果 ............ 0% │
   │   誠實 .............. 超標 │
   └───────────────────────────┘


   適合：測你自己寫的定位程式
   不適合：任何會檢查那張貼紙的 App
           （它一眼就看到，不用找）


   ┌─────────────────────┐
   │   好啦我知道了       │   ← 主要
   └─────────────────────┘

        技術細節 →             ← 次要，文字按鈕
```

文案規則：

- 不出現任何 API 名稱、類別名稱、原始碼路徑
- 不出現「mock」「flag」「provider」這些字，用「貼紙」
- 句子短。一行一句
- 笑點放在「撕不掉」的三連（課金／換 App／拜拜），因為那是整段最需要被記住的事實

### 6.3 第二層：技術細節（要自己點）

```
  MOCK 標記機制                                    [×]
  ────────────────────────────────────────────────

  你推送的每一筆位置，其他 app 都能讀到
  isMock() == true（API 31 前為 isFromMockProvider()，
  已 deprecated）。

  為什麼撕不掉：

    LocationManagerService.setTestProviderLocation()
      └─ MockLocationProvider.setProviderLocation()
           ├─ new Location(l)             ← 複製你的物件
           ├─ setIsFromMockProvider(true) ← 強制標記
           └─ reportLocation()            ← 才遞送出去

  你在自己 process 裡對 Location 呼叫 setMock(false)
  不會有作用。那個物件不是其他 app 收到的那個物件。

  ────────────────────────────────────────────────

  授權閘門

  AppOps OPSTR_MOCK_LOCATION，必須 MODE_ALLOWED。
  由使用者在開發者選項授權，app 無法自行取得
  （ACCESS_MOCK_LOCATION 是 signature + @hide；宣告它只為了讓
  開發者選項的清單列出替身）。

  AOSP 實作是 if (!noteOp(...)) return; ——
  被拒時可能靜默返回而非丟 SecurityException，
  所以本工具用 probe 驗證（推一筆讀回來比對），
  不靠 try-catch 判斷授權狀態。

  ────────────────────────────────────────────────

  非 root 下沒有繞過路徑。這不是未實作，是設計。

  本工具刻意保持標記可見 —— 否則你無法驗證你系統裡
  「偵測到模擬定位時拒絕」的那條程式碼路徑。
```

### 6.4 技術按鈕放在哪

| 位置 | 形式 | 理由 |
|---|---|---|
| Onboarding 警語頁底部 | 次要文字按鈕 | 第一次就給想看的人入口 |
| 設定頁 | 常駐項目 | 工程師會想再看一次 |
| 首頁 | **不放** | 首頁要乾淨，狀態為王 |

### 6.5 README

README 不分層 — 會讀 README 的人就是工程師。直接用 6.3 的內容，加上：

```markdown
## 這個工具做不到什麼

它無法隱藏 mock 標記，而且我們也不想做。

藏 flag 會讓這個工具失去唯一的價值：你需要 flag 可見，
才能測試你自己系統裡「偵測到模擬定位時拒絕」的那條路徑。

任何聲稱能隱藏標記的免 root 工具，要嘛什麼都沒做，
要嘛在騙你付費。天花板在 Android 的權限邊界上，
不在工具的功能完整度上。
```

### 6.6 不會出現在任何地方的字

出勤、簽到、打卡、考勤、anti-detection、免偵測、過檢測，以及任何特定 app 或遊戲的名稱。

不是因為講了會違法 — 是因為那些字會把這支工具從「測試工具」變成「造假工具」，而那是兩個不同的產品。同一份程式碼，不同的東西。

---

### 6.7 視覺風格：動態未來科技工業風

#### 核心原則：動畫是儀表，不是裝飾

**所有動畫都綁在真實狀態上。** 推送中才有流光；一停止，全部靜止。

使用者能從「畫面有沒有在動」直接判斷系統有沒有在跑，不用讀文字。這讓「動態」有功能性，而不是為了好看而動。

這跟「flag 做成綠燈」是同一個邏輯：**介面是儀器，不是包裝。**

#### 色彩

```
背景        #0A0C0F    近黑，微帶藍
表面        #14181D    卡片
網格線      #1E242B    極淡，只在大面積留白處出現
文字 主     #E6EDF3
文字 次     #7D8894

強調色（狀態色，一次只有一個在發光）
  運作中    #00E5A0    青綠
  待授權    #FFB300    琥珀
  失敗      #FF3B30    紅
```

工業感來自「大量灰階 + 只有一個強調色在發光」。**不要多色**，多色會變成遊戲 UI。

#### 形狀與排版

- 圓角 **2dp** — 幾乎直角。工業設備不做圓角
- 座標、數字、計數器一律**等寬字**，逐位可對照
- 數值旁永遠有單位標籤（`m` `km/h` `s`），小一號、次要色
- 分隔線：1dp 細實線，兩端加 3dp 刻度短線
- 卡片四角加小刻度標記（像取景框的角），不是裝飾框

#### 五個動態元素（全部綁狀態）

| 元素 | 綁什麼 | 停止時 |
|---|---|---|
| 狀態卡邊框流光（sweep gradient 旋轉） | 推送中 | 靜止，轉灰 |
| 狀態燈呼吸光 | `verified == true` | 不亮 |
| 座標 digit roll | 座標值改變 | — |
| 推送計數器脈衝 | 每次 +1 | 無 |
| 背景掃描線緩慢下移 | 推送中 | 靜止 |

實作細節與效能陷阱見 §6.8。

**如果實測發現耗電或掉帧，砍的順序**（由裝飾到功能）：

```
掃描線  →  計數器脈衝  →  呼吸光  →  流光邊框
```

流光邊框最後砍，因為它是唯一「不讀文字就知道系統在跑」的訊號，功能性最強。

#### 字體

| 用途 | 字體 | 授權 | variable |
|---|---|---|---|
| 等寬（座標、數字、技術頁） | **JetBrains Mono** | OFL 1.1 | 有 `wght` |
| 標題、狀態標籤（拉丁） | **Orbitron** | OFL 1.1 | 有 `wght` |

兩個都是 variable font，一個檔涵蓋所有字重。minSdk 31 完全支援（variable font 需 Android O+）。

**打包方式：bundled（`res/font`），不用 Downloadable Fonts。** 三個理由：

1. Downloadable Fonts 的 provider 就是 Google Play 服務，沒有 GMS 的裝置拿不到字體，而官方不支援自訂 provider
2. **官方明說 variable font 目前不支援 downloadable** — 我們兩個都是 variable，這條直接否決
3. 開源 app 不該有「字體要連網才正常」的行為

OFL 要求隨附授權條文：兩個 `OFL.txt` 要放進 repo，app 內也要有授權頁。

#### ⚠ 中文字形的硬限制

**JetBrains Mono 和 Orbitron 都不含中文字形。** 中文會 fallback 到系統字體（Noto Sans CJK）。

這會讓「Orbitron 的拉丁標題」和「系統字體的中文標題」擺在一起時風格不一致 — 這是真的視覺問題，不是可以忽略的細節。

**決定：techy 字體只用在拉丁字母與數字上。**

| 元素 | 字體 |
|---|---|
| 座標、計數器、數值、單位 | JetBrains Mono |
| `isMock = true` 這類 token | JetBrains Mono |
| 拉丁標題（`STUNTLOC`、`MOCK 標記機制` 的英文部分） | Orbitron |
| **所有中文文字** | 系統字體，靠字重與字距做層級 |

這個限制其實跟視覺方向吻合：工業風的個性本來就在**數字和 HUD 框線**上，不在中文散文上。識別度交給座標那一大塊等寬數字去承擔。

不加中文字體的理由：有 techy 感的 OFL 中文字體選擇極少，而 CJK 字體動輒數 MB，為了標題一致性讓 APK 肥好幾倍不划算。這條列為**已知取捨**，不是待辦。

---

### 6.8 動態效果實作規格

**版本**：Compose BOM `2026.11.01`（animation / foundation 1.13.0，material3 1.5.0）。

#### 兩條鐵律

違反任何一條，動畫會讓畫面每帧 recompose，耗電直接翻倍。

**鐵律一：動畫值不要在 composable 本體取值。**

```
✗  val a by transition.animateFloat(...)
   Modifier.rotate(a)              ← 每帧 recompose 整個 composable

✓  val a = transition.animateFloat(...)   // 保持 State<Float>
   Modifier.graphicsLayer { rotationZ = a.value }   ← 只有 draw 失效
```

**鐵律二：`drawWithCache` 的 build 區塊不要讀動畫 state。**

讀了就每帧讓快取失效，等於白做。角度、offset 一律在 `onDrawBehind` 內才讀。

**所有無限動畫共用一個 `rememberInfiniteTransition`**，不要各建一個。

#### 逐項寫法

| 元素 | 規格 |
|---|---|
| 流光邊框 | `drawWithCache` 建 sweepGradient 與邊框 Path，**`center = size.center` 必須明寫**（不指定時矩形裁切後視覺中心會偏）；在 `onDrawBehind` 內讀角度，`rotate(angle) { drawPath(...) }` |
| 呼吸光 | `graphicsLayer { alpha = glow.value }` + `compositingStrategy = ModulateAlpha`。發光本體用 `dropShadow` 或**預先畫好的 radial 漸層**，**不要在動畫中改 `Modifier.blur` 半徑** |
| digit roll | 每個位數各一個 `AnimatedContent`，`slideInVertically` / `slideOutVertically` + `SizeTransform(clip = false)`。content lambda 必須用傳入的 target 值（它是 key） |
| 計數器脈衝 | 同上，官方 `AnimatedContent` 範例就是計數器 |
| 掃描線 + 網格 | 網格 Path 放進 `drawWithCache` 快取；掃描線 offset 在 draw lambda 內讀 |

#### blur 的邊界條件

- `Modifier.blur` **API 31+**，低版本靜默忽略（不 crash）。minSdk 31 無影響
- ui 1.13.0 新增 `Modifier.blur { blurRadiusSpec = ... }`，官方範例明示半徑在 draw 階段讀 — 這是官方背書的做法
- 但**空間變化半徑**（漸層／shader）需 **API 33+**，低於此靜默忽略 → 不要拿它做核心視覺
- `Modifier.blur` 會把內容渲染到獨立 layer 並**裁在內容邊界**，外發光要 `edgeTreatment = Unbounded`，或在外圍預留 blur 半徑的空間
- 設了 `RenderEffect` 一律離屏渲染，成本較高

#### 進背景時會不會繼續燒電

AOSP 有一條 commit 顯示：視窗收到 `ON_STOP` 時 frame clock 停止廣播，`withFrameNanos` 阻塞，動畫不再前進（composition 仍繼續）。

**這是間接證據，不是官方文件，也沒實機驗證。** 想要確定性，就用 lifecycle 條件在非 `RESUMED` 時把動畫元件移出 composition。

這件事對這支 app 特別重要，因為它的正常使用情境就是**長時間背景推送**。螢幕關著還在跑三條無限動畫是不可接受的。

#### 要自己量的（官方沒數字）

- 三條無限動畫同時跑的實際成本
- `dropShadow` / `LayerOutsets` 的最低 API level（代理未查到）
- 螢幕關閉但 activity 未 `ON_STOP` 的情況
- 系統「動畫時長縮放 = 0」對 `InfiniteTransition` 的影響
- 掃描線用多條 `drawLine` vs 單一 shader 的成本差

工具：Macrobenchmark 或 Perfetto。這些進 §8 手動測試。

### 6.9 第二版視覺（部分作廢，見 §6.11）：明日方舟／終末地式面板與動效（2026-12-02 改版）

第一版實機看過後被判定「過於陽春」。改走明日方舟與終末地的**設計語言**——只取語言，不取素材、字型、標誌。

> 依據：公開資料只找到泛泛的介紹（開發者訪談提到終末地 UI 想比明日方舟「更好讀也更好看」），沒有逐項拆解。以下規格是依對兩款遊戲公開畫面的理解整理，實機看過後可再修正。

#### 色彩（修訂 §6.7）

| 角色 | 色 | 用途 |
|---|---|---|
| 底 | `#0A0C0F` | 不變 |
| 面板 | `#14181D` | 不變 |
| **工業黃** | `#FFD21F` | **新增**。所有可互動的外框、主按鈕底色、分頁指示、索引標籤 |
| 黃上文字 | `#0A0C0F` | 黃底按鈕上的字 |
| 狀態燈 | 青綠／琥珀／紅 | 只用在狀態燈與推送狀態，不再拿來當一般強調色 |

「一次只有一個強調色在亮」的規則改成：**工業黃是常駐的外框色，不算「亮」；會亮的只有狀態燈。**

#### 形狀

- **切角**：面板與按鈕切掉左上、右下兩角（45°，面板 10dp、按鈕 8dp）。不對稱的切角是這個語言最可辨識的特徵
- 面板左緣一條 3dp 的工業黃短條（高度約為標題列）
- 面板角落加細小的十字刻度

#### 面板結構

```
 ▌01  STATUS // MOCK FEED          ← 索引（黃）＋英文大寫代碼（等寬、寬字距）
 ▌    推送狀態                      ← 中文標題（粗）
 ──────────────────────────────╮   ← 細線
   內容                          │
                                ╲   ← 右下切角
```

#### 動效

全部是**有限長度**的轉場，或**綁在推送狀態上**的常駐動畫（§6.7 的原則不變）。讀值一律在 draw 階段（§6.8 兩條鐵律不變）。

| 動效 | 規格 |
|---|---|
| 面板展開 | 從左往右「擦開」（clip 0→100%，280ms，FastOutSlowIn）＋ 往右位移 12dp→0；同一畫面的面板依序延遲 60ms |
| 代碼解碼 | 英文大寫代碼出現時，每個字先閃隨機字元再定格，約 350ms |
| 分頁切換 | 黃色指示塊滑到新分頁（彈簧動畫）；內容以 16dp 水平位移＋淡入切換 |
| 按鈕按下 | 黃色由左往右掃滿（160ms），字反白成深色 |
| 推送中 | 保留流光邊框、呼吸燈、掃描線，外框改成切角 |
| 載入中 | 分段式進度條（8 格依序亮起循環），只在載入期間存在 |

#### 開場警語（修訂 §6.2）

改成**一屏內讀完、按鈕一開始就能按**。只保留：標題「它不會讓你隱形」、一句貼紙比喻、成分標示、適合／不適合各一行。拿掉「滑到底才能繼續」——第一版被指出太長，強迫滑動只會讓人更想跳過。

#### 選點（修訂 §5）

- **主要輸入改成地名搜尋**：Android 內建 `Geocoder`（GMS 裝置由 Google 地理編碼處理，中文地名支援好；不需 API key、不加依賴）。點結果 → 地圖移過去並設為目標
- 座標輸入保留，收在次要位置
- 地圖維持中文標籤；載入速度的處理見 §7「載入速度」

### 6.10 第三版草案：環形控制台（部分作廢，見 §6.11）（終末地主選單 × HALOFLUX）

使用者提供兩份參考：終末地主選單截圖（3 張，存於手機「下載」）與 [HALOFLUX](https://github.com/Ryder191/haloflux)。

> **HALOFLUX 授權是「仅限非商业使用，严禁商用」**（GitHub 判為 NOASSERTION）。只學做法與視覺語言，**不複製任何程式碼**——替身是開源專案，混入非商業限制的程式碼會把限制一併帶進來。

#### 兩份參考各取什麼

| 來源 | 取 |
|---|---|
| 終末地主選單 | 畫面中央的**圓形地圖**＋刻度環；地點用**光柱**標示；選單磚沿圓弧排列（淺色、微透視、角落橘點）；圓下緣的**黃色弧帶**放主操作與「最新座標」；散落的細十字 |
| HALOFLUX | 環上排滿**微型資料面板**；向外噴的**多層光束**；高密度等寬字儀表板（全大寫小標、標籤、熱度矩陣）；**不均勻節拍：沒有東西等速移動** |
| HALOFLUX 效能手法 | 微型面板**預先畫好只貼圖**；發光用**加法混色**（不用 blur）；切背景即暫停 |

#### 核心構想：讓節拍等於推送

HALOFLUX 的節拍是音樂。替身的節拍是**推送**：每秒一筆推送 = 一拍。

- **刻度環每推送一筆就跳一格**，用「停頓 → 衝刺 → 回彈」的緩動，不等速旋轉
- **每一拍從位置光柱噴一次光束**，加法混色、短暫衰減
- 推送卡住時，環就**真的停住**——第 3 個 bug（迴圈靜默卡死）在這個介面上會一眼看出來

這延續 §6.7 的原則：動畫是儀表。第三版把它推到極致——**動畫就是資料本身**。

#### 首頁版面（直式）

```
 STUNTLOC                 1,247 次   20:47     ← 頂部數字＋細底線條
        ╭──── 刻度環（每拍跳一格）────╮
       ╱  微型資料面板沿環排列          ╲     ← 緯度／經度／精度／provider／probe／秒數
      │      圓形地圖（深底黃路）         │
      │         ▲ 光柱＋每拍光束          │
       ╲                                 ╱
        ╰══ 黃色弧帶：最新座標 [25.0339 121.5645] ══╯
                 ▶ 開始推送 / ■ 停止
   [選點]  [路線]  [情境]  [設定]          ← 淺色斜角磚，沿弧排列，取代底部分頁
   ▌PUSH TIMELINE  ████▌██████ ▌████       ← 最近 60 秒，每格一秒，有推送就亮
```

- **地圖搬到首頁中央**，裁成圓形。深色質感在 MapStyleLoader 改寫時一併換色（深底、黃色道路、淡等高線色系），不另找服務
- **推送時間軸**：60 格，每格 = 1 秒，該秒有推送進去就亮。取代原本的「推送次數／執行秒數」兩行數字，資訊量更大，而且卡住會直接變成一段暗格
- 選點、路線、情境、設定改由選單磚進入，底部分頁移除

#### 效能約束

- 微型面板、刻度、環框全部 `drawWithCache` 預先建好；每幀只更新旋轉角與光束透明度
- 光束用 `BlendMode.Plus` 疊加，不用 blur
- 所有常駐動畫仍綁在推送狀態與 RESUMED 上（§6.8 兩條鐵律不變）
- 圓形地圖只有一個 MapLibre 實例，選點頁與首頁共用

---

### 6.11 第三版定稿規格（部分作廢，見 §6.12）（三輪研究結論，2026-12-02）

> 本節取代 §6.9、§6.10 中與它衝突的部分，以及 §5「導航」與首頁草圖、§6.7 的色彩／字體／動態元素表（明細見 6.11.5）。§6.8 的兩條鐵律、共用一個 `rememberInfiniteTransition`、非 `RESUMED` 時移出動畫，全部不變。
>
> 研究方式：主代理與一位 Opus 研究員討論三輪。參考圖 15 張（GameWith／Game8 實機截圖、明日方舟 wiki）加使用者提供的主選單圖（記為 U），編號 01–15。**這些圖是第三方截圖，只作內部參考，不進 repo。** 色碼來自取樣，是估計值；寫「自訂」的是我方決定。動效沒有任何原作影片佐證，全部是我方設計。

**研究結論（為什麼改）**

- 終末地實機**沒有 45° 切角**（01 放大裁切：磚是小圓角；本體 14 也是直角）。§6.9 把切角當主特徵是錯的。
- 一眼可辨的是：淺灰面板＋深色標題列、`── 文字 ⊙` 膠囊按鈕、作用中分頁是實心黃塊、`//` 麵包屑、大數字當焦點、磚背後的錯位副板（U、01）。
- 黃色分兩層：檸檬（02 `#FAEA00`、05 `#FFEE00`、10 `#FFEF00`）是介面框架；琥珀（07 `#FAC90B`、09 `#FAC700`、U 弧帶約 51°）是內容與主操作。半透明疊黑不改色相，所以弧帶偏琥珀是真的。
- 中性灰不帶藍；公式是「暗色場景＋淺色文件面板」，不是全深色。
- 直式沒有官方先例（行動版只有橫式），以下直式配置是外推。

#### 6.11.1 設計 token

| 名稱 | 色值 | 用途 | 依據 |
|---|---|---|---|
| `bg.field` | `#141414` | 頁面底色、地圖遮罩 | 01、02＋自訂 |
| `surface.titleBar` | `#252525` | 彈窗深色標題列、Dark 膠囊 | 05、09 |
| `surface.row` | `#2B2C2E` | 設定頁深色列 | 02 |
| `surface.light` | `#E6E5E3` | 淺色面板、卡片、讀數格 | 05、10 |
| `surface.tile` | `#C6C6C3` | 首頁選單磚 | U |
| `surface.slab` | `#6B6B69` | 磚背後的錯位副板（實色） | U、01＋自訂 |
| `line.dark` / `line.light` | `#3A3A3A` / `#BDBCBA` | 1dp 細線 | 自訂 |
| `text.onDark` / `text.onDark2` | `#E6E6E6` / `#8C8C8C` | 深底主／次字 | 自訂 |
| `text.onLight` / `text.onLight2` | `#141414` / `#5C5C5C` | 淺底主／次字 | 自訂 |
| `text.onYellow` | `#141414` | 兩種黃上的字 | 05、09、10 |
| `yellow.chrome` 檸檬 | `#FFEC00` | 介面框架：作用中分段塊、進度條、分段豎條、刻度環亮格、按下填色 | 02、05、10 |
| `yellow.content` 琥珀 | `#FAC700` | 內容與主操作：首頁弧帶、地圖目標／路線、選中端塊、Primary 膠囊 | 01、07、09、U |
| `state.attention` 橘 | `#F97300` | 待授權燈號、「需注意」小方點 | U、01 |
| `state.running` 綠 | `#00E5A0` | 運作中燈號（只用在燈號） | §6.7 沿用 |
| `state.failed` 紅 | `#FF3B30` | 只用於失敗 | §6.7 沿用 |

- 兩種黃之間只有 1.3:1，不當同層級語意並排，靠用途與位置分辨。每畫面黃色面積 ≤ 8%。
- 待授權不用琥珀（與檸檬只差 6–8°，戶外分不出），用橘。柔和綠 `#B0D050` 不用（色相太接近檸檬）。
- 不支援 dynamic color（§5 不變）。

**字體**

| 用途 | 字體 | 規格 |
|---|---|---|
| 拉丁標題、`//` 麵包屑、英文代碼 | Space Grotesk（OFL，可變 300–700） | Medium，英文全大寫，字距 0.08em |
| 大數字（`pushCount`、情境索引） | Space Grotesk SemiBold＋`tnum` | 字檔沒有 `tnum` 就改 JetBrains Mono Bold |
| 讀數、座標、`isMock` token、單位 | JetBrains Mono | 不變 |
| 中文 | 系統黑體 | 靠字重分層級 |

選字理由：終末地拉丁字是正常字寬、正圓 O、低對比幾何骨架（10／11／12）。Orbitron（方形加寬）與 Barlow Semi Condensed（偏本體 14 的壓縮磚字）否決。**移除 Orbitron 與其 OFL 檔。** 退路：Space Grotesk 排出來太突兀就換 Barlow（非 Condensed）。

字級：頁首 14sp／大數字 40sp／面板中文標題 18sp 粗／內文 14sp／讀數 16sp 等寬／弧帶座標 15sp 等寬／極小標籤 10sp 等寬大寫。

**形狀**：面板、卡片、磚 3dp 圓角；列、輸入框 2dp；按鈕、分段開關、標籤全圓角膠囊。**不用切角。**

**線寬**：細線 1dp；分段豎條 3×16dp；線纜 1dp × 3 股、間距 3dp；膠囊描邊 1dp。刻度環：刻度 1.5×8dp，掃描頭 3×14dp，外圈裝飾弧 3dp。

**間距**：4dp 網格；螢幕左右 16dp；面板內距 16dp；面板間 12dp；磚間 8dp。

**時長與緩動**：微互動 120ms、小元件 200ms、面板 280ms、整頁 320ms。stagger 40ms，最多 4 個，整組 ≤ 400ms。進場 `cubic(0.2, 0, 0, 1)`，退場 `cubic(0.3, 0, 1, 1)`。**全面不用彈簧、不用回彈。**

#### 6.11.2 元件

**既有檔案遷移**

| 既有 | 改成 |
|---|---|
| `Chamfer.kt`（`ChamferShape`、`chamferPath`） | 刪除。驗收：`grep ChamferShape` 為 0 |
| `EfPanel` | 3dp 圓角，`Light`（預設）／`Dark`，可選深色標題列（＝彈窗樣式）。黃條只留給分段標題；角落十字搬到 `Decor` |
| `EfButton` | 膠囊按鈕（下方） |
| `EfChip` | 分段膠囊群組，作用中格是檸檬實心塊 |
| `ScenarioScreen` 情境磚 | 3dp 淺色卡片，大號索引，選中時右端琥珀勾選塊（07） |
| `StatusCard`（含流光邊框） | 刪除，由刻度環＋弧帶＋讀數格取代 |
| `StuntApp.TabBar` | 刪除，改首頁選單磚＋子頁 `TopStrip` |
| `ScanlineBackground` | 刪除 |
| `Reveal.kt`（clip 擦開） | 改淡入加位移；擦開只留給彈窗標題列 |
| `FlagIndicator` | 保留，`TopStrip` 與首頁共用 |
| `DigitRoll`、`ScrambleText`、`Hairline`、`Decor`、`SegmentedLoader` | 保留；`SegmentedLoader` 改檸檬 |

**新增或重做**

- **膠囊按鈕** `── 文字 ⊙`：左 16dp 細線、文字、右 20dp 圓形圖示，高 48dp。`Primary` 琥珀底黑字（每頁最多一顆）／`Dark` `#252525` 底白字（用在淺色面板上）／`Outline` 1dp 描邊／`Disabled` `#5C5C5C`。
- **深色標題列彈窗**：標題列 40dp `#252525`（左圖示＋`//` 標題，右 ? ×），本體 `surface.light`（05）。
- **選單磚**：89×72dp，`surface.tile`，圖示 24dp＋中文 13sp；副板偏移 (+4dp, +4dp)；4 塊一列，外側兩塊下沉 6dp，與刻度環同心成弧；平面不做透視（89dp 磚透視會傷可讀性；01 右欄本身就是平面錯位）。「需注意」橘點 6dp 壓右上角外凸 2dp——目前沒有觸發規則（目標有預設值），保留給日後。`Role.Button`，觸控 ≥ 48dp。
- **`TopStrip`**（四個子頁共用，32dp，固定頁首）：左 `// 首頁 / 路線` 麵包屑，點「首頁」回首頁；右燈號＋短文字＋`pushCount`（小字等寬），點右半回首頁；系統返回一律回首頁。燈號靜態不呼吸，數字直接更新不滾動。§5「狀態永遠可見」靠它在子頁成立。

  | 狀態 | 燈號 | 文字 | 數字 |
  |---|---|---|---|
  | Idle | 灰色空心 `#8C8C8C` | 未推送 | 隱藏 |
  | Pending（`NeedLocationPermission`／`NeedLocationEnabled`／`NeedDevOptionsSelection`） | 橘色空心＋橘點 | 依閘門：需要精確定位／定位服務未開／未選模擬 App | 隱藏 |
  | Running, `verified=true` | 綠色實心 | 推送中 · 標記正常 | `1,247` |
  | Running, `verified=false` | 綠色空心 | 推送中 · 尚未驗證 | `1,247` |
  | Failed | 紅色實心 | 失敗 · 點此查看 | 隱藏 |
  | Failed, `needsCleanup=true` | 琥珀實心 | 定位恢復未確認 | 隱藏 |

- **60 格時鐘環**（取代 §6.10 刻度環與推送時間軸）：
  - 直徑 = min(螢幕寬 − 32dp, 可用高度 − 430dp)，412dp 寬時 376dp。
  - 第 `epochSecond mod 60` 格是掃描頭（白 `#E6E6E6`），由牆上時鐘驅動，與推送無關。
  - UI 觀察到 `pushCount` 在某秒增加，該格檸檬點亮；開啟後尚未觀察的格是暗刻度 `#3A3A3A`。
  - 推送中連續 ≥ 2 秒沒推送，那幾格畫成空缺；只缺 1 秒仍畫暗刻度（吸收排程抖動）。推送卡住＝掃描頭照走、身後留空缺；UI 凍結＝掃描頭也停，兩者可分。
  - Idle：整圈暗刻度、靜止，不閒置旋轉（「動＝在跑」）。
  - 外圈 4 段 3dp 白色裝飾弧、內圈一段 1dp 檸檬細弧，全部靜態快取。
- **地圖遮罩**：Compose 在地圖上方畫 `bg.field` 甜甜圈，不裁切地圖（Compose 畫在 SurfaceView 之上，與地圖用什麼渲染無關）。首頁地圖不能拖，點一下進選點頁；兩指可縮放（2026-12-16 起，以定位點為中心）。相機底部 padding 設成弧帶高度，讓定位點落在可見區中心。
- **琥珀弧帶**：圓盤下方弓形區，弓高 64dp，`yellow.content` 實色，2dp 縫分左右。左：極小標籤「最新座標」（Idle 時「目標」）＋緯度、經度兩行，等寬 15sp 黑字。右：主操作 `▶ 開始`／`■ 停止`；待授權時換成對應動作（例如「授予定位權限」）。原型是 U 的早期版弧帶上寫的「最新坐標」。
- **讀數格**：1×3 淺色卡片，頭 `■ SOURCE`／`■ ACC`／`■ UP`（10sp 等寬大寫）。值：來源（路線時「路線 · 58%」）／`±accuracyM m`／由 `startedAtElapsedMs` 推得的 mm:ss。Idle 三格「—」。每格上緣中央 3 股 1dp 線纜 12–16dp 接到環，靜態。只用 `MockState.Running` 既有欄位，沒有高度、量測速度、provider。
- **地圖樣式**（`MapStyleLoader` 在現有改寫上加一道重新著色）：依 `type`＋`source-layer` 套色，`id` 只用來分道路等級，讓自訂樣式也能套。刪除 `building-3d`、`road_one_way_arrow*`、`highway-shield-*`、`road_shield_us`、`*_pattern`、`landcover_wetland`（彩色 sprite 或花紋）。整張地圖飽和度 0。

  | 圖層 | 判斷（liberty id 為例） | 色值 |
  |---|---|---|
  | background | `background` | `#1A1A1A` |
  | water | `water`、`waterway_*` | `#0E0E0E` |
  | landcover | `landcover_*`、`park` | `#1F201F`；`park_outline` `#262626` |
  | landuse | `landuse_*`、`aeroway_fill` | `#1D1D1D` |
  | road casing | id 含 `casing` | `#121212` |
  | road-minor | minor、service、track、path、street、`road_link` | `#474747`（1.9:1，刻意壓低） |
  | road-major | motorway、trunk、primary、secondary、tertiary | `#6A6A6A`（3.2:1） |
  | rail | `*_rail*` | `#333333` |
  | building | `building` | `#262626`，外框 `#2E2E2E` |
  | boundary | `boundary_*` | `#555555` |
  | label 地名 | `label_*` | 城市以上 `#C8C8C8`，其他 `#A8A8A8` |
  | label 道路／水域／POI | `highway-name-*`、`water_name_*`、`poi_transit` | `#8C8C8C` |
  | label halo | 全部 symbol | `#141414`，維持原 halo 寬度 |

  **目標、路線、目前位置用我方自己的 GeoJSON 圖層畫成琥珀**，不寫進底圖樣式。中文標籤維持（§7）。

#### 6.11.3 畫面（412×915dp）

**開場警語**（沒有 `TopStrip`，在 onboarding 之前）

```
┌────────────────────────────────────────┐ 純黑
│ ▬▬ ◦◦◦ STL-01 ·· MOCK/TEST       ═     │ 極小代碼字（06）
│ ╭──────────────────────────────────╮   │ 細白弧 1dp
│ ┃▇ // 開場須知  BRIEFING        01 ▇┃   │ 深色標題列
│ ┃  它不會讓你隱形              24sp ┃   │ ① 標題
│ ┃  你丟出去的每個假位置……拜拜也撕   ┃   │ ② warn_short（笑點原文）
│ ┃  不掉。                           ┃   │
│ ┃  ■ 成 分 標 示                    ┃   │ ③ 等寬，點線對齊
│ ┃  正規管道 ·············· 100%     ┃   │
│ ┃  黑魔法 ·················· 0%     ┃   │
│ ┃  隱形效果 ················ 0%     ┃   │
│ ┃  誠實 ················· [超標]    ┃   │ 琥珀底黑字小標籤
│ ┃  ✓ 適合：測你自己寫的定位程式     ┃   │ ④
│ ┃  ✕ 不適合：任何會檢查那張貼紙的   ┃   │
│ ┃     App（它一眼就看到，不用找）   ┃   │
│ ┃ [═══ 好啦我知道了            ⊙ ]  ┃   │ ⑤ Primary，一開始就能按
│ ┃         技術細節 →                ┃   │ ⑥ 文字按鈕
│ ╰──────────────────────────────────╯   │
│            ┬─┬─┬─┼─┬─┬─┬               │ 刻度尺
│  +                              ⁂     │
└────────────────────────────────────────┘
```

黑約 50%、淺面板約 45%、黃 < 1%。不做「滑到底才能按」（取代 §6.2 標題的「必須滑到底」）。字級放大放不下時只有面板本體捲動，主按鈕固定在面板底部。

**首頁**

```
┌────────────────────────────────────────┐
│ // STUNTLOC 替身                        │
│ PUSH                  ◉ 推送中·標記正常 │ FlagIndicator（verified 時呼吸）
│ 1,247                   isMock = true  │ 大數字 40sp，逐位滾動
│          ┬┬┬┬┬┬┬┬┬┬┬┬┬┬┬┬              │
│      ┬┬╱      ┊ 琥珀細豎線 ╲┬┬         │ 60 格時鐘環
│     ┬ │       ▼ 目前位置    │ ┬         │ 遮罩下是灰階地圖
│     ┬ │     （點一下→選點） │ ┬         │
│      ┴┴╲▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇╱┴┴         │
│         ╲ 最新座標 ▇▇ ■ 停止 ╱          │ 琥珀弧帶（左座標／右主操作）
│          ╲25.033900 ▇▇      ╱           │
│            121.565400                  │
│        ≀≀≀       ≀≀≀       ≀≀≀         │ 線纜
│ ┌■ SOURCE ──┐┌■ ACC ─────┐┌■ UP ─────┐ │ 1×3 讀數格
│ │ 固定座標   ││ ±5.0 m    ││ 20:47     │ │
│ └───────────┘└───────────┘└──────────┘ │
│ ▒┌─選點─┐ ▒┌─路線─┐ ▒┌─情境─┐ ▒┌─設定─┐│ 平面磚＋副板，外側下沉 6dp
│   └─────┘   └─────┘   └─────┘   └─────┘ │
└────────────────────────────────────────┘
```

暗場約 70%、淺色約 20%、黃約 6%。待授權：弧帶右段換成對應動作，燈號橘色空心。失敗：紅燈＋一次故障切片＋失敗原因文字。

**選點**

```
┌────────────────────────────────────────┐
│ // 首頁 / 選點        ◉ 推送中 · 1,247 │ TopStrip
│ ┌▇ 搜尋地點 ▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇┐  │
│ │ [例如：台北101、淡水老街    ][搜尋] │  │
│ │  台北101  25.0339,121.5645     ▐▇│  │ 選中結果：琥珀端塊
│ └────────────── 改用座標輸入 ──────┘  │
│           （全幅灰階地圖）              │
│                   ┼                    │ 準心：白細線＋琥珀中心點
│              ◆ 目前目標（琥珀）         │
│ ┌──────────────────────────────────┐  │
│ │ 拖動地圖，準心對準的點就是目標      │  │
│ │ 25.033900  121.565400             │  │
│ │ [═══ 設為目標                 ⊙ ] │  │ Primary
│ └──────────────────────────────────┘  │
└────────────────────────────────────────┘
```

地圖約 60%、淺色約 35%、黃約 2%。選點在全幅矩形地圖上做（圓形損失 21.5% 面積、邊緣難點）。

**路線**

```
┌────────────────────────────────────────┐
│ // 首頁 / 路線        ◉ 推送中 · 1,247 │
│ ┌▇ 匯入路線 ▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇┐  │
│ │ 河濱自行車道.gpx                    │  │ 沒有路線時顯示 route_empty
│ │ 412 點 · 12.4 km · 約 25 分         │  │ 文字摘要（不畫縮圖）
│ │ [── 匯入 GPX                  ⊙ ]  │  │ Dark
│ └──────────────────────────────────┘  │
│ ┌▇ 播放設定 ▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇┐  │
│ │ [步行│跑步│▇單車▇│開車│高速]        │  │ 作用中＝檸檬實心塊
│ │ 速度 ├──────●──────────┤  18 km/h  │  │
│ │ 走完重來                 [ON│OFF]  │  │
│ └──────────────────────────────────┘  │
│ ■ 進度 ▇▇▇▇▇▇▇▇▇░░░░░░░ 58%          │ 檸檬；只在 source==Route 時出現
│ [═══ 沿路線推送                ⊙ ]    │ Primary
└────────────────────────────────────────┘
```

暗約 40%、淺約 50%、黃約 6%。不新增進度拖曳。

**情境**

```
┌────────────────────────────────────────┐
│ // 首頁 / 情境        ◌ 需要精確定位   │ TopStrip（此例為 Pending）
│ ┌▇ 測試情境 ▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇┐  │
│ │ 用目標當 geofence 中心，產生四個…   │  │
│ │ geofence 半徑 [  50 ] m             │  │
│ └──────────────────────────────────┘  │
│ ┌──────────────┐ ┌──────────────┐     │
│ │01            │ │02          ▐▇│     │ 大號索引；選中＝琥珀端塊
│ │目標中心       │ │邊界內 1 m    │     │
│ │[應該通過]     │ │[應該通過]    │     │ 灰底期望值標籤
│ └──────────────┘ └──────────────┘     │
│ ┌──────────────┐ ┌──────────────┐     │
│ │03 邊界外 1 m  │ │04 瞬移 50 km │     │
│ │[應該被拒]     │ │[測瞬移偵測]  │     │
│ └──────────────┘ └──────────────┘     │
└────────────────────────────────────────┘
```

暗約 35%、淺約 60%、黃約 3%。點卡片＝推送到那個點；推送中那張卡右上角加一段 8 格小時鐘弧（`state.current` 等於該點即為推送中）。

**設定**

```
┌────────────────────────────────────────┐
│ // 首頁 / 設定        ○ 未推送         │
│ ▌地圖                                  │ 檸檬分段豎條
│ ┌──────────────────────────────────┐  │ 深色列 #2B2C2E
│ │ 地圖樣式 URL                       │  │
│ │ [https://tiles.openfreemap.org/…]  │  │
│ │ 預設 OpenFreeMap（免 key…）        │  │
│ └──────────────────────────────────┘  │
│   [── 儲存 ⊙]        [── 還原預設 ⊙]   │ Outline
│ ▌說明                                  │
│ │ 重看開場警語                    ›  │  │
│ │ 技術細節（含字體授權）          ›  │  │
└────────────────────────────────────────┘
```

暗約 85%、淺約 10%、黃約 1%。

**技術細節**：原內容之後加一節「字體授權」，列 Space Grotesk 與 JetBrains Mono，各附可展開的 OFL 全文（讀 `assets/licenses/*.txt`）。不另開授權頁。

#### 6.11.4 動效（定稿，全部我方設計）

**常駐（綁狀態，draw 階段讀值）**：刻度環每秒前進一格 120ms、亮格 160ms 淡入、Idle 靜止；首頁燈號只在 `verified` 時呼吸；大數字逐位滾動 180ms；弧帶座標只滾動小數最後 3 位，每次 120ms。

| 事件 | 規格 |
|---|---|
| 首頁 → 選點 | 遮罩洞半徑從環半徑放大到螢幕對角線 320ms；面板接著淡入並上移 8dp，200ms |
| 選點 → 首頁 | 反向，280ms |
| 其他換頁 | 深色淡出 120ms 後淡入 200ms，內容橫移 12dp（本體「獨立系統用深色淡出」） |
| 選單磚進場 | 只在冷啟動播一次：副板先出現，磚面延遲 40ms 上移 8dp 並淡入 240ms，每塊間隔 40ms |
| 彈窗 | 標題列由左往右擦開 200ms，本體 80ms 起淡入 160ms；關閉淡出 120ms |
| 膠囊按下 | 細線 16→28dp，同時底色由左往右填滿，120ms |
| 分段切換 | 檸檬塊滑到新位置 200ms |
| 頁標題代碼解碼 | 250ms，每頁一次 |
| 故障切片 | 開場頁進場與轉成 `Failed` 時各一次，2–3 條、160ms，不循環 |

動畫時長縮放＝0：所有轉場直接跳到結果，刻度環照樣亮格（那是狀態不是裝飾）。耗電或掉幀時的砍除順序：故障切片 → 代碼解碼 → 磚進場 → 遮罩縮放（改淡入淡出） → 刻度環。

#### 6.11.5 作廢項目

- **§5**：「單 Activity + bottom nav 4 tab」與首頁草圖作廢，改中樞放射（首頁磚 → 子頁，`TopStrip` 回首頁）。
- **§6.2**：「必須滑到底」作廢（已於 v2 改為一屏可按，本節定稿）。
- **§6.7**：色彩表改用 6.11.1；`#FFB300` 待授權改橘 `#F97300`；圓角 2dp → 3dp；Orbitron → Space Grotesk；「流光邊框」「掃描線」作廢，呼吸光、逐位滾動、計數器保留；卡片四角刻度改為散落裝飾。
- **§6.9**：`#FFD21F`、帶藍調的 `#0A0C0F`／`#14181D` 作廢；45° 切角作廢；「每塊面板左緣黃條」改為只用在分段標題；面板 clip 擦開改淡入加位移；分頁彈簧指示塊作廢；按鈕填色 160ms → 120ms。保留：一屏讀完的警語、地名搜尋、分段載入條、代碼解碼（縮短）。
- **§6.10**：環邊微型資料面板、每拍加法混色光束（`BlendMode.Plus`）、「停頓 → 衝刺 → 回彈」、深底黃路地圖、獨立 60 格時間軸列（併入刻度環）、沿弧斜角磚（改平面磚加下沉）、弧帶下方另起的開始按鈕（併入弧帶）、`clip` 裁切地圖成圓形（改遮罩）。
- **新增資料欄位**：`MockState.Running.routeFraction: Float?`，只有 `source == Route` 時非 null，由服務以 RouteWalker 已走時間 ÷ 總時間算出（循環時每圈歸零）。

#### 6.11.6 實作順序（每片單獨建置、上機驗收）

1. **Token 與元件遷移**：Color／Shape／Type／Motion token；加 Space Grotesk、刪 Orbitron；改 `EfPanel`、`EfButton`、`EfChip`、情境磚；刪 `Chamfer.kt`、`ScanlineBackground`。
   驗收：建置通過；`grep -r "ChamferShape\|Orbitron"` 為 0；每畫面截圖無切角、無藍調底色；功能不退化。
   **狀態（2026-12-03，分支 `v3/slice1-tokens`）**：完成，實機已安裝並截圖首頁、選點頁。與規格的差異：
   - 面板維持深色（`#252525`），淺色面板層移到第 4 片和子頁內容一起做，否則每個畫面的文字色要先全改一次。
   - 膠囊按鈕前導線 14→22dp（規格 16→28dp），讓兩個字的標籤放得進 120dp 寬的槽位。
   - `StatusCard` 改成圓角後暫留，第 3 片換成時鐘環時刪除；流光邊框跟著它一起刪。
   - 準心加深色描邊，在淺色與深色底圖上都看得見（第 3 片改深色地圖前也需要）。
   - 順手修復：Gradle 9 不再自動提供 JUnit Platform launcher，`:core:test` 原本跑不起來；補上後 65/65 通過。
2. **中樞放射導航與 `TopStrip`**：刪 `TabBar`；首頁選單磚（副板、下沉）；四個子頁加 `TopStrip`。
   驗收：實機造出 5 種狀態並截圖（撤銷權限、關定位、取消模擬位置 app、推送中、失敗）；點 `TopStrip` 與系統返回都回首頁。
   **狀態（2026-12-03）**：完成。首頁選單磚（副板、外側下沉 6dp、四個自繪圖示）與 `TopStrip` 已上機；設定從疊加層改成子頁，技術細節仍是疊加層。換頁用 120ms 淡出＋200ms 淡入橫移 12dp。HyperOS 擋程式模擬點擊，子頁截圖由使用者手動提供（2026-12-03）：四個子頁的 `TopStrip` 都正確，推送中顯示綠燈「推送中 · 標記正常」與次數；Pending／Failed 兩種狀態未截到。「需注意」橘點沒有觸發規則，未實作。
3. **地圖樣式、遮罩、刻度環、弧帶、讀數格**：`MapStyleLoader` 重新著色；琥珀 GeoJSON 圖層；首頁完整版面；首頁 → 選點遮罩轉場。
   驗收：log 顯示刪除與重新著色的圖層數；刻度環每秒一格、推送時亮格；人為停掉推送迴圈後出現 ≥ 2 格空缺；螢幕關閉或 `ON_STOP` 時 `dumpsys gfxinfo` 幀數不再增加；360dp 寬下環縮小仍完整。
   **狀態（2026-12-03）**：完成，實機（高階測試機，400dp 寬、系統字級 1.25）已安裝並截圖。驗收逐項：
   - PASS：log `style rewritten: 111 -> 99 layers, 17 labels native-only, 8 sprite/pattern layers dropped, 99 recoloured`（liberty）。
   - PASS：刻度環每秒一格、推送時亮格（相隔 4 秒的兩張推送中截圖：掃描頭前進，身後亮成檸檬色，UP 讀數同步走）。
   - PASS：人為停掉推送迴圈 5 秒（debug 版 `MainActivity` 的 `--es debug stall`，見下），掃描頭照走，身後留下一段沒有刻度的空缺。「≥ 2 秒才算空缺」另有 `core` 的 `PushRingTest` 8 項單元測試。
   - PASS：鎖屏熄螢幕、推送照常（probe 第 10、20 次都 Verified）時，`dumpsys gfxinfo` 的 Total frames rendered 隔 10 秒仍是 6，沒有增加。
   - NOT_RUN：360dp 寬。要暫時改 `wm density`，使用者沒有明確同意，所以沒跑。版面上直徑取 min(寬 − 32dp, 剩餘高度 − 84dp)，弧帶寬度用的是 360dp 下推算的數字，但沒有截圖。
   - NOT_RUN：首頁 → 選點的遮罩放大轉場與返回時縮回。HyperOS 擋程式點擊，要使用者手動操作確認。

   與規格的差異：
   - 弧帶高 64dp × 系統字級（上限 1.6）。字級 1.25 時，64dp 的弓形區放不下標籤＋兩行 15sp 座標，經度會被弧邊切掉。標籤（9sp）併到緯度那一行；2dp 縫在中心右側 44dp，因為左邊要放 10 個字的經度，右邊只有一個動作。
   - 待授權與失敗時，整條弧帶都是那個動作（例如「▶ 授予定位權限」），不保留左側座標：右半塞不下六到八個中文字。原因文字顯示在燈號下方。
   - 環、線纜、讀數格整組在剩餘高度裡垂直置中。高度扣 84dp 給線纜與讀數格，所以 915dp 高的畫面上直徑由寬度決定。
   - 讀數格直接用淺色 `surface.light`，新增 `StuntColors.PanelLight`／`TextOnLight`／`TextOnLight2`。第 4 片換成可切換的 token。
   - 線纜是每格上緣中央 3 股 14dp 的直線；外側兩格的線碰不到環（平面一列放不出 12–16dp 長又都接到環的線）。
   - 地圖：沒有明確對應的 fill 一律 `#1D1D1D`，line 一律 `#474747`；raster 設 `raster-saturation: -1`；`fill-extrusion` 與帶 `fill-pattern`／`line-pattern` 的圖層依型別刪除，自訂樣式也適用。
   - 首頁與選點各有一個地圖，各自載入同一份改寫後的樣式；琥珀圖層（`MapLayers.kt`）兩邊都畫：首頁畫目前位置或目標，選點畫目標加目前位置；路線只在 `source == Route` 時畫，取自最後一次從路線頁開始的點列。
   - 選單磚「選點」與點地圖都走遮罩放大轉場。
   - 為了驗收加的 debug 入口：`am start -n dev.stuntloc/.MainActivity -f 0x20000000 --es debug start|stop|stall`。只在 `FLAG_DEBUGGABLE` 時生效；`stall` 讓推送迴圈跳過 5 秒，服務不停。HyperOS 會擋 `run-as` 發出的 `am`，所以由前景 Activity 代發。
   - 已知：首頁遮罩蓋住了地圖的 OSM 版權標示，選點頁仍有。`pushCount` 位數改變時（9→10），逐位滾動的截圖會殘留前一個數字的影子（`DigitRoll` 不處理長度變化）。
4. **`routeFraction`、子頁內容、開場頁、技術細節**：服務算 `routeFraction`；路線進度條與首頁「路線 · NN%」；情境卡；設定深色列；開場頁新版面；字體授權節。
   **使用者追加（2026-12-03）**：顏色要能切深色模式。淺色面板層（`surface.light`＋`text.onLight*`）做成一組可換的 token：「淺色面板」（預設，終末地式）與「全深色」兩種，設定頁加切換，預設跟隨系統深色模式。黃色、狀態色、地圖不隨模式改變。
   驗收：跑路線兩處百分比同步；開場頁字級 1.0 一屏放得下、1.3 時主按鈕仍可按；OFL 全文可展開。
   **狀態（2026-12-03）**：完成，實機（字級 1.25）由使用者截圖驗收。驗收逐項：
   - PASS：路線推送中，首頁 SOURCE「路線 5%」，約 2 秒後路線頁進度條 11%（100 km/h、0.97 km 測試路線每秒約 +2.9%）。兩處讀同一個 `MockState.Running.routeFraction`。
   - PASS：OFL 全文可在技術細節頁展開（Space Grotesk 截圖）。
   - PASS：開場頁在字級 1.25 一屏放得下，主按鈕固定在面板底部。
   - NOT_RUN：字級 1.0 與 1.3。要改系統字級，使用者沒有同意，沒跑。
   - PASS：淺色面板與全深色兩種模式都上機截圖；設定頁三段切換即時生效，預設跟隨系統（手機是深色模式，所以預設就是全深色）。
   與規格的差異：
   - 面板 token 是 `Ink`（fill／line／text／text2／light）：`OnLight`（`#E6E5E3`／`#BDBCBA`／`#141414`／`#5C5C5C`）與 `OnDarkPanel`（`surface.row` `#2B2C2E` 底，比深色標題列亮一階）。`LocalPanelInk` 是設定選的樣式，`LocalInk` 是目前所在的表面，由 `EfPanel` 提供給內容。
   - `EfPanel` 一律有深色標題列（檸檬豎條、解碼代碼、中文標題、右側編號），檸檬只出現在深色上。`EfButton.Secondary` 在淺色面板上自動變成 `#252525` 實心（規格的 `Dark` 膠囊），深色上維持外框。
   - 首頁讀數格寫「路線 14%」而不是「路線 · 58%」：字級 1.25 時兩位數會被切掉。
   - 情境卡的 8 格小弧是 4 分之 1 圓弧、隨推送次數逐格亮，不是時鐘弧。
   - OFL 檔不是放在 `assets/licenses/`，而是用 Variant API 把 repo 根目錄的 `licenses/` 當成 assets 來源（`assets/OFL-*.txt`），只存一份。
   - 開場頁移除危險斜紋帶，`hazardStripes` 已刪。
   順手修掉（實機抓到）：**GPX 在手機上一律讀不了**。Android 的 `DocumentBuilderFactory` 對 `disallow-doctype-decl` 等 Xerces 專用 feature 與 `setXIncludeAware` 都會丟例外，JVM 測試用 Xerces 所以沒抓到。改成自己先掃 DOCTYPE（UTF-8、UTF-16 兩種位元組順序），Xerces 設定改成「支援才設」；用 `app_process` 對已安裝 APK 驗證：測試 GPX 讀出 7 點、含 DOCTYPE 的檔被拒。同時修 STL-22：`readNBytes`（API 33）改成 core 的 `readAtMost`。
   已知：離開路線頁後匯入的路線清單會消失（存在頁面狀態裡），推送不受影響。
5. **動效收尾**：6.11.4 全部事件型動效。
   驗收：動畫時長縮放＝0 時全部直接跳到結果；Macrobenchmark 或 Perfetto 量首頁推送中幀時間，超標照砍除順序處理並記錄數字。

#### 6.11.7 未驗證（需上機確認）

- Space Grotesk 是否有 `tnum`，與系統黑體混排基線是否對齊。
- `pushCount` 到達時間的抖動：「只缺 1 秒不顯示空缺」的寬限夠不夠。
- Compose 遮罩疊在 MapLibre SurfaceView 上的合成成本；相機 padding 能否讓定位點落在可見區中心。
- 灰階地圖戶外強光可讀性；次要道路 1.9:1 是否太淡（必要時提到 `#4D4D4D`）。
- 非 liberty 自訂樣式重新著色後的效果；失敗要退回原樣式（現有機制）。
- AMOLED 上檸檬與琥珀能否區分。
- 刻度環＋逐位滾動的實際耗電（§6.8「要自己量的」）。
- 環直徑公式在小螢幕與分割視窗下的表現。
- 動效無原作影片佐證；日後找到證據要校正。

### 6.12 第四版：霓虹琥珀拇指弧（2026-12-06）

> 取代 §6.11 的色彩、形狀、字體、首頁與元件外觀（作廢明細見 6.12.6）。§6.8 的兩條鐵律、狀態機、所有停止入口與 isMock 標記規則不變。風格參考是使用者提供的遊戲截圖（第三方圖，只作內部參考，不進 repo）：暖黑底、琥珀霓虹光暈、45° 斜格、切角面板、方格儀表、紅色警示。版面是使用者從八個草案中選的「H 拇指弧」，並要求上下兩區不要佔太多高度、圓點只放推送脈衝、不加扇形或其他裝飾。

#### 6.12.1 Token

| 名稱 | 色值 | 用途 |
|---|---|---|
| `Background` | `#0A0805` | 頁面底色 |
| `Surface` / `Row` | `#120E07` / `#1A1409` | 面板、讀數格、列 |
| `GridLine` | `#3D3015` | 分隔線 |
| `TextPrimary` / `TextSecondary` | `#FFE7B0` / `#A88A4A` | 主／次字（次字對底色 6.1:1） |
| `Brand` = `Content` | `#FFD25A` | 霓虹線、主操作、我方地圖圖層 |
| `OnBrand` | `#0A0805` | 琥珀底上的字 |
| `NeonDim` | `#8A6A1F` | 次要霓虹線、未亮的儀表格 |
| `Running` / `Pending` / `Failed` / `Idle` | `#00E5A0` / `#F97300` / `#FF3B30` / `#5C5C5C` | 狀態色，沿用 |

- 形狀：面板 `CutCornerShape(8dp)`；小元件（按鈕、分段、標籤、鍵）5dp；讀數格 5dp；主鍵是半八角（上兩角切 22dp、下緣平）。全 app 不再有圓角矩形。
- 霓虹：`Neon.kt` 的 `neonOutline`（1.5dp 線＋6dp `BlurMaskFilter` 光暈，55% 不透明）與 `neonFill`；每個尺寸只建一次 path。會逐格重畫的內容（數字滾動、脈衝）放在自己的 `graphicsLayer`，不讓外框光暈跟著重錄。
- 設定「光暈強度」：標準／低（低＝不畫光暈，給戶外強光）。取代「淺色面板」設定；DataStore 鍵 `glow_level`，舊的 `panel_mode` 直接忽略（升級的人不會看到「設定已重設」）。
- 字體：拉丁標題與大數字改 Oxanium（OFL，可變 200–800，用 500／600），取代 Space Grotesk；JetBrains Mono 不變。

#### 6.12.2 首頁（412×915dp）

- **上方 HUD（約 100dp）**：切角狀態板（狀態燈＋狀態字＋isMock token，右側 SRC 來源）；下排三格 PUSH（右上 8 格秒表）、ACC、UP。
- **地圖區**：全螢幕地圖，正中一個琥珀圓點（半徑 6dp、深色描邊、靜態光暈）。每收到一次推送放出一圈（900ms，6→44dp，淡出）；減少動態時不放圈。圓點下方是座標標籤（推送中為「最新座標」，否則「目標」）。點地圖任何處開選點；兩指縮放地圖（2026-12-16 使用者回報「首頁地圖不能放大縮小」）：只開放縮放、不開放拖曳，maplibre-compose 在不能拖曳時以畫面中心（即圓點）為縮放中心，所以點不會跑掉；推送更新相機時保留使用者的縮放級數，縮放手勢進行中不打斷、結束後再套用最新的點。只在首頁顯示時開放；精簡版面（整頁一個捲動欄，觸控到不了地圖）維持點一下進選點頁、不能縮放。相機用 padding 把顯示點放在圓點位置。首頁地圖不再畫點圖層，點由這層疊加畫。
- **警示**：需要授權／失敗／背景受限／通知關閉，以左緣斜紋警示卡疊在地圖區頂部，不改變圓點位置；閒置時只有一行 quip。
- **下方拇指弧（約 168dp）**：主鍵在底部正中（寬 = 螢幕寬 ×0.34，夾在 120–148dp；高 64dp；距底 10dp）。四個 64dp 鍵在半徑 `主鍵寬/2 + 32 + 24dp` 的圓上：外側兩鍵與主鍵同高、在主鍵兩側 24dp；內側兩鍵在同一圓上、比主鍵高出 24dp 的位置（約 41–49°，依螢幕寬）。每個鍵的觸控框離主鍵至少 24dp，拇指找別的鍵不會誤按停止。整區高約 168dp。弧後一條 `NeonDim` 1dp 導引線。
- **主鍵**：開始＝亮琥珀實心；可停止時＝深底＋2dp 紅線＋紅字；停止中＝灰色停用；需要授權或失敗時＝該修正動作（亮琥珀）。
- **緊湊模式**（高 <600dp、寬 <352dp 或字級 >1.3）：整頁一欄可捲動，地圖窗 200dp，主鍵全寬，四鍵 2×2。

#### 6.12.3 PUSH 秒表

用 `PushRing` 的最近 8 秒，舊到新：有推送＝琥珀實心、連續 ≥2 秒沒推送＝紅色實心、其他（沒在看或單秒空檔）＝`NeonDim` 空心框。只在推送中、`RESUMED`、沒被覆蓋時每秒走一格。

#### 6.12.4 子頁

- 頂列：`«` ＋頁名（Oxanium），右側迷你狀態（燈＋字＋推送數），下緣一條琥珀霓虹線。整列可點回首頁。
- 底列：推送中時，停止鍵用與首頁主鍵相同的半八角、相同位置與尺寸；回首頁鍵是切角霓虹鍵，在停止鍵左側（間距 ≥20dp），沒有停止鍵時置中。
- `EfButton`：Primary 亮琥珀、Secondary 深底琥珀線、Disabled 灰線無光暈。`EfSegmented`：選中格亮琥珀、其他深底 `NeonDim` 線。路線進度改成方格。

#### 6.12.5 地圖底圖（琥珀暗色）

| 圖層 | 色值 |
|---|---|
| background | `#0E0B06` |
| water（面與線） | `#060504` |
| landcover、park | `#15120A` |
| building（面／外框） | `#2A2113` / `#3F3219`（2026-12-16 由 `#1C160C` / `#2A2112` 調亮，issue #19）。liberty 的平面 `building` 層 `maxzoom` 14、之上交給已刪除的 `building-3d`，所以 app 的 z16 原本完全沒有建築；改寫時拿掉平面層的 `maxzoom` |
| 其他面 | `#120F08` |
| 道路外框（casing） | `#0A0805` |
| 主要道路 | `#9A7628` |
| 次要道路、步道 | `#4E3E1C` |
| 鐵路 | `#3A2E16` |
| 行政界 | `#6B5428` |
| 地名：城市以上／其他地名／其他標籤 | `#F2D9A0` / `#C9AE74` / `#9C8456`，halo `#0A0805` |
| raster | 去飽和（不著色） |

道路、地名、`poi_transit` 與 OSM 標示照舊保留；我方路線（琥珀 3dp）比主要道路亮，分得開。

#### 6.12.6 作廢

§6.11 的環形錶盤（金屬外殼與 AGSL 拉絲、60 格時鐘環與掃描頭、纜線、琥珀弧帶）、淺灰金屬選單磚、`surface.light` 淺色面板與其設定、膠囊按鈕、Space Grotesk、灰階地圖色表。

#### 6.12.7 未驗證（需上機確認）

- 實機視覺：HUD、拇指弧、子頁底列在高階測試機與 360dp 寬機型的比例。
- `BlurMaskFilter` 光暈在實機的繪製成本；「低」在戶外強光的可讀性。
- 琥珀暗色地圖上次要道路與地名的對比。
- TalkBack 在拇指弧的朗讀順序：已用 `traversalIndex` 指定為主鍵 → 選點 → 路線 → 情境 → 設定，實機未聽過。

## 7. 地圖與 tile

### 選定

| 項目 | 選擇 | 版本 |
|---|---|---|
| 地圖 | MapLibre 官方 Compose wrapper | `org.maplibre.compose:maplibre-compose:0.20.0` |
| Runtime | OpenGL（二選一，必須同版號） | `org.maplibre.compose:maplibre-compose-runtime-opengl-android:0.20.0` |
| Tile | OpenFreeMap | `https://tiles.openfreemap.org/styles/liberty` |
| GPX | 自己用 `XmlPullParser` 解 | 不加依賴 |

License：wrapper BSD-3，MapLibre Native BSD-2。wrapper minSdk 24、Native 23，都低於本專案的 **31**，無衝突。

### 載入速度（2026-12-02 實測後修訂）

第一版選點地圖被反映「載入太慢」。量測結果：

| 項目 | 實測 |
|---|---|
| liberty style JSON | 0.33 s、43 KB |
| 每個中文字形檔（256 字一檔） | **0.35–0.5 s、約 200 KB** |
| liberty 標籤圖層 | 23 個，其中 20 個顯示 `name:latin` + 換行 + `name:nonlatin` |

台北的街道標籤會讓中文字分散到幾十個 Unicode 範圍，第一次開地圖就是好幾 MB 的字形下載。MapLibre 原生 SDK 的解法 `localIdeographFontFamily`（中日韓字用系統字型畫）**在 maplibre-compose 0.20 沒有開放**（它用自己的 mlnffi 引擎，`RenderOptions` 只有 fps / LOD / debug / projection）。

替代方案評估：CARTO `dark_all` 點陣底圖現在**強制 API key**，無 key 時回 2.5 KB 浮水印、每張 5.3 s，出局。

**採用**（使用者決定保留中文標籤）：app 下載 liberty style JSON 後在本地改寫，以 `BaseStyle.Json` 交給 MapLibre：

- **移除 `poi_r1` / `poi_r7` / `poi_r20`**：選點的 zoom 下三層 POI（商店、餐廳…）全部可見，是中文字種類最雜、字形範圍最分散的來源。保留 `poi_transit`（捷運站等，台灣最好認的地標）、道路名、地名
- **標籤只顯示中文**：原本 `name:latin` + 換行 + `name:nonlatin`，改為 `coalesce(name:nonlatin, name)`。對台灣使用者拼音那行沒有資訊量
- **移除 `natural_earth` 地形陰影點陣層**：少一批 tile 請求
- **地圖狀態提到 app 外層保留**：切分頁不重建，只有第一次載入要付代價
- 載入期間顯示分段進度條
- **樣式存在手機上**（2026-12-16，issue #19）：下載到的原始 style JSON 存進 app 的 cache 目錄（`map-style/`，以 URL 的 SHA-256 命名，最多 4 份）。冷啟動直接用存檔畫地圖，同時在背景重新下載、留給下次；只有第一次安裝後的首次開啟要等網路。存原始檔而不是改寫後的結果，app 更新改了配色時下一次開啟就生效。圖磚與字形由 MapLibre 自己的磁碟快取保存（預設上限 50 MB）

曾評估過「標籤只用 `name:latin`」（字形降到一兩個檔，最快），因使用者要中文而放棄。

### 為什麼不是 osmdroid

**已封存。** repo 轉 read-only，最後 release 6.1.20 是 2024-08，公告明寫不再更新。而且沒有 Compose 支援、只支援 raster、預設指向 OSM 官方 tile server（下面說為什麼不行）。

### 為什麼 Compose wrapper 而不是自己包 AndroidView

wrapper 是官方 org 維護、今天還有 push、原生就有點擊座標回呼和 GeoJSON 線圖層 — 剛好就是我們要的「選點 + 畫線」兩件事，不多不少。

代價是 **Android 平台標 Beta**，README 明講 minor release 可能 breaking。

接受這個風險的理由：版本釘死就不會被動升級，而且 `map/MapPicker.kt` 是唯一碰地圖 SDK 的檔案。真的被 API 變動咬到，退路是改這一個檔，換成 `org.maplibre.gl:android-sdk:13.8.0` + `AndroidView` 包 `MapView`（底層同一個引擎，tile 設定完全不變）。

為一個檔案的風險預先付出 40 行 lifecycle boilerplate 不划算 — 那筆錢可以之後再付。

> **依賴陷阱**：`android-sdk` 的 maven-metadata 裡 `<latest>` 是 `2026.11.2-globe`，那是另一條 globe preview 線，不是 stable。不要讓任何工具自動抓 latest。

### 為什麼 tile 不預設指向 OSM 官方

OSM 的 [tile usage policy](https://operations.osmfoundation.org/policies/tiles/) 禁止 bulk download 與 prefetch、**明文不允許離線使用**、要求自訂 User-Agent（不能用 library 預設）、而且 best-effort 無 SLA。開源 app 一旦有流量就會被封。

OpenFreeMap 是唯一確認「免註冊、免 key、無請求上限、允許商用」的選項，向量 style 與 MapLibre 原生相容，attribution 自動帶入。

但它靠捐款、沒有 SLA ——所以 **style URL 做成設定值**，放在設定頁，使用者可以換成自己的或 MapTiler 之類有 key 的服務。預設值不該是單點故障。

### AndroidView 退路的注意事項（備而不用）

若日後換回自己包 `MapView`：

- `MapView` 必須在 `AndroidView` 的 `factory` 裡建立（只呼叫一次），不要用 `remember` 存在外面
- 七個 lifecycle callback 全部要轉接：`onStart` `onResume` `onPause` `onStop` `onLowMemory` `onDestroy` `onSaveInstanceState`
- 用 `DisposableEffect` + `LifecycleEventObserver`，`onDispose` 裡呼叫 `onDestroy`
- 漏掉 `onDestroy` / `onLowMemory` 是這個 SDK 最常見的 leak 與 GL 資源流失來源

### GPX 為什麼自己解

`ticofab/android-gpx-parser` 作者公告停止維護；`io.jenetics:jpx` 活躍但**需要 Java 25**，Android 這邊要自訂 XML provider，不合適。

而我們需要的只有 `trkpt` 的 `lat` / `lon`（GPX 1.1 規格裡其他欄位全是 optional）加上可選的 `ele`。數十行的事，不值得為此加依賴。

### 用 DOM 而不是 XmlPullParser（實作時改的）

原本規劃用 `XmlPullParser`。實作時改成 `javax.xml.parsers`（DOM），理由是**可測試性**：

DOM 在 Android 和純 JVM 上都內建，所以 parser 不需要注入 parser 實例、不需要測試專用的 XML 依賴，在開發機上就能直接跑 JUnit 驗證。`XmlPullParser` 要在 JVM 上測得先拉 kxml2，或把 parser 當參數注入——那是為了繞過測試障礙而扭曲 API。

代價是 DOM 把整份文件放進記憶體。所以有 `MAX_BYTES = 16 MB` 上限：十萬點的軌跡遠低於 10 MB，超過這個數的不是路線，就是想用 DOM 樹耗盡記憶體。

> **安全（已測）**：`DocumentBuilderFactory` 要明確關掉 DOCTYPE —
> `disallow-doctype-decl = true` 直接拒絕任何 DOCTYPE，一次關掉 XXE 和 billion-laughs。
> 外部實體兩個 feature 也關、`isExpandEntityReferences = false`。
> jpx 4.0.2 剛修過一個 XXE，就是這個類別的問題。
> `GpxParserTest` 有一個測試餵進 `<!ENTITY xxe SYSTEM "file:///etc/passwd">`，斷言它被拒絕。
>
> 另外 `isNamespaceAware = true` + `getElementsByTagNameNS("*", name)`：
> 讓有前綴（`gpx:trkpt`）和沒前綴的檔案走同一條路徑，兩種都有測試。

---

## 8. 測試

### 實作狀態（2026-12-02）

`core` 模組已實作並驗證：**54 個測試全綠**，Kotlin 2.4.21 + JUnit 6.1.3，JVM 上跑，不需要模擬器或 Android SDK。

> 其中兩個測試是寫 UI 時才補的。`LatLng.format` 原本用 `"%.6f".format()`，走的是預設 locale——在逗號小數點的語系下會輸出 `25,033000`，而 `parse` 會對著那個逗號切開並拒絕，往返直接壞掉。原本的測試沒抓到，因為 JVM 預設 locale 剛好是 ROOT。已改用 `Locale.ROOT`，並補了一個把 locale 設成 `GERMANY` 的測試——那正是原本實作會失敗的那一條。座標是資料不是散文。

```
core/src/main/kotlin/dev/stuntloc/
  geo/LatLng.kt          座標 + 寬鬆的 parse（吃使用者貼上的各種格式，不丟例外）
  geo/Haversine.kt       球面距離
  geo/Interpolator.kt    slerp + RouteWalker（依距離取樣）
  route/Gpx.kt           GpxPoint / GpxTrack
  route/GpxParser.kt     DOM 解析，XXE 關閉，大小上限

./gradlew :core:test            編譯 + 跑 core 單元測試
```

`app` 模組**在本機用 Gradle 建置並裝上實機驗證**（2026-12-02）：`tools/build-apk.sh`，Gradle 9.7.0 + AGP 9.5.3；記憶體吃緊的主機可用 `STUNTLOC_RUNNER` 經排隊工具執行。

建置環境的三個坑（細節在 `build-apk.sh` 註解）：

- **aapt2**：AGP 從 Maven 抓的是 x86-64，aarch64 主機要另備原生 aapt2，用 `STUNTLOC_AAPT2` 指給 `build-apk.sh`。Debian 的 aapt2 2.19 讀不了 API 37 資源表，要 2.20 以上。若它要的函式庫比系統上的新，把 aapt2 和那幾個函式庫**只解壓不安裝**到獨立目錄、用 wrapper 設 `LD_LIBRARY_PATH`，不要為它升級系統函式庫。
- **compileSdk 37.2**：Compose 1.13 整串與 MapLibre Compose 都要求 ≥37。targetSdk 維持 36。
- **AGP 9 內建 Kotlin**：不能再套 `org.jetbrains.kotlin.android`。

安裝要開啟開發人員選項的「**透過 USB 安裝**」，否則 HyperOS 回 `INSTALL_FAILED_USER_RESTRICTED`。

### 實機驗證結果

| 項目 | 結果 |
|---|---|
| 模擬位置授權（`appops set dev.stuntloc android:mock_location allow`） | `deny → allow`，不需要「安全設定」 |
| 前景服務 | `isForeground=true`，`types=0x8`（location） |
| gps / network test provider | 皆 `[mock]`，座標 `25.033900, 121.564500`，`hAcc=5.0` |
| 推送節奏（60 秒、20 次取樣） | 最大空檔 972 ms，0 次超過 1.5 秒 |
| 螢幕關閉時 | 照樣每秒推送（wakelock `ACQ ... LONG`） |
| 按通知上的「停止」 | 服務 0、通知 0、wakelock 0、test provider override 移除；`onDestroy` 之後無任何通知貼出 |
| STL-01～04 修正後（244e06e，2026-12-03） | 使用者按開始：probe 第 0、10 次都 `Verified`，每秒一筆；約 12 秒後按停止，`push loop cancelled` 後 gps／network override 都移除，沒有 `Failed`。本輪沒有切到其他 App（背景推送已在 §8 bug 6 驗證）。logcat 裡的 `ForegroundServiceDidNotStartInTimeException` 都早於這版安裝 |
| M1（STL-05～12）實機驗收（3490751，2026-12-03） | 正常啟停：`isForeground=true`、`types=0x8`、`gps`/`network` 皆 `[mock]`、probe `Verified`、每秒一筆；停止後服務／通知／wakelock／mock override 全清。快速連送兩次 `start` 再 `stop`（STL-05/08）：舊 loop 乾淨取消由新 loop 接手，無重疊推送與殘留。`am force-stop`（STL-11）：wakelock 由系統釋放，但 `gps`/`network [mock]` 確實殘留；重開 App 後 `StuntLocApp.onCreate` 的 `removeLeftovers()` 將兩者清除、恢復真實 provider 且無清理錯誤。`NOT_RUN`：撤銷 `appops`／`POST_NOTIFICATIONS`（未擅改使用者權限設定） |

### 實機抓到並修掉的 bug

1. **首次點「開始」閃退**：`startForegroundService()` 啟動的服務必須呼叫 `startForeground()`，但沒權限時又不能呼叫。閘門改到 Activity 先檢查。
2. **從設定回來仍卡在閘門畫面**：閘門狀態只在按下時寫一次。`onResume` 重新檢查，閘門已解除就接著開始推送。（2026-12-06）按下開始時，擋住的閘門直接打開對應畫面：權限對話框、定位設定，或開發人員選項（附 `:settings:fragment_args_key=mock_location_app`，AOSP 系設定會標亮那一列）。每按一次開始，每個閘門只自動打開一次；回來仍未解除就停在閘門卡，不會反覆彈回設定。
3. **推送一筆後停住，服務和通知卻還在**：迴圈移出主執行緒，加 `PARTIAL_WAKE_LOCK`，迴圈的每一種結束方式都記 log。**根因未完全查明**：trace 顯示一次 `delay(1000)` 實際睡了 20 秒，代表整個行程被 HyperOS 暫停過；兩項修改同時上，無法分辨是哪一個讓它恢復穩定。建議把 app 省電策略設為「無限制」。
4. **probe 對固定座標失明**：只比座標不比新鮮度，讀回舊資料也判「已驗證」。改為要求讀回的 `elapsedRealtimeNanos` 不早於這次推送。
5. **停止後留下滑不掉的通知**：迴圈移到 `Dispatchers.Default` 後與 `onDestroy` 平行執行，迴圈在 `onDestroy` 之後 215 ms 又貼了一則（`ONGOING` 但非前景服務）。協程取消只在暫停點生效，`notify()` 不是暫停點。改為「發布狀態＋通知」與「標記停止」共用一把鎖，`onDestroy` 另外主動撤掉通知。
6. **切到其他 App 後推送停止，其他 App 收不到位置**（2026-12-03，使用者回報「所有 app 都沒偵測到位置」）：`dumpsys power` 顯示 `'stuntloc:push' DISABLED`，最後一筆模擬位置停在 App 退到背景那一刻（00:49:58），服務仍是前景服務、行程沒被凍結（`isFrozen=false`）。HyperOS 對沒有電池最佳化豁免的 App 停用 wake lock，迴圈的 `delay()` 不再醒來。修正：申請 `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`，首頁在 `isIgnoringBatteryOptimizations == false` 時常駐警告與「允許背景執行」按鈕（系統對話框）。**已驗證**（2026-12-03）：系統對話框的豁免就夠了，`deviceidle whitelist` 出現 `user,dev.stuntloc`，wake lock 不再 DISABLED；切到 Google 地圖時 last mock location 仍每秒更新。新問題：Google 地圖在真實位置與模擬位置之間來回跳（見下一條）。
7. **行程被殺後模擬 provider 殘留**：重裝 App 殺掉舊行程，`onDestroy` 沒跑，`dumpsys location` 仍顯示 `gps provider [mock]`／`network provider [mock]` 屬於 dev.stuntloc，所有 App 的 GPS 卡在最後一個假座標。系統不會自動移除。修正：`Application.onCreate` 呼叫 `MockEngine.removeLeftovers()`。已驗證：安裝後殘留 2 個，開 App 後恢復成真實 provider。限制：要等使用者下次打開 App 才會清掉。

### 未驗證

- 長時間（30 分鐘以上）螢幕關閉的推送穩定性，目前只量了 60 秒
- 行程被直接殺掉（不經 `onDestroy`）時 test provider 會不會殘留
- Google 地圖會不會跟著跳：它用 Play 服務的融合定位，實測時 Wi-Fi / 基地台仍在報真實位置

```
app/src/main/kotlin/dev/stuntloc/
  MainActivity.kt / StuntLocApp.kt   骨架畫面 + 通知頻道
  ui/theme/                          Color / Type / Shape / Motion / Theme
  mock/MockState.kt                  狀態機 + MockStateHolder
  mock/MockEngine.kt                 addTestProvider / push / stop
  mock/MockProbe.kt                  推一筆讀回來驗證
  mock/MockService.kt                FGS + coroutine 推送迴圈
  ui/HomeScreen.kt                   狀態畫面，閘門狀態各自帶一個修復動作
  ui/components/StatusCard.kt        環形裁切 + 旋轉漸層 + 取景框角刻度
  ui/components/FlagIndicator.kt     呼吸光，綠燈
  ui/components/DigitRoll.kt         逐位數字滾動
  ui/components/ScanlineBackground.kt 網格快取 + 掃描線
  ui/components/Hairline.kt          細線 + 端點刻度
```

### 流光邊框的做法

不能旋轉邊框路徑——圓角矩形轉起來會整個歪掉。做法是**裁切成環形區域，再在裡面旋轉一個超大的 sweep gradient 矩形**：

```
outer 圓角矩形 Path
inner 圓角矩形 Path（內縮一個筆寬）
ring = Path().op(outer, inner, Difference)   ← 環形，可當 clip

onDrawBehind {
    clipPath(ring) { rotate(angle) { drawRect(sweepBrush, 超大尺寸) } }
}
```

框架不動，只有光在跑。`sweepGradient` 的 `center` 必須明寫成 `size.center`——不指定時它以繪製區為中心，而裁切之後那不是卡片的視覺中心。

兩條鐵律在三個元件上都成立，可以用 grep 驗：所有動畫值讀取點（`sweep.value`、`glow?.value`、`scanline?.value`）都在 draw lambda 內，`drawWithCache` 的 build 區塊只放 Path 與 Brush 的建構。

已做的靜態檢查：XML 全部 well-formed、`R.string` 引用與定義完全對應、manifest 宣告的三個類別都存在、字體檔名符合官方要求、所有 Maven 座標都打過 HTTP 確認 200。

### 實作時定下的三件事

**固定座標與路線回放是同一條路徑。** 固定點就是「單點路線、速度 0」——`RouteWalker` 單點時永遠回傳那個點，所以服務裡沒有 if/else 分支，而且走的是已經有測試的那段程式。

**probe 就是那次推送，不是額外一次。** `MockProbe.verify()` 推的是呼叫端本來就要推的座標。用獨立的探測座標會讓裝置瞬間跳到一個沒人要求的地方。

**`MockEngine.stop()` 必須在每條離開路徑上執行。** test provider 留著沒移除會把裝置的 GPS 凍在最後那個假座標上，其他 app 全部跟著讀到——這是這支工具能造成的最嚴重後果，而且完全看不見。

**`core` 是獨立的純 Kotlin 模組，不是 `app/` 底下的套件。** 這是實作時的偏離：分成獨立模組才能在沒有 Android SDK 的機器上編譯和測試，否則「純邏輯可在 JVM 測試」只是紙上承諾。`app/` 之後依賴 `core`。

兩個實作決定值得記：

- **`RouteWalker` 不碰時間。** 介面是 `positionAt(metres)`，呼叫端自己算 `elapsedSeconds * speedMps`，loop 用 `% totalMetres`。把時間留在外面，整個類別就是純函數。
- **用 slerp 而不是線性內插 lat/lon。** 線性內插跨 180 度經線時會往反方向繞地球，要特別處理；slerp 走 3D 單位向量，不需要特例。測試有一條就是測這個（`(0,179)` 到 `(0,-179)` 的中點必須落在 ±180，不是 0）。

### JUnit（JVM，不用模擬器）

```
HaversineTest
  - 已知兩點距離（台北車站 → 台北 101，約 2.1 km）
  - 同點 = 0
  - 跨 180 度經線
  - 南北極附近

InterpolatorTest
  - 兩點間依速度插值，步數正確
  - 速度 0 不會無限迴圈
  - 終點不超過目標點

GpxParserTest
  - 標準 GPX 1.1
  - 缺 lat/lon 的 trkpt（應該跳過，不是炸掉）
  - 空檔案
  - 不是 GPX 的 XML
```

### 手動（真機）

```
- probe 在「沒選為 mock app」時正確回報
- probe 在「選了別的 app」時正確回報
- FGS 在螢幕關閉 30 分鐘後仍在推送（HyperOS 電池優化驗證）
- 推送中切到 Google 地圖等其他 App，`dumpsys location` 的 last mock location 持續每秒更新
- 停止推送後 remove-test-provider 確實清掉（導航不會卡在假座標）
- 其他 app 讀到的位置 isMock() == true
```

### 效能（Macrobenchmark / Perfetto）

```
- 三條無限動畫同時跑的 frame timing 與耗電
- 螢幕關閉後動畫是否真的停止前進（§6.8 的間接證據要實測）
- 系統「動畫時長縮放 = 0」時 InfiniteTransition 的行為
- 掃描線多條 drawLine vs 單一 shader 的成本差
```

這一組測完才決定 §6.7 那個砍除順序要不要動手。

最後一項用一支 20 行的驗證 app 測，或直接用你的定位簽到專題當測試對象 —
兩邊剛好互為測試治具。

---

## 9. 未驗證項目

- HyperOS OS3.0 對 mock location app 有沒有額外限制（要等 app 裝起來才測得到）
- OS3.0 的電池優化會不會殺掉長跑的 FGS
- AppOps 被拒時實際是丟 exception 還是靜默返回（所以 probe 設計成同時處理兩種）
- MapLibre Compose wrapper 0.20.0 在 API 36 的實際行為（標 Beta，未實測）
- OpenFreeMap 的長期可用性（捐款營運、無 SLA，所以 style URL 做成設定值）
- 三條無限動畫同時跑的耗電成本（官方無數字，§6.8）
- 背景時無限動畫是否真的暫停（只有 AOSP commit 的間接證據）
- `dropShadow` / `LayerOutsets` 的最低 API level

## 10. 已知的環境限制

`cmd location` 的 script 路線在裝置上的一般 App 環境（例如終端機 App 或其中的 Linux 容器）裡**不可用**。

實測：`/proc/self/status` 的 `Uid` 是 10365（終端機 App 的 UID），
`cmd location` 回 exit 255 無輸出，`cmd appops` 直接丟
`SecurityException: Permission Denial: from uid=10365`。

binder 本身是通的（`cmd -l` 列出 558 個服務），所以不是環境問題，
是 `cmd` 要求 shell UID (2000) 或真 root。容器裡的 root 是模擬出來的，不算。

這也是為什麼要做 app 而不是 script：app 走 `addTestProvider`，
閘門是使用者在開發者選項授權的 AppOps，不需要 shell UID。

### Google 地圖在真實與模擬位置之間來回跳（2026-12-03，不修）

推送中切到 Google 地圖：先顯示模擬位置 7–10 秒，跳回真實位置，再跳回模擬，重複約三次後停在模擬位置；30–40 秒後再來一輪。`dumpsys location` 顯示 gps／network 兩個 provider 都是本工具的 mock、每秒更新；Google 地圖約每 57 秒重新註冊一次定位請求，與週期吻合。

推測（未證實）：真實位置來自 Google Play 服務融合定位自己的 Wi-Fi／基地台定位（「Google 定位精確度」），它不經過 LocationManager 的 network provider，test provider 蓋不到。驗證方法是關掉「Google 定位精確度」再看；在使用者的裝置上關掉後 Google 地圖不給用，所以沒有驗證。

不修的理由：要讓融合定位只吃模擬位置，得加 Google Play 服務定位程式庫並呼叫 `FusedLocationProviderClient.setMockMode`。那是閉源依賴，與「開源、只走 Android 公開 API」的定位衝突，使用者決定維持現狀。只用 `LocationManager` 讀位置的 App 不受影響。
