package com.vialaxia.central;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/**
 * Recebe as notificações do Firebase (FCM) e toca o som escolhido pelo
 * Marco em Configurações. O tópico é "central_admin": as Cloud
 * Functions em functions/central.js mandam para esse tópico quando um
 * usuário entra, sai ou manda mensagem no suporte.
 *
 * No Android 8+ o som fica preso ao canal de notificação na hora em que
 * ele é criado; por isso, ao trocar o toque em Configurações, o canal
 * é apagado e recriado com o som novo (ver SettingsActivity).
 */
public class CentralMessagingService extends FirebaseMessagingService {
    public static final String CHANNEL_ID = "central_events";

    @Override
    public void onNewToken(String token) {
        super.onNewToken(token);
        Log.i(CentralApp.TAG, "Novo token FCM da central (registrado na tela principal).");
        // O token é gravado em admin_devices/ pela MainActivity, quando o
        // Firebase está configurado. Não é guardado em nenhum outro lugar.
    }

    @Override
    public void onMessageReceived(RemoteMessage message) {
        String title = "Via Láxia";
        String body = "";
        if (message.getNotification() != null) {
            if (message.getNotification().getTitle() != null) title = message.getNotification().getTitle();
            if (message.getNotification().getBody() != null) body = message.getNotification().getBody();
        }
        if (message.getData().containsKey("title")) title = message.getData().get("title");
        if (message.getData().containsKey("body")) body = message.getData().get("body");
        showNotification(title, body);
    }

    public static void ensureChannel(android.content.Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        SharedPreferences prefs = CentralApp.prefs(ctx);
        String soundUri = prefs.getString(CentralApp.KEY_SOUND_URI, null);
        Uri sound = soundUri == null || soundUri.isEmpty()
                ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                : Uri.parse(soundUri);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Central", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Entradas, saídas e mensagens de suporte do Via Láxia");
        ch.setSound(sound, null);
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);
    }

    /** Apaga e recria o canal para o som novo valer (Android 8+). */
    public static void recreateChannel(android.content.Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.deleteNotificationChannel(CHANNEL_ID);
        ensureChannel(ctx);
    }

    private void showNotification(String title, String body) {
        ensureChannel(this);
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        SharedPreferences prefs = CentralApp.prefs(this);
        String soundUri = prefs.getString(CentralApp.KEY_SOUND_URI, null);
        Uri sound = soundUri == null || soundUri.isEmpty()
                ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                : Uri.parse(soundUri);
        NotificationCompat.Builder b = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setSound(sound)
                .setContentIntent(pi);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify((int) System.currentTimeMillis(), b.build());
    }
}
