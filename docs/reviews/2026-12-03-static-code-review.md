# StuntLoc 原始碼靜態審查與修復計畫

- 日期：2026-12-03（Asia/Taipei）
- 審查基準：[c7c59a5146ff4d323578db5b681db430b05ce36d](https://github.com/waydefu/stuntloc/commit/c7c59a5146ff4d323578db5b681db430b05ce36d)（main）
- 範圍：兩輪唯讀靜態審查，Android Service、Kotlin core、Compose、資料層、Manifest、建置和測試配置。
- 狀態：報告提案，非修復交付。未重新建置、執行測試或實機驗證；未派遣子代理。
- 使用邊界：僅限自有或授權的定位測試環境。維持 Android mock 標記及使用者明確授權，不增加隱藏標記、繞過偵測或規避第三方系統的功能。

## 1. 結論

保留目前 Kotlin core / Android app 分離架構，不建議全面重寫。服務生命週期、資源回收、驗證誠實性優先於 V3 視覺遷移。發現 40 項（P0 3、P1 11、P2 18、P3 8）。同一根因可能對應多項觀察，這不是 40 個獨立、已重現的 Bug。

P0 為釋出阻擋候選、P1 為高優先級、P2 為中優先級、P3 為低優先級。缺陷＝有直接靜態證據；風險＝實際影響依排程、裝置或條件而定；缺口＝未完成的功能/品質保障。各項優先級是審查建議，不代表已經動態確認。

## 2. 關鍵證據

- MockEngine：started 在完整初始化之後才設為 true，部分初始化例外可能略過清理。
- MockService：UnflaggedReadback 映射至 verified=true；正常推送分支忽略 Result。兩者是可直接核對的錯誤狀態回報。
- Service 的 Job.cancel 不等待所有阻塞操作完成，發布鎖也不等於全部資源操作已序列化；競態需以可控制的測試重現。
- GPX 允許 16 MiB 輸入，但 Intent 直接攜帶每點兩個 Double。100,000 點光資料就有 1,600,000 bytes，超過 Binder 約 1 MiB 的共享交易緩衝區；65,536 點也已用滿理論容量，尚未計 Parcel 開銷。這不是安全容量保證。
- InputStream.readNBytes(int) 於 API 33 加入；minSdk 31。檢查 [build.gradle.kts](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/build.gradle.kts) 未見對應核心函式庫 desugaring。另一處呼叫位於 [MapStyleLoader.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/data/MapStyleLoader.kt)。需以 API 31/32 執行驗證。
- 根據 [DESIGN.md](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/DESIGN.md) §8，作者記錄 54 個核心測試通過、實機背景推送測量 60 秒；本次並未獨立重跑。沒有證據可宣稱長時間背景、強制終止或所有 Android 版本均通過。

官方平台依據：
- [Android InputStream API](https://developer.android.com/reference/java/io/InputStream#readNBytes(int))
- [Android TransactionTooLargeException](https://developer.android.com/reference/android/os/TransactionTooLargeException)
- [Android parcelables and bundles](https://developer.android.com/guide/components/activities/parcelables-and-bundles)

## 3. 完整問題總表

### A. 核心服務與生命週期

| ID | 優先級 | 性質 | 發現與影響 | 證據（固定 commit） | 驗收條件 |
| --- | --- | --- | --- | --- | --- |
| STL-01 | P0 | 缺陷 | Provider 初始化部分成功後失敗，started 仍為 false，清理直接返回。 | [MockEngine.kt #L46-L103](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockEngine.kt#L46-L103) | 注入第二個 Provider 初始化失敗；確認已取得資源被回收，失敗可見。 |
| STL-02 | P0 | 風險 | 重複啟動僅 cancel 舊 Job，未確認終止，可能同時寫入狀態及操作資源。 | [MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt) | 重複啟停與切換請求的競態測試；任何時刻僅有一個有效工作階段，舊請求不得覆蓋新狀態。 |
| STL-03 | P0 | 缺陷 | UnflaggedReadback 被當作 verified=true，違背標記必須可見的產品契約。 | [MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt) | 未標記讀回必須顯示驗證失敗或未知並安全停止；禁止將未標記資料判為成功。 |
| STL-04 | P1 | 缺陷 | 普通推送忽略 Result，仍增加計數。 | [MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt) | 注入推送失敗，成功計數不得增加，UI 不得謊報成功。 |
| STL-05 | P1 | 風險 | 停止鎖僅涵蓋發布，未證明進行中的資源操作與清理有序。 | [MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt) | 並行停止測試須證明停止完成後不再有舊工作發布或操作資源。 |
| STL-06 | P1 | 缺陷 | stop 忽略清理例外，無法區分已清理與未知。 | [MockEngine.kt #L96-L103](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockEngine.kt#L96-L103) | 模擬清理失敗，回報明確診斷，不得顯示已確認恢復。 |
| STL-07 | P1 | 缺口 | 狀態機缺少啟動中、停止中和清理結果。 | [MockState.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockState.kt) | 驗證所有轉移；啟停操作不可在不相容狀態重複提交。 |
| STL-08 | P1 | 風險 | Activity 啟動服務前將狀態設為 Idle，可能重複提交。 | [MainActivity.kt #L144-L168](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/MainActivity.kt#L144-L168) | 快速多次點擊時，不出現多個有效工作階段。 |
| STL-09 | P1 | 風險 | Activity 呼叫服務啟動未捕捉平台拒絕或傳輸例外。 | [MainActivity.kt #L144-L168](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/MainActivity.kt#L144-L168) | 注入啟動失敗；畫面顯示可理解錯誤且不崩潰。 |
| STL-10 | P2 | 缺陷 | 讀回為空、過期或位置不同皆被歸類為 NotGranted，未證明是授權原因。 | [MockProbe.kt #L40-L69](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockProbe.kt#L40-L69) | 將讀回未知、資料不符及授權錯誤分開呈現；不作無證據歸因。 |
| STL-11 | P1 | 風險 | 行程遭直接終止不保證執行 onDestroy；系統實際清理行為尚未驗證。 | [MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt) | 在授權測試裝置驗證強制終止、撤銷權限及重新開啟後真實定位恢復；不可假定已清理。 |
| STL-12 | P2 | 缺口 | 通知權限不足時缺乏清楚提醒，背景停止入口可能不可見。 | [MainActivity.kt #L170-L179](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/MainActivity.kt#L170-L179) | 拒絕通知權限時清楚說明限制，保留可用停止入口。 |

### B. 地理運算與 GPX

| ID | 優先級 | 性質 | 發現與影響 | 證據（固定 commit） | 驗收條件 |
| --- | --- | --- | --- | --- | --- |
| STL-13 | P1 | 風險 | 整條 GPX 座標以 DoubleArray 傳入 Intent，可能超過共用 Binder 緩衝區。 | [MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt) | 大型合法檔案不得因交易過大崩潰；限制負載並提供明確錯誤。 |
| STL-14 | P2 | 缺陷 | 將多個 trkseg 的 trkpt 平鋪，遺失段落邊界。 | [GpxParser.kt #L67-L79](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/main/kotlin/dev/stuntloc/route/GpxParser.kt#L67-L79) | 多段 GPX fixture 保留段落語意或明確拒絕，不得無聲合併。 |
| STL-15 | P2 | 缺陷 | 對跖點 SLERP 路徑不唯一且 sin(omega) 接近零，未處理退化條件。 | [Interpolator.kt #L19-L42](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/main/kotlin/dev/stuntloc/geo/Interpolator.kt#L19-L42) | 對跖及近對跖 fixture 結果有限且符合明確定義，或明確拒絕。 |
| STL-16 | P2 | 缺陷 | 半徑只檢查有限且大於 1，未限制地理有效範圍。 | [Scenarios.kt #L35-L44](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/main/kotlin/dev/stuntloc/geo/Scenarios.kt#L35-L44) | 拒絕超出產品定義範圍的半徑，不崩潰、不顯示錯誤期望值。 |
| STL-17 | P2 | 缺陷 | 解析器以全文件元素搜尋，不檢查 GPX 根元素，非 GPX XML 可被接受。 | [GpxParser.kt #L51-L80](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/main/kotlin/dev/stuntloc/route/GpxParser.kt#L51-L80) | 非 GPX 根元素 fixture 必須拒絕；有效 GPX 命名空間維持相容。 |
| STL-18 | P2 | 風險 | 新檔匯入失敗時保留舊 tracks/selected，使用者可能誤操作。 | [RouteScreen.kt #L82-L95](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/RouteScreen.kt#L82-L95) | 匯入失敗後清楚區分舊檔與失敗檔，禁止不明確操作。 |
| STL-19 | P3 | 缺口 | 含 Track 與 Route 的檔案只顯示 Track。 | [GpxParser.kt #L67-L80](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/main/kotlin/dev/stuntloc/route/GpxParser.kt#L67-L80) | 文件化混合檔處理策略，並加入 fixture。 |
| STL-20 | P2 | 風險 | TrackRow 在 Composition 內建立 RouteWalker，Service onStartCommand 亦做大量資料轉換。 | [RouteScreen.kt #L159-L162](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/RouteScreen.kt#L159-L162) | 以大型 GPX 測量 UI 反應與啟動延遲，重運算不得阻塞主執行緒。 |
| STL-21 | P2 | 缺口 | 非循環路線到終點後無獨立完成狀態，持續顯示 Running。 | [MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt) | 定義終點行為並呈現完成或保持終點的明確狀態；使用者可停止。 |

### C. Android 相容性與資料層

| ID | 優先級 | 性質 | 發現與影響 | 證據（固定 commit） | 驗收條件 |
| --- | --- | --- | --- | --- | --- |
| STL-22 | P1 | 缺陷 | 兩個 readNBytes(int) 呼叫需要 API 33，而 minSdk=31；未見對應 desugaring。 | [GpxParser.kt #L43-L49](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/main/kotlin/dev/stuntloc/route/GpxParser.kt#L43-L49) | API 31/32 執行檔案匯入與地圖樣式下載，保留讀取大小限制且無連結錯誤。 |
| STL-23 | P2 | 風險 | 待執行 PushRequest 僅 Activity 欄位，重建後可能丟失。 | [MainActivity.kt #L43-L71](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/MainActivity.kt#L43-L71) | Activity 重建後不誤執行預設請求；不再有效的請求明確取消。 |
| STL-24 | P2 | 缺陷 | 進開發者設定前 pending 已清空，返回時僅設 Idle，原請求未保留。 | [MainActivity.kt #L124-L168](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/MainActivity.kt#L124-L168) | 返回時不自動替換原選擇；保留操作上下文或清楚要求重新確認。 |
| STL-25 | P2 | 風險 | DataStore 讀寫錯誤缺少 UI 恢復路徑。 | [SettingsStore.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/data/SettingsStore.kt) | 讀取/寫入 IO 失敗及不合法儲存值有明確錯誤或安全預設值。 |
| STL-26 | P1 | 風險 | 樣式下載/解析失敗後，MapLibre 直接載入原始 URL，未保證同樣大小及逾時限制。 | [StuntApp.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/StuntApp.kt) | 失敗時提供受限備援或離線錯誤畫面；不可無限制重試遠端內容。 |
| STL-27 | P2 | 風險 | ConcurrentHashMap 樣式快取無容量或淘汰策略。 | [MapStyleLoader.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/data/MapStyleLoader.kt) | 多次更換樣式後記憶體使用有界。 |
| STL-28 | P2 | 風險 | Geocoder 呼叫沒有應用層超時，UI 可能一直 searching。 | [PlaceSearch.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/data/PlaceSearch.kt) | 模擬無回覆後搜尋可恢復、重試或取消。 |
| STL-29 | P2 | 缺陷 | PlaceSearch 等 suspend 路徑用 runCatching，可能將 CancellationException 當普通失敗。 | [PlaceSearch.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/data/PlaceSearch.kt) | 取消測試證明不誤報失敗、不更新已離開畫面的狀態。 |
| STL-30 | P3 | 風險 | 診斷 log 記錄讀回座標；樣式 URL 也可能含憑證。 | [MockProbe.kt #L60-L65](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockProbe.kt#L60-L65) | Release 日誌不輸出非必要座標、URL 憑證及敏感資料。 |

### D. UI／UX 與 Compose

| ID | 優先級 | 性質 | 發現與影響 | 證據（固定 commit） | 驗收條件 |
| --- | --- | --- | --- | --- | --- |
| STL-31 | P2 | 缺陷 | RouteScreen 用 remember 儲存 tracks/selected，離開 Composition 後可能清空。 | [RouteScreen.kt #L76-L80](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/RouteScreen.kt#L76-L80) | 切換頁面及重建後，路線選擇按明確策略保留或提示已清除。 |
| STL-32 | P2 | 缺陷 | 經過時間在 Composition 時計算；沒有獨立計時觸發，推送停滯時可能停止更新。 | [HomeScreen.kt #L151-L155](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/HomeScreen.kt#L151-L155) | 停滯時 UI 可區分舊資料與即時狀態；不得將過期狀態當正常。 |
| STL-33 | P2 | 缺口 | 重新閱讀警語可隱藏主介面，但未提供直接停止操作。 | [MainActivity.kt #L84-L107](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/MainActivity.kt#L84-L107) | 任何運作中的頁面均有明確停止入口。 |
| STL-34 | P3 | 風險 | WelcomeScreen 主內容使用固定高度/非捲動 Column，小畫面、大字體可能裁切。 | [WelcomeScreen.kt #L40-L89](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/onboarding/WelcomeScreen.kt#L40-L89) | 小螢幕、橫向、放大字體可完整閱讀及操作。 |
| STL-35 | P3 | 缺陷 | 固定小數位不保證座標字串等長，正負號及整數位數會變。 | [DigitRoll.kt #L17-L51](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/components/DigitRoll.kt#L17-L51) | 跨整數位數與符號時無錯位、截斷或不合理動畫。 |
| STL-36 | P3 | 缺陷 | ScrambleText 自行以 frame time 驅動，不讀取系統動畫縮放。 | [ScrambleText.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/components/ScrambleText.kt) | 系統動畫關閉時立即呈現最終文字；輔助功能可讀穩定標籤。 |

### E. 工程治理與建置

| ID | 優先級 | 性質 | 發現與影響 | 證據（固定 commit） | 驗收條件 |
| --- | --- | --- | --- | --- | --- |
| STL-37 | P1 | 缺口 | 未見 Actions、Android 測試、Lint 品質閘門。 | [build.gradle.kts](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/build.gradle.kts) | 建立可重現 CI：core tests、Android lint、debug/release 建置及平台測試。 |
| STL-38 | P3 | 缺陷 | README 只寫 JDK 17+，core 使用 JVM toolchain 21，未交代取得方式。 | [build.gradle.kts](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/build.gradle.kts) | 乾淨環境依文件可取得正確 toolchain 並跑測試。 |
| STL-39 | P3 | 缺口 | Wrapper properties 未設定 distributionSha256Sum。 | [gradle-wrapper.properties](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/gradle/wrapper/gradle-wrapper.properties) | 使用官方已驗證 SHA-256 並加入 wrapper 驗證。 |
| STL-40 | P3 | 缺口 | V2 舊規格與 V3 定稿並存，實作仍包含已列為淘汰的元件。 | [DESIGN.md](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/DESIGN.md) | 明確區分現行實作、已作廢規格與待辦；V3 不得被誤認為已交付。 |

## 4. 修復工作包（提案，未指派或執行）

| 工作包 | 範圍 | 項數 |
| --- | --- | ---: |
| A1 | 02, 05, 07, 08, 09：服務生命週期及競態 | 5 |
| A2 | 01, 03, 04, 06, 10, 11, 12：資源清理與驗證誠實性 | 7 |
| A3 | 13–21：資料與地理運算 | 9 |
| A4 | 22–30：平台相容性、資料與隱私 | 9 |
| A5 | 31–36：UI、可用性與無障礙 | 6 |
| A6 | 37–40：CI、建置、文件治理 | 4 |

執行順序：M1 核心安全停止與狀態正確性；M2 資料健壯性及平台相容性；M3 品質閘門（建議 A6 的 CI 基礎可與 M1 並行）；M4 V3 UI；M5 交叉審查及實機驗收。相依項應合併修復而非為湊數分開改動。

## 5. 驗收矩陣與發布閘門

| 類別 | 最低驗收 |
| --- | --- |
| 生命週期 | 正常啟停、重複操作、初始化中途失敗、取消、權限撤銷、強制終止及重啟後的安全恢復；錯誤不顯示為成功。 |
| 平台 | API 31、32、33 及目標 API 36 的建置/測試；HyperOS 實機另行測試。 |
| 檔案 | 正常、超限、非 GPX、惡意 DOCTYPE、損壞、多段及大型 GPX；不得出現未處理崩潰或無界資源使用。 |
| UI | 小螢幕、橫向、放大字體、系統動畫關閉、旋轉或 Activity 重建、離開頁面、通知權限拒絕。 |
| 效能 | 30 分鐘以上背景測試與耗電基準；記錄裝置、OS、測量方式及原始結果，不以短期測試外推。 |
| CI | core test、Android lint、debug/release 建置、適當的 Android 自動化測試；附實際 CI URL。 |
| 安全 | mock 標記不得被移除或偽報；清理失敗可見；不引入第三方系統繞過功能。 |

發布前應關閉或取得維護者明確接受的所有 P0/P1，尤其不得將未清理、未標記或未知狀態報告為成功。P2/P3 可依風險記錄延期決策。所有測試結果需有可追溯證據，未執行一律標記未驗證。

## 6. 已有優點與限制

- 保留純 Kotlin 核心、座標有限值檢查、Locale.ROOT、GPX DOCTYPE/外部實體限制、非匯出的 Service/Receiver。
- 既有測試覆蓋座標、距離、插值、路線、情境及 GPX，但沒有可據以計算行覆蓋率的報告；不能據此宣稱某個百分比。
- 靜態發現不等同動態重現；本報告只建議後續驗收，不聲稱已經修復或執行測試。
