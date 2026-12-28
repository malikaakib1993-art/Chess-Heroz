import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.chessheroz.offline"
    compileSdk = 36
    defaultConfig {
        // The name in the store. It can never change after the first upload.
        applicationId = "com.obsidiangambit.chess"
        minSdk = 23
        // Google Play takes new apps only for Android 16 or higher since 31 August 2026.
        targetSdk = 36
        // Every build from GitHub gets a higher number, so it installs over the last one.
        versionCode = 100 + (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0)
        versionName = "0.9.0"
    }
    // Public numbers of the Facebook app, from app/facebook.properties; without them there is no Facebook button.
    val facebook = Properties().apply { file("facebook.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
    defaultConfig {
        resValue("string", "facebook_app_id", facebook.getProperty("app_id", "0").trim())
        resValue("string", "facebook_client_token", facebook.getProperty("client_token", "0").trim())
        manifestPlaceholders["facebookScheme"] = "fb" + facebook.getProperty("app_id", "0").trim()
    }
    signingConfigs {
        // A fixed key keeps the player's progress when a new build is installed over an old one.
        // It is public, so it proves nothing about who made a build: use a private key for a store release.
        getByName("debug") {
            storeFile = file("signing/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    // The store build is signed with a private key that is never in the repository; see docs/RELEASE.md.
    val releaseKey = System.getenv("RELEASE_STORE_FILE")
    if (!releaseKey.isNullOrEmpty()) signingConfigs.create("release") {
        storeFile = file(releaseKey)
        storePassword = System.getenv("RELEASE_STORE_PASSWORD")
        keyAlias = System.getenv("RELEASE_KEY_ALIAS")
        keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
    }
    buildTypes { getByName("release") { signingConfig = signingConfigs.findByName("release") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // The windows of Google and Facebook; everything else about accounts is plain HTTPS in Accounts.kt.
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.facebook.android:facebook-login:18.0.3")
    testImplementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
}
