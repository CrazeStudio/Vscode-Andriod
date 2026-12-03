plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

// Fixed signing key kept in the repo (created once by the workflow), so every build is signed the same way
// and a new APK installs over the old one without losing the downloaded Linux system.
val ks = rootProject.file("keystore/vscode.keystore")

android {
    namespace = "com.craze.vscode"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.craze.vscode"
        minSdk = 26
        targetSdk = 28 // keeps legacy storage + exec behaviour that proot relies on
        versionCode = 1
        versionName = "1.0.0"
        ndk { abiFilters += "arm64-v8a" }
    }
    signingConfigs {
        if (ks.exists()) {
            create("app") {
                storeFile = ks
                storePassword = "vscode-android"
                keyAlias = "vscode"
                keyPassword = "vscode-android"
            }
        }
    }
    buildTypes {
        getByName("debug") {
            if (ks.exists()) signingConfig = signingConfigs.getByName("app")
        }
        getByName("release") {
            isMinifyEnabled = false
            if (ks.exists()) signingConfig = signingConfigs.getByName("app")
        }
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    packaging { jniLibs { useLegacyPackaging = true } } // extract libproot.so so it can be executed
    androidResources { noCompress += listOf("sh", "html", "xml", "txt", "json") }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
