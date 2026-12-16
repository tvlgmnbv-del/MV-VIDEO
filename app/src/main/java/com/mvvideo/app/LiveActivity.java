package com.mvvideo.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.SurfaceTexture;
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_live);
        preview = findViewById(R.id.live_preview);
        status = findViewById(R.id.live_status);
        viewers = findViewById(R.id.live_viewers);
        followersView = findViewById(R.id.live_followers);
        toggle = findViewById(R.id.live_toggle);
        ImageView cover = findViewById(R.id.live_cover);
        android.graphics.Bitmap coverBitmap = CoverImage.bitmap(this);
        if (cover != null && coverBitmap != null) cover.setImageBitmap(coverBitmap);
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
        AccountSync.refreshFollowerCount(this, (count, fromServer) -> {
            followers = count;
            followerCountChecked = true;
            updateLiveGate(fromServer);
        });
        findViewById(R.id.live_close).setOnClickListener(v -> finish());
        setupLiveCommentsAndGifts();
        setupLiveControls();
        toggle.setOnClickListener(v -> {
            if (live) stopLive();
            else startLive();
        });
        toggle.setOnLongClickListener(v -> {
            if (live) {
                ModerationStore.recordReport(this, "live", "minha live", "Sem camisa mostrando o tórax / conteúdo adulto na live");
                int total = ModerationStore.addWarning(this, "Live fechada: sem camisa mostrando o tórax ou conteúdo adulto");
                stopLive();
                status.setText("Câmera e live fechadas e bloqueadas por moderação, sem explicação, conforme a política. Advertência " + total
                        + " de " + ModerationStore.MAX_WARNINGS_BEFORE_BAN + ". "
                        + ModerationStore.suspensionMessage(this));
                return true;
            }
            return false;
        });
    }


    // Live: só comenta quem segue quem está transmitindo. Quem não segue
    // vê o aviso claro e o botão Seguir para comentar (engajamento).
    // Com o servidor de live ligado, a conferência usa o seguir real.
    private void setupLiveCommentsAndGifts() {
        TextView comments = findViewById(R.id.live_comments);
        EditText input = findViewById(R.id.live_comment_input);
        Button follow = findViewById(R.id.live_follow_comment);
        Button send = findViewById(R.id.live_comment_send);
        boolean[] following = {VideoStore.prefs(this)
                .getBoolean("live_following_broadcaster", false)};
        Runnable refresh = () -> {
            follow.setText(following[0] ? "Seguindo ✓" : "Seguir para comentar");
            follow.setEnabled(!following[0]);
            if (following[0]) {
                comments.setText("💬 Você segue quem está transmitindo: pode comentar!");
            }
        };
        refresh.run();
        follow.setOnClickListener(v -> {
            following[0] = true;
            VideoStore.prefs(this).edit()
                    .putBoolean("live_following_broadcaster", true).apply();
            refresh.run();
            Toast.makeText(this, "Agora você segue e pode comentar na live!",
                    Toast.LENGTH_LONG).show();
        });
        send.setOnClickListener(v -> {
            if (commentsCancelled) {
                Toast.makeText(this, "Comentários cancelados nesta live.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (!following[0]) {
                Toast.makeText(this, "Só comenta quem segue quem está "
                        + "transmitindo. Toque em Seguir para comentar.",
                        Toast.LENGTH_LONG).show();
                comments.setText("💬 Siga quem está transmitindo para comentar. "
                        + "Toque em Seguir para comentar!");
                return;
            }
            String value = CleanText.clean(input.getText().toString().trim());
            if (value.isEmpty()) {
                Toast.makeText(this, "Escreva o comentário primeiro.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            comments.setText("💬 Você: " + value);
            input.setText("");
        });
        findViewById(R.id.live_gifts).setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle("🎁 Presentes da live 💎")
                        .setMessage("Buquê 💐, chimarrão 🧉, brinco, aliança 💍 e "
                                + "Ferrari 🏎️ (emoji) são presentes com diamantes.\n\n"
                                + "Tela preparada: comprar diamantes e sacar de "
                                + "verdade exige Google Play Billing, regras de "
                                + "pagamento/saque, imposto, antifraude e decisão do "
                                + "dono. Nenhum dinheiro real é cobrado ou pago neste "
                                + "teste. Veja Central do Criador > Presentes e "
                                + "diamantes.")
                        .setPositiveButton("Entendi", null)
                        .show());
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
        viewers.setText("Live pausada");
        updateLiveControls();
        Toast.makeText(this, "Live pausada.", Toast.LENGTH_SHORT).show();
    }

    private void resumeLive() {
        if (!live || !paused) return;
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
        menu.getMenu().add("🚫 Expulsar da Live");
        menu.getMenu().add("⛔ Bloquear na Live");
        menu.getMenu().add(commentsCancelled
                ? "💬 Reativar comentários" : "🔇 Cancelar Comentário");
        menu.setOnMenuItemClickListener(item -> {
            String title = String.valueOf(item.getTitle());
            if (title.contains("Expulsar")) expelFromLive();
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
        TextView comments = findViewById(R.id.live_comments);
        comments.setText("💬 Comentários cancelados nesta live pelo dono.");
        EditText input = findViewById(R.id.live_comment_input);
        input.setEnabled(false);
        findViewById(R.id.live_comment_send).setEnabled(false);
        Toast.makeText(this, "Comentários cancelados nesta live.",
                Toast.LENGTH_LONG).show();
    }

    private void reactivateLiveComments() {
        commentsCancelled = false;
        TextView comments = findViewById(R.id.live_comments);
        comments.setText("💬 Comentários liberados de novo nesta live!");
        EditText input = findViewById(R.id.live_comment_input);
        input.setEnabled(true);
        findViewById(R.id.live_comment_send).setEnabled(true);
        Toast.makeText(this, "Comentários liberados de novo.",
                Toast.LENGTH_LONG).show();
    }

    private void updateLiveGate(boolean fromServer) {
        int missing = ProfileStore.followersMissingForLive(followers);
        boolean approved = ProfileStore.canGoLive(followers, likes, reportsAgainst);
        if (approved) {
            followersView.setText(ProfileStore.liveRequirementsText(
                    followers, likes, reportsAgainst));
            if (!live) {
                status.setText("Live liberada. Política saudável para todas as idades: sem camisa mostrando o tórax, dança sexual ou conteúdo adulto fecha a câmera e a live naquele momento, sem explicação, e suspende a conta por 7 dias com termo de compromisso para assinar. Toque em Começar live local.");
                toggle.setEnabled(true);
                toggle.setText("Começar live local");
            }
        } else {
            followersView.setText(ProfileStore.liveRequirementsText(
                    followers, likes, reportsAgainst));
            status.setText("Para fazer live no Via Láxia: 250 seguidores, cerca de "
                    + "7.800 curtidas e nenhuma denúncia. Faltam " + missing
                    + " seguidores e " + ProfileStore.likesMissingForLive(likes)
                    + " curtidas"
                    + (reportsAgainst > 0
                            ? "; há denúncia registrada, live não aprovada" : "")
                    + ". Continue publicando vídeos saudáveis.");
            toggle.setEnabled(false);
            toggle.setText("Live: 250 seguidores + 7.800 curtidas + sem denúncia");
        }
        if (!followerCountChecked && !fromServer && !AccountSync.isSignedIn()) {
            viewers.setText("Contagem deste aparelho. Entre na conta para conferir os seguidores do servidor.");
        } else if (!live) {
            viewers.setText(fromServer ? "Seguidores conferidos na sua conta." : "0 assistindo neste teste");
        }
    }

    private void startLive() {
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
        if (!ProfileStore.canGoLive(followers, likes, reportsAgainst)) {
            updateLiveGate(false);
            Toast.makeText(this, ProfileStore.liveRequirementsText(
                    followers, likes, reportsAgainst), Toast.LENGTH_LONG).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, REQ_LIVE_PERMISSION);
            return;
        }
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
                                    live = true;
                                    paused = false;
                                    toggle.setText("Encerrar live");
                                    updateLiveControls();
                                    status.setText("Você está em live local de teste. Mantenha a roupa: expor o corpo de forma inadequada encerra a live e gera advertência. Servidor ainda não ligado.");
                                    viewers.setText("0 assistindo neste teste");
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
        EditText commentInput = findViewById(R.id.live_comment_input);
        if (commentInput != null) commentInput.setEnabled(true);
        if (findViewById(R.id.live_comment_send) != null) {
            findViewById(R.id.live_comment_send).setEnabled(true);
        }
        toggle.setText("Começar live local");
        updateLiveControls();
        status.setText("Live encerrada. Quando ligar o servidor, outras pessoas poderão assistir.");
        viewers.setText("0 assistindo neste teste");
        closeCamera();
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
            startLive();
        } else if (requestCode == REQ_LIVE_PERMISSION) {
            Toast.makeText(this, "Para fazer live, libere câmera e microfone. Sem liberar, você ainda pode assistir e publicar da galeria.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (live && !paused) stopLive();
        else closeCamera();
    }
}
