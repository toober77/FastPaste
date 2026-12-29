# Fast Paste

Android 快速貼上小工具（片段清單、編輯、置頂、收藏、拖曳自訂排序、JSON 備份／還原、桌面小工具、快速設定面板）。

## 發行變體（productFlavors）

專案以 `distribution` flavor dimension 分成兩個變體，套件名（applicationId）相同：

| Flavor | 說明 |
| --- | --- |
| `github` | 透過共用 lib [AppUpdater](https://github.com/toober77/AppUpdater)（git submodule）檢查 GitHub Releases 更新：開啟主畫面時背景靜默檢查、⋮ 小紅點、⋮ 選單「檢查更新」、下載並安裝。`INTERNET`、`REQUEST_INSTALL_PACKAGES` 與更新用 FileProvider 由 lib 帶入。 |
| `play` | 接 AppUpdater 的 Play 模組（Play 應用程式內更新），但不顯示小紅點與「檢查更新」，也沒有 `INTERNET`、`REQUEST_INSTALL_PACKAGES` 與更新用 FileProvider，供 Google Play 上架。 |

## 建置

```bash
# 下載含 submodule 的專案
git clone --recursive https://github.com/toober77/FastPaste.git
# 已下載的專案：
git submodule update --init

# GitHub Release APK
./gradlew releaseGithub        # 等同 ./gradlew assembleGithubRelease

# Google Play AAB
./gradlew releasePlay          # 等同 ./gradlew bundlePlayRelease
```

## 測試

```bash
./gradlew testGithubDebugUnitTest testPlayDebugUnitTest
```

## 簽章

Release 簽章從外部 properties 檔讀取（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`），路徑可用環境變數 `FASTPASTE_SIGNING_PROPS` 指定，預設為 `/home/box/keystores/fastpaste.properties`。找不到該檔或 keystore 時，release 會產出未簽章的檔案而不會建置失敗。金鑰與密碼絕不放進 repo。

v1.3 起改用正式 release 金鑰簽章。從 v1.2 或更舊版本（debug 簽章）升級時，請先在舊版右上角 ⋮ 選單「匯出備份」，解除安裝舊版，安裝 v1.3 或更新的正式版後再用 ⋮ 選單「匯入備份」還原。v1.3 之後的正式版可以直接互相覆蓋更新。
