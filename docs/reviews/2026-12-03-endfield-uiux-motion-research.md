# 終末地風格 UI／UX 與動效研究：StuntLoc V3 補充規格

日期：2026-12-03；基準：c7c59a5146ff4d323578db5b681db430b05ce36d。此為研究提案，補充 DESIGN.md §6.11，不直接改寫產品規格或宣稱 V3 已實作。只借用設計語法，保持 StuntLoc 是有明確模擬標記的授權定位測試儀表。

## 1. 研究方法與證據等級

| 等級 | 定義 | 本次資料 |
|---|---|---|
| A | 原作官方一手材料，僅證明公開內容 | 官網、官方影音索引、官方更新公告 |
| B | 具有來源的實機畫面/操作紀錄 | GameWith 操作攻略、PlayCraft 發行商圖庫索引 |
| C | 社群觀察、第三方拆解、先前研究筆記 | 角色選單動畫影片索引、非官方設計規範、舊研究 |
| D | StuntLoc 原創推導與可測規格 | 以下動效時間、色彩面積、版面、效能目標 |

本次可查閱公開頁面、文字描述、影片索引；未逐幀解碼影片、未實機操作遊戲、未重新量測原作色碼。DESIGN.md §6.11 記載的 15 張參考圖及三輪討論屬前一輪專案紀錄，未獨立重驗。不得把 120/200/320ms 或任意 easing 說成原作官方參數。正式視覺驗收前需建立可復核的影格證據表。

### 來源索引

| 編號 | 來源 | 用途／限制 |
|---|---|---|
| S01 | [終末地繁中官網](https://endfield.gryphline.com/zh-tw) | A：官方視覺品牌及媒體入口；官網與遊戲 UI 不可混為一談。 |
| S02 | [官方影音頁](https://endfield.gryphline.com/en-us/video) | A：找原作實機/前瞻；逐幀分析待執行。 |
| S03 | [GRYPHLINE extended gameplay trailer 發布資訊](https://www.gamespress.com/zh-CN/GRYPHLINE-Shares-Extended-Gameplay-Trailer-for-Arknights-Endfield-Alon) | A/B：早期 15 分鐘以上實機素材入口；版本有差異，不當作現行規格。 |
| S04 | [GameWith 設定操作](https://gamewith.jp/akendfield/541429) | B：設定入口、設備負載、預估記憶體、狀態顏色的用途。 |
| S05 | [GameWith 工業系統](https://gamewith.jp/akendfield/539866) | B：工業模式、目標、追蹤、操作上下文。 |
| S06 | [GameWith 編成](https://gamewith.jp/akendfield/540637) | B：獨立系統可由主選單或明確快捷入口抵達。 |
| S07 | [PlayCraft UI 圖庫](https://playcraft.space/gallery/arknights-endfield/) | B：發行商畫面索引，涵蓋 HUD、目標追蹤、角色/武器資訊、獎勵欄；不將其遊戲發售日期當權威。 |
| S08 | [Character Menu Animations in Arknights: Endfield CBT](https://www.youtube.com/watch?v=M2g3MRGWAio) | C：角色選單動效候選素材；CBT 不代表現行版本，未逐幀量測。 |
| S09 | [非官方 endfield-ui 遊戲介面規範](https://icaruszezen.github.io/endfield-ui/design/surfaces/game-ui/) | C：母題比較，不是官方設計系統。 |
| S10 | [非官方 endfield-ui 素材授權告知](https://icaruszezen.github.io/endfield-ui/design/game/) | C：明示部分原作素材沒有授權；不得直接引入原作圖像或標誌。 |
| S11 | [Compose animation quick guide](https://developer.android.com/develop/ui/compose/animation/quick-guide) | 官方 Android 技術證據，非原作風格證據。 |
| S12 | [Compose phases](https://developer.android.com/develop/ui/compose/performance/phases) | 將高頻讀取延後至 layout/draw。 |
| S13 | [Macrobenchmark metrics](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics) | FrameTimingMetric、啟動與量化驗收。 |
| S14 | [Compose accessibility defaults](https://developer.android.com/develop/ui/compose/accessibility/api-defaults) | 觸控目標與語意。 |
| S15 | [Compose accessibility codelab](https://developer.android.com/codelabs/jetpack-compose-accessibility) | TalkBack、語意與實際操作驗證。 |

舊研究承接（使用者先前 2026-09-22 終末地/KLWP HMI 研究）：Global/Flow → Data → State → UI，loading/ready/stale/error，context/mode switch、模組化工作區；視覺避免泛用霓虹 HUD、過多 Glow、RGB glitch 與斜切。早期動效候選是 line draw、stagger、panel 位移及折疊、適量掃描，並非官方 motion spec。2026-10-23 高階動效研究也強調可中斷、工作介面不可被長轉場綁架、避免全畫面 blur/粒子與每張卡片彈跳。Web 動畫技術不直接移植 Android，僅承接設計原則。

## 2. 核心：從遊戲美術轉成可操作的 HMI

終末地式介面值得借鑑的是「操作上下文、儀表、文件面板、資訊層級」，而非一律黑黃、切角或科技裝飾。以 S04–S07 的操作與畫面分類作交叉參考，再以原有 §6.11 的淺色文件面板、暗色場景、實心作用中狀態作產品基線。

| 母題 | StuntLoc 對應 | 不採用 |
|---|---|---|
| Context / mode | 首頁中樞 → 選點、路線、情境、設定；子頁保留狀態/返回/停止入口 | 無意義遊戲式多層選單 |
| 空間與層級 | 地圖是空間層，文件面板是操作層，儀表是狀態層 | 模仿角色立繪、物品欄、遊戲商城 |
| 顏色語意 | 檸檬黃＝選取；琥珀＝主操作；綠＝確認；橙＝需要注意；紅＝失敗 | 用黃色/綠色掩蓋未知與錯誤 |
| 版式 | 中性灰、清晰大小對比、中文主文、英文代碼次文、細線/短分隔 | 微小文字當主要資訊、過度斜切、全域發光 |
| 動態 | 短促有方向、能被操作打斷；動態只傳達已知狀態 | 無限掃描、失去語意的 glitch、不可中斷的演出 |

設計態度：操作工具優先於仿遊戲。開始／停止、錯誤診斷、資料讀取必須可以在動畫完全關閉時使用。

## 3. 版面與元件：對 V3 原案的修正

### 3.1 主頁

保留圓形地圖儀表、60 格歷史環、三組讀數、底部操作磚，但要修正 §6.11 的固定尺寸假設：
- 412dp 寬時可用寬度 380dp（左右各 16dp）；四個 89dp 磚＋三個 8dp 間距正好 380dp，未計 4dp 副板外溢。360dp 寬時必然放不下。優先可伸縮磚、2×2 或可捲動布局，副板計入整體邊界，不壓縮觸控目標。
- 圓盤直徑依實際剩餘區域而不是 screen height − 430dp 的硬公式；字體放大/橫向時縮小或改成矩形地圖，最小控制項可操作。
- 主要座標與主操作不要塞入過窄弧帶；可在緊湊模式移到圓盤下方，保持可讀。
- 首頁和選點頁的地圖用途不同；首頁是只讀預覽，選點是工作空間。手勢衝突、MapLibre surface/layer 疊放與遮罩需實機檢驗。
- Stop 在任何運作中的頁面保留，包含警語、設定、技術說明；不可要求先看動畫才可停止。

### 3.2 其餘頁面

| 頁面 | 主要任務 | 必備狀態 |
|---|---|---|
| 選點 | 搜尋、核對、確認目標 | loading、無結果、失敗、離線、草稿/已保存區分；地圖不可用仍有座標輸入 |
| 路線 | 匯入並檢視資料 | 解析中、成功、失敗、檔名/點數、實際支援欄位、終點語意 |
| 情境 | 在授權測試內查看明確期望 | 輸入錯誤、有效性、操作確認、期望不等於實測結果 |
| 設定 | 更改與確認配置 | 編輯、已保存、無效、載入測試、恢復預設 |
| 警語/技術 | 說明標記與限制 | 穩定閱讀、長文捲動、系統字級、可返回/停止 |

### 3.3 Token 決策

保留 §6.11 色盤作初始值，按用途而非按元件命名：
- Surface: #141414 / #252525 / #E6E5E3 / #C6C6C3。
- Accent: #FFEC00 / #FAC700。兩黃不依色差單獨區分；附形狀、位置或文字。
- Status: #00E5A0 / #F97300 / #FF3B30。對淺底使用獨立可讀文字色，不假定狀態色本身符合所有文字對比需求。
- Typography: Space Grotesk（待引入並附 OFL）、JetBrains Mono、系統中文字體；數據使用 tabular numerals 或穩定格寬。不得將原作字型加入 repo。
- 3dp 小圓角、膠囊操作、細線、少量重疊副板；保留直角資訊結構，不把第三方設計所稱切角當成終末地唯一特徵。
- 4dp spacing grid；主要文字按 4.5:1、非文字重要邊界按 3:1 的專案驗收目標，需針對實際組合測量；48dp 觸控目標，不只看視覺外框。
- 保留品牌識別，但支援大字體、TalkBack、減少動態及高對比替代樣式。

## 4. 動效系統（D 級：原創設計，不是原作逐幀數值）

### 4.1 Motion tokens

| Token | 建議時長 | 曲線／用途 |
|---|---:|---|
| instant | 0ms | 無障礙、停止、安全/錯誤狀態立即更新 |
| micro | 100–120ms | pressed、focus、短線擴張；先確認再美化 |
| control | 160–200ms | 分段選取、局部內容變化 |
| panel | 200–280ms | 面板開合、輕位移 |
| route | 280–320ms | 頁面空間連續性，操作可中斷 |
| stagger | 30–40ms | 最多四個項目，總長 <=400ms |
| enter | - | cubic(0.2,0,0,1) |
| exit | - | cubic(0.3,0,1,1) |

所有數值先作假設，經裝置測試與影格研究才定稿。減少動態時移除非必要位移、閃爍、解碼、遮罩縮放及逐字滾動，保留資訊更新。

### 4.2 動效事件表

| 事件 | 原創建議 | 必須保留的語意／退路 |
|---|---|---|
| 開始/停止 | 立即改狀態、短按壓填色 | 未確認不得顯示成功；停止不等待動畫 |
| 首頁→選點 | 圓形遮罩展開至工作地圖，面板 200ms 入場 | 地圖未準備時交叉淡入；不需要雙地圖同時渲染 |
| 選點→首頁 | 280ms 反向或淡入淡出 | 返回不被動畫阻擋 |
| 其他頁面 | 120ms 淡出＋200ms 淡入、小位移 | 避免多層級跳動，快速操作可取消前一轉場 |
| 膠囊按壓 | 120ms 線長與底色填入 | 文字對比在過渡中仍足夠；焦點可見 |
| 分段切換 | 200ms 作用中色塊滑移 | 選取語意同步更新，不等待色塊 |
| 面板展開 | 標題線先、內容淡入與小位移 | 讀屏順序與觸控區域不依視覺遮罩 |
| 數據更新 | 僅必要位數短滾動，讀數穩定 | 不偽造中間數字，不讓讀屏每秒朗讀 |
| 60 格環 | 狀態/時間資料驅動；無歷史處明確標未知 | 不以 UI 觀察到的 StateFlow 增量假裝完整推送紀錄 |
| 故障 | 即時靜態紅色及原因；可選一次短切片 | 不閃爍、不循環，不延後錯誤資訊 |
| 閒置/背景/遮蔽 | 停止所有非必要動畫 | 服務狀態與畫面可見性分離 |

重要：原 §6.11 用牆上時鐘掃描頭區分 UI 凍結與推送停滯，但系統時間可跳變、StateFlow 可能合併中間更新、畫面恢復也不會補全未觀察時段。環的觀察資料必須有明確來源、時間基準與 unknown/gap 語意；不應以漂亮環形掩蓋缺失資料。此處只規定誠實呈現，不增加定位行為或反偵測能力。

### 4.3 元件遷移矩陣

| 現有元件 | 決策 | 理由 |
|---|---|---|
| Chamfer | DELETE-LATER | 先完成新元件替代，清除舊引用後刪除 |
| EfPanel / EfButton / EfChip | REFINE | 淺面板、深標題、膠囊、可讀語意 |
| StatusCard / ScanlineBackground | REPLACE | 改為有真實資料語意的儀表與靜態場景 |
| FlagIndicator | REFINE | 區分 verified/unverified/failed/stale；快取繪製資源 |
| DigitRoll | REFINE | 穩定欄寬、減少 AnimatedContent 數量、提供靜態退路 |
| ScrambleText | REFINE | 僅短代碼、可關閉；無障礙讀穩定文字 |
| Reveal | REPLACE | 以淡入與位移為主；擦開僅做裝飾，不能遮掉可用控制 |
| Hairline / Decor | KEEP | 限制為資訊分組，不喧賓奪主 |
| TabBar | REPLACE | 首頁磚與子頁 TopStrip；保留可預測的 Android 返回 |
| Motion.kt | REFINE | 集中 tokens，動畫由可見性、減少動態、可信狀態共同決定 |

## 5. Compose 實作與效能

參考 S11–S15：先以 Compose 原生 transition / animate* / graphicsLayer / Canvas 解決，不引入 UE、WebView、GSAP 或額外動效引擎。以狀態為中心，將高頻畫面讀值放至 draw/layout 階段，避免每一幀重建整個 Composition。可快取靜態 Path、Brush；不在每幀重新分配大量漸層及圖層。共享轉場先做可用性與原生地圖相容性試作，再決定是否使用。

- 已有 Motion.kt 將動畫 State 交給 draw lambda 是可保留的優點。其執行條件僅 running 且 RESUMED，不代表工作已驗證或首頁真正可見，需依使用情境修正。
- 檢查 MapLibre 遮罩、地圖樣式切換、Surface 合成與 GL 資源生命週期；不假定 Compose 遮罩在所有實作上都可正常覆蓋。
- 不使用 120Hz 來保證體驗；60Hz 約 16.67ms、90Hz 約 11.11ms、120Hz 約 8.33ms 是理論 frame interval，不是每個 UI 元件可獨佔的 CPU 預算。
- 效能測試使用 release/profileable build，固定裝置、解析度、刷新率、溫度、電源條件；每個 journey 重複至少 10 次，記錄冷/暖快取差異。
- 初始驗收目標（不是實測）：轉場無明顯卡頓，p95 frame overrun <=0ms 為理想目標，jank <=5% 作初始門檻；若不達標，需相對基線與實機證據判定。持續動畫必須證明背景/遮蔽時消失，不宣稱零耗電。
- 量測 journeys：冷啟動、首頁→選點→首頁、搜尋、匯入、切換設定、快速返回、系統動畫關閉、螢幕關閉 30 分鐘。分開記錄 UI 渲染與背景服務成本。
- 裁減順序：故障切片 → 代碼解碼 → 磚進場 → 遮罩縮放 → 非必要環形動畫。資訊、錯誤、停止入口不得裁減。

## 6. 真正的原作動效逐幀研究（待執行清單）

不得將本次影片索引誤認為完成影片分析。下一輪需在合法取得的公開實機影片或使用者自錄畫面上完成：

| 樣本 | 要求 |
|---|---|
| 主選單開合 | 起訖影格、面板與背景的相對運動、是否有遮罩 |
| 地圖/工業模式切換 | 共享空間、操作狀態、層級與退出方式 |
| 角色/武器資訊 | 主體、文字、資訊卡的先後次序與遮蔽 |
| 設定/彈窗 | 標題、內容、選取、按壓及關閉 |
| 異常/提示 | 失敗、注意、成功、無障礙資訊差別 |

每個樣本記錄 URL、版本、平台、影片 fps、時間區間、起始/結束 frame、可觀察行為、量測誤差；換算 duration = frame difference / fps。剪輯轉場、錄影掉幀、CBT 與版本變更必須標記。沒有影格證據的曲線只寫估計，不反推官方實作。圖像只作研究引用，不入公開 repo，不提取原作資源；自繪圖形及授權字體即可。

## 7. 交付工作包與閘門

| 工作包 | 產物 | 依賴 |
|---|---|---|
| UX-01 | 研究證據表＋視覺語法＋設計決策 | S01–S10、舊研究 |
| UX-02 | 狀態/操作/資訊層級規格 | 工程 D01、D10 等 |
| UX-03 | 手機響應式版面與元件 token、原創圖示 | UX-01/02 |
| UX-04 | Motion tokens、可中斷轉場原型 | UX-03 |
| UX-05 | Compose 性能與無障礙測試 | UX-04 |
| UX-06 | 截圖比較、實機操作、最終設計審查 | 前置全部 |

實作階段先確認 M1 安全停止與狀態語意，避免用動畫放大錯誤。每次 PR 列出 KEEP/REFINE/REPLACE/DELETE-LATER、涉及元件、截圖/錄影、測試結果、已知限制。至少覆蓋 360dp、412dp、600dp、橫向、字體放大、TalkBack、減少動態、60/120Hz（硬體支援時）及低階裝置。POCO F8 Ultra 可作高階實機驗收，但不能代表所有 Android 12+ 裝置。

**本次結論：** §6.11 的方向大致合理，最大缺口是把原作參考、產品原創規格與尚未量測的動效混在一起，以及沒有完整的可見性、狀態新鮮度、響應式、無障礙和效能驗收契約。本文件先補齊這些規格，不假裝已看完影片或實作 V3。
