package com.vialaxia.apoio;

import android.app.Application;
import android.content.SharedPreferences;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;

/** Apoio 1.1.0 — ligado só ao Firebase mv-video-d3ed0, sem interferir no Via Láxia. */
public class ApoioApp extends Application {
    public static boolean firebaseReady = false;
    public static String firebaseError = "";

    @Override public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler prev =
            Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            saveError(this, e);
            if (prev != null) prev.uncaughtException(t, e);
        });
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseOptions opts = new FirebaseOptions.Builder()
                    .setApiKey(BuildConfig.FIREBASE_API_KEY)
                    .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                    .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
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
            c.getSharedPreferences("apoio", MODE_PRIVATE).edit()
                .putString("last_error", msg).commit();
        } catch (Throwable ignored) {}
    }

    public static String lastError(android.content.Context c) {
        try {
            SharedPreferences p = c.getSharedPreferences("apoio", MODE_PRIVATE);
            String s = p.getString("last_error", "");
            if (s != null && !s.isEmpty()) p.edit().remove("last_error").apply();
            return s == null ? "" : s;
        } catch (Throwable ignored) { return ""; }
    }

    /** Marca conversa como vista (apaga o pontinho verde). */
    public static void markSeen(android.content.Context c, String chatId) {
        try {
            c.getSharedPreferences("apoio", MODE_PRIVATE).edit()
                .putLong("seen_" + chatId, System.currentTimeMillis()).apply();
        } catch (Throwable ignored) {}
    }

    public static long seenAt(android.content.Context c, String chatId) {
        try {
            return c.getSharedPreferences("apoio", MODE_PRIVATE)
                .getLong("seen_" + chatId, 0L);
        } catch (Throwable ignored) { return 0L; }
    }
}
