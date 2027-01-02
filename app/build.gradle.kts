plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "io.github.bitcoinismoral.octopusrescue"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.bitcoinismoral.octopusrescue"
        minSdk = 24
        targetSdk = 35
        versionCode = 10
        versionName = "1.7.0"
    }

    // A fixed, public debug key so test builds from any machine (including CI) can update each other.
    // It is NOT a release key: F-Droid builds and signs its own release APKs.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // The private release key is supplied only by CI for tagged releases (see .github/workflows/build.yml).
        // Without it (for example on F-Droid's build server) the release APK is left unsigned.
        val releaseKeystore = System.getenv("RELEASE_KEYSTORE_PATH")
        if (!releaseKeystore.isNullOrEmpty()) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // F-Droid: don't embed the Google-signed dependency metadata blob.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}
