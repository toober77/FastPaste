import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.github.toober77.fastpaste"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.github.toober77.fastpaste"
        minSdk = 33
        targetSdk = 35
        versionCode = 5
        versionName = "1.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        // Native libs are tiny; keep arm64 for real devices (minSdk 33).
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    // Distribution channel: "github" uses the shared AppUpdater lib (updater-github) for GitHub Releases updates,
    // "play" uses updater-play (Play In-App Updates) but hides the update check UI (bool show_update_check=false).
    // Same applicationId for both flavors (no applicationIdSuffix).
    flavorDimensions += "distribution"
    productFlavors {
        create("github") {
            dimension = "distribution"
        }
        create("play") {
            dimension = "distribution"
        }
    }

    // Release signing is read from an external properties file (never committed).
    // If the file (or its keystore) is missing, release builds stay unsigned instead of failing.
    val signingPropsFile = file(System.getenv("FASTPASTE_SIGNING_PROPS") ?: "/home/box/keystores/fastpaste.properties")
    val signingProps = Properties().apply {
        if (signingPropsFile.exists()) signingPropsFile.inputStream().use { load(it) }
    }
    val releaseStoreFile = signingProps.getProperty("storeFile")?.let { file(it) }?.takeIf { it.exists() }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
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
            signingConfig = if (releaseStoreFile != null) signingConfigs.getByName("release") else null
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
}

// 建議的便利指令：APK 給 GitHub、bundle 給 Play
tasks.register("releaseGithub") {
    group = "build"
    description = "建置 GitHub 版 APK"
    dependsOn("assembleGithubRelease")
}
tasks.register("releasePlay") {
    group = "build"
    description = "建置 Play 版 AAB"
    dependsOn("bundlePlayRelease")
}
