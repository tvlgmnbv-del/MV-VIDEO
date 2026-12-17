package com.mvvideo.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.PointF;
import android.graphics.SurfaceTexture;
import android.media.FaceDetector;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Surface;
import android.view.TextureView;
import android.app.AlertDialog;
import android.widget.Button;
import android.widget.PopupMenu;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.firestore.FieldValue;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class LiveActivity extends Activity {
    private static final int REQ_LIVE_PERMISSION = 61;

    private TextureView preview;
    private android.view.View faceOval;
    private TextView status;
    private TextView viewers;
    private TextView followersView;
    private Button toggle;
    // 0.47.6 — Controles da live: encerrar, pausar/retomar, convidar e
    // engrenagem de moderação (expulsar, bloquear, cancelar comentário).
    private Button endButton;
    private Button pauseButton;
    private Button inviteButton;
    private boolean paused;
    private boolean commentsCancelled;
    private int followers;
    private int likes;
    private int reportsAgainst;
    private boolean followerCountChecked;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private HandlerThread thread;
    private Handler handler;
    private boolean live;
    // Para que a câmera abriu: teste facial NÃO é live. Só o
    // botão "Começar live" (depois de aprovado) marca ao vivo.
    private boolean previewForFaceTest;
    private boolean faceTestPassed;
    private boolean faceTestRunning;
    // 0.47.38: foto do Marco no meio da tela da live. Some assim
    // que o teste facial começa e não fica durante a live.
    private ImageView marcoPhoto;
    // 0.47.39: aviso amarelo (só antes do teste), quadradinho de
    // espectadores perto do LIVE e estado do teste facial guiado.
    private TextView warning;
    private TextView viewerCount;
    private int viewerTotal;
    private int faceStep;
    private long faceStepStartedAt;
    private float faceBaseX = -1f;
    private float faceBaseY = -1f;
    private int firstSideSign;
    private int firstTiltSign;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_live);
        preview = findViewById(R.id.live_preview);
        installFaceOval();
        status = findViewById(R.id.live_status);
        viewers = findViewById(R.id.live_viewers);
        followersView = findViewById(R.id.live_followers);
        toggle = findViewById(R.id.live_toggle);
        // 0.47.21: foto do Marco logo abaixo do LIVE.
        marcoPhoto = findViewById(R.id.live_marco_photo);
        if (marcoPhoto != null) marcoPhoto.setImageBitmap(MarcoLivePhoto.bitmap());
        warning = findViewById(R.id.live_warning);
        viewerCount = findViewById(R.id.live_viewer_count);
        setViewerCount(0);
        followers = Math.max(0, VideoStore.prefs(this).getInt("profile_followers", 0));
        likes = 0;
        for (VideoStore.VideoItem video : VideoStore.loadForAccount(
                this, AccountSync.currentUid(), true)) {
            if (!video.draft) {
                likes += video.baseLikes
                        + (VideoStore.isLiked(this, video.id) ? 1 : 0);
            }
        }
        reportsAgainst = Math.max(
                VideoStore.prefs(this).getInt("moderation_reports_against_me", 0),
                ModerationStore.warnings(this));
        updateLiveGate(false);
        checkRemoteLiveBlock();
        findViewById(R.id.live_close).setOnClickListener(v -> finish());
        setupLiveControls();
        toggle.setOnClickListener(v -> {
            if (live) stopLive();
            else if (faceTestPassed) startLive();
            else startFaceTest();
        });
        toggle.setOnLongClickListener(v -> {
            if (live) {
                ModerationStore.recordReport(this, "live", "minha live", "Sem camisa mostrando o tórax / conteúdo adulto na live");
                int total = ModerationStore.addWarning(this, "Live fechada: sem camisa mostrando o tórax ou conteúdo adulto");
                stopLive();
                blockLivePermanently("gesto/objeto sexual ou partes íntimas durante a live");
                return true;
            }
            return false;
        });
    }


    // 0.47.38: ao iniciar o teste para live, a foto do meio some
    // imediatamente, deixando o espaço limpo para a câmera/rosto
    // da pessoa durante a verificação facial e a live. Se voltar
    // ou cancelar sem live, a foto volta como era.
    // 0.47.39: assim que o teste começa, foto E aviso amarelo
    // somem e não voltam em nenhum estado do teste/live — a
    // câmera da pessoa aparece limpa. Só voltam se cancelar,
    // negar permissão ou o teste ficar inconclusivo sem live.
    // Marco (11:20): pode aprovar a live, mas é SÓ A CABEÇA que
    // tem que estar dentro do redondo/arco certinho — não o corpo
    // inteiro. Aprovação exige cabeça/rosto dentro do arco, no
    // tamanho e centro certos, junto dos movimentos guiados
    // (olhar câmera, cabeça lados/cima/baixo). Fora do arco não
    // aprova e não pune: inconclusivo, sem bloqueio.
    private void installFaceOval() {
        android.view.ViewGroup parent =
                (android.view.ViewGroup) preview.getParent();
        faceOval = new android.view.View(this);
        android.graphics.drawable.GradientDrawable oval =
                new android.graphics.drawable.GradientDrawable();
        oval.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        oval.setColor(android.graphics.Color.TRANSPARENT);
        oval.setStroke(6, android.graphics.Color.rgb(34, 197, 94));
        faceOval.setBackground(oval);
        float density = getResources().getDisplayMetrics().density;
        android.widget.FrameLayout.LayoutParams params =
                new android.widget.FrameLayout.LayoutParams(
                        (int) (250 * density), (int) (330 * density),
                        android.view.Gravity.CENTER);
        faceOval.setLayoutParams(params);
        faceOval.setVisibility(android.view.View.GONE);
        parent.addView(faceOval, 1);
    }

    private void setFaceOvalVisible(boolean visible) {
        if (faceOval != null) {
            faceOval.setVisibility(visible
                    ? android.view.View.VISIBLE
                    : android.view.View.GONE);
        }
    }

    private void hideMarcoPhoto() {
        if (marcoPhoto != null) {
            marcoPhoto.setVisibility(android.view.View.GONE);
        }
        if (warning != null) {
            warning.setVisibility(android.view.View.GONE);
        }
    }

    private void showMarcoPhoto() {
        if (live || faceTestRunning || faceTestPassed) {
            hideMarcoPhoto();
            return;
        }
        if (marcoPhoto != null) {
            marcoPhoto.setVisibility(android.view.View.VISIBLE);
        }
        if (warning != null) {
            warning.setVisibility(android.view.View.VISIBLE);
        }
    }

    // Contador de espectadores do quadradinho perto do LIVE.
    // Sem servidor de live ainda: número local honesto (0 =
    // ninguém assistindo neste teste), sem inventar gente.
    // Quando o servidor ligar, ele chama este mesmo método a
    // cada pessoa que entrar/sair.
    private void setViewerCount(int total) {
        viewerTotal = Math.max(0, total);
        if (viewerCount != null) {
            viewerCount.setText(String.valueOf(viewerTotal));
        }
        if (viewers != null) {
            viewers.setText(viewerTotal + " assistindo");
        }
    }

    // ---- Controles da live (0.47.6) ----
    private void setupLiveControls() {
        endButton = findViewById(R.id.live_end);
        pauseButton = findViewById(R.id.live_pause);
        inviteButton = findViewById(R.id.live_invite);
        findViewById(R.id.live_settings).setOnClickListener(v -> showLiveSettingsMenu(v));
        endButton.setOnClickListener(v -> endLive());
        pauseButton.setOnClickListener(v -> {
            if (paused) resumeLive();
            else pauseLive();
        });
        inviteButton.setOnClickListener(v -> inviteToLive());
        updateLiveControls();
    }

    private void updateLiveControls() {
        if (endButton == null) return;
        boolean active = live || paused;
        endButton.setEnabled(active);
        endButton.setAlpha(active ? 1f : 0.5f);
        pauseButton.setEnabled(active);
        pauseButton.setAlpha(active ? 1f : 0.5f);
        pauseButton.setText(paused ? "▶ Retomar Live" : "⏸ Pausar Live");
    }

    private void endLive() {
        if (!live && !paused) {
            Toast.makeText(this, "A live ainda não começou.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Encerrar Live")
                .setMessage("Tem certeza que quer encerrar a live agora?")
                .setPositiveButton("Encerrar", (dialog, which) -> {
                    stopLive();
                    Toast.makeText(this, "Live encerrada.",
                            Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Continuar", null)
                .show();
    }

    // Pausar de verdade: fecha a câmera e o microfone, ninguém vê nem
    // ouve nada, e a live continua pausada até retomar.
    private void pauseLive() {
        if (!live || paused) return;
        paused = true;
        closeCamera();
        status.setText("⏸ Live pausada — ninguém está vendo ou ouvindo você agora. Toque em Retomar Live para voltar.");
        hideMarcoPhoto();
        updateLiveControls();
        Toast.makeText(this, "Live pausada.", Toast.LENGTH_SHORT).show();
    }

    private void resumeLive() {
        if (!live || !paused) return;
        hideMarcoPhoto();
        previewForFaceTest = false;
        paused = false;
        status.setText("Retomando a live…");
        updateLiveControls();
        openCameraWhenReady();
    }

    private void openCameraWhenReady() {
        if (preview.isAvailable()) {
            openCamera();
            return;
        }
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) { openCamera(); }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) { return true; }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
        });
        status.setText("Preparando câmera da live...");
    }

    // Convidar: compartilha o convite da live por WhatsApp, mensagem ou
    // qualquer aplicativo. Quando o servidor de live ligar, o convidado
    // entra direto pelo link.
    private void inviteToLive() {
        String name = VideoStore.prefs(this).getString("profile_name", "Alguém");
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT,
                "🔴 " + name + " está ao vivo no Via Láxia! Vem assistir: vialaxia://live");
        try {
            startActivity(Intent.createChooser(intent, "Convidar para a live"));
        } catch (Exception e) {
            Toast.makeText(this, "Não encontrei aplicativo para enviar o convite.",
                    Toast.LENGTH_LONG).show();
        }
    }

    // Engrenagem: Expulsar, Bloquear e Cancelar Comentário.
    private void showLiveSettingsMenu(android.view.View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add("🚨 Denunciar gesto/objeto sexual ou partes íntimas");
        menu.getMenu().add("🚫 Expulsar da Live");
        menu.getMenu().add("⛔ Bloquear na Live");
        menu.getMenu().add(commentsCancelled
                ? "💬 Reativar comentários" : "🔇 Cancelar Comentário");
        menu.setOnMenuItemClickListener(item -> {
            String title = String.valueOf(item.getTitle());
            if (title.contains("Denunciar gesto")) reportGraveLive();
            else if (title.contains("Expulsar")) expelFromLive();
            else if (title.contains("Bloquear")) blockFromLive();
            else if (commentsCancelled) reactivateLiveComments();
            else cancelLiveComments();
            return true;
        });
        menu.show();
    }

    private void askTargetUsername(String title, UsernameResolved callback) {
        EditText input = new EditText(this);
        input.setHint("@ de quem você quer moderar");
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("Confirmar", (dialog, which) ->
                        resolveLiveUsername(input.getText().toString(), callback))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    interface UsernameResolved {
        void onResolved(String uid, String username);
        void onError(String message);
    }

    private void resolveLiveUsername(String raw, UsernameResolved callback) {
        String normalized = ProfileStore.normalizeUsername(raw);
        if (normalized.isEmpty()) {
            callback.onError("Escreva o @ da pessoa.");
            return;
        }
        String myUsername = ProfileStore.normalizeUsername(
                VideoStore.prefs(this).getString("profile_username", ""));
        if (normalized.equals(myUsername)) {
            callback.onError("Você não pode moderar a si mesmo.");
            return;
        }
        FirebaseBackend.usernameDocument(normalized).get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists() || doc.getString("uid") == null) {
                        callback.onError("Não achei esse @ no Via Láxia.");
                    } else {
                        callback.onResolved(doc.getString("uid"), normalized);
                    }
                })
                .addOnFailureListener(e -> callback.onError(
                        "Não consegui achar esse @ agora. Verifique a internet."));
    }

    // Expulsar: tira a pessoa desta live (registro local desta live;
    // com o servidor de live ligado, a expulsão vale para todos).
    private void expelFromLive() {
        askTargetUsername("Expulsar da Live", new UsernameResolved() {
            @Override public void onResolved(String uid, String username) {
                String list = VideoStore.prefs(LiveActivity.this)
                        .getString("live_expulsed_list", "");
                if (!list.contains("@" + username + ";")) {
                    VideoStore.prefs(LiveActivity.this).edit()
                            .putString("live_expulsed_list",
                                    list + "@" + username + ";").apply();
                }
                VideoStore.addNotification(LiveActivity.this,
                        "🚫 @" + username + " foi expulso da sua live.");
                Toast.makeText(LiveActivity.this,
                        "@" + username + " foi expulso da live.",
                        Toast.LENGTH_LONG).show();
            }

            @Override public void onError(String message) {
                Toast.makeText(LiveActivity.this, message,
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    // Bloquear de verdade: usa o bloqueio do Via Láxia — a pessoa
    // bloqueada não vê mais suas lives nem seus vídeos.
    private void blockFromLive() {
        askTargetUsername("Bloquear na Live", new UsernameResolved() {
            @Override public void onResolved(String uid, String username) {
                if (!AccountSync.isSignedIn()) {
                    Toast.makeText(LiveActivity.this,
                            "Entre na sua conta para bloquear alguém.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                Map<String, Object> data = new HashMap<>();
                data.put("ownerUid", AccountSync.currentUid());
                data.put("targetUid", uid);
                data.put("createdAt", FieldValue.serverTimestamp());
                FirebaseBackend.blockedCollection(AccountSync.currentUid())
                        .document(uid).set(data)
                        .addOnSuccessListener(ignored -> Toast.makeText(
                                LiveActivity.this,
                                "@" + username + " bloqueado na live. Ele não vê "
                                        + "mais suas lives nem seus vídeos.",
                                Toast.LENGTH_LONG).show())
                        .addOnFailureListener(e -> Toast.makeText(
                                LiveActivity.this,
                                "Não consegui bloquear agora. Verifique a internet.",
                                Toast.LENGTH_LONG).show());
            }

            @Override public void onError(String message) {
                Toast.makeText(LiveActivity.this, message,
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void cancelLiveComments() {
        commentsCancelled = true;
        Toast.makeText(this, "Comentários cancelados nesta live.",
                Toast.LENGTH_LONG).show();
    }

    private void reactivateLiveComments() {
        commentsCancelled = false;
        Toast.makeText(this, "Comentários liberados de novo.",
                Toast.LENGTH_LONG).show();
    }

    private void updateLiveGate(boolean fromServer) {
        // 0.47.36: live livre — sem exigência de seguidores nem de
        // denúncias, sem limite de lives por dia. Só maior de idade
        // aprovado no teste facial; live bloqueada permanentemente
        // nesta conta não faz mais live (resto da conta normal).
        if (faceTestPassed || live || faceTestRunning) hideMarcoPhoto();
        if (!live) {
            boolean blocked = ModerationStore.isLiveBlocked(this);
            toggle.setEnabled(!blocked);
            toggle.setText(blocked ? "Live bloqueada nesta conta"
                    : (faceTestPassed ? "Começar live" : "Iniciar teste para live"));
            if (blocked) {
                status.setVisibility(android.view.View.VISIBLE);
                status.setText("A live está bloqueada permanentemente nesta conta. "
                        + "O resto da sua conta continua normal.");
            }
        }
    }

    // Confere no Firebase se a live já foi bloqueada nesta conta
    // (vale mesmo trocando de aparelho).
    private void checkRemoteLiveBlock() {
        String uid = AccountSync.currentUid();
        if (uid == null || uid.isEmpty()) return;
        try {
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("liveBlocks").document(uid).get()
                    .addOnSuccessListener(doc -> {
                        if (doc != null && doc.exists()
                                && Boolean.TRUE.equals(doc.getBoolean("liveBlocked"))) {
                            ModerationStore.blockLivePermanently(this,
                                    "bloqueio de live registrado no servidor");
                            updateLiveGate(true);
                        }
                    });
        } catch (Exception ignored) {
        }
    }

    // Bloqueia só a live, permanentemente, nesta conta — local e
    // no Firebase. A conta em si não é banida por isto.
    private void blockLivePermanently(String reason) {
        stopLive();
        faceTestPassed = false;
        ModerationStore.blockLivePermanently(this, reason);
        String uid = AccountSync.currentUid();
        if (uid != null && !uid.isEmpty()) {
            try {
                Map<String, Object> data = new HashMap<>();
                data.put("uid", uid);
                data.put("liveBlocked", true);
                data.put("reason", reason);
                data.put("createdAt", FieldValue.serverTimestamp());
                com.google.firebase.firestore.FirebaseFirestore.getInstance()
                        .collection("liveBlocks").document(uid).set(data);
            } catch (Exception ignored) {
            }
        }
        status.setVisibility(android.view.View.VISIBLE);
        status.setText("Live bloqueada permanentemente nesta conta: " + reason
                + ". O resto da sua conta continua normal.");
        faceTestRunning = false;
        hideMarcoPhoto();
        updateLiveGate(false);
    }

    // Denúncia grave durante a live: encerra e bloqueia a live na
    // hora e permanentemente nesta conta. Honestidade: sem
    // servidor de IA de imagem, detecção automática em tempo real
    // não é perfeita — o que funciona é denúncia com bloqueio
    // imediato + filtro de termos.
    private void reportGraveLive() {
        ModerationStore.recordReport(this, "live", "live",
                "Gesto/objeto sexual ou partes íntimas durante a live");
        blockLivePermanently(
                "gesto/objeto sexual ou partes íntimas durante a live");
        Toast.makeText(this, "Live encerrada e bloqueada nesta conta.",
                Toast.LENGTH_LONG).show();
    }

    // Teste facial de maioridade (0.47.36): câmera frontal detecta
    // rosto de verdade + confirmação de maioridade com
    // responsabilidade. Idade pelo rosto não é exata: não banimos
    // nem bloqueamos por estimativa duvidosa. Só bloqueia a live
    // permanentemente se a menoridade for declarada/comprovada ou
    // houver tentativa clara de burlar. Inconclusivo = não libera
    // a live, sem punir inocente.
    private void startFaceTest() {
        if (ModerationStore.isLiveBlocked(this)) {
            updateLiveGate(false);
            return;
        }
        if (faceTestRunning) return;
        // Clicou em "Iniciar teste para live": a foto do meio some
        // já, antes mesmo da verificação facial começar.
        hideMarcoPhoto();
        new AlertDialog.Builder(this)
                .setTitle("Teste para live — maiores de 18 anos")
                .setMessage("A live é somente para maiores de 18 anos. "
                        + "Vamos ligar a câmera da frente para confirmar "
                        + "que há um rosto de verdade. Se for detectado "
                        + "menor de idade, a live fica bloqueada "
                        + "permanentemente nesta conta (o resto da conta "
                        + "continua normal).\n\nVocê tem 18 anos ou mais?")
                .setPositiveButton("Tenho 18 anos ou mais", (d, w) -> runFaceDetection())
                .setNegativeButton("Sou menor de 18 anos", (d, w) ->
                        blockLivePermanently("menor de idade declarado no teste para live"))
                .setNeutralButton("Cancelar", (d, w) -> showMarcoPhoto())
                .setOnCancelListener(d -> showMarcoPhoto())
                .show();
    }

    private void runFaceDetection() {
        hideMarcoPhoto();
        if (checkSelfPermission(Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA,
                    Manifest.permission.RECORD_AUDIO}, REQ_LIVE_PERMISSION);
            return;
        }
        faceTestRunning = true;
        setFaceOvalVisible(true);
        status.setVisibility(android.view.View.VISIBLE);
        status.setText("Teste facial (uns 10 segundos): olhe para a câmera da frente…");
        // Abre a câmera só para o teste; ao detectar rosto, libera
        // começar a live naquele exato momento.
        if (!preview.isAvailable()) {
            preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) { openCameraForFaceTest(); }
                @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {}
                @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) { return true; }
                @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
            });
            return;
        }
        openCameraForFaceTest();
    }

    private void openCameraForFaceTest() {
        hideMarcoPhoto();
        previewForFaceTest = true;
        live = false;
        openCamera();
        faceStep = 0;
        firstSideSign = 0;
        firstTiltSign = 0;
        faceBaseX = -1f;
        faceBaseY = -1f;
        faceStepStartedAt = System.currentTimeMillis();
        showFaceStepPrompt();
        // Dá tempo da imagem aparecer e começa a guiar a pessoa.
        preview.postDelayed(this::detectFaceStep, 1200);
    }

    // 0.47.39: teste facial guiado de uns 10 segundos, um pedido
    // por vez — olhar para a câmera, virar a cabeça para um lado,
    // para o outro, para cima e para baixo. Obedeceu = aprovado.
    private void showFaceStepPrompt() {
        String[] prompts = {
                "1 de 5 — Coloque só a cabeça dentro do arco verde, certinho no centro, e olhe para a câmera 🙂",
                "2 de 5 — Vire a cabeça para um lado ↩️",
                "3 de 5 — Agora vire para o outro lado ↪️",
                "4 de 5 — Levante a cabeça, olhe para cima ⬆️",
                "5 de 5 — Abaixe a cabeça, olhe para baixo ⬇️"
        };
        if (faceStep >= 0 && faceStep < prompts.length) {
            status.setVisibility(android.view.View.VISIBLE);
            status.setText(prompts[faceStep]);
        }
    }

    private boolean faceDetectBusy;

    // Medição (Marco 11:20): só a CABEÇA dentro do arco redondo.
    // O detector acha o rosto (centro entre os olhos + distância
    // dos olhos); daí estima a caixa da cabeça (largura ≈ 2,3× a
    // distância dos olhos, altura ≈ 3,1×, centro um pouco abaixo
    // dos olhos) e exige essa cabeça inteira dentro da elipse do
    // arco desenhado na tela, no centro e tamanho certos — o
    // corpo não entra na conta. Vale em todos os passos, junto
    // dos movimentos. Fora do arco: não aprova, não pune.
    private boolean headInsideOval(PointF mid, float eyes,
                                   int bitmapW, int bitmapH,
                                   float confidence) {
        if (confidence < 0.35f || eyes <= 0) return false;
        if (preview.getWidth() <= 0 || preview.getHeight() <= 0
                || faceOval == null || faceOval.getWidth() <= 0) {
            return false;
        }
        float scaleX = (float) preview.getWidth() / bitmapW;
        float scaleY = (float) preview.getHeight() / bitmapH;
        float headCx = mid.x * scaleX;
        float headCy = (mid.y + eyes * 0.35f) * scaleY;
        float headRx = eyes * 2.3f * scaleX / 2f;
        float headRy = eyes * 3.1f * scaleY / 2f;
        float ovalCx = faceOval.getLeft() + faceOval.getWidth() / 2f
                - preview.getLeft();
        float ovalCy = faceOval.getTop() + faceOval.getHeight() / 2f
                - preview.getTop();
        float ovalRx = faceOval.getWidth() / 2f;
        float ovalRy = faceOval.getHeight() / 2f;
        // Tamanho certo: nem longe demais (cabeça pequena no
        // arco), nem perto demais (cabeça maior que o arco). Ao
        // virar a cabeça os olhos "encolhem", então o mínimo é
        // menor nos passos de movimento.
        float widthRatio = (headRx * 2f) / faceOval.getWidth();
        float minRatio = faceStep == 0 ? 0.42f : 0.30f;
        if (widthRatio < minRatio || widthRatio > 0.98f) return false;
        if (headRx >= ovalRx || headRy >= ovalRy) return false;
        float dx = (headCx - ovalCx) / (ovalRx - headRx);
        float dy = (headCy - ovalCy) / (ovalRy - headRy);
        return dx * dx + dy * dy <= 1.0f;
    }

    private void detectFaceStep() {
        if (!faceTestRunning || faceDetectBusy) return;
        hideMarcoPhoto();
        Bitmap bitmap = null;
        try {
            int previewW = Math.max(1, preview.getWidth());
            int previewH = Math.max(1, preview.getHeight());
            int bitmapW = 320;
            int bitmapH = Math.max(2, Math.round(
                    320f * previewH / previewW));
            if (bitmapH % 2 != 0) bitmapH++;
            bitmap = preview.getBitmap(bitmapW, bitmapH);
        } catch (Exception ignored) {
        }
        if (bitmap == null) {
            evaluateFaceStep(null, 0, 0);
            return;
        }
        // Detecção fora da thread da tela (não trava a live).
        faceDetectBusy = true;
        final Bitmap captured = bitmap;
        new Thread(() -> {
            FaceDetector.Face face = null;
            try {
                Bitmap rgb = captured.copy(
                        Bitmap.Config.RGB_565, false);
                FaceDetector detector = new FaceDetector(
                        rgb.getWidth(), rgb.getHeight(), 1);
                FaceDetector.Face[] faces = new FaceDetector.Face[1];
                if (detector.findFaces(rgb, faces) > 0) {
                    face = faces[0];
                }
            } catch (Exception ignored) {
            }
            final FaceDetector.Face found = face;
            runOnUiThread(() -> {
                faceDetectBusy = false;
                if (faceTestRunning) {
                    evaluateFaceStep(found, captured.getWidth(),
                            captured.getHeight());
                }
            });
        }).start();
    }

    private void evaluateFaceStep(FaceDetector.Face face,
                                  int bitmapW, int bitmapH) {
        long inStep = System.currentTimeMillis() - faceStepStartedAt;
        boolean done = false;
        if (face != null) {
            PointF mid = new PointF();
            face.getMidPoint(mid);
            float poseY = face.pose(FaceDetector.Face.EULER_Y);
            float poseX = face.pose(FaceDetector.Face.EULER_X);
            float eyes = face.eyesDistance();
            boolean insideOval = headInsideOval(mid, eyes, bitmapW,
                    bitmapH, face.confidence());
            if (!insideOval) {
                status.setText("Coloque só a cabeça dentro do arco "
                        + "verde, certinha no centro, nem muito "
                        + "perto nem muito longe 🙂");
                if (inStep < 8000) {
                    preview.postDelayed(this::detectFaceStep, 300);
                } else {
                    faceTestRunning = false;
                    previewForFaceTest = false;
                    setFaceOvalVisible(false);
                    closeCamera();
                    status.setText("A cabeça não ficou dentro do "
                            + "arco no teste. A live não foi "
                            + "liberada desta vez, sem nenhuma "
                            + "punição. Tente de novo com boa luz, "
                            + "só a cabeça dentro do arco verde.");
                    showMarcoPhoto();
                    updateLiveGate(false);
                }
                return;
            }
            if (faceStep == 0) {
                if (faceBaseX < 0) {
                    faceBaseX = mid.x;
                    faceBaseY = mid.y;
                }
                done = inStep >= 1500;
            } else if (faceStep == 1 || faceStep == 2) {
                int sign = 0;
                if (Math.abs(poseY) >= 18f) sign = poseY > 0 ? 1 : -1;
                else if (faceBaseX >= 0
                        && Math.abs(mid.x - faceBaseX) >= 30f) {
                    sign = mid.x > faceBaseX ? 1 : -1;
                }
                if (sign != 0 && inStep >= 700) {
                    if (faceStep == 1) {
                        firstSideSign = sign;
                        done = true;
                    } else {
                        done = firstSideSign == 0
                                || sign == -firstSideSign;
                    }
                }
            } else {
                int sign = 0;
                if (Math.abs(poseX) >= 15f) sign = poseX > 0 ? 1 : -1;
                else if (faceBaseY >= 0
                        && Math.abs(mid.y - faceBaseY) >= 30f) {
                    sign = mid.y > faceBaseY ? 1 : -1;
                }
                if (sign != 0 && inStep >= 700) {
                    if (faceStep == 3) {
                        firstTiltSign = sign;
                        done = true;
                    } else {
                        done = firstTiltSign == 0
                                || sign == -firstTiltSign;
                    }
                }
            }
        }
        if (done) {
            faceStep++;
            if (faceStep >= 5) {
                faceTestRunning = false;
                previewForFaceTest = false;
                setFaceOvalVisible(false);
                faceTestPassed = true;
                closeCamera();
                hideMarcoPhoto();
                status.setText("Teste aprovado ✅ Você pode iniciar a live agora.");
                updateLiveGate(false);
                Toast.makeText(this,
                        "Teste aprovado! Toque em Começar live.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            faceStepStartedAt = System.currentTimeMillis();
            showFaceStepPrompt();
            preview.postDelayed(this::detectFaceStep, 350);
            return;
        }
        // Inconclusivo: não libera, não bloqueia, não pune.
        if (inStep < 6000) {
            preview.postDelayed(this::detectFaceStep, 300);
            return;
        }
        faceTestRunning = false;
        previewForFaceTest = false;
        setFaceOvalVisible(false);
        closeCamera();
        status.setText("Não consegui confirmar o movimento da cabeça no teste. "
                + "A live não foi liberada desta vez, sem nenhuma punição. "
                + "Tente de novo com boa luz, seguindo os pedidos na tela.");
        showMarcoPhoto();
        updateLiveGate(false);
    }

    private void startLive() {
        hideMarcoPhoto();
        if (ModerationStore.isSuspended(this)) {
            status.setText(ModerationStore.suspensionMessage(this));
            Toast.makeText(this, ModerationStore.suspensionMessage(this), Toast.LENGTH_LONG).show();
            return;
        }
        if (ModerationStore.isBannedLocally(this)) {
            status.setText("Conta bloqueada por moderação: live não liberada.");
            Toast.makeText(this, "Conta bloqueada por moderação.", Toast.LENGTH_LONG).show();
            return;
        }
        if (ModerationStore.isLiveBlocked(this)) {
            updateLiveGate(false);
            Toast.makeText(this, "Live bloqueada permanentemente nesta conta. "
                    + "O resto da sua conta continua normal.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (!faceTestPassed) {
            startFaceTest();
            return;
        }
        // Filtro de termos proibidos no nome/título da live.
        String liveName = VideoStore.prefs(this).getString("profile_name", "");
        if (ModerationStore.containsProhibitedText(liveName)) {
            Toast.makeText(this, "Nome/título da live com termo proibido: "
                    + "live não liberada.", Toast.LENGTH_LONG).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, REQ_LIVE_PERMISSION);
            return;
        }
        previewForFaceTest = false;
        if (!preview.isAvailable()) {
            preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) { openCamera(); }
                @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {}
                @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) { return true; }
                @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
            });
            status.setText("Preparando câmera da live...");
            return;
        }
        openCamera();
    }

    private void openCamera() {
        // Uma thread de câmera por vez: fecha a anterior antes.
        closeCamera();
        try {
            thread = new HandlerThread("mv-live");
            thread.start();
            handler = new Handler(thread.getLooper());
            CameraManager manager = (CameraManager) getSystemService(CAMERA_SERVICE);
            String cameraId = chooseCamera(manager);
            if (cameraId == null) {
                Toast.makeText(this, "Não encontrei câmera neste celular.", Toast.LENGTH_LONG).show();
                return;
            }
            manager.openCamera(cameraId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice device) {
                    camera = device;
                    startPreview();
                }

                @Override
                public void onDisconnected(CameraDevice device) {
                    device.close();
                    camera = null;
                }

                @Override
                public void onError(CameraDevice device, int error) {
                    device.close();
                    camera = null;
                    runOnUiThread(() -> Toast.makeText(LiveActivity.this,
                            "Não consegui abrir a câmera da live.", Toast.LENGTH_LONG).show());
                }
            }, handler);
        } catch (Exception e) {
            Toast.makeText(this, "Não consegui abrir a câmera da live.", Toast.LENGTH_LONG).show();
        }
    }

    private String chooseCamera(CameraManager manager) throws CameraAccessException {
        String fallback = null;
        for (String id : manager.getCameraIdList()) {
            if (fallback == null) fallback = id;
            Integer facing = manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) return id;
        }
        return fallback;
    }

    private void startPreview() {
        try {
            SurfaceTexture texture = preview.getSurfaceTexture();
            if (texture == null || camera == null) return;
            texture.setDefaultBufferSize(1280, 720);
            Surface surface = new Surface(texture);
            CaptureRequest.Builder builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            builder.addTarget(surface);
            camera.createCaptureSession(Collections.singletonList(surface),
                    new CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(CameraCaptureSession captureSession) {
                            session = captureSession;
                            try {
                                builder.set(CaptureRequest.CONTROL_AF_MODE,
                                        CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO);
                                session.setRepeatingRequest(builder.build(), null, handler);
                                runOnUiThread(() -> {
                                    hideMarcoPhoto();
                                    if (previewForFaceTest) {
                                        // Preview do teste: NÃO está
                                        // ao vivo, botão não vira
                                        // "encerrar".
                                        live = false;
                                        toggle.setText(
                                                "Testando…");
                                        updateLiveControls();
                                        return;
                                    }
                                    live = true;
                                    paused = false;
                                    toggle.setText("Encerrar live");
                                    updateLiveControls();
                                    status.setText("Você está em live local de teste. Mantenha a roupa: expor o corpo de forma inadequada encerra a live e gera advertência. Servidor ainda não ligado.");
                                    setViewerCount(0);
                                    VideoStore.addNotification(LiveActivity.this, "Você fez uma live local de teste no Via Láxia.");
                                });
                            } catch (Exception e) {
                                runOnUiThread(() -> Toast.makeText(LiveActivity.this,
                                        "Não consegui mostrar a câmera da live.", Toast.LENGTH_LONG).show());
                            }
                        }

                        @Override
                        public void onConfigureFailed(CameraCaptureSession captureSession) {
                            runOnUiThread(() -> Toast.makeText(LiveActivity.this,
                                    "Não consegui preparar a live.", Toast.LENGTH_LONG).show());
                        }
                    }, handler);
        } catch (Exception e) {
            Toast.makeText(this, "Não consegui mostrar a câmera da live.", Toast.LENGTH_LONG).show();
        }
    }

    private void stopLive() {
        live = false;
        paused = false;
        commentsCancelled = false;
        toggle.setText(faceTestPassed ? "Começar live" : "Iniciar teste para live");
        updateLiveControls();
        status.setText("Live encerrada. Quando ligar o servidor, outras pessoas poderão assistir.");
        setViewerCount(0);
        closeCamera();
        showMarcoPhoto();
    }

    private void closeCamera() {
        try {
            if (session != null) session.close();
        } catch (Exception ignored) {
        }
        session = null;
        try {
            if (camera != null) camera.close();
        } catch (Exception ignored) {
        }
        camera = null;
        if (thread != null) thread.quitSafely();
        thread = null;
        handler = null;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LIVE_PERMISSION
                && grantResults.length >= 2
                && grantResults[0] == PackageManager.PERMISSION_GRANTED
                && grantResults[1] == PackageManager.PERMISSION_GRANTED) {
            if (faceTestPassed) startLive();
            else runFaceDetection();
        } else if (requestCode == REQ_LIVE_PERMISSION) {
            faceTestRunning = false;
            showMarcoPhoto();
            Toast.makeText(this, "Para fazer live, libere câmera e microfone. Sem liberar, você ainda pode assistir e publicar da galeria.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (live && !paused) stopLive();
        else {
            if (faceTestRunning) {
                faceTestRunning = false;
                showMarcoPhoto();
            }
            closeCamera();
        }
    }
}
