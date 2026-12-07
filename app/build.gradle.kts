plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.dpsmpx.dplauncher"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.dpsmpx.dplauncher"
        minSdk = 30
        targetSdk = 36
        versionCode = 10
        versionName = "0.1.0-dev.10"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies { testImplementation("junit:junit:4.13.2") }
