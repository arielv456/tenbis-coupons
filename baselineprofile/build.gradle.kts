// Generates the app's baseline profile: Android compiles the code of these journeys ahead of time,
// so a cold start straight into the checkout is fast from the first run.
//   ANDROID_SERIAL=emulator-5554 ./gradlew :app:generateReleaseBaselineProfile
// Emulator only: the run loads demo vouchers, which erases the ones stored on the device. The
// generator refuses to run on a real phone.
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "tenbis.baselineprofile"
    compileSdk =
        libs.versions.android.compileSdk
            .get()
            .toInt()

    defaultConfig {
        minSdk = 28
        targetSdk =
            libs.versions.android.targetSdk
                .get()
                .toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":app"
}

kotlin { jvmToolchain(17) }

baselineProfile {
    // The device named by ANDROID_SERIAL (an emulator; see above).
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.test.junit)
    implementation(libs.uiautomator)
    implementation(libs.benchmark.macro.junit4)
}
