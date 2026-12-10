plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.vault.docs"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.vault.docs"
        minSdk = 29
        targetSdk = 36
        versionCode = 8
        versionName = "0.5.1"
        // Telegram app credentials (my.telegram.org), from ~/.gradle/gradle.properties. Without them sync is hidden.
        buildConfigField("int", "TG_API_ID", providers.gradleProperty("VAULT_TG_API_ID").orNull ?: "0")
        buildConfigField("String", "TG_API_HASH", "\"" + (providers.gradleProperty("VAULT_TG_API_HASH").orNull ?: "") + "\"")
    }
    signingConfigs {
        // Release key lives outside the repo (~/.config/vault/release.jks, VAULT_* in ~/.gradle/gradle.properties).
        // Never change it or the applicationId: phones would refuse updates.
        val storeFile = providers.gradleProperty("VAULT_STORE_FILE").orNull
        if (storeFile != null && file(storeFile).exists()) {
            create("release") {
                this.storeFile = file(storeFile)
                storePassword = providers.gradleProperty("VAULT_STORE_PASSWORD").get()
                keyAlias = providers.gradleProperty("VAULT_KEY_ALIAS").get()
                keyPassword = providers.gradleProperty("VAULT_KEY_PASSWORD").get()
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") } // TDLib is ~20 MB per ABI: phones only
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
        debug {
            versionNameSuffix = "-debug"
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") } // phone + emulator
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.animation)
    implementation(libs.biometric)
    implementation(libs.fragment.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation("com.github.tdlibx:td:1.8.56")
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
    testImplementation(libs.junit)
}
