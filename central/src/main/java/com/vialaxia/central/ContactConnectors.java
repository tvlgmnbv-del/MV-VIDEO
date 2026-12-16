package com.vialaxia.central;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.widget.Toast;

/**
 * Conectores da central: atalhos para falar com o usuário por outro
 * aplicativo (WhatsApp, Facebook, Instagram, Telegram).
 *
 * Como funciona: cada botão abre o aplicativo correspondente (se estiver
 * instalado no celular do Marco) já na conversa com o usuário, ou abre
 * o link da conversa no navegador. A central NÃO manda mensagem sozinha
 * e NÃO abre o microfone nem a tela de ninguém: microfone e tela só
 * com a permissão do usuário na hora, nunca automático sem permissão.
 *
 * O que cada conector precisa:
 * - WhatsApp: o número de telefone do usuário (campo userPhone da
 *   conversa; se não tiver, a central avisa e pede para perguntar o
 *   número no chat de suporte primeiro).
 * - Facebook / Instagram: o perfil do usuário (campo userFacebook /
 *   userInstagram, se o usuário informou; senão abre a busca do app
 *   com o nome dele).
 * - Sem telefone/perfil, o botão mostra o que falta, em vez de
 *   inventar um contato.
 */
public final class ContactConnectors {
    private ContactConnectors() {}

    public static void openWhatsApp(Activity activity, String phone, String message) {
        String digits = phone == null ? "" : phone.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            Toast.makeText(activity, "Sem número de WhatsApp desse usuário. Pergunte o número no chat de suporte primeiro.", Toast.LENGTH_LONG).show();
            return;
        }
        String url = "https://wa.me/" + digits + "?text=" + Uri.encode(message == null ? "" : message);
        openLink(activity, url, "com.whatsapp");
    }

    public static void openFacebook(Activity activity, String profile, String name) {
        if (profile != null && !profile.trim().isEmpty()) {
            String p = profile.trim();
            String url = p.startsWith("http") ? p : "https://www.facebook.com/" + p;
            openLink(activity, url, "com.facebook.katana");
            return;
        }
        openLink(activity, "https://www.facebook.com/search/top?q=" + Uri.encode(name == null ? "" : name), "com.facebook.katana");
    }

    public static void openInstagram(Activity activity, String profile, String name) {
        if (profile != null && !profile.trim().isEmpty()) {
            String p = profile.trim().replace("@", "");
            String url = p.startsWith("http") ? p : "https://www.instagram.com/" + p + "/";
            openLink(activity, url, "com.instagram.android");
            return;
        }
        openLink(activity, "https://www.instagram.com/" + Uri.encode(name == null ? "" : name) + "/", "com.instagram.android");
    }

    public static void openTelegram(Activity activity, String profile) {
        if (profile == null || profile.trim().isEmpty()) {
            Toast.makeText(activity, "Sem usuário de Telegram desse usuário.", Toast.LENGTH_LONG).show();
            return;
        }
        String p = profile.trim().replace("@", "");
        openLink(activity, "https://t.me/" + p, "org.telegram.messenger");
    }

    /** Abre o app, se instalado; senão abre o link no navegador. */
    private static void openLink(Activity activity, String url, String packageName) {
        try {
            PackageManager pm = activity.getPackageManager();
            Intent appIntent = pm.getLaunchIntentForPackage(packageName);
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            if (appIntent != null) intent.setPackage(packageName);
            activity.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(activity, "Não foi possível abrir: " + url, Toast.LENGTH_LONG).show();
        }
    }
}
