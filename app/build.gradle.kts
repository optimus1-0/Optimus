plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.optimus.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.optimus.app"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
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

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    val composeBom = platform("androidx.compose:compose-bom:2026.08.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    implementation("io.coil-kt:coil-compose:2.7.0")
}
```[span_0](start_span)[span_0](end_span)

### 2. `.github/workflows/build-apk.yml`

```yaml
name: Build Optimus Debug APK

on:
  push:
    branches: [ "main" ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest

    steps:
      - name: Checkout
        uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "17"

      - name: Grant execute permission for gradlew
        run: chmod +x gradlew

      - name: Build Debug APK
        run: |
          set -o pipefail
          ./gradlew assembleDebug --console=plain 2>&1 | tee build.log | grep -E "FAILURE:|What went wrong:|Caused by:|e: |error:|Execution failed" -A 3

      - name: Upload Debug APK
        uses: actions/upload-artifact@v4
        with:
          name: optimus-debug-apk
          path: app/build/outputs/apk/debug/app-debug.apk
```[span_1](start_span)[span_1](end_span)[span_2](start_span)[span_2](end_span)

### 3. `app/src/main/java/com/optimus/app/core/ai/MemoryManager.kt`

```kotlin
package com.optimus.app.core.ai

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class MemoryManager(context: Context) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "optimus_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_GCM,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveApprovedMemory(key: String, value: String, approvedByUser: Boolean): Boolean {
        if (!approvedByUser || key.isBlank() || value.isBlank()) return false
        prefs.edit().putString("mem_$key", value.trim()).apply()
        return true
    }

    fun getMemory(key: String): String? = prefs.getString("mem_$key", null)

    fun clearMemory(key: String) {
        prefs.edit().remove("mem_$key").apply()
    }

    fun saveApiKey(providerKey: String, apiKey: String) {
        prefs.edit().putString("api_$providerKey", apiKey.trim()).apply()
    }

    fun getApiKey(providerKey: String): String? = prefs.getString("api_$providerKey", null)

    fun buildMemoryContext(): String {
        val entries = prefs.all
            .filterKeys { it.startsWith("mem_") }
            .mapNotNull { (k, v) ->
                val cleanKey = k.removePrefix("mem_")
                val cleanVal = v as? String
                if (cleanVal != null) "- $cleanKey: $cleanVal" else null
            }
        return if (entries.isEmpty()) "" else "Approved operator preferences:\n${entries.joinToString("\n")}"
    }
}
```[span_3](start_span)[span_3](end_span)

*(If your root `build.gradle.kts` or `settings.gradle.kts` doesn't already declare `org.jetbrains.kotlin.android` with a version matching your AGP/Kotlin setup, paste that file too—otherwise the 3 files above are ready to commit.)*
