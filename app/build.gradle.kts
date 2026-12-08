plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.google.services)   // lee app/google-services.json (Firebase)
}

android {
    namespace = "com.jade.inventario"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jade.inventario"
        minSdk = 26          // Android 8.0 o superior
        targetSdk = 35
        versionCode = 2
        versionName = "2.0-demo"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
        viewBinding = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Firebase (plan gratuito Spark): inicio de sesión y base de datos compartida entre tiendas
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.coroutines.play.services)

    // Código QR del comprobante (formato SUNAT)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
}
