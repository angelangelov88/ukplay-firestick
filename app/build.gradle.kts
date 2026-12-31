import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Stream addresses, one per channel, from the git-ignored streams.properties (see
// streams.example.properties). A channel left empty opens its broadcaster's app instead.
// The addresses end up inside the APK, so don't share the APK.
val streams = Properties().apply {
    val file = rootProject.file("streams.properties")
    if (file.exists()) file.reader(Charsets.UTF_8).use { load(it) }
}

// As a Java string literal for BuildConfig.
fun javaString(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "local.ukplay.firestick"
    compileSdk = 34

    defaultConfig {
        applicationId = "local.ukplay.firestick"
        // Fire OS 5 (the oldest Fire TV Sticks) is Android 5.1, API 22.
        minSdk = 22
        targetSdk = 34
        // Raise versionCode whenever the icon changes (the Fire TV launcher caches tiles).
        versionCode = 19
        versionName = "1.18"
        for (key in listOf("bbc_one", "bbc_two", "itv1", "itv2", "itv3", "itv4", "channel4", "e4", "film4", "bbc_news", "sky_news")) {
            buildConfigField("String", "STREAM_" + key.uppercase(), javaString(streams.getProperty(key, "").trim()))
        }
    }

    // The GitHub release build signs with the key in UKPLAY_KEYSTORE (the PC's debug key, from
    // the SIGNING_KEYSTORE secret), so its APK installs as an update over PC builds and back.
    signingConfigs {
        getByName("debug") {
            System.getenv("UKPLAY_KEYSTORE")?.let { path ->
                storeFile = file(path)
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    val media3 = "1.4.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-exoplayer-dash:$media3")
    implementation("androidx.media3:media3-ui:$media3")
}
