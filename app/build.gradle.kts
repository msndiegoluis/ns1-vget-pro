plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.chaquopy)
    alias(libs.plugins.google.gms.google.services)
}

android {
    namespace = "com.ns1.vget"
    compileSdk = 35

    signingConfigs {
        create("release") {
            // Keystore NS1 (mesma chave usada nos APKs já publicados).
            // A senha vem de arquivo fora do repo (~/.ns1/release-keystore.pw),
            // pra não ficar versionada no código.
            val pwFile = File(System.getProperty("user.home"), ".ns1/release-keystore.pw")
            if (pwFile.exists()) {
                storeFile = File(System.getProperty("user.home"), ".ns1/ns1-release.jks")
                storePassword = pwFile.readText().trim()
                keyAlias = "ns1"
                keyPassword = storePassword
            } else {
                // Fallback: keystore de debug (senão o arquivo de senha existir)
                keyAlias = "androiddebugkey"
                keyPassword = "android"
                storeFile = file("/home/diego/.android/debug.keystore")
                storePassword = "android"
            }
        }
    }

    defaultConfig {
        applicationId = "com.ns1.vget"
        minSdk = 24
        targetSdk = 35
        versionCode = 16
        versionName = "2.0.16"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    chaquopy {
        defaultConfig {
            buildPython("/home/diego/tools/python/bin/python3.14")
            version = "3.14"
            pip {
                options("--upgrade", "--pre")
                install("yt-dlp")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    
    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.navigation)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.coil.compose)

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.google.code.gson:gson:2.11.0")
    // implementation(files("libs/ffmpeg-kit-full-gpl-6.0-2.LTS.aar"))
    implementation("com.moizhassan.ffmpeg:ffmpeg-kit-16kb:6.1.1")
    implementation("com.arthenica:smart-exception-java:0.2.1")
    implementation(libs.lifecycle.runtime.ktx)

    implementation("io.coil-kt:coil:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.config.ktx)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
