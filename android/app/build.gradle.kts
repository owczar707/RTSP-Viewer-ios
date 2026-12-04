plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Signing key comes from GitHub Secrets (decoded to a file by the workflow). Without it the
// build falls back to the debug key, which is fine for local builds only.
val releaseKeystore: String? = System.getenv("RTSPVIEWER_KEYSTORE")
val buildNumber: Int = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.rtspviewer.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.rtspviewer.app"
        minSdk = 26 // Android 8.0 – leaves headroom below the Android 12 spare phones
        targetSdk = 35
        versionCode = buildNumber // every CI build installs over the previous one
        versionName = "1.0.$buildNumber"
    }

    signingConfigs {
        create("release") {
            if (releaseKeystore != null) {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("RTSPVIEWER_KEYSTORE_PASSWORD")
                keyAlias = "rtspviewer"
                keyPassword = System.getenv("RTSPVIEWER_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName(if (releaseKeystore != null) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    // ExoPlayer with RTSP (RTP over TCP, H.264/H.265, AAC, G.711, L16)
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-rtsp:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
}
