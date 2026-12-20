# 安全政策

## 回報漏洞

請不要在公開 Issue 貼出可利用的細節。請用 GitHub 的[私下回報](https://github.com/waydefu/stuntloc/security/advisories/new)，並附上版本或 commit、裝置與 Android 版本、重現步驟和影響。

修正只進 `main` 與下一個發行版。在已發行版本上發現的問題，也歡迎回報；請盡量先確認 `main` 是否仍有同樣問題。

## 範圍

屬於安全問題的例子：其他 App 能未經授權操控正式版的替身、匯入的 GPX 檔造成當機或讀寫到不該碰的資料、位置資料外流。

「其他 App 看得出位置是模擬的」是刻意保留的設計，不是漏洞。

debug 版刻意保留測試用的啟動參數，其他 App 能觸發它，也不算漏洞。
