plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "app.radar.baselineprofile"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 31
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    targetProjectPath = ":app"
}

// Runs on a connected device or emulator (API 33+ needs no root).
baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.junit.ext)
    implementation(libs.uiautomator)
    implementation(libs.benchmark.macro)
}
