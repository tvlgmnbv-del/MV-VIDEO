package com.vialaxia.apoio;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import java.util.Locale;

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
            sino(c);
            falarMensagemDeUsuario(c);
        } catch (Throwable ignored) {}
    }

    private static TextToSpeech voz;
    private static boolean vozPronta = false;
    private static boolean vozPendente = false;

    /** Voz do aparelho: depois do sino, fala em voz alta
     *  "mensagem de usuário, mensagem de usuário", respeitando
     *  o volume de notificacao do celular. */
    public static void falarMensagemDeUsuario(final Context c) {
        try {
            AudioManager am = c.getSystemService(AudioManager.class);
            if (am != null && am.getStreamVolume(
                    AudioManager.STREAM_NOTIFICATION) == 0) return;
            final Context app = c.getApplicationContext();
            // Espera as tres repicadas do sino terminarem.
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    if (voz == null) {
                        vozPendente = true;
                        voz = new TextToSpeech(app, status -> {
                            if (status == TextToSpeech.SUCCESS && voz != null) {
                                try {
                                    voz.setLanguage(new Locale("pt", "BR"));
                                    voz.setAudioAttributes(
                                        new AudioAttributes.Builder()
                                            .setUsage(AudioAttributes
                                                .USAGE_NOTIFICATION)
                                            .setContentType(AudioAttributes
                                                .CONTENT_TYPE_SPEECH)
                                            .build());
                                } catch (Throwable ignored) {}
                                vozPronta = true;
                                if (vozPendente) { vozPendente = false; falarAgora(); }
                            }
                        });
                    } else if (vozPronta) {
                        falarAgora();
                    } else {
                        vozPendente = true;
                    }
                } catch (Throwable ignored) {}
            }, 1900);
        } catch (Throwable ignored) {}
    }

    private static void falarAgora() {
        try {
            if (voz != null) voz.speak(
                "mensagem de usuário, mensagem de usuário",
                TextToSpeech.QUEUE_FLUSH, null, "apoio-msg-usuario");
        } catch (Throwable ignored) {}
    }

    /** Sino agudo no tom de la (880 Hz, com harmonicos de sino):
     *  tres repicadas — pim, pim, pim — bem audivel, no volume
     *  de notificacao do aparelho. */
    public static void sino(final Context c) {
        new Thread(() -> {
            AudioTrack track = null;
            try {
                AudioManager am = c.getSystemService(AudioManager.class);
                if (am != null && am.getStreamVolume(
                        AudioManager.STREAM_NOTIFICATION) == 0) return;
                int rate = 44100;
                double dur = 0.45;               // cada repicada
                double gap = 0.18;               // silencio entre elas
                int total = (int) (rate * (dur * 3 + gap * 2));
                short[] buf = new short[total];
                double[] freqs = {880.0, 1760.0, 2637.0, 3520.0};
                double[] amps = {1.0, 0.55, 0.28, 0.14};
                for (int ping = 0; ping < 3; ping++) {
                    int start = (int) (rate * ping * (dur + gap));
                    int len = (int) (rate * dur);
                    for (int i = 0; i < len; i++) {
                        double t = i / (double) rate;
                        double env = Math.exp(-6.0 * t);
                        double v = 0;
                        for (int h = 0; h < freqs.length; h++)
                            v += amps[h] * Math.sin(2 * Math.PI * freqs[h] * t);
                        buf[start + i] = (short) (v * env * 14000);
                    }
                }
                track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                    .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                    .setBufferSizeInBytes(buf.length * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build();
                track.write(buf, 0, buf.length);
                track.play();
                Thread.sleep((long) ((dur * 3 + gap * 2) * 1000) + 200);
            } catch (Throwable ignored) {
            } finally {
                try { if (track != null) { track.stop(); track.release(); } }
                catch (Throwable ignored) {}
            }
        }).start();
    }
}
