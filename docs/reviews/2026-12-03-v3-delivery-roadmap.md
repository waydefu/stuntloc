# StuntLoc V3 剩餘交付路線與工作包（2026-12-03）

基準：main `eec965cb1abea25bf0b08cb08980cb725102a3a5`（PR #1–4 已合併）。此文件是下一輪實作的單一入口，不表示本輪已修改產品或完成驗收。僅供自有或授權定位測試，保留 Android 模擬標記及可用停止操作，不新增反偵測或規避第三方系統的功能。

## 1. 已交付與剩餘狀態

- PR #1：研究與 40 項 STL 主追蹤。
- PR #2：V3 UI slices 1–4、STL-01–12、22、37、39 修復涵蓋，CI 基礎。PR 記錄 83/83 core tests 與部分 F8 Ultra 實機結果；非本輪獨立重跑。main 基準 `62f7b4a` 的 [CI](https://github.com/waydefu/stuntloc/actions/runs/47022095674) 通過 core-test、debug build、lint。
- PR #3、#4：U16/U17 純文件合併；各 head 的 core-test、android-build 成功，未代表新 UI 實作。[#3 CI](https://github.com/waydefu/stuntloc/actions/runs/47027381332)；[#4 CI](https://github.com/waydefu/stuntloc/actions/runs/47030141290)。
- 原主表 40 項中，15 項有合併修復涵蓋（37.5%），25 項未明確結案；不視為 15 項全部實機驗收完成。
- U16、U17、VQ01–08 尚未完整產品驗收；F01–07 原作逐幀量測仍 NOT MEASURED，非必要發布前置條件。
- 證據勘誤：Round 5 六組 JVM fixture 缺乏可追溯執行記錄，撤回先前實測宣稱，保留靜態推論、測試設計及 65 個歷史 @Test 靜態計數。六組均 NOT_RUN，不能計入 PASS。對應報告與索引同步修正。

## 2. 實作順序（建議）

| 工作包 | 優先 | 追蹤範圍 | 交付／驗收 | 相依 |
|---|---|---|---|---|
| W0 基準與驗收環境 | P1 | M1、M3、STL-38/40 | 最新 main CI、JDK 21 文件、各測試可追溯、問題狀態表；補 release build 檢查與 Android 測試計畫 | 無 |
| W1 核心補充驗收 | P0/P1 | STL-01–12、22 | 授權撤銷、通知拒絕、部分初始化失敗、正常停止、重啟與清理；狀態及停止誠實可見；API31/32 匯入及樣式下載 | W0 |
| W2 GPX 與資料運算 | P1/P2 | STL-13–21、T02–04/T12 | 有界輸入／傳輸與清楚錯誤；多段、混合檔、非法根與命名空間、非有限值、退化插值、半徑、匯入狀態、完成語意；大型檔測試、主執行緒負載量測 | W0 |
| W3 平台／設定／地圖 | P1/P2 | STL-23–30、T06–09/T11 | 安全請求取消或明確保留上下文；設定恢復與驗證；有界地圖備援及快取、HTTPS、搜尋取消與逾時、日誌資料最小化；維持地圖標記及署名 | W0 |
| W4 介面狀態與導航 | P1/P2 | STL-31–36、U15、T10 | 路線選擇、獨立計時、過期狀態、始終可停止、適應尺寸、數字動畫、無障礙；底部固定返回首頁、雙手可操作 | W1、W3 介面契約 |
| W5 聲明與 ABOUT | P2 | U16、U17、OB01–06、U17-01–06 | 版本化聲明、完整與技術／授權頁；111 條七池抽選、跨啟動進度、避免重複，18 情境文案；必要告知及安全操作不受覆層影響 | W3 設定契約、W4 覆層契約 |
| W6 高精度 V3 | P2 | UI-01–06、VQ01–08 | 場景、材質、環框、局部光效、地圖可讀、原創動效；四入口及獨立主操作；F8 Ultra 截圖與錄影、API31/32 降級、效能量測 | W3–W5；靜態設計原型可提前 |
| W7 發布驗收 | P0/P1 閘門 | M5、全部工作包 | 完整回歸、交叉審查、平台矩陣、長時間背景／耗電／記憶體、無障礙、release build、發布說明與版本；未通過阻擋項不得發布 | W0–W6 |

W1/W2/W3 可在介面契約穩定後分支並行，禁止多分支同時重寫相同模組而無整合責任人。每個工作包採獨立 PR，標明 STL/U/VQ 對應、改動範圍、測試輸出、未測及回退方案。先確保核心及平台契約，再接合 UI。此排序為本輪規劃決策，非工期承諾。

## 3. U16/U17 實作契約

- 正式聲明固定、版本變更才需重新確認；首次確認成功後才允許一般測試操作；舊 warningRead 明確遷移。無網路不影響閱讀。
- 每次新啟動控制台就緒後，或使用者從設定手動開啟 ABOUT，抽七句；背景返回、旋轉、重組不重新抽選。安全狀態優先，立即關閉可用。
- L/A/B/C/D/E/F 池大小 44/14/5/10/14/9/15，合計 111 句；理論笛卡兒積 58,212,000，不保證窮舉全部。7 池各自 shuffle bag，跨啟動保存 ID、進度，版本更新時對新增／刪除 ID 安全遷移。保存失敗不得卡住 UI。
- 9 項固定選定聲明文案、8 項幽默成分、18 項情境文案；依既有口徑合計 146 項。不可把彩蛋作為實際相容性、財務、測試或遙測結論。
- 固定 ID 及資料來源：[L 池](2026-12-03-v3-about-copy-library.md)、[U16](2026-12-03-v3-onboarding-copy-refactor.md)、[U17](2026-12-03-v3-random-copy-combinations.md)。U17 取代 U16 初稿的僅首次顯示規則。

## 4. 發布證據矩陣

| 項目 | 最低證據 |
|---|---|
| 核心 | CI URL、JUnit 報告、負向 fixture 與競態測試 |
| Android | API31/32/33 及目標 API 路徑，F8 Ultra 實機紀錄；通知、撤銷授權、恢復定位、錯誤與停止驗收 |
| 視覺 | 360/412/600dp、橫向、大字體、TalkBack、動畫縮放 0；實機畫面／錄影、地圖地標及署名 |
| 效能 | 30 分鐘以上授權測試、記憶體及電池溫度／耗電、實際 frame timing，記錄裝置及設定 |
| 治理 | core/debug/lint/release 驗證；所有 P0/P1 關閉或有明確接受與證據；必要安全契約不豁免 |
| 文案 | 111 ID 及 7 池數量一致，固定聲明文字、七句抽選、循環與遷移測試；狀態和幽默隔離 |

## 5. 交付狀態更新規則

每項只能在有證據時從 PLANNED → IMPLEMENTED → VERIFIED；無實測標 NOT_RUN，部分完成標 PARTIAL，阻擋標 BLOCKED。PR 合併與功能驗收分開。新增問題先關聯原 STL/D/R/T/U/C，避免重複計數。未獨立重跑 PR #2 所述實機或本輪所有 App 測試。此路線是後續實作入口，不直接發布 APK。

## 6. W0–W3 工程基準、檔案歸屬契約與狀態追蹤

| 工作包 | 狀態 | 負責與分支 | 鎖定檔案範圍（禁止跨包無協調重疊） | 狀態摘要 |
|---|---|---|---|---|
| W0 基準與 CI | IMPLEMENTED（待 CI） | Neon / `chore/w0-baseline-ci` | `README.md`、`.github/workflows/ci.yml`、`app/build.gradle.kts`、`docs/reviews/2026-12-03-v3-delivery-roadmap.md` | 補齊 JDK 21 文件（STL-38）、規格入口（STL-40）、`:app:testDebugUnitTest` 與 `:app:assembleRelease` CI 跑道 |
| W1 核心補充驗收 | PLANNED | Hydrogen 01 / `fix/w1-core-verification` | `app/src/main/kotlin/dev/stuntloc/mock/MockEngine.kt`（最小介面抽離）、`app/src/test/kotlin/dev/stuntloc/mock/*`、`core/src/test/kotlin/dev/stuntloc/route/*` | 補齊部分初始化失敗、清理失敗診斷、probe 分類、狀態轉移與 API 31 讀取上限之可重現 JVM 單元測試；實機項目（API 31/32、權限撤銷）標 `NOT_RUN` |
| W2 GPX 與資料運算 | PLANNED | Hydrogen 01 / `fix/w2-gpx-geo` | `core/src/main/kotlin/dev/stuntloc/{route,geo}/*`、`core/src/test/kotlin/dev/stuntloc/{route,geo}/*`、`app/src/main/kotlin/dev/stuntloc/mock/{MockService,MockState}.kt`、`app/src/main/kotlin/dev/stuntloc/ui/RouteScreen.kt` | 修復 STL-13–21（T02–04/T12）：進程內路線傳遞、多段/根元素/命名空間/非有限高度、對跖點插值、半徑上限、匯入狀態、RouteWalker 快取、終點完成語意 |
| W3 平台／設定／地圖 | PLANNED | Hydrogen 02 / `fix/w3-platform-settings-map` | `app/src/main/kotlin/dev/stuntloc/MainActivity.kt`、`app/src/main/kotlin/dev/stuntloc/data/*`、`app/src/main/kotlin/dev/stuntloc/ui/{StuntApp,SettingsScreen}.kt`、`app/src/main/kotlin/dev/stuntloc/mock/MockProbe.kt`、`app/src/test/kotlin/dev/stuntloc/data/*` | 修復 STL-23–30（T06–09/T11）：請求上下文保存、DataStore 恢復驗證、有界地圖快取與 HTTPS/受限備援、搜尋逾時與取消修復、Release 日誌最小化 |

- **共享介面契約（W1/W2/W3 凍結）**：
  - `MockState.Running` 保持既有欄位不破壞呼叫端；W2 僅可追加具預設值欄位（`val routeCompleted: Boolean = false`）。
  - `MockService.start(...)` 簽名不破壞 `MainActivity` 呼叫端；STL-13 路線點改由 `MockService` 內部/同包進程內暫存表以 token 傳遞，不改變 `MainActivity` 的 `MockService.start(...)` 參數列。
  - `StuntApp` 保持地圖道路、地標、`poi_transit` 與 OSM 版權署名可見。
