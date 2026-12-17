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
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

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
 *
 * 0.47.57 (Marco): também apita a resposta do Marco no suporte ao
 * cliente (support_chats/{uid}/messages, from="admin"); tocar no
 * aviso abre a conversa certa ou o suporte; minimizado ou fechado
 * pela tela de recentes o serviço em primeiro plano continua
 * escutando e apitando; mensagem que chegou com o serviço parado
 * apita na religada (sem repetir as antigas já avisadas); nunca
 * apita a própria mensagem nem a que já está aberta na tela.
 * Limite que continua: força-parada nas Configurações do Android
 * (ou fabricante que mata o serviço) só resolve com FCM/servidor,
 * previsto para janeiro — sem chave secreta no APK e sem Blaze.
 *
 * 0.47.57 (Marco): o aviso na barra do celular diz "Chegou a
 * notificação para você" junto do nome de quem mandou e do
 * assunto/mensagem, mantendo o Som 2 de dois toques; a voz do
 * próprio celular fala a frase logo depois dos toques, se houver
 * voz disponível — sem voz, texto e toques continuam iguais e
 * nada trava esperando a voz.
 */
public class MessageNotificationService extends Service {
    private static final String CHANNEL_ID = "via_laxia_mensagens";
    private ListenerRegistration listener;
    private ListenerRegistration supportListener;
    private String listenerUid = "";
    private boolean firstSnapshot = true;
    private boolean supportFirstSnapshot = true;
    private boolean retryScheduled = false;
    private long lastToneAt = 0L;
    // Voz da frase do aviso: criada uma vez só, na primeira
    // notificação, e reutilizada. Se o celular não tiver voz,
    // desiste em silêncio (texto + Som 2 seguem valendo).
    private TextToSpeech voiceTts;
    private boolean voiceTtsReady = false;
    private boolean voiceTtsFailed = false;
    private long lastVoiceAt = 0L;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createChannel();
        startForeground(47044, buildNotification(
                "Via Láxia", "Avisos de mensagem ligados 🔔", true,
                "messages", "", "", 47044));
        startListening();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (listener != null) listener.remove();
        if (supportListener != null) supportListener.remove();
        handler.removeCallbacksAndMessages(null);
        if (voiceTts != null) {
            try {
                voiceTts.stop();
                voiceTts.shutdown();
            } catch (Exception ignored) { }
            voiceTts = null;
            voiceTtsReady = false;
        }
        super.onDestroy();
    }

    // Fechado pela tela de recentes: o serviço em primeiro plano
    // continua vivo no Android normal e segue apitando. Não
    // paramos nada aqui de propósito.
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        startListening();
        super.onTaskRemoved(rootIntent);
    }

    private void startListening() {
        if (!AccountSync.isSignedIn()) {
            // Identidade ainda não criada (primeira abertura): tenta
            // de novo em instantes em vez de nunca escutar.
            if (!retryScheduled) {
                retryScheduled = true;
                handler.postDelayed(() -> {
                    retryScheduled = false;
                    startListening();
                }, 5000L);
            }
            return;
        }
        String myUid = AccountSync.currentUid();
        if (myUid.equals(listenerUid) && listener != null
                && supportListener != null) return;
        if (listener != null) listener.remove();
        if (supportListener != null) supportListener.remove();
        listenerUid = myUid;
        firstSnapshot = true;
        supportFirstSnapshot = true;
        startSupportListening(myUid);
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
                            // Primeira leitura sem nenhum aviso
                            // guardado = só marca o ponto de
                            // partida (não apita o passado). Com
                            // aviso guardado, o que chegou com o
                            // serviço parado apita na religada.
                            if (firstSnapshot && notified == 0L) {
                                continue;
                            }
                            // Nunca notifica a própria mensagem.
                            if (myUid.equals(
                                    conversation.lastSenderUid)) {
                                continue;
                            }
                            // Nem a conversa já aberta na tela.
                            if (conversation.otherUid.equals(prefs
                                    .getString(
                                            "notif_open_conversation_uid",
                                            ""))) {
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
                                conversation.id.hashCode(),
                                "conversation", conversation.otherUid,
                                name);
                    }

                    @Override
                    public void onError(String message) {
                        showMessageNotification("Nova mensagem",
                                conversation.lastMessageText,
                                conversation.id.hashCode(),
                                "conversation", conversation.otherUid,
                                "Conversa");
                    }
                });
    }

    // 0.47.57: resposta do Marco no suporte apita igual mensagem
    // de usuário. Só from="admin" — a própria mensagem do usuário
    // nunca apita, e com o suporte aberto na tela também não.
    private void startSupportListening(String myUid) {
        supportListener = FirebaseBackend.firestore()
                .collection("support_chats").document(myUid)
                .collection("messages")
                .orderBy("createdAt",
                        com.google.firebase.firestore.Query
                                .Direction.DESCENDING)
                .limit(30)
                .addSnapshotListener((snap, err) -> {
                    if (snap == null) return;
                    SharedPreferences prefs = VideoStore.prefs(this);
                    String key = "support_notified_" + myUid;
                    long notified = prefs.getLong(key, 0L);
                    long newest = notified;
                    String newestText = "";
                    for (com.google.firebase.firestore
                            .DocumentSnapshot doc : snap.getDocuments()) {
                        if (!"admin".equals(doc.getString("from"))) {
                            continue;
                        }
                        com.google.firebase.Timestamp created =
                                doc.getTimestamp("createdAt");
                        if (created == null) continue;
                        long at = created.toDate().getTime();
                        if (at > newest) {
                            newest = at;
                            String type = doc.getString("type");
                            String text = doc.getString("text");
                            if ("photo".equals(type)) {
                                newestText = "📷 Foto do suporte";
                            } else if ("audio".equals(type)) {
                                newestText = text == null
                                        || text.isEmpty()
                                        ? "🎧 Áudio do suporte" : text;
                            } else {
                                newestText = text == null ? "" : text;
                            }
                        }
                    }
                    boolean baseline = supportFirstSnapshot
                            && notified == 0L;
                    supportFirstSnapshot = false;
                    if (newest <= notified) return;
                    prefs.edit().putLong(key, newest).apply();
                    if (baseline || newestText.isEmpty()) return;
                    if (prefs.getBoolean("notif_support_open", false)) {
                        return;
                    }
                    showMessageNotification("Marco (suporte)",
                            newestText, "support".hashCode(),
                            "support", "", "");
                });
    }

    private void showMessageNotification(String title, String text,
                                         int id, String section,
                                         String otherUid,
                                         String otherName) {
        NotificationManager manager = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        // Notificação desligada nas Configurações = sem aviso e
        // sem apito (o som não fura a escolha da pessoa).
        if (Build.VERSION.SDK_INT >= 24
                && !manager.areNotificationsEnabled()) return;
        // Marco: "chegou a notificação para você" junto do nome e
        // do assunto — a frase vai no título (é o que a barra do
        // celular mostra primeiro) e nome + mensagem no texto.
        String body = (title == null || title.isEmpty()
                ? "Via Láxia" : title)
                + (text == null || text.isEmpty()
                        ? "" : ": " + text);
        manager.notify(id, buildNotification(
                "🔔 Chegou a notificação para você", body, false,
                section, otherUid, otherName, id));
        playTwoTones();
        speakNotificationPhrase();
    }

    // Voz falando a frase, logo depois dos dois toques do Som 2.
    // Leve de propósito: uma voz só, reutilizada, com freio de
    // 3 s igual ao dos toques; qualquer falha é silenciosa e o
    // aviso escrito + toques já foram entregues antes dela.
    private void speakNotificationPhrase() {
        long now = System.currentTimeMillis();
        if (now - lastVoiceAt < 3000L || voiceTtsFailed) return;
        lastVoiceAt = now;
        // Espera os toques terminarem para a voz não falar por
        // cima deles.
        handler.postDelayed(() -> {
            try {
                if (voiceTts != null && voiceTtsReady) {
                    voiceTts.speak(
                            "Chegou a notificação para você",
                            TextToSpeech.QUEUE_FLUSH, null,
                            "via-laxia-notificacao");
                    return;
                }
                if (voiceTts != null) return;
                voiceTts = new TextToSpeech(this, status -> {
                    if (status != TextToSpeech.SUCCESS
                            || voiceTts == null) {
                        voiceTtsFailed = true;
                        return;
                    }
                    int result = voiceTts.setLanguage(
                            new Locale("pt", "BR"));
                    if (result == TextToSpeech.LANG_MISSING_DATA
                            || result
                                    == TextToSpeech.LANG_NOT_SUPPORTED) {
                        voiceTts.setLanguage(Locale.getDefault());
                    }
                    voiceTts.setSpeechRate(0.95f);
                    voiceTtsReady = true;
                    try {
                        voiceTts.speak(
                                "Chegou a notificação para você",
                                TextToSpeech.QUEUE_FLUSH, null,
                                "via-laxia-notificacao");
                    } catch (Exception ignored) { }
                });
            } catch (Exception ignored) {
                voiceTtsFailed = true;
            }
        }, 900L);
    }

    private Notification buildNotification(String title, String text,
                                           boolean ongoing,
                                           String section,
                                           String otherUid,
                                           String otherName,
                                           int requestCode) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        open.putExtra("open_section", section);
        if (otherUid != null && !otherUid.isEmpty()) {
            open.putExtra("open_other_uid", otherUid);
        }
        if (otherName != null && !otherName.isEmpty()) {
            open.putExtra("open_other_name", otherName);
        }
        // requestCode único por aviso: tocar num aviso antigo abre
        // a conversa dele, não a do aviso mais novo. (Sem data URI
        // de propósito: vialaxia:// é dos links de perfil.)
        PendingIntent pending = PendingIntent.getActivity(
                this, requestCode, open,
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
        long now = System.currentTimeMillis();
        if (now - lastToneAt < 3000L) return;
        lastToneAt = now;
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
