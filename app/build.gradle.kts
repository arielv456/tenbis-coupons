plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "tenbis.app"

    // Android Lint: the errors that were there when lint was set up are in lint-baseline.xml; new ones fail `check`.
    lint {
        baseline = file("lint-baseline.xml")
        warningsAsErrors = false
        abortOnError = true
    }
    compileSdk =
        libs.versions.android.compileSdk
            .get()
            .toInt()

    defaultConfig {
        applicationId = "app.tenbiscoupons"
        minSdk =
            libs.versions.android.minSdk
                .get()
                .toInt()
        targetSdk =
            libs.versions.android.targetSdk
                .get()
                .toInt()
        versionCode = 1
        versionName = "0.1.0"
        androidResources.localeFilters += listOf("iw", "en")
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            // R8: smaller, faster code. Profile and benchmark only this build, never debug.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // A personal app that is never published: signed with the local debug key, so the
            // release build installs over the debug one and keeps the vouchers on the phone.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    // Made-up vouchers (DebugHooks) for debug builds and for the builds the baseline profile is
    // recorded on. The real release build gets the empty stub in src/release.
    sourceSets {
        getByName("debug").kotlin.directories.add("src/demo/kotlin")
    }

    testOptions {
        unitTests.all { it.useJUnitPlatform() }
    }
}

kotlin { jvmToolchain(17) }

// The baseline-profile plugin adds these build types after the block above. They copy the release
// source set, so the empty stub is added to the real release variant only, not through sourceSets.
androidComponents {
    onVariants(selector().withBuildType("release")) { it.sources.kotlin?.addStaticSourceDirectory("src/noDemo/kotlin") }
    onVariants(selector().withBuildType("nonMinifiedRelease")) { it.sources.kotlin?.addStaticSourceDirectory("src/demo/kotlin") }
    onVariants(selector().withBuildType("benchmarkRelease")) { it.sources.kotlin?.addStaticSourceDirectory("src/demo/kotlin") }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":tenbis-client"))

    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.process)
    implementation(libs.nav.compose)
    implementation(libs.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.work.runtime)
    implementation(libs.datastore.preferences)
    implementation(libs.biometric)
    implementation(libs.glance.appwidget)
    implementation(libs.zxing.core)
    implementation(libs.profileinstaller)
    baselineProfile(project(":baselineprofile"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)
    implementation(libs.hilt.lifecycle.viewmodel.compose)

    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.coroutines.test)
    testRuntimeOnly(libs.junit.platform.launcher)
}
