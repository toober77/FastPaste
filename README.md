# Fast Paste

Android 快速貼上小工具（片段清單、編輯、置頂、收藏、拖曳自訂排序、JSON 備份／還原、桌面小工具、快速設定面板）。

## 發行變體（productFlavors）

專案以 `distribution` flavor dimension 分成兩個變體，套件名（applicationId）相同：

| Flavor | 說明 |
| --- | --- |
| `github` | 保留 GitHub Releases 檢查更新（背景靜默檢查、手動「檢查更新」、下載並安裝），含 `INTERNET`、`REQUEST_INSTALL_PACKAGES` 與更新用 FileProvider。 |
| `play` | 不含任何自我更新程式與更新 UI，也沒有上述權限與 FileProvider，供 Google Play 上架。 |

## 建置

```bash
# GitHub Release APK
./gradlew assembleGithubRelease

# Google Play AAB
./gradlew bundlePlayRelease
```

## 測試

```bash
./gradlew testGithubDebugUnitTest testPlayDebugUnitTest
```
