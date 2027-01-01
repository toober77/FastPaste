pluginManagement {
    includeBuild("AppUpdater/build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Fast Paste"
include(":app")

// 共用更新元件 AppUpdater（git submodule，固定在 tag v1.1.1）；不 include sample
include(":updater-core", ":updater-github", ":updater-play")
project(":updater-core").projectDir = file("AppUpdater/updater-core")
project(":updater-github").projectDir = file("AppUpdater/updater-github")
project(":updater-play").projectDir = file("AppUpdater/updater-play")
// Compose 更新入口（UpdateIconButton、AboutUpdateSection）
include(":updater-compose")
project(":updater-compose").projectDir = file("AppUpdater/updater-compose")
