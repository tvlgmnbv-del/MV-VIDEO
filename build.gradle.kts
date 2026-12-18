plugins {
    id("com.android.application") version "8.7.3" apply false
    id("com.google.gms.google-services") version "4.4.2" apply false
    // 0.47.81: o Crashlytics exige este plugin para injetar o
    // ID obrigatorio (mapping_file_id). Sem ele o app fecha ao
    // entrar com "falhas continuas" (0.47.80).
    id("com.google.firebase.crashlytics") version "3.0.2" apply false
}
