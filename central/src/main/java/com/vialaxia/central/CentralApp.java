package com.vialaxia.central;

import android.app.Application;
import android.content.SharedPreferences;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;

/** Central nova (2.0.0), do zero. Ligada só ao Firebase mv-video-d3ed0. */
public class CentralApp extends Application {
    public static boolean firebaseReady = false;
    public static String firebaseError = "";

    @Override public void onCreate() {
        super.onCreate();
        // Nunca fecha sozinha: erro fatal fica guardado e é mostrado na tela.
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                getSharedPreferences("central", MODE_PRIVATE).edit()
                    .putString("last_error", String.valueOf(e)).apply();
            } catch (Throwable ignored) {}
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

    public static String lastError(android.content.Context c) {
        SharedPreferences p = c.getSharedPreferences("central", MODE_PRIVATE);
        String s = p.getString("last_error", "");
        if (s != null && !s.isEmpty()) p.edit().remove("last_error").apply();
        return s == null ? "" : s;
    }
}
