package com.mvvideo.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.provider.Settings;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.Surface;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 0.47.34 — Atendimento remoto CONSENTIDO dentro do Via Láxia.
 *
 * O usuário escolhe o que liberar (tela, câmera da frente, câmera de
 * trás, microfone), o Android pede as permissões e só então começa.
 * Indicador visível o tempo todo + botão Parar bem grande + notificação
 * fixa com "Parar". O suporte (Marco, no Apoio) vê imagens da tela/
 * câmera (cerca de 1 por segundo) e conversa por voz; ele NÃO controla
 * o aparelho: não digita, não clica, não vê fotos/mensagens/senhas.
 * Para guiar, ele toca num ponto e aqui aparece um destaque
 * "👉 Toque aqui" (com a permissão opcional de sobreposição) e pode
 * sugerir nome/@, que só vale se o usuário confirmar nesta tela.
 *
 * Transporte sem servidor pago: documento support_sessions/{uid} no
 * Firestore (imagem JPEG + trechos de voz em base64). Sem WebRTC/TURN
 * neste passo: é imagem periódica + voz, não vídeo contínuo.
 */
public class RemoteSupportActivity extends Activity {
    private static final int REQ_PERMS = 4701;
    private static final int REQ_PROJECTION = 4702;
    private static final int SAMPLE_RATE = 16000;

    private String uid = "";
    private String mode = "tela"; // tela | frente | tras
    private TextView statusView;
    private TextView bannerView;
    private Button startButton;
    private Button stopButton;
    private CheckBox micCheck;
    private CheckBox hearCheck;
    private final List<Button> modeButtons = new ArrayList<>();

    private volatile boolean sharing = false;
    private volatile String latestFrameB64 = "";
    private volatile String latestAudioB64 = "";
    private long seq = 0;
    private long lastAdminSeq = -1;
    private long lastGuideSeq = -1;
    private long lastSuggestSeq = -1;

    private HandlerThread captureThread;
    private Handler captureHandler;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private android.hardware.display.VirtualDisplay virtualDisplay;
    private ImageReader screenReader;
    private CameraDevice camera;
    private volatile int cameraGeneration = 0;
    private CameraCaptureSession cameraSession;
    private ImageReader cameraReader;
    private AudioRecord mic;
    private Thread micThread;
    private AudioTrack speaker;
    private ListenerRegistration sessionListener;
    private View overlayView;
    private long lastFrameAt = 0;

    private final Runnable sender = new Runnable() {
        @Override public void run() {
            if (!sharing) return;
            sendFrame();
            ui.postDelayed(this, 900);
        }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        uid = getIntent().getStringExtra("uid");
        if (uid == null) uid = "";
        buildUi();
        RemoteSupportService.stopCallback = () -> ui.post(() -> stopSharing(true));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView label(String text, int size, String color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(Color.parseColor(color));
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setPadding(dp(4), dp(6), dp(4), dp(6));
        return t;
    }

    private Button bigButton(String text, String bg) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(17);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.parseColor(bg));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        lp.setMargins(0, dp(6), 0, dp(6));
        b.setLayoutParams(lp);
        return b;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(18));
        root.setBackgroundColor(Color.parseColor("#FFF8E1"));
        scroll.addView(root);
        setContentView(scroll);

        root.addView(label("📹 Ajuda por vídeo/tela", 24, "#111111", true));
        root.addView(label("Se você não sabe onde tocar ou onde colocar o nome, "
                + "o Marco (suporte) pode ver a sua tela ou a sua câmera e "
                + "conversar com você por voz, mostrando onde tocar.\n\n"
                + "• Só começa se VOCÊ liberar aqui, nesta sessão.\n"
                + "• Ele não controla o seu celular: não digita, não clica "
                + "e não vê suas fotos, mensagens nem senhas.\n"
                + "• Você pode parar a qualquer momento no botão vermelho.",
                16, "#333333", false));

        bannerView = label("", 17, "#B71C1C", true);
        bannerView.setGravity(Gravity.CENTER);
        bannerView.setVisibility(View.GONE);
        root.addView(bannerView);

        root.addView(label("O que você quer mostrar para o suporte?", 17,
                "#111111", true));
        String[][] modes = {
                {"tela", "🖥️ Minha tela (dentro do Via Láxia)"},
                {"frente", "🤳 Câmera da frente"},
                {"tras", "📷 Câmera de trás"}};
        for (String[] m : modes) {
            Button b = bigButton(m[1], "#455A64");
            final String value = m[0];
            b.setOnClickListener(v -> switchMode(value));
            modeButtons.add(b);
            root.addView(b);
        }
        paintModes();

        micCheck = new CheckBox(this);
        micCheck.setText("🎤 Liberar meu microfone (o suporte ouve minha voz)");
        micCheck.setTextSize(16);
        micCheck.setChecked(true);
        root.addView(micCheck);

        hearCheck = new CheckBox(this);
        hearCheck.setText("🔊 Ouvir a voz do suporte neste aparelho");
        hearCheck.setTextSize(16);
        hearCheck.setChecked(true);
        root.addView(hearCheck);

        Button overlayBtn = bigButton(
                "👉 Permitir o destaque “toque aqui” sobre o aplicativo (opcional)",
                "#6A1B9A");
        overlayBtn.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
                try {
                    startActivity(new Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    Toast.makeText(this, "Não consegui abrir essa permissão "
                            + "neste aparelho.", Toast.LENGTH_LONG).show();
                }
            } else {
                Toast.makeText(this, "Destaque “toque aqui” já permitido. 🙂",
                        Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(overlayBtn);

        startButton = bigButton("▶️ Liberar e começar o atendimento", "#2E7D32");
        startButton.setOnClickListener(v -> confirmConsent());
        root.addView(startButton);

        stopButton = bigButton("⛔ PARAR o compartilhamento", "#C62828");
        stopButton.setVisibility(View.GONE);
        stopButton.setOnClickListener(v -> stopSharing(true));
        root.addView(stopButton);

        statusView = label("Nada está sendo compartilhado agora.",
                15, "#555555", false);
        root.addView(statusView);

        Button back = bigButton("Voltar", "#757575");
        back.setOnClickListener(v -> finish());
        root.addView(back);
    }

    // 0.47.57: trocar frente/tras DURANTE o atendimento, sem
    // parar a sessao (o Marco pediu a troca de camera). Tela
    // continua exigindo parar e liberar de novo, porque a
    // permissao de projecao e outra. O modo novo vai na
    // sessao pelo sendFrame (a cada 400 ms).
    private void switchMode(String value) {
        if (value.equals(mode)) return;
        if (!sharing) {
            mode = value;
            paintModes();
            return;
        }
        if ("tela".equals(value) || "tela".equals(mode)) {
            Toast.makeText(this, "Para trocar entre tela e "
                    + "câmera, toque em PARAR e comece de novo "
                    + "liberando o outro modo.",
                    Toast.LENGTH_LONG).show();
            paintModes();
            return;
        }
        mode = value;
        paintModes();
        cameraGeneration++;
        try { if (cameraSession != null) cameraSession.close(); }
        catch (Exception ignored) {}
        cameraSession = null;
        try { if (camera != null) camera.close(); }
        catch (Exception ignored) {}
        camera = null;
        try { if (cameraReader != null) cameraReader.close(); }
        catch (Exception ignored) {}
        cameraReader = null;
        latestFrameB64 = "";
        bannerView.setText("🔴 Você está compartilhando "
                + modeLabel() + " com o suporte");
        statusView.setText("Atendimento ligado. O suporte está "
                + "vendo " + modeLabel()
                + ". Toque em PARAR quando quiser encerrar.");
        openCamera("frente".equals(mode));
    }

    private void paintModes() {
        String[] values = {"tela", "frente", "tras"};
        for (int i = 0; i < modeButtons.size(); i++) {
            modeButtons.get(i).setBackgroundColor(Color.parseColor(
                    values[i].equals(mode) ? "#1565C0" : "#455A64"));
        }
    }

    private String modeLabel() {
        if ("frente".equals(mode)) return "a câmera da frente";
        if ("tras".equals(mode)) return "a câmera de trás";
        return "a sua tela";
    }

    private void confirmConsent() {
        if (uid.isEmpty()) {
            Toast.makeText(this, "Abra o suporte primeiro para ligar a "
                    + "sua conversa.", Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Você libera o atendimento?")
                .setMessage("O suporte vai ver " + modeLabel()
                        + (micCheck.isChecked() ? " e ouvir seu microfone" : "")
                        + ", só nesta sessão, para te orientar.\n\n"
                        + "Ele não controla seu celular e não vê fotos, "
                        + "mensagens nem senhas. Você pode parar quando "
                        + "quiser no botão vermelho PARAR.")
                .setPositiveButton("Sim, eu libero", (d, w) -> askPermissions())
                .setNegativeButton("Agora não", null)
                .show();
    }

    private void askPermissions() {
        List<String> need = new ArrayList<>();
        if (!"tela".equals(mode)
                && checkSelfPermission(Manifest.permission.CAMERA)
                        != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.CAMERA);
        }
        if (micCheck.isChecked()
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!need.isEmpty()) {
            requestPermissions(need.toArray(new String[0]), REQ_PERMS);
            return;
        }
        beginCapture();
    }

    @Override public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ_PERMS) return;
        for (int i = 0; i < permissions.length; i++) {
            if (results[i] != PackageManager.PERMISSION_GRANTED
                    && !Manifest.permission.POST_NOTIFICATIONS
                            .equals(permissions[i])) {
                Toast.makeText(this, "Sem essa permissão o atendimento não "
                        + "começa. Nada foi compartilhado.",
                        Toast.LENGTH_LONG).show();
                return;
            }
        }
        beginCapture();
    }

    private void beginCapture() {
        // Serviço em primeiro plano: notificação fixa "compartilhando"
        // com botão Parar (exigência do Android para tela/microfone).
        Intent svc = new Intent(this, RemoteSupportService.class);
        svc.putExtra("mode", mode);
        svc.putExtra("mic", micCheck.isChecked());
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc);
        else startService(svc);

        captureThread = new HandlerThread("remote-support");
        captureThread.start();
        captureHandler = new Handler(captureThread.getLooper());

        if ("tela".equals(mode)) {
            MediaProjectionManager mpm = (MediaProjectionManager)
                    getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mpm.createScreenCaptureIntent(),
                    REQ_PROJECTION);
        } else {
            startSharingState();
            openCamera("frente".equals(mode));
        }
        if (micCheck.isChecked()) startMic();
        if (hearCheck.isChecked()) startSpeaker();
        listenSession();
    }

    @Override protected void onActivityResult(int requestCode,
            int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PROJECTION) return;
        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(this, "Você não liberou a tela. Nada foi "
                    + "compartilhado.", Toast.LENGTH_LONG).show();
            stopService(new Intent(this, RemoteSupportService.class));
            return;
        }
        MediaProjectionManager mpm = (MediaProjectionManager)
                getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        projection = mpm.getMediaProjection(resultCode, data);
        if (projection == null) {
            Toast.makeText(this, "Não consegui começar a tela neste "
                    + "aparelho.", Toast.LENGTH_LONG).show();
            stopService(new Intent(this, RemoteSupportService.class));
            return;
        }
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() {
                ui.post(() -> { if (sharing) stopSharing(false); });
            }
        }, captureHandler);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = 540;
        int h = Math.max(640, Math.min(1100,
                (int) (540f * dm.heightPixels / Math.max(1, dm.widthPixels))));
        screenReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
        screenReader.setOnImageAvailableListener(reader -> {
            Image image = null;
            try {
                image = reader.acquireLatestImage();
                if (image == null || !sharing) return;
                long now = System.currentTimeMillis();
                if (now - lastFrameAt < 800) return;
                lastFrameAt = now;
                Bitmap bmp = imageToBitmap(image);
                if (bmp != null) {
                    latestFrameB64 = jpegB64(bmp, 55);
                    bmp.recycle();
                }
            } catch (Exception ignored) {
            } finally {
                if (image != null) image.close();
            }
        }, captureHandler);
        virtualDisplay = projection.createVirtualDisplay("ViaLaxiaSuporte",
                w, h, dm.densityDpi,
                android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                screenReader.getSurface(), null, captureHandler);
        startSharingState();
        statusView.setText("Compartilhando a tela. Pode voltar para a tela "
                + "do Via Láxia que o suporte continua vendo; a "
                + "notificação fixa mostra o botão Parar.");
    }

    private Bitmap imageToBitmap(Image image) {
        Image.Plane[] planes = image.getPlanes();
        if (planes.length == 0) return null;
        ByteBuffer buffer = planes[0].getBuffer();
        int pixelStride = planes[0].getPixelStride();
        int rowStride = planes[0].getRowStride();
        int rowPadding = rowStride - pixelStride * image.getWidth();
        Bitmap bmp = Bitmap.createBitmap(
                image.getWidth() + rowPadding / pixelStride,
                image.getHeight(), Bitmap.Config.ARGB_8888);
        bmp.copyPixelsFromBuffer(buffer);
        if (rowPadding == 0) return bmp;
        Bitmap cropped = Bitmap.createBitmap(bmp, 0, 0,
                image.getWidth(), image.getHeight());
        bmp.recycle();
        return cropped;
    }

    private String jpegB64(Bitmap bmp, int quality) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    private void openCamera(boolean front) {
        final int generation = ++cameraGeneration;
        try {
            CameraManager cm = (CameraManager)
                    getSystemService(Context.CAMERA_SERVICE);
            String chosen = null;
            int sensorOrientation = 90;
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                boolean isFront = facing != null && facing
                        == CameraCharacteristics.LENS_FACING_FRONT;
                if (isFront == front) {
                    chosen = id;
                    Integer so = cc.get(
                            CameraCharacteristics.SENSOR_ORIENTATION);
                    if (so != null) sensorOrientation = so;
                    break;
                }
            }
            if (chosen == null) {
                Toast.makeText(this, "Não achei essa câmera neste aparelho.",
                        Toast.LENGTH_LONG).show();
                stopSharing(true);
                return;
            }
            final int jpegOrientation = front
                    ? (sensorOrientation + 180) % 360 : sensorOrientation;
            cameraReader = ImageReader.newInstance(640, 480,
                    ImageFormat.JPEG, 2);
            cameraReader.setOnImageAvailableListener(reader -> {
                Image image = null;
                try {
                    image = reader.acquireLatestImage();
                    if (image == null || !sharing) return;
                    long now = System.currentTimeMillis();
                    if (now - lastFrameAt < 800) return;
                    lastFrameAt = now;
                    ByteBuffer buffer = image.getPlanes()[0].getBuffer();
                    byte[] bytes = new byte[buffer.remaining()];
                    buffer.get(bytes);
                    Bitmap bmp = BitmapFactory.decodeByteArray(
                            bytes, 0, bytes.length);
                    if (bmp != null) {
                        Bitmap small = Bitmap.createScaledBitmap(
                                bmp, 480, 360, true);
                        latestFrameB64 = jpegB64(small, 55);
                        if (small != bmp) small.recycle();
                        bmp.recycle();
                    }
                } catch (Exception ignored) {
                } finally {
                    if (image != null) image.close();
                }
            }, captureHandler);
            if (checkSelfPermission(Manifest.permission.CAMERA)
                    != PackageManager.PERMISSION_GRANTED) return;
            cm.openCamera(chosen, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice device) {
                    camera = device;
                    try {
                        device.createCaptureSession(
                                Arrays.asList(cameraReader.getSurface()),
                                new CameraCaptureSession.StateCallback() {
                                    @Override public void onConfigured(
                                            CameraCaptureSession session) {
                                        cameraSession = session;
                                        try {
                                            CaptureRequest.Builder req =
                                                    device.createCaptureRequest(
                                                            CameraDevice.TEMPLATE_PREVIEW);
                                            req.addTarget(
                                                    cameraReader.getSurface());
                                            req.set(CaptureRequest.JPEG_ORIENTATION,
                                                    jpegOrientation);
                                            session.setRepeatingRequest(
                                                    req.build(), null,
                                                    captureHandler);
                                        } catch (Exception ignored) {}
                                    }
                                    @Override public void onConfigureFailed(
                                            CameraCaptureSession session) {}
                                }, captureHandler);
                    } catch (Exception ignored) {}
                }
                @Override public void onDisconnected(CameraDevice device) {
                    device.close();
                }
                @Override public void onError(CameraDevice device, int error) {
                    device.close();
                }
            }, captureHandler);
        } catch (Exception e) {
            Toast.makeText(this, "Não consegui abrir a câmera: "
                    + e.getMessage(), Toast.LENGTH_LONG).show();
            stopSharing(true);
        }
    }

    private void startMic() {
        try {
            int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) return;
            mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(minBuf, SAMPLE_RATE));
            if (mic.getState() != AudioRecord.STATE_INITIALIZED) return;
            mic.startRecording();
            micThread = new Thread(() -> {
                byte[] chunk = new byte[SAMPLE_RATE * 2 * 45 / 100];
                while (sharing || mic != null) {
                    if (mic == null) break;
                    int read = mic.read(chunk, 0, chunk.length);
                    if (read > 0) {
                        latestAudioB64 = Base64.encodeToString(
                                Arrays.copyOf(chunk, read), Base64.NO_WRAP);
                    }
                    if (!sharing) break;
                }
            }, "remote-mic");
            micThread.start();
        } catch (Exception ignored) {}
    }

    private void startSpeaker() {
        try {
            int minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            AudioManager am = (AudioManager)
                    getSystemService(Context.AUDIO_SERVICE);
            if (am != null) am.setSpeakerphoneOn(true);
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
        } catch (Exception ignored) {}
    }

    private DocumentReference sessionRef() {
        return FirebaseBackend.firestore()
                .collection("support_sessions").document(uid);
    }

    private void startSharingState() {
        sharing = true;
        seq = 0;
        lastAdminSeq = -1;
        lastGuideSeq = -1;
        lastSuggestSeq = -1;
        latestFrameB64 = "";
        latestAudioB64 = "";
        bannerView.setText("🔴 Você está compartilhando "
                + modeLabel() + " com o suporte");
        bannerView.setVisibility(View.VISIBLE);
        startButton.setVisibility(View.GONE);
        stopButton.setVisibility(View.VISIBLE);
        statusView.setText("Atendimento ligado. O suporte está vendo "
                + modeLabel() + ". Toque em PARAR quando quiser encerrar.");
        SharedPreferences prefs = VideoStore.prefs(this);
        Map<String, Object> session = new HashMap<>();
        session.put("uid", uid);
        session.put("userName", prefs.getString("profile_name", ""));
        session.put("status", "sharing");
        session.put("consent", "yes");
        session.put("streamUrl", "");
        session.put("mode", mode);
        session.put("frame", "");
        session.put("audio", "");
        session.put("seq", 0L);
        session.put("adminAudio", "");
        session.put("adminSeq", 0L);
        session.put("guideX", 0.5);
        session.put("guideY", 0.5);
        session.put("guideSeq", 0L);
        session.put("guideText", "");
        session.put("suggestName", "");
        session.put("suggestUser", "");
        session.put("suggestEmail", "");
        session.put("suggestSeq", 0L);
        session.put("createdAt", FieldValue.serverTimestamp());
        session.put("updatedAt", FieldValue.serverTimestamp());
        sessionRef().set(session, SetOptions.merge());
        ui.removeCallbacks(sender);
        ui.postDelayed(sender, 400);
    }

    private void sendFrame() {
        if (uid.isEmpty()) return;
        Map<String, Object> update = new HashMap<>();
        update.put("status", "sharing");
        update.put("consent", "yes");
        update.put("mode", mode);
        update.put("frame", latestFrameB64);
        update.put("audio", micCheck.isChecked() ? latestAudioB64 : "");
        update.put("seq", ++seq);
        update.put("updatedAt", FieldValue.serverTimestamp());
        sessionRef().update(update);
    }

    private void listenSession() {
        if (sessionListener != null) sessionListener.remove();
        sessionListener = sessionRef().addSnapshotListener((snap, err) -> {
            if (snap == null || !snap.exists() || !sharing) return;
            String status = snap.getString("status");
            if ("ended".equals(status)) {
                Toast.makeText(this, "O suporte encerrou o atendimento.",
                        Toast.LENGTH_LONG).show();
                stopSharing(false);
                return;
            }
            Long adminSeq = snap.getLong("adminSeq");
            if (adminSeq != null && adminSeq > lastAdminSeq) {
                if (lastAdminSeq >= 0 && hearCheck.isChecked()
                        && speaker != null) {
                    String audio = snap.getString("adminAudio");
                    if (audio != null && !audio.isEmpty()) {
                        try {
                            byte[] pcm = Base64.decode(audio, Base64.DEFAULT);
                            new Thread(() -> {
                                try { speaker.write(pcm, 0, pcm.length); }
                                catch (Exception ignored) {}
                            }).start();
                        } catch (Exception ignored) {}
                    }
                }
                lastAdminSeq = adminSeq;
            }
            Long guideSeq = snap.getLong("guideSeq");
            if (guideSeq != null && guideSeq > lastGuideSeq) {
                if (lastGuideSeq >= 0) {
                    Double gx = snap.getDouble("guideX");
                    Double gy = snap.getDouble("guideY");
                    String gt = snap.getString("guideText");
                    showGuide(gx == null ? 0.5 : gx, gy == null ? 0.5 : gy,
                            gt == null || gt.isEmpty() ? "Toque aqui" : gt);
                }
                lastGuideSeq = guideSeq;
            }
            Long suggestSeq = snap.getLong("suggestSeq");
            if (suggestSeq != null && suggestSeq > lastSuggestSeq) {
                if (lastSuggestSeq >= 0) {
                    String name = snap.getString("suggestName");
                    String user = snap.getString("suggestUser");
                    String email = snap.getString("suggestEmail");
                    if ((name != null && !name.isEmpty())
                            || (user != null && !user.isEmpty())
                            || (email != null && !email.isEmpty())) {
                        showSuggestion(name == null ? "" : name,
                                user == null ? "" : user,
                                email == null ? "" : email);
                    }
                }
                lastSuggestSeq = suggestSeq;
            }
        });
    }

    /** Destaque guiado: círculo pulsante "👉 Toque aqui" no ponto que o
     *  Marco tocou no Apoio. Só aparece com a permissão de sobreposição;
     *  sem ela, avisa por texto nesta tela. Nunca clica pelo usuário. */
    private void showGuide(double relX, double relY, String text) {
        statusView.setText("👉 O suporte está mostrando onde tocar: " + text);
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "👉 " + text + " (ative o destaque sobre "
                    + "o aplicativo para ver a seta na tela)",
                    Toast.LENGTH_LONG).show();
            return;
        }
        removeOverlay();
        final float density = getResources().getDisplayMetrics().density;
        View marker = new View(this) {
            private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float cx = getWidth() / 2f;
                float cy = 70 * density;
                ring.setStyle(Paint.Style.STROKE);
                ring.setStrokeWidth(7 * density);
                ring.setColor(Color.parseColor("#FF5722"));
                canvas.drawCircle(cx, cy, 46 * density, ring);
                ring.setColor(Color.parseColor("#FFC107"));
                canvas.drawCircle(cx, cy, 30 * density, ring);
                textPaint.setColor(Color.WHITE);
                textPaint.setTextSize(21 * density);
                textPaint.setFakeBoldText(true);
                textPaint.setShadowLayer(6 * density, 0, 2 * density,
                        Color.BLACK);
                textPaint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("👉 " + text, cx, cy + 92 * density, textPaint);
            }
        };
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int size = (int) (260 * density);
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                size, (int) (190 * density),
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = (int) (relX * dm.widthPixels) - size / 2;
        params.y = (int) (relY * dm.heightPixels)
                - (int) (70 * density);
        try {
            WindowManager wm = (WindowManager)
                    getSystemService(Context.WINDOW_SERVICE);
            wm.addView(marker, params);
            overlayView = marker;
            ui.postDelayed(this::removeOverlay, 4500);
        } catch (Exception e) {
            Toast.makeText(this, "👉 " + text, Toast.LENGTH_LONG).show();
        }
    }

    private void removeOverlay() {
        if (overlayView != null) {
            try {
                WindowManager wm = (WindowManager)
                        getSystemService(Context.WINDOW_SERVICE);
                wm.removeView(overlayView);
            } catch (Exception ignored) {}
            overlayView = null;
        }
    }

    /** Sugestão de nome/@ do suporte: só vale se o usuário confirmar. */
    private void showSuggestion(final String name, final String user,
            final String email) {
        StringBuilder msg = new StringBuilder(
                "O suporte sugeriu preencher assim:\n");
        if (!name.isEmpty()) msg.append("\nNome: ").append(name);
        if (!user.isEmpty()) msg.append("\nUsuário: ").append(user);
        if (!email.isEmpty()) msg.append("\nE-mail: ").append(email);
        msg.append("\n\nQuer usar? Nada muda sem você confirmar.");
        new AlertDialog.Builder(this)
                .setTitle("Sugestão do suporte")
                .setMessage(msg.toString())
                .setPositiveButton("Sim, usar", (d, w) -> {
                    SharedPreferences.Editor editor =
                            VideoStore.prefs(this).edit();
                    if (!name.isEmpty()) editor.putString("profile_name", name);
                    if (!user.isEmpty()) {
                        String handle = user.startsWith("@") ? user : "@" + user;
                        editor.putString("profile_username", handle);
                    }
                    if (!email.isEmpty()) {
                        editor.putString("profile_email", email.trim());
                    }
                    editor.apply();
                    Toast.makeText(this, "Preenchido! Confira em Editar "
                            + "perfil e toque em Confirmar para salvar.",
                            Toast.LENGTH_LONG).show();
                    statusView.setText("Sugestão aceita por você. Confira em "
                            + "Editar perfil e confirme.");
                })
                .setNegativeButton("Não usar", null)
                .show();
    }

    private void stopSharing(boolean tellServer) {
        boolean wasSharing = sharing;
        sharing = false;
        ui.removeCallbacks(sender);
        removeOverlay();
        if (sessionListener != null) {
            sessionListener.remove();
            sessionListener = null;
        }
        try { if (virtualDisplay != null) virtualDisplay.release(); }
        catch (Exception ignored) {}
        virtualDisplay = null;
        try { if (screenReader != null) screenReader.close(); }
        catch (Exception ignored) {}
        screenReader = null;
        try { if (projection != null) projection.stop(); }
        catch (Exception ignored) {}
        projection = null;
        try { if (cameraSession != null) cameraSession.close(); }
        catch (Exception ignored) {}
        cameraSession = null;
        try { if (camera != null) camera.close(); }
        catch (Exception ignored) {}
        camera = null;
        try { if (cameraReader != null) cameraReader.close(); }
        catch (Exception ignored) {}
        cameraReader = null;
        try {
            if (mic != null) { mic.stop(); mic.release(); }
        } catch (Exception ignored) {}
        mic = null;
        try {
            if (speaker != null) { speaker.stop(); speaker.release(); }
        } catch (Exception ignored) {}
        speaker = null;
        if (captureThread != null) {
            captureThread.quitSafely();
            captureThread = null;
        }
        stopService(new Intent(this, RemoteSupportService.class));
        latestFrameB64 = "";
        latestAudioB64 = "";
        if (tellServer && wasSharing && !uid.isEmpty()) {
            Map<String, Object> update = new HashMap<>();
            update.put("status", "ended");
            update.put("consent", "no");
            update.put("frame", "");
            update.put("audio", "");
            update.put("updatedAt", FieldValue.serverTimestamp());
            sessionRef().update(update);
        }
        bannerView.setVisibility(View.GONE);
        startButton.setVisibility(View.VISIBLE);
        stopButton.setVisibility(View.GONE);
        statusView.setText("Compartilhamento parado. Nada está sendo "
                + "mostrado para o suporte agora.");
    }

    @Override protected void onDestroy() {
        // Fechar esta tela NÃO para a tela compartilhada (o usuário volta
        // ao Via Láxia para mostrar o erro); parar é pelo botão vermelho
        // ou pela notificação. Câmera/microfone param ao sair da tela
        // se não for modo tela, por privacidade.
        if (sharing && !"tela".equals(mode)) stopSharing(true);
        super.onDestroy();
    }
}
