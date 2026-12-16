package com.vialaxia.apoio;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.os.Build;

/** Notificação local com som do Apoio. */
public final class Notify {
    public static final String CANAL = "apoio_suporte";

    public static void criarCanal(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(
                    CANAL, "Apoio Via Láxia", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("Mensagens de apoio dos usuários do Via Láxia");
                ch.enableVibration(true);
                ch.setSound(RingtoneManager.getDefaultUri(
                    RingtoneManager.TYPE_NOTIFICATION), null);
                c.getSystemService(NotificationManager.class)
                    .createNotificationChannel(ch);
            }
        } catch (Throwable ignored) {}
    }

    public static boolean temPermissao(Context c) {
        return Build.VERSION.SDK_INT < 33 ||
            c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == 0;
    }

    public static void mostrar(Context c, String titulo, String texto) {
        try {
            criarCanal(c);
            Intent i = new Intent(c, UsersActivity.class);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(c, 7, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CANAL) : new Notification.Builder(c);
            Notification n = nb.setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle(titulo)
                .setContentText(texto)
                .setStyle(new Notification.BigTextStyle().bigText(texto))
                .setContentIntent(pi).setAutoCancel(true)
                .setDefaults(Notification.DEFAULT_ALL).build();
            c.getSystemService(NotificationManager.class)
                .notify((int) (System.currentTimeMillis() % 100000), n);
        } catch (Throwable ignored) {}
    }
}
