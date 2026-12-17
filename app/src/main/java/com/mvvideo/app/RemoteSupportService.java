package com.mvvideo.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * 0.47.34 — Notificação fixa do atendimento remoto consentido.
 * Enquanto o usuário compartilha tela/câmera/microfone com o suporte,
 * esta notificação fica visível com botão "Parar" (exigência do
 * Android e garantia de que nada é escondido).
 */
public class RemoteSupportService extends Service {
    public static volatile Runnable stopCallback;
    private static final String CHANNEL = "suporte_remoto";
    private static final int NOTIF_ID = 47034;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "parar".equals(intent.getAction())) {
            Runnable cb = stopCallback;
            if (cb != null) cb.run();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        String mode = intent == null ? "tela"
                : intent.getStringExtra("mode");
        boolean mic = intent != null && intent.getBooleanExtra("mic", false);
        String what = "frente".equals(mode) ? "a câmera da frente"
                : "tras".equals(mode) ? "a câmera de trás" : "a sua tela";
        NotificationManager nm = (NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                    "Atendimento do suporte",
                    NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Aviso fixo enquanto você compartilha "
                    + "com o suporte");
            nm.createNotificationChannel(channel);
        }
        Intent open = new Intent(this, RemoteSupportActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, RemoteSupportService.class);
        stop.setAction("parar");
        PendingIntent stopPi = PendingIntent.getService(this, 2, stop,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        Notification notification = builder
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("🔴 Compartilhando com o suporte")
                .setContentText("Você está mostrando " + what
                        + (mic ? " e o microfone" : "")
                        + ". Toque em Parar para encerrar.")
                .setOngoing(true)
                .setContentIntent(openPi)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel,
                        "Parar", stopPi)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                int type = 0;
                if ("tela".equals(mode)) {
                    type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
                } else {
                    type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
                }
                if (mic) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
                startForeground(NOTIF_ID, notification, type);
            } else {
                startForeground(NOTIF_ID, notification);
            }
        } catch (Exception e) {
            // Aparelho recusou o tipo: tenta sem tipo para não derrubar
            // o atendimento; a notificação continua visível.
            try { startForeground(NOTIF_ID, notification); }
            catch (Exception ignored) { stopSelf(); }
        }
        return START_NOT_STICKY;
    }
}
