package com.mvvideo.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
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
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Calendar;

public class LiveActivity extends Activity {
    private static final int REQ_LIVE_PERMISSION = 61;

    private TextureView preview;
    private ImageView marcoPhoto;
    private TextView warning;
    private TextView viewerCount;
    private int viewerTotal;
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
    // 0.47.75 (Marco): SEM facial na live. Idade conferida pela
    // data de nascimento digitada ao iniciar; a data completa
    // NÃO é guardada — só maioridade + data da conferência.
    private boolean ageVerified;
    private String hostUid = "";
    private String hostUsername = "";
    private boolean viewerMode;
    private Button giftButton;
    private boolean giftSending;
    private ListenerRegistration presenceListener;
    private final Handler presenceHandler = new Handler();
    private boolean presenceActive;
    private ListenerRegistration liveBlockListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_live);
        preview = findViewById(R.id.live_preview);
        installGiftButton();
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
                    + "18 anos. Sem facial: ao iniciar, informe sua "
                    + "data de nascimento para conferir a idade. "
                    + "A data completa não fica guardada. Menor de "
                    + "idade tem só a live bloqueada nesta conta "
                    + "(o resto continua normal). Gesto ou objeto "
                    + "sexual ou mostrar partes íntimas durante a "
                    + "live também bloqueia a live nesta conta.");
        }
        viewerCount = findViewById(R.id.live_viewer_count);
        setViewerCount(0);
        hostUid = getIntent().getStringExtra("hostUid") == null ? "" : getIntent().getStringExtra("hostUid");
        hostUsername = getIntent().getStringExtra("hostUsername") == null ? "" : getIntent().getStringExtra("hostUsername");
        viewerMode = !hostUid.isEmpty() && !hostUid.equals(AccountSync.currentUid());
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
        if (viewerMode) {
            hideMarcoPhoto();
            toggle.setText("🎁 Abrir minha Mochila");
            status.setVisibility(android.view.View.VISIBLE);
            status.setText("Você entrou na live de @" + hostUsername
                    + ". Toque em 🎁 Mochila para enviar um presente ao dono da live.");
            startPresence();
        }
        findViewById(R.id.live_close).setOnClickListener(v -> finish());
        setupLiveControls();
        toggle.setOnClickListener(v -> {
            if (viewerMode) openBackpack();
            else if (live) stopLive();
            else if (ageVerified) startLive();
            else askBirthDate();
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


    // Botão 🎁 Mochila no lado superior, perto do contador de
    // pessoas entrando (👤 + quadradinho no topo da tela).
    private void installGiftButton() {
        android.view.ViewGroup parent =
                (android.view.ViewGroup) preview.getParent();
        giftButton = new Button(this);
        giftButton.setText("🎁 Mochila");
        giftButton.setAllCaps(false);
        giftButton.setTextColor(android.graphics.Color.WHITE);
        giftButton.setTextSize(15);
        giftButton.setBackgroundColor(android.graphics.Color.rgb(229, 57, 53));
        float d = getResources().getDisplayMetrics().density;
        android.widget.FrameLayout.LayoutParams params =
                new android.widget.FrameLayout.LayoutParams(
                        (int) (118 * d), (int) (48 * d),
                        android.view.Gravity.TOP | android.view.Gravity.END);
        params.topMargin = (int) (118 * d);
        params.rightMargin = (int) (14 * d);
        giftButton.setLayoutParams(params);
        giftButton.setOnClickListener(v -> openBackpack());
        parent.addView(giftButton);
    }

    // Mochila de quem entrou na live: mostra os presentes que a
    // pessoa tem como enviar com o saldo dela (💎). Clicar num
    // presente envia NA HORA para o dono da live, uma vez só:
    // GiftShop.send é transação única (debita remetente, credita
    // received do dono, registra giftEvents). Sem saldo, não
    // envia. Trava giftSending impede toque duplo/duplicar.
    private void openBackpack() {
        if (!viewerMode) {
            Toast.makeText(this, "A Mochila é para quem entra na live de outra pessoa presentear o dono da live.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String myUid = AccountSync.currentUid();
        if (myUid.isEmpty()) {
            Toast.makeText(this, "Entre na sua conta para presentear.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        // 0.47.77: primeiro os presentes já comprados na mochila
        // (enviar sem cobrar de novo); depois o catálogo do mercado.
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("backpackItems")
                .whereEqualTo("ownerUid", myUid).limit(100).get()
                .addOnSuccessListener(bag -> {
                    java.util.List<String[]> owned = new java.util.ArrayList<>();
                    for (com.google.firebase.firestore
                            .QueryDocumentSnapshot doc : bag) {
                        Long qty = doc.getLong("quantity");
                        if (qty == null || qty < 1) continue;
                        owned.add(new String[]{doc.getId(),
                                doc.getString("giftEmoji") + " "
                                        + doc.getString("giftName"),
                                String.valueOf(qty)});
                    }
                    if (owned.isEmpty()) {
                        openMarketBackpack(myUid);
                        return;
                    }
                    String[] labels = new String[owned.size() + 1];
                    for (int i = 0; i < owned.size(); i++) {
                        labels[i] = "🎒 " + owned.get(i)[1] + " x"
                                + owned.get(i)[2]
                                + " — enviar da mochila";
                    }
                    labels[owned.size()] =
                            "🛒 Comprar presente no mercado…";
                    new AlertDialog.Builder(this)
                            .setTitle("🎁 Minha Mochila")
                            .setItems(labels, (dialog, which) -> {
                                if (which == owned.size()) {
                                    openMarketBackpack(myUid);
                                    return;
                                }
                                if (giftSending) return;
                                giftSending = true;
                                String[] item = owned.get(which);
                                MarketBackpack.sendFromBackpack(item[0],
                                        hostUid, hostUsername, item[1],
                                        new MarketBackpack.Callback() {
                                    @Override public void onSuccess(
                                            String message) {
                                        giftSending = false;
                                        status.setVisibility(
                                                android.view.View.VISIBLE);
                                        status.setText(message);
                                        Toast.makeText(LiveActivity.this,
                                                "Presente enviado 🎁",
                                                Toast.LENGTH_LONG).show();
                                    }
                                    @Override public void onError(
                                            String message) {
                                        giftSending = false;
                                        Toast.makeText(LiveActivity.this,
                                                message,
                                                Toast.LENGTH_LONG).show();
                                    }
                                });
                            })
                            .setNegativeButton("Fechar", null)
                            .show();
                })
                .addOnFailureListener(e -> openMarketBackpack(myUid));
    }

    private void openMarketBackpack(final String myUid) {
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("diamondWallets").document(myUid).get()
                .addOnSuccessListener(wallet -> {
            long balance = wallet.exists() && wallet.getLong("balance") != null
                    ? wallet.getLong("balance") : 0L;
            String[] labels = new String[GiftShop.CATALOG.length];
            for (int i = 0; i < GiftShop.CATALOG.length; i++) {
                GiftShop.Gift g = GiftShop.CATALOG[i];
                labels[i] = g.emoji + " " + g.name + " — 💎 " + g.price
                        + (balance >= g.price ? "" : " (sem saldo)");
            }
            new AlertDialog.Builder(this)
                    .setTitle("🎁 Minha Mochila — saldo 💎 " + balance)
                    .setItems(labels, (dialog, which) -> {
                        GiftShop.Gift gift = GiftShop.CATALOG[which];
                        if (giftSending) return;
                        if (balance < gift.price) {
                            Toast.makeText(this, "Sem saldo para esse presente. Compre diamantes pelo Pix para presentear.",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        giftSending = true;
                        String fromName = VideoStore.prefs(this)
                                .getString("profile_name", "");
                        long fromNumber = VideoStore.prefs(this)
                                .getLong("profile_member_number", 0L);
                        GiftShop.send(myUid, fromName, fromNumber,
                                hostUid, hostUsername, gift, 1,
                                new GiftShop.SendCallback() {
                            @Override public void onSent(long newBalance) {
                                giftSending = false;
                                status.setVisibility(android.view.View.VISIBLE);
                                status.setText("🎉 Você enviou " + gift.emoji + " "
                                        + gift.name + " para o dono da live! "
                                        + "Saldo agora: 💎 " + newBalance);
                                Toast.makeText(LiveActivity.this,
                                        "Presente enviado 🎁", Toast.LENGTH_LONG).show();
                            }
                            @Override public void onError(String message) {
                                giftSending = false;
                                Toast.makeText(LiveActivity.this, message,
                                        Toast.LENGTH_LONG).show();
                            }
                        });
                    })
                    .setNegativeButton("Fechar", null)
                    .show();
                })
                .addOnFailureListener(e -> Toast.makeText(this,
                        "Não consegui abrir sua Mochila agora. Verifique a internet.",
                        Toast.LENGTH_LONG).show());
    }

    // Presença honesta no Firebase: dono grava liveSessions/{uid}
    // ativa; quem entra grava viewers/{seuUid} com sinal a cada
    // 30s e marca saída ao fechar. Contador do topo conta só
    // quem está ativo com sinal recente (90s) — sobe ao entrar,
    // desce ao sair. Sem servidor de transmissão ainda, isto
    // conta presença real registrada, não inventa gente.
    private void publishLiveSession(boolean active) {
        String uid = AccountSync.currentUid();
        if (uid.isEmpty() || viewerMode) return;
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("uid", uid);
            data.put("username", VideoStore.prefs(this)
                    .getString("profile_username", ""));
            data.put("name", VideoStore.prefs(this)
                    .getString("profile_name", ""));
            data.put("active", active);
            data.put("startedAt", System.currentTimeMillis());
            data.put("updatedAt", System.currentTimeMillis());
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("liveSessions").document(uid).set(data);
        } catch (Exception ignored) { }
    }

    private void startPresence() {
        String uid = AccountSync.currentUid();
        if (uid.isEmpty()) return;
        presenceActive = true;
        if (viewerMode) {
            Runnable beat = new Runnable() {
                @Override public void run() {
                    if (!presenceActive) return;
                    writeViewerPresence(true);
                    presenceHandler.postDelayed(this, 30_000L);
                }
            };
            presenceHandler.post(beat);
        } else {
            // Dono: ouve quem entrou/saiu e atualiza o contador.
            try {
                presenceListener = com.google.firebase.firestore
                        .FirebaseFirestore.getInstance()
                        .collection("liveSessions").document(uid)
                        .collection("viewers")
                        .addSnapshotListener((snap, error) -> {
                            if (snap == null) return;
                            long cutoff = System.currentTimeMillis() - 90_000L;
                            int count = 0;
                            for (com.google.firebase.firestore
                                    .QueryDocumentSnapshot doc : snap) {
                                Long seen = doc.getLong("lastSeenAt");
                                if (Boolean.TRUE.equals(doc.getBoolean("active"))
                                        && seen != null && seen >= cutoff) count++;
                            }
                            setViewerCount(count);
                        });
            } catch (Exception ignored) { }
        }
    }

    private void writeViewerPresence(boolean active) {
        String uid = AccountSync.currentUid();
        if (uid.isEmpty() || hostUid.isEmpty()) return;
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("uid", uid);
            data.put("username", VideoStore.prefs(this)
                    .getString("profile_username", ""));
            data.put("active", active);
            data.put("lastSeenAt", System.currentTimeMillis());
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("liveSessions").document(hostUid)
                    .collection("viewers").document(uid).set(data);
        } catch (Exception ignored) { }
    }

    private void stopPresence() {
        presenceActive = false;
        presenceHandler.removeCallbacksAndMessages(null);
        if (viewerMode) writeViewerPresence(false);
        if (presenceListener != null) presenceListener.remove();
        presenceListener = null;
    }

    // Idade pela data de nascimento (Marco, 2026-12-17): sem
    // facial, sem foto. Calcula na hora; maior libera, menor
    // bloqueia só a live. Data completa nunca é salva.
    private void askBirthDate() {
        if (ModerationStore.isLiveBlocked(this)) {
            updateLiveGate(false);
            return;
        }
        EditText input = new EditText(this);
        input.setHint("Dia/mês/ano — ex.: 18/09/2000");
        input.setInputType(android.text.InputType.TYPE_CLASS_DATETIME
                | android.text.InputType.TYPE_DATETIME_VARIATION_DATE);
        new AlertDialog.Builder(this)
                .setTitle("Sua data de nascimento")
                .setMessage("Live é só para maiores de 18 anos. "
                        + "Informe sua data de nascimento para "
                        + "conferir a idade. A data completa não "
                        + "fica guardada — só que a maioridade foi "
                        + "conferida.")
                .setView(input)
                .setPositiveButton("Conferir e iniciar live", (d, w) ->
                        checkBirthDate(input.getText().toString()))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void checkBirthDate(String raw) {
        String digits = raw == null ? "" : raw.replaceAll("[^0-9]", "");
        if (digits.length() != 8) {
            Toast.makeText(this, "Escreva dia/mês/ano, ex.: 18/09/2000.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        int day = Integer.parseInt(digits.substring(0, 2));
        int month = Integer.parseInt(digits.substring(2, 4));
        int year = Integer.parseInt(digits.substring(4, 8));
        Calendar birth = Calendar.getInstance();
        birth.setLenient(false);
        birth.set(year, month - 1, day, 0, 0, 0);
        birth.set(Calendar.MILLISECOND, 0);
        long birthMillis;
        try {
            birthMillis = birth.getTimeInMillis();
        } catch (Exception e) {
            Toast.makeText(this, "Data de nascimento inválida. Confira dia/mês/ano.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Calendar now = Calendar.getInstance();
        if (birthMillis > now.getTimeInMillis() || year < 1900) {
            Toast.makeText(this, "Data de nascimento inválida. Confira dia/mês/ano.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        int age = now.get(Calendar.YEAR) - year;
        if (now.get(Calendar.MONTH) < month - 1
                || (now.get(Calendar.MONTH) == month - 1
                    && now.get(Calendar.DAY_OF_MONTH) < day)) age--;
        if (age < 18) {
            blockLivePermanently("menor de idade pela data de nascimento informada para live");
            return;
        }
        ageVerified = true;
        long checkedAt = System.currentTimeMillis();
        VideoStore.prefs(this).edit()
                .putBoolean("live_age_verified", true)
                .putLong("live_age_checked_at", checkedAt)
                .apply();
        String uid = AccountSync.currentUid();
        if (!uid.isEmpty()) {
            try {
                Map<String, Object> data = new HashMap<>();
                data.put("uid", uid);
                data.put("adult", true);
                data.put("checkedAt", FieldValue.serverTimestamp());
                data.put("source", "birthdate");
                com.google.firebase.firestore.FirebaseFirestore.getInstance()
                        .collection("liveAgeChecks").document(uid).set(data);
            } catch (Exception ignored) { }
        }
        hideMarcoPhoto();
        updateLiveGate(false);
        startLive();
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
        if (live || ageVerified) {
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
        // Maioridade já conferida pela data de nascimento fica
        // lembrada (sem a data). Aprovação antiga também vale.
        ageVerified = VideoStore.prefs(this)
                .getBoolean("live_age_verified", false)
                || "approved".equals(VideoStore.prefs(this)
                        .getString("live_verification_status", "none"));
        if (ModerationStore.isLiveBlocked(this)) ageVerified = false;
    }

    private void saveCachedVerificationState() {
        VideoStore.prefs(this).edit()
                .putBoolean("live_age_verified", ageVerified)
                .apply();
    }

    private void updateLiveGate(boolean fromServer) {
        // 0.47.36: live livre — sem exigência de seguidores nem de
        // denúncias, sem limite de lives por dia. 0.47.56: maior
        // aprovado OU verificação pendente (fotos com o Marco)
        // pode começar/continuar a live; bloqueado nesta conta
        // não faz mais live (resto da conta normal).
        if (ageVerified || live) hideMarcoPhoto();
        if (!live) {
            boolean blocked = ModerationStore.isLiveBlocked(this);
            toggle.setEnabled(!blocked);
            toggle.setText(blocked ? "Live bloqueada nesta conta"
                    : (ageVerified ? "Começar live"
                            : "Conferir idade e iniciar live"));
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
        if (viewerMode) {
            hideMarcoPhoto();
            toggle.setText("🎁 Abrir minha Mochila");
            status.setVisibility(android.view.View.VISIBLE);
            status.setText("Você entrou na live de @" + hostUsername
                    + ". Toque em 🎁 Mochila para enviar um presente ao dono da live.");
            startPresence();
        }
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
        } catch (Exception ignored) {
        }
    }

    // Bloqueio vindo do Firebase/Firebase: encerra a live agora (se
    // estiver ao vivo ou pausada), impede novas lives nesta conta
    // e mantém o resto da conta normal.
    private void applyRemoteLiveBlock(String reason) {
        boolean wasLive = live || paused;
        ageVerified = false;
        saveCachedVerificationState();
        ModerationStore.blockLivePermanently(this, reason);
        if (wasLive) stopLive();
        else closeCamera();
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
        ageVerified = false;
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
        if (!ageVerified) {
            askBirthDate();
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
                                    if (false) {
                                        // Preview do teste: NÃO está
                                        // ao vivo, botão não vira
                                        // "encerrar".
                                        live = false;
                                        toggle.setText("Preparando…");
                                        updateLiveControls();
                                        return;
                                    }
                                    live = true;
                                    paused = false;
                                    toggle.setText("Encerrar live");
                                    updateLiveControls();
                                    status.setText("Você está em live. Mantenha a roupa: expor o corpo de forma inadequada encerra a live e gera advertência. O contador no topo mostra quem entrou; transmissão de vídeo para outros aparelhos ainda depende do servidor de live.");
                                    publishLiveSession(true);
                                    startPresence();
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
        toggle.setText(ageVerified ? "Começar live" : "Conferir idade e iniciar live");
        updateLiveControls();
        status.setText("Live encerrada.");
        publishLiveSession(false);
        stopPresence();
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
            if (ageVerified) startLive();
            else askBirthDate();
        } else if (requestCode == REQ_LIVE_PERMISSION) {
            showMarcoPhoto();
            Toast.makeText(this, "Para fazer live, libere câmera e microfone. Sem liberar, você ainda pode assistir e publicar da galeria.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        if (liveBlockListener != null) liveBlockListener.remove();
        stopPresence();
        publishLiveSession(false);
        liveBlockListener = null;
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (live && !paused) stopLive();
        else {
            closeCamera();
        }
    }
}
