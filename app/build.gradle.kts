plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.mvvideo.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mvvideo.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 54
        versionName = "0.45.9"
    }

    // Assinatura estável de teste: sem isto, cada máquina de compilação gera
    // uma chave debug nova e o Android recusa instalar por cima (conflito de
    // pacote). A chave fica fora do repositório e é passada por variáveis de
    // ambiente na hora de compilar a versão entregue ao usuário.
    val testKeystore = System.getenv("VIA_LAXIA_KEYSTORE")
    signingConfigs {
        if (!testKeystore.isNullOrBlank() && file(testKeystore).exists()) {
            create("viaLaxiaTest") {
                storeFile = file(testKeystore)
                storePassword = System.getenv("VIA_LAXIA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("VIA_LAXIA_KEY_ALIAS") ?: "via-laxia-test"
                keyPassword = System.getenv("VIA_LAXIA_KEY_PASSWORD")
                    ?: System.getenv("VIA_LAXIA_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("viaLaxiaTest")?.let { signingConfig = it }
        }
        release {
            signingConfigs.findByName("viaLaxiaTest")?.let { signingConfig = it }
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
}

apply(from = "launcher-icon.gradle")
apply(from = "mascote.gradle")
// Vídeos de exemplo do canal oficial removidos: seed-videos.gradle não é mais aplicado,
// então nenhum seed_marco_*.mp4 entra no APK.

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-storage")
    implementation("com.google.firebase:firebase-messaging")
}
