package com.mvvideo.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.IBinder;

import com.google.firebase.firestore.ListenerRegistration;

import java.util.List;

/**
 * 0.47.44 (Marco): notificação de mensagem usuário-para-usuário.
 * Serviço em primeiro plano escutando as conversas: mensagem nova
 * toca o Som 2 escolhido pelo Marco (dois toques 880/880 e
 * 1174,7 Hz) e mostra quem mandou, com o aplicativo aberto ou em
 * segundo plano; tocar abre o Via Láxia nas conversas. Limite
 * honesto: com o aplicativo fechado de vez/forçado pelo Android,
 * só push real (FCM/Functions, adiados) acorda — este serviço é o
 * máximo local permitido.
 */
public class MessageNotificationService extends Service {
    private static final String CHANNEL_ID = "via_laxia_mensagens";
    private ListenerRegistration listener;
    private String listenerUid = "";
    private boolean firstSnapshot = true;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createChannel();
        startForeground(47044, buildNotification(
                "Via Láxia", "Avisos de mensagem ligados 🔔", true));
        startListening();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (listener != null) listener.remove();
        super.onDestroy();
    }

    private void startListening() {
        if (!AccountSync.isSignedIn()) return;
        String myUid = AccountSync.currentUid();
        if (myUid.equals(listenerUid) && listener != null) return;
        if (listener != null) listener.remove();
        listenerUid = myUid;
        firstSnapshot = true;
        listener = RealMessages.listenConversations(
                new RealMessages.ConversationsCallback() {
                    @Override
                    public void onResult(
                            List<RealMessages.Conversation> list) {
                        SharedPreferences prefs =
                                VideoStore.prefs(
                                        MessageNotificationService.this);
                        // 0.47.48 (ANR): uma gravação só por
                        // entrega do listener, não uma por
                        // conversa, na thread principal.
                        SharedPreferences.Editor editor = prefs.edit();
                        boolean dirty = false;
                        for (RealMessages.Conversation conversation
                                : list) {
                            if (conversation.lastMessageText.isEmpty()) {
                                continue;
                            }
                            String key = "conv_notified_" + myUid
                                    + "_" + conversation.id;
                            long notified = prefs.getLong(key, 0L);
                            if (conversation.updatedAt <= notified) {
                                continue;
                            }
                            editor.putLong(key,
                                    conversation.updatedAt);
                            dirty = true;
                            if (firstSnapshot) continue;
                            // Nunca notifica a própria mensagem.
                            if (myUid.equals(
                                    conversation.lastSenderUid)) {
                                continue;
                            }
                            notifyNewMessage(conversation);
                        }
                        if (dirty) editor.apply();
                        firstSnapshot = false;
                    }

                    @Override
                    public void onError(String message) { }
                });
    }

    private void notifyNewMessage(
            RealMessages.Conversation conversation) {
        PublicProfileSearch.findByUid(conversation.otherUid,
                new PublicProfileSearch.Callback() {
                    @Override
                    public void onResult(
                            List<PublicProfileSearch.PublicProfile>
                                    profiles) {
                        String name = profiles.isEmpty()
                                ? "Nova mensagem"
                                : profiles.get(0).displayName;
                        showMessageNotification(name,
                                conversation.lastMessageText,
                                conversation.id.hashCode());
                    }

                    @Override
                    public void onError(String message) {
                        showMessageNotification("Nova mensagem",
                                conversation.lastMessageText,
                                conversation.id.hashCode());
                    }
                });
    }

    private void showMessageNotification(String title, String text,
                                         int id) {
        NotificationManager manager = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        manager.notify(id, buildNotification(title, text, false));
        playTwoTones();
    }

    private Notification buildNotification(String title, String text,
                                           boolean ongoing) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        open.putExtra("open_section", "messages");
        PendingIntent pending = PendingIntent.getActivity(
                this, 47044, open,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return builder
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle()
                        .bigText(text))
                .setContentIntent(pending)
                .setAutoCancel(!ongoing)
                .setOngoing(ongoing)
                .build();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Mensagens do Via Láxia",
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(
                "Aviso com dois toques quando alguém manda mensagem");
        channel.enableVibration(true);
        manager.createNotificationChannel(channel);
    }

    // Som 2 escolhido pelo Marco: dois toques (880, 880 e
    // 1174,7 Hz), sintetizado igual ao arquivo que ele ouviu.
    private void playTwoTones() {
        new Thread(() -> {
            try {
                double[] notes = {880.0, 880.0, 1174.7};
                int sampleRate = 44100;
                int noteSamples = (int) (sampleRate * 0.18);
                int gapSamples = (int) (sampleRate * 0.07);
                short[] buffer = new short[
                        notes.length * (noteSamples + gapSamples)];
                int pos = 0;
                for (double freq : notes) {
                    for (int i = 0; i < noteSamples; i++) {
                        double envelope = Math.sin(
                                Math.PI * i / noteSamples);
                        buffer[pos++] = (short) (envelope * 0.7
                                * Short.MAX_VALUE * Math.sin(
                                        2 * Math.PI * freq * i
                                                / sampleRate));
                    }
                    pos += gapSamples;
                }
                AudioTrack track = new AudioTrack(
                        new AudioAttributes.Builder()
                                .setUsage(
                                        AudioAttributes.USAGE_NOTIFICATION)
                                .setContentType(
                                        AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build(),
                        new AudioFormat.Builder()
                                .setSampleRate(sampleRate)
                                .setEncoding(
                                        AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(
                                        AudioFormat.CHANNEL_OUT_MONO)
                                .build(),
                        buffer.length * 2,
                        AudioTrack.MODE_STATIC,
                        AudioManager.AUDIO_SESSION_ID_GENERATE);
                track.write(buffer, 0, buffer.length);
                track.play();
                Thread.sleep(1200);
                track.release();
            } catch (Exception ignored) { }
        }).start();
    }
}
