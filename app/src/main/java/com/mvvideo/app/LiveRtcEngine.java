package com.mvvideo.app;

import android.app.Activity;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.widget.FrameLayout;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Motor da live (Marco): o Firebase NAO manda o video, ele e so
 * o mensageiro.
 *
 * - Firestore liveSessions/{dono}: aviso "tem live no ar"
 *   (liveId, usuario, status ao_vivo, canal) + sinalizacao
 *   WebRTC (offer/answer/ICE) em peers/{espectador}.
 * - Video e som: WebRTC (lib GetStream ja no projeto, a mesma
 *   da chamada 1-1 do Acesso Privado), direto do celular do
 *   dono para cada espectador, sem chave e sem servidor de
 *   live inventado. So STUN publico, igual a chamada.
 *
 * Limite honesto do P2P: cada espectador e uma conexao a mais
 * saindo do celular do dono (upload). Por isso o teto de
 * espectadores simultaneos abaixo; passar disso pede servidor
 * de live (SFU: LiveKit/Agora) com chave/conta propria — o
 * canal/liveId ja ficam gravados para essa troca depois.
 */
final class LiveRtcEngine {
    interface Callback {
        void onStatus(String message);
        void onConnected();
    }

    static final int MAX_VIEWERS = 12;
    static final String ENGINE = "webrtc-getstream";

    private final Activity activity;
    private final Callback callback;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final FirebaseFirestore db =
            FirebaseFirestore.getInstance();

    private boolean hostMode;
    private boolean stopped;
    private String hostUid = "";
    private String myUid = "";
    private String liveId = "";
    private String channel = "";

    private EglBase eglBase;
    private PeerConnectionFactory factory;
    private SurfaceViewRenderer renderer;
    private FrameLayout container;
    private VideoCapturer capturer;
    private SurfaceTextureHelper surfaceHelper;
    private VideoSource videoSource;
    private AudioSource audioSource;
    private VideoTrack localVideoTrack;
    private AudioTrack localAudioTrack;
    private VideoTrack remoteVideoTrack;
    private AudioManager audioManager;
    private int previousAudioMode = AudioManager.MODE_NORMAL;
    private boolean previousSpeakerOn;

    // Dono: uma PeerConnection por espectador.
    private final Map<String, Peer> peers = new HashMap<>();
    private ListenerRegistration peersListener;
    // Espectador: a unica conexao com o dono.
    private Peer viewerPeer;
    private ListenerRegistration peerDocListener;
    private boolean viewerConnected;

    private static final class Peer {
        PeerConnection pc;
        boolean remoteSet;
        boolean offerWritten;
        long attemptAt;
        final List<IceCandidate> pendingRemote = new ArrayList<>();
        final Set<String> seenCandidates = new HashSet<>();
        ListenerRegistration candidatesListener;
        ListenerRegistration docListener;
    }

    LiveRtcEngine(Activity activity, Callback callback) {
        this.activity = activity;
        this.callback = callback;
    }

    // ------------------------------------------------------ dono

    void startHost(FrameLayout container, String hostUid,
                   String liveId, String channel) {
        this.container = container;
        this.hostUid = hostUid;
        this.myUid = hostUid;
        this.liveId = liveId;
        this.channel = channel;
        hostMode = true;
        try {
            setupFactoryAndRenderer(true);
            startLocalCapture();
            listenForViewers();
            status("🔴 Ao vivo — câmera e som transmitindo. "
                    + "Quem entrar vê e ouve você.");
        } catch (Exception e) {
            status("Não consegui ligar o motor da live neste "
                    + "celular. Feche e tente de novo.");
        }
    }

    void setPaused(boolean paused) {
        if (!hostMode || stopped) return;
        if (localVideoTrack != null) {
            localVideoTrack.setEnabled(!paused);
        }
        if (localAudioTrack != null) {
            localAudioTrack.setEnabled(!paused);
        }
        if (capturer != null) {
            try {
                if (paused) capturer.stopCapture();
                else capturer.startCapture(720, 1280, 24);
            } catch (Exception ignored) { }
        }
    }

    private void listenForViewers() {
        peersListener = sessionRef().collection("peers")
                .whereEqualTo("liveId", liveId)
                .limit(50)
                .addSnapshotListener((snap, error) -> {
                    if (stopped || snap == null) return;
                    for (com.google.firebase.firestore
                            .QueryDocumentSnapshot doc : snap) {
                        String viewerUid = doc.getId();
                        String peerStatus = doc.getString("status");
                        if ("saiu".equals(peerStatus)
                                || "encerrada".equals(peerStatus)) {
                            closePeer(viewerUid);
                            continue;
                        }
                        Peer existing = peers.get(viewerUid);
                        if (existing != null) {
                            // Espectador saiu e voltou: pedido
                            // novo (aguardando) depois de uma
                            // offer antiga = conexao nova.
                            if ("aguardando_offer".equals(peerStatus)
                                    && existing.offerWritten) {
                                closePeer(viewerUid);
                            } else {
                                continue;
                            }
                        }
                        if (peers.size() >= MAX_VIEWERS) {
                            Map<String, Object> full =
                                    new HashMap<>();
                            full.put("status", "lotada");
                            full.put("updatedAt",
                                    System.currentTimeMillis());
                            doc.getReference().set(full,
                                    SetOptions.merge());
                            continue;
                        }
                        Long attempt = doc.getLong("attemptAt");
                        createHostPeer(viewerUid,
                                attempt == null ? 0L : attempt);
                    }
                });
    }

    private void createHostPeer(String viewerUid,
                                long attemptAt) {
        Peer peer = new Peer();
        peer.attemptAt = attemptAt;
        peers.put(viewerUid, peer);
        peer.pc = newPeerConnection(viewerUid, peer, true);
        if (peer.pc == null) {
            peers.remove(viewerUid);
            return;
        }
        if (localAudioTrack != null) {
            peer.pc.addTrack(localAudioTrack,
                    Collections.singletonList("live"));
        }
        if (localVideoTrack != null) {
            peer.pc.addTrack(localVideoTrack,
                    Collections.singletonList("live"));
        }
        listenCandidates(viewerUid, peer, "viewer");
        peer.docListener = peerRef(viewerUid)
                .addSnapshotListener((doc, error) -> {
                    if (stopped || doc == null || !doc.exists()) {
                        return;
                    }
                    String answer = doc.getString("answerSdp");
                    if (answer != null && !answer.isEmpty()
                            && !peer.remoteSet) {
                        peer.pc.setRemoteDescription(
                                new SimpleSdpObserver() {
                            @Override public void onSetSuccess() {
                                peer.remoteSet = true;
                                flushPending(peer);
                            }
                        }, new SessionDescription(
                                SessionDescription.Type.ANSWER,
                                answer));
                    }
                });
        peer.pc.createOffer(new SimpleSdpObserver() {
            @Override public void onCreateSuccess(
                    SessionDescription offer) {
                peer.pc.setLocalDescription(
                        new SimpleSdpObserver() {
                    @Override public void onSetSuccess() {
                        Map<String, Object> data = new HashMap<>();
                        data.put("offerSdp", offer.description);
                        data.put("status", "offer_enviada");
                        data.put("engine", ENGINE);
                        data.put("channel", channel);
                        data.put("updatedAt",
                                System.currentTimeMillis());
                        peerRef(viewerUid).set(data,
                                SetOptions.merge());
                        peer.offerWritten = true;
                    }
                }, offer);
            }
        }, sdpConstraints());
    }

    // ------------------------------------------------ espectador

    void startViewer(FrameLayout container, String hostUid,
                     String viewerUid, String username,
                     String liveId, String channel) {
        this.container = container;
        this.hostUid = hostUid;
        this.myUid = viewerUid;
        this.liveId = liveId;
        this.channel = channel;
        hostMode = false;
        try {
            setupFactoryAndRenderer(false);
            viewerPeer = new Peer();
            viewerPeer.attemptAt = System.currentTimeMillis();
            viewerPeer.pc = newPeerConnection(viewerUid,
                    viewerPeer, false);
            if (viewerPeer.pc == null) {
                status("Não consegui abrir o player da live "
                        + "neste celular.");
                return;
            }
            listenCandidates(viewerUid, viewerPeer, "host");
            // Pedido de entrada: o dono escuta peers/ e responde
            // com a offer. Firebase so leva o recado.
            Map<String, Object> data = new HashMap<>();
            data.put("viewerUid", viewerUid);
            data.put("username", username == null ? "" : username);
            data.put("liveId", liveId);
            data.put("channel", channel);
            data.put("engine", ENGINE);
            data.put("status", "aguardando_offer");
            data.put("offerSdp", "");
            data.put("answerSdp", "");
            data.put("attemptAt", viewerPeer.attemptAt);
            data.put("createdAt", viewerPeer.attemptAt);
            data.put("updatedAt", viewerPeer.attemptAt);
            peerRef(viewerUid).set(data);
            status("Entrando na live… conectando o vídeo.");
            peerDocListener = peerRef(viewerUid)
                    .addSnapshotListener((doc, error) -> {
                        if (stopped || doc == null
                                || !doc.exists()) return;
                        String peerStatus =
                                doc.getString("status");
                        if ("lotada".equals(peerStatus)) {
                            status("Live lotada neste momento. "
                                    + "Tente de novo daqui a pouco.");
                            return;
                        }
                        String offer = doc.getString("offerSdp");
                        if (offer == null || offer.isEmpty()
                                || viewerPeer.remoteSet) return;
                        viewerPeer.pc.setRemoteDescription(
                                new SimpleSdpObserver() {
                            @Override public void onSetSuccess() {
                                viewerPeer.remoteSet = true;
                                flushPending(viewerPeer);
                                createViewerAnswer(viewerUid);
                            }
                        }, new SessionDescription(
                                SessionDescription.Type.OFFER,
                                offer));
                    });
        } catch (Exception e) {
            status("Não consegui abrir o player da live "
                    + "neste celular.");
        }
    }

    private void createViewerAnswer(String viewerUid) {
        viewerPeer.pc.createAnswer(new SimpleSdpObserver() {
            @Override public void onCreateSuccess(
                    SessionDescription answer) {
                viewerPeer.pc.setLocalDescription(
                        new SimpleSdpObserver() {
                    @Override public void onSetSuccess() {
                        Map<String, Object> data = new HashMap<>();
                        data.put("answerSdp", answer.description);
                        data.put("status", "conectando");
                        data.put("updatedAt",
                                System.currentTimeMillis());
                        peerRef(viewerUid).set(data,
                                SetOptions.merge());
                    }
                }, answer);
            }
        }, sdpConstraints());
    }

    // ----------------------------------------------------- comum

    private DocumentReference sessionRef() {
        return db.collection("liveSessions").document(hostUid);
    }

    private DocumentReference peerRef(String viewerUid) {
        return sessionRef().collection("peers")
                .document(viewerUid);
    }

    private void setupFactoryAndRenderer(boolean mirror) {
        PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions
                        .builder(activity)
                        .createInitializationOptions());
        eglBase = EglBase.create();
        factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(
                        new DefaultVideoEncoderFactory(
                                eglBase.getEglBaseContext(),
                                true, true))
                .setVideoDecoderFactory(
                        new DefaultVideoDecoderFactory(
                                eglBase.getEglBaseContext()))
                .createPeerConnectionFactory();
        renderer = new SurfaceViewRenderer(activity);
        renderer.init(eglBase.getEglBaseContext(), null);
        renderer.setMirror(mirror);
        renderer.setScalingType(
                org.webrtc.RendererCommon.ScalingType
                        .SCALE_ASPECT_FILL);
        container.removeAllViews();
        container.addView(renderer,
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
        audioManager = (AudioManager) activity
                .getSystemService(Activity.AUDIO_SERVICE);
        if (audioManager != null) {
            previousAudioMode = audioManager.getMode();
            previousSpeakerOn =
                    audioManager.isSpeakerphoneOn();
            audioManager.setMode(
                    AudioManager.MODE_IN_COMMUNICATION);
            audioManager.setSpeakerphoneOn(true);
        }
    }

    private void startLocalCapture() {
        audioSource = factory.createAudioSource(
                new MediaConstraints());
        localAudioTrack = factory.createAudioTrack(
                "liveAudio", audioSource);
        localAudioTrack.setEnabled(true);

        Camera2Enumerator enumerator =
                new Camera2Enumerator(activity);
        String chosen = null;
        for (String name : enumerator.getDeviceNames()) {
            if (enumerator.isFrontFacing(name)) {
                chosen = name;
                break;
            }
            if (chosen == null) chosen = name;
        }
        if (chosen == null) {
            throw new IllegalStateException("sem camera");
        }
        renderer.setMirror(enumerator.isFrontFacing(chosen));
        capturer = enumerator.createCapturer(chosen, null);
        surfaceHelper = SurfaceTextureHelper.create(
                "LiveCaptureThread",
                eglBase.getEglBaseContext());
        videoSource = factory.createVideoSource(
                capturer.isScreencast());
        capturer.initialize(surfaceHelper, activity,
                videoSource.getCapturerObserver());
        capturer.startCapture(720, 1280, 24);
        localVideoTrack = factory.createVideoTrack(
                "liveVideo", videoSource);
        localVideoTrack.setEnabled(true);
        localVideoTrack.addSink(renderer);
    }

    private PeerConnection newPeerConnection(String viewerUid,
                                             Peer peer,
                                             boolean host) {
        PeerConnection.IceServer stun = PeerConnection.IceServer
                .builder("stun:stun.l.google.com:19302")
                .createIceServer();
        PeerConnection.RTCConfiguration config =
                new PeerConnection.RTCConfiguration(
                        Collections.singletonList(stun));
        config.sdpSemantics =
                PeerConnection.SdpSemantics.UNIFIED_PLAN;
        return factory.createPeerConnection(config,
                new PeerConnection.Observer() {
            @Override public void onSignalingChange(
                    PeerConnection.SignalingState state) { }
            @Override public void onIceConnectionChange(
                    PeerConnection.IceConnectionState state) {
                if (state == PeerConnection.IceConnectionState
                        .CONNECTED
                        || state == PeerConnection
                                .IceConnectionState.COMPLETED) {
                    main.post(() -> {
                        if (stopped) return;
                        if (!host && !viewerConnected) {
                            viewerConnected = true;
                            status("🔴 Você está assistindo "
                                    + "a live.");
                            if (callback != null) {
                                callback.onConnected();
                            }
                        }
                    });
                } else if (state == PeerConnection
                        .IceConnectionState.FAILED) {
                    main.post(() -> {
                        if (stopped) return;
                        if (host) {
                            closePeer(viewerUid);
                        } else {
                            status("A live não conectou nesta "
                                    + "rede. Saia e entre de "
                                    + "novo, de preferência "
                                    + "no Wi-Fi.");
                        }
                    });
                } else if (state == PeerConnection
                        .IceConnectionState.DISCONNECTED
                        && !host) {
                    main.post(() -> {
                        if (!stopped) {
                            status("Conexão da live instável…");
                        }
                    });
                }
            }
            @Override public void onIceConnectionReceivingChange(
                    boolean receiving) { }
            @Override public void onIceGatheringChange(
                    PeerConnection.IceGatheringState state) { }
            @Override public void onIceCandidate(
                    IceCandidate candidate) {
                if (stopped) return;
                Map<String, Object> data = new HashMap<>();
                data.put("fromUid", myUid);
                data.put("role", host ? "host" : "viewer");
                data.put("liveId", liveId);
                data.put("attemptAt", peer.attemptAt);
                data.put("candidate", candidate.sdp);
                data.put("sdpMid", candidate.sdpMid);
                data.put("sdpMLineIndex",
                        (long) candidate.sdpMLineIndex);
                data.put("createdAt",
                        System.currentTimeMillis());
                peerRef(viewerUid).collection("candidates")
                        .add(data);
            }
            @Override public void onIceCandidatesRemoved(
                    IceCandidate[] candidates) { }
            @Override public void onAddStream(
                    MediaStream stream) { }
            @Override public void onRemoveStream(
                    MediaStream stream) { }
            @Override public void onDataChannel(
                    DataChannel channel) { }
            @Override public void onRenegotiationNeeded() { }
            @Override public void onAddTrack(
                    RtpReceiver receiver,
                    MediaStream[] streams) {
                attachRemoteTrack(receiver.track());
            }
            @Override public void onTrack(
                    RtpTransceiver transceiver) {
                attachRemoteTrack(
                        transceiver.getReceiver().track());
            }
        });
    }

    private void attachRemoteTrack(MediaStreamTrack track) {
        if (hostMode || track == null
                || !MediaStreamTrack.VIDEO_TRACK_KIND
                        .equals(track.kind())) return;
        main.post(() -> {
            if (stopped || renderer == null) return;
            if (remoteVideoTrack == track) return;
            if (remoteVideoTrack != null) {
                remoteVideoTrack.removeSink(renderer);
            }
            remoteVideoTrack = (VideoTrack) track;
            remoteVideoTrack.addSink(renderer);
        });
    }

    private void listenCandidates(String viewerUid, Peer peer,
                                  String wantedRole) {
        peer.candidatesListener = peerRef(viewerUid)
                .collection("candidates")
                .whereEqualTo("liveId", liveId)
                .limit(100)
                .addSnapshotListener((snap, error) -> {
                    if (stopped || snap == null) return;
                    for (com.google.firebase.firestore
                            .QueryDocumentSnapshot doc : snap) {
                        if (!peer.seenCandidates
                                .add(doc.getId())) continue;
                        if (!wantedRole.equals(
                                doc.getString("role"))) {
                            continue;
                        }
                        // ICE de tentativa antiga (saiu e
                        // voltou) nao entra na conexao nova.
                        Long attempt = doc.getLong("attemptAt");
                        if (peer.attemptAt > 0
                                && (attempt == null
                                || attempt != peer.attemptAt)) {
                            continue;
                        }
                        String candidate =
                                doc.getString("candidate");
                        if (candidate == null
                                || candidate.isEmpty()) {
                            continue;
                        }
                        Long index =
                                doc.getLong("sdpMLineIndex");
                        IceCandidate ice = new IceCandidate(
                                doc.getString("sdpMid"),
                                index == null ? 0
                                        : index.intValue(),
                                candidate);
                        if (peer.remoteSet && peer.pc != null) {
                            peer.pc.addIceCandidate(ice);
                        } else {
                            peer.pendingRemote.add(ice);
                        }
                    }
                });
    }

    private void flushPending(Peer peer) {
        if (peer.pc == null) return;
        for (IceCandidate ice : peer.pendingRemote) {
            peer.pc.addIceCandidate(ice);
        }
        peer.pendingRemote.clear();
    }

    private MediaConstraints sdpConstraints() {
        MediaConstraints constraints = new MediaConstraints();
        constraints.mandatory.add(
                new MediaConstraints.KeyValuePair(
                        "OfferToReceiveAudio", "true"));
        constraints.mandatory.add(
                new MediaConstraints.KeyValuePair(
                        "OfferToReceiveVideo", "true"));
        return constraints;
    }

    private void closePeer(String viewerUid) {
        Peer peer = peers.remove(viewerUid);
        if (peer == null) return;
        if (peer.candidatesListener != null) {
            peer.candidatesListener.remove();
        }
        if (peer.docListener != null) {
            peer.docListener.remove();
        }
        if (peer.pc != null) {
            try { peer.pc.close(); } catch (Exception ignored) { }
            try { peer.pc.dispose(); }
            catch (Exception ignored) { }
        }
    }

    private void status(String message) {
        main.post(() -> {
            if (callback != null) callback.onStatus(message);
        });
    }

    /** Terminar a live / sair dela: desliga tudo, uma vez. */
    void stop() {
        if (stopped) return;
        stopped = true;
        if (!hostMode && !myUid.isEmpty()
                && !hostUid.isEmpty()) {
            Map<String, Object> data = new HashMap<>();
            data.put("status", "saiu");
            data.put("updatedAt", System.currentTimeMillis());
            try {
                peerRef(myUid).set(data, SetOptions.merge());
            } catch (Exception ignored) { }
        }
        if (peersListener != null) peersListener.remove();
        if (peerDocListener != null) peerDocListener.remove();
        peersListener = null;
        peerDocListener = null;
        for (String viewerUid
                : new ArrayList<>(peers.keySet())) {
            closePeer(viewerUid);
        }
        if (viewerPeer != null) {
            if (viewerPeer.candidatesListener != null) {
                viewerPeer.candidatesListener.remove();
            }
            if (viewerPeer.pc != null) {
                try { viewerPeer.pc.close(); }
                catch (Exception ignored) { }
                try { viewerPeer.pc.dispose(); }
                catch (Exception ignored) { }
            }
            viewerPeer = null;
        }
        if (remoteVideoTrack != null && renderer != null) {
            try { remoteVideoTrack.removeSink(renderer); }
            catch (Exception ignored) { }
            remoteVideoTrack = null;
        }
        if (localVideoTrack != null && renderer != null) {
            try { localVideoTrack.removeSink(renderer); }
            catch (Exception ignored) { }
        }
        if (capturer != null) {
            try { capturer.stopCapture(); }
            catch (Exception ignored) { }
            try { capturer.dispose(); }
            catch (Exception ignored) { }
            capturer = null;
        }
        if (localVideoTrack != null) {
            localVideoTrack.dispose();
            localVideoTrack = null;
        }
        if (localAudioTrack != null) {
            localAudioTrack.dispose();
            localAudioTrack = null;
        }
        if (videoSource != null) {
            videoSource.dispose();
            videoSource = null;
        }
        if (audioSource != null) {
            audioSource.dispose();
            audioSource = null;
        }
        if (surfaceHelper != null) {
            surfaceHelper.dispose();
            surfaceHelper = null;
        }
        if (renderer != null) {
            try { renderer.release(); }
            catch (Exception ignored) { }
            if (container != null) {
                container.removeView(renderer);
            }
            renderer = null;
        }
        if (factory != null) {
            factory.dispose();
            factory = null;
        }
        if (eglBase != null) {
            eglBase.release();
            eglBase = null;
        }
        if (audioManager != null) {
            audioManager.setSpeakerphoneOn(previousSpeakerOn);
            audioManager.setMode(previousAudioMode);
            audioManager = null;
        }
    }

    private abstract static class SimpleSdpObserver
            implements SdpObserver {
        @Override public void onCreateSuccess(
                SessionDescription description) { }
        @Override public void onCreateFailure(String error) { }
        @Override public void onSetSuccess() { }
        @Override public void onSetFailure(String error) { }
    }
}
