# 貢獻指南

## 回報問題

請用 [Issue 範本](https://github.com/waydefu/stuntloc/issues/new/choose)，附上 Android 版本、機型與重現步驟。安全漏洞請改走 [SECURITY.md](SECURITY.md) 的私下管道。

## 不接受的改動

- 隱藏或移除 `isMock()` 標記、繞過模擬定位偵測。
- 以打卡、點名或規避出勤系統為用途的功能與文案。

## 送出 PR

1. 需要 JDK 21 與 Android SDK，版本見 [README](README.md#建置)。
2. 從 `main` 開分支，一個 PR 只處理一件事。
3. 送出前執行：

   ```bash
   ./gradlew :core:test
   ./gradlew :app:testDebugUnitTest :app:assembleDebug
   ./gradlew :app:lintDebug
   ```

4. 依 PR 範本寫明驗證結果；沒有在實機測過的項目寫 `NOT_RUN` 與原因。

`core-test` 與 `android-build` 兩項檢查通過後才能合併。

送出的貢獻依 [Apache License 2.0](LICENSE) 授權。
