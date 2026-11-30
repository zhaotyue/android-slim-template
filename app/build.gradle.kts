import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun sanitizeAppName(raw: String?): String {
    val cleaned = (raw ?: "")
        .replace(Regex("[\\p{Cntrl}]"), " ")
        .trim()
    if (cleaned.isEmpty()) return "SlimApp"
    return cleaned
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("'", "&apos;")
}

val appIdOverride = (findProperty("APP_ID") as String?)?.takeIf { it.isNotBlank() } ?: "com.example.slimapp"
val appNameOverride = sanitizeAppName(findProperty("APP_NAME") as String?)
val abiMode = ((findProperty("ABI_MODE") as String?)?.trim()?.lowercase()) ?: "arm64-v8a"

val keystoreFile = file("${rootDir}/release-keystore.jks")
val keystorePropsFile = file("${rootDir}/keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        load(keystorePropsFile.inputStream())
    }
}
val hasReleaseKey = keystoreFile.exists() && keystorePropsFile.exists()

android {
    namespace = appIdOverride
    compileSdk = 35

    defaultConfig {
        applicationId = appIdOverride
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        resValue("string", "app_name", appNameOverride)
    }

    signingConfigs {
        create("releaseConfig") {
            if (hasReleaseKey) {
                storeFile = keystoreFile
                storePassword = keystoreProps.getProperty("storePassword", "")
                keyAlias = keystoreProps.getProperty("keyAlias", "")
                keyPassword = keystoreProps.getProperty("keyPassword", "")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasReleaseKey) {
                signingConfigs.getByName("releaseConfig")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            when (abiMode) {
                "both" -> include("arm64-v8a", "armeabi-v7a")
                "armeabi-v7a" -> include("armeabi-v7a")
                else -> include("arm64-v8a")
            }
            isUniversalApk = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = false
        buildConfig = false
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/*.version",
                "META-INF/proguard/*",
                "kotlin/**",
                "**.kotlin_builtins",
                "**.kotlin_metadata",
                "DebugProbesKt.bin"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

tasks.register("printSigningStatus") {
    doLast {
        if (hasReleaseKey) {
            println("[SlimApp] Release signing: releaseConfig (release-keystore.jks)")
        } else {
            println("[SlimApp] Release signing: fallback to debug keystore (no release-keystore.jks / keystore.properties)")
        }
    }
}

gradle.taskGraph.whenReady {
    val wantsRelease = allTasks.any { it.name.contains("Release", ignoreCase = true) }
    if (wantsRelease && !hasReleaseKey) {
        logger.warn("[SlimApp] 未检测到 release-keystore.jks 或 keystore.properties，release 构建将自动回退使用 debug 签名。")
    }
}

dependencies {
}
