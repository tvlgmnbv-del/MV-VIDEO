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
import com.google.firebase.firestore.ListenerRegistration;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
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
    // 0.47.56 (Marco, 2026-12-17): verificação da live SEM virar
    // para os lados. Só a cabeça dentro do círculo, olhando para a
    // câmera: o app tira automaticamente 2 ou 3 fotos sequenciais
    // do rosto e manda pelo Firebase para o Marco conferir no
    // Apoio (só admin vê, nada público). A pessoa pode começar e
    // continuar a live pendente de avaliação (cantar, violão...);
    // se o Marco concluir que é menor, o comando dele no Apoio
    // bloqueia/cancela a live desta conta e impede novas. Maior
    // aprovado fica aprovado. Dúvida/sem decisão = continua
    // pendente, sem punição. Idade NÃO é automática: quem decide
    // é o Marco olhando as fotos.
    private static final int PHOTOS_MIN = 2;
    private static final int PHOTOS_TARGET = 3;
    private static final long PHOTO_INTERVAL_MS = 700L;
    private static final long FACE_TEST_TIMEOUT_MS = 25_000L;
    // Prazo curto da foto: 24 horas (esquema único com o Apoio
    // 3.9.0). Sem decisão nesse prazo, as fotos são apagadas e
    // a próxima live pede fotos novas, sem punição.
    private static final long VERIFICATION_TTL_MS =
            24L * 60L * 60L * 1000L;
    private static final int MAX_PHOTO_BASE64_CHARS = 110_000;
    // "none" | "pending" | "approved" | "blocked"
    private String verificationState = "none";
    private long verificationExpiresAtMillis;
    private long verificationSubmittedAtMillis;
    private final List<String> verificationPhotos =
            Collections.synchronizedList(new ArrayList<>());
    private int photoCapturesInFlight;
    private long faceTestStartedAt;
    private long lastPhotoAt;
    private boolean verificationUploadResolved;
    private ListenerRegistration liveBlockListener;
    private ListenerRegistration liveApprovalListener;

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
        if (warning != null) {
            warning.setText("⚠️ AVISO: Live somente para maiores de "
                    + "18 anos. Na verificação, coloque só a cabeça "
                    + "dentro do círculo, olhando para a câmera — "
                    + "não precisa virar para os lados. Serão "
                    + "tiradas automaticamente 2 ou 3 fotos do seu "
                    + "rosto e enviadas pelo Firebase para o Marco "
                    + "conferir no Apoio (só ele vê, não é público). "
                    + "Você pode fazer sua live enquanto ele avalia; "
                    + "se ele concluir que é menor de idade, a live "
                    + "é bloqueada/cancelada nesta conta (o resto da "
                    + "conta continua normal). Gesto ou objeto "
                    + "sexual ou mostrar partes íntimas durante a "
                    + "live também bloqueia a live permanentemente "
                    + "nesta conta. As fotos são apagadas após a "
                    + "decisão ou no fim do prazo de validade.");
        }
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
        loadCachedVerificationState();
        updateLiveGate(false);
        attachLiveListeners();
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
    // Marco: é SÓ A CABEÇA dentro do círculo certinho — não o
    // corpo inteiro e SEM virar para os lados. Cabeça no centro e
    // tamanho certos dispara as fotos automáticas da verificação.
    // Fora do círculo não tira foto e não pune: inconclusivo, sem
    // bloqueio.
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
        if (ModerationStore.isLiveBlocked(this)) {
            applyRemoteLiveBlock("live bloqueada nesta conta");
            return;
        }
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

    private void loadCachedVerificationState() {
        verificationState = VideoStore.prefs(this)
                .getString("live_verification_status", "none");
        verificationExpiresAtMillis = VideoStore.prefs(this)
                .getLong("live_verification_expires_at", 0L);
        verificationSubmittedAtMillis = VideoStore.prefs(this)
                .getLong("live_verification_submitted_at", 0L);
        if ("approved".equals(verificationState)) {
            faceTestPassed = true;
        } else if ("pending".equals(verificationState)
                && verificationExpiresAtMillis
                        > System.currentTimeMillis()) {
            // Fotos já enviadas e dentro do prazo: pode fazer live
            // pendente sem tirar foto de novo a cada live.
            faceTestPassed = true;
        }
        if (ModerationStore.isLiveBlocked(this)) {
            verificationState = "blocked";
            faceTestPassed = false;
        }
    }

    private void saveCachedVerificationState() {
        VideoStore.prefs(this).edit()
                .putString("live_verification_status",
                        verificationState)
                .putLong("live_verification_expires_at",
                        verificationExpiresAtMillis)
                .putLong("live_verification_submitted_at",
                        verificationSubmittedAtMillis)
                .apply();
    }

    private void updateLiveGate(boolean fromServer) {
        // 0.47.36: live livre — sem exigência de seguidores nem de
        // denúncias, sem limite de lives por dia. 0.47.56: maior
        // aprovado OU verificação pendente (fotos com o Marco)
        // pode começar/continuar a live; bloqueado nesta conta
        // não faz mais live (resto da conta normal).
        if (faceTestPassed || live || faceTestRunning) hideMarcoPhoto();
        if (!live) {
            boolean blocked = ModerationStore.isLiveBlocked(this);
            toggle.setEnabled(!blocked);
            toggle.setText(blocked ? "Live bloqueada nesta conta"
                    : (faceTestPassed ? "Começar live"
                            : "Iniciar teste para live"));
            if (blocked) {
                status.setVisibility(android.view.View.VISIBLE);
                status.setText("A live está bloqueada permanentemente nesta conta. "
                        + "O resto da sua conta continua normal.");
            }
        }
    }

    // Ouvintes do Firebase enquanto esta tela existe: o comando do
    // Marco no Apoio (menor de idade) chega aqui e encerra a live
    // na hora; aprovação mantém a live e libera as próximas sem
    // foto nova. Sem decisão, continua pendente.
    private void attachLiveListeners() {
        if (AccountSync.currentUid().isEmpty()) {
            AccountSync.ensureAnonymousIdentity(
                    new AccountSync.Callback() {
                        @Override public void onSuccess(String m) {
                            attachLiveListeners();
                        }
                        @Override public void onError(String m) { }
                    });
            return;
        }
        String uid = AccountSync.currentUid();
        try {
            com.google.firebase.firestore.FirebaseFirestore db =
                    com.google.firebase.firestore.FirebaseFirestore
                            .getInstance();
            if (liveBlockListener == null) {
                liveBlockListener = db.collection("liveBlocks")
                        .document(uid)
                        .addSnapshotListener((doc, error) -> {
                            if (doc != null && doc.exists()
                                    && Boolean.TRUE.equals(
                                            doc.getBoolean(
                                                    "liveBlocked"))) {
                                String reason = doc.getString("reason");
                                applyRemoteLiveBlock(reason == null
                                        ? "bloqueio de live registrado "
                                                + "pela verificação"
                                        : reason);
                            }
                        });
            }
            // A foto é só do admin: este app NÃO lê
            // liveVerifications/{uid}. A decisão do Marco chega
            // por liveApprovals/{uid} (aprovado/dúvida, sem foto)
            // e liveBlocks/{uid} (bloqueio), documentos por uid
            // que o dono pode ler.
            if (liveApprovalListener == null) {
                liveApprovalListener = db
                        .collection("liveApprovals")
                        .document(uid)
                        .addSnapshotListener((doc, error) -> {
                            if (doc == null || !doc.exists()) return;
                            applyApprovalDocument(doc);
                        });
            }
        } catch (Exception ignored) {
        }
    }

    // Decisão do Marco sem foto: liveApprovals/{uid}.
    // liveApproved=true/status=approved: maior aprovado, fica
    // aprovado. status=doubt com decidedAtMillis DEPOIS do envio
    // local: dúvida — não aprova, não bloqueia, não encerra a
    // live atual, mas a próxima pede fotos novas. Espelho de
    // dúvida antigo (antes de um reenvio) é ignorado.
    private void applyApprovalDocument(
            com.google.firebase.firestore.DocumentSnapshot doc) {
        if (ModerationStore.isLiveBlocked(this)) return;
        if (Boolean.TRUE.equals(doc.getBoolean("liveApproved"))) {
            verificationState = "approved";
            faceTestPassed = true;
            saveCachedVerificationState();
            if (live) {
                status.setText("Verificação aprovada ✅ "
                        + "Sua live continua normalmente.");
            } else if (!faceTestRunning) {
                status.setVisibility(android.view.View.VISIBLE);
                status.setText("Verificação aprovada ✅ "
                        + "Você pode iniciar a live agora.");
                updateLiveGate(true);
            }
            return;
        }
        if (!"doubt".equals(doc.getString("status"))) return;
        Long decided = doc.getLong("decidedAtMillis");
        if (decided == null
                || decided <= verificationSubmittedAtMillis) return;
        if (!"pending".equals(verificationState)
                && !"none".equals(verificationState)) return;
        verificationState = "none";
        verificationExpiresAtMillis = 0L;
        faceTestPassed = false;
        saveCachedVerificationState();
        if (live) {
            status.setVisibility(android.view.View.VISIBLE);
            status.setText("O Marco ficou em dúvida na "
                    + "verificação. Esta live continua, mas a "
                    + "próxima vai pedir as fotos de novo.");
        } else if (!faceTestRunning) {
            updateLiveGate(true);
        }
    }

    // Bloqueio vindo do Apoio/Firebase: encerra a live agora (se
    // estiver ao vivo ou pausada), impede novas lives nesta conta
    // e mantém o resto da conta normal.
    private void applyRemoteLiveBlock(String reason) {
        boolean wasLive = live || paused;
        verificationState = "blocked";
        faceTestPassed = false;
        faceTestRunning = false;
        saveCachedVerificationState();
        ModerationStore.blockLivePermanently(this, reason);
        if (wasLive) stopLive();
        else closeCamera();
        setFaceOvalVisible(false);
        status.setVisibility(android.view.View.VISIBLE);
        status.setText("Live bloqueada nesta conta: " + reason
                + ". O resto da sua conta continua normal.");
        hideMarcoPhoto();
        updateLiveGate(true);
        if (wasLive) {
            Toast.makeText(this,
                    "Live encerrada e bloqueada nesta conta.",
                    Toast.LENGTH_LONG).show();
        }
    }

    // Bloqueia só a live, permanentemente, nesta conta — local e
    // no Firebase. A conta em si não é banida por isto.
    private void blockLivePermanently(String reason) {
        stopLive();
        faceTestPassed = false;
        verificationState = "blocked";
        saveCachedVerificationState();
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

    // Verificação para live (0.47.56, Marco): câmera frontal, só
    // a cabeça dentro do círculo olhando para a câmera — NÃO vira
    // para os lados. Com a cabeça certinha no círculo, 2 ou 3
    // fotos sequenciais são tiradas automaticamente e enviadas
    // pelo Firebase para o Marco conferir no Apoio (documento
    // liveVerifications/{uid}, foto só do admin; decisão volta
    // por liveApprovals/liveBlocks, sem foto).
    // A pessoa pode começar/continuar a live pendente enquanto o
    // Marco avalia; maior aprovado fica aprovado, menor decidido
    // por ele bloqueia só a live desta conta (ouvinte acima
    // encerra na hora). Dúvida/sem decisão não pune: continua
    // pendente. Inconclusivo (cabeça fora do círculo, pouca luz)
    // não libera desta vez e não bloqueia ninguém. Idade não é
    // calculada pelo app: quem decide é o Marco olhando as fotos.
    private void startFaceTest() {
        if (ModerationStore.isLiveBlocked(this)) {
            updateLiveGate(false);
            return;
        }
        if (faceTestRunning) return;
        hideMarcoPhoto();
        new AlertDialog.Builder(this)
                .setTitle("Verificação para live — maiores de 18 anos")
                .setMessage("A live é somente para maiores de 18 anos.\n\n"
                        + "Coloque só a cabeça dentro do círculo, "
                        + "olhando para a câmera da frente. Não "
                        + "precisa virar para os lados.\n\n"
                        + "Quando a cabeça estiver certinha no "
                        + "círculo, serão tiradas automaticamente 2 "
                        + "ou 3 fotos do seu rosto e enviadas pelo "
                        + "Firebase para o Marco conferir no Apoio. "
                        + "Só ele vê essas fotos; não são públicas.\n\n"
                        + "Você pode começar e continuar sua live "
                        + "enquanto ele avalia. Se ele concluir que "
                        + "é menor de idade, a live é "
                        + "bloqueada/cancelada nesta conta e novas "
                        + "lives ficam impedidas (o resto da conta "
                        + "continua normal). As fotos são apagadas "
                        + "após a decisão ou em 24 horas."
                        + "\n\nVocê tem 18 anos ou mais?")
                .setPositiveButton("Tenho 18 anos ou mais",
                        (d, w) -> ensureIdentityThenFaceTest())
                .setNegativeButton("Sou menor de 18 anos", (d, w) ->
                        blockLivePermanently("menor de idade declarado na verificação para live"))
                .setNeutralButton("Cancelar", (d, w) -> showMarcoPhoto())
                .setOnCancelListener(d -> showMarcoPhoto())
                .show();
    }

    private void ensureIdentityThenFaceTest() {
        if (!AccountSync.currentUid().isEmpty()) {
            attachLiveListeners();
            runFaceDetection();
            return;
        }
        AccountSync.ensureAnonymousIdentity(new AccountSync.Callback() {
            @Override public void onSuccess(String message) {
                attachLiveListeners();
                runFaceDetection();
            }
            @Override public void onError(String message) {
                status.setVisibility(android.view.View.VISIBLE);
                status.setText("Não consegui preparar sua conta para "
                        + "enviar as fotos da verificação. Verifique "
                        + "a internet e tente de novo. Sem enviar as "
                        + "fotos, a live não é liberada desta vez, "
                        + "sem nenhuma punição.");
                showMarcoPhoto();
                updateLiveGate(false);
            }
        });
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
        verificationPhotos.clear();
        photoCapturesInFlight = 0;
        lastPhotoAt = 0L;
        setFaceOvalVisible(true);
        status.setVisibility(android.view.View.VISIBLE);
        status.setText("Coloque só a cabeça dentro do círculo verde, "
                + "olhando para a câmera 🙂 Não precisa virar para "
                + "os lados. Com a cabeça certinha, 2 ou 3 fotos "
                + "serão tiradas automaticamente para o Marco "
                + "conferir no Apoio.");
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
        faceTestStartedAt = System.currentTimeMillis();
        // Dá tempo da imagem aparecer e começa a conferir a cabeça
        // dentro do círculo.
        preview.postDelayed(this::detectFaceStep, 1200);
    }

    private boolean faceDetectBusy;

    // Medição: só a CABEÇA dentro do círculo. O detector acha o
    // rosto (centro entre os olhos + distância dos olhos); daí
    // estima a caixa da cabeça (largura ≈ 2,3× a distância dos
    // olhos, altura ≈ 3,1×, centro um pouco abaixo dos olhos) e
    // exige essa cabeça inteira dentro da elipse do círculo
    // desenhado na tela, no centro e tamanho certos — o corpo não
    // entra na conta e não há movimento nenhum para obedecer.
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
        // círculo), nem perto demais (cabeça maior que o círculo).
        float widthRatio = (headRx * 2f) / faceOval.getWidth();
        if (widthRatio < 0.42f || widthRatio > 0.98f) return false;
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
        if (!faceTestRunning) return;
        long elapsed = System.currentTimeMillis() - faceTestStartedAt;
        int photosReady = verificationPhotos.size();
        boolean enoughPhotos = photosReady >= PHOTOS_TARGET
                || (elapsed >= FACE_TEST_TIMEOUT_MS
                        && photosReady >= PHOTOS_MIN);
        if (enoughPhotos && photoCapturesInFlight == 0) {
            finishVerificationPhotos();
            return;
        }
        if (elapsed >= FACE_TEST_TIMEOUT_MS
                && photoCapturesInFlight == 0) {
            // Inconclusivo: não libera, não bloqueia, não pune.
            faceTestRunning = false;
            previewForFaceTest = false;
            verificationPhotos.clear();
            setFaceOvalVisible(false);
            closeCamera();
            status.setText("Não consegui tirar as fotos com a "
                    + "cabeça dentro do círculo desta vez. A live "
                    + "não foi liberada, sem nenhuma punição. Tente "
                    + "de novo com boa luz, só a cabeça dentro do "
                    + "círculo verde, olhando para a câmera.");
            showMarcoPhoto();
            updateLiveGate(false);
            return;
        }
        boolean insideOval = false;
        if (face != null) {
            PointF mid = new PointF();
            face.getMidPoint(mid);
            insideOval = headInsideOval(mid, face.eyesDistance(),
                    bitmapW, bitmapH, face.confidence());
        }
        if (!insideOval) {
            status.setText("Coloque só a cabeça dentro do círculo "
                    + "verde, certinha no centro, olhando para a "
                    + "câmera, nem muito perto nem muito longe 🙂");
        } else if (photosReady + photoCapturesInFlight
                        < PHOTOS_TARGET
                && System.currentTimeMillis() - lastPhotoAt
                        >= PHOTO_INTERVAL_MS) {
            captureVerificationPhoto();
        } else {
            status.setText("Cabeça certinha no círculo ✅ "
                    + "Tirando as fotos automaticamente… "
                    + "continue olhando para a câmera.");
        }
        preview.postDelayed(this::detectFaceStep, 300);
    }

    // Foto automática: recorta só a região do círculo (cabeça),
    // reduz e comprime fora da thread da tela. Nada de foto do
    // corpo/ambiente inteiro indo para o Firebase.
    private void captureVerificationPhoto() {
        Bitmap shot = null;
        try {
            int previewW = Math.max(1, preview.getWidth());
            int previewH = Math.max(1, preview.getHeight());
            int shotW = 540;
            int shotH = Math.max(2, Math.round(
                    540f * previewH / previewW));
            shot = preview.getBitmap(shotW, shotH);
        } catch (Exception ignored) {
        }
        if (shot == null) return;
        lastPhotoAt = System.currentTimeMillis();
        photoCapturesInFlight++;
        final Bitmap captured = shot;
        final int number = verificationPhotos.size()
                + photoCapturesInFlight;
        status.setText("Foto " + Math.min(number, PHOTOS_TARGET)
                + " de " + PHOTOS_TARGET + " tirada "
                + "automaticamente 📸 Continue com a cabeça no "
                + "círculo, olhando para a câmera.");
        new Thread(() -> {
            String encoded = encodeVerificationPhoto(captured);
            runOnUiThread(() -> {
                photoCapturesInFlight--;
                if (!faceTestRunning) return;
                if (encoded != null && !encoded.isEmpty()
                        && verificationPhotos.size()
                                < PHOTOS_TARGET) {
                    verificationPhotos.add(encoded);
                }
                // O laço de detecção já está agendado e conclui
                // quando tiver fotos suficientes.
            });
        }).start();
    }

    private String encodeVerificationPhoto(Bitmap shot) {
        try {
            float scaleX = (float) shot.getWidth()
                    / Math.max(1, preview.getWidth());
            float scaleY = (float) shot.getHeight()
                    / Math.max(1, preview.getHeight());
            int left = Math.round((faceOval.getLeft()
                    - preview.getLeft()) * scaleX);
            int top = Math.round((faceOval.getTop()
                    - preview.getTop()) * scaleY);
            int width = Math.round(faceOval.getWidth() * scaleX);
            int height = Math.round(faceOval.getHeight() * scaleY);
            left = Math.max(0, Math.min(left, shot.getWidth() - 2));
            top = Math.max(0, Math.min(top, shot.getHeight() - 2));
            width = Math.max(2,
                    Math.min(width, shot.getWidth() - left));
            height = Math.max(2,
                    Math.min(height, shot.getHeight() - top));
            Bitmap crop = Bitmap.createBitmap(
                    shot, left, top, width, height);
            // Rosto legível para o Marco decidir, arquivo pequeno
            // para o Firestore: no máximo 360 px de largura.
            if (crop.getWidth() > 360) {
                int scaledH = Math.max(2, Math.round(
                        360f * crop.getHeight() / crop.getWidth()));
                crop = Bitmap.createScaledBitmap(
                        crop, 360, scaledH, true);
            }
            int[] qualities = {72, 58, 45};
            for (int quality : qualities) {
                ByteArrayOutputStream out =
                        new ByteArrayOutputStream();
                crop.compress(Bitmap.CompressFormat.JPEG, quality,
                        out);
                String encoded = android.util.Base64.encodeToString(
                        out.toByteArray(),
                        android.util.Base64.NO_WRAP);
                if (encoded.length()
                        <= MAX_PHOTO_BASE64_CHARS) {
                    return encoded;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    // Fotos prontas: envia para o Firebase e libera a live
    // PENDENTE de avaliação. Se o envio for recusado (ex.: regra
    // ainda não publicada), não libera e avisa sem punir. Sem
    // internet, o Firestore guarda na fila do aparelho e envia
    // quando a conexão voltar; a live pendente não fica presa
    // esperando a rede.
    private void finishVerificationPhotos() {
        faceTestRunning = false;
        previewForFaceTest = false;
        setFaceOvalVisible(false);
        closeCamera();
        hideMarcoPhoto();
        final List<String> photos =
                new ArrayList<>(verificationPhotos);
        verificationPhotos.clear();
        if (photos.size() < PHOTOS_MIN) {
            status.setText("Não consegui tirar fotos suficientes "
                    + "desta vez. A live não foi liberada, sem "
                    + "nenhuma punição. Tente de novo com boa luz.");
            showMarcoPhoto();
            updateLiveGate(false);
            return;
        }
        String uid = AccountSync.currentUid();
        if (uid.isEmpty()) {
            status.setText("Não consegui preparar sua conta para "
                    + "enviar as fotos. Verifique a internet e "
                    + "tente de novo, sem nenhuma punição.");
            showMarcoPhoto();
            updateLiveGate(false);
            return;
        }
        long now = System.currentTimeMillis();
        verificationSubmittedAtMillis = now;
        verificationExpiresAtMillis = now + VERIFICATION_TTL_MS;
        // Esquema único com o Apoio 3.9.0 (ver
        // firestore-live-verification.md): liveVerifications/{uid},
        // pending, photo1Base64..3, capturedAt/expiresAt como
        // timestamp, validade de 24h, nome/@/nº/e-mail para o
        // Marco identificar. Reenvio (set) só é aceito pelas
        // regras depois de dúvida/expiração; aprovado/bloqueado
        // não é sobrescrito.
        Map<String, Object> data = new HashMap<>();
        data.put("uid", uid);
        data.put("userName", VideoStore.prefs(this)
                .getString("profile_name", ""));
        data.put("username", VideoStore.prefs(this)
                .getString("profile_username", ""));
        data.put("userEmail", VideoStore.prefs(this)
                .getString("profile_email", ""));
        data.put("memberNumber", VideoStore.prefs(this)
                .getLong("profile_member_number", 0L));
        data.put("status", "pending");
        data.put("photoCount", photos.size());
        data.put("photo1Base64", photos.get(0));
        data.put("photo2Base64", photos.get(1));
        if (photos.size() > 2) {
            data.put("photo3Base64", photos.get(2));
        }
        data.put("capturedAt", new java.util.Date(now));
        data.put("createdAt", FieldValue.serverTimestamp());
        data.put("expiresAt",
                new java.util.Date(verificationExpiresAtMillis));
        data.put("source", "live_circle_auto");
        data.put("appVersion", "0.47.56");
        status.setVisibility(android.view.View.VISIBLE);
        status.setText("Enviando suas fotos para o Marco conferir "
                + "no Apoio…");
        toggle.setEnabled(false);
        verificationUploadResolved = false;
        // Sem resposta em 8 s (internet lenta/sem internet): a
        // fila do Firestore envia depois; libera pendente mesmo
        // assim, avisando com honestidade.
        preview.postDelayed(() -> {
            if (!verificationUploadResolved) {
                verificationUploadResolved = true;
                passPendingVerification(true);
            }
        }, 8000);
        try {
            com.google.firebase.firestore.FirebaseFirestore
                    .getInstance()
                    .collection("liveVerifications")
                    .document(uid).set(data)
                    .addOnSuccessListener(ignored -> {
                        if (verificationUploadResolved) return;
                        verificationUploadResolved = true;
                        passPendingVerification(false);
                    })
                    .addOnFailureListener(error -> {
                        if (verificationUploadResolved) {
                            // Recusa tardia (depois do prazo de
                            // espera): as fotos não chegaram ao
                            // Marco. Não derruba a live atual por
                            // erro nosso, mas a próxima pede a
                            // verificação de novo.
                            if ("pending".equals(
                                    verificationState)) {
                                verificationState = "none";
                                faceTestPassed = false;
                                saveCachedVerificationState();
                                status.setVisibility(
                                        android.view.View.VISIBLE);
                                status.setText(live
                                        ? "Não consegui enviar as "
                                                + "fotos da verificação. "
                                                + "Esta live continua, "
                                                + "mas a próxima vai "
                                                + "pedir a verificação "
                                                + "de novo."
                                        : "Não consegui enviar as "
                                                + "fotos da verificação. "
                                                + "Tente de novo antes "
                                                + "da próxima live, sem "
                                                + "nenhuma punição.");
                                if (!live) updateLiveGate(false);
                            }
                            return;
                        }
                        verificationUploadResolved = true;
                        toggle.setEnabled(true);
                        status.setText("Não consegui enviar as fotos "
                                + "da verificação agora. A live não "
                                + "foi liberada desta vez, sem "
                                + "nenhuma punição. Verifique a "
                                + "internet e tente de novo.");
                        showMarcoPhoto();
                        updateLiveGate(false);
                    });
        } catch (Exception e) {
            verificationUploadResolved = true;
            toggle.setEnabled(true);
            status.setText("Não consegui enviar as fotos da "
                    + "verificação agora. Tente de novo, sem "
                    + "nenhuma punição.");
            showMarcoPhoto();
            updateLiveGate(false);
        }
    }

    private void passPendingVerification(boolean queuedOffline) {
        verificationState = "pending";
        faceTestPassed = true;
        saveCachedVerificationState();
        toggle.setEnabled(true);
        hideMarcoPhoto();
        status.setVisibility(android.view.View.VISIBLE);
        status.setText(queuedOffline
                ? "Fotos tiradas 📸 O envio está aguardando a "
                        + "internet voltar e vai sozinho para o "
                        + "Marco conferir no Apoio. Você já pode "
                        + "começar sua live enquanto ele avalia."
                : "Fotos enviadas 📸 O Marco vai conferir no Apoio. "
                        + "Você já pode começar e continuar sua "
                        + "live enquanto ele avalia — pode cantar, "
                        + "tocar violão, tudo normal.");
        updateLiveGate(false);
        Toast.makeText(this,
                "Verificação pendente: toque em Começar live.",
                Toast.LENGTH_LONG).show();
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
        // Pendente vencido (24 horas sem decisão): fotos novas na
        // próxima live, sem punição.
        if ("pending".equals(verificationState)
                && verificationExpiresAtMillis > 0
                && verificationExpiresAtMillis
                        <= System.currentTimeMillis()) {
            faceTestPassed = false;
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
                                    status.setText("pending".equals(verificationState)
                                            ? "Você está em live com verificação pendente: o Marco está conferindo suas fotos no Apoio e você pode continuar normalmente (cantar, tocar violão...). Mantenha a roupa: expor o corpo de forma inadequada encerra a live e gera advertência. Servidor de transmissão ainda não ligado."
                                            : "Você está em live local de teste. Mantenha a roupa: expor o corpo de forma inadequada encerra a live e gera advertência. Servidor ainda não ligado.");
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
    protected void onDestroy() {
        if (liveBlockListener != null) liveBlockListener.remove();
        if (liveApprovalListener != null) {
            liveApprovalListener.remove();
        }
        liveBlockListener = null;
        liveApprovalListener = null;
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (live && !paused) stopLive();
        else {
            if (faceTestRunning) {
                faceTestRunning = false;
                verificationPhotos.clear();
                setFaceOvalVisible(false);
                showMarcoPhoto();
            }
            closeCamera();
        }
    }
}
