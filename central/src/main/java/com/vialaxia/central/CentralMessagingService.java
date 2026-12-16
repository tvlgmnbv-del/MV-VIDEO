package com.vialaxia.central;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.media.RingtoneManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

/**
 * Base FCM pronta: quando as Cloud Functions (Blaze) forem aprovadas, as
 * notificações chegam por aqui mesmo com a central fechada. O token é
 * registrado no Firestore pela MainActivity (admin_devices/{uid}).
 */
public class CentralMessagingService extends FirebaseMessagingService {

    @Override public void onNewToken(@NonNull String token) {
        try {
            getSharedPreferences("central", MODE_PRIVATE).edit()
                .putString("fcm_token", token).apply();
        } catch (Throwable t) { CentralApp.saveError(this, t); }
    }

    @Override public void onMessageReceived(@NonNull RemoteMessage msg) {
        try {
            String title = "Central FIREBASE";
            String text = "Nova informação do Via Láxia.";
            if (msg.getNotification() != null) {
                if (msg.getNotification().getTitle() != null)
                    title = msg.getNotification().getTitle();
                if (msg.getNotification().getBody() != null)
                    text = msg.getNotification().getBody();
            }
            Map<String, String> data = msg.getData();
            if (data != null) {
                if (data.containsKey("title")) title = data.get("title");
                if (data.containsKey("body")) text = data.get("body");
                if (data.containsKey("message")) text = data.get("message");
            }
            NotificationManager nm =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(
                    "suporte", "Suporte Via Láxia", NotificationManager.IMPORTANCE_HIGH);
                ch.setSound(RingtoneManager.getDefaultUri(
                    RingtoneManager.TYPE_NOTIFICATION), null);
                ch.enableVibration(true);
                nm.createNotificationChannel(ch);
            }
            Intent i = new Intent(this, MainActivity.class);
            i.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(this, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            nm.notify((int) (System.currentTimeMillis() % 100000) + 5000,
                new NotificationCompat.Builder(this, "suporte")
                    .setSmallIcon(android.R.drawable.ic_dialog_email)
                    .setContentTitle(title).setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setSound(RingtoneManager.getDefaultUri(
                        RingtoneManager.TYPE_NOTIFICATION))
                    .setVibrate(new long[]{0, 250, 150, 250})
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setAutoCancel(true).setContentIntent(pi).build());
        } catch (Throwable t) { CentralApp.saveError(this, t); }
    }
}
