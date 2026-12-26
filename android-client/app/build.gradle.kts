plugins {
    id("com.android.application")
}

android {
    namespace = "com.liukai.sonovel"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.liukai.sonovel"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Personal sideload build: signed with the standard Android debug key.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
