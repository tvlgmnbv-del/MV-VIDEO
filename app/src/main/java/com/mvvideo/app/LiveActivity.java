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
    // 0.47.78 (Marco): interface da live da referencia — chat,
    // presente na tela e Desejos (meta em diamantes).
    private TextView hostNameView;
    private TextView desejosView;
    private android.widget.ProgressBar desejosBar;
    private TextView chatView;
    private TextView giftBanner;
    private EditText chatInput;
    private ListenerRegistration liveEventsListener;
    private ListenerRegistration liveSessionListener;
    private ListenerRegistration liveGiftsListener;
    private ListenerRegistration globalSharpnessListener;
    private long desejoMeta = 100;
    private long desejoAtual;
    private long liveStartedAt;
    private boolean liveEventsFirst = true;
    private final java.util.Set<String> seenGiftEvents =
            new java.util.HashSet<>();
    private final Handler bannerHandler = new Handler();
    private TextView presenceLine;
    private final Handler presenceLineHandler = new Handler();
    private final java.util.Map<String, String> knownViewers =
            new java.util.HashMap<>();
    private boolean presenceFirst = true;
    private boolean presenceBeatRunning;
    private int flyingGifts;
    // Motor da live (Marco): Firebase so mensageiro — aviso e
    // sinalizacao no Firestore; video/som pelo WebRTC
    // (LiveRtcEngine), direto do dono para cada espectador.
    private LiveRtcEngine liveRtcEngine;
    private String liveId = "";
    private String liveChannel = "";
    private boolean viewerRtcStarted;
    private final Handler liveHeartbeatHandler = new Handler();
    private final Runnable liveHeartbeat = new Runnable() {
        @Override public void run() {
            if (!live || viewerMode) return;
            publishLiveHeartbeat();
            liveHeartbeatHandler.postDelayed(this, 30_000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_live);
        // Nitidez global (Marco): aplica a guardada e detecta
        // mudança do Firebase na hora, também durante a live.
        android.view.View liveRoot =
                findViewById(android.R.id.content);
        GlobalSharpness.apply(GlobalSharpness.current(this),
                liveRoot);
        globalSharpnessListener = GlobalSharpness.listen(this,
                (percent, exists, pendingWrites) ->
                        GlobalSharpness.apply(percent, liveRoot));
        preview = findViewById(R.id.live_preview);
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
        liveId = getIntent().getStringExtra("liveId") == null ? "" : getIntent().getStringExtra("liveId");
        liveChannel = getIntent().getStringExtra("channel") == null ? "" : getIntent().getStringExtra("channel");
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
            toggle.setVisibility(android.view.View.GONE);
            startPresence();
        }
        findViewById(R.id.live_close).setOnClickListener(v -> finish());
        setupLiveControls();
        setupLiveInterface();
        if (viewerMode) maybeStartViewerRtc();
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


    private String roomHostUid() {
        return viewerMode ? hostUid : AccountSync.currentUid();
    }

    private String myDisplayName() {
        String name = VideoStore.prefs(this)
                .getString("profile_name", "");
        if (name == null || name.trim().isEmpty()) {
            name = VideoStore.prefs(this)
                    .getString("profile_username", "");
        }
        return name == null || name.trim().isEmpty()
                ? "Alguém" : name.trim();
    }

    // Barra de baixo e topo limpos (referencia do Marco):
    // digitar mensagem, 💎 saldo, 📞 chamada, ⋯ comprar presente
    // (Loja) e 🎁 presentinho = Mochila para enviar.
    private void setupLiveInterface() {
        hostNameView = findViewById(R.id.live_host_name);
        desejosView = findViewById(R.id.live_desejos);
        desejosBar = findViewById(R.id.live_desejos_bar);
        chatView = findViewById(R.id.live_chat);
        presenceLine = findViewById(R.id.live_presence_line);
        giftBanner = findViewById(R.id.live_gift_banner);
        chatInput = findViewById(R.id.live_chat_input);
        if (hostNameView != null) {
            hostNameView.setText("👤 " + (viewerMode
                    ? (hostUsername.isEmpty() ? "Live" : hostUsername)
                    : myDisplayName()));
        }
        android.view.View follow = findViewById(R.id.live_follow);
        if (follow != null) {
            follow.setVisibility(viewerMode
                    ? android.view.View.VISIBLE
                    : android.view.View.GONE);
            follow.setOnClickListener(v -> {
                if (hostUid.isEmpty()) return;
                RealFollows.setFollowing(hostUid, true,
                        new RealFollows.Callback() {
                    @Override public void onSuccess(boolean following) {
                        follow.setVisibility(android.view.View.GONE);
                        Toast.makeText(LiveActivity.this,
                                "Você está seguindo @"
                                        + hostUsername + ".",
                                Toast.LENGTH_SHORT).show();
                    }
                    @Override public void onError(String message) {
                        Toast.makeText(LiveActivity.this, message,
                                Toast.LENGTH_LONG).show();
                    }
                });
            });
        }
        android.view.View controls = findViewById(R.id.live_controls);
        if (controls != null) {
            controls.setVisibility(viewerMode
                    ? android.view.View.GONE
                    : android.view.View.VISIBLE);
        }
        findViewById(R.id.live_gift_box)
                .setOnClickListener(v -> openBackpack());
        findViewById(R.id.live_more)
                .setOnClickListener(v -> openGiftShop());
        findViewById(R.id.live_diamond).setOnClickListener(v ->
                DiamondStore.fetchBalance(
                        new DiamondStore.WalletCallback() {
                    @Override public void onResult(long balance,
                                                   long received) {
                        Toast.makeText(LiveActivity.this,
                                "Seus diamantes: 💎 " + balance
                                        + " (recebidos: 💎 "
                                        + received + ")",
                                Toast.LENGTH_LONG).show();
                    }
                    @Override public void onError(String message) {
                        Toast.makeText(LiveActivity.this, message,
                                Toast.LENGTH_LONG).show();
                    }
                }));
        findViewById(R.id.live_call).setOnClickListener(v -> {
            if (viewerMode) {
                publishLiveEvent("call", "quer falar na live 🎤",
                        "", "", 0);
                Toast.makeText(this,
                        "Pedido para falar enviado ao dono da live.",
                        Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this,
                        "Microfone da live: fale normalmente; "
                                + "pausar a live fecha câmera e som.",
                        Toast.LENGTH_LONG).show();
            }
        });
        if (chatInput != null) {
            chatInput.setOnEditorActionListener((v, actionId, event) -> {
                sendChatMessage();
                return true;
            });
        }
        android.view.View desejosBox =
                findViewById(R.id.live_desejos_box);
        if (desejosBox != null) {
            desejosBox.setOnClickListener(v -> {
                if (viewerMode) {
                    Toast.makeText(this,
                            "Desejos: meta de 💎 " + desejoMeta
                                    + " do dono da live.",
                            Toast.LENGTH_SHORT).show();
                } else {
                    askDesejoMeta();
                }
            });
        }
        updateDesejos();
        attachLiveRoomListeners();
    }

    // Dono define a meta dos Desejos em diamantes.
    private void askDesejoMeta() {
        EditText input = new EditText(this);
        input.setHint("Meta em diamantes — ex.: 100");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(desejoMeta));
        new AlertDialog.Builder(this)
                .setTitle("💎 Desejos — meta da live")
                .setMessage("Quantos diamantes você quer juntar "
                        + "nesta live? Conforme os presentes "
                        + "chegam, a barra enche até bater a meta.")
                .setView(input)
                .setPositiveButton("Salvar meta", (d, w) -> {
                    try {
                        long meta = Long.parseLong(
                                input.getText().toString().trim());
                        if (meta < 1) throw new NumberFormatException();
                        desejoMeta = meta;
                        updateDesejos();
                        publishLiveSession(live);
                        Toast.makeText(this,
                                "Meta dos Desejos: 💎 " + meta,
                                Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(this,
                                "Escreva um número de diamantes, "
                                        + "ex.: 100.",
                                Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void updateDesejos() {
        if (desejosView != null) {
            desejosView.setText(desejoAtual >= desejoMeta
                    ? "Desejos\n🎉 Meta batida! "
                            + desejoAtual + "/" + desejoMeta + " 💎"
                    : "Desejos\n" + desejoAtual + "/"
                            + desejoMeta + " 💎");
        }
        if (desejosBar != null) {
            desejosBar.setMax(100);
            desejosBar.setProgress(desejoMeta <= 0 ? 0
                    : (int) Math.min(100,
                            desejoAtual * 100 / desejoMeta));
        }
    }

    private void sendChatMessage() {
        if (chatInput == null) return;
        if (commentsCancelled) {
            Toast.makeText(this,
                    "Comentários cancelados nesta live.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String text = chatInput.getText().toString().trim();
        if (text.isEmpty()) return;
        if (ModerationStore.containsProhibitedText(text)) {
            Toast.makeText(this,
                    "Mensagem com termo proibido não foi enviada.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        chatInput.setText("");
        publishLiveEvent("chat", text, "", "", 0);
    }

    // Evento da sala da live (chat/chamada) em
    // liveSessions/{dono}/events: todos na live veem na hora.
    // Presente NAO passa por aqui: quem publica o evento do
    // presente e o servidor, depois de conferir saldo,
    // descontar e creditar o dono (sendLiveGift /
    // sendBackpackGift). Assim ninguem finge presente.
    private void publishLiveEvent(String type, String text,
                                  String giftEmoji, String giftName,
                                  long cost) {
        String host = roomHostUid();
        String uid = AccountSync.currentUid();
        if (host.isEmpty() || uid.isEmpty()) {
            Toast.makeText(this, "Entre na sua conta para participar da live.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Map<String, Object> data = new HashMap<>();
        data.put("uid", uid);
        data.put("name", myDisplayName());
        data.put("username", VideoStore.prefs(this)
                .getString("profile_username", ""));
        data.put("type", type);
        data.put("text", text == null ? "" : text);
        data.put("giftEmoji", giftEmoji == null ? "" : giftEmoji);
        data.put("giftName", giftName == null ? "" : giftName);
        data.put("cost", cost);
        data.put("createdAt", System.currentTimeMillis());
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("liveSessions").document(host)
                .collection("events").add(data)
                .addOnSuccessListener(ref -> { })
                .addOnFailureListener(e -> Toast.makeText(this,
                        "Não consegui enviar agora. Verifique a internet.",
                        Toast.LENGTH_SHORT).show());
    }

    // Balao do presente (Maria enviou 🌹 Rosa) + presente
    // voando/subindo na tela. Animacao leve de View, no
    // maximo 6 ao mesmo tempo: sem ANR e sem travar a live.
    private void showGiftBanner(String name, String emoji,
                                String giftName) {
        if (giftBanner != null) {
            giftBanner.setText(name + " enviou "
                    + (emoji == null ? "🎁" : emoji) + " "
                    + (giftName == null ? "Presente" : giftName)
                    + "  x 1");
            giftBanner.setVisibility(android.view.View.VISIBLE);
            bannerHandler.removeCallbacksAndMessages(null);
        presenceLineHandler.removeCallbacksAndMessages(null);
            bannerHandler.postDelayed(() ->
                    giftBanner.setVisibility(android.view.View.GONE),
                    4000L);
        }
        flyGift(emoji);
    }

    private void flyGift(String emoji) {
        if (isFinishing() || flyingGifts >= 6) return;
        try {
            android.view.ViewGroup root =
                    findViewById(android.R.id.content);
            if (!(root instanceof android.widget.FrameLayout)) {
                return;
            }
            float density = getResources().getDisplayMetrics()
                    .density;
            TextView fly = new TextView(this);
            fly.setText(emoji == null || emoji.isEmpty()
                    ? "🎁" : emoji);
            fly.setTextSize(52f);
            android.widget.FrameLayout.LayoutParams lp =
                    new android.widget.FrameLayout.LayoutParams(
                            android.widget.FrameLayout.LayoutParams
                                    .WRAP_CONTENT,
                            android.widget.FrameLayout.LayoutParams
                                    .WRAP_CONTENT);
            lp.gravity = android.view.Gravity.BOTTOM
                    | android.view.Gravity.END;
            lp.rightMargin = (int) ((24 + flyingGifts * 36)
                    * density);
            lp.bottomMargin = (int) (120 * density);
            root.addView(fly, lp);
            flyingGifts++;
            fly.setAlpha(0f);
            fly.animate().alpha(1f)
                    .translationY(-420 * density)
                    .rotation(flyingGifts % 2 == 0 ? 14f : -14f)
                    .setDuration(2600L)
                    .withEndAction(() -> {
                        flyingGifts = Math.max(0, flyingGifts - 1);
                        root.removeView(fly);
                    })
                    .start();
        } catch (Exception ignored) { }
    }

    // Ouvintes da sala: meta/nome da sessao, chat e presentes.
    // Limite de 30 eventos; tela mostra as ultimas linhas.
    private void attachLiveRoomListeners() {
        String host = roomHostUid();
        if (host.isEmpty()
                || AccountSync.currentUid().isEmpty()) return;
        com.google.firebase.firestore.FirebaseFirestore db =
                com.google.firebase.firestore.FirebaseFirestore
                        .getInstance();
        if (liveSessionListener == null) {
            liveSessionListener = db.collection("liveSessions")
                    .document(host)
                    .addSnapshotListener((doc, error) -> {
                        if (doc == null || !doc.exists()) return;
                        Long meta = doc.getLong("desejoMeta");
                        if (meta != null && meta > 0) {
                            desejoMeta = meta;
                        }
                        Long started = doc.getLong("startedAt");
                        if (started != null) liveStartedAt = started;
                        if (viewerMode) {
                            String docLiveId =
                                    doc.getString("liveId");
                            String docChannel =
                                    doc.getString("channel");
                            if (docLiveId != null
                                    && !docLiveId.isEmpty()) {
                                liveId = docLiveId;
                            }
                            if (docChannel != null
                                    && !docChannel.isEmpty()) {
                                liveChannel = docChannel;
                            }
                            String liveStatus =
                                    doc.getString("status");
                            boolean active = Boolean.TRUE.equals(
                                    doc.getBoolean("active"));
                            if (active && ("ao_vivo".equals(liveStatus)
                                    || "pausada".equals(liveStatus)
                                    || liveStatus == null)) {
                                maybeStartViewerRtc();
                            } else if (!active
                                    || "encerrada".equals(liveStatus)) {
                                stopViewerRtc(
                                        "Live encerrada pelo dono.");
                            }
                        }
                        Boolean comments = doc.getBoolean(
                                "commentsEnabled");
                        if (comments != null) {
                            commentsCancelled = !comments;
                        }
                        String name = doc.getString("name");
                        if (viewerMode && hostNameView != null
                                && name != null && !name.isEmpty()) {
                            hostNameView.setText("👤 " + name);
                        }
                        updateDesejos();
                    });
        }
        if (liveEventsListener == null) {
            liveEventsListener = db.collection("liveSessions")
                    .document(host).collection("events")
                    .orderBy("createdAt",
                            com.google.firebase.firestore.Query
                                    .Direction.DESCENDING)
                    .limit(30)
                    .addSnapshotListener((snap, error) -> {
                        if (snap == null) return;
                        java.util.List<com.google.firebase.firestore
                                .QueryDocumentSnapshot> docs =
                                new java.util.ArrayList<>();
                        for (com.google.firebase.firestore
                                .QueryDocumentSnapshot doc : snap) {
                            docs.add(doc);
                        }
                        Collections.reverse(docs);
                        StringBuilder lines = new StringBuilder();
                        for (com.google.firebase.firestore
                                .QueryDocumentSnapshot doc : docs) {
                            String type = doc.getString("type");
                            String name = doc.getString("name");
                            if (name == null) name = "Alguém";
                            Long created = doc.getLong("createdAt");
                            if ("gift".equals(type)) {
                                lines.append(name).append(" enviou ")
                                        .append(doc.getString("giftEmoji"))
                                        .append(" x 1\n");
                                if (!liveEventsFirst
                                        && !seenGiftEvents.contains(
                                                doc.getId())) {
                                    seenGiftEvents.add(doc.getId());
                                    showGiftBanner(name,
                                            doc.getString("giftEmoji"),
                                            doc.getString("giftName"));
                                }
                            } else if ("call".equals(type)) {
                                lines.append(name)
                                        .append(" quer falar 🎤\n");
                            } else {
                                lines.append(name).append(": ")
                                        .append(doc.getString("text"))
                                        .append("\n");
                            }
                        }
                        liveEventsFirst = false;
                        if (chatView != null) {
                            String all = lines.toString().trim();
                            String[] parts = all.isEmpty()
                                    ? new String[0] : all.split("\n");
                            StringBuilder last = new StringBuilder();
                            for (int i = Math.max(0, parts.length - 6);
                                 i < parts.length; i++) {
                                if (last.length() > 0) last.append("\n");
                                last.append(parts[i]);
                            }
                            chatView.setText(last.toString());
                        }
                    });
        }
        if (liveGiftsListener == null) {
            liveGiftsListener = db.collection("liveSessions")
                    .document(host).collection("events")
                    .whereEqualTo("type", "gift")
                    .orderBy("createdAt",
                            com.google.firebase.firestore.Query
                                    .Direction.DESCENDING)
                    .limit(100)
                    .addSnapshotListener((snap, error) -> {
                        if (snap == null) return;
                        long gifts = 0;
                        for (com.google.firebase.firestore
                                .QueryDocumentSnapshot doc : snap) {
                            Long cost = doc.getLong("cost");
                            Long created = doc.getLong("createdAt");
                            if (cost != null && (liveStartedAt == 0
                                    || created == null
                                    || created >= liveStartedAt)) {
                                gifts += cost;
                            }
                        }
                        desejoAtual = gifts;
                        updateDesejos();
                    });
        }
    }

    // Tres pontinhos: Loja de comprar presente (vai para a
    // Mochila; enviar e pelo presentinho do canto).
    private void openGiftShop() {
        if (AccountSync.currentUid().isEmpty()) {
            Toast.makeText(this, "Entre na sua conta para comprar presente.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        DiamondStore.fetchBalance(new DiamondStore.WalletCallback() {
            @Override public void onResult(long balance, long received) {
                String[] labels = new String[GiftShop.CATALOG.length];
                for (int i = 0; i < GiftShop.CATALOG.length; i++) {
                    GiftShop.Gift g = GiftShop.CATALOG[i];
                    labels[i] = g.emoji + " " + g.name + " — "
                            + GiftShop.priceLabel(g)
                            + (balance >= g.price
                                    ? "" : " (sem saldo)");
                }
                new AlertDialog.Builder(LiveActivity.this)
                        .setTitle("🛒 Comprar presente — saldo 💎 "
                                + balance)
                        .setItems(labels, (dialog, which) -> {
                            GiftShop.Gift gift =
                                    GiftShop.CATALOG[which];
                            if (balance < gift.price) {
                                Toast.makeText(LiveActivity.this,
                                        "Sem saldo: " + gift.name
                                                + " custa 💎 "
                                                + gift.price
                                                + " e você tem 💎 "
                                                + balance + ".",
                                        Toast.LENGTH_LONG).show();
                                return;
                            }
                            new AlertDialog.Builder(LiveActivity.this)
                                    .setTitle("Comprar " + gift.emoji
                                            + " " + gift.name + "?")
                                    .setMessage("Custa "
                                            + GiftShop.priceLabel(gift)
                                            + ". Seu saldo: 💎 "
                                            + balance
                                            + ". Vai restar: 💎 "
                                            + (balance - gift.price)
                                            + ". O presente vai para "
                                            + "sua Mochila 🎁.")
                                    .setPositiveButton("Comprar",
                                            (d, w) -> MarketBackpack.buy(
                                                    gift, 1,
                                                    new MarketBackpack
                                                            .Callback() {
                                                @Override public void
                                                        onSuccess(
                                                                String m) {
                                                    Toast.makeText(
                                                            LiveActivity
                                                                    .this,
                                                            m,
                                                            Toast
                                                                    .LENGTH_LONG)
                                                            .show();
                                                }
                                                @Override public void
                                                        onError(
                                                                String m) {
                                                    Toast.makeText(
                                                            LiveActivity
                                                                    .this,
                                                            m,
                                                            Toast
                                                                    .LENGTH_LONG)
                                                            .show();
                                                }
                                            }))
                                    .setNegativeButton("Cancelar", null)
                                    .show();
                        })
                        .setNegativeButton("Fechar", null)
                        .show();
            }
            @Override public void onError(String message) {
                Toast.makeText(LiveActivity.this, message,
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    // Mochila de quem entrou na live: mostra os presentes que a
    // pessoa tem como enviar com o saldo dela (💎). Clicar num
    // presente envia NA HORA para o dono da live, uma vez só,
    // pelo servidor (sendLiveGift/sendBackpackGift: confere
    // saldo, debita, credita o dono e avisa todos). Sem saldo,
    // não envia. Trava giftSending impede toque duplo.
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
                                String.valueOf(qty),
                                doc.getString("giftEmoji") == null
                                        ? "🎁"
                                        : doc.getString("giftEmoji"),
                                doc.getString("giftName") == null
                                        ? "Presente"
                                        : doc.getString("giftName")});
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
                                MarketBackpack.sendFromBackpackToLive(
                                        item[0], hostUid,
                                        hostUsername, liveId, item[1],
                                        new MarketBackpack.Callback() {
                                    public void onSuccess(
                                            String message) {
                                        giftSending = false;
                                        // Balao/animacao chegam pelo
                                        // evento que o servidor
                                        // publicou para todos.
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
                labels[i] = g.emoji + " " + g.name + " — "
                        + GiftShop.priceLabel(g)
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
                        // Servidor confere saldo pelo preco do
                        // catalogo dele, desconta de quem manda,
                        // credita o dono e avisa todos na live
                        // (balao + animacao). Nada de transacao
                        // nem evento de presente pelo celular.
                        MarketBackpack.sendLiveGift(gift, hostUid,
                                liveId,
                                new MarketBackpack.Callback() {
                            @Override public void onSuccess(
                                    String message) {
                                giftSending = false;
                                Toast.makeText(LiveActivity.this,
                                        message,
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
    // Criar/terminar a live no Firebase (so o aviso): liveId,
    // usuario, status ao_vivo/pausada/encerrada e canal. O
    // video vai pelo motor WebRTC, nao pelo Firebase.
    private void publishLiveSession(boolean active) {
        String uid = AccountSync.currentUid();
        if (uid.isEmpty() || viewerMode) return;
        try {
            if (active && liveId.isEmpty()) {
                liveStartedAt = System.currentTimeMillis();
                liveId = uid + "_" + liveStartedAt;
                liveChannel = "live_" + liveId;
            }
            Map<String, Object> data = new HashMap<>();
            data.put("uid", uid);
            data.put("hostUid", uid);
            data.put("username", VideoStore.prefs(this)
                    .getString("profile_username", ""));
            data.put("name", VideoStore.prefs(this)
                    .getString("profile_name", ""));
            data.put("memberNumber", VideoStore.prefs(this)
                    .getLong("profile_member_number", 0L));
            data.put("liveId", liveId);
            data.put("channel", liveChannel);
            data.put("engine", LiveRtcEngine.ENGINE);
            data.put("active", active);
            data.put("status", !active ? "encerrada"
                    : (paused ? "pausada" : "ao_vivo"));
            if (active && liveStartedAt > 0) {
                data.put("startedAt", liveStartedAt);
            }
            if (!active) {
                data.put("endedAt", System.currentTimeMillis());
            }
            data.put("desejoMeta", desejoMeta);
            data.put("commentsEnabled", !commentsCancelled);
            if ("vip_pro".equals(VideoStore.prefs(this)
                    .getString("profile_vip_tier", ""))) {
                data.put("distributionBoost", 2);
            }
            data.put("updatedAt", System.currentTimeMillis());
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("liveSessions").document(uid)
                    .set(data, com.google.firebase.firestore
                            .SetOptions.merge());
        } catch (Exception ignored) { }
    }

    // Sinal de vida a cada 30s: quem escuta o Firestore sabe
    // que a live continua no ar (sem recriar liveId/startedAt).
    private void publishLiveHeartbeat() {
        String uid = AccountSync.currentUid();
        if (uid.isEmpty() || viewerMode || liveId.isEmpty()) {
            return;
        }
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("active", true);
            data.put("status", paused ? "pausada" : "ao_vivo");
            data.put("updatedAt", System.currentTimeMillis());
            com.google.firebase.firestore.FirebaseFirestore
                    .getInstance()
                    .collection("liveSessions").document(uid)
                    .set(data, com.google.firebase.firestore
                            .SetOptions.merge());
        } catch (Exception ignored) { }
    }

    private android.widget.FrameLayout rtcContainer() {
        return findViewById(R.id.live_rtc_container);
    }

    private LiveRtcEngine.Callback rtcCallback() {
        return new LiveRtcEngine.Callback() {
            @Override public void onStatus(String message) {
                status.setVisibility(android.view.View.VISIBLE);
                status.setText(message);
            }
            @Override public void onConnected() {
                status.setVisibility(android.view.View.GONE);
            }
        };
    }

    // Espectador: escutou o aviso no Firestore, abre o player
    // e toca a live (video direto do dono pelo WebRTC).
    private void maybeStartViewerRtc() {
        if (!viewerMode || viewerRtcStarted) return;
        String uid = AccountSync.currentUid();
        if (uid.isEmpty() || hostUid.isEmpty()
                || liveId.isEmpty()) return;
        if (liveChannel.isEmpty()) {
            liveChannel = "live_" + liveId;
        }
        viewerRtcStarted = true;
        hideMarcoPhoto();
        if (preview != null) {
            preview.setVisibility(android.view.View.GONE);
        }
        liveRtcEngine = new LiveRtcEngine(this, rtcCallback());
        liveRtcEngine.startViewer(rtcContainer(), hostUid, uid,
                VideoStore.prefs(this)
                        .getString("profile_username", ""),
                liveId, liveChannel);
    }

    private void stopViewerRtc(String message) {
        if (liveRtcEngine != null) {
            liveRtcEngine.stop();
            liveRtcEngine = null;
        }
        viewerRtcStarted = false;
        if (message != null && !message.isEmpty()) {
            status.setVisibility(android.view.View.VISIBLE);
            status.setText(message);
        }
    }

    private void startPresence() {
        String uid = AccountSync.currentUid();
        if (uid.isEmpty()) return;
        presenceActive = true;
        attachViewerCountListener();
        if (viewerMode && !presenceBeatRunning) {
            presenceBeatRunning = true;
            Runnable beat = new Runnable() {
                @Override public void run() {
                    if (!presenceActive) {
                        presenceBeatRunning = false;
                        return;
                    }
                    writeViewerPresence(true);
                    presenceHandler.postDelayed(this, 30_000L);
                }
            };
            presenceHandler.post(beat);
        }
    }

    // Espectador saiu da tela (pausa): sai do contador na hora,
    // sem esperar o sinal vencer. Voltou: entra de novo.
    private void pausePresence() {
        if (!viewerMode) return;
        presenceActive = false;
        presenceBeatRunning = false;
        presenceHandler.removeCallbacksAndMessages(null);
        writeViewerPresence(false);
    }

    private void attachViewerCountListener() {
        String host = roomHostUid();
        if (host.isEmpty() || presenceListener != null) return;
        try {
            presenceListener = com.google.firebase.firestore
                    .FirebaseFirestore.getInstance()
                    .collection("liveSessions").document(host)
                    .collection("viewers")
                    // ANR (Marco): so ativos, com teto. Sem isto
                    // cada batida de presenca relia a colecao
                    // inteira (inclusive quem ja saiu) na tela.
                    .whereEqualTo("active", true)
                    .limit(500)
                    .addSnapshotListener((snap, error) -> {
                        if (snap == null) return;
                        long cutoff =
                                System.currentTimeMillis() - 90_000L;
                        java.util.Map<String, String> now =
                                new java.util.HashMap<>();
                        for (com.google.firebase.firestore
                                .QueryDocumentSnapshot doc : snap) {
                            Long seen = doc.getLong("lastSeenAt");
                            if (Boolean.TRUE.equals(
                                    doc.getBoolean("active"))
                                    && seen != null
                                    && seen >= cutoff) {
                                String who = doc.getString("name");
                                if (who == null || who.isEmpty()) {
                                    who = doc.getString("username");
                                }
                                now.put(doc.getId(), who == null
                                        || who.isEmpty()
                                        ? "Alguém" : who);
                            }
                        }
                        setViewerCount(now.size());
                        if (!presenceFirst) {
                            for (java.util.Map.Entry<String,
                                    String> e : now.entrySet()) {
                                if (!knownViewers.containsKey(
                                        e.getKey())) {
                                    showPresenceLine(e.getValue()
                                            + " entrou 👋 • "
                                            + now.size()
                                            + " assistindo");
                                }
                            }
                            for (java.util.Map.Entry<String,
                                    String> e
                                    : knownViewers.entrySet()) {
                                if (!now.containsKey(e.getKey())) {
                                    showPresenceLine(e.getValue()
                                            + " saiu • "
                                            + now.size()
                                            + " assistindo");
                                }
                            }
                        }
                        presenceFirst = false;
                        knownViewers.clear();
                        knownViewers.putAll(now);
                    });
        } catch (Exception ignored) { }
    }

    private void showPresenceLine(String text) {
        if (presenceLine == null) return;
        presenceLine.setText(text);
        presenceLine.setVisibility(android.view.View.VISIBLE);
        presenceLineHandler.removeCallbacksAndMessages(null);
        presenceLineHandler.postDelayed(() ->
                presenceLine.setVisibility(android.view.View.GONE),
                3000L);
    }

    private void writeViewerPresence(boolean active) {
        String uid = AccountSync.currentUid();
        if (uid.isEmpty() || hostUid.isEmpty()) return;
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("uid", uid);
            data.put("username", VideoStore.prefs(this)
                    .getString("profile_username", ""));
            data.put("name", myDisplayName());
            data.put("active", active);
            data.put("lastSeenAt", System.currentTimeMillis());
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("liveSessions").document(hostUid)
                    .collection("viewers").document(uid).set(data);
        } catch (Exception ignored) { }
    }

    private void stopPresence() {
        presenceActive = false;
        presenceBeatRunning = false;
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
            viewerCount.setText("○ ○ ○  " + viewerTotal);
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
        if (liveRtcEngine != null) liveRtcEngine.setPaused(true);
        publishLiveSession(true);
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
        if (liveRtcEngine != null) {
            liveRtcEngine.setPaused(false);
            publishLiveSession(true);
            status.setVisibility(android.view.View.GONE);
        } else {
            startRtcHost();
        }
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
        if (live || paused) publishLiveSession(true);
        Toast.makeText(this, "Comentários cancelados nesta live.",
                Toast.LENGTH_LONG).show();
    }

    private void reactivateLiveComments() {
        commentsCancelled = false;
        if (live || paused) publishLiveSession(true);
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
            toggle.setVisibility(android.view.View.GONE);
            startPresence();
            attachLiveRoomListeners();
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
        startRtcHost();
    }

    // Criar a live: motor pega camera+microfone e transmite;
    // Firebase recebe so o aviso (liveId/status/canal).
    private void startRtcHost() {
        hideMarcoPhoto();
        if (preview != null) {
            preview.setVisibility(android.view.View.GONE);
        }
        live = true;
        paused = false;
        toggle.setText("Encerrar live");
        updateLiveControls();
        publishLiveSession(true);
        liveRtcEngine = new LiveRtcEngine(this, rtcCallback());
        liveRtcEngine.startHost(rtcContainer(),
                AccountSync.currentUid(), liveId, liveChannel);
        startPresence();
        attachLiveRoomListeners();
        liveHeartbeatHandler.removeCallbacks(liveHeartbeat);
        liveHeartbeatHandler.postDelayed(liveHeartbeat, 30_000L);
        VideoStore.addNotification(this,
                "Você está ao vivo no Via Láxia.");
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
                                    status.setVisibility(android.view.View.GONE);
                                    publishLiveSession(true);
                                    startPresence();
                                    attachLiveRoomListeners();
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
        boolean wasLive = live || paused;
        live = false;
        paused = false;
        liveHeartbeatHandler.removeCallbacks(liveHeartbeat);
        if (liveRtcEngine != null) {
            liveRtcEngine.stop();
            liveRtcEngine = null;
        }
        viewerRtcStarted = false;
        commentsCancelled = false;
        toggle.setText(ageVerified ? "Começar live" : "Conferir idade e iniciar live");
        updateLiveControls();
        status.setText("Live encerrada.");
        if (wasLive && !viewerMode) publishLiveSession(false);
        liveId = "";
        liveChannel = "";
        liveStartedAt = 0;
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
        if (globalSharpnessListener != null) {
            globalSharpnessListener.remove();
        }
        globalSharpnessListener = null;
        if (liveBlockListener != null) liveBlockListener.remove();
        if (liveEventsListener != null) liveEventsListener.remove();
        if (liveSessionListener != null) liveSessionListener.remove();
        if (liveGiftsListener != null) liveGiftsListener.remove();
        bannerHandler.removeCallbacksAndMessages(null);
        liveHeartbeatHandler.removeCallbacks(liveHeartbeat);
        if ((live || paused) && !viewerMode) {
            publishLiveSession(false);
        }
        if (liveRtcEngine != null) {
            liveRtcEngine.stop();
            liveRtcEngine = null;
        }
        viewerRtcStarted = false;
        stopPresence();
        liveBlockListener = null;
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (viewerMode) {
            pausePresence();
            stopViewerRtc(null);
        } else if (live && !paused) stopLive();
        else {
            closeCamera();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Voltou para a tela da live: entra no contador de
        // novo e reconecta o player.
        if (viewerMode) {
            startPresence();
            maybeStartViewerRtc();
        }
    }
}
