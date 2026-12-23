plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.healthypack"
    compileSdk = 35
    defaultConfig { applicationId = "com.healthypack"; minSdk = 35; targetSdk = 35; versionCode = 6; versionName = "1.0.5" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
