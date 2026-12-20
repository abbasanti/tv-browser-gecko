import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Versión de GeckoView (motor de Firefox). Para actualizar, buscar la última en:
// https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview/
val geckoViewVersion = "162.0.20261214154921"

android {
    namespace = "com.tvbrowser.app"
    compileSdk = 36

    defaultConfig {
        // ID distinto al navegador con WebView para poder tener los dos instalados
        applicationId = "com.tvbrowser.gecko"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "1.2"

        // Los TV box son casi siempre ARM; sacar x86 achica bastante el APK
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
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
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        jniLibs {
            // GeckoView necesita las librerías nativas sin comprimir dentro del APK
            useLegacyPackaging = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("org.mozilla.geckoview:geckoview:$geckoViewVersion")
    // Genera el código QR para enviar links desde el celular
    implementation("com.google.zxing:core:3.5.3")
}
