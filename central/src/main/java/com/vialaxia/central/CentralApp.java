package com.vialaxia.central;

import android.app.Application;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;

/**
 * Central do Via Láxia — inicialização do Firebase.
 *
 * A central NÃO usa o plugin google-services (não há google-services.json
 * da central no repositório) e NÃO tem nenhuma chave no código: a chave e
 * o ID do app vêm de variáveis de ambiente na hora de compilar
 * (CENTRAL_FIREBASE_API_KEY / CENTRAL_FIREBASE_APP_ID, ver
 * central/build.gradle.kts). Sem eles, o Firebase não é inicializado e
 * a tela principal mostra a configuração que falta — nenhum dado é
 * inventado e nada é lido do Firebase.
 */
public class CentralApp extends Application {
    public static final String TAG = "CentralViaLaxia";
    public static final String PREFS = "central_prefs";
    public static final String KEY_SOUND_URI = "notification_sound_uri";
    public static final String KEY_ADMIN_EMAIL = "admin_email";
    public static final String ADMIN_TOPIC = "central_admin";

    private static boolean firebaseReady = false;
    private static String initError = "";

    public static String initError() { return initError; }

    public static String lastCrash(android.content.Context ctx) {
        try {
            return prefs(ctx).getString("last_crash", "");
        } catch (Throwable t) { return ""; }
    }

    public static boolean isFirebaseReady() {
        return firebaseReady;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        // Nunca fechar sozinha sem deixar rastro: registra o erro fatal
        // para a tela principal mostrar na próxima abertura.
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                prefs(this).edit().putString("last_crash",
                        error.getClass().getSimpleName() + ": "
                                + String.valueOf(error.getMessage())).commit();
            } catch (Throwable ignored) { }
            if (previous != null) previous.uncaughtException(thread, error);
        });
        String apiKey = BuildConfig.CENTRAL_FIREBASE_API_KEY;
        String appId = BuildConfig.CENTRAL_FIREBASE_APP_ID;
        String projectId = BuildConfig.CENTRAL_FIREBASE_PROJECT_ID;
        if (apiKey == null || apiKey.isEmpty() || appId == null || appId.isEmpty()) {
            Log.w(TAG, "Firebase da central não configurado: falta CENTRAL_FIREBASE_API_KEY / CENTRAL_FIREBASE_APP_ID.");
            initError = "Falta a configuração pública do Firebase nesta compilação.";
            firebaseReady = false;
            return;
        }
        try {
            FirebaseOptions options = new FirebaseOptions.Builder()
                    .setApiKey(apiKey)
                    .setApplicationId(appId)
                    .setProjectId(projectId)
                    .setStorageBucket(projectId + ".firebasestorage.app")
                    .setGcmSenderId("819591083381")
                    .build();
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this, options);
            }
            firebaseReady = true;
        } catch (Throwable e) {
            Log.e(TAG, "Falha ao inicializar o Firebase da central", e);
            initError = "Falha ao inicializar o Firebase: " + e.getMessage();
            firebaseReady = false;
        }
    }

    public static SharedPreferences prefs(android.content.Context ctx) {
        return ctx.getSharedPreferences(PREFS, MODE_PRIVATE);
    }
}
