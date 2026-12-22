import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing comes from env vars in CI (same secret names as Grid-Glow), or keystore.properties locally.
val localProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun cfg(name: String, default: String = ""): String =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty(name)?.takeIf { it.isNotBlank() }
        ?: default

val keystorePath = cfg("KEYSTORE_FILE")
val hasReleaseKey = keystorePath.isNotEmpty() && file(keystorePath).exists()

android {
    namespace = "com.vardheon.renewwise"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.vardheon.renewwise"
        minSdk = 26
        targetSdk = 36
        versionCode = cfg("VERSION_CODE", "1").toInt()
        versionName = cfg("VERSION_NAME", "1.0.0")
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = cfg("KEYSTORE_PASSWORD")
                keyAlias = cfg("KEY_ALIAS", "upload")
                keyPassword = cfg("KEY_PASSWORD", cfg("KEYSTORE_PASSWORD"))
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            ndk { debugSymbolLevel = "SYMBOL_TABLE" }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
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
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

// A release build without the upload key would be debug-signed and rejected by Play: fail instead.
gradle.taskGraph.whenReady {
    val wantsRelease = allTasks.any { it.project == project && (it.name == "bundleRelease" || it.name == "assembleRelease") }
    if (wantsRelease && !hasReleaseKey) {
        throw GradleException("Release build needs KEYSTORE_FILE (upload key). Refusing to debug-sign a release.")
    }
}

dependencies {
    // Installs the baseline profile (src/main/baseline-prof.txt) so Compose code is pre-compiled: faster start, smoother first scrolls.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    val composeBom = platform("androidx.compose:compose-bom:2025.06.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // WorkManager for daily reminder checks
    implementation("androidx.work:work-runtime-ktx:2.10.2")

    // Text recognition that ships inside the app (no download, no network). Used to read expiry dates from certificates.
    implementation("com.google.mlkit:text-recognition:16.0.1")

    testImplementation("junit:junit:4.13.2")
    // Android's org.json is a stub on the JVM, so unit tests need the real one.
    testImplementation("org.json:json:20240303")
}
