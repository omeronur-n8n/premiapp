plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firebase yapılandırması (google-services.json) varsa bulut girişi açılır;
// yoksa uygulama misafir modunda (yalnızca telefonda) çalışır.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

val buildNumber = (System.getenv("BUILD_NUMBER") ?: "1").toInt()

android {
    namespace = "com.omer.premiapp"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.android.premiapp"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
    }

    // İmza anahtarı repoya konmaz (repo herkese açık). Dosya yerelde varsa onunla imzalanır;
    // yoksa Android'in varsayılan debug anahtarı kullanılır.
    val keystore = file("premiapp.keystore")
    if (keystore.exists()) {
        signingConfigs {
            create("premi") {
                storeFile = keystore
                storePassword = System.getenv("PREMI_STORE_PASSWORD") ?: "premiapp"
                keyAlias = "premiapp"
                keyPassword = System.getenv("PREMI_KEY_PASSWORD") ?: "premiapp"
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (keystore.exists()) signingConfig = signingConfigs.getByName("premi")
        }
        getByName("release") {
            signingConfig = if (keystore.exists()) signingConfigs.getByName("premi") else signingConfigs.getByName("debug")
            isMinifyEnabled = false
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
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.biometric:biometric:1.1.0")

    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
}
