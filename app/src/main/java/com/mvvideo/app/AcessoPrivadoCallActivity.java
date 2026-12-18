package com.mvvideo.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Transaction;

import org.webrtc.AudioSource;
import org.webrtc.AudioTrack;
import org.webrtc.Camera2Enumerator;
import org.webrtc.CameraVideoCapturer;
import org.webrtc.DataChannel;
import org.webrtc.DefaultVideoDecoderFactory;
import org.webrtc.DefaultVideoEncoderFactory;
import org.webrtc.EglBase;
import org.webrtc.IceCandidate;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStream;
import org.webrtc.MediaStreamTrack;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.RendererCommon;
import org.webrtc.RtpReceiver;
import org.webrtc.RtpTransceiver;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.SurfaceViewRenderer;
import org.webrtc.VideoCapturer;
import org.webrtc.VideoSource;
import org.webrtc.VideoTrack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Acesso Privado — chamada 1-1 de voz/vídeo (WebRTC P2P).
 *
 * Sinalização no Firestore, conforme CONTRATO.md:
 *   access_board_calls/{callId}            offer/answer/status
 *   access_board_calls/{callId}/candidates ICE dos dois lados
 *   access_board_call_charges/{callId}_{minute}  cobrança idempotente
 *
 * Só STUN público (sem TURN/Cloudflare/Blaze): em redes com NAT
 * simétrico a chamada pode não conectar — limite honesto do P2P
 * gratuito. Quem chama paga 25 diamantes a cada 15 minutos,
 * cobrados minuto a minuto no início de cada minuto conectado;
 * quem recebe não paga.
 *
 * Extras (quem chama): calleeUid, calleeName, video (boolean).
 * Extras (quem recebe): callId, video (boolean), callerName.
 */
public class AcessoPrivadoCallActivity extends Activity {
    private static final int REQ_PERMISSION = 77;
    private static final long RING_TIMEOUT_MS = 45_000L;
    private static final long MINUTE_MS = 60_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private FirebaseFirestore db;
    private String myUid = "";
    private String otherUid = "";
    private String otherName = "";
    private String callId = "";
    private boolean video;
    private boolean caller;
    private boolean accepted;          // status aceita (dos dois lados)
    private boolean connected;         // ICE conectado (inicia cobrança)
    private boolean ending;            // encerrando: ignora listeners
    private boolean statusWritten;     // status final já gravado por mim
    private boolean remoteDescriptionSet;
    private boolean signalingReady;    // doc da chamada existe: pode gravar ICE
    private boolean muted;
    private boolean speakerOn;
    private boolean frontCamera = true;
    private long connectedAtMillis;
    private int minuteCharging;        // último minuto cobrado/agendado
    private int chargeRetries;

    private TextView titleView;
    private TextView statusView;
    private Button acceptButton;
    private Button hangupButton;
    private Button muteButton;
    private Button speakerButton;
    private Button cameraButton;
    private SurfaceViewRenderer remoteRenderer;
    private SurfaceViewRenderer localRenderer;

    private EglBase eglBase;
    private PeerConnectionFactory factory;
    private PeerConnection peerConnection;
    private AudioSource audioSource;
    private AudioTrack localAudioTrack;
    private VideoSource videoSource;
    private VideoTrack localVideoTrack;
    private VideoTrack remoteVideoTrack;
    private VideoCapturer videoCapturer;
    private SurfaceTextureHelper surfaceTextureHelper;
    private AudioManager audioManager;
    private int previousAudioMode = AudioManager.MODE_NORMAL;
    private boolean previousSpeakerOn;

    private ListenerRegistration callListener;
    private ListenerRegistration candidatesListener;
    private final List<IceCandidate> pendingLocalCandidates = new ArrayList<>();
    private final List<IceCandidate> pendingRemoteCandidates = new ArrayList<>();
    private final Set<String> seenCandidateIds = new HashSet<>();
    private Runnable ringTimeout;
    private Runnable nextCharge;
    private Runnable clockTick;

    /** Saldo insuficiente na transação de cobrança. */
    private static class InsufficientBalance extends RuntimeException { }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = FirebaseBackend.firestore();
        myUid = AccountSync.currentUid();
        video = getIntent().getBooleanExtra("video", false);
        String extraCallId = getIntent().getStringExtra("callId");
        caller = extraCallId == null || extraCallId.isEmpty();
        if (caller) {
            otherUid = orEmpty(getIntent().getStringExtra("calleeUid"));
            otherName = orEmpty(getIntent().getStringExtra("calleeName"));
        } else {
            callId = extraCallId;
            otherName = orEmpty(getIntent().getStringExtra("callerName"));
        }
        buildUi();
        if (myUid.isEmpty() || (caller && otherUid.isEmpty())) {
            toast("Não consegui iniciar a chamada agora.");
            finish();
            return;
        }
        if (caller) {
            setStatus("Chamando…");
            acceptButton.setVisibility(View.GONE);
            if (hasPermissions()) startCaller();
            else requestPermissions();
        } else {
            // Quem recebe só pede câmera/microfone ao aceitar.
            setStatus(video ? "Chamada de vídeo recebida" : "Chamada de voz recebida");
            hangupButton.setText("Recusar");
            loadIncomingCall();
        }
    }

    // ------------------------------------------------------------------ UI

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        remoteRenderer = new SurfaceViewRenderer(this);
        remoteRenderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL);
        remoteRenderer.setEnableHardwareScaler(true);
        root.addView(remoteRenderer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        localRenderer = new SurfaceViewRenderer(this);
        localRenderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL);
        localRenderer.setEnableHardwareScaler(true);
        localRenderer.setMirror(true);
        localRenderer.setZOrderMediaOverlay(true);
        FrameLayout.LayoutParams localParams = new FrameLayout.LayoutParams(dp(110), dp(150));
        localParams.gravity = Gravity.TOP | Gravity.END;
        localParams.setMargins(dp(12), dp(72), dp(12), dp(12));
        root.addView(localRenderer, localParams);
        if (!video) {
            remoteRenderer.setVisibility(View.GONE);
            localRenderer.setVisibility(View.GONE);
        }

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(16), dp(16), dp(16), dp(8));
        titleView = new TextView(this);
        titleView.setText(otherName.isEmpty() ? "Acesso Privado" : otherName);
        titleView.setTextColor(Color.WHITE);
        titleView.setTextSize(22);
        statusView = new TextView(this);
        statusView.setTextColor(Color.LTGRAY);
        statusView.setTextSize(15);
        top.addView(titleView);
        top.addView(statusView);
        FrameLayout.LayoutParams topParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        topParams.gravity = Gravity.TOP;
        root.addView(top, topParams);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(dp(8), dp(8), dp(8), dp(20));
        acceptButton = controlButton("Aceitar", 0xFF1E9E4A, v -> acceptCall());
        hangupButton = controlButton("Desligar", 0xFFC62828, v -> {
            if (!caller && !accepted) rejectCall();
            else endCall("encerrada", "Chamada encerrada.");
        });
        muteButton = controlButton("Mudo", 0xFF424242, v -> toggleMute());
        speakerButton = controlButton("Viva-voz", 0xFF424242, v -> toggleSpeaker());
        cameraButton = controlButton("Câmera", 0xFF424242, v -> switchCamera());
        Button blockButton = controlButton("Bloquear", 0xFF424242, v -> confirmBlock());
        controls.addView(acceptButton);
        controls.addView(hangupButton);
        controls.addView(muteButton);
        controls.addView(speakerButton);
        if (video) controls.addView(cameraButton);
        controls.addView(blockButton);
        FrameLayout.LayoutParams controlsParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        controlsParams.gravity = Gravity.BOTTOM;
        root.addView(controls, controlsParams);

        setContentView(root);
    }

    private Button controlButton(String text, int color, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setBackgroundColor(color);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        params.setMargins(dp(3), 0, dp(3), 0);
        button.setLayoutParams(params);
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void setStatus(String text) {
        runOnUiThread(() -> statusView.setText(text));
    }

    private void toast(String text) {
        runOnUiThread(() -> Toast.makeText(this, text, Toast.LENGTH_LONG).show());
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    // ---------------------------------------------------------- permissões

    private boolean hasPermissions() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) return false;
        return !video || checkSelfPermission(Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestPermissions() {
        List<String> needed = new ArrayList<>();
        needed.add(Manifest.permission.RECORD_AUDIO);
        if (video) needed.add(Manifest.permission.CAMERA);
        requestPermissions(needed.toArray(new String[0]), REQ_PERMISSION);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_PERMISSION) return;
        if (!hasPermissions()) {
            toast(video
                    ? "Sem permissão de câmera e microfone a chamada não começa."
                    : "Sem permissão de microfone a chamada não começa.");
            if (!caller && !accepted) rejectCall();
            else finish();
            return;
        }
        if (caller) startCaller();
        else acceptCall();
    }

    // ------------------------------------------------------------- WebRTC

    private void setupPeerConnection() {
        PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(this)
                        .createInitializationOptions());
        eglBase = EglBase.create();
        factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(new DefaultVideoEncoderFactory(
                        eglBase.getEglBaseContext(), true, true))
                .setVideoDecoderFactory(new DefaultVideoDecoderFactory(
                        eglBase.getEglBaseContext()))
                .createPeerConnectionFactory();
        if (video) {
            remoteRenderer.init(eglBase.getEglBaseContext(), null);
            localRenderer.init(eglBase.getEglBaseContext(), null);
        }

        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (audioManager != null) {
            previousAudioMode = audioManager.getMode();
            previousSpeakerOn = audioManager.isSpeakerphoneOn();
            audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION);
            speakerOn = video; // vídeo já abre no viva-voz; voz, no ouvido
            audioManager.setSpeakerphoneOn(speakerOn);
            speakerButton.setText(speakerOn ? "Viva-voz ✓" : "Viva-voz");
        }

        MediaConstraints audioConstraints = new MediaConstraints();
        audioSource = factory.createAudioSource(audioConstraints);
        localAudioTrack = factory.createAudioTrack("audio0", audioSource);
        localAudioTrack.setEnabled(true);

        if (video) startLocalVideo();

        PeerConnection.IceServer stun = PeerConnection.IceServer
                .builder("stun:stun.l.google.com:19302").createIceServer();
        PeerConnection.RTCConfiguration config =
                new PeerConnection.RTCConfiguration(Collections.singletonList(stun));
        config.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN;
        peerConnection = factory.createPeerConnection(config, peerObserver);
        if (peerConnection == null) throw new IllegalStateException("peerConnection");
        peerConnection.addTrack(localAudioTrack, Collections.singletonList("stream0"));
        if (video && localVideoTrack != null) {
            peerConnection.addTrack(localVideoTrack, Collections.singletonList("stream0"));
        }
    }

    private void startLocalVideo() {
        Camera2Enumerator enumerator = new Camera2Enumerator(this);
        String chosen = null;
        for (String name : enumerator.getDeviceNames()) {
            if (enumerator.isFrontFacing(name)) { chosen = name; break; }
            if (chosen == null) chosen = name;
        }
        if (chosen == null) return;
        frontCamera = enumerator.isFrontFacing(chosen);
        localRenderer.setMirror(frontCamera);
        videoCapturer = enumerator.createCapturer(chosen, null);
        surfaceTextureHelper = SurfaceTextureHelper.create(
                "CaptureThread", eglBase.getEglBaseContext());
        videoSource = factory.createVideoSource(videoCapturer.isScreencast());
        videoCapturer.initialize(surfaceTextureHelper, this, videoSource.getCapturerObserver());
        videoCapturer.startCapture(640, 480, 30);
        localVideoTrack = factory.createVideoTrack("video0", videoSource);
        localVideoTrack.setEnabled(true);
        localVideoTrack.addSink(localRenderer);
    }

    private MediaConstraints sdpConstraints() {
        MediaConstraints constraints = new MediaConstraints();
        constraints.mandatory.add(new MediaConstraints.KeyValuePair(
                "OfferToReceiveAudio", "true"));
        constraints.mandatory.add(new MediaConstraints.KeyValuePair(
                "OfferToReceiveVideo", video ? "true" : "false"));
        return constraints;
    }

    private final PeerConnection.Observer peerObserver = new PeerConnection.Observer() {
        @Override public void onSignalingChange(PeerConnection.SignalingState state) { }

        @Override
        public void onIceConnectionChange(PeerConnection.IceConnectionState state) {
            if (state == PeerConnection.IceConnectionState.CONNECTED
                    || state == PeerConnection.IceConnectionState.COMPLETED) {
                onConnected();
            } else if (state == PeerConnection.IceConnectionState.FAILED) {
                toast("A chamada não conectou nesta rede. Tente de novo no Wi-Fi.");
                endCall("encerrada", null);
            } else if (state == PeerConnection.IceConnectionState.DISCONNECTED) {
                setStatus("Conexão instável…");
            }
        }

        @Override public void onIceConnectionReceivingChange(boolean receiving) { }
        @Override public void onIceGatheringChange(PeerConnection.IceGatheringState state) { }

        @Override
        public void onIceCandidate(IceCandidate candidate) {
            synchronized (pendingLocalCandidates) {
                if (!signalingReady) {
                    pendingLocalCandidates.add(candidate);
                    return;
                }
            }
            writeCandidate(candidate);
        }

        @Override public void onIceCandidatesRemoved(IceCandidate[] candidates) { }
        @Override public void onAddStream(MediaStream stream) { }
        @Override public void onRemoveStream(MediaStream stream) { }
        @Override public void onDataChannel(DataChannel channel) { }
        @Override public void onRenegotiationNeeded() { }

        @Override
        public void onAddTrack(RtpReceiver receiver, MediaStream[] streams) {
            attachRemoteTrack(receiver.track());
        }

        @Override
        public void onTrack(RtpTransceiver transceiver) {
            attachRemoteTrack(transceiver.getReceiver().track());
        }
    };

    private void attachRemoteTrack(MediaStreamTrack track) {
        if (!video || track == null
                || !MediaStreamTrack.VIDEO_TRACK_KIND.equals(track.kind())) return;
        runOnUiThread(() -> {
            if (remoteVideoTrack == track) return;
            if (remoteVideoTrack != null) remoteVideoTrack.removeSink(remoteRenderer);
            remoteVideoTrack = (VideoTrack) track;
            remoteVideoTrack.addSink(remoteRenderer);
        });
    }

    private void onConnected() {
        if (connected || ending) return;
        connected = true;
        connectedAtMillis = System.currentTimeMillis();
        setStatus("Conectado");
        startClock();
        if (caller) chargeMinute(1); // quem recebe não paga
    }

    private void startClock() {
        clockTick = new Runnable() {
            @Override public void run() {
                if (ending || !connected) return;
                long seconds = (System.currentTimeMillis() - connectedAtMillis) / 1000L;
                setStatus(String.format("Conectado · %02d:%02d",
                        seconds / 60, seconds % 60));
                handler.postDelayed(this, 1000L);
            }
        };
        handler.post(clockTick);
    }

    // ---------------------------------------------------------- sinalização

    private DocumentReference callRef() {
        return db.collection("access_board_calls").document(callId);
    }

    private void startCaller() {
        if (ending || peerConnection != null) return;
        // Sem saldo nem para o primeiro minuto, nem chama.
        db.collection("diamondWallets").document(myUid).get()
                .addOnSuccessListener(wallet -> {
                    long balance = wallet.exists() && wallet.getLong("balance") != null
                            ? wallet.getLong("balance") : 0L;
                    if (balance < minuteAmount(1)) {
                        toast("Saldo insuficiente: a chamada custa 25 diamantes "
                                + "a cada 15 minutos. Compre diamantes e tente de novo.");
                        finish();
                        return;
                    }
                    createOfferAndCallDoc();
                })
                .addOnFailureListener(e -> {
                    toast("Não consegui conferir seu saldo. Verifique a internet.");
                    finish();
                });
    }

    private void createOfferAndCallDoc() {
        try {
            setupPeerConnection();
        } catch (Exception e) {
            toast("Não consegui abrir câmera/microfone para a chamada.");
            finish();
            return;
        }
        callId = db.collection("access_board_calls").document().getId();
        peerConnection.createOffer(new SdpObserver() {
            @Override
            public void onCreateSuccess(SessionDescription offer) {
                peerConnection.setLocalDescription(new SimpleSdpObserver() {
                    @Override public void onSetSuccess() { writeCallDoc(offer.description); }
                    @Override public void onSetFailure(String error) { failToStart(); }
                }, offer);
            }
            @Override public void onSetSuccess() { }
            @Override public void onCreateFailure(String error) { failToStart(); }
            @Override public void onSetFailure(String error) { failToStart(); }
        }, sdpConstraints());
    }

    private void failToStart() {
        toast("Não consegui iniciar a chamada agora.");
        finish();
    }

    private void writeCallDoc(String offerSdp) {
        long now = System.currentTimeMillis();
        Map<String, Object> data = new HashMap<>();
        data.put("callerUid", myUid);
        data.put("calleeUid", otherUid);
        data.put("callerName", VideoStore.prefs(this).getString("profile_name", ""));
        data.put("callerNumber",
                VideoStore.prefs(this).getLong("profile_member_number", 0L));
        data.put("calleeName", otherName);
        data.put("video", video);
        data.put("status", "chamando");
        data.put("offerSdp", offerSdp);
        data.put("answerSdp", "");
        data.put("startedAtMillis", 0L);
        data.put("endedAtMillis", 0L);
        data.put("minutesCharged", 0L);
        data.put("createdAt", now);
        data.put("updatedAt", now);
        callRef().set(data)
                .addOnSuccessListener(unused -> {
                    signalingReady = true;
                    flushLocalCandidates();
                    listenCallDoc();
                    listenCandidates();
                    ringTimeout = () -> {
                        if (!accepted && !ending) {
                            endCall("perdida", "Ninguém atendeu. Chamada perdida.");
                        }
                    };
                    handler.postDelayed(ringTimeout, RING_TIMEOUT_MS);
                })
                .addOnFailureListener(e -> failToStart());
    }

    private String incomingOfferSdp = "";

    private void loadIncomingCall() {
        callRef().get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()
                            || !myUid.equals(doc.getString("calleeUid"))) {
                        toast("Essa chamada não está mais disponível.");
                        finish();
                        return;
                    }
                    otherUid = orEmpty(doc.getString("callerUid"));
                    String callerName = orEmpty(doc.getString("callerName"));
                    if (!callerName.isEmpty()) {
                        otherName = callerName;
                        titleView.setText(otherName);
                    }
                    incomingOfferSdp = orEmpty(doc.getString("offerSdp"));
                    signalingReady = true; // doc já existe: ICE pode gravar
                    listenCallDoc();
                })
                .addOnFailureListener(e -> {
                    toast("Não consegui abrir a chamada. Verifique a internet.");
                    finish();
                });
    }

    private void acceptCall() {
        if (accepted || ending) return;
        if (!hasPermissions()) { requestPermissions(); return; }
        if (incomingOfferSdp.isEmpty()) {
            toast("A chamada ainda está chegando, tente de novo.");
            return;
        }
        accepted = true;
        acceptButton.setVisibility(View.GONE);
        hangupButton.setText("Desligar");
        setStatus("Conectando…");
        try {
            setupPeerConnection();
        } catch (Exception e) {
            toast("Não consegui abrir câmera/microfone para a chamada.");
            endCall("recusada", null);
            return;
        }
        listenCandidates();
        SessionDescription offer =
                new SessionDescription(SessionDescription.Type.OFFER, incomingOfferSdp);
        peerConnection.setRemoteDescription(new SimpleSdpObserver() {
            @Override
            public void onSetSuccess() {
                remoteDescriptionSet = true;
                flushRemoteCandidates();
                peerConnection.createAnswer(new SdpObserver() {
                    @Override
                    public void onCreateSuccess(SessionDescription answer) {
                        peerConnection.setLocalDescription(new SimpleSdpObserver() {
                            @Override
                            public void onSetSuccess() {
                                Map<String, Object> update = new HashMap<>();
                                update.put("status", "aceita");
                                update.put("answerSdp", answer.description);
                                update.put("startedAtMillis", System.currentTimeMillis());
                                update.put("updatedAt", System.currentTimeMillis());
                                callRef().update(update)
                                        .addOnFailureListener(e -> endCall("encerrada",
                                                "A chamada caiu. Tente de novo."));
                            }
                            @Override public void onSetFailure(String error) {
                                endCall("encerrada", "A chamada caiu. Tente de novo.");
                            }
                        }, answer);
                    }
                    @Override public void onSetSuccess() { }
                    @Override public void onCreateFailure(String error) {
                        endCall("encerrada", "A chamada caiu. Tente de novo.");
                    }
                    @Override public void onSetFailure(String error) { }
                }, sdpConstraints());
            }
            @Override public void onSetFailure(String error) {
                endCall("encerrada", "A chamada caiu. Tente de novo.");
            }
        }, offer);
    }

    private void rejectCall() {
        endCall("recusada", "Chamada recusada.");
    }

    private void listenCallDoc() {
        if (callListener != null) return;
        callListener = callRef().addSnapshotListener((doc, error) -> {
            if (ending || doc == null || !doc.exists()) return;
            String status = orEmpty(doc.getString("status"));
            if (caller && "aceita".equals(status)) {
                accepted = true;
                if (ringTimeout != null) handler.removeCallbacks(ringTimeout);
                setStatus("Conectando…");
                String answerSdp = orEmpty(doc.getString("answerSdp"));
                if (!answerSdp.isEmpty() && !remoteDescriptionSet
                        && peerConnection != null) {
                    peerConnection.setRemoteDescription(new SimpleSdpObserver() {
                        @Override
                        public void onSetSuccess() {
                            remoteDescriptionSet = true;
                            flushRemoteCandidates();
                        }
                        @Override public void onSetFailure(String error) {
                            endCall("encerrada", "A chamada caiu. Tente de novo.");
                        }
                    }, new SessionDescription(
                            SessionDescription.Type.ANSWER, answerSdp));
                }
            } else if ("recusada".equals(status) || "encerrada".equals(status)
                    || "perdida".equals(status) || "bloqueada".equals(status)) {
                if (statusWritten) return; // fui eu que encerrei
                ending = true;
                toast("recusada".equals(status)
                        ? "A chamada foi recusada."
                        : "perdida".equals(status)
                                ? "Chamada perdida."
                                : "A chamada foi encerrada.");
                cleanup();
                finish();
            }
        });
    }

    private void listenCandidates() {
        if (candidatesListener != null || callId.isEmpty()) return;
        candidatesListener = callRef().collection("candidates")
                .addSnapshotListener((snap, error) -> {
                    if (ending || snap == null) return;
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        if (!seenCandidateIds.add(doc.getId())) continue;
                        if (myUid.equals(doc.getString("fromUid"))) continue;
                        String candidate = orEmpty(doc.getString("candidate"));
                        if (candidate.isEmpty()) continue;
                        Long index = doc.getLong("sdpMLineIndex");
                        IceCandidate ice = new IceCandidate(
                                orEmpty(doc.getString("sdpMid")),
                                index == null ? 0 : index.intValue(), candidate);
                        synchronized (pendingRemoteCandidates) {
                            if (!remoteDescriptionSet || peerConnection == null) {
                                pendingRemoteCandidates.add(ice);
                            } else {
                                peerConnection.addIceCandidate(ice);
                            }
                        }
                    }
                });
    }

    private void flushLocalCandidates() {
        List<IceCandidate> queued;
        synchronized (pendingLocalCandidates) {
            queued = new ArrayList<>(pendingLocalCandidates);
            pendingLocalCandidates.clear();
        }
        for (IceCandidate candidate : queued) writeCandidate(candidate);
    }

    private void flushRemoteCandidates() {
        List<IceCandidate> queued;
        synchronized (pendingRemoteCandidates) {
            queued = new ArrayList<>(pendingRemoteCandidates);
            pendingRemoteCandidates.clear();
        }
        if (peerConnection == null) return;
        for (IceCandidate candidate : queued) peerConnection.addIceCandidate(candidate);
    }

    private void writeCandidate(IceCandidate candidate) {
        if (callId.isEmpty()) return;
        Map<String, Object> data = new HashMap<>();
        data.put("fromUid", myUid);
        data.put("candidate", candidate.sdp);
        data.put("sdpMid", candidate.sdpMid);
        data.put("sdpMLineIndex", (long) candidate.sdpMLineIndex);
        data.put("createdAt", System.currentTimeMillis());
        callRef().collection("candidates").add(data);
    }

    // ------------------------------------------------------------- cobrança

    /** Minuto m cobra round(25*m/15) - round(25*(m-1)/15): 2,1,2,2,1… */
    static int minuteAmount(int minute) {
        return (int) (Math.round(25.0 * minute / 15.0)
                - Math.round(25.0 * (minute - 1) / 15.0));
    }

    private void chargeMinute(int minute) {
        if (ending || !caller) return;
        minuteCharging = minute;
        final int amount = minuteAmount(minute);
        DocumentReference chargeRef = db.collection("access_board_call_charges")
                .document(callId + "_" + minute);
        DocumentReference walletRef =
                db.collection("diamondWallets").document(myUid);
        db.runTransaction((Transaction.Function<Long>) transaction -> {
            DocumentSnapshot charge = transaction.get(chargeRef);
            DocumentSnapshot wallet = transaction.get(walletRef);
            long balance = wallet.exists() && wallet.getLong("balance") != null
                    ? wallet.getLong("balance") : 0L;
            if (charge.exists()) return balance; // já cobrado: não debita de novo
            if (balance < amount) throw new InsufficientBalance();
            long now = System.currentTimeMillis();
            Map<String, Object> chargeData = new HashMap<>();
            chargeData.put("callId", callId);
            chargeData.put("minute", (long) minute);
            chargeData.put("amount", (long) amount);
            chargeData.put("uid", myUid);
            chargeData.put("createdAt", now);
            transaction.set(chargeRef, chargeData);
            Map<String, Object> walletUpdate = new HashMap<>();
            walletUpdate.put("balance", balance - amount);
            walletUpdate.put("updatedAt", now);
            transaction.update(walletRef, walletUpdate);
            Map<String, Object> callUpdate = new HashMap<>();
            callUpdate.put("minutesCharged", (long) minute);
            callUpdate.put("updatedAt", now);
            transaction.update(callRef(), callUpdate);
            return balance - amount;
        }).addOnSuccessListener(balanceAfter -> {
            chargeRetries = 0;
            if (ending) return;
            int nextAmount = minuteAmount(minute + 1);
            if (balanceAfter < nextAmount) {
                toast("Seu saldo de diamantes está acabando: a chamada "
                        + "encerra no próximo minuto se não recarregar.");
            }
            nextCharge = () -> chargeMinute(minute + 1);
            handler.postDelayed(nextCharge, MINUTE_MS);
        }).addOnFailureListener(e -> {
            if (ending) return;
            if (e instanceof InsufficientBalance
                    || e.getCause() instanceof InsufficientBalance) {
                endCall("encerrada", "Saldo de diamantes insuficiente. "
                        + "A chamada foi encerrada.");
                return;
            }
            // Falha de rede/regra: a cobrança é idempotente, tenta de novo
            // sem risco de debitar duas vezes.
            if (++chargeRetries <= 3) {
                nextCharge = () -> chargeMinute(minute);
                handler.postDelayed(nextCharge, 5_000L);
            } else {
                endCall("encerrada", "Não consegui cobrar os diamantes da "
                        + "chamada. Ela foi encerrada.");
            }
        });
    }

    // ------------------------------------------------------------- controles

    private void toggleMute() {
        muted = !muted;
        if (localAudioTrack != null) localAudioTrack.setEnabled(!muted);
        muteButton.setText(muted ? "Mudo ✓" : "Mudo");
    }

    private void toggleSpeaker() {
        speakerOn = !speakerOn;
        if (audioManager != null) audioManager.setSpeakerphoneOn(speakerOn);
        speakerButton.setText(speakerOn ? "Viva-voz ✓" : "Viva-voz");
    }

    private void switchCamera() {
        if (videoCapturer instanceof CameraVideoCapturer) {
            frontCamera = !frontCamera;
            localRenderer.setMirror(frontCamera);
            ((CameraVideoCapturer) videoCapturer).switchCamera(null);
        }
    }

    private void confirmBlock() {
        new AlertDialog.Builder(this)
                .setTitle("Bloquear " + (otherName.isEmpty() ? "esta pessoa" : otherName) + "?")
                .setMessage("A chamada encerra na hora, o bate-papo fica "
                        + "bloqueado e uma denúncia é enviada.")
                .setPositiveButton("Bloquear", (dialog, which) -> blockOther())
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void blockOther() {
        if (otherUid.isEmpty()) {
            endCall("bloqueada", "Pessoa bloqueada.");
            return;
        }
        // Denúncia (access_board_reports).
        Map<String, Object> report = new HashMap<>();
        report.put("reporterUid", myUid);
        report.put("reportedUid", otherUid);
        report.put("reportedNumber", 0L);
        report.put("reason", "Bloqueio durante chamada no Acesso Privado");
        report.put("status", "aberta");
        report.put("createdAt", System.currentTimeMillis());
        db.collection("access_board_reports").add(report);

        // Bate-papo bloqueado. A regra só deixa criar como "pedido",
        // então: se ainda não existe conversa, cria o pedido e em
        // seguida atualiza para bloqueado.
        List<String> pair = Arrays.asList(myUid, otherUid);
        Collections.sort(pair);
        DocumentReference chatRef = db.collection("access_board_chats")
                .document(pair.get(0) + "_" + pair.get(1));
        Map<String, Object> blocked = new HashMap<>();
        blocked.put("status", "bloqueado");
        blocked.put("blockedBy", myUid);
        blocked.put("updatedAt", System.currentTimeMillis());
        chatRef.get().addOnSuccessListener(doc -> {
            if (doc.exists()) {
                chatRef.update(blocked);
            } else {
                Map<String, Object> created = new HashMap<>();
                created.put("participants", pair);
                created.put("requesterUid", myUid);
                created.put("status", "pedido");
                created.put("blockedBy", "");
                created.put("lastText", "");
                created.put("createdAt", System.currentTimeMillis());
                created.put("updatedAt", System.currentTimeMillis());
                chatRef.set(created).addOnSuccessListener(
                        unused -> chatRef.update(blocked));
            }
        });
        endCall("bloqueada", "Pessoa bloqueada. Chamada encerrada.");
    }

    // -------------------------------------------------------------- encerrar

    private void endCall(String status, String message) {
        // Callbacks do WebRTC vêm de outra thread; encerrar (UI +
        // release dos renderers) sempre na thread principal.
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post(() -> endCall(status, message));
            return;
        }
        if (ending) return;
        ending = true;
        if (!callId.isEmpty() && !statusWritten) {
            statusWritten = true;
            Map<String, Object> update = new HashMap<>();
            update.put("status", status);
            update.put("endedAtMillis", System.currentTimeMillis());
            update.put("updatedAt", System.currentTimeMillis());
            // Se o doc ainda não foi criado (quem chama desistiu antes),
            // o update falha em silêncio e nada fica pendurado.
            callRef().update(update);
        }
        if (message != null) toast(message);
        cleanup();
        finish();
    }

    private void cleanup() {
        handler.removeCallbacksAndMessages(null);
        if (callListener != null) callListener.remove();
        if (candidatesListener != null) candidatesListener.remove();
        callListener = null;
        candidatesListener = null;
        if (remoteVideoTrack != null) {
            try { remoteVideoTrack.removeSink(remoteRenderer); } catch (Exception ignored) { }
            remoteVideoTrack = null;
        }
        if (localVideoTrack != null) {
            try { localVideoTrack.removeSink(localRenderer); } catch (Exception ignored) { }
        }
        if (peerConnection != null) {
            try { peerConnection.close(); } catch (Exception ignored) { }
            try { peerConnection.dispose(); } catch (Exception ignored) { }
            peerConnection = null;
        }
        if (videoCapturer != null) {
            try { videoCapturer.stopCapture(); } catch (Exception ignored) { }
            try { videoCapturer.dispose(); } catch (Exception ignored) { }
            videoCapturer = null;
        }
        if (localVideoTrack != null) { localVideoTrack.dispose(); localVideoTrack = null; }
        if (localAudioTrack != null) { localAudioTrack.dispose(); localAudioTrack = null; }
        if (videoSource != null) { videoSource.dispose(); videoSource = null; }
        if (audioSource != null) { audioSource.dispose(); audioSource = null; }
        if (surfaceTextureHelper != null) {
            surfaceTextureHelper.dispose();
            surfaceTextureHelper = null;
        }
        if (video) {
            try { remoteRenderer.release(); } catch (Exception ignored) { }
            try { localRenderer.release(); } catch (Exception ignored) { }
        }
        if (factory != null) { factory.dispose(); factory = null; }
        if (eglBase != null) { eglBase.release(); eglBase = null; }
        if (audioManager != null) {
            audioManager.setSpeakerphoneOn(previousSpeakerOn);
            audioManager.setMode(previousAudioMode);
            audioManager = null;
        }
    }

    @Override
    protected void onDestroy() {
        // Sem gravar status aqui: quem encerra é endCall()/o outro lado.
        // Se o sistema matar a tela no meio, o outro lado vê o timeout
        // (chamando) ou a conexão cair (conectado).
        ending = true;
        cleanup();
        super.onDestroy();
    }

    /** SdpObserver só com os callbacks de set; o resto é ignorado. */
    private abstract static class SimpleSdpObserver implements SdpObserver {
        @Override public void onCreateSuccess(SessionDescription description) { }
        @Override public void onCreateFailure(String error) { }
    }
}
