package com.mvvideo.app;

import android.content.Context;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.VideoView;

import org.videolan.libvlc.IVLCVout;
import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;

/**
 * Multi Engine Player Fallback Router (0.47.80, Marco).
 *
 * Um gerente unico manda nos socorristas, UM DE CADA VEZ:
 *   1. Media3/ExoPlayer  - principal, dono da tela no
 *      MainActivity (o rei, tenta primeiro);
 *   2. libVLC            - reserva 1, empacotado nesta versao;
 *   3. libmpv            - reserva 2, adaptador pronto abaixo,
 *      mas NAO empacotado: o AAR disponivel exige minSdk 26
 *      (o app e minSdk 24), traz wrapper Kotlin/coroutines e
 *      e GPL-3.0-or-later (FFmpeg), o que obriga mostrar
 *      licencas e oferecer o codigo-fonte. So entra com
 *      decisao expressa de licenca + subir o minSdk ou
 *      flavor/split proprio;
 *   4. MediaPlayer       - ultimo socorro do aparelho, sem
 *      peso nenhum, se os de cima nao resolverem.
 *
 * Regras do gerente:
 * - nunca dois motores tocando/baixando o mesmo video juntos:
 *   o anterior e desligado (stop/release e view removida)
 *   ANTES de o proximo ligar;
 * - a troca retoma perto do mesmo ponto e na mesma
 *   velocidade escolhida pelo desenvolvedor;
 * - evento atrasado de motor ja desligado e ignorado
 *   (geracao da sessao);
 * - vigia de partida e de travada: nao tocou no prazo ou
 *   parou de andar, desliga e chama o proximo socorrista;
 * - quando o MainActivity entrega um arquivo ja completo no
 *   cache do Media3, o socorrista toca esse arquivo e nao
 *   baixa o video de novo.
 */
final class MultiEnginePlayerRouter {

    enum Engine {
        MEDIA3,
        LIBVLC,
        LIBMPV,
        ANDROID_MEDIA_PLAYER
    }

    interface Listener {
        void onPlaying(Engine engine);

        void onEnded(Engine engine);

        /** Todos os socorristas possiveis falharam. */
        void onAllFailed(String reason);
    }

    private final Context context;
    private final Handler handler =
            new Handler(Looper.getMainLooper());
    // ANR (Marco): criar/liberar motor nativo (libVLC/libmpv)
    // pode demorar segundos e NUNCA roda na thread principal.
    // Um executor so, em fila: o motor velho termina de soltar
    // antes de o novo nascer, sem dois motores juntos.
    private static final java.util.concurrent.ExecutorService
            ENGINE_EXECUTOR =
            java.util.concurrent.Executors
                    .newSingleThreadExecutor(runnable -> {
                        Thread thread = new Thread(runnable,
                                "vialaxia-engine");
                        thread.setDaemon(true);
                        return thread;
                    });

    private Listener listener;
    private FrameLayout page;
    private String uri = "";
    private long resumeMs;
    private float speed = 1f;
    private boolean slowNetwork;
    private boolean userPaused;

    private Engine activeEngine;
    private View activeView;
    private int generation;
    private boolean playingNotified;
    private long startedAtMs;
    private long lastPositionMs = -1L;
    private long lastAdvanceAtMs;

    // libVLC (reserva 1)
    private LibVLC libVlc;
    private org.videolan.libvlc.MediaPlayer vlcPlayer;

    // libmpv (reserva 2, opcional por reflexao: sem a
    // dependencia no APK ele simplesmente nao esta disponivel
    // e o gerente pula para o ultimo socorro, sem quebrar).
    private Object mpvPlayer;
    private SurfaceHolder.Callback mpvSurfaceCallback;

    // MediaPlayer/VideoView (ultimo socorro)
    private VideoView videoView;

    MultiEnginePlayerRouter(Context context) {
        this.context = context;
    }

    boolean isActive() {
        return activeEngine != null;
    }

    Engine activeEngine() {
        return activeEngine;
    }

    boolean isPlaying() {
        try {
            if (activeEngine == Engine.LIBVLC
                    && vlcPlayer != null) {
                return vlcPlayer.isPlaying();
            }
            if (activeEngine == Engine.LIBMPV) {
                return mpvBooleanProperty("pause") == Boolean.FALSE
                        && positionMs() > 0L;
            }
            if (activeEngine == Engine.ANDROID_MEDIA_PLAYER
                    && videoView != null) {
                return videoView.isPlaying();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    long positionMs() {
        try {
            if (activeEngine == Engine.LIBVLC
                    && vlcPlayer != null) {
                return Math.max(0L, vlcPlayer.getTime());
            }
            if (activeEngine == Engine.LIBMPV) {
                Double seconds = mpvDoubleProperty("time-pos");
                return seconds == null ? 0L
                        : Math.max(0L, Math.round(seconds * 1000.0));
            }
            if (activeEngine == Engine.ANDROID_MEDIA_PLAYER
                    && videoView != null) {
                return Math.max(0L, videoView.getCurrentPosition());
            }
        } catch (Throwable ignored) {
        }
        return 0L;
    }

    /**
     * Liga o primeiro socorrista (libVLC). O Media3 ja foi
     * desligado por quem chamou. Devolve false so se nem a
     * sessao pode comecar; falha de motor anda sozinha para
     * o proximo da fila.
     */
    boolean start(FrameLayout page, String uri, long resumeMs,
            float speed, boolean slowNetwork, Listener listener) {
        if (page == null || uri == null || uri.isEmpty()
                || listener == null) {
            return false;
        }
        release();
        this.page = page;
        this.uri = uri;
        this.resumeMs = Math.max(0L, resumeMs);
        this.speed = speed <= 0f ? 1f : speed;
        this.slowNetwork = slowNetwork;
        this.listener = listener;
        this.userPaused = false;
        startEngine(Engine.LIBVLC);
        return true;
    }

    void pause() {
        userPaused = true;
        try {
            if (activeEngine == Engine.LIBVLC
                    && vlcPlayer != null) {
                vlcPlayer.pause();
            } else if (activeEngine == Engine.LIBMPV) {
                mpvSetPropertyString("pause", "yes");
            } else if (activeEngine
                    == Engine.ANDROID_MEDIA_PLAYER
                    && videoView != null
                    && videoView.isPlaying()) {
                videoView.pause();
            }
        } catch (Throwable ignored) {
        }
    }

    void resume() {
        userPaused = false;
        lastAdvanceAtMs = System.currentTimeMillis();
        try {
            if (activeEngine == Engine.LIBVLC
                    && vlcPlayer != null) {
                vlcPlayer.play();
            } else if (activeEngine == Engine.LIBMPV) {
                mpvSetPropertyString("pause", "no");
            } else if (activeEngine
                    == Engine.ANDROID_MEDIA_PLAYER
                    && videoView != null
                    && !videoView.isPlaying()) {
                videoView.start();
            }
        } catch (Throwable ignored) {
        }
    }

    void setSpeed(float speed) {
        if (speed <= 0f) return;
        this.speed = speed;
        try {
            if (activeEngine == Engine.LIBVLC
                    && vlcPlayer != null) {
                vlcPlayer.setRate(speed);
            } else if (activeEngine == Engine.LIBMPV) {
                mpvSetPropertyDouble("speed", speed);
            }
            // VideoView pega a velocidade ao preparar; trocar
            // no meio exigiria o MediaPlayer interno dele.
        } catch (Throwable ignored) {
        }
    }

    /** Desliga o motor ativo e invalida eventos atrasados. */
    void release() {
        generation++;
        handler.removeCallbacksAndMessages(null);
        releaseActiveEngine();
        listener = null;
        page = null;
        uri = "";
        userPaused = false;
    }

    // -----------------------------------------------------
    // Gerente: ordem, troca e vigia
    // -----------------------------------------------------

    private void startEngine(Engine engine) {
        releaseActiveEngine();
        activeEngine = engine;
        playingNotified = false;
        startedAtMs = System.currentTimeMillis();
        lastAdvanceAtMs = startedAtMs;
        lastPositionMs = -1L;
        final int session = ++generation;
        boolean started;
        try {
            switch (engine) {
                case LIBVLC:
                    started = startLibVlc(session);
                    break;
                case LIBMPV:
                    started = startLibMpv(session);
                    break;
                case ANDROID_MEDIA_PLAYER:
                    started = startAndroidMediaPlayer(session);
                    break;
                default:
                    started = false;
                    break;
            }
        } catch (Throwable failed) {
            started = false;
        }
        if (!started) {
            failCurrent(session, engine + " nao ligou");
            return;
        }
        scheduleWatchdog(session);
    }

    private Engine nextEngine(Engine engine) {
        switch (engine) {
            case LIBVLC:
                return Engine.LIBMPV;
            case LIBMPV:
                return Engine.ANDROID_MEDIA_PLAYER;
            default:
                return null;
        }
    }

    private void failCurrent(int session, String reason) {
        if (session != generation || activeEngine == null) return;
        Engine failed = activeEngine;
        // Retoma o proximo perto de onde este parou.
        long position = positionMs();
        if (position > resumeMs) resumeMs = position;
        // Desliga ANTES de ligar o proximo: nunca dois juntos.
        releaseActiveEngine();
        Engine next = nextEngine(failed);
        if (next == null) {
            Listener current = listener;
            release();
            if (current != null) current.onAllFailed(reason);
            return;
        }
        startEngine(next);
    }

    private void notifyPlaying(int session) {
        if (session != generation || playingNotified
                || activeEngine == null) {
            return;
        }
        playingNotified = true;
        lastAdvanceAtMs = System.currentTimeMillis();
        Listener current = listener;
        if (current != null) current.onPlaying(activeEngine);
    }

    private void notifyEnded(int session) {
        if (session != generation || activeEngine == null) return;
        Engine ended = activeEngine;
        Listener current = listener;
        release();
        if (current != null) current.onEnded(ended);
    }

    private void scheduleWatchdog(int session) {
        handler.postDelayed(() -> {
            if (session != generation || activeEngine == null) {
                return;
            }
            if (!userPaused) {
                long now = System.currentTimeMillis();
                long position = positionMs();
                if (position > lastPositionMs + 200L) {
                    lastPositionMs = position;
                    lastAdvanceAtMs = now;
                    if (position > 0L) notifyPlaying(session);
                }
                long startTimeout = slowNetwork ? 20000L : 12000L;
                long stallTimeout = slowNetwork ? 18000L : 10000L;
                if (!playingNotified
                        && now - startedAtMs >= startTimeout) {
                    failCurrent(session,
                            activeEngine + " nao carregou");
                    return;
                }
                if (playingNotified
                        && now - lastAdvanceAtMs >= stallTimeout
                        && !isNearEnd()) {
                    failCurrent(session,
                            activeEngine + " travou");
                    return;
                }
                if (activeEngine == Engine.LIBMPV
                        && Boolean.TRUE.equals(
                                mpvBooleanProperty("eof-reached"))) {
                    notifyEnded(session);
                    return;
                }
            }
            scheduleWatchdog(session);
        }, 1000L);
    }

    private boolean isNearEnd() {
        try {
            long duration = 0L;
            if (activeEngine == Engine.LIBVLC
                    && vlcPlayer != null) {
                duration = vlcPlayer.getLength();
            } else if (activeEngine == Engine.LIBMPV) {
                Double seconds = mpvDoubleProperty("duration");
                if (seconds != null) {
                    duration = Math.round(seconds * 1000.0);
                }
            } else if (activeEngine
                    == Engine.ANDROID_MEDIA_PLAYER
                    && videoView != null) {
                duration = videoView.getDuration();
            }
            return duration > 0L
                    && positionMs() >= duration - 750L;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void releaseActiveEngine() {
        // libVLC: pausa e desliga a tela aqui (rapido); parar e
        // liberar o nativo vai para segundo plano, porque
        // stop()/release() do libVLC podem segurar a thread
        // principal por segundos (ANR). O motor ja esta mudo e
        // sem tela antes de o proximo ligar: um de cada vez.
        if (vlcPlayer != null || libVlc != null) {
            final org.videolan.libvlc.MediaPlayer oldPlayer =
                    vlcPlayer;
            final LibVLC oldLib = libVlc;
            vlcPlayer = null;
            libVlc = null;
            if (oldPlayer != null) {
                try {
                    oldPlayer.setEventListener(null);
                    oldPlayer.pause();
                    oldPlayer.getVLCVout().detachViews();
                } catch (Throwable ignored) {
                }
            }
            ENGINE_EXECUTOR.execute(() -> {
                if (oldPlayer != null) {
                    try {
                        oldPlayer.stop();
                        oldPlayer.release();
                    } catch (Throwable ignored) {
                    }
                }
                if (oldLib != null) {
                    try {
                        oldLib.release();
                    } catch (Throwable ignored) {
                    }
                }
            });
        }
        // libmpv: solta a superficie aqui, destroi atras.
        if (mpvPlayer != null) {
            final Object oldMpv = mpvPlayer;
            mpvPlayer = null;
            try {
                java.lang.reflect.Method detach = oldMpv
                        .getClass().getMethod("detachSurface");
                detach.invoke(oldMpv);
            } catch (Throwable ignored) {
            }
            ENGINE_EXECUTOR.execute(() -> {
                try {
                    java.lang.reflect.Method destroy = oldMpv
                            .getClass().getMethod("destroy");
                    destroy.invoke(oldMpv);
                } catch (Throwable ignored) {
                }
            });
        }
        mpvSurfaceCallback = null;
        // MediaPlayer/VideoView
        if (videoView != null) {
            try {
                videoView.stopPlayback();
            } catch (Throwable ignored) {
            }
            videoView = null;
        }
        if (activeView != null
                && activeView.getParent() instanceof ViewGroup) {
            ((ViewGroup) activeView.getParent())
                    .removeView(activeView);
        }
        activeView = null;
        activeEngine = null;
    }

    private SurfaceView addSurface() {
        SurfaceView surface = new SurfaceView(context);
        // Toque/deslize continuam do feed (pausar, proximo).
        surface.setClickable(false);
        surface.setFocusable(false);
        page.addView(surface, 0, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        activeView = surface;
        return surface;
    }

    private void cropSurface(SurfaceView surface, int videoWidth,
            int videoHeight) {
        if (surface == null || videoWidth <= 0
                || videoHeight <= 0 || page == null) {
            return;
        }
        surface.post(() -> {
            try {
                int pageWidth = page.getWidth();
                int pageHeight = page.getHeight();
                if (pageWidth <= 0 || pageHeight <= 0) return;
                float scale = Math.max(
                        (float) pageWidth / videoWidth,
                        (float) pageHeight / videoHeight);
                surface.setLayoutParams(new FrameLayout.LayoutParams(
                        Math.round(videoWidth * scale),
                        Math.round(videoHeight * scale),
                        Gravity.CENTER));
            } catch (Throwable ignored) {
            }
        });
    }

    // -----------------------------------------------------
    // Reserva 1: libVLC
    // -----------------------------------------------------

    private boolean startLibVlc(int session) {
        ArrayList<String> options = new ArrayList<>();
        // Cache de rede curto e previsivel para clipe curto:
        // comeca logo, sem baixar o video inteiro antes.
        options.add("--network-caching="
                + (slowNetwork ? 3000 : 1500));
        options.add("--no-drop-late-frames");
        options.add("--no-skip-frames");
        options.add("--avcodec-hw=any");
        // ANR (Marco): nascer o libVLC (biblioteca nativa
        // grande) fora da thread principal. A tela entra
        // depois, ja com o motor pronto; se a pessoa deslizou
        // ou o gerente trocou de motor no meio, o motor recem-
        // nascido e solto atras sem nunca aparecer.
        final String startUri = uri;
        final long startResumeMs = resumeMs;
        final float startSpeed = speed;
        final boolean startSlow = slowNetwork;
        ENGINE_EXECUTOR.execute(() -> {
            LibVLC createdLib = null;
            org.videolan.libvlc.MediaPlayer createdPlayer = null;
            try {
                createdLib = new LibVLC(
                        context.getApplicationContext(), options);
                createdPlayer = new org.videolan.libvlc
                        .MediaPlayer(createdLib);
            } catch (Throwable failed) {
                final LibVLC failedLib = createdLib;
                final org.videolan.libvlc.MediaPlayer failedPlayer =
                        createdPlayer;
                if (failedPlayer != null) {
                    try { failedPlayer.release(); }
                    catch (Throwable ignored) { }
                }
                if (failedLib != null) {
                    try { failedLib.release(); }
                    catch (Throwable ignored) { }
                }
                handler.post(() -> failCurrent(session,
                        "libVLC nao ligou"));
                return;
            }
            final LibVLC readyLib = createdLib;
            final org.videolan.libvlc.MediaPlayer readyPlayer =
                    createdPlayer;
            handler.post(() -> {
                if (session != generation
                        || activeEngine != Engine.LIBVLC
                        || page == null) {
                    ENGINE_EXECUTOR.execute(() -> {
                        try { readyPlayer.release(); }
                        catch (Throwable ignored) { }
                        try { readyLib.release(); }
                        catch (Throwable ignored) { }
                    });
                    return;
                }
                libVlc = readyLib;
                vlcPlayer = readyPlayer;
                attachLibVlc(session, startUri, startResumeMs,
                        startSpeed, startSlow);
            });
        });
        return true;
    }

    // Liga o libVLC ja criado a tela (thread principal, so
    // view/eventos/play: o trabalho pesado ja foi atras).
    private void attachLibVlc(int session, String startUri,
            long startResumeMs, float startSpeed,
            boolean startSlow) {
        SurfaceView surface = addSurface();

        vlcPlayer.setEventListener(event -> handler.post(() -> {
            if (session != generation
                    || activeEngine != Engine.LIBVLC) {
                return;
            }
            switch (event.type) {
                case org.videolan.libvlc.MediaPlayer.Event.Playing:
                    notifyPlaying(session);
                    break;
                case org.videolan.libvlc.MediaPlayer.Event.EndReached:
                    notifyEnded(session);
                    break;
                case org.videolan.libvlc.MediaPlayer.Event
                        .EncounteredError:
                    failCurrent(session, "libVLC deu erro");
                    break;
                default:
                    break;
            }
        }));

        IVLCVout vout = vlcPlayer.getVLCVout();
        vout.setVideoView(surface);
        int width = page.getWidth();
        int height = page.getHeight();
        if (width > 0 && height > 0) {
            vout.setWindowSize(width, height);
        }
        vout.addCallback(new IVLCVout.Callback() {
            @Override
            public void onNewLayout(IVLCVout vlcVout, int width,
                    int height, int visibleWidth,
                    int visibleHeight, int sarNum, int sarDen) {
                if (session == generation) {
                    cropSurface(surface, visibleWidth > 0
                            ? visibleWidth : width,
                            visibleHeight > 0
                                    ? visibleHeight : height);
                }
            }

            @Override
            public void onSurfacesCreated(IVLCVout vlcVout) {
            }

            @Override
            public void onSurfacesDestroyed(IVLCVout vlcVout) {
            }
        });
        vout.attachViews();

        Media media = new Media(libVlc, Uri.parse(startUri));
        try {
            media.setHWDecoderEnabled(true, false);
            media.addOption(":network-caching="
                    + (startSlow ? 3000 : 1500));
            if (startResumeMs > 1000L) {
                media.addOption(":start-time="
                        + (startResumeMs / 1000L));
            }
            vlcPlayer.setMedia(media);
        } finally {
            media.release();
        }
        vlcPlayer.setRate(speed);
        if (!userPaused) vlcPlayer.play();
    }

    // -----------------------------------------------------
    // Reserva 2: libmpv (adaptador opcional)
    //
    // So liga se TODAS estas condicoes forem verdadeiras:
    // Android 8+ (API 26, minimo do AAR), a dependencia
    // estiver no APK e a licenca GPL-3 tiver sido aceita
    // com licencas/fonte oferecidos. Hoje a dependencia nao
    // esta no build, entao o gerente pula esta etapa.
    // -----------------------------------------------------

    static boolean isLibMpvPackaged() {
        if (Build.VERSION.SDK_INT < 26) return false;
        try {
            Class.forName("dev.jdtech.mpv.MPVLib");
            return true;
        } catch (Throwable absent) {
            return false;
        }
    }

    private boolean startLibMpv(int session) {
        if (!isLibMpvPackaged()) return false;
        // content:// nao e caminho que o mpv abra sozinho.
        if (uri.startsWith("content://")) return false;
        Object created = createMpv();
        if (created == null) return false;
        mpvPlayer = created;
        mpvSetOptionString("gpu-context", "android");
        mpvSetOptionString("hwdec", "mediacodec");
        mpvSetOptionString("vo", "gpu");
        mpvSetOptionString("force-window", "yes");
        mpvSetOptionString("keep-open", "no");
        mpvSetOptionString("cache", "yes");
        mpvSetOptionString("demuxer-max-bytes",
                slowNetwork ? "16MiB" : "32MiB");
        mpvSetOptionString("network-timeout", "8");
        invokeMpv("init");
        addMpvObserver(session);

        SurfaceView surface = addSurface();
        final boolean[] loaded = {false};
        mpvSurfaceCallback = new SurfaceHolder.Callback() {
            @Override
            public void surfaceCreated(SurfaceHolder holder) {
                if (session != generation
                        || activeEngine != Engine.LIBMPV) {
                    return;
                }
                try {
                    invokeMpv("attachSurface", holder.getSurface());
                    mpvSetOptionString("force-window", "yes");
                    mpvSetOptionString("vo", "gpu");
                    if (!loaded[0]) {
                        loaded[0] = true;
                        mpvCommand("loadfile", uri);
                        if (resumeMs > 1000L) {
                            mpvCommand("seek",
                                    String.valueOf(resumeMs / 1000L),
                                    "absolute");
                        }
                        mpvSetPropertyDouble("speed", speed);
                        mpvSetPropertyString("pause",
                                userPaused ? "yes" : "no");
                    }
                } catch (Throwable failed) {
                    failCurrent(session, "libmpv nao ligou");
                }
            }

            @Override
            public void surfaceChanged(SurfaceHolder holder,
                    int format, int width, int height) {
            }

            @Override
            public void surfaceDestroyed(SurfaceHolder holder) {
                if (session == generation
                        && activeEngine == Engine.LIBMPV) {
                    try {
                        invokeMpv("detachSurface");
                    } catch (Throwable ignored) {
                    }
                }
            }
        };
        surface.getHolder().addCallback(mpvSurfaceCallback);
        if (surface.getHolder().getSurface() != null
                && surface.getHolder().getSurface().isValid()) {
            mpvSurfaceCallback.surfaceCreated(surface.getHolder());
        }
        return true;
    }

    private Object createMpv() {
        try {
            Class<?> type = Class.forName("dev.jdtech.mpv.MPVLib");
            // MPVLib.create(context) do wrapper Kotlin: pode
            // estar como metodo estatico (@JvmStatic) ou no
            // Companion. Tenta os dois, sem travar se mudar.
            try {
                Method create = type.getMethod("create",
                        Context.class);
                return create.invoke(null, context.getApplicationContext());
            } catch (NoSuchMethodException notStatic) {
                Field companionField = type.getField("Companion");
                Object companion = companionField.get(null);
                Method create = companion.getClass()
                        .getMethod("create", Context.class);
                return create.invoke(companion, context.getApplicationContext());
            }
        } catch (Throwable failed) {
            return null;
        }
    }

    private void addMpvObserver(int session) {
        try {
            Class<?> observerType = Class.forName(
                    "dev.jdtech.mpv.MPVLib$EventObserver");
            Object observer = Proxy.newProxyInstance(
                    observerType.getClassLoader(),
                    new Class<?>[]{observerType},
                    (proxy, method, args) -> {
                        handler.post(() -> {
                            if (session != generation
                                    || activeEngine
                                            != Engine.LIBMPV) {
                                return;
                            }
                            // IDs do mpv: 8=file-loaded,
                            // 20=playback-restart, 7=end-file.
                            if (args != null && args.length == 1
                                    && args[0] instanceof Number) {
                                int event = ((Number) args[0])
                                        .intValue();
                                if (event == 8 || event == 20) {
                                    notifyPlaying(session);
                                } else if (event == 7
                                        && isNearEnd()) {
                                    notifyEnded(session);
                                }
                            }
                        });
                        return null;
                    });
            invokeMpv("addObserver", observer);
        } catch (Throwable optional) {
            // Sem observador, o vigia por posicao/eof cobre.
        }
    }

    private Object invokeMpv(String name, Object... args)
            throws Exception {
        if (mpvPlayer == null) return null;
        Method method = findMethod(mpvPlayer.getClass(), name,
                args);
        if (method == null) {
            throw new NoSuchMethodException(name);
        }
        try {
            return method.invoke(mpvPlayer, args);
        } catch (InvocationTargetException wrapped) {
            Throwable cause = wrapped.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw wrapped;
        }
    }

    private Method findMethod(Class<?> type, String name,
            Object[] args) {
        for (Method method : type.getMethods()) {
            if (!method.getName().equals(name)) continue;
            Class<?>[] params = method.getParameterTypes();
            if (params.length != args.length) continue;
            boolean matches = true;
            for (int i = 0; i < params.length; i++) {
                Object arg = args[i];
                if (arg == null) continue;
                Class<?> param = wrap(params[i]);
                if (!param.isInstance(arg)
                        && !(param == String[].class
                                && arg instanceof String[])) {
                    matches = false;
                    break;
                }
            }
            if (matches) return method;
        }
        return null;
    }

    private Class<?> wrap(Class<?> type) {
        if (!type.isPrimitive()) return type;
        if (type == boolean.class) return Boolean.class;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == double.class) return Double.class;
        if (type == float.class) return Float.class;
        return type;
    }

    private void mpvCommand(String... command) {
        try {
            invokeMpv("command", new Object[]{command});
        } catch (Throwable ignored) {
        }
    }

    private void mpvSetOptionString(String name, String value) {
        try {
            invokeMpv("setOptionString", name, value);
        } catch (Throwable ignored) {
        }
    }

    private void mpvSetPropertyString(String name, String value) {
        try {
            invokeMpv("setPropertyString", name, value);
        } catch (Throwable ignored) {
        }
    }

    private void mpvSetPropertyDouble(String name, double value) {
        try {
            invokeMpv("setPropertyDouble", name, value);
        } catch (Throwable ignored) {
        }
    }

    private Double mpvDoubleProperty(String name) {
        try {
            Object value = invokeMpv("getPropertyDouble", name);
            return value instanceof Number
                    ? ((Number) value).doubleValue() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private Boolean mpvBooleanProperty(String name) {
        try {
            Object value = invokeMpv("getPropertyBoolean", name);
            return value instanceof Boolean
                    ? (Boolean) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    // -----------------------------------------------------
    // Ultimo socorro: MediaPlayer/VideoView do aparelho
    // -----------------------------------------------------

    private boolean startAndroidMediaPlayer(int session) {
        String clean = uri.toLowerCase(java.util.Locale.ROOT);
        int query = clean.indexOf('?');
        if (query >= 0) clean = clean.substring(0, query);
        // DASH nao toca no MediaPlayer; os socorristas de
        // cima ja tentaram.
        if (clean.endsWith(".mpd")) return false;

        VideoView view = new VideoView(context);
        view.setClickable(false);
        view.setFocusable(false);
        videoView = view;
        page.addView(view, 0, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        activeView = view;
        final long seekMs = resumeMs;
        view.setOnPreparedListener(mp -> {
            mp.setLooping(false);
            try {
                mp.setPlaybackParams(new PlaybackParams()
                        .setSpeed(speed));
            } catch (Throwable ignored) {
            }
            cropSurface(view, mp.getVideoWidth(),
                    mp.getVideoHeight());
            if (session != generation
                    || activeEngine
                            != Engine.ANDROID_MEDIA_PLAYER) {
                return;
            }
            int duration = view.getDuration();
            if (seekMs > 1000L && duration > 0
                    && seekMs < duration - 1000) {
                view.seekTo((int) seekMs);
            }
            if (!userPaused) {
                view.start();
                notifyPlaying(session);
            }
        });
        view.setOnCompletionListener(mp -> {
            if (session == generation) notifyEnded(session);
        });
        view.setOnInfoListener((mp, what, extra) -> {
            if (what == MediaPlayer
                    .MEDIA_INFO_VIDEO_RENDERING_START
                    && session == generation) {
                notifyPlaying(session);
            }
            return false;
        });
        view.setOnErrorListener((mp, what, extra) -> {
            if (session == generation) {
                failCurrent(session, "MediaPlayer deu erro");
            }
            return true;
        });
        view.setVideoURI(Uri.parse(uri));
        return true;
    }
}
