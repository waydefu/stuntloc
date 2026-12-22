# 替身 StuntLoc

開源、免費的 Android 模擬定位**測試工具**。拿來測你自己寫的定位相關程式：地理圍欄、路線追蹤，以及「偵測到模擬定位就拒絕」的那條程式碼路徑。

> 你丟出去的每個假位置，Android 都會貼上一張「這是假的」貼紙。我撕不掉，課金撕不掉，拜拜也撕不掉。

## 它是什麼、不是什麼

- 走 Android 正規的 test provider API（`LocationManager.addTestProvider`），不需要 root。
- 每一筆位置都帶 `isMock() == true`。這個標記是系統強制加的，本工具**刻意不隱藏**，也沒有任何反偵測功能。
- 會檢查模擬定位的 App（打卡、點名、部分銀行）一眼就看得到。請不要拿來欺騙別人或規避出勤系統。

## 功能

- 地名搜尋選點（系統 Geocoder），中文地圖（MapLibre + OpenFreeMap）
- 常用地點（可命名，最多 20 個）與最近 5 個設過的目標，只存在手機上，不會備份
- 固定座標推送、GPX 路線播放（速度可調、可循環）
- 地理圍欄測試情境：中心、邊界內 1 m、邊界外 1 m、瞬移 50 km，每一項都寫明系統「應該」怎麼反應
- 推送後讀回比對，確認授權真的生效，而不是只看 API 有沒有丟例外

## 需求

- Android 12（API 31）以上，64 位元 ARM（`arm64-v8a`）。正式版 APK 只含這一種，少數跑 32 位元系統的入門機裝不了
- 開發人員選項 →「選取模擬位置應用程式」選替身

## 建置

```bash
./gradlew :core:test                                    # 純 Kotlin 座標、路線、情境與工作階段單元測試
./gradlew :app:testDebugUnitTest :app:assembleDebug     # Android 單元測試與 debug APK
./gradlew :app:lintDebug :app:assembleRelease           # Lint 與 release build 檢查
```

- **Release 簽章**：在 `~/.gradle/gradle.properties` 設 `stuntloc.keystore`、`stuntloc.keystorePassword`（選填 `stuntloc.keyAlias`、`stuntloc.keyPassword`）；沒設時 `assembleRelease` 產出未簽章 APK。
- **ABI**：release 只含 `arm64-v8a`；debug 多含 `x86_64` 給模擬器用。
- **JDK 21（必要）**：`:core` 固定使用 `jvmToolchain(21)`（Gradle 9.7.0）；請安裝 Eclipse Temurin 21（例如透過 `sdkman`、`apt` 或 GitHub Actions `actions/setup-java@v4`），並搭配 Android SDK（`compileSdk 37.2`，`targetSdk 36`，`minSdk 31`）。
- `tools/*.sh` 是作者自己主機（aarch64 Linux）的建置與實機取證腳本，一般環境用上面的 `./gradlew` 即可。
- 設計細節見 [DESIGN.md](DESIGN.md)（現行介面以 §6.12 霓虹拇指弧為準，作廢項列在該節）。

## 發布

1. 開 PR 調高 `app/build.gradle.kts` 的 `versionCode` 與 `versionName`，合併到 `main`。
2. 在該 commit 推 tag `v<versionName>`（例如 `v0.2.0`）。[release.yml](.github/workflows/release.yml) 會跑單元測試、建置並簽章、驗證簽章，再把 APK、SHA-256 與 R8 對照表放上 GitHub Release；tag 不在 `main` 上或與版本不符就失敗。

需要的 repository secrets：`STUNTLOC_KEYSTORE_BASE64`（keystore 檔的 base64）、`STUNTLOC_KEYSTORE_PASSWORD`；別名不是 `stuntloc` 或金鑰密碼與 keystore 不同時，再加 `STUNTLOC_KEY_ALIAS`、`STUNTLOC_KEY_PASSWORD`。必須是 v0.1.0 用的同一把金鑰，否則已安裝的人無法直接更新。

## 回報問題與貢獻

- 錯誤與建議請開 [GitHub Issue](https://github.com/waydefu/stuntloc/issues)，附 Android 版本、機型與重現步驟。
- 歡迎 PR；送出前請跑過上面的測試與 Lint。
- 隱藏 `isMock()`、繞過模擬定位偵測之類的反偵測功能不會接受。

## 授權

程式碼：[Apache License 2.0](LICENSE)。字型：JetBrains Mono、Oxanium，皆為 SIL OFL 1.1，見 [licenses/](licenses/)。

地圖資料 © [OpenStreetMap](https://www.openstreetmap.org/copyright) 貢獻者，依 ODbL 1.0 授權；向量圖磚 © [OpenMapTiles](https://openmaptiles.org/)（CC BY 4.0），由 [OpenFreeMap](https://openfreemap.org/) 免費提供。地圖引擎 [MapLibre Native](https://github.com/maplibre/maplibre-native)（BSD 2-Clause）與 [MapLibre Compose](https://github.com/maplibre/maplibre-compose)（BSD 3-Clause）。App 內地圖下方的出處依授權保留。

介面風格受《明日方舟：終末地》啟發，未使用任何該遊戲的素材、字型或標誌。
