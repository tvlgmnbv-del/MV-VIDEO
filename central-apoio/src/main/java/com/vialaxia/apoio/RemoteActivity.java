package com.vialaxia.apoio;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 3.5.0 — Atendimento remoto consentido no Apoio.
 *
 * O usuário libera no Via Láxia (tela/câmera/microfone, só na sessão);
 * aqui o Marco vê a imagem (cerca de 1 por segundo), ouve e fala por
 * voz, toca num ponto da imagem para mostrar "👉 toque aqui" no
 * celular do usuário e pode sugerir nome/@/e-mail ditados por ele —
 * só vale depois que o usuário confirma na tela dele. Sem controle do
 * aparelho, sem senha/CPF/banco. Transporte: support_sessions no
 * Firestore (sem servidor pago; imagem periódica + voz, não vídeo
 * contínuo).
 */
public class RemoteActivity extends Activity {
    private static final int SAMPLE_RATE = 16000;
    private String chatId = "", userName = "Usuário";
    private TextView status;
    private ImageView screen;
    private Bitmap currentBitmap;
    private EditText nameInput, userInput, emailInput;
    private Button talkButton;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile boolean alive = true;
    private volatile boolean talking = false;
    private long lastSeq = -1;
    private long adminSeq = 0;
    private long guideSeq = 0;
    private long suggestSeq = 0;
    private AudioRecord mic;
    private AudioTrack speaker;
    private volatile String latestVoiceB64 = "";

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (!ApoioApp.unlocked) { finish(); return; }
        chatId = getIntent().getStringExtra("chatId");
        if (chatId == null) chatId = "";
        String n = getIntent().getStringExtra("userName");
        if (n != null && !n.isEmpty()) userName = n;
        build();
        startSpeaker();
        poll();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private Button bigButton(String text, int bg) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(16);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackgroundColor(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        lp.setMargins(dp(12), dp(5), dp(12), dp(5));
        b.setLayoutParams(lp);
        return b;
    }

    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.LTGRAY);
        e.setTextSize(16);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(12), dp(3), dp(12), dp(3));
        e.setLayoutParams(lp);
        return e;
    }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.bg(root);
        root.setPadding(0, dp(28), 0, dp(24));
        scroll.addView(root);
        setContentView(scroll);

        TextView titulo = Ui.label(this, "📹 Atendimento — " + userName,
            22, Color.WHITE);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        titulo.setGravity(Gravity.CENTER);
        root.addView(titulo, Ui.lp());
        status = Ui.label(this,
            "Esperando o usuário liberar no Via Láxia: no suporte dele, "
            + "“📹 Pedir ajuda por vídeo/tela”. Quando ele liberar, a "
            + "tela/câmera aparece aqui.",
            15, Color.rgb(255, 220, 120));
        status.setGravity(Gravity.CENTER);
        root.addView(status, Ui.lp());

        screen = new ImageView(this);
        screen.setBackgroundColor(Color.BLACK);
        screen.setScaleType(ImageView.ScaleType.FIT_CENTER);
        screen.setContentDescription("Tela do usuário. Toque num ponto "
            + "para mostrar onde ele deve tocar.");
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(430));
        sp.setMargins(dp(12), dp(8), dp(12), dp(8));
        screen.setLayoutParams(sp);
        screen.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP
                    && currentBitmap != null) {
                sendGuide(event.getX(), event.getY());
            }
            return true;
        });
        root.addView(screen);

        TextView dica = Ui.label(this,
            "👉 Toque num ponto da imagem para aparecer o destaque "
            + "“toque aqui” no celular do usuário.",
            14, Color.WHITE);
        dica.setGravity(Gravity.CENTER);
        root.addView(dica, Ui.lp());

        talkButton = bigButton("🎤 Falar com o usuário (toque para ligar)",
            Color.rgb(46, 125, 50));
        talkButton.setOnClickListener(v -> toggleTalk());
        root.addView(talkButton);

        TextView ajuda = Ui.label(this,
            "Preenchimento assistido: o usuário dita, você escreve aqui e "
            + "envia; só vale quando ele confirmar na tela dele. "
            + "Nunca senha, CPF ou banco.",
            14, Color.rgb(255, 220, 120));
        ajuda.setGravity(Gravity.CENTER);
        root.addView(ajuda, Ui.lp());
        nameInput = field("Nome que o usuário ditou (ex.: Luan)");
        userInput = field("@usuário (ex.: @luan)");
        emailInput = field("E-mail que o usuário ditou");
        root.addView(nameInput);
        root.addView(userInput);
        root.addView(emailInput);
        Button sendSuggestion = bigButton(
            "✉️ Enviar para o usuário confirmar", Color.rgb(21, 101, 192));
        sendSuggestion.setOnClickListener(v -> sendSuggestion());
        root.addView(sendSuggestion);

        Button end = bigButton("⛔ Encerrar atendimento",
            Color.rgb(198, 40, 40));
        end.setOnClickListener(v -> endSession());
        root.addView(end);
        Button back = bigButton("Voltar", Color.rgb(97, 97, 97));
        back.setOnClickListener(v -> finish());
        root.addView(back);
    }

    private void poll() {
        io.execute(() -> {
            try {
                Rest.ensureAnonymous(this);
                JSONObject f = Rest.session(this, chatId);
                if (f != null) {
                    String st = Rest.str(f, "status");
                    String consent = Rest.str(f, "consent");
                    String mode = Rest.str(f, "mode");
                    long seq = Rest.time(f, "seq");
                    String frame = Rest.str(f, "frame");
                    String audio = Rest.str(f, "audio");
                    if ("sharing".equals(st) && "yes".equals(consent)) {
                        if (seq != lastSeq) {
                            lastSeq = seq;
                            if (!frame.isEmpty()) {
                                try {
                                    byte[] bytes = Base64.decode(frame,
                                        Base64.DEFAULT);
                                    Bitmap bmp = BitmapFactory
                                        .decodeByteArray(bytes, 0,
                                            bytes.length);
                                    if (bmp != null) ui.post(() -> {
                                        if (!alive) return;
                                        currentBitmap = bmp;
                                        screen.setImageBitmap(bmp);
                                    });
                                } catch (Throwable ignored) {}
                            }
                            if (!audio.isEmpty() && speaker != null) {
                                try {
                                    byte[] pcm = Base64.decode(audio,
                                        Base64.DEFAULT);
                                    speaker.write(pcm, 0, pcm.length);
                                } catch (Throwable ignored) {}
                            }
                        }
                        String what = "frente".equals(mode)
                            ? "câmera da frente" : "tras".equals(mode)
                            ? "câmera de trás" : "tela";
                        ui.post(() -> { if (alive) status.setText(
                            "🔴 Ao vivo: vendo a " + what + " de " + userName
                            + " (imagem a cada ~1 segundo) e ouvindo a voz "
                            + "dele se ele liberou o microfone."); });
                    } else if ("ended".equals(st)) {
                        ui.post(() -> { if (alive) status.setText(
                            "Atendimento encerrado. Para começar de novo, o "
                            + "usuário libera outra vez no Via Láxia dele."); });
                    } else {
                        ui.post(() -> { if (alive) status.setText(
                            "Esperando o usuário liberar no Via Láxia: no "
                            + "suporte dele, “📹 Pedir ajuda por vídeo/tela”."); });
                    }
                }
            } catch (Throwable ignored) {}
            ui.postDelayed(() -> { if (alive) poll(); }, 700);
        });
    }

    private void sendGuide(float x, float y) {
        int vw = screen.getWidth(), vh = screen.getHeight();
        if (vw == 0 || vh == 0 || currentBitmap == null) return;
        float scale = Math.min((float) vw / currentBitmap.getWidth(),
            (float) vh / currentBitmap.getHeight());
        float shownW = currentBitmap.getWidth() * scale;
        float shownH = currentBitmap.getHeight() * scale;
        float relX = (x - (vw - shownW) / 2f) / shownW;
        float relY = (y - (vh - shownH) / 2f) / shownH;
        if (relX < 0 || relX > 1 || relY < 0 || relY > 1) return;
        final long seq = ++guideSeq + System.currentTimeMillis() / 1000;
        io.execute(() -> {
            try {
                Rest.ensureAnonymous(this);
                JSONObject fields = new JSONObject();
                fields.put("guideX", Rest.doubleField(relX));
                fields.put("guideY", Rest.doubleField(relY));
                fields.put("guideSeq", Rest.intField(seq));
                fields.put("guideText", Rest.strField("Toque aqui"));
                Rest.patchSession(this, chatId, fields,
                    new String[]{"guideX", "guideY", "guideSeq", "guideText"});
                ui.post(() -> { if (alive) Toast.makeText(this,
                    "👉 Destaque enviado para a tela do usuário.",
                    Toast.LENGTH_SHORT).show(); });
            } catch (Throwable t) {
                ui.post(() -> { if (alive) status.setText(
                    "Não consegui enviar o destaque: " + Rest.friendly(t)); });
            }
        });
    }

    private void sendSuggestion() {
        String name = nameInput.getText().toString().trim();
        String user = userInput.getText().toString().trim();
        String email = emailInput.getText().toString().trim();
        if (name.isEmpty() && user.isEmpty() && email.isEmpty()) {
            Toast.makeText(this, "Escreva o que o usuário ditou primeiro.",
                Toast.LENGTH_SHORT).show();
            return;
        }
        final long seq = ++suggestSeq + System.currentTimeMillis() / 1000;
        io.execute(() -> {
            try {
                Rest.ensureAnonymous(this);
                JSONObject fields = new JSONObject();
                fields.put("suggestName", Rest.strField(name));
                fields.put("suggestUser", Rest.strField(user));
                fields.put("suggestEmail", Rest.strField(email));
                fields.put("suggestSeq", Rest.intField(seq));
                Rest.patchSession(this, chatId, fields, new String[]{
                    "suggestName", "suggestUser", "suggestEmail",
                    "suggestSeq"});
                ui.post(() -> { if (alive) status.setText(
                    "✉️ Enviado! Agora o usuário vê na tela dele e confirma "
                    + "para valer."); });
            } catch (Throwable t) {
                ui.post(() -> { if (alive) status.setText(
                    "Não consegui enviar: " + Rest.friendly(t)); });
            }
        });
    }

    private void toggleTalk() {
        if (talking) {
            talking = false;
            talkButton.setText("🎤 Falar com o usuário (toque para ligar)");
            talkButton.setBackgroundColor(Color.rgb(46, 125, 50));
            stopMic();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                new String[]{Manifest.permission.RECORD_AUDIO}, 3501);
            return;
        }
        startTalking();
    }

    @Override public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 3501 && results.length > 0
                && results[0] == PackageManager.PERMISSION_GRANTED) {
            startTalking();
        } else if (requestCode == 3501) {
            Toast.makeText(this, "Sem microfone não dá para falar com o "
                    + "usuário.", Toast.LENGTH_LONG).show();
        }
    }

    private void startTalking() {
        try {
            int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                Math.max(minBuf, SAMPLE_RATE));
            if (mic.getState() != AudioRecord.STATE_INITIALIZED) {
                Toast.makeText(this, "Microfone não abriu neste aparelho.",
                    Toast.LENGTH_LONG).show();
                return;
            }
            mic.startRecording();
            talking = true;
            talkButton.setText("🔴 Falando… toque para desligar o microfone");
            talkButton.setBackgroundColor(Color.rgb(198, 40, 40));
            new Thread(() -> {
                byte[] chunk = new byte[SAMPLE_RATE * 2 * 45 / 100];
                while (talking && mic != null) {
                    int read = mic.read(chunk, 0, chunk.length);
                    if (read > 0) {
                        latestVoiceB64 = Base64.encodeToString(
                            Arrays.copyOf(chunk, read), Base64.NO_WRAP);
                    }
                }
            }, "apoio-mic").start();
            sendVoiceLoop();
        } catch (Throwable t) {
            Toast.makeText(this, "Não consegui ligar o microfone.",
                Toast.LENGTH_LONG).show();
        }
    }

    private void sendVoiceLoop() {
        io.execute(() -> {
            if (!talking || !alive) return;
            try {
                Rest.ensureAnonymous(this);
                JSONObject fields = new JSONObject();
                fields.put("adminAudio", Rest.strField(latestVoiceB64));
                fields.put("adminSeq",
                    Rest.intField(++adminSeq
                        + System.currentTimeMillis() / 1000));
                Rest.patchSession(this, chatId, fields,
                    new String[]{"adminAudio", "adminSeq"});
            } catch (Throwable ignored) {}
            ui.postDelayed(this::sendVoiceLoop, 900);
        });
    }

    private void stopMic() {
        try {
            if (mic != null) { mic.stop(); mic.release(); }
        } catch (Throwable ignored) {}
        mic = null;
        latestVoiceB64 = "";
    }

    private void startSpeaker() {
        try {
            AudioManager am = (AudioManager)
                getSystemService(AUDIO_SERVICE);
            if (am != null) am.setSpeakerphoneOn(true);
            int minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
            speaker = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build())
                .setAudioFormat(new AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build())
                .setBufferSizeInBytes(Math.max(minBuf, SAMPLE_RATE * 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();
            speaker.play();
        } catch (Throwable ignored) {}
    }

    private void endSession() {
        talking = false;
        stopMic();
        io.execute(() -> {
            try {
                Rest.ensureAnonymous(this);
                JSONObject fields = new JSONObject();
                fields.put("status", Rest.strField("ended"));
                fields.put("consent", Rest.strField("no"));
                fields.put("frame", Rest.strField(""));
                fields.put("audio", Rest.strField(""));
                Rest.patchSession(this, chatId, fields,
                    new String[]{"status", "consent", "frame", "audio"});
                ui.post(() -> { if (alive) status.setText(
                    "Atendimento encerrado dos dois lados."); });
            } catch (Throwable t) {
                ui.post(() -> { if (alive) status.setText(
                    "Não consegui encerrar: " + Rest.friendly(t)); });
            }
        });
    }

    @Override protected void onDestroy() {
        alive = false;
        talking = false;
        stopMic();
        try {
            if (speaker != null) { speaker.stop(); speaker.release(); }
        } catch (Throwable ignored) {}
        super.onDestroy();
    }
}
