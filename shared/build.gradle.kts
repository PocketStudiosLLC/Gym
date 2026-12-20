import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("androidx.room")
}

/** The app version, shown in backups. Keep in step with app/build.gradle.kts. */
val appVersion = "0.1.8"

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets {
        all {
            languageSettings.optIn("kotlin.uuid.ExperimentalUuidApi")
            languageSettings.optIn("kotlin.time.ExperimentalTime")
            languageSettings.optIn("kotlinx.cinterop.ExperimentalForeignApi")
            languageSettings.optIn("kotlinx.cinterop.BetaInteropApi")
        }
        commonMain.dependencies {
            api(compose.runtime)
            api(compose.foundation)
            api(compose.material3)
            api(compose.materialIconsExtended)
            api(compose.ui)
            api("org.jetbrains.androidx.navigation:navigation-compose:2.9.1")
            api("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.9.6")
            api("androidx.room:room-runtime:2.7.2")
            implementation("androidx.sqlite:sqlite-bundled:2.5.2")
            api("androidx.datastore:datastore-preferences-core:1.1.7")
            api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
            api("org.jetbrains.kotlinx:kotlinx-datetime:0.7.1")
            api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            api("io.coil-kt.coil3:coil-compose:3.3.0")
            api("com.squareup.okio:okio:3.16.4")
        }
        androidMain.dependencies {
            api("androidx.activity:activity-compose:1.10.1")
            api("androidx.core:core-ktx:1.16.0")
            api("androidx.datastore:datastore-preferences:1.1.7")
            implementation("androidx.exifinterface:exifinterface:1.4.1")
            api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
        }
    }
}

android {
    namespace = "com.gymapp.shared"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    listOf("kspAndroid", "kspIosArm64", "kspIosSimulatorArm64").forEach { add(it, "androidx.room:room-compiler:2.7.2") }
}

// Generated version constant, so common code can show it.
val generateVersion by tasks.registering {
    val out = layout.buildDirectory.dir("generated/version/kotlin")
    outputs.dir(out)
    inputs.property("version", appVersion)
    doLast {
        val f = out.get().file("com/gymapp/AppVersion.kt").asFile
        f.parentFile.mkdirs()
        f.writeText("package com.gymapp\n\nconst val APP_VERSION = \"$appVersion\"\n")
    }
}
kotlin.sourceSets.commonMain { kotlin.srcDir(generateVersion) }
