# StuntLoc 深度工程審查補遺（Round 3）

日期：2026-12-03；基準：c7c59a5146ff4d323578db5b681db430b05ce36d。本文件補充 [40 項總表](2026-12-03-static-code-review.md)，不改寫已列 ID；新增 D01–D12 為細化觀察，部分屬既有缺陷的根因或驗收項，不與 40 項直接相加。僅靜態分析，沒有重新建置、測試或修改產品。僅限授權測試，所有定位標記維持可見。

## 1. 新發現及根因細化

| ID | 優先 | 性質 | 證據與推論 | 驗收 |
|---|---|---|---|---|
| D01 | P1 | 缺陷 | MockService 在普通推送不檢查 Result，且 verified 會沿用上次探測值。成功計數、最新驗證時間、最後嘗試時間被混為一談（STL-04）。 | 模擬失敗、過期及未知，UI/通知不得顯示已確認成功；顯示最後驗證時間。 |
| D02 | P1 | 風險 | MockService 的 fail()、NotGranted 分支及 stopSelf() 不受 publishLock 保護；舊工作可能在新工作啟動後覆蓋狀態或終止服務（STL-02/05）。 | 可控制的競態測試中舊工作不得變更新狀態；停止不被描述為完成直到可確認。 |
| D03 | P1 | 風險 | onStartCommand 解析整條路線、建立 RouteWalker 與 Provider 初始化在主執行緒；大量合法資料或 Binder 阻塞可能延遲前景服務建立（STL-09/13/20）。 | 大型輸入下 UI/FGS 正常或安全拒絕；測量啟動時間而不是猜測。 |
| D04 | P1 | 風險 | onDestroy 不是可靠的強制終止回呼。Android 13+ Task Manager 停止整個 App 且不送 callback；需把此測試獨立於通知停止（STL-11）。 | 授權裝置測試 Task Manager、強制停止、正常停止與重新開啟；未知恢復狀態不得報成功。 |
| D05 | P2 | 缺陷 | InterpolatorTest 的 looping pusher wraps without jumping 只驗證模數返回起點，沒有測量末點至起點的跳變；測試名稱過度承諾。 | 開放與閉合路線各自定義循環語意；測試明確區分重啟、終止與跨界，不聲稱開放路線連續。 |
| D06 | P2 | 缺陷 | GPX Parser 保留 elevation，但 GpxTrack.positions 與目前 UI/Service 傳輸不保留高度；未明確說明降維。 | 文件與介面明示支援的資料欄位；不得聲稱重現高度/時間/速度原始資料。 |
| D07 | P2 | 風險 | MapStyleLoader 的遠端樣式改寫使用 JSON，後備模式直接載入 URL；設定頁只比對字首，未確認合法 URL、host 或載入結果（STL-26）。 | 明確載入中/成功/錯誤，無效 URL 不保存為有效；備援可診斷。 |
| D08 | P2 | 風險 | PickerScreen 的 results 在新搜尋開始時未清除，且 query 可在等待時修改，畫面可能顯示非當前搜尋的結果。 | 顯示結果對應查詢，舊請求不得覆蓋新意圖；取消及離頁測試。 |
| D09 | P2 | 缺陷 | ScenarioScreen 的 rememberSaveable(settings.radiusM) 配合每次合法輸入即寫 DataStore，持久化回流可能重設正在編輯的文字；非法輸入時仍可點既有情境。 | 編輯與確認分離，非法輸入時不執行不明確的操作；測試慢速與快速編輯。 |
| D10 | P2 | 缺陷 | HomeScreen 用 running != null 驅動三條無限動效，即使資料過期或未驗證仍有動態。V2 將動畫等同正常運行的語意不成立。 | 以新鮮度、狀態與可見性決定動效；僅在已確認狀態顯示相應成功語意。 |
| D11 | P2 | 風險 | Settings 與 Tech overlay 疊在仍組合中的主介面，底層首頁的動畫可能在遮蔽時持續，且焦點/語意需驗證。 | 隱藏頁無裝飾性動畫，不可接收焦點或觸控；TalkBack 檢查。 |
| D12 | P3 | 缺陷 | FlagIndicator 每次 draw 建立 radialGradient，與註解 pre-drawn 不一致；DigitRoll 每字 AnimatedContent，字串寬度變化會改變組合結構。 | 使用 trace/配置量測確認成本；保留可讀性，不為優化而犧牲語意。 |

原始碼錨點：
- [MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt)
- [InterpolatorTest.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/test/kotlin/dev/stuntloc/geo/InterpolatorTest.kt)
- [GpxParser.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/main/kotlin/dev/stuntloc/route/GpxParser.kt)
- [RouteScreen.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/RouteScreen.kt)
- [PickerScreen.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/PickerScreen.kt)
- [ScenarioScreen.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/ScenarioScreen.kt)
- [HomeScreen.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/HomeScreen.kt)
- [StuntApp.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/StuntApp.kt)
- [FlagIndicator.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/components/FlagIndicator.kt)
- [Android Task Manager 停止前景服務](https://developer.android.com/develop/background-work/services/fgs/handle-user-stopping)

## 2. 工程方向：最小必要重構

不導入重量級 DI、導航或遊戲引擎，保留 core/app。先建立可測的狀態契約：指令意圖、工作階段識別、權限狀態、結果、錯誤、清理結果、最後驗證時間、可見性互相獨立。UI 讀取不可變快照，不直接推定底層成功。所有控制動作尊重使用者明確授權與停止；任何未知、失敗或不帶標記的結果均不得被顯示為確認成功。

服務與 UI 的測試用 fake 或隔離的測試替身，不依賴第三方 App，也不將實際定位資料送入 CI。保留 Android 模擬標記，不研究或實作反偵測。

## 3. 驗收矩陣（補充）

| 維度 | 案例 | 必須記錄 |
|---|---|---|
| 生命週期 | 啟動失敗、連續操作、通知停止、Task Manager 停止、重建 | 工作階段、錯誤類型、是否安全恢復；未知明確標示 |
| 診斷語意 | 未標記、過期、讀回缺失、失敗 | 狀態與 UI/通知一致，成功不可由動畫推斷 |
| 檔案 | 極限尺寸、段落、對跖點、混合 Track/Route | fixture、預期、實際；避免崩潰 |
| 設定 | 不合法資料、磁碟失敗、慢網路、搜尋取消 | 錯誤清楚、舊結果不冒充新結果 |
| UI | 360/412/600dp、橫向、字體放大、TalkBack、遮蔽 | 截圖與操作結果 |
| 效能 | 冷啟動、首圖、轉場、停滯、背景 | Macrobenchmark、Perfetto、JankStats 或等效證據 |

每個變更先列 failure-mode fixture，再修改最小範圍。CI、實機與測試報告分開；不得以 core 54 個單測代表 Android 平台已驗證。PR #1 僅為研究文件。
