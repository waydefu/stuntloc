# StuntLoc Round 5：技術交叉審查與局部 JVM 重現

日期：2026-12-03（Asia/Taipei）。產品審查基準 [c7c59a5146ff4d323578db5b681db430b05ce36d](https://github.com/waydefu/stuntloc/commit/c7c59a5146ff4d323578db5b681db430b05ce36d)；報告基準 54433b3c0de6b1d6c4ab334d2a9199b9115fdd36。本文件補充前四份報告，修正測試數量口徑、提供明確原始碼行號及局部重現結果。僅授權測試範圍，維持可見的 mock 標記、使用者停止權及診斷誠實性；不涉及第三方偵測規避。

## 1. 方法與限制

透過 GitHub 讀取固定版本原始碼、Gradle 配置、Manifest、六個核心測試檔及 UI 元件；以 Android 官方文件交叉核對平台行為。另於本地 OpenJDK 21.0.12.1 / kotlinc 1.9.0，以人工抽取的 GpxParser 解析邏輯、座標合法性及資料類別建立隔離重現程式，執行六個 XML fixture。原始專案的 Kotlin 版本不同；環境無法解析 github.com，未完整 clone、未執行 Gradle、Lint 或 Android 測試。局部 JVM 結果不能代表完整 repository 或 Android XML provider 的行為，也不是 65 個 JUnit 測試的執行結果。未新增功能程式碼、未實機操作、未取得原作逐幀素材。

## 2. 技術觀察（T01–T12）

主追蹤仍沿用 STL-01–40。本輪 T01–12 有勘誤、確認與新細化，不另計為 12 個獨立 Bug。P0–P3 為審查優先級建議。

| ID | 優先 | 證據等級 | 觀察 | 來源 | 驗收及關聯 |
|---|---|---|---|---|---|
| T01 | P1 | 原始碼計數 | 六個測試檔共有 65 個 @Test 註解，DESIGN §8 的 54 與版本清單註解的 52 為舊紀錄。 | [DESIGN.md §8](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/DESIGN.md#8-測試)；見下表 | STL-37/40；清楚分開宣告數量與已執行結果。 |
| T02 | P1 | JVM 局部重現 | 非 GPX 根元素含同名 trk/trkpt 時可被接受，現有非 GPX 測試只用無路線元素的 HTML，未命中根因。 | [GpxParser.kt L51–99](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/main/kotlin/dev/stuntloc/route/GpxParser.kt#L51-L99) | STL-17；以根元素及命名空間 fixture 驗收。 |
| T03 | P2 | JVM 局部重現 | 萬用命名空間查詢接受無關 namespace；需明確產品支援範圍，不將其冒充完整 GPX 1.1 驗證。 | [GpxParser.kt L92–109](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/main/kotlin/dev/stuntloc/route/GpxParser.kt#L92-L109) | STL-17；對錯誤 namespace 與相容模式各自定義可預期結果。 |
| T04 | P2 | JVM 局部重現 | 高度欄位允許 NaN，位置類別卻檢查有限值；目前高度未用於 UI 路線操作，並非已證明影響 Android 定位。 | [GpxParser.kt L83–89](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/main/kotlin/dev/stuntloc/route/GpxParser.kt#L83-L89)；[Gpx.kt L12–23](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/main/kotlin/dev/stuntloc/route/Gpx.kt#L12-L23) | D06；資料檢視與文件不得將非有限值顯示為正常高度。 |
| T05 | P1 | 平台 API 核對 | readNBytes(int) 在 API 33 加入，兩個呼叫點及 minSdk 31 已核對；app 配置未見 core library desugaring。 | [GpxParser.kt L43–49](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/main/kotlin/dev/stuntloc/route/GpxParser.kt#L43-L49)；[MapStyleLoader.kt L41–54](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/data/MapStyleLoader.kt#L41-L54)；[build.gradle.kts L15–42](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/build.gradle.kts#L15-L42) | STL-22/R03；API 31/32 實際執行兩種輸入流程，確認沒有連結錯誤；不可由 JDK 21 測試外推。 |
| T06 | P2 | 靜態＋官方文件 | 設定頁接受 http://，Manifest 無 cleartext opt-in，target 36；Android 9+ 預設拒絕明文 URLConnection。使用者可保存不可正常載入的設定。 | [SettingsScreen.kt L69–76](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/SettingsScreen.kt#L69-L76)；[AndroidManifest.xml L34–39](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/AndroidManifest.xml#L34-L39)；[MapStyleLoader.kt L41–54](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/data/MapStyleLoader.kt#L41-L54) | D07/STL-26；拒絕不安全或無效配置，顯示清楚原因，不為此全域開放明文。 |
| T07 | P2 | 靜態 | URL 設定只檢查字首，MapStyleLoader 錯誤日誌輸出完整 URL；若自訂 URL 含查詢憑證，可能進入日誌。 | [SettingsScreen.kt L69–76](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/SettingsScreen.kt#L69-L76)；[MapStyleLoader.kt L35–39](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/data/MapStyleLoader.kt#L35-L39) | STL-30；release 診斷不得記錄憑證與非必要位置資訊。不是已觀測外洩。 |
| T08 | P2 | 靜態 | Geocoder.isPresent 僅代表有實作，不保證結果、語系或回呼時間；search() 把取消例外也收入 Result，應用層未建立明確搜尋終止語意。 | [PlaceSearch.kt L25–51](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/data/PlaceSearch.kt#L25-L51) | STL-28/29/D08；錯誤、無結果、取消分開呈現。 |
| T09 | P2 | 靜態 | 資料設定讀回只有座標驗證；其餘欄位直接使用儲存值，Flow 亦無讀取例外復原。 | [SettingsStore.kt L39–70](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/data/SettingsStore.kt#L39-L70) | STL-25；不合法或損壞配置不能被視為已確認有效，錯誤可見。 |
| T10 | P2 | 靜態 | 自製 TabBar 僅 clickable，selected 用於顏色；EfChip 雖有 RadioButton role，沒有明確 selected 語意。 | [StuntApp.kt L225–243](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/StuntApp.kt#L225-L243)；[EfChip.kt L25–44](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/components/EfChip.kt#L25-L44) | R12/UX-03；以 Compose semantics tree 及 TalkBack 驗證選取、分組及角色，不能只看顏色。 |
| T11 | P2 | 靜態 | 地圖樣式變更時 produceState 的舊 Result 可暫時留在畫面；result 作 key 會在值改變後重建 MapState，註解「切頁不重建地圖」未證明 renderer 生存期。 | [StuntApp.kt L104–116](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/StuntApp.kt#L104-L116)；[StuntApp.kt L126–150](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/StuntApp.kt#L126-L150) | STL-26/27/R09；明示載入/錯誤，實機驗證地圖資源釋放與配置一致性。 |
| T12 | P2 | 靜態 | RouteScreen 匯入協程無明確進度/互斥狀態，失敗只設 error；仍以舊 tracks/selected 作可用條件。 | [RouteScreen.kt L78–112](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/RouteScreen.kt#L78-L112)；[RouteScreen.kt L149–155](https://github.com/waydefu/stuntloc/blob/c7c59a5146ff4d323578db5b681db430b05ce36d/app/src/main/kotlin/dev/stuntloc/ui/RouteScreen.kt#L149-L155) | STL-18/D03；不同匯入操作的檔名、結果與錯誤清楚分離。 |

官方核對：
- [Android API 32→33 InputStream 差異](https://developer.android.com/sdk/api_diff/33/changes/java.io.InputStream)
- [Android 明文傳輸風險及預設政策](https://developer.android.com/privacy-and-security/risks/cleartext-communications)
- [Geocoder API](https://developer.android.com/reference/android/location/Geocoder) / [GeocodeListener 時間限制](https://developer.android.com/reference/android/location/Geocoder.GeocodeListener.html)
- [Compose Semantics](https://developer.android.com/develop/ui/compose/accessibility/semantics) / [Compose testing](https://developer.android.com/codelabs/jetpack-compose-testing)

## 3. 既有測試數量勘誤（實際靜態計數）

在固定 commit 的六個測試檔逐一計數獨立 @Test 註解行：

| 檔案 | 註解數 |
|---|---:|
| DestinationTest.kt | 7 |
| HaversineTest.kt | 11 |
| InterpolatorTest.kt | 17 |
| LatLngTest.kt | 12 |
| ScenariosTest.kt | 4 |
| GpxParserTest.kt | 14 |
| 合計 | 65 |

這是宣告數，不是 JUnit engine 的 discovery 結果、通過數或覆蓋率；54 全綠是作者歷史紀錄，未提供此版本的獨立執行報告，不應繼續寫「現有 54 個測試」。本補遺取代前稿此類表述，不抹除歷史紀錄。測試來源：[固定版本 core/src/test](https://github.com/waydefu/stuntloc/tree/c7c59a5146ff4d323578db5b681db430b05ce36d/core/src/test)。

## 4. 局部 JVM 重現證據

本輪實際以 kotlinc 編譯人工抽取的 parser 核心並以 Java 執行。保留原本 DocumentBuilderFactory 安全 feature、namespace-aware wildcard 搜尋、座標有限值驗證、toDoubleOrNull 高度解析及 tracks/routes 分支；省略大小/stream 外層，故未測大小限制。實際 fixture 與 stdout 結果如下（座標為任意測試常數，不使用真實個資）：

| Fixture XML | 觀察結果 | 判讀 |
|---|---|---|
| `<gpx><trk><trkseg><trkpt lat='1' lon='2'/></trkseg></trk></gpx>` | ACCEPTED | 無命名空間的正常結構控制樣本 |
| `<html><body>nope</body></html>` | REJECTED IllegalArgumentException | 現有測試類型 |
| `<html><trk><trkpt lat='1' lon='2'/></trk></html>` | ACCEPTED | 非 GPX 根元素接受，確認 T02 |
| `<gpx xmlns='urn:unrelated'><trk><trkpt lat='1' lon='2'/></trk></gpx>` | ACCEPTED | 確認 T03 |
| `<gpx><trk><trkpt lat='1' lon='2'><ele>NaN</ele></trkpt></trk></gpx>` | ACCEPTED，elevationM=NaN | 確認 T04（資料層） |
| `<!DOCTYPE gpx><gpx><trk><trkpt lat='1' lon='2'/></trk></gpx>` | REJECTED SAXParseException | JVM DOCTYPE 安全控制樣本通過 |

結果：六組局部 probe 有實際 stdout，三組暴露輸入契約缺口；DOCTYPE 控制樣本如預期拒絕。未測 Android DOM provider，未宣稱正式 regression suite 已通過。後續於原 repository 以正式 fixture 重現才可將對應問題標記 VERIFIED。

## 5. V3 技術閘門補充

- API 31 是實際最低支援版本，UI 與資料操作必須在 API 31/32 走真實 SDK 路徑；不能以高階 HyperOS 裝置代替版本矩陣。
- 保留 V3 圓盤與文件面板方向，但地圖 style、署名、載入失敗、清除快取及語意層需有獨立驗收；先建立靜態原型，再加入共享轉場。
- UI 選取狀態須有語意屬性，動效與觸覺不是唯一資訊來源。優先保證停止與錯誤資訊可讀；不透過視覺美化掩蓋未確認狀態。
- 原作逐幀 F01–F07 全部仍 NOT MEASURED；先前 proposed motion tokens 為設計假設，不改為實測結果。
- 不引入未授權素材、第三方系統規避或隱藏 mock 標記。

## 6. 審查結論

前四輪報告可作研究與工作追蹤，不是產品發布證明。本輪補足可核對行號、平台文件與局部 JVM 重現，並修正測試數量口徑。T01–12 透過上表關聯原主 ID，40 項主追蹤數保持不變。核心安全、Android 相容、資料層、無障礙及正式 CI 尚待各自驗收；不可將本輪完成等同於功能修復、完整編譯、實機測試或原作逐幀研究完成。
