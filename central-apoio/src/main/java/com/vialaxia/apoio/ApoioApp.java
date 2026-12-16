package com.vialaxia.apoio;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;

/** Apoio 2.1.0 — Android puro, sem bibliotecas Firebase.
 *  Fala com o Firebase por HTTPS direto (Auth/Firestore REST). */
public class ApoioApp extends Application {
    /** Destrancado pelo código de segurança nesta abertura do aplicativo.
     *  Nasce falso a cada processo novo: abrir o app pede o código. */
    public static boolean unlocked = false;

    @Override public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler prev =
            Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            saveError(this, e);
            if (prev != null) prev.uncaughtException(t, e);
        });
        Notify.criarCanal(this);
    }

    public static void saveError(Context c, Throwable e) {
        try {
            String msg = e == null ? "" : String.valueOf(e);
            if (msg.length() > 600) msg = msg.substring(0, 600);
            prefs(c).edit().putString("last_error", msg).commit();
        } catch (Throwable ignored) {}
    }

    public static String lastError(Context c) {
        try {
            SharedPreferences p = prefs(c);
            String s = p.getString("last_error", "");
            if (s != null && !s.isEmpty()) p.edit().remove("last_error").apply();
            return s == null ? "" : s;
        } catch (Throwable ignored) { return ""; }
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("apoio", MODE_PRIVATE);
    }

    public static void markSeen(Context c, String chatId, long when) {
        try { prefs(c).edit().putLong("seen_" + chatId, when).apply(); }
        catch (Throwable ignored) {}
    }

    /** Lixeira local: conversa apagada/ocultada neste aparelho.
     *  Volta a aparecer se o usuário mandar mensagem nova depois. */
    public static void hideChat(Context c, String chatId) {
        try { prefs(c).edit()
            .putLong("hidden_" + chatId, System.currentTimeMillis()).apply(); }
        catch (Throwable ignored) {}
    }

    public static long hiddenAt(Context c, String chatId) {
        try { return prefs(c).getLong("hidden_" + chatId, 0L); }
        catch (Throwable ignored) { return 0L; }
    }

    public static long seenAt(Context c, String chatId) {
        try { return prefs(c).getLong("seen_" + chatId, 0L); }
        catch (Throwable ignored) { return 0L; }
    }
}
