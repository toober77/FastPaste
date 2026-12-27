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

## 簽章

Release 簽章從外部 properties 檔讀取（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`），路徑可用環境變數 `FASTPASTE_SIGNING_PROPS` 指定，預設為 `/home/box/keystores/fastpaste.properties`。找不到該檔或 keystore 時，release 會產出未簽章的檔案而不會建置失敗。金鑰與密碼絕不放進 repo。

v1.3 起改用正式 release 金鑰簽章。從 v1.2 或更舊版本（debug 簽章）升級時，請先在舊版右上角 ⋮ 選單「匯出備份」，解除安裝舊版，安裝 v1.3 後再用 ⋮ 選單「匯入備份」還原。
