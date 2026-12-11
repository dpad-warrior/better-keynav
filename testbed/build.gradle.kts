// Screens with known answers for scripts/smoke_test.py. Never released: release.yml builds :app only.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.dpadwarrior.betterkeynav.testbed"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.dpadwarrior.betterkeynav.testbed"
        minSdk = 27
        targetSdk = 36
        versionCode = 1
        versionName = "1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
}
