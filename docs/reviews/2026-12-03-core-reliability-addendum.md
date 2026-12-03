# StuntLoc 核心功能可靠性補遺（C01–C12）

日期：2026-12-03。基準：c7c59a5146ff4d323578db5b681db430b05ce36d。本文件整理最新核心審查，不新增 12 個獨立 Bug；主追蹤仍使用 STL-01–40。只針對授權測試、資料完整性、誠實診斷、安全停止與資源管理；不增加模擬定位控制能力、不隱藏 mock 標記、不規避第三方驗證。

## 1. 核心問題與優先權

| ID | 建議優先 | 問題與證據 | 關聯 | 驗收要求 |
|---|---|---|---|---|
| C01 | P0 | Provider 部分初始化後失敗，started 尚未設為 true，stop 直接返回。[MockEngine.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockEngine.kt#L46-L66)、L96–103。 | STL-01/06 | 隔離替身測試中資源釋放結果可核對，未知不得標示已恢復。 |
| C02 | P0 | UnflaggedReadback 被判 verified=true，首頁因此可能錯誤顯示 isMock=true。[MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt#L176-L195)、[HomeScreen.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/HomeScreen.kt#L107-L124)。 | STL-03 | 缺少標記或證據時不得報成功；保留 Android 標記。 |
| C03 | P0 候選 | 停止與工作執行可能競態；publishLock 只限制發布，不能證明資源操作已停止。[MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt#L201-L237)。 | STL-02/05/06；D02/R01 | 以隔離替身驗證停止不再觸發舊操作；清理結果可見。 |
| C04 | P1 | 非 probe 分支忽略 Result 後仍增加 pushes。[MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt#L193-L209)。 | STL-04/D01 | 失敗不得計入已確認成功。 |
| C05 | P1 | verified 為持續布林值，不包含最近確認時間或新鮮度。[MockState.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockState.kt#L38-L45)；MockService L158–218。 | STL-32/D01/U01/U02 | UI 區別歷史確認與目前未知，不誇大證據。 |
| C06 | P1 | stop 忽略清理例外並重置 started。[MockEngine.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockEngine.kt#L96-L103)。 | STL-06 | 清理失敗可辨識，不顯示已確認恢復。 |
| C07 | P1 | 六種狀態未描述啟動、停止或清理未知。[MockState.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockState.kt#L11-L48)。 | STL-07/U02 | 分離生命週期與診斷狀態，停止入口可達。 |
| C08 | P1 候選 | 讀回缺失、過期、不同位置被統一歸類 NotGranted；部分真實例外被吞掉。[MockProbe.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockProbe.kt#L47-L69)、MockEngine L84–87。 | STL-10/D01 | 錯誤文案依已有證據分類，不誤稱授權原因。 |
| C09 | P1 | 整條路線以 DoubleArray 隨 Intent 傳輸；大型輸入受 Binder 交易限制。[MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt#L305-L320)、L342–357。 | STL-13/D03 | 超限輸入可安全拒絕，無崩潰；測試使用隔離資料。 |
| C10 | P1 | onDestroy 非所有終止方式必達，清理恢復不能靠註解保證。[MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt#L222-L237)。 | STL-11/D04 | 只在授權裝置測試正常停止與強制停止後的真實恢復；未知明示，不自動重啟。 |
| C11 | P1 | 無逾時 WakeLock 與釋放假設缺乏長時耗電證據。[MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt#L62-L73)、L127–128、L222–237。 | STL-11/37，D04 | 記錄電量、溫度、CPU 喚醒及停止後釋放；不以保持背景執行為優化目標。 |
| C12 | P2 | 設定 Flow 缺恢復處理，除座標外讀回值缺驗證。[SettingsStore.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/data/SettingsStore.kt#L39-L70)。 | STL-25/T09 | 不合法資料可拒絕，儲存與載入錯誤明示。 |

P0 候選 C03、P1 候選 C08 是最新風險排序建議，未改動原主表 P0/P1 統計。競態與強制終止結果仍未實機重現。

## 2. 優化範圍

保留 core/app 分離；先建立可測的狀態與資源契約，而非全面重寫。服務生命週期、資料來源、確認結果、錯誤與清理狀態分離；UI 和通知只呈現證據支持的資訊。所有未知皆標 UNKNOWN。以純 Kotlin/隔離替身檢查異常與停止，實際裝置驗證限定自有或明確授權環境。

GPX：沿用第五輪靜態推論及待驗證 fixture（NOT_RUN）；檔案解析需有界記憶體、輸入格式與有限值驗證、錯誤摘要及明確支援欄位。對無效或超限資料安全拒絕。不得因相容性移除 XXE 防護。地理運算已有 Haversine 與 SLERP；極端資料以純函式測試檢查。資料層不新增第三方系統操作或規避功能。

診斷：結構化錯誤、時間及清理結果；避免記錄非必要座標與憑證。可評估本地測試結果匯出、設定完整性檢查、地圖快取限制。這些是建議，未授權新增功能。不要把圖中虛構遙測數值帶入成品。

## 3. 效能與裝置

使用者指定 POCO F8 Ultra 為主要高精度視覺驗收裝置，保留 VQ01–08。硬體效能不消除 Binder、API、資料或生命週期限制。記錄裝置實際 Android/HyperOS 版本、刷新率、解析度、溫度、電源及畫質設定；未量測前不保證 120Hz、耗電或長時間穩定性。

| 成本來源 | 驗收重點 |
|---|---|
| MapLibre | 圖磚、中文字形、必要標記、GPU/記憶體；不刪地名與必要 POI 來換取分數 |
| GPX | 有界解析資源、輸入限制與匯入錯誤 |
| Compose/光影 | frame overrun、畫面重繪、離屏合成；先保障資料可讀 |
| WakeLock/通知/日誌 | 能耗、資源釋放、隱私；不要求無限背景運行 |

API 31/32 仍是既有支援承諾，除非維護者另行決定修改，不能由 F8 Ultra 代替版本驗收。效能統計沿用 Round 4，視覺品質沿用 VQ01–08。

## 4. 驗收順序

M1：停止、資源回收、狀態與驗證誠實性。M2：檔案、設定及平台資料完整性。M3：建立可重現的 core/Android 測試、Lint 及 CI（基礎可提前）。M4：與核心隔離的 V3 視覺原型可並行；正式接合必須符合狀態契約及 VQ。M5：授權實機、交叉審查與發布證據。F01–07 的原作逐幀研究仍待素材。

本輪重新閱讀核心程式碼，沒有完整建置、執行新的測試、修改功能或派遣代理；第五輪 6 個 JVM fixture 無可追溯執行紀錄，實測宣稱已撤回，均為 NOT_RUN。所有 C 條目仍待實作及驗收。
