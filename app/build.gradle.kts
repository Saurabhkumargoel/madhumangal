plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.ksp)
    alias(libs.plugins.hilt.android)
}

import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties

val versionProps = Properties().apply {
    val propsFile = rootProject.file("version.properties")
    if (propsFile.exists()) {
        FileInputStream(propsFile).use { load(it) }
    }
}
val defaultVersionCode = versionProps.getProperty("VERSION_CODE")?.trim()?.toIntOrNull()
    ?: error("Missing or invalid VERSION_CODE in version.properties")
val defaultVersionName = versionProps.getProperty("VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() }
    ?: error("Missing or invalid VERSION_NAME in version.properties")

val buildTimestamp = SimpleDateFormat("yyyy.MM.dd.HHmm", Locale.US).format(Date())
val enableAbiSplits = project.findProperty("enableAbiSplits")?.toString()?.toBoolean() == true
val versionCodeOverride = project.findProperty("versionCodeOverride")?.toString()?.trim()?.toIntOrNull()
val versionNameOverride = project.findProperty("versionNameOverride")?.toString()?.takeIf { it.isNotBlank() }

val releaseKeystorePath = System.getenv("ANDROID_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
val releaseKeystorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("ANDROID_KEY_ALIAS")?.takeIf { it.isNotBlank() }
val releaseKeyPassword = System.getenv("ANDROID_KEY_PASSWORD")
val hasReleaseSigning = releaseKeystorePath != null &&
    file(releaseKeystorePath).exists() &&
    !releaseKeystorePassword.isNullOrEmpty() &&
    releaseKeyAlias != null &&
    !releaseKeyPassword.isNullOrEmpty()

android {
    namespace = "com.madhumangal"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.madhumangal"
        minSdk = 26
        targetSdk = 36
        versionCode = versionCodeOverride ?: defaultVersionCode
        versionName = versionNameOverride ?: defaultVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    if (enableAbiSplits) {
        splits {
            abi {
                isEnable = true
                reset()
                include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
                isUniversalApk = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(project(":core:plugin-api"))
    implementation(project(":core:kernel"))
    implementation(project(":core:audio"))
    implementation(project(":core:database"))
    implementation(project(":core:security"))
    implementation(project(":plugins:stt-vosk"))
    implementation(project(":plugins:stt-android"))
    implementation(project(":plugins:diarization-sherpa"))
    implementation(project(":plugins:voice-interrupter"))
    implementation(project(":plugins:action-calendar"))
    implementation(project(":plugins:action-alarm"))
    implementation(project(":plugins:trigger-geofence"))
    implementation(project(":plugins:llm-gemini"))
    implementation(project(":plugins:llm-lan-spooler"))
    implementation(project(":plugins:llm-router"))
    implementation(project(":plugins:mode-policies"))
    implementation(project(":plugins:personalization"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.vosk.android) { artifact { type = "aar" } }
    implementation(libs.jna) { artifact { type = "aar" } }

    debugImplementation(libs.androidx.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
}

tasks.register("exportApkToShared") {
    description = "Exports the built APK to .shared directory in the project root"
    doLast {
        val sharedDir = File(rootDir, ".shared")
        if (!sharedDir.exists()) {
            sharedDir.mkdirs()
        }
        val versionName = android.defaultConfig.versionName ?: "unknown"
        val apkSource = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk").get().asFile
        if (apkSource.exists()) {
            val destFile = File(sharedDir, "Madhumangal_v${versionName}_${buildTimestamp}.apk")
            apkSource.copyTo(destFile, overwrite = true)
            println("✅ [EXPORT] Successfully exported APK to: ${destFile.absolutePath} (${destFile.length() / 1024} KB)")
        } else {
            println("⚠️ [EXPORT] APK source not found at: ${apkSource.absolutePath}")
        }
    }
}

if (!enableAbiSplits) {
    tasks.matching { it.name == "assembleDebug" }.configureEach {
        finalizedBy("exportApkToShared")
    }
}
