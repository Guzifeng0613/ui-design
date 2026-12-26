plugins {
    id("com.android.application")
}

android {
    namespace = "com.guzifeng.uidesign"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.guzifeng.uidesign"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
