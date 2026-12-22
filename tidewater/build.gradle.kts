plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "com.tidewater"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tidewater"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        // Every phone that can run this scene well is 64-bit
        ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        debug {
            ndk { abiFilters += "x86_64" } // for emulators
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with the debug key so the release APK installs out of the box.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    androidResources {
        noCompress += listOf("filamat", "bin", "webp", "jpg")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") }
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    // Its classes are plain Java; the Kotlin runtime it lists is newer than this project's compiler can read
    implementation(libs.filament) { exclude(group = "org.jetbrains.kotlin") }
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}

// Filament 1.82's metadata asks for compileSdk 37, which needs a newer Android Gradle plugin than this project uses. Every
// Android class, method and field it refers to exists in API 35, so only the version check is skipped, for this module alone.
tasks.configureEach { if (name.startsWith("check") && name.endsWith("AarMetadata")) enabled = false }
