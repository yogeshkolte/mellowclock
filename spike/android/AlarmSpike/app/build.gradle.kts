// Spike 0 Android test app. Not shipped. AGP 9 compiles Kotlin itself (built-in Kotlin).
plugins {
    id("com.android.application")
}

android {
    namespace = "app.mellowclock.spike"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.mellowclock.spike"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "spike"
    }
    androidResources { noCompress += "wav" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.18.0")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
}
