# 替身 StuntLoc

開源、免費的 Android 模擬定位**測試工具**。拿來測你自己寫的定位相關程式：地理圍欄、路線追蹤，以及「偵測到模擬定位就拒絕」的那條程式碼路徑。

> 你丟出去的每個假位置，Android 都會貼上一張「這是假的」貼紙。我撕不掉，課金撕不掉，拜拜也撕不掉。

## 它是什麼、不是什麼

- 走 Android 正規的 test provider API（`LocationManager.addTestProvider`），不需要 root。
- 每一筆位置都帶 `isMock() == true`。這個標記是系統強制加的，本工具**刻意不隱藏**，也沒有任何反偵測功能。
- 會檢查模擬定位的 App（打卡、點名、部分銀行）一眼就看得到。請不要拿來欺騙別人或規避出勤系統。

## 功能

- 地名搜尋選點（系統 Geocoder），中文地圖（MapLibre + OpenFreeMap）
- 固定座標推送、GPX 路線播放（速度可調、可循環）
- 地理圍欄測試情境：中心、邊界內 1 m、邊界外 1 m、瞬移 50 km，每一項都寫明系統「應該」怎麼反應
- 推送後讀回比對，確認授權真的生效，而不是只看 API 有沒有丟例外

## 需求

- Android 12（API 31）以上
- 開發人員選項 →「選取模擬位置應用程式」選替身

## 建置

```bash
./gradlew :core:test                                    # 純 Kotlin 座標、路線、情境與工作階段單元測試
./gradlew :app:testDebugUnitTest :app:assembleDebug     # Android 單元測試與 debug APK
./gradlew :app:lintDebug :app:assembleRelease           # Lint 與 release build 檢查
```

- **Release 簽章**：在 `~/.gradle/gradle.properties` 設 `stuntloc.keystore`、`stuntloc.keystorePassword`（選填 `stuntloc.keyAlias`、`stuntloc.keyPassword`）；沒設時 `assembleRelease` 產出未簽章 APK。
- **JDK 21（必要）**：`:core` 固定使用 `jvmToolchain(21)`（Gradle 9.7.0）；請安裝 Eclipse Temurin 21（例如透過 `sdkman`、`apt` 或 GitHub Actions `actions/setup-java@v4`），並搭配 Android SDK（`compileSdk 37.2`，`targetSdk 36`，`minSdk 31`）。
- 在 aarch64 Linux 上建置請看 [tools/build-apk.sh](tools/build-apk.sh)。
- 設計細節見 [DESIGN.md](DESIGN.md)（現行以 §6.11 定稿為主，舊版衝突項已於 §6.11.5 列為作廢）；現行交付路線與問題追蹤見 [docs/reviews/2026-12-03-v3-delivery-roadmap.md](docs/reviews/2026-12-03-v3-delivery-roadmap.md)。

## 授權

程式碼：[Apache License 2.0](LICENSE)。字型：JetBrains Mono、Space Grotesk，皆為 SIL OFL 1.1，見 [licenses/](licenses/)。

介面風格受《明日方舟：終末地》啟發，未使用任何該遊戲的素材、字型或標誌。
