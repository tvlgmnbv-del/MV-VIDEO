package com.vialaxia.apoio;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Senha de acesso do Apoio.
 *  Guarda só o resumo seguro (PBKDF2 com sal aleatório) no aparelho.
 *  O código puro nunca é gravado. */
public final class Pin {
    private static final int ITERACOES = 60000;

    public static boolean existe(Context c) {
        SharedPreferences p = ApoioApp.prefs(c);
        return !p.getString("pin_hash", "").isEmpty()
            && !p.getString("pin_salt", "").isEmpty();
    }

    /** Senha válida: de 4 a 32 caracteres (letras, números ou símbolos). */
    public static boolean formatoValido(String pin) {
        return pin != null && pin.length() >= 4 && pin.length() <= 32;
    }

    /** Cria/troca o código. Gera sal novo a cada vez. */
    public static void definir(Context c, String pin) throws Exception {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] hash = derivar(pin, salt);
        ApoioApp.prefs(c).edit()
            .putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("pin_hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .remove("pin_fails").remove("pin_lock_until")
            .apply();
    }

    public static void apagar(Context c) {
        ApoioApp.prefs(c).edit()
            .remove("pin_salt").remove("pin_hash")
            .remove("pin_fails").remove("pin_lock_until")
            .apply();
    }

    /** Segundos que ainda faltam de espera por tentativas erradas (0 = livre). */
    public static long esperaSegundos(Context c) {
        long ate = ApoioApp.prefs(c).getLong("pin_lock_until", 0L);
        long falta = ate - System.currentTimeMillis();
        return falta <= 0 ? 0 : (falta + 999) / 1000;
    }

    /** Confere o código. Errado: conta a tentativa e aplica espera crescente
     *  a partir da 3ª seguida (15s, 30s, 1min, 2min, até 5min). */
    public static boolean conferir(Context c, String pin) {
        try {
            if (esperaSegundos(c) > 0) return false;
            SharedPreferences p = ApoioApp.prefs(c);
            byte[] salt = Base64.decode(p.getString("pin_salt", ""), Base64.NO_WRAP);
            byte[] esperado = Base64.decode(p.getString("pin_hash", ""), Base64.NO_WRAP);
            byte[] calculado = derivar(pin == null ? "" : pin, salt);
            if (MessageDigest.isEqual(esperado, calculado)) {
                p.edit().remove("pin_fails").remove("pin_lock_until").apply();
                return true;
            }
            int fails = p.getInt("pin_fails", 0) + 1;
            long esperaMs = 0;
            if (fails >= 3) {
                int nivel = Math.min(fails - 3, 5);
                esperaMs = Math.min(15000L << nivel, 300000L);
            }
            p.edit().putInt("pin_fails", fails)
                .putLong("pin_lock_until", System.currentTimeMillis() + esperaMs)
                .apply();
            return false;
        } catch (Throwable t) {
            ApoioApp.saveError(c, t);
            return false;
        }
    }

    /** Confere o código do FIREBASE contra o resumo seguro embutido
     *  na compilação (o mesmo gravado em config/apoioAccess no
     *  Firestore). Aceita com ou sem tracinhos/espaços, maiúsculas
     *  ou minúsculas. Errado: espera crescente igual à senha. */
    public static boolean conferirCodigoFirebase(Context c, String entrada) {
        try {
            if (esperaSegundos(c) > 0) return false;
            String norm = entrada == null ? ""
                : entrada.toUpperCase(java.util.Locale.US)
                    .replaceAll("[^A-Z0-9]", "");
            byte[] salt = Base64.decode(BuildConfig.APOIO_ACCESS_SALT,
                Base64.NO_WRAP);
            byte[] esperado = Base64.decode(BuildConfig.APOIO_ACCESS_HASH,
                Base64.NO_WRAP);
            byte[] calculado = derivar(norm, salt);
            SharedPreferences p = ApoioApp.prefs(c);
            if (!norm.isEmpty() && MessageDigest.isEqual(esperado, calculado)) {
                p.edit().remove("pin_fails").remove("pin_lock_until").apply();
                return true;
            }
            int fails = p.getInt("pin_fails", 0) + 1;
            long esperaMs = 0;
            if (fails >= 3) {
                int nivel = Math.min(fails - 3, 5);
                esperaMs = Math.min(15000L << nivel, 300000L);
            }
            p.edit().putInt("pin_fails", fails)
                .putLong("pin_lock_until",
                    System.currentTimeMillis() + esperaMs)
                .apply();
            return false;
        } catch (Throwable t) {
            ApoioApp.saveError(c, t);
            return false;
        }
    }

    private static byte[] derivar(String pin, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, ITERACOES, 256);
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).getEncoded();
    }
}
