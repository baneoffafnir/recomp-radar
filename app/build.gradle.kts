import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.baselineprofile)
}

// Version name comes from /VERSION (or -PversionName for dev builds). The version code is minutes since
// 1970: it rises with every build and stays above the codes of the 1.x releases.
val appVersion: String = (findProperty("versionName") as String?)
    ?: rootProject.file("VERSION").readText().trim()
val appVersionCode: Int = (findProperty("versionCode") as String?)?.toInt()
    ?: (System.currentTimeMillis() / 60_000).toInt()

// Release signing material lives outside the repo, by default in ~/.local/share/recomp-radar
// (key.p12 + pass). Override with -PsigningDir=/path.
val signingDir = file((findProperty("signingDir") as String?)
    ?: "${System.getProperty("user.home")}/.local/share/recomp-radar")
val keyFile = File(signingDir, "key.p12")
val passFile = File(signingDir, "pass")

android {
    namespace = "app.radar"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "app.radar"
        minSdk = 31
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion
    }

    signingConfigs {
        if (keyFile.exists() && passFile.exists()) {
            create("release") {
                val pass = passFile.readText().trim()
                storeFile = keyFile
                storeType = "pkcs12"
                storePassword = pass
                keyAlias = "radar"
                keyPassword = pass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    sourceSets {
        // The source catalog sits at the repo root so it can also be fetched from GitHub at runtime.
        getByName("main").assets.directories.add("../catalog")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin", "/META-INF/*.version")
    }

    dependenciesInfo {
        // Keeps the APK free of the encrypted dependency blob (F-Droid / reproducibility friendly).
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.work.runtime)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.browser)
    implementation(libs.splashscreen)
    implementation(libs.profileinstaller)
    baselineProfile(project(":baselineprofile"))
}

baselineProfile {
    // Profiles are generated on demand (./gradlew :app:generateBaselineProfile) and committed;
    // release builds just pick up the checked-in files.
    automaticGenerationDuringBuild = false
    dexLayoutOptimization = true
}
