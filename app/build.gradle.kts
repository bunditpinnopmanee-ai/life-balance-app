plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localPropsFile = rootProject.file("local.properties")
val localRemoteUrl = if (localPropsFile.exists()) {
    localPropsFile.readLines()
        .map { it.trim() }
        .firstOrNull { it.startsWith("DEFAULT_REMOTE_JSON_URL=") }
        ?.substringAfter("DEFAULT_REMOTE_JSON_URL=")
        ?.trim()
} else {
    null
}

val defaultRemoteJsonUrl = (localRemoteUrl
    ?: System.getenv("DEFAULT_REMOTE_JSON_URL")
    ?: "")
    .trim()
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")

android {
    namespace = "com.lifebalance.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lifebalance.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.2.0"
        buildConfigField("String", "DEFAULT_REMOTE_JSON_URL", "\"$defaultRemoteJsonUrl\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
