# W6.0 視覺執行基準與 ABOUT 排版補充

2026-12-03（Asia/Taipei）。追蹤 #17、#18、#20、#23；承接 [V3 視覺品質基準](2026-12-03-v3-visual-quality-baseline.md)、[交付路線](2026-12-03-v3-delivery-roadmap.md)、[U17](2026-12-03-v3-random-copy-combinations.md)。本文件是靜態設計及驗收準備，不是實機驗收報告。

## 1. 固定基準及證據狀態

- main: `9615ebebe235a9138518ed6f6b7cfc85811e268b`，[CI 47093685527](https://github.com/waydefu/stuntloc/actions/runs/47093685527) PASS。
- #16: `81d57a66572d37d80489a60a7a8bd4bf84df0c1b`，[CI 47097057965](https://github.com/waydefu/stuntloc/actions/runs/47097057965) PASS，仍 open。主線與候選版本分開記錄；W6 產品修改前確認其處置。#12 暫緩。
- 實際 APK、手機畫面、幀時間、啟動時間、PSS、電池、APK bytes：NOT_RUN。未取得原始概念圖，僅使用已核准規格的文字特徵。不得以靜態分析宣稱實機通過。

## 2. 現況原始碼基準

| 檔案 | 現況（靜態可證） | W6 方向 |
|---|---|---|
| [Color.kt](https://github.com/waydefu/stuntloc/blob/9615ebebe235a9138518ed6f6b7cfc85811e268b/app/src/main/kotlin/dev/stuntloc/ui/theme/Color.kt) | 中性灰、雙黃色、狀態色、亮暗 Ink | 保留語意，新增有層次的材質及可讀前景色 |
| [Type.kt](https://github.com/waydefu/stuntloc/blob/9615ebebe235a9138518ed6f6b7cfc85811e268b/app/src/main/kotlin/dev/stuntloc/ui/theme/Type.kt) | Latin 使用兩款 OFL 字體，中文使用系統字體 | 保留授權與數字識讀；中文公文採自然字距及行高 |
| [HomeScreen.kt](https://github.com/waydefu/stuntloc/blob/9615ebebe235a9138518ed6f6b7cfc85811e268b/app/src/main/kotlin/dev/stuntloc/ui/HomeScreen.kt#L217-L325) | 全螢幕 MapLibre、純色圓孔遮罩、環框與狀態區 | 改為有場景感的底座及可獨立繪製的主盤；先量測遮罩及合成代價 |
| [MenuTiles.kt](https://github.com/waydefu/stuntloc/blob/9615ebebe235a9138518ed6f6b7cfc85811e268b/app/src/main/kotlin/dev/stuntloc/ui/components/MenuTiles.kt#L41-L87) | 平面灰色板與偏移底板、線條圖示 | 四塊設備式面板，具可辨識材質與一致接觸陰影 |
| [AboutOverlay.kt](https://github.com/waydefu/stuntloc/blob/9615ebebe235a9138518ed6f6b7cfc85811e268b/app/src/main/kotlin/dev/stuntloc/ui/onboarding/AboutOverlay.kt#L180-L230) | 七池逐句獨立邊框、公開 pool code、ID、分類標題 | 改為連貫公文，內部欄位不外露；詳見 §4 |

## 3. 設計方案（候選，非已驗證樣式）

採 Z0–Z5：低頻工業場景、具厚度的底座、真實地圖、精密主盤、資訊層、四入口及主要操作。以左上偏上光源為候選，統一亮邊與右下接觸陰影；裝飾光與真實狀態燈需可區別。候選色階：背景 #101113、底座 #202226、深色面板 #292C30、亮面 #DADAD5、文字 #E8E8E6；既有狀態色、黃色功能語意不得因材質失真。實際配色須通過明暗主題對比、色弱與戶外可讀檢查。

字級候選：中文正文 15–16sp／行高 23–26sp，次要資訊 12–13sp，主標 22–26sp；數值 28–32sp 並保留等寬數字。使用 4/8/12/16/24dp 間距與至少 48dp 觸控區。狹窄及大字體時優先減少裝飾、重排、允許捲動，不截斷必要操作。

渲染選型由 Sol 決定，不強制 Skill 或框架：先比較快取 Canvas 與原創預製紋理；局部 RenderEffect/AGSL 須證明品質收益並限定範圍，API31/32 有同語意的靜態替代。不得提高 minSdk 作為捷徑；不用未授權素材。不得以假地形取代真實圖資，地標、道路、中文標籤及必要署名保留。W6 不擴充定位功能。

## 4. ABOUT 使用者追加要求（優先於逐句展示方式）

- 固定七個邏輯欄位 L/A/B/C/D/E/F；各池獨立抽一句，順序、穩定 ID、shuffle bag、持久化及遷移機制完全保留。
- UI 不展示池代碼、文案 ID、抽選序號、分類標題或逐句卡片。這些是程式管理資料，不是使用者內容。
- 幽默區採自然閱讀流：依七欄位順序呈現原句，以段落、適量留白及行距形成冷面公文的節奏；適當融入已核准的固定幽默文字，不新造過渡句、不修改原文。不要逐句描邊，也不要以七個同質容器替代。
- 版本、授權、真實狀態及正式告知仍與幽默清楚分離；保留必要幽默標示及可及的關閉/停止操作。
- 驗收至少兩組抽選畫面：無代碼/ID/分類標題，無逐句框，七句順序與內部 ID 可透過測試驗證；旋轉、重組、背景返回不重抽。大字體及長文可閱讀，不以縮字或裁切換取美觀。
- 連結 #20；不變更原有 146 項核准文案、七池數量或正式聲明。

## 5. 實機取證與 W6 閘門

| 追蹤 | 基準與對照方法 | 目前 |
|---|---|---|
| VQ01/02 | 同裝置、主題、字體下的首頁直式截圖，放大環框及面板 | NOT_RUN |
| VQ03 | 同一公開測試圖資、縮放、裁切，檢查文字、地標及署名 | NOT_RUN |
| VQ04/05 | 四入口、主操作、錯誤與真實狀態；覆層停止與返回 | NOT_RUN |
| VQ06 | 快速轉場、回退、動畫縮放 0 錄影 | NOT_RUN |
| VQ07 | 360/412/600dp、橫向、2x 字體、TalkBack、API31/32 降級 | NOT_RUN |
| VQ08 | 同條件前後比較 frame timing（p50/p95/p99、jank）、啟動、PSS、APK、熱狀態；記錄刷新率及量測工具 | NOT_RUN |

取證應使用自有或正式授權環境及公開測試資料；不公開私人地理位置或憑證。記錄 APK SHA-256、git SHA、裝置/OS、解析度、密度、刷新率、主題、字體縮放、動畫設定與冷暖啟動條件。避免混用 debug/release 數據；不預先捏造效能改善目標或結果。先完成 #17 靜態設計及基準取證，再以 #18 取得首頁品質錨點，接續 #19/#20/#21；#22 可獨立處理通用 GPX 匯入問題；#23 整體驗收。#24 暫緩。無法取證時保留開放狀態與明確 blocker。

## 6. 本輪交付

#17 靜態原始碼盤點及設計方案：PARTIAL。實機取證：NOT_RUN。#20 追加使用者要求已更新；本文件不改動產品程式、代理配置或既有安全契約。
