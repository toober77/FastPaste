# Fast Paste

Android 快速貼上小工具（片段清單、編輯、置頂、收藏、拖曳自訂排序、JSON 備份／還原、桌面小工具、快速設定面板）。

## 發行變體（productFlavors）

專案以 `distribution` flavor dimension 分成兩個變體，套件名（applicationId）相同。flavor、正式版簽章、`releaseGithub`／`releasePlay` 與 Play Manifest 檢查由共用 lib [AppUpdater](https://github.com/toober77/AppUpdater)（git submodule，tag v1.1.1）的建置外掛 `com.github.toober77.appupdater.android-app` 提供。

| Flavor | 說明 |
| --- | --- |
| `github` | 透過 AppUpdater 的 `updater-github` 檢查 GitHub Releases 更新。`INTERNET`、`REQUEST_INSTALL_PACKAGES` 與更新用 FileProvider 由 lib 帶入。 |
| `play` | 接 AppUpdater 的 `updater-play`（Play 應用程式內更新），沒有 `REQUEST_INSTALL_PACKAGES` 與更新用 FileProvider，供 Google Play 上架。 |

## 更新入口

- 主畫面標題列右上角：AppUpdater `updater-compose` 的 `UpdateIconButton`（只有圖示，有新版時右上角小紅點，點擊開啟更新視窗）。開啟主畫面時由它背景靜默檢查，每天最多一次；不會自動跳出更新視窗。
- FastPaste 沒有設定頁，因此只放這一個更新入口；右上角 ⋮ 選單維持「匯出備份」、「匯入備份」。
- 更新說明與 GitHub／Google Play 頁面連結都在更新視窗內；從桌面圖示開啟、且更新後第一次開啟時會顯示一次本版更新說明。快速設定面板與小工具不會檢查更新。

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

Release 簽章由 AppUpdater 建置外掛從外部 properties 檔讀取（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`）。預設讀 `/home/box/keystores/fastpaste.properties`；可用環境變數 `FASTPASTE_SIGNING_PROPS` 或 Gradle 參數 `-Pappupdater.signingProperties=<路徑>` 改指定其他 properties 檔。

也可以逐欄位用環境變數提供（前綴 `FASTPASTE`）：`FASTPASTE_STORE_FILE`、`FASTPASTE_STORE_PASSWORD`、`FASTPASTE_KEY_ALIAS`、`FASTPASTE_KEY_PASSWORD`，或用預設前綴 `APPUPDATER_*`。每個欄位的優先順序：Gradle 參數 > `FASTPASTE_*` > `APPUPDATER_*` > properties 檔。找不到完整簽章資料或 keystore 時，release 會產出未簽章的檔案而不會建置失敗。金鑰與密碼絕不放進 repo。

v1.3 起改用正式 release 金鑰簽章。從 v1.2 或更舊版本（debug 簽章）升級時，請先在舊版右上角 ⋮ 選單「匯出備份」，解除安裝舊版，安裝 v1.3 或更新的正式版後再用 ⋮ 選單「匯入備份」還原。v1.3 之後的正式版可以直接互相覆蓋更新。
