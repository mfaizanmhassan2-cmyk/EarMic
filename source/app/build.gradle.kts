plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.example.earmic"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.earmic"
        minSdk = 26
        targetSdk = 35
        versionCode = 1619
        versionName = "2.10"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
