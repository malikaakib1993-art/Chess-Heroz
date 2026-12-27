plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.chessheroz.offline"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.chessheroz.offline"
        minSdk = 23
        targetSdk = 35
        // Every build from GitHub gets a higher number, so it installs over the last one.
        versionCode = 100 + (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0)
        versionName = "0.3.0"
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
    packaging {
        jniLibs {
            // The engines are programs, not libraries: Android must unpack them to be able to start them.
            useLegacyPackaging = true
            keepDebugSymbols += "**/*.so"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
