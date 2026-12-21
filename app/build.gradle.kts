import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.gymapp"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gymapp"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "0.2.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Signed with the same key as debug builds so a release installs over an existing
            // debug install and keeps its data. Release builds aren't debuggable, so Android
            // pre-compiles them (baseline profiles), which makes cold starts, like the widget
            // popup with the app closed, much faster.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":shared"))
    debugImplementation(compose.uiTooling)
}
