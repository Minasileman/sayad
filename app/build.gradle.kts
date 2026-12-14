plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.mina.sayad"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.mina.sayad"
        minSdk = 24
        targetSdk = 34
        versionCode = 12200
        versionName = "1.22.0"
    }

    // One stable key for every build, so a new APK installs over the old one
    // instead of being refused for a signature mismatch.
    signingConfigs {
        create("sayad") {
            storeFile = rootProject.file("signing/sayad.jks")
            storePassword = "sayad-2026-sign"
            keyAlias = "sayad"
            keyPassword = "sayad-2026-sign"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("sayad")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("sayad")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
