# StuntLoc V3 剩餘交付路線與工作包（2026-12-03）

初始規劃基準：main `eec965cb1abea25bf0b08cb08980cb725102a3a5`（當時 PR #1–4 已合併）。目前狀態以 §6、§7 與最新證據登記為準；§1 保留初始歷史快照。此文件是下一輪實作的單一入口，不表示本輪已修改產品或完成驗收。僅供自有或授權定位測試，保留 Android 模擬標記及可用停止操作，不新增反偵測或規避第三方系統的功能。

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

## 6. W0–W5 工程基準、檔案歸屬契約與狀態追蹤（2026-12-03 W4–W5 收尾更新）

| 工作包 | 狀態 | PR / 合併 Commit | 驗證證據與待測（NOT_RUN） |
|---|---|---|---|
| W0 基準與 CI（STL-38/40、M3） | **VERIFIED（CI）** | [PR #6](https://github.com/waydefu/stuntloc/pull/6) / `9e4166d` | `core-test` 與 `android-build`（`:app:testDebugUnitTest`、`:app:assembleDebug`、`:app:lintDebug`、`:app:assembleRelease`）CI 全綠；JDK 21 與交付入口已補齊。實機：`NOT_RUN`（純建置／文件基準）。 |
| W1 核心補充驗收（STL-01–12、22） | **PARTIAL（JVM VERIFIED / 實機 PARTIAL）** | [PR #7](https://github.com/waydefu/stuntloc/pull/7) / `d2641f7` | 新增 `MockEngineTest`、`MockProbeTest`、`MockStateHolderTest`、`BoundedReadTest`，本地與 CI 全綠；F8 Ultra 先前已驗證正常啟停、快速重啟與 `force-stop` 重開清理（PR #2 / `7201842`）。**`NOT_RUN`**：API 31/32 實機匯入與下載、實機撤銷 `appops`／`POST_NOTIFICATIONS`。 |
| W2 GPX 與資料運算（STL-13–21、T02–04/T12） | **IMPLEMENTED / JVM VERIFIED** | [PR #9](https://github.com/waydefu/stuntloc/pull/9) / `0f2b700` | `RoutePayloadStore` 進程內傳遞、`Dispatchers.Default` 建 `RouteWalker`、GPX 根元素與命名空間白名單、非有限 `<ele>` 忽略、多段 `<trkseg>` 拆段、混合 `<trk>`/`<rte>` 保留、對跖點插值、半徑上限 1,000 km、匯入互斥與失敗檔名分離、非循環終點 `routeCompleted`。含 Round 5 §4 全 6 組 JVM fixture 與 100k 點 GPX 測試，CI 全綠。**`NOT_RUN`**：實機 100k 點匯入流暢度與終點橫幅肉眼驗證。 |
| W3 平台／設定／地圖（STL-23–30、T06–09/T11） | **IMPLEMENTED / JVM VERIFIED** | [PR #8](https://github.com/waydefu/stuntloc/pull/8) / `c58a9d2` | 單點上下文保存與多點重建取消、DataStore IO 復原與欄位驗證、HTTPS-only 與 4 筆 LRU 樣式快取、移除無界 `BaseStyle.Uri` 後備改顯式錯誤重試（保留道路／地標／`poi_transit`／OSM 署名）、`PlaceSearch` 10s 超時與取消重拋、URL／座標日誌脫敏。新增 `MapStyleUrlAndCacheTest`、`SettingsStoreValidationTest`、`PlaceSearchTest`，CI 全綠。**`NOT_RUN`**：實機離線重試畫面、真機 OEM `Geocoder` 逾時與 DataStore 損壞復原。 |
| W3.5 品質收斂（W1–W3 交叉修補） | **IMPLEMENTED / JVM VERIFIED** | [PR #11](https://github.com/waydefu/stuntloc/pull/11) / `fccff96` | DataStore `ReplaceFileCorruptionHandler` 復原、開場寫入失敗回饋、API 31/32 `Geocoder` 逾時隔離、有界單槽 `RoutePayloadStore`、樣式 URL 脫敏與安全錯誤摘要。三項殘留風險於 W4（PR #13）完成收斂修復。 |
| W4 介面狀態與導航（STL-31–36、U15、W3.5 殘留風險） | **IMPLEMENTED / JVM VERIFIED** | [PR #13](https://github.com/waydefu/stuntloc/pull/13) / `21ba0bb` | `RouteDraftStore` 跨頁／旋轉保留與 single-flight 匯入、行程回收提示；`MockState.Running.lastPushElapsedMs` 與單調計時 `PushFreshness`（`Fresh`/`Stalled`/`Stale`）；`ConsoleBars`（子頁底部固定置中 `SubpageBottomBar`、首頁無重複導航、覆層 `ActiveRunStopBanner`）；精簡／橫向／大字體適應與地圖 `DpPadding` 夾限；`DigitRoll` 右對齊 `tnum` 與合併語意；`ANIMATOR_DURATION_SCALE` 減動效與 `selectableGroup`/`RadioButton` 語意；修復 `SettingsStore` `retryEpoch`、`PlaceSearch` 有界並發與 permit 先釋放再 resume、`ScenarioScreen` 半徑輸入競態。獨立 `ponytail-review` + [CI 47086267199](https://github.com/waydefu/stuntloc/actions/runs/47086267199) 全綠（`:core:test` 100/100、`:app:testDebugUnitTest` 77/77、`lintDebug`、`assembleDebug`、`assembleRelease`）。**`NOT_RUN`**：F8 Ultra 實機 360dp／橫向／2.0x 字體、左右手單手操作、TalkBack、`ANIMATOR_DURATION_SCALE=0`、`debugStall` 實機畫面與 API 31/32 真機 `Geocoder`。 |
| W5 聲明與 ABOUT（U16、U17、OB01–06、U17-01–06） | **IMPLEMENTED / JVM VERIFIED** | [PR #14](https://github.com/waydefu/stuntloc/pull/14) / `ff448f2` | `:core` `CopyCatalog` 納入全部 146 項核准文案（L=44 含原句與預設版、A=14、B=5、C=10、D=14、E=9、F=15，111 隨機／58,212,000 理論組合；9 固定聲明 `N01..N09`；8 幽默成分 `H01..H08`；18 情境吐槽 `Q01..Q18`），機器逐字比對 146/146 零誤差、零「隱形」字串殘留；`SevenPoolDrawer` 七池獨立 shuffle bag、跨版本增刪遷移、邊界與相鄰防重複、可注入 `Random`、`SevenPoolBagCodec`；`SettingsStore` `CURRENT_NOTICE_VERSION=1` 與舊 `warning_read` 明確遷移；`StartupCoordinator` / `AboutSessionController`（冷啟動就緒後自動顯示一次、運行／異常抑制且停止後不突襲、旋轉／重組／背景返回不重抽、寫入失敗降級記憶體、owner token 防跨實例 `onDestroy` 競態）；實作 `UsageNoticeScreen`、`FullNoticeScreen`、`AboutOverlay`、`TechDetailScreen`、`LicenseScreen`（內附 `LICENSE-Apache-2.0.txt` + `OFL-*.txt`）與觸控／TalkBack 隔離。獨立 `ponytail-review` + [CI 47091994047](https://github.com/waydefu/stuntloc/actions/runs/47091994047) 全綠（`:core:test` 113/113、`:app:testDebugUnitTest` 85/85、`lintDebug`、`assembleDebug`、`assembleRelease`）。**`NOT_RUN`**：F8 Ultra／API 31+ 實機驗證（OB04、OB06、U17-06：視覺、長文捲動、大字體、TalkBack、左右手底部關閉、覆層上直接停止與熱／冷啟動切換）。 |
| W6–W7（高精度 V3 視覺、發布驗收） | **PARTIAL（候選已合併）** | #25–28、#12；見 §7 | 保留 W4/W5 契約；實機、效能、視覺及發布驗收尚未完成。 |

- **主追蹤 40 項最新口徑**：**40/40 項（`STL-01–40`）皆已有合併修復涵蓋**，另涵蓋 `U15`、`U16`、`U17`、`OB01–06` 與 `U17-01–06` 實作與 JVM 測試；**合併涵蓋與 CI 全綠 ≠ 實機驗收完成**，所有 `NOT_RUN` 實機項目（F8 Ultra 與 API 31/32 矩陣）留待實機驗證與 W7 發布閘門。
- **共享介面契約（已凍結並落地）**：
  - `MockState.Running` 保持既有欄位並追加預設值欄位 `val routeCompleted: Boolean = false`、`val lastPushElapsedMs: Long = startedAtElapsedMs`。
  - `MockService.start(...)` 簽名不變，路線點經同進程 `RoutePayloadStore` token 傳遞；GPX 草稿與匯入由 `RouteDraftStore` 同進程單槽管理。
  - `ConsoleBars` 凍結 `MockState.isStoppable()`、`shouldSuppressAutoAbout(state)`、`ActiveRunStopBanner`、`SubpageBottomBar`（僅子頁、首頁不重複）與 `Modifier.blockOverlayTouch()`。
  - `SettingsStore` 凍結 `CURRENT_NOTICE_VERSION = 1`、`acknowledged_notice_version`、舊 `warning_read` 不自動視為新版同意之遷移規則，以及 `about_copy_bag_v1` 降級持久化契約；`:core` `dev.stuntloc.copy` 為 146 項文案唯一資料來源。
  - `StuntApp` 保持地圖道路、地標、`poi_transit` 與 OSM 版權署名可見。

## 7. W6/W7 最新交付狀態（2026-12-04 第二輪更新）

查核快照：main `42453d8f`；[Core/Android CI](https://github.com/waydefu/stuntloc/actions/runs/47250547627) 與 [CodeQL](https://github.com/waydefu/stuntloc/actions/runs/47250547702)（確認擷取 56/56 主程式 Kotlin 檔，76 rules，0 alerts）皆通過；Issues #17–24 全數維持 open。40/40 STL 是合併修復涵蓋，不是全部實機驗收。

| PR | 狀態 / Commit | 交付 |
|---|---|---|
| #16 | 已合併 `237ad6ae` | 固定停止操作、ABOUT 持久化、惰性 GPX 列表、覆層觸控修正 |
| #25 | 已合併 `b5c52b7e` | W6 視覺基準與自然 ABOUT 規格 |
| #26 | 已合併 `d5f37ff6` | 設定寫入生命週期、回饋、GPX 取消與有界工作者、樣式狀態 |
| #27 | 已合併 `f34f7f39` | SAX 解析、地圖載入及快取、POI、ABOUT、環框／材質候選與響應排版 |
| #28 | 已合併 `dd207d17` | Compose instrumentation 基礎、APK 證據、CodeQL、依賴審查 |
| #12 | 已合併 `712c8af2` | L0–L3 記憶與裝置驗證 Skill；不改全域代理設定 |
| #29 | 已合併 `42453d8f` | 同步記憶索引與 W6/W7 證據登記 |
| #30 | **待審查** `b60843e`（CI／CodeQL／DepReview 全綠） | #22 單趟 GPX DOCTYPE 掃描與 `StringBuilder` 重用＋OpenJDK 21 DOM/SAX 實測對照；#23 四組 Compose／Android SAX 回歸測試與 `libs.versions.toml` 整合；#24 Manifest `usesCleartextTraffic=false` 與 API 31+ `dataExtractionRules`、CI `validate-wrappers`；#17/#23 唯讀實機取證腳本 `tools/device-evidence.sh` |
| #31 | **待審查** `51e005c`（堆疊於 #30） | #18 Z0–Z5 工業科技主控台（`RingHousing` API 33+ AGSL 與 API 31/32 降級、內凹圓孔陰影、`Band`／`MenuTiles`／`ReadoutTile`／`Cables`）；#20 全頁面材質一致、字級修正、`>=48dp` 觸控與 TalkBack；#19/#21 `derivedStateOf`／`snapshotFlow`／覆層停動畫／`Reveal` 卸除離屏層／`Motion` 即時監聽／`MapStyleLoader` 單 URL 失效（OPT-07/08 待實機量測） |

**2026-12-04 POCO F8 Ultra 首輪實機取證完成**（Debug APK `4ade5a39...` / `51e005c`、Android 16 SDK 36、`1200×2608` 480dpi 120Hz、`font_scale = 1.25`、`Thermal Status: 0`）：
- 實機 `am instrument` **15/16 PASS**（真實 Android `ExpatReader` 解析 100k 點 5.70 MB GPX 耗時 **1,587 ms**、ABOUT 自然七池零 ID 外洩與資產展開通過、360dp / 2.0× 大字體通過；唯一失敗為測試點擊 `tile_route` 座標與 `about_close_button` 重疊，已在 #30 後續 commit 修正；亦同步將 `tools/device-evidence.sh` 改用 `HOME` intent 避開 HyperOS `INJECT_EVENTS` 限制）。
- 啟動（N=5）：冷啟動中位數 **336.0 ms**（315–356 ms）、熱啟動中位數 **72.0 ms**（65–73 ms）；記憶體：待機 PSS **275–281 MB**（RSS 423–431 MB、Graphics 44–57 MB）、推送 5 秒 PSS **297.6 MB**；幀時間（Skia Vulkan，Debug 建置）：待機 `p50 10ms / p95 150ms / p99 300ms`（GPU `p50 5ms / p99 12ms`）、推送 5 秒 `p50 14ms / p95 77ms / p99 200ms`（jank 6.18%）；`MapStyleLoader` 實機重寫 `111 -> 102 layers`（保留一般 POI 與 20 個原生單語標籤）；模擬定位啟停確認 `[mock]`、`isForeground=true types=0x8`、`probe at push 0: Verified` 與停止後 0 殘留；實機截圖確認 `AboutOverlay` 與頂部 `ActiveRunStopBanner`。
- **剩餘 NOT_RUN**：重跑更新後 17 支 `androidTest`、關閉 ABOUT 後之首頁環框／四子頁／多縮放地圖與兩組 ABOUT 抽選截圖（VQ01–07 視覺核准）、TalkBack／`ANIMATOR_DURATION_SCALE=0`、API 31/32 實機降級、Release（R8）效能／30 分鐘長跑與簽署發布。詳細數據見 [W6/W7 證據登記](2026-12-04-w6-w7-evidence-register.md)。
