plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

val appVersionName = "1.0.0"
val appVersionCode = 1

android {
    namespace = "com.nemotron.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nemotron.tv"
        minSdk = 23
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName

        // ===== 14 endpoint (Section 3.1) =====
        buildConfigField("String", "SOURCE_MASTER", "\"https://master-gohanma.pages.dev/\"")
        buildConfigField("String", "SOURCE_MASTER_EVENTS", "\"https://master-gohanma.pages.dev/live\"")
        buildConfigField("String", "SOURCE_MASTER_VOD", "\"https://master-gohanma.pages.dev/vod\"")
        buildConfigField("String", "SOURCE_MASTER_ADULT", "\"https://master-gohanma.pages.dev/adult\"")
        buildConfigField("String", "SOURCE_DRAMA", "\"https://raw.githubusercontent.com/hanmago/live/refs/heads/main/drama\"")
        buildConfigField("String", "SOURCE_AUTOLIVE1", "\"https://raw.githubusercontent.com/abusaeeidx/BDxTV/refs/heads/main/playlist_s.m3u\"")
        buildConfigField("String", "SOURCE_AUTOLIVE2", "\"https://autolive.dzulqadah2026.workers.dev\"")
        buildConfigField("String", "NEMOTRON_UPDATE_URL", "\"https://raw.githubusercontent.com/dugongyete-ui/nemotron-tv/main/update.json\"")
        buildConfigField("String", "STANDBY_VIDEO_PRIMARY", "\"https://github.com/dugongyete-ui/nemotron-tv/releases/download/v1.0.0/64747f90-ec19-11f1-a340-39a5ef35d2c5.mp4\"")
        buildConfigField("String", "STANDBY_VIDEO_FALLBACK", "\"https://raw.githubusercontent.com/hwijaya2025-spec/update/main/zouoffline.mp4\"")
        buildConfigField("String", "EPG_DEFAULT_URL", "\"https://epgshare01.online/epgshare01/epg_ripper_ID1.xml.gz\"")
        buildConfigField("String", "LOGO_CDN_BASE", "\"https://raw.githubusercontent.com/luthpunk/aura-tv-assets/main/logos/\"")
        buildConfigField("String", "YT_INNERTUBE", "\"https://www.youtube.com/youtubei/v1/player\"")

        ndk {
            abiFilters.addAll(listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"))
        }
    }

    // ===== ABI splits: universal + 4 ABI = 5 APK (Section 9.1) =====
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    // ===== Penamaan APK: NemotronTV-v{version}-{abi}-vc{code}.apk =====
    tasks.matching { it.name == "assembleRelease" }.configureEach {
        doLast {
            val outDir = file("build/outputs/apk/release")
            outDir.listFiles()?.forEach { f ->
                val m = Regex("app-(.+)-release\\.apk").find(f.name)
                if (m != null) {
                    val abi = m.groupValues[1]
                    val newName = "NemotronTV-v${appVersionName}-${abi}-vc${appVersionCode}.apk"
                    val dst = File(outDir, newName)
                    if (f.name != newName && dst.exists().not()) {
                        f.renameTo(dst)
                    } else if (f.name != newName) {
                        f.delete()
                    }
                }
            }
        }
    }

    // ===== Signing: env vars (CI) dengan fallback keystore lokal (Section 9.3) =====
    val ksFile = System.getenv("SIGNING_KEYSTORE_FILE")
        ?: if (file("../keystore/nemotron-tv-release.keystore").exists()) "../keystore/nemotron-tv-release.keystore" else null
    if (ksFile != null) {
        signingConfigs {
            create("release") {
                storeFile = file(ksFile)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD") ?: "nemotrontv2026"
                keyAlias = System.getenv("SIGNING_KEY_ALIAS") ?: "nemotrontv"
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD") ?: "nemotrontv2026"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (ksFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            isMinifyEnabled = false
            if (ksFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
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
        buildConfig = true
        viewBinding = true
    }
    packaging {
        resources {
            excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1")
        }
    }
}

dependencies {
    // Core UI native (WhatsApp/Instagram style: View/XML)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")

    // Player (DRM classes sudah termasuk dalam media3-exoplayer)
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")

    // Network
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")

    // Async
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Database
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Background
    implementation("androidx.work:work-runtime-ktx:2.10.0")
}
