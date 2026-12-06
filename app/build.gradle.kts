plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.jonellcandawan.c100systemfixer"
    compileSdk = 36

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    defaultConfig {
        applicationId = "com.jonellcandawan.c100systemfixer"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1-beta"
        buildConfigField("String", "RESEND_API_KEY", "\"${System.getenv("RESEND_API_KEY") ?: ""}\"")
    }

    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("C100_KEYSTORE_PATH") ?: "release-key.jks")
            storePassword = System.getenv("C100_KEYSTORE_PASSWORD") ?: ""
            keyAlias = System.getenv("C100_KEY_ALIAS") ?: ""
            keyPassword = System.getenv("C100_KEY_PASSWORD") ?: ""
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
