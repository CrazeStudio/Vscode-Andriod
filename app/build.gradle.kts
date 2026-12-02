plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "com.craze.vscode"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.craze.vscode"
        minSdk = 26
        targetSdk = 28 // keeps legacy storage + exec behaviour that proot relies on
        versionCode = 1
        versionName = "1.0"
        ndk { abiFilters += "arm64-v8a" }
    }
    packaging { jniLibs { useLegacyPackaging = true } } // extract libproot.so so it can be executed
    androidResources { noCompress += listOf("sh", "html", "xml", "txt") }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
