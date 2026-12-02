# StuntLoc Round 4：交叉審查、統一追蹤與 V3 規格補遺

日期：2026-12-03（Asia/Taipei）。產品基準 [c7c59a5146ff4d323578db5b681db430b05ce36d](https://github.com/waydefu/stuntloc/commit/c7c59a5146ff4d323578db5b681db430b05ce36d)。本文件是前三份報告的交叉審查及補遺；不是產品實作或原作動效量測成果。若本文件與前稿的驗收細節衝突，以本補遺的限制與澄清為研究建議，正式產品決策仍由維護者確認。

## 1. 審查結論與證據狀態

- 原始 STL-01–40 為主追蹤清單：P0 3、P1 11、P2 18、P3 8；不是四十個已重現的獨立 Bug。
- 第三輪 D01–12 與第四輪 R01–15 是交叉引用及補充驗收條目，不直接加總為 67 個獨立缺陷。
- 靜態確認：未標記讀回誤判成功、推送 Result 未檢查、部分初始化清理缺口、GPX 大量資料傳輸風險、API 31/32 的 readNBytes 呼叫缺少已知相容方案。
- 平台風險：服務競態、強制終止清理、原生地圖裁切、Android DOM parser 支援情況；不得宣稱已經動態重現。
- 量化完成：本文件以 sRGB/WCAG 公式重算 V3 色彩對比值。
- 尚未完成：原作影片逐幀分析、正式設計定稿、Android 建置與測試、裝置效能量測。原作時間及曲線不填假數字。
- 僅限自有或授權測試，保留 Android mock 標記、使用者停止權及誠實診斷，不引入第三方系統規避或反偵測功能。

## 2. 第四輪觀察與驗收

| ID | 優先 | 性質 | 根因或規格缺口 | 對應追蹤 | 驗收 |
|---|---|---|---|---|---|
| R01 | P1 | 風險 | 舊請求的 stopSelf() 可能停止新請求；單純取消 Job 不能證明資源/狀態一致。Android 官方服務文件亦提醒此情況。 | STL-02/05/08; D02 | 隔離替身中的舊請求失敗不改變新請求狀態；使用者停止仍有效。 |
| R02 | P1 | 風險 | Activity 權限檢查與 Service 建立之間有競態窗口，啟動拒絕及撤銷權限仍須安全處理。 | STL-09; D03 | 授權測試中撤銷或拒絕啟動，不誤報成功或留下不可確認的狀態。 |
| R03 | P1 | 靜態相容缺陷 | InputStream.readNBytes(int) Android API 33 才提供；app minSdk 31，配置未見 core library desugaring。 | STL-22 | API 31/32 的 GPX 匯入、樣式下載實機或模擬器驗收。 |
| R04 | P1 | 風險 | JVM DOM 測試不證明 Android XML provider 支援同樣的安全 feature；目前 54 測試僅作者紀錄。 | STL-37 | Android API 31/32/33/36 測合法與惡意 fixture；不允許因相容性而移除安全限制。 |
| R05 | P1 | 風險 | 圓形地圖可能裁掉資料來源署名、地圖 SDK 標識或必要操作；目前沒有圓盤實作可驗證。 | UX-03/05 | 逐一核對實際資料來源條款；署名及必要資訊始終可見或符合其條款的可達方式。 |
| R06 | P1 | 量化規格缺口 | 原始狀態色在淺底不符合普通文字 4.5:1；紅色在 #252525 也不足。 | UX-03 | 採用按背景角色拆分的色彩 token，驗證真實渲染與所有互動狀態。 |
| R07 | P1 | 研究缺口 | 原作影片索引不等於影格證據。 | UX-01/04 | 有合法可讀影片、逐幀紀錄、平台版本及原始 PTS；無資料仍標待驗證。 |
| R08 | P2 | UX 風險 | 圓盤同時放地圖、刻度環、座標、操作，可能擠壓資訊層級。 | UX-03; STL-34/35 | 360/412/600dp、橫向及放大字體的版面均可完成主要任務。 |
| R09 | P2 | 規格缺口 | 共享地圖轉場缺少明確降級判準。 | UX-04 | 地圖未就緒、渲染器不相容或 reduced-motion 時，立即使用靜態或短淡入替代。 |
| R10 | P2 | 規格缺口 | 連按、返回、設定遮蔽或停止可在轉場途中發生，尚無中斷契約。 | UX-04; D11 | 任何事件可在動畫途中發生；最終畫面與最新有效操作一致，不留不可見點擊層。 |
| R11 | P2 | 量測缺口 | jank 指標未定義分母、影格範圍及工具口徑。 | UX-05; STL-37 | 依第 5 節紀錄同一設備、journey、影格數、deadline overrun 與 trace。 |
| R12 | P2 | 規格缺口 | 缺少觸覺、TalkBack、焦點及動態宣告契約。 | UX-03/05 | 系統關閉觸覺/動畫仍完整可用，標籤/角色/選取語意可讀。 |
| R13 | P2 | UX 風險 | 網路、style、tiles、glyph 任一失敗可能形成無限等待；未定義離線工作區。 | STL-26/28; D07; UX-02 | 立即可使用不依賴地圖的資料檢視/輸入；區分失敗與重試，不宣稱未下載的離線地圖可用。 |
| R14 | P2 | 證據缺口 | 官方站是品牌參考；第三方圖庫、攻略與 CBT 影片不能冒充現行官方 UI 規格。 | UX-01 | 來源逐項登記日期、版本、平台及觀察內容；畫面/時間碼未取得則標未驗證。 |
| R15 | P2 | 治理缺口 | 主總表、D、R、UX 工作包缺少統一關聯。 | STL-40 | 使用第 3 節映射及狀態紀錄，每個修復 PR 引用主 ID，不重複計數。 |

原始碼證據沿用固定 commit 的前三份報告；本輪核對 [MockService.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/mock/MockService.kt)、[MainActivity.kt](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/MainActivity.kt)、[app/build.gradle.kts](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/build.gradle.kts)、[DESIGN.md](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/DESIGN.md) §6.11、§7–10。
平台依據：[Android Services](https://developer.android.com/develop/background-work/services)、[FGS troubleshooting](https://developer.android.com/develop/background-work/services/fgs/troubleshooting)、[InputStream API](https://developer.android.com/reference/java/io/InputStream)、[MapLibre Compose controls](https://maplibre.org/maplibre-compose/controls/)（有署名控制項；實際資料服務條款另驗）。

## 3. 統一追蹤索引

主清單以 [STL-01–40](2026-12-03-static-code-review.md) 為準，D/R 為別名或驗收關聯。UX 是不同的規格工作包，不能算作核心 Bug。下表涵蓋全部 40 個主 ID 與全部 D/R 條目；部分關聯跨工作包。

| 工作包 | 主 ID（唯一歸屬） | 補充關聯 | 交付閘門 |
|---|---|---|---|
| A1 生命週期 | 02, 05, 07, 08, 09 | D02, D03; R01, R02 | 安全狀態與停止 |
| A2 資源/驗證 | 01, 03, 04, 06, 10, 11, 12 | D01, D04; R01 | 不誤報、不隱藏 mock 標記、清理結果可見 |
| A3 地理/資料 | 13–21 | D03, D05, D06 | fixture 與輸入限制 |
| A4 Android/資料層 | 22–30 | D07, D08, D09; R02, R03, R04, R13 | Android 版本矩陣 |
| A5 UI/UX | 31–36 | D08, D09, D10, D11, D12; R05, R06, R08, R09, R10, R12, R13 | 可讀、可操作、可中斷 |
| A6 CI/治理 | 37–40 | R04, R07, R11, R14, R15 | 可重現證據、發布決策 |
| UX-01–06（非缺陷計數） | 研究與設計工作包 | R05–R15 相關條目、D10–12 | 原創規格、證據、UI 原型與測試 |

初始狀態：全部為 OPEN（研究發現/待維護者確認），不代表修復已授權或已實作。每筆後續紀錄包含 ID、owner、狀態、實作 PR、測試結果/連結、裝置/API、剩餘風險、維護者決策。建議狀態 OPEN → ACCEPTED → IN-PROGRESS → VERIFIED → CLOSED；允許 DUPLICATE、DEFERRED、REJECTED，但需關聯與理由。不得把測試未執行標成 PASS。優先級為建議而非客觀量測。

## 4. 色彩對比：實際計算結果

依 [WCAG 2.2 文字對比](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html) 及 [非文字對比](https://www.w3.org/WAI/WCAG22/Understanding/non-text-contrast)，將不透明 sRGB 色碼各通道正規化至 0–1；c <= 0.04045 時線性值為 c/12.92，否則為 ((c+0.055)/1.055)^2.4。L = 0.2126R + 0.7152G + 0.0722B；contrast = (Lmax+0.05)/(Lmin+0.05)。以未四捨五入值判斷。下表顯示至小數兩位，4.5:1 為普通文字目標、3:1 為適用的大字或必要非文字圖形目標；不等同整個 Android App 已符合無障礙標準。

| 原始 V3 色碼 | #141414 | #252525 | #E6E5E3 | #C6C6C3 |
|---|---:|---:|---:|---:|
| #FFEC00 檸檬 | 15.13 | 12.59 | 1.03 | 1.41 |
| #FAC700 琥珀 | 11.61 | 9.66 | 1.26 | 1.08 |
| #00E5A0 綠 | 11.15 | 9.28 | 1.31 | 1.04 |
| #F97300 橙 | 6.56 | 5.46 | 2.23 | 1.64 |
| #FF3B30 紅 | 5.19 | 4.32 | 2.82 | 2.07 |

所有原色在兩種淺色表面都不符合 4.5:1，甚至不符合 3:1。深灰表面的原紅色也未達普通文字 4.5:1。不可只用色差表達狀態。

下列為原創候選（已按公式計算，未經實機/視覺核准）：

| 角色 | 候選色 | 目標底色 1 對比 | 目標底色 2 對比 |
|---|---|---:|---:|
| SelectionText.Light | #594E00 | #E6E5E3 6.63 | #C6C6C3 4.88 |
| ActionText.Light | #654900 | 6.66 | 4.89 |
| VerifiedText.Light | #00563B | 6.97 | 5.12 |
| WarningText.Light | #803200 | 7.03 | 5.17 |
| FailedText.Light | #941A15 | 6.90 | 5.07 |
| FailedText.Dark | #FF6358 | #141414 6.30 | #252525 5.24 |

拆分 StatusFill / StatusText / StatusBorder / OnStatus，暗底與淺底各有語意映射；原品牌黃可作填色配深色文字。實際邊框、疊加透明度、按壓中間幀、焦點、禁用及地圖背景需另外測量，不可拿純色矩陣保證所有組合通過。必要邊界及圖示以實際相鄰顏色驗證，並搭配形狀、文字與位置。

## 5. 動效分層、優先權與效能驗收

| 層 | 用途 | 規則 |
|---|---|---|
| L1 ENVIRONMENT | 地圖、靜態材質、場景 | 非必要常駐動效關閉；地圖可用性獨立於過場 |
| L2 INSTRUMENT | 讀數、狀態、歷史環 | 資料來源、工作階段、新鮮度與未知區段明示；不以動畫證明工作成功 |
| L3 TRANSITION | 進出頁面、面板、模式 | 可中斷；快速返回或切換以最新有效意圖收斂；地圖不相容使用短淡入或靜態 |
| L4 INTERACTION | 按壓、焦點、選取、回饋 | 即時語意及明確停止入口；不等待其他動效 |

安全、錯誤與停止狀態的立即可見性高於所有動效層。UI 僅展示狀態，不以視覺完成推定底層完成。快速輸入與 Back 中斷不得造成重複動作、舊頁恢復或焦點被遮蔽；轉場結束須符合最新有效狀態。動畫 scale=0 或 reduced-motion 時無多餘位移、閃爍及數字翻滾；觸覺依系統設定、僅適用操作，禁止當成唯一提示。TalkBack 語意提供穩定名稱、角色、選取/禁用、狀態與錯誤；不可每秒朗讀遙測。

效能協議（尚未測試）：使用 release/profileable build、固定硬體/API、刷新率、解析度、溫度及電源條件；每個 journey 至少 10 次。預先定義開始/結束操作及 trace 範圍，分開冷/暖啟動、網路快取與背景服務測量。參考 [Macrobenchmark metrics](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics)；API 31+ FrameTimingMetric 的 frameOverrunMs 反映影格 deadline 超時量。報告 P50/P90/P95/P99、有效影格數、每輪時間；若自行計算 overrun ratio，定義為正 overrun 的有效影格數 / 全部有效影格數，工具口徑需一致。不可混同 JankStats 的 isJank 與 overrun ratio，亦不可由 P95 單獨反推出精確比例。暫定 P95 overrun <=0ms、overrun ratio <=5% 是原創目標，並非已達成、非官方終末地標準。另記錄 idle/遮蔽時的實際重繪、地圖資源與耗電；低 jank 不等於低耗電。若缺 trace 或樣本不足則標 UNKNOWN，不判 PASS。

## 6. 原作逐幀研究：證據缺口與執行規約

目前未取得可在分析環境逐幀解碼的原作影片檔；公開連結/索引及先前研究筆記不是影格證據。沒有測得幀率、PTS、轉場時長或曲線。候選入口：[官方影音頁](https://endfield.gryphline.com/en-us/video)、[CBT 角色選單候選](https://www.youtube.com/watch?v=M2g3MRGWAio)（版本及素材可用性需核對）。不得假稱已觀看/量測這些影片。歷史筆記只作設計方向參考；未取得可公開追溯的原文時，不將其作原作一手證據。

| 樣本 | 應觀察的圖層及操作 | 證據 |
|---|---|---|
| F01 主選單開合 | 背景、遮罩、標題、面板進出場次序 | 未取得影格 |
| F02 角色切換 | 場景、鏡頭、視差、文字與面板 | 未取得影格 |
| F03 地圖/工業模式 | 空間、模式、遮罩、控制項與返回 | 未取得影格 |
| F04 子頁切換 | 位移、透明度、分層、交錯 | 未取得影格 |
| F05 操作/選取 | 按壓回饋、線條、狀態變化 | 未取得影格 |
| F06 彈窗/錯誤 | 遮蔽、背景、提示、關閉 | 未取得影格 |
| F07 快速操作 | 中斷、反向、恢復、最終狀態 | 未取得影格 |

取得合法影片（最好原始 60fps 自錄、無補幀/變速/剪輯）後：先記錄來源 URL 或本地檔 SHA-256、遊戲版本、平台、解析度、平均/名目 FPS、影片時間基準。用 ffprobe 讀每幀 PTS，ffmpeg 擷取原始幀；以可重複的 ROI/錨點標註開始變化及穩定終點，記錄每幀圖層位置、可觀察透明度代理值、遮罩邊界與不確定度。固定幀率且沒有丟幀時才使用 frame difference / FPS；VFR 使用 PTS 差。60fps 每幀約 16.67ms，起訖邊界各可能誤差一幀，不能把兩端合成誤差說成絕對精確。從像素變化推導的 easing 只能是近似，混合背景/攝影機運動時尤其不唯一。每類至少 3 次可比操作（素材允許時），提供中位數、範圍及證據表。畫面只作合法研究，不上傳未授權原作素材；repo 保留文字、時間碼、原創示意與量測紀錄。

影格證據欄位：Sample ID / source / version / platform / fps & time base / start-end PTS & frame / layer / observable motion / duration / uncertainty / confidence / adaptation decision。全部 F01–F07 目前 NOT MEASURED。此前 UI 報告中的 120/200/280/320ms 等為原創候選，維持原標示。原作未量測不妨礙純工程報告接受，但不得因此批准「忠實原作動效」或聲稱其已完成。

## 7. 決策與發布閘門

- 報告 PR：文件完整性、固定證據、分級及已知限制可接受；不等於功能驗收。合併由維護者決定。
- V3 研究：可做原創低風險 UI 原型與色盤驗證，不能把未量測原作當定稿。
- V3 實作：先確認核心狀態誠實性、安全停止及 mock 標記契約；再做響應式、資料/無障礙、地圖備援與動效原型。只用授權測試環境，不增加第三方偵測規避。
- 發布：既有 P0/P1 按主表驗收或具理由的維護者接受，並提交 Android 測試、實機資料、CI 與已知限制。對原作忠實度的主張另受 F01–F07 證據閘門限制。

本輪未重新建置、未執行 Android 測試、未派遣代理，未修改任何功能程式碼。此補遺是第四輪報告與追蹤規約，不是影格量測完成報告。
