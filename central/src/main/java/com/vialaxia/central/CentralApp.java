package com.vialaxia.central;

import android.app.Application;
import android.content.SharedPreferences;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;

/** Central nova (2.0.1), do zero. Ligada só ao Firebase mv-video-d3ed0. */
public class CentralApp extends Application {
    public static boolean firebaseReady = false;
    public static String firebaseError = "";

    @Override public void onCreate() {
        super.onCreate();
        // Erro fatal fica guardado e é mostrado na próxima abertura.
        // Encadeia o tratador anterior: engolir a exceção deixava o processo
        // zumbi e a central "fazia que entrava e saía" sem mostrar o motivo.
        final Thread.UncaughtExceptionHandler prev =
            Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            saveError(this, e);
            if (prev != null) prev.uncaughtException(t, e);
        });
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseOptions opts = new FirebaseOptions.Builder()
                    .setApiKey(BuildConfig.CENTRAL_FIREBASE_API_KEY)
                    .setApplicationId(BuildConfig.CENTRAL_FIREBASE_APP_ID)
                    .setProjectId(BuildConfig.CENTRAL_FIREBASE_PROJECT_ID)
                    .setGcmSenderId("819591083381")
                    .build();
                FirebaseApp.initializeApp(this, opts);
            }
            firebaseReady = true;
        } catch (Throwable e) {
            firebaseReady = false;
            firebaseError = String.valueOf(e.getMessage());
        }
    }

    public static void saveError(android.content.Context c, Throwable e) {
        try {
            String msg = e == null ? "" : String.valueOf(e);
            if (msg.length() > 600) msg = msg.substring(0, 600);
            c.getSharedPreferences("central", MODE_PRIVATE).edit()
                .putString("last_error", msg).commit();
        } catch (Throwable ignored) {}
    }

    public static String lastError(android.content.Context c) {
        SharedPreferences p = c.getSharedPreferences("central", MODE_PRIVATE);
        String s = p.getString("last_error", "");
        if (s != null && !s.isEmpty()) p.edit().remove("last_error").apply();
        return s == null ? "" : s;
    }
}
