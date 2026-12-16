plugins {
    id("com.android.application")
}

android {
    namespace = "com.vialaxia.central"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vialaxia.central"
        minSdk = 24
        targetSdk = 35
        versionCode = 3
        versionName = "1.0.2"
        // Firebase da central: valores vindos de variáveis de ambiente na
        // hora de compilar. SEM valor por omissão e SEM chave no código.
        // Sem eles a central abre mostrando a tela de configuração
        // (ver CentralApp.java) e não lê o Firebase.
        buildConfigField("String", "CENTRAL_FIREBASE_API_KEY",
            "\"" + (System.getenv("CENTRAL_FIREBASE_API_KEY") ?: "") + "\"")
        buildConfigField("String", "CENTRAL_FIREBASE_APP_ID",
            "\"" + (System.getenv("CENTRAL_FIREBASE_APP_ID") ?: "") + "\"")
        buildConfigField("String", "CENTRAL_FIREBASE_PROJECT_ID",
            "\"" + (System.getenv("CENTRAL_FIREBASE_PROJECT_ID") ?: "mv-video-d3ed0") + "\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.core:core:1.13.1")
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-messaging")
}
