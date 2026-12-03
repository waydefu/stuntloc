# StuntLoc V3 直式主控台：UI／UX 第六輪審查與設計交付規格

日期：2026-12-03（Asia/Taipei）。產品基準：[c7c59a5146ff4d323578db5b681db430b05ce36d](https://github.com/waydefu/stuntloc/commit/c7c59a5146ff4d323578db5b681db430b05ce36d)。本文件承接 [V3 動效研究](2026-12-03-endfield-uiux-motion-research.md)、[第四輪規格補遺](2026-12-03-round4-cross-review.md) 及 [第五輪技術審查](2026-12-03-round5-technical-validation.md)。僅為文件與設計規格，不修改功能、未完成 Compose 實作、未實機渲染或逐幀量測。保持 Android mock 標記、明確授權、停止權與真實診斷；僅限自有或授權定位測試。

## 1. 設計決策與證據

使用者提供三張終末地主選單參考：前兩張為同類早期主盤構圖，其中第一張有早期版本免責標示；第三張為另一種中文介面構圖，確切版本與平台未確認。圖中可直接觀察：中央圓形地圖、分段外環、地形輪廓、明暗圖層、左右淺灰功能板、連接線、黃色區域及底部模式板。靜態畫面不能證明動畫參數、原作渲染技術或交互細節。

同一輪對話已產出橫式及直式 StuntLoc 原創概念圖；使用者對直式版本回覆「可以，但按鈕不用這麼多」。此為視覺方向認可與減少入口的明確要求，不表示認可圖上所有數據、功能、文案、尺寸或動效。概念圖與原作參考未附加到公開 repository；以下文字及結構示意為可實作的自包含設計規格。

設計方向：保留中央大型地圖儀表、深灰空間、淺色工業設備面板、適量疊層與黃黑強調，達到使用者提供的畫面完成度；不照搬遊戲素材、品牌、圖示或不適合手機的橫式布局。直式優先，橫式只是適應性變體。用版面、資訊關係和材質建立工業感，不以光效堆疊代替 UX。

## 2. UI 問題清單（U01–U15）

U01–U14 依現行程式與先前研究彙整；U15 是使用者回報的導航人體工學問題，適用於 V3 設計驗收，尚未獨立重現該畫面。嚴重程度為 UX 設計建議，不與 STL 主缺陷計數相加；顯示與互動風險尚需實機確認。

| ID | 優先 | 問題 | 證據與關聯 | 設計驗收 |
|---|---|---|---|---|
| U01 | P1 | 首頁需要更清楚區分目前目標、測試意圖與實際狀態。 | [HomeScreen.kt L60–155](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/HomeScreen.kt#L60-L155)；D01/D10 | 不將目標資料或動畫當成已確認定位結果。 |
| U02 | P1 | 啟動中、停止中、未知與過期缺乏完整呈現。 | [MockState.kt L1–65](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockState.kt#L1-L65)；STL-07/32 | 狀態文字與實際生命週期一致，失敗不得顯示成功。 |
| U03 | P1 | 全域停止入口不足，子頁及警語可能遮住首頁控制。 | [StuntApp.kt L122–184](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/StuntApp.kt#L122-L184)；STL-33 | 所有運作中可見介面均有可辨識的停止入口；不等待動效。 |
| U04 | P1 | 搜尋結果、座標欄及地圖共用非捲動 Column，地圖可能被壓縮。 | [PickerScreen.kt L107–194](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/PickerScreen.kt#L107-L194)；R08 | 小視窗、鍵盤與放大文字下仍可操作。 |
| U05 | P1 | 「移過去」會直接呼叫儲存目標，與預覽/確認語意不一致；即時 savedName 不等於持久化成功。 | [PickerScreen.kt L87–91](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/PickerScreen.kt#L87-L91)、[PickerScreen.kt L162–166](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/PickerScreen.kt#L162-L166) | 預覽、確認、儲存成功可區分；錯誤不可假裝完成。 |
| U06 | P1 | 地圖樣式與 renderer 未有明確失敗狀態，MapState 非空不代表地圖已可用。 | [StuntApp.kt L104–116](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/StuntApp.kt#L104-L116)、[PickerScreen.kt L175–203](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/PickerScreen.kt#L175-L203)；STL-26/R13 | 載入、空白、錯誤與降級可區分；保留非地圖資料檢視。 |
| U07 | P2 | GPX 匯入缺少進度及明確來源標籤，錯誤可能保留舊資料。 | [RouteScreen.kt L78–112](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/RouteScreen.kt#L78-L112)；STL-18/T12 | 來源、狀態與顯示內容一致。 |
| U08 | P1 | 離開路線頁面可能遺失已匯入資料與選擇。 | [RouteScreen.kt L78–80](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/RouteScreen.kt#L78-L80)；STL-31 | 變更頁面不應意外消除使用者工作成果，明確說明保存策略。 |
| U09 | P1 | 情境輸入不合法仍顯示舊參數產生的可點擊項目。 | [ScenarioScreen.kt L68–98](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/ScenarioScreen.kt#L68-L98)；D09 | 無效資料不觸發未確認操作；預期與實際觀測分開。 |
| U10 | P1 | 情境卡的預期通過/拒絕不等於受測系統實際結果。 | [ScenarioScreen.kt L103–135](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/ScenarioScreen.kt#L103-L135) | 明確標示「預期」，不能呈現為實測已通過。 |
| U11 | P2 | 設定保存缺少成功、失敗及載入測試回饋。 | [SettingsScreen.kt L51–85](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/SettingsScreen.kt#L51-L85)；T06/07/09 | 明確區分編輯、儲存、錯誤與生效。 |
| U12 | P2 | 警語固定版面、大字體與橫向可能裁切。 | [WelcomeScreen.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/onboarding/WelcomeScreen.kt)；STL-34 | 內容完整可讀、可返回，運行中仍可停止。 |
| U13 | P2 | BackHandler 只處理設定/技術覆層；主工作區缺明確返回契約。 | [StuntApp.kt L95–119](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/StuntApp.kt#L95-L119)；R10 | Back 行為可預測，不使使用者意外離開工作。 |
| U14 | P2 | 自製 tab/chip 缺少完整 selected/group 語意。 | [StuntApp.kt L225–243](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/StuntApp.kt#L225-L243)、[EfChip.kt L25–44](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/components/EfChip.kt#L25-L44)；T10/R12 | 語意樹、焦點及 TalkBack 實測。 |

| U15 | P1 | 使用者回報：由首頁進入子頁後，返回首頁的按鈕移到左上角，直式單手操作難以觸及。 | 使用者回報（2026-12-03）；關聯 U13、UI-01、VQ04。 | 子頁底部固定可觸及的返回首頁控制，左右手皆可操作，不需要伸手到左上。 |

## 3. 精簡後的手機資訊架構（本輪提案）

直式概念圖原有頂部圖示列、兩排八張功能板及底部四張模式板，功能重複且缺少明顯停止控制。決策：只保留四個一級模組入口（選點、路線、情境、設定），主控台是預設首頁，不另設第五張首頁板；開始/停止是單獨主操作，不混入導航數量。子頁用一致的底部返回首頁控制（U15）回到首頁；左上角不得是唯一返回入口。這個四入口配置是依使用者「按鈕不用這麼多」提出的原創實作建議，尚未做使用者測試。

| 原概念圖元素 | 精簡決策 |
|---|---|
| 控制台入口 | 移除重複首頁按鈕，首頁本身即中樞。 |
| 選點、路線、情境、設定 | 保留四個一級入口。 |
| 地圖資料 | 歸入設定；不另設首頁入口。 |
| GPX 檔案 | 歸入路線頁原有匯入功能；不另設檔案管理器。 |
| 紀錄、診斷、技術說明 | 可在相應狀態面板或設定內檢視；若尚未實作不放可點擊入口，不新增虛構能力。 |
| 頂端圖示列、底部四模式列 | 刪除重複導航；頂端只顯示必要狀態及標題；返回首頁由底部固定控制負責。 |
| GNSS、衛星數、HDOP、dBm、高度等 | 圖中的假設讀數不屬於現有已驗證能力。刪除或明確顯示未知，不以示意數值作真實遙測。 |
| 地形建模與縮放圖示 | 僅視覺參考；以現有合法地圖資源與實際支援能力為準，不新增未驗證的 3D 地形功能。 |

直式構圖（結構示意，非像素定稿）：

```text
┌─────────────────────────────────┐
│ STUNTLOC /  狀態：未測試／未知  │  ← 精簡標頭
├─────────────────────────────────┤
│                                 │
│       ╭───────────────╮         │
│     ╭─┤ 圓形地圖主盤  ├─╮       │
│     │ │  分段環／標記 │ │       │
│     │ │  實際地圖內容 │ │       │
│     ╰─┤  地圖署名     ├─╯       │
│       ╰───────────────╯         │
│  [目標摘要]    [狀態／診斷摘要] │
│                                 │
│       [開始／停止測試]          │  ← 單一主操作
│                                 │
│ [選點] [路線] [情境] [設定]     │  ← 唯一一級導航
└─────────────────────────────────┘
```

主盤視覺中心保留接近全寬，操作文字避免壓在地圖密集線條上。資訊不足時保留空白，不用虛構數據填滿介面。狀態摘要、目標摘要可因文字大小轉為上下排列；詳細資訊移入對應子頁，不增加首頁按鈕。

## 4. Layout System 與設計完成度

- 360dp 緊湊直式：左右留白 12–16dp，四張入口可伸縮；若標籤、觸控或副板外溢，改 2×2。主盤按可用高度縮放，不以硬編碼螢幕高度裁切。
- 412dp 常規直式：同一資訊架構；更充分的主盤、兩張摘要與四入口。中央構圖優先，裝飾線不佔觸控區。
- 600dp 以上／橫式：主盤可與操作摘要並排，四入口可改左右區塊，不增設重複導航。多視窗跟隨實際可用寬高而非裝置型號。
- 標頭與主操作均尊重系統 bars / cutout / IME；放大字體、橫向及較短視窗可捲動。停止入口在運行中不可因捲動或遮蔽而不可達。
- 以 48dp 觸控目標及內容實際可讀為最低設計要求。小型裝飾刻度與線條不假裝是控制項。地圖必要署名依使用條款驗收。
- 參考圖的視覺完成度靠構圖、層次、灰階材質、連接線、精準圖示與適量黃色達成。可使用 Canvas/Path/Brush 及靜態向量原創圖形；不要求昂貴的 3D 背景、全畫面模糊、無限粒子或原作素材。

## 5. 色彩、字體與元件審查

現行 V2 色盤（[Color.kt L15–42](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/theme/Color.kt#L15-L42)）相對面板 #14181D 的 sRGB/WCAG 對比計算如下；為純色理論值，未實測渲染。

| 色碼 | 用途 | 對比 |
|---|---|---:|
| #E6EDF3 | 主文字 | 15.09:1 |
| #7D8894 | 次文字 | 4.94:1 |
| #FFD21F | 品牌黃 | 12.30:1 |
| #00E5A0 | 確認綠 | 10.79:1 |
| #FFB300 | 橙 | 9.93:1 |
| #FF3B30 | 紅 | 5.03:1 |
| #39424D | 閒置／輪廓 | 1.75:1 |
| #1E242B | 分隔線 | 1.14:1 |

前六色符合普通文字 4.5:1 的專案目標；後兩色若作必要控制邊界，不符合 3:1 的目標。裝飾分隔線本身並非必須達到文字標準。現行 MaterialTheme primary 是綠色，自製按鈕是黃色（[Theme.kt L13–27](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/theme/Theme.kt#L13-L27)），須在 V3 按語意統一，避免綠色同時表示焦點、選取與已驗證成功。前四輪報告的 V3 深淺底色彩 token 候選仍適用。

| 元件 | 交付要求 |
|---|---|
| ConsoleHeader | 短標題＋真實狀態；不用三列重複系統資訊。 |
| InstrumentDial | 靜態多圈構圖、地圖及真實資料區分；必要時改矩形地圖降級。 |
| ModuleTile | 四張一致的淺灰設備板，原創向量圖示＋中文標籤，必要時副標。 |
| SummaryPanel | 目標與狀態摘要，僅顯示有來源的數據；不裝成假事件流。 |
| PrimaryAction | 狀態驅動的單一主要控制；停止辨識度高且可立即操作。 |
| InlineStatus / ErrorPanel | 明確文案、未知與過期狀態、必要的回復操作。 |
| SubpageShell | 共用標頭、資料區、底部返回首頁及運行中獨立停止入口。 |

保留 JetBrains Mono 作數值，中文採系統字體；Space Grotesk 可作 Latin 標頭候選，須附授權與測試。小字不是主要資訊。大字體下以行數與版面伸縮優先，不以整體縮小規避裁切。

## 6. 動效遷移與技術限制

V2 現有 StatusCard 旋轉流光 3s、FlagIndicator 呼吸單程 1.8s、ScanlineBackground 6s、Reveal 擦入、ScrambleText 隨機解碼、DigitRoll 逐字動畫及 TabBar 彈簧等，已有各自時間規格，但缺少完整的全域可見性、中斷與語意契約。前述 R07 與 F01–F07 仍未量測，以下均為 StuntLoc 原創提案。

| 動效 | V3 決策 |
|---|---|
| 進入首頁 | 主盤/摘要短淡入，入口可交錯；不阻塞閱讀或停止。 |
| 選取功能板 | 短促填色及局部線條回饋，取消大面積發光；selected 語意即時。 |
| 開啟子頁 | 小位移、交叉淡入；不中斷資料與操作語意。 |
| 主盤 | 靜態環為預設，真實資料事件才有局部更新；未知區段不補造。 |
| 返回 | 可中斷的反向轉場或淡入；不重播所有面板解碼。 |
| 錯誤／停止 | 資訊即時更新，動效不得延遲。 |
| reduced-motion／遮蔽 | 靜態等價結果；移除非必要常駐動畫。 |

沿用第三、四輪原創 motion tokens（micro 100–120ms、panel 200–280ms、route 280–320ms、stagger 30–40ms）作初始候選，不是終末地實測時長。將高頻繪製讀值留在 draw/layout，按可見性管理動畫；使用 Compose 原生元件與既有 MapLibre，先驗證地圖裁切、署名、渲染層與生命週期，不為追求畫面而強制引入新引擎。

## 7. 實作交付與驗收順序（未執行）

| 階段 | 產物與通過條件 |
|---|---|
| UI-01 資訊架構 | 四入口、單一主操作、子頁底部返回首頁（U15）、狀態與資料來源對照；無重複導航或假控制項。 |
| UI-02 靜態主控台 | 360/412/600dp 及橫向原創原型；使用者認可的工業質感與完整構圖；主操作與署名可達。 |
| UI-03 元件系統 | 角色化顏色、中文標籤、焦點、觸控尺寸、選取/錯誤/未知語意。 |
| UI-04 工作區 | 選點預覽與儲存區分、匯入狀態、設定回饋、錯誤及停止可達；僅授權測試。 |
| UI-05 Motion | 狀態驅動、可中斷、遮蔽停止、reduced-motion；按前報告效能口徑驗收。 |
| UI-06 驗收 | 真實裝置截圖、語意樹、TalkBack、字體放大、IME、返回、地圖不可用與效能 trace；無證據標 UNKNOWN。 |

UI-01/02 可先做隔離的原型，不等於授權產品程式修改；正式 V3 必須依既有安全狀態及停止契約完成後續驗收。U01–U14 為靜態發現或設計風險，U15 為使用者回報，未宣稱已修復；第 5 節是純色計算而非真實畫面。此文件可作為設計交付基準，但不替代逐幀研究或正式實機驗收。

**使用者確認事項：** 直式工業主控台視覺方向可以採用，按鈕必須精簡。**本輪設計選擇：** 四個一級入口＋一個主要操作，非使用者指定的精確數量；後續可依實機可用性審查調整。保持不新增反偵測、隱藏標記或未授權資料功能。

## 8. U15：單手導航與固定底部返回（使用者回報）

問題：主頁功能按鈕位於下方，進入其他頁面後「首頁」控制卻移到左上角，造成拇指移動距離增加、握持姿勢改變及左右手使用差異。此為使用者回報，不宣稱目前 main 或任何未檢查 APK 已重現。

設計決策（提案）：所有第一級子頁共用底部固定的「返回首頁」膠囊控制，置於靠中央的拇指可及區，至少 48dp 高，建議 56dp；與系統手勢區保持安全間距，內容捲動時不消失。首頁保留原四模組入口，不增加第五張首頁板。子頁若有主要操作，可用同一底部控制區分配空間；運行中的停止控制須獨立、明確且可達，不與首頁導航混為一談。左上角可保留頁名或次要返回，但不得是唯一入口。系統 Back 先關閉鍵盤或上層彈窗，再依導航層級返回；返回首頁不得被誤當成停止測試、丟棄草稿或重新開始。動畫不能移動底部導航的可點擊位置或延後返回。

驗收：POCO F8 Ultra 直式以左手及右手單手持握，逐一檢查選點／路線／情境／設定至首頁的往返；每個第一級子頁回首頁只需一次明確點擊，不需改變握姿為目標，由使用者實測確認。360/412dp、放大字體、鍵盤、捲動、手勢及三鍵導航、快速切頁、運行中停止可達性均須驗證。未測不標 PASS。關聯 UI-01、UI-04、UI-06、VQ04、U03/U13。此規格優先於先前僅在子頁標頭提供返回的提案。
