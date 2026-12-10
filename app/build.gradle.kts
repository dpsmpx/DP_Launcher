plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
val historyAssets = layout.buildDirectory.dir("generated/dpReleaseHistory")
val copyReleaseHistory = tasks.register<Sync>("copyReleaseHistory") {
    from(rootProject.file("docs/release-notes.json"))
    into(historyAssets)
}
android {
    sourceSets.getByName("main").assets.srcDir(historyAssets)
    namespace = "com.dpsmpx.dplauncher"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.dpsmpx.dplauncher"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 26
        targetSdk = 36
        versionCode = 69
        versionName = "0.1.5-dev.69"
    }
    val releaseStore = System.getenv("DP_RELEASE_KEYSTORE")
    val releasePassword = System.getenv("KEYSTORE_PASSWORD")
    val releaseAlias = System.getenv("KEY_ALIAS")
    val releaseKeyPassword = System.getenv("KEY_PASSWORD")
    val releaseValues = listOf(releaseStore, releasePassword, releaseAlias, releaseKeyPassword)
    if (releaseValues.any { !it.isNullOrBlank() }) {
        require(releaseValues.all { !it.isNullOrBlank() }) { "Incomplete release signing configuration" }
        signingConfigs.create("production") {
            storeFile = file(releaseStore!!)
            storePassword = releasePassword
            keyAlias = releaseAlias
            keyPassword = releaseKeyPassword
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("production")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
tasks.named("preBuild").configure { dependsOn(copyReleaseHistory) }
// Only the disposable emulator upgrade probe may override a debug APK code.
// Production release identity and signing are deliberately unaffected.
androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        providers.gradleProperty("dpQaUpgradeVersionCode").orNull?.let { raw ->
            require(System.getenv("DP_DISPOSABLE_EMULATOR") == "true")
            val code = raw.toInt()
            require(code > 0)
            variant.outputs.forEach { it.versionCode.set(code) }
        }
    }
}
dependencies {
    implementation("androidx.media3:media3-transformer:1.8.1")
    implementation("androidx.media3:media3-effect:1.8.1")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
