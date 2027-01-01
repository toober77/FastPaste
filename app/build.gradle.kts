plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    id("com.github.toober77.appupdater.android-app")
}

// 發行管道 flavor、正式版簽章、releaseGithub／releasePlay 與 Play Manifest 檢查由 AppUpdater 共用外掛提供
appUpdaterApp {
    signingPropertiesPath.set("/home/box/keystores/fastpaste.properties")
    signingPropertiesEnvVar.set("FASTPASTE_SIGNING_PROPS") // 選用：以環境變數改指定 properties 檔
    signingEnvPrefix.set("FASTPASTE") // 選用：FASTPASTE_STORE_FILE／FASTPASTE_STORE_PASSWORD／FASTPASTE_KEY_ALIAS／FASTPASTE_KEY_PASSWORD
}

android {
    namespace = "com.github.toober77.fastpaste"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.github.toober77.fastpaste"
        minSdk = 33
        targetSdk = 35
        versionCode = 6
        versionName = "1.5"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        // Native libs are tiny; keep arm64 for real devices (minSdk 33).
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        // Optional: minify debug build (same debug signing by default).
        create("minifyDebug") {
            initWith(getByName("debug"))
            isMinifyEnabled = true
            isShrinkResources = true
            matchingFallbacks += listOf("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
    }
    sourceSets {
        // Exported Room schemas are needed by MigrationTestHelper in instrumented tests.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    // Exported Room schemas (app/schemas) are committed so future migrations can be verified.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.reorderable)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.sqlite.jdbc)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    // 共用更新元件 AppUpdater（git submodule）
    // GitHub 版：查 GitHub Release + 下載 APK + 安裝
    "githubImplementation"(project(":updater-github"))
    // Play 版：Google Play 應用程式內更新，或打開 Play 商店頁（不含 APK 下載與安裝權限）
    "playImplementation"(project(":updater-play"))
    // Compose 更新入口：UpdateIconButton、AboutUpdateSection
    implementation(project(":updater-compose"))
}
