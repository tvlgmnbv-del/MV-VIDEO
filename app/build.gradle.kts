plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
}

android {
    namespace = "com.mvvideo.app"
    compileSdk = 35

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "com.mvvideo.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 151
        versionName = "0.47.85"
        // Chaves lidas de variáveis de ambiente na hora de compilar; sem
        // valor por omissão e sem chave no código. Sem YOUTUBE_API_KEY a
        // busca fica só no Firebase (fallback desactivado).
        buildConfigField("String", "YOUTUBE_API_KEY",
            "\"" + (System.getenv("YOUTUBE_API_KEY") ?: "") + "\"")
        buildConfigField("String", "GEMINI_API_KEY",
            "\"" + (System.getenv("GEMINI_API_KEY") ?: "") + "\"")
        // 0.47.76 Acesso Privado: a lib WebRTC traz .so para 4 ABIs
        // (arm64-v8a, armeabi-v7a, x86, x86_64). Sem filtro o APK
        // cresceria com as 4; com filtro só entram as ARM dos
        // celulares. Impacto: emulador x86/x86_64 não instala mais
        // este APK (teste é no celular, como sempre).
        ndk {
            abiFilters.addAll(listOf("arm64-v8a", "armeabi-v7a"))
        }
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

    // 0.47.80 Multi Engine Player Fallback Router: WebRTC e
    // libVLC trazem o mesmo libc++_shared.so por ABI; sem
    // pickFirst a compilacao para em arquivo duplicado.
    packaging {
        jniLibs {
            pickFirsts.add("**/libc++_shared.so")
        }
    }
}

apply(from = "launcher-icon.gradle")
apply(from = "mascote.gradle")
apply(from = "seed-videos.gradle") // vídeos da Marcela

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-storage")
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-functions")
    // ANR (Marco): Crashlytics registra crash e ANR
    // ("ViaLaxia nao esta respondendo") com a linha do
    // codigo, visivel no Firebase Console > Crashlytics.
    // Versao vem do BOM acima. O plugin do Crashlytics
    // (topo deste arquivo) e obrigatorio: sem ele falta o
    // mapping_file_id e o app fecha ao entrar (0.47.80).
    implementation("com.google.firebase:firebase-crashlytics")
    // 0.47.6 — Google Play Billing: compra de diamantes dentro do app.
    // O preço e os produtos vivem no Play Console; aqui só se vende.
    implementation("com.android.billingclient:billing:7.1.1")
    // 0.47.45 — QR Code do Pix (compra manual de diamantes).
    implementation("com.google.zxing:core:3.5.3")
    // 0.47.51 — Jetpack Media3/ExoPlayer híbrido: SÓ arquivo
    // direto MP4/M4V https (livre ou do usuário). YouTube
    // incorporado continua na WebView e vídeo local no VideoView.
    // Módulo mínimo: sem media3-ui (usa SurfaceView direto).
    // Versão 1.9.3 de propósito: é a última estável compatível
    // com compileSdk 35 deste projeto; a 1.11.1 atual exige
    // minCompileSdk 36 e quebraria a compilação. Medido nos AARs
    // oficiais: ~3,3 MB de bibliotecas (exoplayer+common+
    // extractor+datasource+decoder+container+database), ou seja
    // o APK cresce cerca de 2 MB sem minificação — conferir o
    // tamanho real no GitHub Actions antes de lançar na setinha.
    implementation("androidx.media3:media3-exoplayer:1.9.3")
    // SimpleCache/CacheDataSource: cache de vídeo no aparelho.
    implementation("androidx.media3:media3-datasource:1.9.3")
    // 0.47.84 (Marco, vídeos): OkHttp de verdade na rede do
    // vídeo direto/capas — um cliente compartilhado com pool
    // de conexões e timeout controlado, no lugar de abrir
    // conexão nova a cada vídeo. Mesma versão do Media3.
    implementation("androidx.media3:media3-datasource-okhttp:1.9.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // 0.47.51 (Marco, 11:42) — protocolos de streaming gratuitos
    // do Media3: HLS (.m3u8) e MPEG-DASH (.mpd), mesma versão.
    implementation("androidx.media3:media3-exoplayer-hls:1.9.3")
    implementation("androidx.media3:media3-exoplayer-dash:1.9.3")
    // 0.47.76 Acesso Privado: WebRTC P2P 1-1 (voz/vídeo) da
    // AcessoPrivadoCallActivity, sinalização no Firestore e só
    // STUN público. Última estável no Maven Central conferida em
    // 2026-12-18: 1.3.10 (1.3.11 é só SNAPSHOT). AAR com .so nativo
    // grande: com os abiFilters ARM acima, estimativa de +8 a
    // +14 MB no APK — conferir o tamanho real no GitHub Actions
    // antes de lançar na setinha.
    implementation("io.getstream:stream-webrtc-android:1.3.10")
    // 0.47.80 (Marco: Multi Engine Player Fallback Router):
    // libVLC e a reserva 1 quando o Media3 trava/da erro/nao
    // carrega (um motor de cada vez, gerente em
    // MultiEnginePlayerRouter). Licenca LGPL-2.1: mostrar a
    // licenca e oferecer a fonte da biblioteca antes da Play
    // Store (ver THIRD_PARTY_NOTICES.md). Tamanho: o AAR
    // oficial tem ~88 MB com 4 ABIs; os abiFilters ARM acima
    // cortam x86/x86_64, mas o APK ainda cresce dezenas de MB
    // (conferir no GitHub Actions). Split por ABI cortaria
    // esse peso quase pela metade, mas geraria varios APKs e
    // quebraria a atualizacao por um APK unico na setinha -
    // decisao do Marco antes de lancar. Versao 3.6.5 de
    // proposito: estavel conhecida com compileSdk 35/AGP
    // 8.7.3 deste projeto; subir depois de compilar/testar.
    // libmpv (reserva 2) NAO entra: AAR exige minSdk 26
    // (app e 24), wrapper Kotlin/coroutines e GPL-3.0-or-
    // later; adaptador pronto no gerente, sem dependencia.
    implementation("org.videolan.android:libvlc-all:3.6.5")
}

// 0.47.44
