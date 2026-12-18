package com.mvvideo.app;

import android.Manifest;
import android.app.Activity;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.res.Configuration;
import android.content.ContentUris;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.media.MediaRecorder;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.util.TypedValue;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.widget.VideoView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Random;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.cache.CacheSpan;
import androidx.media3.datasource.cache.CacheWriter;
import androidx.media3.datasource.cache.CacheDataSource;
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor;
import androidx.media3.datasource.cache.SimpleCache;
import androidx.media3.database.StandaloneDatabaseProvider;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.HttpsCallableReference;
import com.google.firebase.functions.HttpsCallableResult;

import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private static final int REQ_PHOTO = 41;
    private static final int REQ_PERMISSION = 42;
    private static final int REQ_CONTACTS = 43;
    private static final int REQ_QR_CAMERA = 44;
    private static final int REQ_FACE_VERIFICATION = 45;
    private static final int REQ_AUDIO = 46;
    private static final int REQ_CHAT_GALLERY = 47;
    private static final int REQ_SEARCH_VOICE = 48;
    private static final int REQ_SEARCH_MIC_PERMISSION = 49;
    private static final int REQ_CHAT_VOICE = 50;
    private static final int REQ_NOTIFICATIONS = 51;
    private static final int REQ_CHAT_CAMERA = 52;
    private static final int REQ_CHAT_MIC = 53;
    // 0.47.57 (Marco): suporte ao cliente — mensagem e foto do
    // rosto com a câmera do aparelho (frente/trás), só para o
    // Marco no Apoio. Áudio/remoto dormentes, sem entrada
    // visível na tela do usuário.
    private static final int REQ_SUPPORT_CAMERA = 54;
    private static final int REQ_SUPPORT_MIC = 55;
    private static final int REQ_SUPPORT_PHOTO_CAMERA = 56;
    private static final int REQ_SUPPORT_GALLERY = 57;
    private TextView supportStatusView;
    private TextView supportMicButton;
    private boolean supportDeletingConversation = false;
    private String supportPhotoPendingUid = "";
    private String supportGalleryPendingUid = "";
    private String supportPhotoUid = "";
    private boolean supportPhotoFrontCamera = true;
    private boolean supportPhotoSending = false;
    private AlertDialog supportPhotoDialog;
    private TextureView supportPhotoPreview;
    private TextView supportPhotoFacingView;
    private CameraDevice supportCamera;
    private CameraCaptureSession supportCameraSession;
    // 0.47.57 (anti-travamento): geração da câmera do suporte —
    // abertura atrasada (fechou/trocou/minimizou antes de abrir)
    // é descartada e o aparelho de câmera é fechado, nunca fica
    // ligado atrás de outra tela.
    private int supportCameraGen = 0;
    private Surface supportPreviewSurface;
    // Prévia da câmera integrada logo abaixo da barra de escrever
    // do suporte (Marco): abre ali mesmo, sem sair da conversa.
    private LinearLayout supportPhotoInlineBox;
    private HandlerThread supportCameraThread;
    private Handler supportCameraHandler;
    private MediaRecorder supportRecorder;
    private java.io.File supportAudioFile;
    private long supportAudioStartedAt;
    private long supportAudioDurationMs;
    private boolean supportAudioReady = false;
    private String supportAudioPendingUid = "";
    // 0.47.44: gravação de áudio do bate-papo (segurar o microfone
    // verde grava, arrastar para baixo trava, soltar mostra o áudio
    // gravado e a setinha para cima envia).
    private MediaRecorder chatRecorder;
    private java.io.File chatAudioFile;
    private long chatAudioStartedAt;
    private boolean chatAudioLocked;
    private boolean chatAudioReady;
    private long chatAudioDurationMs;
    private EditText chatVoiceInput;
    private TextToSpeech museTts;
    private boolean museTtsReady = false;
    private String museTtsPending = "";
    private boolean faceVerificationOpen;
    private boolean updateAvailable = false;
    private View updateDotView;
    private boolean updateDownloading = false;
    private volatile boolean updateDownloadCancelled = false;
    private String facePendingContinuedUid = "";
    // 0.47.6 — Diamantes: cliente do Google Play Billing (só vende) e
    // escuta do saldo no Firebase. O saldo nunca é somado no aparelho.
    private DiamondBilling diamondBilling;
    private boolean diamondBillingStarted;
    private ListenerRegistration diamondWalletListener;
    private ListenerRegistration supportChatListener;
    private String supportChatSignature = "";
    // 0.47.64 (ANR): ouvintes/animacoes de uma tela nao podem
    // continuar vivos atras do video. Guardar para remover.
    private ListenerRegistration giftShopBalanceListener;
    private ListenerRegistration pixPacksBalanceListener;
    // 0.47.80 (Marco): nitidez global — ouvinte do Firebase
    // que detecta o ajuste do Marco e aplica na hora neste
    // aplicativo, igual em todos os outros.
    private ListenerRegistration globalSharpnessListener;
    private boolean globalSharpnessLoaded = false;
    private boolean globalSharpnessExists = false;
    private boolean globalSharpnessPublishTried = false;
    private int lastAppliedSharpness = Integer.MIN_VALUE;
    private int sharpnessWriteGeneration = 0;
    private boolean developerIsMarco = false;
    private Runnable developerSharpnessRefresh;
    private TextView developerSharpnessStatus;
    private ObjectAnimator voiceSearchAnimator;
    private TextView voiceSearchMic;
    private Runnable remoteProfileRefreshRunnable;
    private Runnable remoteProfileRedrawRunnable;
    private String conversationRenderSignature = "";

    private FrameLayout feedContainer;
    private FrameLayout currentFeedPage;
    private ScrollView contentScroll;
    private LinearLayout content;
    private View topTabs;
    private View topNameMarquee;
    private View categoryTabs;
    private View searchBar;
    private EditText searchInput;
    private boolean searchBarOpen = false;
    private TextView navHome;
    private TextView navGame;
    private TextView navMessages;
    private TextView navProfile;
    private View bottomNav;
    private int msgUnreadCount = 0;
    private int notifUnreadCount = 0;
    private String messagesTab = "chat";
    private View playerButton;
    private MediaPlayer localPlayer;
    private String localPlayingTitle = "";
    private String localPlayingArtist = "";
    private boolean localPlayerPaused = false;
    private final List<Uri> localSongUris = new ArrayList<>();
    private final List<String[]> localSongInfos = new ArrayList<>();
    private int localSongIndex = -1;
    private SeekBar playerSeekBar;
    private TextView playerTimeCurrent;
    private TextView playerTimeTotal;
    private PlayerDiscView playerDisc;
    private EqualizerBarsView playerEqualizer;
    private boolean playerTickRunning = false;
    private ListenerRegistration unreadListener;
    private ListenerRegistration newVideosListener;
    private String newVideosListenerUid = "";
    private String unreadListenerUid = "";
    private final List<ListenerRegistration> likesListeners = new ArrayList<>();
    private String likesListenerUid = "";
    private long likesListenerTriedAt = 0L;
    private final Map<String, Integer> remoteLikeCounts = new LinkedHashMap<>();
    private final List<ListenerRegistration> commentsListeners = new ArrayList<>();
    private String commentsListenerUid = "";
    private long commentsListenerTriedAt = 0L;
    private final Map<String, Integer> remoteCommentCounts = new LinkedHashMap<>();
    private String section = "home";
    private String feedTab = "for_you";
    private String categoryFilter = "all";
    private static final int FEED_PAGE_SIZE = 30;
    private static final int EXAMPLE_CATALOG_SIZE = 240;
    // Ordenado (mais antigo primeiro) para ter teto sem apagar
    // tudo de uma vez e repetir o que acabou de assistir.
    private final java.util.LinkedHashSet<String> seenFeedIds =
            new java.util.LinkedHashSet<>();
    // 0.47.56: teto alto para o catálogo inteiro (meta 26 mil)
    // caber na memória de vistos sem repetir ao reabrir.
    private static final int SEEN_FEED_MAX = 30000;
    private boolean persistentSeenLoaded = false;
    private long lastSeenSavedAt = 0L;
    // 0.47.56 (Marco): nenhum vídeo repetido NESTA sessão, mesmo
    // que a memória persistente seja liberada por esgotamento.
    private final java.util.LinkedHashSet<String> sessionSeenFeedIds =
            new java.util.LinkedHashSet<>();
    // 0.47.65 (Marco: repetindo): o mesmo video pode existir com
    // ids diferentes (catalogo embutido x Firebase). A chave
    // canonica e o video tocavel (id do embed ou URI limpa), e
    // vale para fila, sessao e memoria persistente.
    private final java.util.LinkedHashSet<String> sessionSeenFeedKeys =
            new java.util.LinkedHashSet<>();

    private String feedVideoKey(VideoStore.VideoItem video) {
        if (video == null) return "";
        String uri = video.uri == null ? "" : video.uri.trim();
        if (isYoutubeEmbed(uri)) {
            String yt = youtubeEmbedId(uri);
            if (!yt.isEmpty()) return "yt:" + yt;
        }
        if (!uri.isEmpty()) {
            String clean = uri.toLowerCase(Locale.ROOT);
            int q = clean.indexOf('?');
            if (q >= 0) clean = clean.substring(0, q);
            int hash = clean.indexOf('#');
            if (hash >= 0) clean = clean.substring(0, hash);
            while (clean.endsWith("/")) {
                clean = clean.substring(0, clean.length() - 1);
            }
            return "uri:" + clean;
        }
        return "id:" + (video.id == null ? "" : video.id);
    }

    private boolean feedVideoSeen(VideoStore.VideoItem video) {
        return seenFeedIds.contains(video.id)
                || seenFeedIds.contains(feedVideoKey(video));
    }

    private boolean feedVideoSessionSeen(VideoStore.VideoItem video) {
        return sessionSeenFeedIds.contains(video.id)
                || sessionSeenFeedKeys.contains(feedVideoKey(video));
    }
    // Últimos autores exibidos no feed principal (janela de 10),
    // guardados no aparelho: a regra do autor vale ao voltar de
    // outra tela e ao reabrir o aplicativo.
    private final List<String> recentFeedAuthors = new ArrayList<>();
    private boolean recentFeedAuthorsLoaded = false;

    private void loadRecentFeedAuthors() {
        if (recentFeedAuthorsLoaded) return;
        recentFeedAuthorsLoaded = true;
        try {
            String raw = VideoStore.prefs(this)
                    .getString("feed_recent_authors_v1", "");
            if (raw != null && !raw.isEmpty()) {
                org.json.JSONArray array = new org.json.JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    String author = array.optString(i, "");
                    if (!author.isEmpty()) {
                        recentFeedAuthors.add(author);
                    }
                }
            }
            while (recentFeedAuthors.size() > FeedOrder.AUTHOR_GAP) {
                recentFeedAuthors.remove(0);
            }
        } catch (Exception ignored) { }
    }

    // Chave de autor para a janela do feed: autor sem nome/@/id
    // conta como autor único daquele vídeo, nunca como "todo
    // mundo é a mesma pessoa".
    private String feedOrderAuthorKey(VideoStore.VideoItem video) {
        String key = feedAuthorKey(video);
        return key.isEmpty() ? "video:" + video.id : key;
    }

    private boolean isMainFeedNow() {
        return !profileFeedMode && !showingSearchResults
                && searchQuery.isEmpty()
                && "all".equals(categoryFilter)
                && "for_you".equals(feedTab)
                && "home".equals(section);
    }

    private void recordRecentFeedAuthor(VideoStore.VideoItem video) {
        if (video.id != null
                && video.id.equals(lastRecordedFeedVideoId)) return;
        lastRecordedFeedVideoId = video.id == null ? "" : video.id;
        loadRecentFeedAuthors();
        recentFeedAuthors.add(feedOrderAuthorKey(video));
        while (recentFeedAuthors.size() > FeedOrder.AUTHOR_GAP) {
            recentFeedAuthors.remove(0);
        }
        // 0.47.60 (ANR): nada de gravar preferencias a cada
        // video. Cada apply() reescrevia o arquivo inteiro de
        // preferencias (com a lista gigante de vistos) e a fila
        // de escrita travava a tela principal. A janela fica em
        // memoria e e gravada junto com os vistos, em lote.
    }

    // Janela que a próxima página tem que respeitar: autores do
    // fim da fila já montada (vão aparecer antes da página nova)
    // ou, com a fila vazia (reabriu/remontou), os últimos autores
    // exibidos guardados no aparelho.
    private List<String> feedWindowSeed(boolean mainFeed) {
        List<String> seed = new ArrayList<>();
        if (!feedItems.isEmpty()) {
            int from = Math.max(0,
                    feedItems.size() - FeedOrder.AUTHOR_GAP);
            for (int i = from; i < feedItems.size(); i++) {
                seed.add(feedOrderAuthorKey(feedItems.get(i)));
            }
            return seed;
        }
        if (mainFeed) {
            loadRecentFeedAuthors();
            seed.addAll(recentFeedAuthors);
        }
        return seed;
    }

    private void loadPersistentSeen() {
        if (persistentSeenLoaded) return;
        persistentSeenLoaded = true;
        try {
            String raw = VideoStore.prefs(this)
                    .getString("feed_seen_ids_v2", "");
            if (raw != null && !raw.isEmpty()) {
                org.json.JSONArray array = new org.json.JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    String id = array.optString(i, "");
                    if (!id.isEmpty()) seenFeedIds.add(id);
                }
            } else {
                java.util.Set<String> saved = VideoStore.prefs(this)
                        .getStringSet("feed_seen_ids_v1", null);
                if (saved != null) seenFeedIds.addAll(saved);
            }
            trimSeenFeedIds();
            java.util.Set<String> broken = VideoStore.prefs(this)
                    .getStringSet("feed_broken_youtube_ids", null);
            if (broken != null) brokenYoutubeIds.addAll(broken);
            java.util.Set<String> brokenDirect = VideoStore.prefs(this)
                    .getStringSet("feed_broken_direct_ids", null);
            if (brokenDirect != null) {
                brokenDirectIds.addAll(brokenDirect);
            }
        } catch (Exception ignored) { }
    }

    private void trimSeenFeedIds() {
        if (seenFeedIds.size() <= SEEN_FEED_MAX) return;
        java.util.Set<String> inFeed = new HashSet<>();
        for (VideoStore.VideoItem v : feedItems) {
            inFeed.add(v.id);
            inFeed.add(feedVideoKey(v));
        }
        java.util.Iterator<String> it = seenFeedIds.iterator();
        while (seenFeedIds.size() > SEEN_FEED_MAX && it.hasNext()) {
            String id = it.next();
            if (!inFeed.contains(id)) it.remove();
        }
    }

    private void savePersistentSeen() {
        lastSeenSavedAt = System.currentTimeMillis();
        try {
            trimSeenFeedIds();
            // 0.47.60 (ANR): serializar milhares de ids fora da
            // tela principal; so a gravacao final volta para as
            // preferencias. Autores recentes vao no mesmo lote.
            final java.util.List<String> ids =
                    new ArrayList<>(seenFeedIds);
            final java.util.List<String> authors =
                    new ArrayList<>(recentFeedAuthors);
            final android.content.Context appContext =
                    getApplicationContext();
            SEEN_SAVE_EXECUTOR.execute(() -> {
                try {
                    org.json.JSONArray array =
                            new org.json.JSONArray();
                    for (String id : ids) array.put(id);
                    org.json.JSONArray authorArray =
                            new org.json.JSONArray();
                    for (String author : authors) {
                        authorArray.put(author);
                    }
                    VideoStore.prefs(appContext).edit()
                            .putString("feed_seen_ids_v2",
                                    array.toString())
                            .putString("feed_recent_authors_v1",
                                    authorArray.toString())
                            .apply();
                } catch (Exception ignored) { }
            });
        } catch (Exception ignored) { }
    }

    // "Visto" só quando o vídeo aparece de verdade na tela —
    // montar a página/fila não queima vídeo nenhum.
    private void markFeedVideoSeen(String videoId) {
        markFeedVideoSeen(videoId, "");
    }

    private void markFeedVideoSeen(VideoStore.VideoItem video) {
        if (video == null) return;
        markFeedVideoSeen(video.id, feedVideoKey(video));
    }

    private void markFeedVideoSeen(String videoId, String videoKey) {
        if (videoId == null || videoId.isEmpty()) return;
        sessionSeenFeedIds.add(videoId);
        if (videoKey != null && !videoKey.isEmpty()) {
            sessionSeenFeedKeys.add(videoKey);
        }
        loadPersistentSeen();
        seenFeedIds.remove(videoId);
        seenFeedIds.add(videoId);
        if (videoKey != null && !videoKey.isEmpty()) {
            seenFeedIds.remove(videoKey);
            seenFeedIds.add(videoKey);
        }
        trimSeenFeedIds();
        if (System.currentTimeMillis() - lastSeenSavedAt > 15000L) {
            savePersistentSeen();
        }
    }

    private void markYoutubeBroken(String youtubeId) {
        if (youtubeId == null || youtubeId.isEmpty()) return;
        loadPersistentSeen();
        brokenYoutubeIds.add(youtubeId);
        while (brokenYoutubeIds.size() > 1000) {
            brokenYoutubeIds.remove(
                    brokenYoutubeIds.iterator().next());
        }
        try {
            VideoStore.prefs(this).edit().putStringSet(
                    "feed_broken_youtube_ids",
                    new HashSet<>(brokenYoutubeIds)).apply();
        } catch (Exception ignored) { }
    }

    // 0.47.51 (Media3 híbrido): arquivo direto é só MP4/M4V em
    // https (livre/Wikimedia ou do usuário com URL direta). O
    // manifesto bloqueia http sem criptografia, e o YouTube
    // incorporado NUNCA entra aqui: ele não entrega arquivo
    // direto e continua no tocador WebView de sempre.
    private boolean isDirectHttpVideo(String uri) {
        return uri != null && !isYoutubeEmbed(uri)
                && RemoteVideos.isPlayableFeedUri(uri);
    }

    // 0.47.65 (Marco: ExoPlayer): arquivo direto de verdade no
    // Media3/ExoPlayer — https MP4/M4V/HLS/DASH e arquivo local
    // do aparelho (content/file). YouTube incorporado continua
    // embed oficial, sem extrair stream protegido. VideoView
    // fica so como reserva se criar o ExoPlayer falhar.
    private boolean isExoDirectVideo(String uri) {
        if (uri == null || uri.isEmpty() || isYoutubeEmbed(uri)) {
            return false;
        }
        if (isDirectHttpVideo(uri)) return true;
        String clean = uri.toLowerCase(Locale.ROOT);
        return clean.startsWith("content://")
                || clean.startsWith("file://");
    }

    private void markDirectBroken(String uri) {
        if (uri == null || uri.isEmpty()) return;
        loadPersistentSeen();
        brokenDirectIds.add(uri);
        while (brokenDirectIds.size() > 1000) {
            brokenDirectIds.remove(
                    brokenDirectIds.iterator().next());
        }
        try {
            VideoStore.prefs(this).edit().putStringSet(
                    "feed_broken_direct_ids",
                    new HashSet<>(brokenDirectIds)).apply();
        } catch (Exception ignored) { }
    }

    private boolean isBrokenFeedVideo(VideoStore.VideoItem video) {
        if (video == null) return false;
        if (isYoutubeEmbed(video.uri)) {
            return brokenYoutubeIds.contains(
                    youtubeEmbedId(video.uri));
        }
        return isDirectHttpVideo(video.uri)
                && brokenDirectIds.contains(video.uri);
    }
    private int feedTotal = 0;
    private ObjectAnimator coverAnimator;
    private ObjectAnimator coverFloatAnimator;
    private Runnable watermarkCycle;
    // 0.47.62 (ANR): geracao da marca dagua. Sem ela, a animacao
    // antiga terminava depois do deslize e reagendava o ciclo
    // NOVO: cada deslize somava uma cadeia de animacao viva,
    // sem teto, ate a tela parar de responder com video tocando.
    private int watermarkGen = 0;
    private View watermarkView;
    private long lastProfileSyncAt = 0L;
    private Runnable videoReleaseRunnable;
    private String searchQuery = "";
    private String pendingVoiceSearch = "";
    private List<VideoStore.VideoItem> feedItems = new ArrayList<>();
    private int feedIndex = 0;
    private boolean profileFeedMode = false;
    private boolean mainFeedQueue = true;
    private boolean feedCatalogLoaded = false;
    // 0.47.79: tela de carregamento da abertura (bolinha + %),
    // com contagem colorida de 1 até 250 e teto de 30 s.
    private static final int ENTRY_LOADING_MAX_COUNT = 250;
    private static final long ENTRY_LOADING_MAX_MS = 30_000L;
    private View entryLoadingOverlay;
    private ProgressBar entryLoadingRing;
    private TextView entryLoadingPercent;
    private TextView entryLoadingStage;
    private TextView entryLoadingCount;
    private int entryLoadingShown = 0;
    private long entryLoadingStartedAt = 0L;
    private boolean entryLoadingDone = false;
    private String lastRecordedFeedVideoId = "";
    private static final java.util.concurrent.ExecutorService
            SEEN_SAVE_EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private boolean userPausedVideo = false;
    private String profileFeedReturn = "profile";
    private VideoView currentVideoView;
    // 0.47.51 (Media3 híbrido, bem guardado): ExoPlayer só para
    // arquivo direto MP4/M4V https. Vídeo local do aparelho e
    // YouTube incorporado seguem exatamente como antes; qualquer
    // falha ao criar o ExoPlayer cai no VideoView atual.
    private ExoPlayer currentExoPlayer;
    private SurfaceView currentExoSurface;
    private String currentExoUri = "";
    private boolean currentExoRendered;
    private ExoPlayer preloadExoPlayer;
    private String preloadExoUri = "";
    // 0.47.80 (Marco: Multi Engine Player Fallback Router):
    // um gerente unico manda nos socorristas, um de cada vez.
    // Media3/ExoPlayer e o principal (o rei, tenta primeiro,
    // aqui no MainActivity); travou/deu erro/nao carregou, o
    // gerente desliga o Media3 e liga o libVLC (reserva 1,
    // empacotado); se o libVLC der ruim, libmpv (reserva 2,
    // adaptador pronto no gerente, mas nao empacotado: AAR
    // exige minSdk 26 e e GPL-3); por ultimo o MediaPlayer
    // do aparelho. Nunca dois motores no mesmo video juntos.
    private final MultiEnginePlayerRouter multiEngineRouter =
            new MultiEnginePlayerRouter(this);
    private String rescueUri = "";
    private int rescueStage = 0;
    private long lastBufferWatchAt = 0L;
    private final java.util.Set<String> brokenDirectIds =
            java.util.Collections.synchronizedSet(new HashSet<>());
    private WebView currentYoutubeWebView;
    // 0.47.12: pool do tocador — até 5 reproduções prontas num só
    // tocador (a da tela + até 4 próximas pré-carregadas), para a
    // troca ser instantânea. Um vídeo toca por vez: os pré-carregados
    // ficam pausados, sem som, e o pool nunca passa de 5 WebViews
    // para não travar o aparelho nem gastar dados à toa.
    // 0.47.60 (ANR): pool minimo — a da tela + proximo.
    // Cinco WebViews do YouTube vivas saturavam CPU/GPU/memória
    // de aparelho fraco e a tela principal parava de responder.
    private static final int YOUTUBE_POOL_MAX = 2;
    private final java.util.LinkedHashMap<String, WebView> youtubePool =
            new java.util.LinkedHashMap<>();
    private String currentYoutubeId = "";
    // 0.47.31 (velocidade): player reserva já aquecido na
    // abertura — a primeira WebView do Android é a mais lenta de
    // criar; aquecendo em paralelo com a leitura do catálogo, o
    // primeiro vídeo só carrega e toca (~0,5 s em rede boa).
    private WebView spareYoutubeWebView;
    // 0.47.13: recuperação automática do leitor — tentativa por
    // vídeo (0 = youtube.com, 1 = youtube-nocookie.com) e teto de
    // pulos seguidos para nunca travar numa tela de erro nem pular
    // o feed inteiro se a internet cair.
    private final java.util.Map<String, Integer> youtubeAttempts =
            new HashMap<>();
    private int consecutiveYoutubeSkips = 0;
    // 0.47.22: miniatura POR CIMA do player até o vídeo tocar de
    // verdade (nunca tela preta) e contador de pulos de vídeo
    // direto quebrado.
    private ImageView currentFeedThumb;
    private int consecutiveBrokenSkips = 0;
    private int youtubeLoadingChecks = 0;
    // 0.47.15: relógio do vigia — troca/recuperação em até ~4 s.
    private long youtubeWatchStartedAt = 0L;
    private boolean currentYoutubePlaying = false;
    // 0.47.27: vídeo indisponível/recusado nesta sessão não
    // volta a ser oferecido — usuário só vê vídeo que toca.
    private final java.util.Set<String> brokenYoutubeIds =
            java.util.Collections.synchronizedSet(new HashSet<>());
    private static final java.util.Map<String, Bitmap> thumbCache =
            new java.util.LinkedHashMap<>();
    // 0.47.60 (ANR): no maximo 2 miniaturas baixando/decodificando
    // ao mesmo tempo. Antes cada deslize criava uma thread nova
    // sem limite, disputando CPU/memoria com o video da tela.
    private static final java.util.concurrent.ExecutorService
            THUMB_EXECUTOR =
            java.util.concurrent.Executors.newFixedThreadPool(2);
    // 0.47.57 (anti-travamento): teto também no disco — miniatura
    // guardada sem limite enchia o aparelho (milhares de vídeos) e
    // faltava espaço até para atualizar. Roda em segundo plano, no
    // máximo a cada 10 min: acima de 300 arquivos/60 MB apaga as
    // mais antigas até 250/48 MB. É só cache: apagar não quebra
    // nada, a miniatura baixa de novo quando precisar.
    private static long lastThumbPruneAt = 0L;
    // 0.47.70 (ANR): uma pre-busca de miniaturas por vez.
    private final java.util.concurrent.atomic.AtomicBoolean
            thumbPrefetchRunning =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private static void pruneThumbDiskCache(java.io.File dir) {
        if (dir == null) return;
        synchronized (MainActivity.class) {
            long now = System.currentTimeMillis();
            if (now - lastThumbPruneAt < 600_000L) return;
            lastThumbPruneAt = now;
        }
        try {
            java.io.File[] files = dir.listFiles();
            if (files == null || files.length <= 300) {
                long total = 0;
                if (files != null) {
                    for (java.io.File f : files) total += f.length();
                }
                if (total <= 60L * 1024L * 1024L) return;
            }
            java.util.Arrays.sort(files, (a, b) -> Long.compare(
                    a.lastModified(), b.lastModified()));
            long total = 0;
            for (java.io.File f : files) total += f.length();
            int count = files.length;
            for (java.io.File f : files) {
                if (count <= 250
                        && total <= 48L * 1024L * 1024L) break;
                long len = f.length();
                if (f.delete()) {
                    count--;
                    total -= len;
                }
            }
        } catch (Exception ignored) { }
    }

    private static void trimThumbCacheLocked() {
        long bytes = 0;
        for (Bitmap bitmap : thumbCache.values()) {
            if (bitmap != null) bytes += bitmap.getByteCount();
        }
        while ((thumbCache.size() > 30 || bytes > 24L * 1024L * 1024L)
                && !thumbCache.isEmpty()) {
            String eldest = thumbCache.keySet().iterator().next();
            Bitmap removed = thumbCache.remove(eldest);
            if (removed != null) bytes -= removed.getByteCount();
        }
    }
    private List<VideoStore.VideoItem> searchResults = new ArrayList<>();
    private boolean showingSearchResults = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private Runnable gameTicker;
    // 0.47.78: animação leve do Negociante sobre a foto do perfil.
    private View negocianteView;
    private Runnable negocianteTicker;
    private long negocianteStartedAt;
    private int gameScore;
    private int gameSeconds;
    private boolean gameRunning;
    private String profileTab = "videos";
    // 0.47.28: perfil oficial Via Láxia (somente leitura).
    private List<VideoStore.VideoItem> officialVideos = new ArrayList<>();
    // 0.47.37: perfil oficial é um perfil só dela, separado do
    // perfil do usuário — voltar retorna para onde a pessoa
    // estava (busca/feed ou perfil), sem misturar as contas.
    private String officialReturn = "home";
    private int officialShown = 0;
    private boolean officialLoading = false;
    private String selectedProfileOwner = "";
    private String selectedProfileReturn = "home";
    private String conversationOwner = "";
    private String conversationUid = "";
    private String conversationUsername = "";
    private String conversationReturn = "messages";
    private ListenerRegistration conversationListener;
    private ListenerRegistration conversationListListener;
    private String conversationListenerKey = "";
    private String conversationListUid = "";
    private List<RealMessages.Message> realMessages = new ArrayList<>();
    private List<RealMessages.Conversation> realConversations = new ArrayList<>();
    private final Map<String, PublicProfileSearch.PublicProfile> conversationProfiles =
            new LinkedHashMap<>();
    private String realConversationsMessage = "";
    private boolean sendingMessage = false;
    private ListenerRegistration followersListener;
    private String followersListenerUid = "";
    private List<RealFollows.Follower> myFollowers = new ArrayList<>();
    private String myFollowersMessage = "";
    private LinearLayout followersBox;
    private long realFollowerCount = -1;
    private long realFollowingCount = -1;
    private String realCountsUid = "";
    private Boolean remoteFollowingState = null;
    private String remoteFollowingUid = "";
    private String friendSearchQuery = "";
    private List<PublicProfileSearch.PublicProfile> onlinePeople = new ArrayList<>();
    private String onlinePeopleQuery = null;
    private String onlinePeopleMessage = "";
    private boolean onlinePeopleLoading = false;
    private PublicProfileSearch.PublicProfile selectedRemoteProfile;
    private List<VideoStore.VideoItem> selectedRemoteVideos = new ArrayList<>();
    private String selectedRemoteVideosMessage = "";
    private List<VideoStore.VideoItem> remoteVideos = new ArrayList<>();
    private String ownVideosFetchUid = "";
    private long remoteVideosFetchedAt = 0;
    private String remoteVideosError = "";
    private String pendingProfileUsername = "";
    private boolean ownProfileSyncTried = false;
    private boolean profileSyncInFlight = false;
    private String profileLoadTriedUid = "";
    private String profileLoadDoneUid = "";
    private int profileSyncRetryCount = 0;
    private boolean profileSyncFailureShown = false;
    private ConnectivityManager.NetworkCallback networkCallback;
    private String creatorReturn = "profile";
    private boolean showAgendaContacts = false;

    // Idioma (0.47.7): aplica o idioma salvo antes de montar a tela,
    // para o aplicativo abrir já no idioma escolhido.
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(updateBaseContextLocale(base));
    }

    private Context updateBaseContextLocale(Context base) {
        String tag = "";
        try { tag = VideoStore.prefs(base).getString("app_language", ""); } catch (Exception ignored) {}
        if (tag == null || tag.isEmpty()) return base;
        Locale locale = Locale.forLanguageTag(tag);
        Locale.setDefault(locale);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        return base.createConfigurationContext(config);
    }

    private void applyAppLanguage(String tag) {
        VideoStore.prefs(this).edit().putString("app_language", tag).apply();
        Locale locale = Locale.forLanguageTag(tag);
        Locale.setDefault(locale);
        Configuration config = getResources().getConfiguration();
        config.setLocale(locale);
        getResources().updateConfiguration(config, getResources().getDisplayMetrics());
        recreate();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 0.47.25: teve atualização, o aplicativo reinicia sozinho —
        // sai e entra de novo já na versão nova, tela limpa.
        if (restartAfterUpdateIfNeeded()) return;
        // 0.47.25: clicou no ícone e entrou, o celular vibra forte
        // do começo e só para quando aparecer o primeiro vídeo
        // (design do Marco para chamar a atenção da população).
        startEntryVibration();
        setContentView(R.layout.activity_main);
        showEntryLoading();
        // Sem abertura (pedido do Marco): clicou no aplicativo,
        // entrou e já começa a mostrar os vídeos direto.
        // 0.47.78 (Marco): trenó/carrinho de Papai Noel removido.
        applySafeAreasAndResponsiveLayout();
        feedContainer = findViewById(R.id.feed_container);
        contentScroll = findViewById(R.id.content_scroll);
        content = findViewById(R.id.content);
        applyDeveloperSharpness();
        startGlobalSharpnessListener();
        topTabs = findViewById(R.id.top_tabs_scroll);
        installTopNameMarquee();
        categoryTabs = null; // sem fileira de categorias no topo
        searchBar = findViewById(R.id.search_bar);
        searchInput = findViewById(R.id.search_input);
        findViewById(R.id.search_back).setOnClickListener(v -> closeSearchBar());
        findViewById(R.id.search_go).setOnClickListener(v -> {
            String typed = searchInput.getText().toString().trim();
            closeSearchBar();
            if (!typed.isEmpty()) runSearch(typed);
        });
        findViewById(R.id.search_mic).setOnClickListener(v -> {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},
                        REQ_SEARCH_MIC_PERMISSION);
                Toast.makeText(this, "Permita o microfone para pesquisar "
                        + "falando. Depois toque no 🎙 de novo.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            startVoiceSearch((TextView) v);
        });
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String typed = searchInput.getText().toString().trim();
                closeSearchBar();
                if (!typed.isEmpty()) runSearch(typed);
                return true;
            }
            return false;
        });
        navHome = findViewById(R.id.nav_home);
        navGame = findViewById(R.id.nav_game);
        navMessages = findViewById(R.id.nav_messages);
        navProfile = findViewById(R.id.nav_profile);
        bottomNav = findViewById(R.id.bottom_nav);
        playerButton = findViewById(R.id.player_button);
        if (playerButton != null) playerButton.setOnClickListener(v -> show("player"));

        navHome.setOnClickListener(v -> { profileFeedMode = false; show("home"); });
        navGame.setOnClickListener(v -> show("player"));
        navMessages.setOnClickListener(v -> show("messages"));
        navProfile.setOnClickListener(v -> show(localProfileReady() ? "profile" : "complete_profile"));
        View reportButton = findViewById(R.id.nav_report);
        if (reportButton != null) {
            reportButton.setOnClickListener(v -> openReportWhatsApp());
        }
        findViewById(R.id.nav_post).setOnClickListener(v -> showPostChooser());
        findViewById(R.id.tab_local).setOnClickListener(v -> setFeedTab("local"));
        findViewById(R.id.tab_live).setOnClickListener(v -> setFeedTab("live"));
        findViewById(R.id.tab_shop).setOnClickListener(v -> setFeedTab("shop"));
        findViewById(R.id.tab_following).setOnClickListener(v -> setFeedTab("following"));
        findViewById(R.id.tab_followers).setOnClickListener(v -> {
            feedTab = "followers";
            updateTopTabs();
            String ownName = VideoStore.prefs(this).getString("profile_name", "");
            showPeopleList(AccountSync.currentUid(), ownName, true);
        });
        findViewById(R.id.tab_search).setOnClickListener(v -> showSearch());
        // Topo só com a lupa: Local, Live, Shopping, Seguindo e
        // Seguidores removidos da barra de cima (pedido de Marco).
        for (int tabId : new int[]{R.id.tab_local, R.id.tab_live,
                R.id.tab_shop, R.id.tab_following, R.id.tab_followers}) {
            View tab = findViewById(tabId);
            if (tab != null) tab.setVisibility(View.GONE);
        }
        // 0.47.78 (Marco, foto da nova interface): em cima só a
        // lupa de pesquisa, no canto direito sobre o vídeo, sem
        // faixa atrás. As funções das abas continuam no código e
        // nos outros lugares (perfil, +, menu); some só a barra.
        View searchTab = findViewById(R.id.tab_search);
        if (searchTab != null) {
            searchTab.setContentDescription("Pesquisar");
            if (searchTab.getParent() instanceof LinearLayout) {
                LinearLayout tabsRow = (LinearLayout) searchTab.getParent();
                tabsRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                ViewGroup.LayoutParams rowParams = tabsRow.getLayoutParams();
                rowParams.width = ViewGroup.LayoutParams.MATCH_PARENT;
                tabsRow.setLayoutParams(rowParams);
            }
        }
        if (topTabs != null) topTabs.setBackgroundColor(Color.TRANSPARENT);
        handleProfileIntent(getIntent());
        handleEmailLinkIntent(getIntent());
        watchConnectivity();
        // Baixou, abriu, já vê os vídeos: sem login no início. A
        // identidade segura é criada por trás, sem travar a entrada.
        // 0.47.17: agilidade máxima ao entrar — o último feed fica
        // guardado no aparelho e o primeiro vídeo já aparece e toca
        // na hora, sem esperar o Firebase e sem tela escura. A busca
        // nova corre em paralelo e só acrescenta vídeos ao feed.
        // 0.47.25 (ANR "não está a responder"): ler o compartimento
        // e o catálogo embutido (1.885 vídeos) é trabalho pesado e
        // NÃO pode rodar na tela principal. A tela abre na hora e
        // o catálogo chega por trás, sem travar toque nem swipe.
        if (!notificationPermissionGranted()) {
            finishEntryLoading();
            showNotificationGate();
            return;
        }
        startMessageNotificationService();
        // Notificação de mensagem abre as conversas, não o feed.
        // 0.47.57: toque na notificação abre a conversa certa ou
        // o suporte, não só a lista de conversas.
        if (!handleOpenSectionIntent(getIntent())) {
            show("home");
        } else {
            // Abriu conversa/suporte pela notificação: sem espera.
            finishEntryLoading();
        }
        // 0.47.48 (ANR): criar WebView é pesado; aquece depois
        // que a primeira tela já apareceu, nunca na abertura.
        handler.postDelayed(this::warmUpYoutubePlayer, 1500);
        loadFeedCacheInBackground();
        // 0.47.31: agenda de verdade a tarefa em segundo plano
        // que mantém catálogo e miniaturas quentes mesmo com o
        // aplicativo fechado (JobScheduler do Android, com rede
        // e bateria não baixa; nunca processo infinito). Atraso
        // curto para não competir com o primeiro vídeo.
        handler.postDelayed(
                () -> FeedPreloadJobService.schedule(this), 6000);
        ensureIdentityInBackground();
        refreshRemoteVideos();
        // O resto (sincronização, ouvintes, presença) espera o
        // primeiro vídeo começar, para não competir com ele.
        // ANR (Marco): inicializacao nao liga tudo de uma vez.
        // Primeiro video primeiro; sincronizacao, ouvintes e
        // presenca entram escalonados, um grupo por vez.
        handler.postDelayed(() -> {
            startUnreadListener();
            Presence.heartbeat();
            scheduleVideoRelease();
            schedulePeriodicRefresh();
        }, 2500);
        handler.postDelayed(() -> {
            autoSyncProfile(false);
            RemoteVideos.registerPendingLocal(this);
            startFollowersListener();
        }, 5000);
        handler.postDelayed(() -> {
            startLikesListener();
            startCommentsListener();
        }, 8000);
        handler.postDelayed(() -> {
            startNewVideosListener();
            checkFollowedLives();
        }, 11000);
        // Ao entrar, confere em silêncio se há versão nova: havendo,
        // aparece a bolinha vermelha em cima da setinha de atualizar
        // no perfil. Só abre o download sozinho se a pessoa ativou
        // a chavinha de atualização automática.
        handler.postDelayed(this::showUpdatedNoticeIfNeeded, 900);
        handler.postDelayed(() -> checkForUpdate(true), 4000);
        scheduleHourlyViaLaxia();
    }



    // Telas grandes e pequenas, sem sobrepor relógio/bateria em cima
    // nem os botões do sistema embaixo: o Android novo desenha o app
    // atrás das barras do sistema, então aplicamos as margens seguras
    // (status, navegação e recorte da câmera) na raiz. A barra
    // inferior (Início, Player, +, Bate-papos, Denúncia, Perfil) fica
    // inteira acima dos botões do sistema e o topo (Local, Live,
    // Shopping, Seguindo, Seguidores, lupa) abaixo do relógio.
    // Em tela grande o conteúdo centraliza com largura máxima legível;
    // em tela pequena os textos da barra inferior encolhem sozinhos.
// Nome no topo, perto da câmera: "Marco Lopes, desenvolvedor da
    // Via Láxia" passando só para um lado (da direita para a esquerda,
    // sem ir e voltar), dourado ouro brilhante com uma camada fina de
    // tinta preta ao redor das letras para destacar.
    private void installTopNameMarquee() {
        try {
            View overlay = findViewById(R.id.top_overlay);
            if (!(overlay instanceof LinearLayout)) return;
            final String phrase =
                    "Marco Lopes, desenvolvedor da Via Láxia   ✦   ";
            final long startMs = System.currentTimeMillis();
            TextView marquee = new TextView(this) {
                // 0.47.48 (ANR): largura e degradê calculados uma
                // vez só; antes cada quadro (60/s) media o texto e
                // alocava um degradê novo sobre o vídeo tocando.
                private float cachedWidth = 0f;
                private android.graphics.LinearGradient cachedShader;
                @Override protected void onDraw(android.graphics.Canvas canvas) {
                    android.graphics.Paint paint = getPaint();
                    paint.setTypeface(Typeface.DEFAULT_BOLD);
                    if (cachedWidth <= 0) {
                        cachedWidth = paint.measureText(phrase);
                    }
                    float textWidth = cachedWidth;
                    if (textWidth <= 0) return;
                    float speedPxPerSec = dp(55);
                    float travelled = (System.currentTimeMillis() - startMs)
                            * speedPxPerSec / 1000f;
                    float x = -(travelled % textWidth);
                    float baseline = getHeight() / 2f
                            - (paint.descent() + paint.ascent()) / 2f;
                    // Camada fina de tinta preta ao redor das letras.
                    paint.setShader(null);
                    paint.setStyle(android.graphics.Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(2f, dp(1)));
                    paint.setColor(Color.BLACK);
                    for (float drawX = x; drawX < getWidth(); drawX += textWidth) {
                        canvas.drawText(phrase, drawX, baseline, paint);
                    }
                    // Dourado ouro brilhante por cima do contorno preto.
                    paint.setStyle(android.graphics.Paint.Style.FILL);
                    if (cachedShader == null) {
                        cachedShader = new android.graphics.LinearGradient(
                                0, 0, 0, Math.max(1, getHeight()),
                                new int[]{0xFFFFF3A6, 0xFFFFD700, 0xFFFFAA00},
                                null, android.graphics.Shader.TileMode.CLAMP);
                    }
                    paint.setShader(cachedShader);
                    for (float drawX = x; drawX < getWidth(); drawX += textWidth) {
                        canvas.drawText(phrase, drawX, baseline, paint);
                    }
                    paint.setShader(null);
                    if (getVisibility() == View.VISIBLE) {
                        // 0.47.60 (ANR): letreiro a ~1,4 quadro/s;
                        // não disputam a tela com o vídeo.
                        postInvalidateDelayed(700);
                    }
                }
            };
            marquee.setText(phrase);
            marquee.setSingleLine(true);
            marquee.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            marquee.setTypeface(Typeface.DEFAULT_BOLD);
            marquee.setBackgroundColor(0x66000000);
            marquee.setContentDescription(
                    "Marco Lopes, desenvolvedor da Via Láxia");
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(28));
            ((LinearLayout) overlay).addView(marquee, 0, params);
            topNameMarquee = marquee;
        } catch (Exception ignored) { }
    }

    private void applySafeAreasAndResponsiveLayout() {
        View root = findViewById(R.id.root_layout);
        if (root != null) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                int left, top, right, bottom;
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars()
                                    | WindowInsets.Type.displayCutout());
                    left = bars.left; top = bars.top;
                    right = bars.right; bottom = bars.bottom;
                } else {
                    left = insets.getSystemWindowInsetLeft();
                    top = insets.getSystemWindowInsetTop();
                    right = insets.getSystemWindowInsetRight();
                    bottom = insets.getSystemWindowInsetBottom();
                }
                view.setPadding(left, top, right, bottom);
                return insets;
            });
            root.requestApplyInsets();
        }
        float widthDp = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density;
        View contentView = findViewById(R.id.content);
        if (contentView != null && widthDp > 720) {
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    dp(720), ViewGroup.LayoutParams.WRAP_CONTENT);
            params.gravity = Gravity.CENTER_HORIZONTAL;
            contentView.setLayoutParams(params);
        }
        if (Build.VERSION.SDK_INT >= 26) {
            int[] navIds = {R.id.nav_home, R.id.nav_game, R.id.nav_messages,
                    R.id.nav_report, R.id.nav_profile};
            for (int id : navIds) {
                TextView nav = findViewById(id);
                if (nav != null) {
                    nav.setAutoSizeTextTypeUniformWithConfiguration(
                            9, 14, 1, TypedValue.COMPLEX_UNIT_SP);
                }
            }
        }
    }

    // Largura útil da tela em dp, para disco e botões do Player
    // caberem em celular pequeno e aproveitarem tela grande.
    private float screenWidthDp() {
        return getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density;
    }

    // Atualização periódica curta: mensagem, seguidor, curtida e vídeo
    // novo cruzam em até 25 segundos com internet e aplicativo aberto.
    private void schedulePeriodicRefresh() {
        handler.postDelayed(() -> {
            refreshRemoteVideos();
            // Todos os dados registrados vão automaticamente para o
            // Firebase em até 30 segundos, sem esquecer nenhum.
            autoSyncProfile(false);
            RemoteVideos.registerPendingLocal(this);
            startFollowersListener();
            startUnreadListener();
            startLikesListener();
            startCommentsListener();
            startNewVideosListener();
            checkFollowedLives();
            Presence.heartbeat();
            schedulePeriodicRefresh();
        }, 45_000L);
    }

    // Notificação de live de quem a pessoa segue (Marco): confere
    // lives ativas e avisa uma vez por live, no sininho e na tela.
    private long lastFollowedLivesCheckAt = 0L;
    // Escuta do mensageiro: Firestore avisa "tem live no ar"
    // na hora (liveSessions ativas), sem ficar perguntando.
    private ListenerRegistration liveSessionsListener;
    private final java.util.Set<String> followedLiveUids =
            new java.util.HashSet<>();

    private void checkFollowedLives() {
        String myUid = AccountSync.currentUid();
        if (myUid.isEmpty()) return;
        // Atualiza quem segue no maximo a cada 5 minutos; o
        // aviso da live em si chega pelo ouvinte, na hora.
        long now = System.currentTimeMillis();
        if (now - lastFollowedLivesCheckAt >= 300_000L) {
            lastFollowedLivesCheckAt = now;
            RealFollows.listFollowing(myUid,
                    new RealFollows.FollowersCallback() {
                @Override public void onResult(
                        List<RealFollows.Follower> following) {
                    followedLiveUids.clear();
                    for (RealFollows.Follower person : following) {
                        followedLiveUids.add(person.uid);
                    }
                }
                @Override public void onError(String message) { }
            });
        }
        if (liveSessionsListener != null) return;
        try {
            liveSessionsListener =
                    com.google.firebase.firestore
                            .FirebaseFirestore.getInstance()
                    .collection("liveSessions")
                    .whereEqualTo("active", true).limit(20)
                    .addSnapshotListener((snap, error) -> {
                        if (snap == null) return;
                        SharedPreferences prefs =
                                VideoStore.prefs(this);
                        long cutoff = System.currentTimeMillis()
                                - 10 * 60_000L;
                        for (com.google.firebase.firestore
                                .QueryDocumentSnapshot doc : snap) {
                            String hostUid = doc.getString("uid");
                            Long updated =
                                    doc.getLong("updatedAt");
                            String liveStatus =
                                    doc.getString("status");
                            if (hostUid == null
                                    || hostUid.equals(myUid)
                                    || !followedLiveUids
                                            .contains(hostUid)
                                    || "encerrada".equals(liveStatus)
                                    || updated == null
                                    || updated < cutoff) continue;
                            String liveId =
                                    doc.getString("liveId");
                            Long started =
                                    doc.getLong("startedAt");
                            String key = "live_notified_"
                                    + hostUid + "_"
                                    + (liveId != null
                                            && !liveId.isEmpty()
                                            ? liveId
                                            : (started == null
                                                    ? updated
                                                    : started));
                            if (prefs.getBoolean(key, false)) {
                                continue;
                            }
                            prefs.edit().putBoolean(key, true)
                                    .apply();
                            String name = doc.getString("name");
                            String username =
                                    doc.getString("username");
                            String label = name == null
                                    || name.isEmpty()
                                    ? "@" + (username == null
                                            ? "" : username)
                                    : name;
                            String notice = "🔴 " + label
                                    + " está ao vivo agora! "
                                    + "Toque na aba Live "
                                    + "para entrar.";
                            VideoStore.addNotification(
                                    this, notice);
                            setUnreadBadge(true);
                            Toast.makeText(this, notice,
                                    Toast.LENGTH_LONG).show();
                        }
                    });
        } catch (Exception ignored) { }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleProfileIntent(intent);
        handleEmailLinkIntent(intent);
        if (!handleOpenSectionIntent(intent)) {
            show("home");
        }
    }

    // Link de entrada recebido por e-mail: confirma o e-mail, sem senha
    // e sem verificação facial. Só digitar o e-mail não entra sozinho.
    private void handleEmailLinkIntent(Intent intent) {
        if (intent == null || intent.getData() == null) return;
        handleEmailLink(intent.getData().toString(), "");
    }

    // Conclui a entrada pelo link do e-mail, tenha ele aberto direto no
    // aplicativo ou sido colado pela pessoa dentro do Via Láxia.
    private void handleEmailLink(String link, String typedEmail) {
        if (!AccountSync.isEmailSignInLink(link)) {
            Toast.makeText(this, "Esse link não é o link de entrada. "
                    + "Copie o link azul do e-mail e cole aqui no aplicativo.",
                    Toast.LENGTH_LONG).show();
            show("home");
            return;
        }
        Toast.makeText(this, "Confirmando seu e-mail e entrando...",
                Toast.LENGTH_SHORT).show();
        AccountSync.completeEmailSignInLink(this, link, typedEmail, new AccountSync.Callback() {
            @Override public void onSuccess(String message) {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                AccountSync.prepareLocalProfileForUid(
                        MainActivity.this, AccountSync.currentUid());
                ownProfileSyncTried = false;
                AccountSync.loadProfile(MainActivity.this, new AccountSync.Callback() {
                    @Override public void onSuccess(String syncMessage) {
                        autoSyncProfile(true);
                        startFollowersListener();
                        show("home");
                    }
                    @Override public void onError(String syncMessage) {
                        autoSyncProfile(false);
                        startFollowersListener();
                        show("home");
                    }
                });
            }
            @Override public void onError(String message) {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                show("account_login");
            }
        });
    }

    // Link vialaxia://perfil/@nome tocado fora do aplicativo (WhatsApp etc.).
    private void handleProfileIntent(Intent intent) {
        if (intent == null || intent.getData() == null) return;
        String username = PublicProfileSearch.extractUsername(intent.getData().toString());
        if (!username.isEmpty()) pendingProfileUsername = username;
    }

    private long lastResumeWorkAt = 0L;

    @Override
    protected void onResume() {
        super.onResume();
        if (negocianteView != null && negocianteView.isAttachedToWindow()) {
            startNegocianteAnimation(negocianteView);
        }
        // 0.47.57: serviço de aviso (Som 2, dois toques) religado
        // a cada volta ao aplicativo — cobre identidade criada
        // depois da abertura e serviço parado pelo sistema.
        updateOpenScreenPrefs();
        if (notificationPermissionGranted()) {
            startMessageNotificationService();
        }
        // 0.47.48 (ANR): voltar ao aplicativo não reconstrói o
        // feed nem repete sincronização/listeners se acabou de
        // fazer isso — era trabalho pesado repetido na tela
        // principal a cada volta (notificação, troca de app).
        // 0.47.51 (Marco): copiou o Pix e saiu para o banco —
        // voltar cai DIRETO nos vídeos tocando. Nada de reconstruir
        // a tela branca, código verde de novo ou contagem reiniciada.
        // O ouvinte do pedido continua vivo atrás e avisa uma vez
        // só quando o pagamento confirmar.
        restorePixAnalysisIfNeeded();
        if ("pix_payment".equals(section) && pixCopied
                && pixOrderId != null) {
            show("home");
            Toast.makeText(this, pixAnalysisSummary(),
                    Toast.LENGTH_LONG).show();
        } else if ("pix_payment".equals(section)) {
            resumePixPaymentScreen();
        } else if ("home".equals(section)) {
            // Sair destruiu o player (áudio cortado de propósito):
            // redesenha o vídeo atual para tocar de verdade, sem
            // página preta sem player e sem remontar/embaralhar o
            // feed inteiro (nem queimar "vistos" novos).
            boolean playerAlive = (currentYoutubeWebView != null
                    && currentYoutubeWebView.getParent() != null)
                    || currentVideoView != null
                    || currentExoPlayer != null
                    || multiEngineRouter.isActive();
            if (!playerAlive && !feedItems.isEmpty()
                    && feedContainer != null) {
                if (feedIndex < 0) feedIndex = 0;
                if (feedIndex >= feedItems.size()) {
                    feedIndex = feedItems.size() - 1;
                }
                renderFeedItem(feedItems.get(feedIndex));
            } else if (feedItems.isEmpty() && feedContainer != null) {
                show("home");
            } else if (!userPausedVideo) {
                resumeCurrentPlayback();
            }
        } else if (feedContainer != null && !"game".equals(section)) {
            // 0.47.78 (ANR perfil, foto do Marco): voltar ao app
            // com o perfil ja montado nao remonta a tela inteira
            // (cabecalho + grade de 60 celulas + miniaturas).
            // A tela continua viva atras; so remonta se vazia.
            boolean profileAlreadyBuilt =
                    ("profile".equals(section)
                            || "creator".equals(section)
                            || "remote_profile".equals(section)
                            || "official_profile".equals(section))
                            && content != null
                            && content.getChildCount() > 0;
            if (!profileAlreadyBuilt) show(section);
        }
        long resumeNow = System.currentTimeMillis();
        if (resumeNow - lastResumeWorkAt < 30_000L) {
            Presence.heartbeat();
            return;
        }
        lastResumeWorkAt = resumeNow;
        if (AccountSync.isSignedIn()) {
            AccountSync.prepareLocalProfileForUid(this, AccountSync.currentUid());
        }
        boolean syncedForMe = "synced".equals(
                VideoStore.prefs(this).getString("profile_sync_state", ""))
                && AccountSync.currentUid().equals(
                        VideoStore.prefs(this).getString("profile_sync_uid", ""));
        if (!syncedForMe) {
            autoSyncProfile(false);
        }
        refreshRemoteVideos();
        RemoteVideos.registerPendingLocal(this);
        startFollowersListener();
        startUnreadListener();
        startLikesListener();
        startCommentsListener();
        startNewVideosListener();
        Presence.heartbeat();
        scheduleVideoRelease();
    }

    // Vídeos públicos aprovados do servidor entram no feed junto dos
    // exemplos locais. Sem regras publicadas/sem internet, fica só local
    // e a tela de Adicionar amigos avisa com clareza.
    // 0.47.25: compartimento + catálogo embutido fora da thread
    // principal (era a causa do ANR na abertura). Quando chega, se
    // o feed ainda está vazio, mostra o primeiro vídeo na hora.
    private boolean feedCacheLoading;


    // 0.47.79 (Marco): clicou no ícone, aparece a bolinha
    // carregando com contagem colorida de 1 até 250 antes da
    // tela de vídeos. A contagem reflete etapas reais:
    // catálogo, fila do feed, primeiro vídeo preparado e
    // janela de 3 aquecendo. Teto de 30 s: rede falhou, entra
    // mesmo assim com o que tiver ao fim da contagem. Só lê
    // bandeiras já existentes, em ciclos curtos na tela
    // principal — nada pesado, sem ANR.
    private void showEntryLoading() {
        try {
            View root = findViewById(R.id.root_layout);
            if (!(root instanceof FrameLayout)) return;
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setBackgroundColor(Color.BLACK);
            box.setClickable(true);
            TextView title = new TextView(this);
            title.setText("ViaLáxia");
            title.setTextColor(Color.parseColor("#FFD700"));
            title.setTextSize(30);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setGravity(Gravity.CENTER);
            box.addView(title);
            FrameLayout ringBox = new FrameLayout(this);
            entryLoadingRing = new ProgressBar(this, null,
                    android.R.attr.progressBarStyleHorizontal);
            // Anel: usa o drawable circular do sistema via
            // ProgressBar indeterminado atrás do número; o
            // progresso real aparece no % e na barrinha.
            entryLoadingRing.setMax(ENTRY_LOADING_MAX_COUNT);
            entryLoadingRing.setProgress(0);
            FrameLayout.LayoutParams ringParams =
                    new FrameLayout.LayoutParams(dp(150), dp(12));
            ringParams.gravity = Gravity.CENTER;
            ringBox.addView(entryLoadingRing, ringParams);
            ProgressBar spinner = new ProgressBar(this);
            spinner.setIndeterminate(true);
            FrameLayout.LayoutParams spinParams =
                    new FrameLayout.LayoutParams(dp(140), dp(140));
            spinParams.gravity = Gravity.CENTER;
            ringBox.addView(spinner, spinParams);
            entryLoadingPercent = new TextView(this);
            entryLoadingPercent.setText("0%");
            entryLoadingPercent.setTextColor(Color.WHITE);
            entryLoadingPercent.setTextSize(34);
            entryLoadingPercent.setTypeface(Typeface.DEFAULT_BOLD);
            entryLoadingPercent.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams pctParams =
                    new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT);
            pctParams.gravity = Gravity.CENTER;
            ringBox.addView(entryLoadingPercent, pctParams);
            LinearLayout.LayoutParams ringBoxParams =
                    new LinearLayout.LayoutParams(dp(180), dp(180));
            ringBoxParams.topMargin = dp(24);
            box.addView(ringBox, ringBoxParams);
            TextView loadingWord = new TextView(this);
            loadingWord.setText("Carregando");
            loadingWord.setTextColor(Color.WHITE);
            loadingWord.setTextSize(22);
            loadingWord.setTypeface(Typeface.DEFAULT_BOLD);
            loadingWord.setGravity(Gravity.CENTER);
            box.addView(loadingWord);
            entryLoadingCount = new TextView(this);
            entryLoadingCount.setText("1");
            entryLoadingCount.setTextColor(Color.parseColor("#FFD700"));
            entryLoadingCount.setTextSize(28);
            entryLoadingCount.setTypeface(Typeface.DEFAULT_BOLD);
            entryLoadingCount.setGravity(Gravity.CENTER);
            box.addView(entryLoadingCount);
            entryLoadingStage = new TextView(this);
            entryLoadingStage.setText("Carregando os vídeos…");
            entryLoadingStage.setTextColor(Color.parseColor("#CFCFD8"));
            entryLoadingStage.setTextSize(16);
            entryLoadingStage.setGravity(Gravity.CENTER);
            box.addView(entryLoadingStage);
            entryLoadingOverlay = box;
            ((FrameLayout) root).addView(box,
                    new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT));
            entryLoadingStartedAt = System.currentTimeMillis();
            handler.postDelayed(this::tickEntryLoading, 150);
        } catch (Throwable ignored) {
            entryLoadingDone = true;
        }
    }

    private void tickEntryLoading() {
        if (entryLoadingDone || entryLoadingOverlay == null) return;
        long waited = System.currentTimeMillis()
                - entryLoadingStartedAt;
        int target = 25;
        String stage = "Carregando os vídeos…";
        if (feedCatalogLoaded || !remoteVideos.isEmpty()) {
            target = 112;
            stage = "Catálogo carregado…";
        }
        if (!feedItems.isEmpty()) {
            target = 175;
            stage = "Preparando o primeiro vídeo…";
        }
        if (currentExoRendered || currentYoutubeWebView != null
                || currentVideoView != null
                || multiEngineRouter.isPlaying()) {
            target = 220;
            stage = "Carregando os próximos vídeos…";
        }
        // Durante a bolinha, aquece a janela dos próximos
        // vídeos no cache o máximo possível (um por vez, em
        // segundo plano; a própria função tem as travas).
        if (!feedItems.isEmpty()) warmNextVideosCache();
        boolean windowWarm = preloadExoPlayer != null
                || cacheWarmRunning || !cacheWarmedUris.isEmpty()
                || feedItems.size() < 4
                || isSlowNetwork() || isWeakDeviceForPreload();
        if (target >= 220 && windowWarm) {
            target = ENTRY_LOADING_MAX_COUNT;
        }
        // Piso pelo relógio: mesmo se uma etapa atrasar, a
        // contagem avança um número por vez e chega a 250 no
        // teto de 30 s, sem pular direto para o fim.
        int deadlineTarget = 1 + (int) Math.min(
                ENTRY_LOADING_MAX_COUNT - 1,
                waited * (ENTRY_LOADING_MAX_COUNT - 1)
                        / ENTRY_LOADING_MAX_MS);
        target = Math.max(target, deadlineTarget);
        if (waited >= ENTRY_LOADING_MAX_MS) {
            target = ENTRY_LOADING_MAX_COUNT;
        }
        // Contagem 1, 2, 3 ... até 250, sem pular número e
        // sem voltar. Ao chegar em 250, conclui e libera a
        // tela de vídeos.
        entryLoadingShown = Math.min(target,
                Math.max(1, entryLoadingShown + 1));
        if (entryLoadingRing != null) {
            entryLoadingRing.setProgress(entryLoadingShown);
        }
        // Animação pedida pelo Marco: cada número da contagem
        // com uma cor diferente (paleta viva, legível no fundo
        // escuro), mudando a cada número de 1 até 250.
        int[] countColors = {
                0xFFFFD700, 0xFFFF5252, 0xFF40C4FF, 0xFF69F0AE,
                0xFFFF40FF, 0xFFFFAB40, 0xFF7C4DFF, 0xFF00E5FF,
                0xFFFF6E40, 0xFFB2FF59, 0xFFFF4081, 0xFF18FFFF
        };
        int countColor = countColors[
                (entryLoadingShown - 1) % countColors.length];
        if (entryLoadingPercent != null) {
            entryLoadingPercent.setText(
                    (entryLoadingShown * 100
                            / ENTRY_LOADING_MAX_COUNT) + "%");
            entryLoadingPercent.setTextColor(countColor);
        }
        if (entryLoadingCount != null) {
            entryLoadingCount.setText(
                    String.valueOf(entryLoadingShown));
            entryLoadingCount.setTextColor(countColor);
        }
        if (entryLoadingStage != null) {
            entryLoadingStage.setText(
                    entryLoadingShown >= ENTRY_LOADING_MAX_COUNT
                            ? "Pronto!" : stage);
        }
        if (entryLoadingShown >= ENTRY_LOADING_MAX_COUNT) {
            finishEntryLoading();
            return;
        }
        // Se a tela principal atrasar um ciclo, acelera só o
        // ritmo dos próximos números (ainda um por vez) para
        // não passar muito do teto de 30 s.
        int remainingCount = ENTRY_LOADING_MAX_COUNT
                - entryLoadingShown;
        long remainingMs = ENTRY_LOADING_MAX_MS - waited;
        long delayMs = remainingMs <= 0 ? 4L : Math.max(4L,
                Math.min(40L, remainingMs
                        / Math.max(1, remainingCount)));
        handler.postDelayed(this::tickEntryLoading, delayMs);
    }

    private void finishEntryLoading() {
        entryLoadingDone = true;
        // Contagem 1-250 só aquece a janela da frente. A fila
        // longa de cache começa depois que a tela de vídeos é
        // liberada, em segundo plano, sem segurar a entrada.
        handler.postDelayed(this::warmNextVideosCache, 500L);
        View overlay = entryLoadingOverlay;
        entryLoadingOverlay = null;
        if (overlay == null) return;
        handler.postDelayed(() -> {
            try {
                if (overlay.getParent() instanceof FrameLayout) {
                    ((FrameLayout) overlay.getParent())
                            .removeView(overlay);
                }
            } catch (Throwable ignored) {
            }
        }, 250);
    }

    private void loadFeedCacheInBackground() {
        if (feedCacheLoading) return;
        feedCacheLoading = true;
        new Thread(() -> {
            List<VideoStore.VideoItem> loaded =
                    RemoteVideos.loadFeedCache(MainActivity.this);
            runOnUiThread(() -> {
                feedCacheLoading = false;
                if (loaded == null || loaded.isEmpty()) return;
                feedCatalogLoaded = true;
                if (remoteVideos.isEmpty()) {
                    remoteVideos = loaded;
                } else {
                    java.util.Set<String> present = new HashSet<>();
                    for (VideoStore.VideoItem v : remoteVideos) {
                        present.add(v.id);
                        present.add(feedVideoKey(v));
                    }
                    for (VideoStore.VideoItem v : loaded) {
                        if (present.contains(v.id)
                                || present.contains(feedVideoKey(v))) {
                            continue;
                        }
                        present.add(v.id);
                        present.add(feedVideoKey(v));
                        remoteVideos.add(v);
                    }
                }
                if ("home".equals(section) && mainFeedQueue) {
                    if (feedItems.isEmpty()) {
                        renderFeed();
                    } else if (feedItems.size() < FEED_PAGE_SIZE) {
                        // Abertura so com locais: completa a fila
                        // com o catalogo que acabou de chegar.
                        loadNextFeedPage();
                    }
                }
            });
        }).start();
    }

    private void refreshRemoteVideos() {
        if (!AccountSync.isSignedIn()) {
            // 0.47.9: sem identidade ainda, o feed ficava vazio para sempre
            // nesta abertura (a busca nem tentava). Cria a identidade
            // anônima e busca assim que ela ficar pronta.
            ensureIdentityInBackground();
            return;
        }
        long now = System.currentTimeMillis();
        // Cache leve: com vídeos já na mão, não refaz a busca a cada
        // abertura de tela; 30 s basta e o feed responde na hora.
        // Com o catálogo grande já na mão, buscar de novo a cada
        // 30 s só gastava leitura/bateria: 10 min basta para os
        // vídeos novos entrarem; vazio continua tentando rápido.
        if (now - remoteVideosFetchedAt
                < (remoteVideos.isEmpty() ? 5_000
                        : remoteVideos.size() > 500 ? 600_000 : 30_000)) {
            return;
        }
        remoteVideosFetchedAt = now;
        RemoteVideos.fetchApproved(new RemoteVideos.FetchCallback() {
            @Override public void onResult(List<VideoStore.VideoItem> videos) {
                if (videos != null && !videos.isEmpty()) {
                    feedCatalogLoaded = true;
                }
                // Compartimento: junta os novos com os que já
                // estavam guardados no aparelho, sem perder a lista
                // grande quando o Firebase responde só uma parte.
                java.util.LinkedHashMap<String, VideoStore.VideoItem>
                        merged = new java.util.LinkedHashMap<>();
                java.util.Set<String> mergedKeys = new HashSet<>();
                for (VideoStore.VideoItem v : videos) {
                    if (mergedKeys.add(feedVideoKey(v))) {
                        merged.put(v.id, v);
                    }
                }
                for (VideoStore.VideoItem v : remoteVideos) {
                    if (!merged.containsKey(v.id)
                            && mergedKeys.add(feedVideoKey(v))) {
                        merged.put(v.id, v);
                    }
                }
                remoteVideos = new ArrayList<>(merged.values());
                remoteVideosError = "";
                mergeOfficialVideos(videos);
                RemoteVideos.saveFeedCache(MainActivity.this, videos);
                if (!"home".equals(section)) return;
                if (feedItems.isEmpty() || showingSearchResults) {
                    renderFeed();
                    return;
                }
                // 0.47.17: já tem vídeo tocando (cache local): não
                // reconstrói o feed nem reinicia o vídeo da tela;
                // só acrescenta os novos no fim da fila.
                loadPersistentSeen();
                java.util.Set<String> present = new HashSet<>();
                for (VideoStore.VideoItem v : feedItems) {
                    present.add(v.id);
                    present.add(feedVideoKey(v));
                }
                List<VideoStore.VideoItem> fresh = new ArrayList<>();
                for (VideoStore.VideoItem v : videos) {
                    if (v.durationSeconds > 60) continue;
                    if (v.remote
                            && !RemoteVideos.isPlayableFeedUri(v.uri)) {
                        continue;
                    }
                    if (isBrokenFeedVideo(v)) continue;
                    if (feedVideoSeen(v)) continue;
                    if (feedVideoSessionSeen(v)) continue;
                    if (present.contains(v.id)
                            || present.contains(feedVideoKey(v))) {
                        continue;
                    }
                    present.add(v.id);
                    present.add(feedVideoKey(v));
                    fresh.add(v);
                }
                // 0.47.56: novos entram respeitando a janela de
                // 10 autores a partir do fim da fila atual (antes
                // só evitava o mesmo autor colado na virada).
                // Teto por chegada: o resto entra nas próximas
                // páginas a partir do catálogo, sem travar a tela
                // ordenando milhares de uma vez.
                List<VideoStore.VideoItem> ordered =
                        FeedOrder.order(fresh,
                                MainActivity.this::feedOrderAuthorKey,
                                feedWindowSeed(true),
                                Math.min(fresh.size(),
                                        FEED_PAGE_SIZE * 3),
                                new Random());
                // Entra na fila sem marcar "visto": visto é só
                // quando aparecer na tela.
                feedItems.addAll(ordered);
                if (feedItems.size() < FEED_PAGE_SIZE) {
                    loadNextFeedPage();
                }
                feedTotal = feedItems.size();
                preloadNextYoutubeVideos();
            }
            @Override public void onError(String message) {
                // Firebase não respondeu: o compartimento local
                // responde pelo aplicativo e o feed continua.
                remoteVideosError = message == null ? "" : message;
                if (remoteVideos.isEmpty()) {
                    loadFeedCacheInBackground();
                    return;
                }
                if ("home".equals(section) && feedItems.isEmpty()) {
                    renderFeed();
                }
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (profileFeedMode && "home".equals(section)) show(profileFeedReturn);
        else if ("official_profile".equals(section)) show(officialReturn);
        else if ("conversation".equals(section)) show(conversationReturn);
        else if ("public_profile".equals(section) || "remote_profile".equals(section)) show(selectedProfileReturn);
        else if (isSettingsSubpage(section)) show("settings");
        else if (isProfileMenuPage(section)) show("profile_menu");
        else if ("diamond_shop".equals(section)) show("profile");
        else if ("pix_payment".equals(section) || "gifts".equals(section)) show("home");
        else if ("settings".equals(section) || "profile_menu".equals(section) || "server".equals(section)
                || "creator".equals(section) || "mv_shop".equals(section) || "mv_credit".equals(section)
                || "friends".equals(section)) show("profile");
        else if (!"home".equals(section)) show("home");
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        stopNegocianteAnimation();
        // 0.47.57 (anti-travamento): câmera/microfone do suporte e
        // do bate-papo desligam também no fechamento direto.
        closeSupportPhotoCapture();
        cancelSupportRecording();
        stopChatRecorderOnLeave();
        stopPixPaymentWatch();
        stopConversationListeners();
        if (followersListener != null) followersListener.remove();
        followersListener = null;
        if (liveSessionsListener != null) {
            liveSessionsListener.remove();
        }
        liveSessionsListener = null;
        if (globalSharpnessListener != null) {
            globalSharpnessListener.remove();
        }
        globalSharpnessListener = null;
        if (unreadListener != null) unreadListener.remove();
        unreadListener = null;
        if (newVideosListener != null) newVideosListener.remove();
        newVideosListener = null;
        for (ListenerRegistration registration : likesListeners) registration.remove();
        likesListeners.clear();
        for (ListenerRegistration registration : commentsListeners) registration.remove();
        commentsListeners.clear();
        stopLocalPlayer();
        releaseCurrentExo();
        multiEngineRouter.release();
        releasePreloadExo();
        for (WebView webView : new ArrayList<>(youtubePool.values())) {
            destroyYoutubeWebView(webView);
        }
        youtubePool.clear();
        destroyYoutubeWebView(spareYoutubeWebView);
        spareYoutubeWebView = null;
        if (currentYoutubeWebView != null) {
            destroyYoutubeWebView(currentYoutubeWebView);
            currentYoutubeWebView = null;
        }
        if (diamondBilling != null) diamondBilling.end();
        stopDiamondBalanceListeners();
        stopSupportChatListener();
        stopVoiceSearchAnimator();
        cancelRemoteProfileRefresh();
        handler.removeCallbacksAndMessages(null);
        try {
            ConnectivityManager manager =
                    (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (manager != null && networkCallback != null) {
                manager.unregisterNetworkCallback(networkCallback);
            }
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    // ANR/memoria (Marco): sistema pediu memoria, solta tudo
    // que nao e o video da tela: pre-carga, WebViews paradas
    // e miniaturas. Nada de tres motores carregados juntos.
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level < android.content.ComponentCallbacks2
                .TRIM_MEMORY_RUNNING_LOW) {
            return;
        }
        releasePreloadExo();
        java.util.List<String> drop = new ArrayList<>();
        for (String id : youtubePool.keySet()) {
            if (!id.equals(currentYoutubeId)) drop.add(id);
        }
        for (String id : drop) {
            destroyYoutubeWebView(youtubePool.remove(id));
        }
        destroyYoutubeWebView(spareYoutubeWebView);
        spareYoutubeWebView = null;
        synchronized (thumbCache) {
            thumbCache.clear();
        }
        hideDecisionCache.clear();
        blockedOwnerCache.clear();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        onTrimMemory(android.content.ComponentCallbacks2
                .TRIM_MEMORY_COMPLETE);
    }

    @Override
    protected void onPause() {
        stopNegocianteAnimation();
        super.onPause();
        // 0.47.57: minimizou/saiu — câmera e microfone do suporte
        // desligam, e o aviso de mensagem volta a apitar (a tela
        // aberta não está mais na frente da pessoa).
        clearOpenScreenPrefs();
        closeSupportPhotoCapture();
        cancelSupportRecording();
        // 0.47.56: grava os vistos ao sair, para não repetir
        // vídeo ao reabrir mesmo fechando logo depois de assistir.
        if (persistentSeenLoaded
                && System.currentTimeMillis() - lastSeenSavedAt > 1000L) {
            savePersistentSeen();
        }
        // 0.47.43: saiu/minimizou o Via Láxia, a reprodução para
        // de verdade — nada de vídeo ou áudio tocando fora.
        pauseAllPlayback();
        Presence.setOffline();
    }

    @Override
    protected void onStop() {
        super.onStop();
        pauseAllPlayback();
    }

    // Para TODOS os tocadores: o da tela, os pré-carregados do
    // pool, o reserva e o tocador local. Ao voltar, o onResume
    // redesenha a seção e o vídeo retoma limpo.
    private void pauseAllPlayback() {
        pauseCurrentVideo();
        // Sair do feed/app solta também o próximo direto
        // pré-carregado: nada de som, rede ou decodificador preso
        // atrás de outra tela (banco, pagamento, perfil).
        releasePreloadExo();
        for (WebView webView : youtubePool.values()) {
            try {
                webView.evaluateJavascript(
                        "var v=document.querySelector('video');"
                        + "if(v){v.pause();v.muted=true;}", null);
                webView.onPause();
            } catch (Exception ignored) {
            }
        }
        if (spareYoutubeWebView != null) {
            try { spareYoutubeWebView.onPause(); }
            catch (Exception ignored) { }
        }
        if (localPlayer != null) {
            try {
                if (localPlayer.isPlaying()) localPlayer.pause();
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Sincronização automática do perfil: logo após entrar/criar conta, ao
     * completar/editar o perfil, ao abrir o aplicativo e quando a internet
     * volta. Não depende de tocar em "Sincronizar perfil agora" (o botão
     * continua como caminho manual). Se as regras do Firestore ainda não
     * foram publicadas, avisa com clareza uma vez e tenta de novo depois.
     */
    private void autoSyncProfile(boolean notify) {
        if (!AccountSync.isSignedIn() || profileSyncInFlight) return;
        // 0.47.62 (ANR): perfil ja sincronizado nao sincroniza de
        // novo a cada 45 s. Cada sync decodificava a foto do
        // perfil em tamanho cheio na tela principal e reescrevia
        // o perfil no Firebase, com o video tocando. So de novo
        // apos 10 min, se ainda nao sincronizou, se falhou antes
        // ou se foi pedido explicitamente (notify).
        if (!notify && profileSyncRetryCount == 0
                && System.currentTimeMillis() - lastProfileSyncAt
                        < 600_000L
                && "synced".equals(VideoStore.prefs(this)
                        .getString("profile_sync_state", ""))
                && AccountSync.currentUid().equals(
                        VideoStore.prefs(this)
                                .getString("profile_sync_uid", ""))) {
            return;
        }
        // Nunca sincronizar nome/@ da conta anterior na conta atual.
        AccountSync.prepareLocalProfileForUid(this, AccountSync.currentUid());
        String username = VideoStore.prefs(this).getString("profile_username", "");
        if (ProfileStore.usernameError(username, null) != null) {
            // 0.47.11: @ local inválido/vazio não pode travar a
            // sincronização para sempre. Baixa o perfil do servidor uma
            // vez; depois disso sincroniza de qualquer jeito (o
            // AccountSync gera um @ válido se continuar sem @), em vez
            // de só tentar quando nome+@+e-mail estivessem completos.
            String uid = AccountSync.currentUid();
            if (uid.equals(profileLoadDoneUid)) {
                startProfileSync(notify);
                return;
            }
            if (!uid.equals(profileLoadTriedUid)) {
                profileLoadTriedUid = uid;
                AccountSync.loadProfile(this, new AccountSync.Callback() {
                    @Override public void onSuccess(String message) {
                        profileLoadDoneUid = uid;
                        startProfileSync(notify);
                        show(section);
                    }
                    @Override public void onError(String message) {
                        profileLoadDoneUid = uid;
                    }
                });
            }
            return;
        }
        startProfileSync(notify);
    }

    private void startProfileSync(boolean notify) {
        if (!AccountSync.isSignedIn() || profileSyncInFlight) return;
        profileSyncInFlight = true;
        lastProfileSyncAt = System.currentTimeMillis();
        AccountSync.syncProfile(this, new AccountSync.Callback() {
            @Override public void onSuccess(String message) {
                profileSyncInFlight = false;
                boolean wasPending = profileSyncRetryCount > 0 || profileSyncFailureShown;
                profileSyncRetryCount = 0;
                profileSyncFailureShown = false;
                handler.removeCallbacksAndMessages("profile_sync_retry");
                if (notify || wasPending) {
                    Toast.makeText(MainActivity.this,
                            "Perfil sincronizado. Outra conta já pode achar você pelo nome ou @.",
                            Toast.LENGTH_LONG).show();
                }
                if ("friends".equals(section)) show("friends");
            }
            @Override public void onError(String message) {
                profileSyncInFlight = false;
                profileSyncRetryCount++;
                if (notify || !profileSyncFailureShown) {
                    profileSyncFailureShown = true;
                    Toast.makeText(MainActivity.this, message
                            + " Vou tentar sincronizar de novo automaticamente.",
                            Toast.LENGTH_LONG).show();
                }
                scheduleProfileSyncRetry();
                if ("friends".equals(section)) show("friends");
            }
        });
    }

    private void scheduleProfileSyncRetry() {
        handler.removeCallbacksAndMessages("profile_sync_retry");
        // Novas tentativas rápidas: bem dentro de um minuto quando há internet.
        long[] delays = {5_000L, 15_000L, 30_000L, 60_000L, 120_000L, 300_000L};
        long delay = delays[Math.min(profileSyncRetryCount - 1, delays.length - 1)];
        handler.postAtTime(() -> autoSyncProfile(false),
                "profile_sync_retry", android.os.SystemClock.uptimeMillis() + delay);
    }

    private void watchConnectivity() {
        try {
            ConnectivityManager manager =
                    (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (manager == null) return;
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network network) {
                    handler.post(() -> {
                        // Internet voltou: sincroniza perfil e vídeos pendentes.
                        profileSyncRetryCount = 0;
                        autoSyncProfile(false);
                        remoteVideosFetchedAt = 0;
                        refreshRemoteVideos();
                        RemoteVideos.registerPendingLocal(MainActivity.this);
                        handler.postDelayed(
                                MainActivity.this::warmNextVideosCache,
                                1000L);
                    });
                }
            };
            manager.registerDefaultNetworkCallback(networkCallback);
        } catch (Exception ignored) {
        }
    }

    private boolean anonymousIdentityInFlight = false;

    private void ensureIdentityInBackground() {
        if (AccountSync.isSignedIn()) {
            AccountSync.prepareLocalProfileForUid(this, AccountSync.currentUid());
            return;
        }
        if (anonymousIdentityInFlight) return;
        anonymousIdentityInFlight = true;
        AccountSync.ensureAnonymousIdentity(new AccountSync.Callback() {
            @Override public void onSuccess(String message) {
                anonymousIdentityInFlight = false;
                AccountSync.prepareLocalProfileForUid(
                        MainActivity.this, AccountSync.currentUid());
                autoSyncProfile(false);
                remoteVideosFetchedAt = 0;
                refreshRemoteVideos();
                RemoteVideos.registerPendingLocal(MainActivity.this);
                startFollowersListener();
                startUnreadListener();
                startLikesListener();
                startCommentsListener();
                startNewVideosListener();
                Presence.heartbeat();
            }
            @Override public void onError(String message) {
                anonymousIdentityInFlight = false;
                // Sem travar: vídeos e perfil local continuam funcionando.
            }
        });
    }

    private boolean localProfileReady() {
        SharedPreferences prefs = VideoStore.prefs(this);
        // Sem data de nascimento: dado sensível, fica para a etapa de
        // pagamentos. O perfil completa com nome + @ válido + e-mail válido.
        return !prefs.getString("profile_name", "").trim().isEmpty()
                && ProfileStore.usernameError(
                        prefs.getString("profile_username", ""), null) == null
                && prefs.getString("profile_email", "").trim()
                        .matches("^[^@ ]+@[^@ ]+\\.[^@ ]+$");
    }

    private boolean profileGatePassed() {
        return localProfileReady();
    }

    // Verificação facial removida do fluxo a pedido do dono: depois de
    // e-mail/senha vai direto completar perfil/entrar. Conta antiga não
    // fica travada e nenhum dado já enviado é apagado por esta mudança.
    private boolean faceGatePassed() {
        return true;
    }

    private void maybeOpenFaceVerification() {
        // Desativada: não pede rosto para entrar, publicar ou fazer live.
    }

    private void show(String next) {
        // Sem login no início: vídeos abrem direto. Perfil é pedido só
        // ao tocar em Perfil (nome completo, foto, apelido/@ e e-mail).
        if (!pendingProfileUsername.isEmpty()
                && !"remote_profile".equals(next)) {
            String username = pendingProfileUsername;
            pendingProfileUsername = "";
            openRemoteProfileByUsername(username, "home");
            return;
        }
        if (!"game".equals(next)) stopGame();
        // Áudio só da tela atual: sair do Player para o perfil (ou
        // qualquer outra tela) corta a música do aparelho na hora.
        if (!"player".equals(next)) {
            stopLocalPlayer();
            developerSharpnessRefresh = null;
            developerSharpnessStatus = null;
        }
        if (!"conversation".equals(next)) {
            stopConversationListener();
            stopChatRecorderOnLeave();
        }
        if (!"messages".equals(next)) stopConversationListListener();
        // 0.47.57: sair do suporte desliga câmera/gravação do
        // suporte na hora (nada fica ligado atrás de outra tela).
        if (!"support".equals(next)) {
            closeSupportPhotoCapture();
            cancelSupportRecording();
            // 0.47.64 (ANR concreto): antes o ouvinte do suporte
            // ficava vivo no feed. Mensagem/foto/audio novo
            // entregava ate 100 documentos pesados e reconstruia
            // baloes fora da tela com o video tocando.
            stopSupportChatListener();
        }
        if (!"gifts".equals(next) && !"diamond_shop".equals(next)) {
            stopDiamondBalanceListeners();
        }
        if (!"remote_profile".equals(next)) {
            cancelRemoteProfileRefresh();
        }
        section = next;
        updateOpenScreenPrefs();
        updateNav();
        boolean home = "home".equals(next);
        boolean entry = "account_login".equals(next);
        if (bottomNav != null) bottomNav.setVisibility(entry ? View.GONE : View.VISIBLE);
        if (playerButton != null) playerButton.setVisibility(View.GONE);
        if (!home) searchBarOpen = false;
        if (searchBar != null) {
            searchBar.setVisibility(home && searchBarOpen ? View.VISIBLE : View.GONE);
        }
        topTabs.setVisibility(home && !searchBarOpen ? View.VISIBLE : View.GONE);
        if (topNameMarquee != null) {
            topNameMarquee.setVisibility(home && !searchBarOpen ? View.VISIBLE : View.GONE);
        }
        if (categoryTabs != null) {
            categoryTabs.setVisibility(home && !searchBarOpen ? View.VISIBLE : View.GONE);
        }
        feedContainer.setVisibility(home ? View.VISIBLE : View.GONE);
        contentScroll.setVisibility(home ? View.GONE : View.VISIBLE);
        if ("profile".equals(next) || "public_profile".equals(next)
                || "remote_profile".equals(next)
                || "official_profile".equals(next)) {
            // Só nos perfis: verde-pinho gelatina clarinho meio
            // escuro, vidro comprido sem fim e pedras preciosas
            // transparentes lapidadas de diversas cores/formatos.
            contentScroll.setBackground(new ProfileGemBackgroundDrawable());
        } else if ("creator".equals(next)) {
            // Central do Criador: fundo verde-pinho gelatina, mesma
            // tonalidade verde brilhante da imagem do Player, com
            // brilho diagonal de vidro transparente por cima para
            // chamar a atenção sem esconder o conteúdo.
            GradientDrawable pineGel = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{Color.parseColor("#3DFF73"),
                            Color.parseColor("#00B248"),
                            Color.parseColor("#14532D")});
            GradientDrawable glassShine = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{Color.argb(115, 255, 255, 255),
                            Color.argb(28, 255, 255, 255),
                            Color.argb(0, 255, 255, 255),
                            Color.argb(45, 255, 255, 255)});
            contentScroll.setBackground(new LayerDrawable(
                    new android.graphics.drawable.Drawable[]{
                            pineGel, glassShine}));
        } else {
            contentScroll.setBackgroundColor("account_login".equals(next)
                    ? Color.rgb(43, 26, 18)
                    : "conversation".equals(next) ? Color.rgb(237, 231, 246)
                    : isLightSection(next) ? Color.WHITE : Color.rgb(11, 11, 16));
        }
        contentScroll.scrollTo(0, 0);
        if (home) {
            // Voltar aos vídeos (ex.: depois de copiar o Pix e ir
            // ao banco) reaproveita a fila já montada: player vivo
            // só retoma; player morto redesenha o vídeo atual.
            // Remontar/embaralhar tudo a cada volta travava e
            // queimava vídeos como "vistos" sem assistir.
            if (!mainFeedQueue && !profileFeedMode) {
                renderFeed();
                return;
            }
            if (!feedItems.isEmpty() && currentFeedPage != null) {
                if (feedIndex < 0) feedIndex = 0;
                if (feedIndex >= feedItems.size()) {
                    feedIndex = feedItems.size() - 1;
                }
                boolean playerAlive = (currentYoutubeWebView != null
                        && currentYoutubeWebView.getParent() != null)
                        || currentVideoView != null
                        || currentExoPlayer != null
                        || multiEngineRouter.isActive();
                if (playerAlive) {
                    if (!userPausedVideo) resumeCurrentPlayback();
                } else {
                    renderFeedItem(feedItems.get(feedIndex));
                }
            } else {
                renderFeed();
            }
            return;
        }
        profileFeedMode = false;
        userPausedVideo = false;
        // 0.47.50: sair do feed para qualquer tela corta TODO o
        // áudio (atual + pool pré-carregado + reserva + local).
        // Antes só o atual pausava e um pré-carregado podia tocar
        // sozinho por trás de outra tela (ex.: pagamento Pix).
        pauseAllPlayback();
        if (!"pix_payment".equals(next)) {
            // Só a contagem visual para. O ouvinte do pedido fica
            // vivo para avisar uma vez quando confirmar, mesmo com
            // a pessoa já de volta nos vídeos.
            stopPixCountdown();
            if (pixAnalysisCountdown != null) {
                pixAnalysisCountdown.cancel();
                pixAnalysisCountdown = null;
            }
            if (pixPaymentInFlight && !pixCopied) {
                // Saiu enquanto preparava, sem código na mão:
                // invalida a tentativa para resposta atrasada não
                // criar pedido escondido nem sobrescrever a tela.
                pixAttempt++;
                pixPaymentInFlight = false;
            }
        }
        content.removeAllViews();
        if ("profile".equals(next)) showProfile();
        else if ("official_profile".equals(next)) showOfficialProfile();
        else if ("public_profile".equals(next)) showPublicProfile();
        else if ("remote_profile".equals(next)) showRemoteProfile();
        else if ("conversation".equals(next)) showConversation();
        else if ("profile_menu".equals(next)) showProfileMenu();
        else if ("history".equals(next)) showWatchHistory();
        else if ("offline".equals(next)) showOfflineMode();
        else if ("qr".equals(next)) showQrCode();
        else if ("earn_money".equals(next)) showPreparedProfilePage("Ganhar dinheiro", "Área preparada para criadores acompanharem regras de monetização quando o servidor e os pagamentos oficiais estiverem ligados.\n\nNeste teste local não há dinheiro real, moeda, empréstimo, aposta nem promessa de ganho.");
        else if ("creator".equals(next)) showCreatorStats();
        else if ("gifts".equals(next)) showGifts();
        else if ("diamond_shop".equals(next)) showDiamondShop();
        else if ("pix_payment".equals(next)) {
            if (pixOrderId != null && pixOrderPayload != null) showPixPaymentPayload(pixOrderId, pixOrderDiamonds, pixOrderPayload);
            else if (pixOrderId != null) showPixPayment(pixOrderId, pixOrderDiamonds, pixOrderKey, pixOrderName, pixOrderCity);
            else showPixLoading();
        }
        else if ("boost".equals(next)) showBoost();
        else if ("mv_shop".equals(next)) showVirtualStore();
        else if ("mv_credit".equals(next)) showPreparedProfilePage("Crédito shopping", "Área preparada para benefícios e créditos do Via Láxia quando houver regras oficiais.\n\nNão é dinheiro real neste teste: sem empréstimo, sem moeda, sem aposta e sem promessa de ganho.");
        else if ("request_publications".equals(next)) showRequestPublications();
        else if ("favorite_materials".equals(next)) showFavoriteMaterials();
        else if ("friends".equals(next)) showAddFriends();
        else if ("settings".equals(next)) showSettings();
        else if ("language".equals(next)) showLanguageSettings();
        else if ("phone_link".equals(next)) showPhoneLink();
        else if ("account_management".equals(next)) showAccountManagement();
        else if ("account_login".equals(next)) showAccountLogin();
        else if ("complete_profile".equals(next)) showCompleteProfile();
        else if ("privacy_settings".equals(next)) showPrivacySettings();
        else if ("permissions".equals(next)) showPermissions();
        else if ("push_notifications".equals(next)) showNotificationSettings(true);
        else if ("other_notifications".equals(next)) showNotificationSettings(false);
        else if ("wallet".equals(next)) showWallet();
        else if ("parental".equals(next)) showParentalControl();
        else if ("help".equals(next)) showHelpCenter();
        else if ("about".equals(next)) showAbout();
        else if ("switch_account".equals(next)) showSwitchAccount();
        else if ("server".equals(next)) showServer();
        else if ("music".equals(next)) showMusic();
        else if ("game".equals(next)) showGame();
        else if ("messages".equals(next)) showMessages();
        else if ("support".equals(next)) showSupportScreen();
        else if ("access_board".equals(next)) startActivity(
                new Intent(this, AcessoPrivadoActivity.class));
        else if ("player".equals(next)) showLocalPlayer();
        else showProfile();
    }

    private void updateNav() {
        // Barra inferior preta, ícones e textos brancos; bolinha vermelha
        // no sininho quando chega mensagem/curtida/seguidor novo.
        navHome.setTextColor(Color.WHITE);
        navGame.setTextColor(Color.WHITE);
        navMessages.setTextColor(Color.WHITE);
        navProfile.setTextColor(Color.WHITE);
        int badgeTotal = msgUnreadCount + notifUnreadCount;
        navMessages.setText(badgeTotal > 0
                ? "💬🔴 " + (badgeTotal > 99 ? "99+" : "+" + badgeTotal)
                        + "\nBate-papos"
                : "💬\nBate-papos");
    }

    // Bolinha do sininho com número: +1, +10, +94... conforme mensagens
    // e notificações novas (curtida, comentário, novo seguidor).
    private void setUnreadBadge(boolean value) {
        if (value) {
            notifUnreadCount++;
            VideoStore.prefs(this).edit()
                    .putInt("notif_unread_count", notifUnreadCount).apply();
        } else {
            msgUnreadCount = 0;
            notifUnreadCount = 0;
            VideoStore.prefs(this).edit().putInt("notif_unread_count", 0).apply();
        }
        updateNav();
    }

    private void clearNotificationBadge() {
        notifUnreadCount = 0;
        VideoStore.prefs(this).edit().putInt("notif_unread_count", 0).apply();
        updateNav();
    }

    // Sininho: escuta as conversas da conta mesmo fora da tela Mensagens
    // e conta quantas conversas têm mensagem nova para a bolinha +N.
    // 0.47.44 (Marco): primeira coisa ao abrir a versão nova é
    // pedir a permissão de notificação; sem aceitar, não avança —
    // a atualização necessita do aviso de mensagem dos usuários.
    private boolean notificationPermissionGranted() {
        return Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED;
    }

    private void showNotificationGate() {
        new AlertDialog.Builder(this)
                .setTitle("Ative as notificações 🔔")
                .setMessage("Esta atualização necessita da notificação "
                        + "de aviso dos usuários: quando alguém mandar "
                        + "mensagem para você no Via Láxia, ou o Marco "
                        + "responder no suporte ao cliente, o celular "
                        + "toca os dois toques e mostra quem mandou, "
                        + "com o aplicativo aberto, minimizado ou "
                        + "fechado pela tela de recentes. Tocar no "
                        + "aviso abre a conversa certa.\n\n"
                        + "Sem aceitar, não tem como usar esta "
                        + "atualização.")
                .setCancelable(false)
                .setPositiveButton("Ativar notificações", (d, w) -> {
                    if (Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(new String[]{
                                Manifest.permission.POST_NOTIFICATIONS},
                                REQ_NOTIFICATIONS);
                    }
                })
                .setNeutralButton("Abrir configurações", (d, w) -> {
                    try {
                        Intent intent = new Intent(
                                Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                        intent.putExtra(Settings.EXTRA_APP_PACKAGE,
                                getPackageName());
                        startActivity(intent);
                    } catch (Exception ignored) { }
                    handler.postDelayed(() -> {
                        if (!notificationPermissionGranted()) {
                            showNotificationGate();
                        } else {
                            recreate();
                        }
                    }, 1500);
                })
                .show();
    }

    // 0.47.57: destino do toque na notificação — conversa certa
    // (com a pessoa certa), suporte ao cliente ou lista. Devolve
    // false quando o intent não é de notificação.
    private boolean handleOpenSectionIntent(Intent intent) {
        if (intent == null) return false;
        String target = intent.getStringExtra("open_section");
        if (target == null) return false;
        intent.removeExtra("open_section");
        if ("support".equals(target)) {
            show("support");
            return true;
        }
        if ("conversation".equals(target)) {
            String otherUid = intent.getStringExtra("open_other_uid");
            String otherName = intent.getStringExtra("open_other_name");
            intent.removeExtra("open_other_uid");
            intent.removeExtra("open_other_name");
            if (otherUid != null && !otherUid.isEmpty()
                    && !otherUid.equals(AccountSync.currentUid())) {
                conversationUid = otherUid;
                conversationOwner = otherName == null
                        || otherName.isEmpty() ? "Conversa" : otherName;
                conversationUsername = "";
                conversationReturn = "messages";
                show("conversation");
            } else {
                show("messages");
            }
            return true;
        }
        if ("messages".equals(target)) {
            show("messages");
            return true;
        }
        return false;
    }

    // 0.47.57: o serviço de aviso lê isto para NÃO apitar a
    // mensagem que a pessoa já está vendo na tela (conversa ou
    // suporte abertos na frente dela). Minimizar limpa (onPause).
    private void updateOpenScreenPrefs() {
        try {
            // 0.47.70 (ANR): so grava se mudou. Cada apply()
            // reescreve o arquivo inteiro de preferencias
            // (com a lista gigante de vistos) atras do video.
            boolean supportOpen = "support".equals(section);
            String openUid = "conversation".equals(section)
                    && conversationUid != null ? conversationUid : "";
            android.content.SharedPreferences prefs =
                    VideoStore.prefs(this);
            if (prefs.getBoolean("notif_support_open", false)
                            == supportOpen
                    && openUid.equals(prefs.getString(
                            "notif_open_conversation_uid", ""))) {
                return;
            }
            prefs.edit()
                    .putBoolean("notif_support_open", supportOpen)
                    .putString("notif_open_conversation_uid", openUid)
                    .apply();
        } catch (Exception ignored) { }
    }

    private void clearOpenScreenPrefs() {
        try {
            VideoStore.prefs(this).edit()
                    .putBoolean("notif_support_open", false)
                    .putString("notif_open_conversation_uid", "")
                    .apply();
        } catch (Exception ignored) { }
    }

    private void startMessageNotificationService() {
        try {
            Intent intent = new Intent(this,
                    MessageNotificationService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }
        } catch (Exception ignored) { }
    }

    private void startUnreadListener() {
        if (!AccountSync.isSignedIn()) return;
        String myUid = AccountSync.currentUid();
        // 0.47.78 (ANR): já ouvindo esta conta, o ciclo de
        // 45 s não relê preferências nem redesenha a barra.
        if (myUid.equals(unreadListenerUid) && unreadListener != null) return;
        notifUnreadCount = VideoStore.prefs(this).getInt("notif_unread_count", 0);
        updateNav();
        if (unreadListener != null) unreadListener.remove();
        unreadListenerUid = myUid;
        unreadListener = RealMessages.listenConversations(
                new RealMessages.ConversationsCallback() {
                    @Override public void onResult(List<RealMessages.Conversation> list) {
                        if (!myUid.equals(AccountSync.currentUid())) return;
                        SharedPreferences prefs = VideoStore.prefs(MainActivity.this);
                        // 0.47.62 (ANR): um editor so por aviso.
                        // Antes era um apply() por conversa, cada
                        // um reescrevendo o arquivo inteiro de
                        // preferencias durante o video.
                        SharedPreferences.Editor editor = prefs.edit();
                        boolean editorDirty = false;
                        int unread = 0;
                        for (RealMessages.Conversation conversation : list) {
                            if (conversation.lastMessageText.isEmpty()) continue;
                            String seenKey = "conv_seen_" + myUid
                                    + "_" + conversation.id;
                            long seen = prefs.getLong(seenKey, 0L);
                            if (myUid.equals(conversation.lastSenderUid)) {
                                if (seen != conversation.updatedAt) {
                                    editor.putLong(seenKey,
                                            conversation.updatedAt);
                                    editorDirty = true;
                                }
                                continue;
                            }
                            boolean openHere = "conversation".equals(section)
                                    && conversation.otherUid.equals(conversationUid);
                            if (openHere || "messages".equals(section)) {
                                if (seen != conversation.updatedAt) {
                                    editor.putLong(seenKey,
                                            conversation.updatedAt);
                                    editorDirty = true;
                                }
                            } else if (conversation.updatedAt > seen) {
                                unread++;
                            }
                        }
                        if (editorDirty) editor.apply();
                        msgUnreadCount = "messages".equals(section) ? 0 : unread;
                        updateNav();
                    }
                    @Override public void onError(String message) {}
                });
    }

    private void markConversationsSeen() {
        String myUid = AccountSync.currentUid();
        SharedPreferences.Editor editor = VideoStore.prefs(this).edit();
        for (RealMessages.Conversation conversation : realConversations) {
            editor.putLong("conv_seen_" + myUid + "_" + conversation.id,
                    Math.max(conversation.updatedAt, System.currentTimeMillis()));
        }
        editor.apply();
        msgUnreadCount = 0;
        updateNav();
    }


    // Vídeo novo publicado: aviso para todos os usuários da plataforma
    // ("@Marlon acabou de publicar um vídeo") no sininho, em até 30
    // segundos com o aplicativo aberto e internet. Só vídeo público e
    // aprovado na análise; vídeo privado/em análise não avisa ninguém.
    // Quem bloqueou o dono (ou foi bloqueado) não recebe o aviso.
    // A primeira leitura só marca os vídeos que já existiam, para não
    // inundar de aviso antigo; depois, cada vídeo novo avisa uma vez.
    private void startNewVideosListener() {
        if (!AccountSync.isSignedIn()) return;
        String myUid = AccountSync.currentUid();
        if (myUid.equals(newVideosListenerUid) && newVideosListener != null) return;
        if (newVideosListener != null) newVideosListener.remove();
        newVideosListenerUid = myUid;
        newVideosListener = FirebaseBackend.videosCollection()
                .whereEqualTo("visibility", "public")
                .whereEqualTo("status", "approved")
                .limit(50)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || snapshot == null) return;
                    if (!myUid.equals(AccountSync.currentUid())) return;
                    SharedPreferences prefs = VideoStore.prefs(MainActivity.this);
                    String seenKey = "new_videos_seen_" + myUid;
                    boolean firstTime = !prefs.contains(seenKey);
                    Set<String> seen = new java.util.LinkedHashSet<>();
                    String stored = prefs.getString(seenKey, "");
                    if (!stored.isEmpty()) {
                        for (String id : stored.split(",")) seen.add(id);
                    }
                    List<com.google.firebase.firestore.DocumentSnapshot> fresh =
                            new ArrayList<>();
                    for (com.google.firebase.firestore.DocumentSnapshot doc
                            : snapshot.getDocuments()) {
                        if (!seen.contains(doc.getId())) fresh.add(doc);
                        seen.add(doc.getId());
                    }
                    // Guarda no máximo os últimos 300 ids vistos.
                    List<String> capped = new ArrayList<>(seen);
                    if (capped.size() > 300) {
                        capped = capped.subList(capped.size() - 300, capped.size());
                    }
                    String cappedValue = String.join(",", capped);
                    if (!cappedValue.equals(stored)) {
                        prefs.edit().putString(seenKey, cappedValue).apply();
                    }
                    if (firstTime) return;
                    for (com.google.firebase.firestore.DocumentSnapshot doc : fresh) {
                        String ownerUid = doc.getString("ownerUid");
                        if (ownerUid == null || ownerUid.isEmpty()
                                || ownerUid.equals(myUid)) continue;
                        String ownerName = doc.getString("ownerName");
                        if (ownerName == null) ownerName = "";
                        if (!ownerName.isEmpty()
                                && VideoStore.isBlocked(MainActivity.this, ownerName)) {
                            continue;
                        }
                        String username = doc.getString("ownerUsername");
                        String title = doc.getString("title");
                        if (title == null || title.trim().isEmpty()
                                || "Vídeo sem título".equals(title.trim())) {
                            title = ownerName.isEmpty() ? "Via Láxia" : ownerName;
                        }
                        String who = username != null && !username.isEmpty()
                                ? "@" + username
                                : (ownerName.isEmpty() ? "Uma conta do Via Láxia"
                                        : ownerName);
                        String notice = "🎬 " + who
                                + " acabou de publicar um vídeo: \"" + title + "\".";
                        // Respeita bloqueio nos dois sentidos antes de avisar.
                        FirebaseBackend.blockedCollection(myUid).document(ownerUid).get()
                                .addOnSuccessListener(blockedDoc -> {
                                    if (blockedDoc.exists()) return;
                                    FirebaseBackend.blockedCollection(ownerUid)
                                            .document(myUid).get()
                                            .addOnSuccessListener(reverseDoc -> {
                                                if (reverseDoc.exists()) return;
                                                VideoStore.addNotification(
                                                        MainActivity.this, notice);
                                                setUnreadBadge(true);
                                                Toast.makeText(MainActivity.this, notice,
                                                        Toast.LENGTH_LONG).show();
                                                remoteVideosFetchedAt = 0;
                                                refreshRemoteVideos();
                                                if ("messages".equals(section)) {
                                                    show("messages");
                                                }
                                            })
                                            .addOnFailureListener(e -> {
                                                // Sem confirmar bloqueio, não avisa:
                                                // privacidade primeiro.
                                            });
                                })
                                .addOnFailureListener(e -> {
                                    // Sem confirmar bloqueio, não avisa.
                                });
                    }
                });
    }

    // Painel do dono: curtida nova em vídeo meu vira aviso com coração
    // vermelho em Mensagens > Notificações, quase na mesma hora.
    private void startLikesListener() {
        if (!AccountSync.isSignedIn()) return;
        String myUid = AccountSync.currentUid();
        if (myUid.equals(likesListenerUid) && !likesListeners.isEmpty()) return;
        // 0.47.48 (ANR): sem vídeo próprio, não relê o arquivo
        // local nem tenta registrar listener a cada 20/45 s.
        if (myUid.equals(likesListenerUid)
                && System.currentTimeMillis() - likesListenerTriedAt
                        < 300_000L) return;
        likesListenerTriedAt = System.currentTimeMillis();
        for (ListenerRegistration registration : likesListeners) registration.remove();
        likesListeners.clear();
        likesListenerUid = myUid;
        List<VideoStore.VideoItem> mine =
                VideoStore.loadForAccount(this, myUid, false);
        // ANR (Marco): ouvinte so nos 10 videos proprios mais
        // recentes. Trinta ouvintes de curtida + trinta de
        // comentario disputavam rede/CPU com o video da tela.
        mine.sort((a, b) -> Long.compare(
                b.createdAt, a.createdAt));
        int listened = 0;
        for (VideoStore.VideoItem video : mine) {
            if (video.draft || listened >= 10) continue;
            listened++;
            final VideoStore.VideoItem watched = video;
            likesListeners.add(RealLikes.listen(video.id, new RealLikes.LikesCallback() {
                @Override public void onResult(List<String> likerUids, boolean likedByMe) {
                    if (!myUid.equals(AccountSync.currentUid())) return;
                    Integer previousLikeCount =
                            remoteLikeCounts.put(watched.id, likerUids.size());
                    SharedPreferences prefs = VideoStore.prefs(MainActivity.this);
                    String seenKey = "likes_seen_" + myUid + "_" + watched.id;
                    boolean firstTime = !prefs.contains(seenKey);
                    Set<String> seen = new java.util.LinkedHashSet<>();
                    String stored = prefs.getString(seenKey, "");
                    if (!stored.isEmpty()) {
                        for (String uid : stored.split(",")) seen.add(uid);
                    }
                    List<String> fresh = new ArrayList<>();
                    for (String uid : likerUids) {
                        if (!seen.contains(uid) && !uid.equals(myUid)) fresh.add(uid);
                        seen.add(uid);
                    }
                    List<String> cappedSeen = new ArrayList<>(seen);
                    if (cappedSeen.size() > 500) {
                        cappedSeen = cappedSeen.subList(
                                cappedSeen.size() - 500, cappedSeen.size());
                    }
                    String seenValue = String.join(",", cappedSeen);
                    if (!seenValue.equals(stored)) {
                        prefs.edit().putString(seenKey, seenValue).apply();
                    }
                    if (!firstTime) {
                        for (String likerUid : fresh) {
                            PublicProfileSearch.findByUid(likerUid,
                                    new PublicProfileSearch.Callback() {
                                        @Override public void onResult(
                                                List<PublicProfileSearch.PublicProfile> profiles) {
                                            String name = profiles.isEmpty()
                                                    ? "Uma conta do Via Láxia"
                                                    : profiles.get(0).displayName;
                                            String notice = "❤️ " + name + " curtiu seu vídeo \""
                                                    + displayTitle(watched) + "\".";
                                            VideoStore.addNotification(
                                                    MainActivity.this, notice);
                                            setUnreadBadge(true);
                                            Toast.makeText(MainActivity.this, notice,
                                                    Toast.LENGTH_LONG).show();
                                            if ("messages".equals(section)) show("messages");
                                        }
                                        @Override public void onError(String message) {
                                            String notice = "❤️ Uma conta do Via Láxia curtiu seu vídeo \""
                                                    + displayTitle(watched) + "\".";
                                            VideoStore.addNotification(
                                                    MainActivity.this, notice);
                                            setUnreadBadge(true);
                                        }
                                    });
                        }
                    }
                    if (previousLikeCount == null
                            || previousLikeCount != likerUids.size()) {
                        scheduleProfileRefresh();
                    }
                }
                @Override public void onError(String message) {}
            }));
        }
    }

    // Comentário novo em vídeo meu: aviso + bolinha vermelha no sininho,
    // quase na mesma hora e sempre dentro de 30 segundos (app aberto).
    private void startCommentsListener() {
        if (!AccountSync.isSignedIn()) return;
        String myUid = AccountSync.currentUid();
        if (myUid.equals(commentsListenerUid) && !commentsListeners.isEmpty()) return;
        // 0.47.48 (ANR): sem vídeo próprio, não relê o arquivo
        // local nem tenta registrar listener a cada 20/45 s.
        if (myUid.equals(commentsListenerUid)
                && System.currentTimeMillis() - commentsListenerTriedAt
                        < 300_000L) return;
        commentsListenerTriedAt = System.currentTimeMillis();
        for (ListenerRegistration registration : commentsListeners) registration.remove();
        commentsListeners.clear();
        commentsListenerUid = myUid;
        List<VideoStore.VideoItem> mine =
                VideoStore.loadForAccount(this, myUid, false);
        // ANR (Marco): ouvinte so nos 10 videos proprios mais
        // recentes. Trinta ouvintes de curtida + trinta de
        // comentario disputavam rede/CPU com o video da tela.
        mine.sort((a, b) -> Long.compare(
                b.createdAt, a.createdAt));
        int listened = 0;
        for (VideoStore.VideoItem video : mine) {
            if (video.draft || listened >= 10) continue;
            listened++;
            final VideoStore.VideoItem watched = video;
            commentsListeners.add(RealComments.listen(video.id,
                    new RealComments.CommentsCallback() {
                        @Override public void onResult(List<RealComments.Comment> comments) {
                            if (!myUid.equals(AccountSync.currentUid())) return;
                            remoteCommentCounts.put(watched.id, comments.size());
                            SharedPreferences prefs = VideoStore.prefs(MainActivity.this);
                            String seenKey = "comments_seen_" + myUid + "_" + watched.id;
                            boolean firstTime = !prefs.contains(seenKey);
                            Set<String> seen = new java.util.LinkedHashSet<>();
                            String stored = prefs.getString(seenKey, "");
                            if (!stored.isEmpty()) {
                                for (String id : stored.split(",")) seen.add(id);
                            }
                            List<RealComments.Comment> fresh = new ArrayList<>();
                            for (RealComments.Comment comment : comments) {
                                if (!seen.contains(comment.id)
                                        && !comment.authorUid.equals(myUid)) {
                                    fresh.add(comment);
                                }
                                seen.add(comment.id);
                            }
                            List<String> cappedSeen = new ArrayList<>(seen);
                            if (cappedSeen.size() > 500) {
                                cappedSeen = cappedSeen.subList(
                                        cappedSeen.size() - 500,
                                        cappedSeen.size());
                            }
                            String seenValue = String.join(",", cappedSeen);
                            if (!seenValue.equals(stored)) {
                                prefs.edit().putString(seenKey, seenValue)
                                        .apply();
                            }
                            if (!firstTime) {
                                for (RealComments.Comment comment : fresh) {
                                    PublicProfileSearch.findByUid(comment.authorUid,
                                            new PublicProfileSearch.Callback() {
                                                @Override public void onResult(
                                                        List<PublicProfileSearch.PublicProfile> profiles) {
                                                    String name = profiles.isEmpty()
                                                            ? "Uma conta do Via Láxia"
                                                            : profiles.get(0).displayName;
                                                    String notice = "💬 " + name
                                                            + " comentou no seu vídeo \""
                                                            + displayTitle(watched) + "\": "
                                                            + comment.text;
                                                    VideoStore.addNotification(
                                                            MainActivity.this, notice);
                                                    setUnreadBadge(true);
                                                    Toast.makeText(MainActivity.this, notice,
                                                            Toast.LENGTH_LONG).show();
                                                    if ("messages".equals(section)) {
                                                        show("messages");
                                                    }
                                                }
                                                @Override public void onError(String message) {
                                                    VideoStore.addNotification(
                                                            MainActivity.this,
                                                            "💬 Novo comentário no seu vídeo \""
                                                                    + displayTitle(watched)
                                                                    + "\": " + comment.text);
                                                    setUnreadBadge(true);
                                                }
                                            });
                                }
                            }
                        }
                        @Override public void onError(String message) {}
                    }));
        }
    }

    private int receivedLikesCount(List<VideoStore.VideoItem> mine) {
        int total = 0;
        for (VideoStore.VideoItem video : mine) {
            Integer real = remoteLikeCounts.get(video.id);
            total += real != null ? real
                    : video.baseLikes + (VideoStore.isLiked(this, video.id) ? 1 : 0);
        }
        return total;
    }

    // Vídeo sem título usa o nome do dono como título, e abre normalmente.
    private String displayTitle(VideoStore.VideoItem video) {
        if (video == null) return "Via Láxia";
        String title = video.title == null ? "" : video.title.trim();
        if (!title.isEmpty() && !"Vídeo sem título".equals(title)) return title;
        String owner = video.ownerName == null ? "" : video.ownerName.trim();
        return owner.isEmpty() ? "Via Láxia" : owner;
    }

    private void setFeedTab(String tab) {
        feedTab = tab;
        feedIndex = 0;
        updateTopTabs();
        if ("live".equals(tab)) {
            showSimpleFeedMessage("Live", "Procurando lives ao vivo…\n\nA live é livre, sem limite por dia, somente para maiores de 18 anos. Sem facial: a idade é conferida pela data de nascimento ao iniciar. Toque no + e escolha Ao Vivo para fazer sua live.");
            // Lives ativas registradas no Firebase (so o aviso):
            // tocar entra na live e o player toca o video que
            // vem direto do dono pelo motor WebRTC.
            try {
                com.google.firebase.firestore.FirebaseFirestore.getInstance()
                        .collection("liveSessions")
                        .whereEqualTo("active", true).limit(20).get()
                        .addOnSuccessListener(snap -> {
                            java.util.List<String> labels = new java.util.ArrayList<>();
                            java.util.List<String[]> hosts = new java.util.ArrayList<>();
                            // hosts[i] = uid, username, liveId, canal
                            java.util.List<Long> boosts = new java.util.ArrayList<>();
                            long cutoff = System.currentTimeMillis() - 10 * 60_000L;
                            for (com.google.firebase.firestore.QueryDocumentSnapshot doc : snap) {
                                String uid = doc.getString("uid");
                                Long updated = doc.getLong("updatedAt");
                                if (uid == null || uid.equals(AccountSync.currentUid())
                                        || updated == null || updated < cutoff) continue;
                                String username = doc.getString("username");
                                String name = doc.getString("name");
                                labels.add("🔴 " + (name == null || name.isEmpty() ? "Live" : name)
                                        + " (@" + (username == null ? "" : username) + ")");
                                String docLiveId = doc.getString("liveId");
                                String docChannel = doc.getString("channel");
                                hosts.add(new String[]{uid,
                                        username == null ? "" : username,
                                        docLiveId == null ? "" : docLiveId,
                                        docChannel == null ? "" : docChannel});
                                Long boost = doc.getLong("distributionBoost");
                                boosts.add(boost == null ? 0L : boost);
                            }
                            // VIP Pro: live com entrega maior primeiro.
                            java.util.List<Integer> order =
                                    new java.util.ArrayList<>();
                            for (int i = 0; i < hosts.size(); i++) order.add(i);
                            order.sort((a, b) -> Long.compare(
                                    boosts.get(b), boosts.get(a)));
                            java.util.List<String> sortedLabels =
                                    new java.util.ArrayList<>();
                            java.util.List<String[]> sortedHosts =
                                    new java.util.ArrayList<>();
                            for (int i : order) {
                                sortedLabels.add(labels.get(i));
                                sortedHosts.add(hosts.get(i));
                            }
                            final java.util.List<String> finalLabels = sortedLabels;
                            final java.util.List<String[]> finalHosts = sortedHosts;
                            labels = finalLabels;
                            hosts = finalHosts;
                            if (labels.isEmpty()) {
                                showSimpleFeedMessage("Live", "Nenhuma live ao vivo agora.\n\nToque no + e escolha Ao Vivo para iniciar a sua. Live só para maiores de 18 anos, idade conferida pela data de nascimento, sem facial.");
                                return;
                            }
                            new android.app.AlertDialog.Builder(this)
                                    .setTitle("🔴 Lives ao vivo — toque para entrar")
                                    .setItems(labels.toArray(new String[0]), (d, which) -> {
                                        Intent intent = new Intent(this, LiveActivity.class);
                                        intent.putExtra("hostUid", finalHosts.get(which)[0]);
                                        intent.putExtra("hostUsername", finalHosts.get(which)[1]);
                                        intent.putExtra("liveId", finalHosts.get(which)[2]);
                                        intent.putExtra("channel", finalHosts.get(which)[3]);
                                        startActivity(intent);
                                    })
                                    .setNegativeButton("Voltar", null).show();
                        });
            } catch (Exception ignored) { }
            return;
        }
        if ("shop".equals(tab)) {
            showSimpleFeedMessage("Shopping", "Loja preparada de mercadorias do dia a dia, sem anúncio de bets, casa de aposta ou azar.\n\nQuando ligar o servidor, produtos dos criadores podem aparecer aqui com regras claras e pagamento seguro.");
            return;
        }
        renderFeed();
    }

    private void setCategoryFilter(String category) {
        categoryFilter = category;
        feedIndex = 0;
        section = "home";
        show("home");
    }

    private void updateCategoryTabs() {
        // Sem fileira de categorias no topo: só Local, Live, Shopping,
        // Seguindo, Seguidores e a lupa de pesquisa.
        categoryFilter = "all";
    }

    private void updateTopTabs() {
        setTabState(R.id.tab_local, "local".equals(feedTab));
        setTabState(R.id.tab_live, "live".equals(feedTab));
        setTabState(R.id.tab_shop, "shop".equals(feedTab));
        setTabState(R.id.tab_following, "following".equals(feedTab));
        setTabState(R.id.tab_followers, "followers".equals(feedTab));
    }

    private void setTabState(int id, boolean selected) {
        TextView tab = findViewById(id);
        tab.setTextColor(selected ? Color.rgb(245, 233, 220) : Color.rgb(217, 194, 163));
        tab.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
        tab.setBackgroundColor(selected ? Color.argb(90, 85, 107, 47) : Color.TRANSPARENT);
    }

    // Barra de pesquisa com microfone: permissão só ao clicar no 🎙,
    // a fala vira texto na barra e pesquisa com lupa/microfone rodando
    // (carregando), buscando informações precisas quase em tempo real
    // no Firebase (atualização de 20s; entrega em 30-40s no máximo).
    // Lupa: abre a barra de pesquisa no topo, no lugar das abas
    // (Local/Live/Shopping/Seguindo/Seguidores), sem texto escrito
    // na barra. Pesquisou, aparecem os resultados.
    private void showSearch() {
        searchBarOpen = true;
        if (!"home".equals(section)) {
            show("home");
        } else {
            if (searchBar != null) searchBar.setVisibility(View.VISIBLE);
            topTabs.setVisibility(View.GONE);
            if (topNameMarquee != null) topNameMarquee.setVisibility(View.GONE);
            if (categoryTabs != null) categoryTabs.setVisibility(View.GONE);
        }
        if (searchInput != null) {
            searchInput.setText(pendingVoiceSearch.isEmpty()
                    ? searchQuery : pendingVoiceSearch);
            pendingVoiceSearch = "";
            searchInput.setSelection(searchInput.getText().length());
            searchInput.requestFocus();
            InputMethodManager keyboard = (InputMethodManager)
                    getSystemService(INPUT_METHOD_SERVICE);
            if (keyboard != null) {
                keyboard.showSoftInput(searchInput,
                        InputMethodManager.SHOW_IMPLICIT);
            }
        }
    }

    private void closeSearchBar() {
        stopVoiceSearchAnimator();
        searchBarOpen = false;
        if (searchBar != null) searchBar.setVisibility(View.GONE);
        if ("home".equals(section)) {
            topTabs.setVisibility(View.VISIBLE);
            if (topNameMarquee != null) topNameMarquee.setVisibility(View.VISIBLE);
            if (categoryTabs != null) categoryTabs.setVisibility(View.VISIBLE);
        }
        InputMethodManager keyboard = (InputMethodManager)
                getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null && searchInput != null) {
            keyboard.hideSoftInputFromWindow(
                    searchInput.getWindowToken(), 0);
        }
    }

    private void startVoiceSearch(TextView mic) {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT,
                "Fale o que quer pesquisar no Via Láxia");
        stopVoiceSearchAnimator();
        voiceSearchMic = mic;
        voiceSearchAnimator = ObjectAnimator.ofFloat(mic, "rotation", 0f, 360f);
        voiceSearchAnimator.setDuration(900);
        voiceSearchAnimator.setRepeatCount(ValueAnimator.INFINITE);
        voiceSearchAnimator.start();
        mic.setText("🎙…");
        try {
            startActivityForResult(intent, REQ_SEARCH_VOICE);
        } catch (Exception e) {
            stopVoiceSearchAnimator();
            Toast.makeText(this, "Pesquisa por voz não disponível neste "
                    + "aparelho. Digite na barra e toque na lupa 🔍.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        // A barra fecha para a tela de voz; o texto falado volta e a
        // pesquisa roda sozinha, mostrando os resultados.
        // Nao chama closeSearchBar aqui para nao cancelar a
        // animacao antes da volta; onActivityResult cancela.
        searchBarOpen = false;
        if (searchBar != null) searchBar.setVisibility(View.GONE);
        if ("home".equals(section)) {
            topTabs.setVisibility(View.VISIBLE);
            if (topNameMarquee != null) topNameMarquee.setVisibility(View.VISIBLE);
            if (categoryTabs != null) categoryTabs.setVisibility(View.VISIBLE);
        }
    }

    private int searchGeneration = 0;

    private void runSearch(String typed) {
        final int generation = ++searchGeneration;
        // 0.47.30: perfil oficial não fica escondido — buscar
        // "Via Láxia" (com ou sem acento) ou @vialaxia.oficial
        // abre direto a conta oficial, igual a um usuário comum.
        String normalized = typed == null ? "" : typed.toLowerCase(Locale.ROOT)
                .replace("á", "a").replace("à", "a").replace("ã", "a")
                .replace("@", "").trim();
        if (normalized.equals("via laxia") || normalized.equals("vialaxia")
                || normalized.equals("vialaxia.oficial")
                || normalized.equals("via laxia oficial")
                || normalized.equals("conta oficial via laxia")) {
            pauseCurrentVideo();
            officialReturn = "home";
            show("official_profile");
            return;
        }
        String linked = PublicProfileSearch.extractUsername(typed);
        boolean looksLikeProfile = typed.toLowerCase(Locale.ROOT)
                .contains("vialaxia://") || typed.toLowerCase(Locale.ROOT)
                .contains("vialike://") || typed.startsWith("@");
        Toast.makeText(this, "🔍 Pesquisando “" + typed
                + "” no Firebase…", Toast.LENGTH_SHORT).show();
        // Informações precisas quase em tempo real: atualiza vídeos e
        // perfis do servidor antes de mostrar o resultado.
        boolean looksLikeIdentification = typed.matches(
                "(?i)[A-Za-zÀ-ÿ]+[0-9]+(ML|M)?[0-9]*");
        Runnable finish = () -> {
            if (generation != searchGeneration) return;
            if (looksLikeIdentification && !looksLikeProfile) {
                // Nome de identificação (Gabriel03, Matheus2ML): acha a
                // pessoa exata e abre o perfil dela.
                PublicProfileSearch.search(typed,
                        new PublicProfileSearch.Callback() {
                            @Override public void onResult(
                                    List<PublicProfileSearch.PublicProfile> profiles) {
                                String wanted = ProfileStore
                                        .identificationKey(typed);
                                for (PublicProfileSearch.PublicProfile profile
                                        : profiles) {
                                    if (wanted.equals(ProfileStore
                                            .identificationKey(
                                                    profile.identification))) {
                                        pauseCurrentVideo();
                                        openRemoteProfile(profile, "home");
                                        return;
                                    }
                                }
                                searchQuery = typed;
                                feedIndex = 0;
                                show("home");
                            }
                            @Override public void onError(String message) {
                                searchQuery = typed;
                                feedIndex = 0;
                                show("home");
                            }
                        });
                return;
            }
            if (looksLikeProfile && !linked.isEmpty()) {
                searchQuery = "";
                friendSearchQuery = "@" + linked;
                openRemoteProfileByUsername(linked, "home");
                return;
            }
            searchQuery = typed;
            feedIndex = 0;
            section = "home";
            show("home");
        };
        // Busca de vídeos: Firebase primeiro; se não achar nada, o
        // fallback busca no YouTube (a tela só mostra o Láxia Vídeo).
        // O Gemini só interpreta a pesquisa — não é fonte de vídeo.
        if (typed == null || typed.trim().isEmpty()) {
            showingSearchResults = false;
            searchResults.clear();
            finish.run();
            return;
        }
        // 0.47.32: busca em duas pistas — o resultado pode chegar
        // mais de uma vez (local imediato, depois Firebase e fonte
        // externa completando). A primeira entrega abre a tela; as
        // seguintes só completam a lista, sem interromper quem já
        // está assistindo e sem mexer em mais nada.
        final boolean[] searchOpened = {false};
        VideoSearch.searchVideos(this, typed, new VideoSearch.Callback() {
            @Override public void onResult(
                    java.util.List<VideoStore.VideoItem> videos) {
                if (generation != searchGeneration) return;
                if (!searchOpened[0]) {
                    searchOpened[0] = true;
                    searchResults = new ArrayList<>(videos);
                    showingSearchResults = true;
                    finish.run();
                    return;
                }
                if (!typed.equals(searchQuery)) return;
                java.util.Set<String> have = new java.util.HashSet<>();
                for (VideoStore.VideoItem v : searchResults) {
                    have.add(v.id);
                }
                for (VideoStore.VideoItem v : videos) {
                    if (have.add(v.id)) searchResults.add(v);
                }
                showingSearchResults = true;
            }
            @Override public void onError(String message) {
                if (generation != searchGeneration) return;
                showingSearchResults = false;
                searchResults.clear();
                if (message != null && !message.isEmpty()) {
                    Toast.makeText(MainActivity.this, message,
                            Toast.LENGTH_LONG).show();
                }
                finish.run();
            }
        });
    }

    // Termo de Compromisso e Danos Morais: assinar no aplicativo para
    // voltar depois da suspensão de 7 dias; não assinar bane permanente
    // na regra do aplicativo. Registro no app, sem fingir efeito
    // jurídico além do Via Láxia.
    private void showCommitmentDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(8), dp(18), dp(8));
        TextView textView = text(ModerationStore.COMMITMENT_TEXT, "#222222", 16, false);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(textView);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));
        box.addView(scroll);
        EditText name = new EditText(this);
        name.setHint("Seu nome completo para assinar");
        name.setSingleLine(true);
        box.addView(name);
        new AlertDialog.Builder(this)
                .setTitle("Termo de Compromisso e Danos Morais")
                .setView(box)
                .setPositiveButton("Assinar o termo", (dialog, which) -> {
                    String fullName = name.getText().toString().trim();
                    if (fullName.length() < 3) {
                        Toast.makeText(this, "Escreva seu nome completo para assinar.",
                                Toast.LENGTH_LONG).show();
                        showCommitmentDialog();
                        return;
                    }
                    ModerationStore.signCommitment(this, fullName);
                    Toast.makeText(this, "Termo assinado. A suspensão de 7 dias "
                            + "continua até o fim; depois você volta.",
                            Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Não vou assinar", (dialog, which) ->
                        new AlertDialog.Builder(this)
                                .setTitle("Banimento permanente")
                                .setMessage("Sem assinar o termo, sua conta fica banida "
                                        + "permanentemente na regra do Via Láxia. "
                                        + "Tem certeza?")
                                .setPositiveButton("Sim, não assino", (d, w) -> {
                                    ModerationStore.refuseCommitment(this);
                                    Toast.makeText(this, "Conta banida permanentemente "
                                            + "na regra do Via Láxia.",
                                            Toast.LENGTH_LONG).show();
                                })
                                .setNegativeButton("Voltar e assinar", (d, w) ->
                                        showCommitmentDialog())
                                .show())
                .setCancelable(false)
                .show();
    }


    // Triângulo Denúncia entre o sininho e o Perfil: abre o WhatsApp do
    // dono para denúncia, com texto pronto pedindo usuário e motivo.
    private void openReportWhatsApp() {
        String message = "Olá, equipe Via Láxia. Quero fazer uma denúncia.\n"
                + "Usuário denunciado (@): \n"
                + "Motivo: \n"
                + "Link ou descrição do vídeo/live: ";
        String url = "https://wa.me/5533997199832?text="
                + Uri.encode(message);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "Não encontrei o WhatsApp neste celular. "
                    + "Denuncie pelos três pontinhos do perfil/vídeo.",
                    Toast.LENGTH_LONG).show();
        }
    }


    // ⬇ Atualização: confere a versão remota (Firestore config/appUpdate,
    // com reserva no arquivo público do GitHub). Sem instalação silenciosa:
    // havendo versão nova, a pessoa toca e abre o download para instalar
    // por cima; não havendo, "Nada para você aqui".
    private int currentVersionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 39;
        }
    }

    private void checkForUpdate() { checkForUpdate(false); }

    private void checkForUpdate(boolean automatic) {
        AlertDialog checking = automatic ? null : new AlertDialog.Builder(this)
                .setTitle("Atualizar")
                .setMessage("Procurando atualização...")
                .setNegativeButton("Fechar", null)
                .show();
        final boolean[] done = {false};
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable fallback = () -> {
            if (done[0]) return;
            done[0] = true;
            fetchUpdateConfigFromGithub(checking, automatic);
        };
        handler.postDelayed(fallback, 6000);
        try {
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("config").document("appUpdate").get()
                    .addOnSuccessListener(doc -> {
                        if (done[0]) return;
                        if (doc != null && doc.exists()
                                && doc.getLong("latestVersionCode") != null) {
                            done[0] = true;
                            handler.removeCallbacks(fallback);
                            showUpdateResult(checking, automatic,
                                    doc.getLong("latestVersionCode").intValue(),
                                    doc.getString("latestVersionName"),
                                    doc.getString("downloadUrl"));
                        } else {
                            handler.removeCallbacks(fallback);
                            fallback.run();
                        }
                    })
                    .addOnFailureListener(e -> {
                        handler.removeCallbacks(fallback);
                        fallback.run();
                    });
        } catch (Exception e) {
            handler.removeCallbacks(fallback);
            fallback.run();
        }
    }

    private void fetchUpdateConfigFromGithub(AlertDialog checking, boolean automatic) {
        new Thread(() -> {
            int latest = -1;
            String name = "";
            String url = "";
            try {
                java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
                        new java.net.URL("https://raw.githubusercontent.com/"
                                + "tvlgmnbv-del/MV-VIDEO/main/app/update.json")
                                .openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                StringBuilder body = new StringBuilder();
                try (InputStream in = conn.getInputStream()) {
                    byte[] buffer = new byte[4096];
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        body.append(new String(buffer, 0, read,
                                java.nio.charset.StandardCharsets.UTF_8));
                    }
                }
                org.json.JSONObject json = new org.json.JSONObject(body.toString());
                latest = json.optInt("latestVersionCode", -1);
                name = json.optString("latestVersionName", "");
                url = json.optString("downloadUrl", "");
            } catch (Exception ignored) {
            }
            final int latestFinal = latest;
            final String nameFinal = name;
            final String urlFinal = url;
            runOnUiThread(() -> {
                if (latestFinal < 0) {
                    if (automatic) return;
                    if (checking != null && checking.isShowing()) checking.dismiss();
                    new AlertDialog.Builder(this)
                            .setTitle("Atualizar")
                            .setMessage("Não consegui conferir agora. "
                                    + "Confira a internet e tente de novo.")
                            .setPositiveButton("Entendi", null)
                            .show();
                } else {
                    showUpdateResult(checking, automatic, latestFinal, nameFinal, urlFinal);
                }
            });
        }).start();
    }

    private void showUpdateResult(AlertDialog checking, boolean automatic, int latestCode,
                                  String latestName, String downloadUrl) {
        if (checking != null && checking.isShowing()) checking.dismiss();
        // Janela de duas linhas: verde clicável se houver atualização
        // recente; vermelho se não houver.
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(22), dp(20), dp(22), dp(20));
        boolean available = latestCode > currentVersionCode();
        updateAvailable = available;
        if (updateDotView != null) {
            updateDotView.setVisibility(available ? View.VISIBLE : View.GONE);
        }
        if (automatic) {
            // Chavinha ativada pela pessoa: havendo atualização nova,
            // joga direto para a tela de download/instalar por cima.
            // Sem a chavinha, fica só a bolinha vermelha na setinha.
            if (available && VideoStore.prefs(this)
                    .getBoolean("auto_update", false)) {
                openUpdateDownload(downloadUrl);
            }
            return;
        }
        // Mascote do Marco na setinha: foto dele com a mensagem
        // conforme houver ou não atualização.
        String mascoteMessage = available
                ? "Apareceu uma atualização para você agora"
                : "Não encontramos nada para você aqui.";
        int mascoteRes = getResources().getIdentifier(
                "mascote_atualizacao", "drawable", getPackageName());
        if (mascoteRes != 0) {
            ImageView mascote = new ImageView(this);
            mascote.setImageResource(mascoteRes);
            mascote.setScaleType(ImageView.ScaleType.CENTER_CROP);
            mascote.setClipToOutline(true);
            mascote.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(),
                            view.getHeight(), dp(24));
                }
            });
            LinearLayout.LayoutParams mascoteParams =
                    new LinearLayout.LayoutParams(dp(230), dp(330));
            mascote.setLayoutParams(mascoteParams);
            box.addView(mascote);
        }
        TextView note = text(mascoteMessage,
                available ? "#00C853" : "#FF1744", 19, true);
        note.setGravity(Gravity.CENTER);
        note.setPadding(0, dp(14), 0, 0);
        box.addView(note);
        if (available) {
            TextView hint = text("Toque aqui para atualizar",
                    "#00C853", 15, true);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(0, dp(8), 0, 0);
            box.addView(hint);
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(box)
                .setNegativeButton("Fechar", null)
                .create();
        if (available) {
            // Download direto do APK público: sem login no GitHub, sem
            // página de artefato e sem código para copiar.
            String url = downloadUrl == null || !downloadUrl.startsWith("https://")
                    || !downloadUrl.contains(".apk")
                    ? "https://github.com/tvlgmnbv-del/MV-VIDEO"
                            + "/releases/download/via-laxia-latest/via-laxia.apk"
                    : downloadUrl;
            box.setOnClickListener(v -> {
                stopMuseSpeech();
                dialog.dismiss();
                openUpdateDownload(url);
            });
        }
        dialog.setOnDismissListener(d -> stopMuseSpeech());
        dialog.show();
        speakMuse(mascoteMessage);
    }

    // Voz do Muse no aviso de atualização (TTS do próprio celular,
    // em português). Se o celular não tiver voz em português, usa a
    // voz padrão dele; o aviso escrito continua aparecendo igual.
    private void speakMuse(String phrase) {
        try {
            if (currentVideoView != null && currentVideoView.isPlaying()) {
                currentVideoView.pause();
            }
            if (currentExoPlayer != null
                    && currentExoPlayer.isPlaying()) {
                currentExoPlayer.pause();
            }
        } catch (Exception ignored) {
        }
        if (museTts != null && museTtsReady) {
            museTts.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "muse-update");
            return;
        }
        museTtsPending = phrase;
        if (museTts == null) {
            museTts = new TextToSpeech(this, status -> {
                if (status == TextToSpeech.SUCCESS && museTts != null) {
                    int result = museTts.setLanguage(new Locale("pt", "BR"));
                    if (result == TextToSpeech.LANG_MISSING_DATA
                            || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        museTts.setLanguage(Locale.getDefault());
                    }
                    museTts.setPitch(1.1f);
                    museTts.setSpeechRate(0.95f);
                    museTtsReady = true;
                    if (!museTtsPending.isEmpty()) {
                        museTts.speak(museTtsPending,
                                TextToSpeech.QUEUE_FLUSH, null, "muse-update");
                        museTtsPending = "";
                    }
                }
            });
        }
    }

    private void stopMuseSpeech() {
        museTtsPending = "";
        try {
            if (museTts != null) museTts.stop();
        } catch (Exception ignored) {
        }
    }

    // Atualização por dentro do aplicativo: baixa o APK aqui mesmo,
    // mostra o carregamento e abre o instalador do Android para a
    // pessoa confirmar a instalação por cima. Sem sair para o Chrome.
    private void openUpdateDownload(String downloadUrl) {
        String url = downloadUrl == null || !downloadUrl.startsWith("https://")
                || !downloadUrl.contains(".apk")
                ? "https://github.com/tvlgmnbv-del/MV-VIDEO"
                        + "/releases/download/via-laxia-latest/via-laxia.apk"
                : downloadUrl;
        if (updateDownloading) {
            Toast.makeText(this, "A atualização já está baixando...",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        downloadUpdateInApp(url);
    }

    private String currentVersionName() {
        try {
            String name = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
            return name == null ? "" : name;
        } catch (Exception e) {
            return "";
        }
    }

    // Depois de atualizar e reabrir, aparece "Atualizado" uma vez.
    private void showUpdatedNoticeIfNeeded() {
        try {
            SharedPreferences prefs = VideoStore.prefs(this);
            int current = currentVersionCode();
            int pending = prefs.getInt("update_pending_code", 0);
            int lastSeen = prefs.getInt("update_last_seen_code", 0);
            boolean justUpdated = (pending > 0 && current >= pending)
                    || (lastSeen > 0 && current > lastSeen);
            prefs.edit()
                    .putInt("update_last_seen_code", current)
                    .remove("update_pending_code")
                    .apply();
            if (!justUpdated || isFinishing()) return;
            String name = currentVersionName();
            new AlertDialog.Builder(this)
                    .setTitle("👍 OK")
                    .setMessage("App atualizado"
                            + (name.isEmpty() ? "" : " para a versão " + name)
                            + ". Feche o aplicativo e entre de novo.")
                    .setPositiveButton("Entendi", null)
                    .show();
        } catch (Exception ignored) {
        }
    }

    private void downloadUpdateInApp(String url) {
        updateDownloading = true;
        updateDownloadCancelled = false;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(18), dp(24), dp(10));
        TextView label = text("Baixando…", "#FFFFFF", 20, true);
        label.setGravity(Gravity.CENTER);
        box.addView(label);
        ProgressBar bar = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(14));
        barParams.topMargin = dp(16);
        bar.setLayoutParams(barParams);
        box.addView(bar);
        TextView percent = text("0%", "#CFCFD8", 15, false);
        percent.setGravity(Gravity.CENTER);
        percent.setPadding(0, dp(8), 0, 0);
        box.addView(percent);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Atualizar")
                .setView(box)
                .setNegativeButton("Cancelar", (d, w) ->
                        updateDownloadCancelled = true)
                .setCancelable(false)
                .create();
        dialog.show();
        new Thread(() -> {
            File apk = new File(getCacheDir(), "via-laxia-update.apk");
            String error = null;
            try {
                java.net.HttpURLConnection conn =
                        (java.net.HttpURLConnection)
                                new java.net.URL(url).openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(30000);
                conn.setRequestProperty("User-Agent", "ViaLaxia-Android");
                int status = conn.getResponseCode();
                if (status < 200 || status >= 300) {
                    throw new java.io.IOException("HTTP " + status);
                }
                long total = conn.getContentLengthLong();
                long doneBytes = 0;
                int lastPercent = -1;
                try (InputStream in = conn.getInputStream();
                     OutputStream out = new FileOutputStream(apk)) {
                    byte[] buffer = new byte[65536];
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        if (updateDownloadCancelled) {
                            throw new java.io.IOException("cancelado");
                        }
                        out.write(buffer, 0, read);
                        doneBytes += read;
                        if (total > 0) {
                            int p = (int) Math.min(100,
                                    doneBytes * 100 / total);
                            if (p != lastPercent) {
                                lastPercent = p;
                                runOnUiThread(() -> {
                                    bar.setProgress(p);
                                    percent.setText(p + "%");
                                });
                            }
                        }
                    }
                }
                if (apk.length() < 1000000) {
                    throw new java.io.IOException("arquivo incompleto");
                }
            } catch (Exception e) {
                error = e.getMessage();
            }
            final String errorFinal = error;
            runOnUiThread(() -> {
                updateDownloading = false;
                if (dialog.isShowing()) dialog.dismiss();
                if (updateDownloadCancelled) {
                    Toast.makeText(this, "Download cancelado.",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                if (errorFinal != null) {
                    new AlertDialog.Builder(this)
                            .setTitle("Atualizar")
                            .setMessage("Não consegui baixar a atualização "
                                    + "agora. Confira a internet e tente "
                                    + "de novo.")
                            .setPositiveButton("Tentar de novo",
                                    (d, w) -> downloadUpdateInApp(url))
                            .setNegativeButton("Fechar", null)
                            .show();
                    return;
                }
                showUpdatingThenInstall(apk, url);
            });
        }).start();
    }

    // Depois de baixar, mostra "Atualizando…" dentro do Via Láxia
    // e em seguida abre o instalador do Android para confirmar.
    private void showUpdatingThenInstall(File apk, String url) {
        AlertDialog updating = new AlertDialog.Builder(this)
                .setTitle("Atualizar")
                .setMessage("Atualizando…")
                .setCancelable(false)
                .create();
        updating.show();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (updating.isShowing()) updating.dismiss();
            installDownloadedUpdate(apk, url);
        }, 900);
    }

    private void installDownloadedUpdate(File apk, String url) {
        // Android 8+: o Via Láxia precisa da permissão de instalar
        // aplicativos. Sem ela, orienta aqui dentro e abre a tela
        // de permissão do sistema, sem Chrome.
        if (Build.VERSION.SDK_INT >= 26
                && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                    .setTitle("Permitir instalar")
                    .setMessage("Para terminar a atualização aqui dentro, "
                            + "o Android pede uma permissão: permitir que "
                            + "o Via Láxia instale aplicativos. Toque em "
                            + "Permitir, ligue a chavinha e volte para cá. "
                            + "Depois toque na setinha de atualizar de novo.")
                    .setPositiveButton("Permitir", (d, w) -> {
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            Toast.makeText(this,
                                    "Abra Configurações > Aplicativos > "
                                            + "Via Láxia > Instalar "
                                            + "aplicativos desconhecidos.",
                                    Toast.LENGTH_LONG).show();
                        }
                    })
                    .setNegativeButton("Agora não", null)
                    .show();
            return;
        }
        try {
            VideoStore.prefs(this).edit()
                    .putInt("update_pending_code",
                            currentVersionCode() + 1)
                    .apply();
            Uri uri = Uri.parse("content://" + getPackageName()
                    + ".updateprovider/via-laxia-update.apk");
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri,
                    "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            Toast.makeText(this,
                    "Download pronto. Toque em Instalar para terminar.",
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            new AlertDialog.Builder(this)
                    .setTitle("Atualizar")
                    .setMessage("Baixei a atualização, mas o Android não "
                            + "abriu o instalador. Toque na setinha e "
                            + "tente de novo.")
                    .setPositiveButton("Tentar de novo",
                            (d, w) -> downloadUpdateInApp(url))
                    .setNegativeButton("Fechar", null)
                    .show();
        }
    }

    private void showPostChooser() {
        if (ModerationStore.commitmentRequired(this)) {
            showCommitmentDialog();
            return;
        }
        if (ModerationStore.isSuspended(this) || ModerationStore.isBannedLocally(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("Conta suspensa")
                    .setMessage(ModerationStore.isSuspended(this)
                            ? ModerationStore.suspensionMessage(this)
                            : "Conta bloqueada por moderação: não pode publicar vídeo nem fazer live.")
                    .setPositiveButton("Entendi", null)
                    .show();
            return;
        }

        // Tela "Criar Conteúdo" (0.47.5): topo Via Láxia, 6 cartões com
        // título e descrição, rodapé "Sua criatividade, sem limites!".
        // Cada cartão abre a função que já existe no app (as mesmas do
        // seletor antigo). As imagens da referência são só ilustração:
        // aqui os cartões usam ícones e cores, sem copiar nenhuma foto.
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable createBg = new GradientDrawable();
        createBg.setColor(Color.parseColor("#0A0F0A"));
        createBg.setCornerRadius(dp(24));
        createBg.setStroke(dp(2), Color.parseColor("#00E676"));
        box.setBackground(createBg);
        scroll.addView(box);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.addView(text("Via ", "#FFFFFF", 30, true));
        brandRow.addView(text("Láxia", "#00E676", 30, true));
        titleBox.addView(brandRow);
        TextView tagline = text("Crie • Edite • Compartilhe", "#CFCFD8", 16, false);
        tagline.setPadding(0, dp(2), 0, 0);
        titleBox.addView(tagline);
        topRow.addView(titleBox);
        TextView close = text("✕", "#FFFFFF", 26, true);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(10), dp(6), dp(10), dp(6));
        topRow.addView(close);
        box.addView(topRow);

        TextView createTitle = text("🚀 Criar Conteúdo", "#FFFFFF", 24, true);
        createTitle.setGravity(Gravity.CENTER);
        createTitle.setPadding(0, dp(18), 0, 0);
        box.addView(createTitle);
        TextView createSubtitle = text("Escolha uma opção para começar", "#CFCFD8", 16, false);
        createSubtitle.setGravity(Gravity.CENTER);
        createSubtitle.setPadding(0, dp(4), 0, dp(14));
        box.addView(createSubtitle);

        String[] icons = {"🎥", "📱", "🎬", "🎵", "🔴", "🖼️"};
        String[] titles = {"Vídeo Longo", "Vídeo Curto", "Montagem",
                "Música", "Ao Vivo", "Álbum"};
        String[] descs = {"Gravar sem limite de tempo",
                "Gravações rápidas e verticais",
                "Editar vídeos, fotos e efeitos",
                "Criar vídeos com sua música",
                "Transmitir em tempo real",
                "Selecionar e publicar fotos"};
        String[] colors = {"#1565C0", "#AD00AD", "#E67E00",
                "#7B1FA2", "#D32F2F", "#2E9E4F"};
        AlertDialog dialog = new AlertDialog.Builder(this).setView(scroll).create();
        close.setOnClickListener(v -> dialog.dismiss());
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 3; c++) {
                final int which = r * 3 + c;
                row.addView(createContentCard(icons[which], titles[which],
                        descs[which], colors[which], v -> {
                            dialog.dismiss();
                            openCreateOption(which);
                        }));
            }
            box.addView(row);
        }

        TextView footer = text("★  Sua criatividade, sem limites!", "#00E676", 17, true);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(16), 0, dp(4));
        box.addView(footer);

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        }
    }

    private LinearLayout createContentCard(String icon, String title, String desc,
                                           String color, View.OnClickListener listener) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(8), dp(14), dp(8), dp(12));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.parseColor(color));
        cardBg.setCornerRadius(dp(18));
        cardBg.setStroke(dp(2), Color.parseColor("#FFFFFF"));
        card.setBackground(cardBg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, dp(168), 1);
        params.setMargins(dp(4), dp(4), dp(4), dp(4));
        card.setLayoutParams(params);
        TextView iconView = text(icon, "#FFFFFF", 38, false);
        iconView.setGravity(Gravity.CENTER);
        card.addView(iconView);
        TextView titleView = text(title, "#FFFFFF", 16, true);
        titleView.setGravity(Gravity.CENTER);
        titleView.setPadding(0, dp(6), 0, 0);
        card.addView(titleView);
        TextView descView = text(desc, "#FFFFFF", 12, false);
        descView.setGravity(Gravity.CENTER);
        descView.setPadding(dp(4), dp(2), dp(4), 0);
        card.addView(descView);
        TextView arrow = text("›", "#FFFFFF", 22, true);
        arrow.setGravity(Gravity.CENTER);
        card.addView(arrow);
        card.setOnClickListener(listener);
        return card;
    }

    // Ação de cada cartão de "Criar Conteúdo": as mesmas funções que
    // o seletor antigo já abria (nada de novo por inventar aqui).
    private void openCreateOption(int which) {
        if (which == 4) { // Ao Vivo
            startActivity(new Intent(this, LiveActivity.class));
            return;
        }
        Intent intent = new Intent(this, PostVideoActivity.class);
        if (which == 0) { // Vídeo Longo
            intent.putExtra("mode", "long");
            intent.putExtra("durationSeconds", 360);
        } else if (which == 1) { // Vídeo Curto
            intent.putExtra("mode", "short");
            intent.putExtra("durationSeconds", 60);
        } else if (which == 2) { // Montagem
            intent.putExtra("mode", "montage");
        } else if (which == 3) { // Música
            intent.putExtra("category", "Músicas");
        } else if (which == 5) { // Álbum
            intent.putExtra("mode", "album");
        }
        startActivity(intent);
    }

    // 0.47.78 (ANR): catálogo filtrado guardado por 10 min
    // (a chave ja invalida quando conta/catalogo/busca mudam;
    // reconstruir de 60 em 60 s so pesava a tela principal).
    // Antes cada página/deslize relia os vídeos locais das
    // preferências e filtrava/embaralhava milhares de itens
    // na thread principal. Vistos/sessão continuam fora do
    // cache (addFeedPage), então nada repete por causa disto.
    private List<VideoStore.VideoItem> feedCatalogCache;
    private String feedCatalogCacheKey = "";
    private long feedCatalogCacheAt = 0L;

    private List<VideoStore.VideoItem> filteredFeedCatalog() {
        String localRaw = VideoStore.prefs(this)
                .getString("videos", "[]");
        String key = AccountSync.currentUid() + "|"
                + System.identityHashCode(remoteVideos) + "|"
                + remoteVideos.size() + "|"
                + (localRaw == null ? 0 : localRaw.length()) + "|"
                + searchQuery + "|" + categoryFilter + "|" + feedTab;
        long now = System.currentTimeMillis();
        if (feedCatalogCache != null
                && key.equals(feedCatalogCacheKey)
                && now - feedCatalogCacheAt < 600_000L) {
            return new ArrayList<>(feedCatalogCache);
        }
        List<VideoStore.VideoItem> catalog = buildCatalogForFeed();
        if (searchQuery.isEmpty()) {
            Collections.shuffle(catalog, new Random());
            // VIP Pro: vídeos com entrega maior vêm antes,
            // mantendo a mistura dentro de cada grupo.
            catalog.sort((a, b) -> Integer.compare(
                    b.distributionBoost, a.distributionBoost));
        }
        List<VideoStore.VideoItem> filtered =
                filterFeedItems(catalog, false);
        feedCatalogCache = filtered;
        feedCatalogCacheKey = key;
        feedCatalogCacheAt = now;
        return new ArrayList<>(filtered);
    }

    private List<VideoStore.VideoItem> buildAllFeedItems() {
        return interleaveFeedByAuthor(filteredFeedCatalog());
    }

    private List<VideoStore.VideoItem> buildFeedItems() {
        return buildAllFeedItems();
    }

    // 0.47.48 (ANR): decisão de moderação/bloqueio lembrada por
    // vídeo/autor. Antes, montar o feed normalizava título,
    // descrição e status e copiava o conjunto de denunciados
    // para CADA um dos 1.885 vídeos, na tela principal, toda vez.
    private final java.util.Map<String, Boolean> hideDecisionCache =
            java.util.Collections.synchronizedMap(new HashMap<>());
    private final java.util.Map<String, Boolean> blockedOwnerCache =
            java.util.Collections.synchronizedMap(new HashMap<>());

    private boolean shouldHideCached(VideoStore.VideoItem video) {
        Boolean cached = hideDecisionCache.get(video.id);
        if (cached != null) return cached;
        boolean hide = ModerationStore.shouldHideVideo(this, video.id,
                video.status, video.title, video.caption);
        synchronized (hideDecisionCache) {
            if (hideDecisionCache.size() > 12000) {
                hideDecisionCache.remove(
                        hideDecisionCache.keySet()
                                .iterator().next());
            }
        }
        hideDecisionCache.put(video.id, hide);
        return hide;
    }

    private boolean isBlockedCached(String ownerName) {
        String key = ownerName == null ? "" : ownerName;
        Boolean cached = blockedOwnerCache.get(key);
        if (cached != null) return cached;
        boolean blocked = VideoStore.isBlocked(this, ownerName);
        synchronized (blockedOwnerCache) {
            if (blockedOwnerCache.size() > 12000) {
                blockedOwnerCache.remove(
                        blockedOwnerCache.keySet()
                                .iterator().next());
            }
        }
        blockedOwnerCache.put(key, blocked);
        return blocked;
    }

    private List<VideoStore.VideoItem> filterFeedItems(
            List<VideoStore.VideoItem> all, boolean interleave) {
        List<VideoStore.VideoItem> filtered = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String query = searchQuery.toLowerCase(Locale.ROOT);
        for (VideoStore.VideoItem video : all) {
            if (seen.contains(video.id)
                    || seen.contains(feedVideoKey(video))) continue;
            seen.add(video.id);
            seen.add(feedVideoKey(video));
            if (video.durationSeconds > 60) continue;
            // Quebrado (embed recusado/indisponível) não volta ao
            // feed, nem deslizando para baixo, nem reabrindo o app.
            if (isBrokenFeedVideo(video)) continue;
            // 0.47.22: vídeo de fora em formato que o aparelho não
            // toca (webm etc.) fora do feed — era a tela preta.
            // 0.47.23: vídeo do servidor sem URL reproduzível
            // (arquivo realmente pendente) não entra no feed:
            // pula em silêncio, sem tela preta e sem aviso de
            // armazenamento. Aprovado com URL toca direto.
            if (video.remote
                    && !RemoteVideos.isPlayableFeedUri(video.uri)) {
                continue;
            }
            if (!video.own && isBlockedCached(video.ownerName)) continue;
            // 0.47.31 (moderação): removido/bloqueado, denunciado
            // por este usuário ou termo proibido no título/
            // descrição nunca aparece no feed nem na busca.
            if (shouldHideCached(video)) {
                continue;
            }
            if (!"all".equals(categoryFilter) && !categoryFilter.equals(video.category)) continue;
            if ("following".equals(feedTab) && !video.own
                    && !VideoStore.isFollowing(this, video.ownerName)
                    && !(video.ownerUsername != null && !video.ownerUsername.isEmpty()
                            && VideoStore.isFollowing(this, "@" + video.ownerUsername))) continue;
            if ("local".equals(feedTab) && !video.own
                    && !video.ownerName.toLowerCase(Locale.ROOT).contains("comunidade")
                    && !video.ownerName.toLowerCase(Locale.ROOT).contains("brasil")) continue;
            if (!query.isEmpty()) {
                String haystack = (video.title + " " + video.caption + " " + video.ownerName + " " + video.category + " @" + ProfileStore.usernameForOwner(video.ownerName) + " @" + (video.ownerUsername == null ? "" : video.ownerUsername)).toLowerCase(Locale.ROOT);
                if (!haystack.contains(query)) continue;
            }
            filtered.add(video);
        }
        // 0.47.60 (ANR): no feed principal quem mistura e o
        // FeedOrder; intercalar aqui tambem agrupava/embaralhava
        // os 3.876 videos uma segunda vez na tela principal.
        return interleave ? interleaveFeedByAuthor(filtered)
                : filtered;
    }

    // Feed variado: intercala por autor (um vídeo da conta oficial,
    // um de outro usuário, um de mais um, repetindo), para não ficar
    // mostrando só vídeos de um usuário só. Dentro de cada autor a
    // ordem original/recência é preservada e nenhum vídeo é escondido;
    // se só houver um autor, mostra os vídeos dele normalmente.
    private String feedAuthorKey(VideoStore.VideoItem video) {
        // Nome existe nas duas fontes (embutido e Firebase);
        // username/uid so numa, e o mesmo canal contava como
        // autores diferentes, furando a regra dos 10.
        if (video.ownerName != null
                && !video.ownerName.trim().isEmpty()) {
            return video.ownerName.trim().toLowerCase(Locale.ROOT);
        }
        if (video.ownerUsername != null && !video.ownerUsername.trim().isEmpty()) {
            return "@" + video.ownerUsername.trim().toLowerCase(Locale.ROOT);
        }
        if (video.ownerId != null && !video.ownerId.trim().isEmpty()) {
            return video.ownerId.trim();
        }
        return "";
    }

    private List<VideoStore.VideoItem> interleaveFeedByAuthor(
            List<VideoStore.VideoItem> videos) {
        Map<String, List<VideoStore.VideoItem>> byAuthor = new LinkedHashMap<>();
        for (VideoStore.VideoItem video : videos) {
            String key = feedAuthorKey(video);
            List<VideoStore.VideoItem> authorVideos = byAuthor.get(key);
            if (authorVideos == null) {
                authorVideos = new ArrayList<>();
                byAuthor.put(key, authorVideos);
            }
            authorVideos.add(video);
        }
        if (byAuthor.size() <= 1) return videos;
        // 0.47.18: mistura de verdade — embaralha a ordem dos
        // autores e os vídeos dentro de cada autor, e intercala em
        // rodízio: passa um, passa outro, tudo misturado, nunca
        // uma sequência só de uma pessoa.
        List<List<VideoStore.VideoItem>> authors =
                new ArrayList<>(byAuthor.values());
        Random random = new Random();
        for (List<VideoStore.VideoItem> authorVideos : authors) {
            Collections.shuffle(authorVideos, random);
        }
        Collections.shuffle(authors, random);
        List<VideoStore.VideoItem> result = new ArrayList<>(videos.size());
        boolean added = true;
        for (int round = 0; added; round++) {
            added = false;
            for (List<VideoStore.VideoItem> authorVideos : authors) {
                if (round < authorVideos.size()) {
                    result.add(authorVideos.get(round));
                    added = true;
                }
            }
        }
        return result;
    }

    // Catálogo de exemplos fictícios removido a pedido do Marco:
    // nada de capas de emoji/cor fraca sem vídeo. Ficam só vídeos
    // reais de usuários (locais e do Firebase) e o canal oficial
    // vazio até anúncio. Nenhum dado real é apagado.
    // Perfil da Marcela removido a pedido de Marco: catálogo vazio,
    // ficam só vídeos reais de usuários e o canal oficial.
    private List<VideoStore.VideoItem> exampleCatalog() {
        return new ArrayList<>();
    }

    private int loadNextFeedPage() {
        List<VideoStore.VideoItem> filtered;
        if (showingSearchResults) {
            filtered = new ArrayList<>();
            for (VideoStore.VideoItem v : searchResults) {
                if (ModerationStore.shouldHideVideo(this, v.id,
                        v.status, v.title, v.caption)) continue;
                if (!v.own && VideoStore.isBlocked(this, v.ownerName)) {
                    continue;
                }
                if (!v.remote
                        || RemoteVideos.isPlayableFeedUri(v.uri)) {
                    filtered.add(v);
                }
            }
        } else {
            // Catálogo filtrado em cache (60 s): deslizar para
            // a próxima página não reconstrói milhares de itens
            // na thread principal.
            filtered = filteredFeedCatalog();
        }
        feedTotal = filtered.size();
        boolean mainFeed = !showingSearchResults
                && searchQuery.isEmpty()
                && "all".equals(categoryFilter)
                && "for_you".equals(feedTab);
        if (mainFeed) loadPersistentSeen();
        int added = addFeedPage(filtered, mainFeed);
        if (added == 0 && mainFeed && feedCatalogLoaded
                && !seenFeedIds.isEmpty()) {
            // Esgotou os não vistos: libera só a metade mais
            // antiga da memória (nunca os da fila/sessão atual),
            // em vez de apagar tudo e repetir o que acabou de ver.
            java.util.Set<String> inFeed = new HashSet<>();
            for (VideoStore.VideoItem v : feedItems) {
                inFeed.add(v.id);
                inFeed.add(feedVideoKey(v));
            }
            int toFree = Math.max(1, seenFeedIds.size() / 2);
            java.util.Iterator<String> it = seenFeedIds.iterator();
            while (toFree > 0 && it.hasNext()) {
                String id = it.next();
                if (!inFeed.contains(id)
                        && !sessionSeenFeedIds.contains(id)
                        && !sessionSeenFeedKeys.contains(id)) {
                    it.remove();
                    toFree--;
                }
            }
            savePersistentSeen();
            added = addFeedPage(filtered, true);
        }
        // Vistos são gravados ao assistir (com freio de 5 s) e no
        // onPause; salvar a lista inteira a cada página pesava.
        return added;
    }

    private int addFeedPage(List<VideoStore.VideoItem> filtered,
            boolean mainFeed) {
        // 0.47.56 (Marco): feed variado de verdade — mistura
        // aleatória de todo o catálogo tocável, nenhum vídeo
        // repetido na sessão e o mesmo autor só volta depois de
        // pelo menos 10 vídeos de outros autores, inclusive na
        // virada de página, ao voltar de outra tela e ao reabrir
        // (janela guardada no aparelho). Relaxar a janela só
        // quando é impossível (poucos autores restantes), sem
        // travar e sem repetir vídeo — ver FeedOrder.
        // Busca continua na ordem dos resultados (só evita o
        // mesmo autor colado), para não embaralhar o que a
        // pessoa procurou.
        boolean variedFeed = !showingSearchResults
                && searchQuery.isEmpty();
        java.util.Set<String> inFeed = new HashSet<>();
        for (VideoStore.VideoItem v : feedItems) {
            inFeed.add(v.id);
            inFeed.add(feedVideoKey(v));
        }
        List<VideoStore.VideoItem> candidates = new ArrayList<>();
        java.util.Set<String> candidateKeys = new HashSet<>();
        for (VideoStore.VideoItem video : filtered) {
            if (inFeed.contains(video.id)
                    || inFeed.contains(feedVideoKey(video))) continue;
            if (mainFeed && feedVideoSeen(video)) continue;
            if (variedFeed && feedVideoSessionSeen(video)) continue;
            if (!candidateKeys.add(feedVideoKey(video))) continue;
            candidates.add(video);
        }
        // Enfileirar NÃO marca "visto": visto é ao assistir.
        if (variedFeed) {
            List<VideoStore.VideoItem> ordered = FeedOrder.order(
                    candidates, this::feedOrderAuthorKey,
                    feedWindowSeed(mainFeed), FEED_PAGE_SIZE,
                    new Random());
            feedItems.addAll(ordered);
            return ordered.size();
        }
        int added = 0;
        String lastAuthor = feedItems.isEmpty() ? null
                : feedAuthorKey(feedItems.get(feedItems.size() - 1));
        java.util.Set<String> queued = new HashSet<>(inFeed);
        boolean progress = true;
        while (added < FEED_PAGE_SIZE && progress) {
            progress = false;
            for (VideoStore.VideoItem video : candidates) {
                if (added >= FEED_PAGE_SIZE) break;
                if (queued.contains(video.id)
                        || queued.contains(feedVideoKey(video))) {
                    continue;
                }
                String author = feedAuthorKey(video);
                if (lastAuthor != null && !lastAuthor.isEmpty()
                        && lastAuthor.equals(author)) continue;
                queued.add(video.id);
                queued.add(feedVideoKey(video));
                feedItems.add(video);
                lastAuthor = author;
                added++;
                progress = true;
            }
        }
        if (added < FEED_PAGE_SIZE) {
            boolean onlyLastAuthor = true;
            for (VideoStore.VideoItem video : candidates) {
                if (queued.contains(video.id)
                        || queued.contains(feedVideoKey(video))) {
                    continue;
                }
                if (lastAuthor == null
                        || !lastAuthor.equals(
                                feedAuthorKey(video))) {
                    onlyLastAuthor = false;
                    break;
                }
            }
            if (onlyLastAuthor) {
                for (VideoStore.VideoItem video : candidates) {
                    if (added >= FEED_PAGE_SIZE) break;
                    if (queued.contains(video.id)
                            || queued.contains(feedVideoKey(video))) {
                        continue;
                    }
                    queued.add(video.id);
                    queued.add(feedVideoKey(video));
                    feedItems.add(video);
                    added++;
                }
            }
        }
        return added;
    }

    // 0.47.18: troca de vídeo num lugar só — deslize para cima,
    // fim do vídeo e recuperação usam o mesmo caminho rápido,
    // com a próxima reprodução já pré-carregada.
    private boolean advanceFeed(int delta) {
        if (delta > 0 && !profileFeedMode
                && feedIndex >= feedItems.size() - 1) {
            loadNextFeedPage();
        }
        int next = feedIndex + delta;
        // Pula quebrado/sem URL/escondido na direção do deslize:
        // deslizar para baixo não volta ao vídeo que falhou.
        while (next >= 0 && next < feedItems.size()) {
            VideoStore.VideoItem candidate = feedItems.get(next);
            boolean unplayable = candidate.remote
                    && !RemoteVideos.isPlayableFeedUri(candidate.uri);
            if (!unplayable && !isBrokenFeedVideo(candidate)
                    && !shouldHideCached(candidate)) break;
            next += delta;
            if (delta > 0 && !profileFeedMode
                    && next >= feedItems.size()) {
                int before = feedItems.size();
                loadNextFeedPage();
                if (feedItems.size() == before) break;
            }
        }
        if (next < 0 || next >= feedItems.size()) return false;
        // 0.47.56: se vídeos quebrados foram pulados, a distância
        // entre autores na tela pode encolher. No feed principal,
        // se o próximo é de autor dos últimos 10 exibidos e há
        // outro tocável adiante fora da janela, troca de lugar
        // com ele (sem repetir vídeo e sem travar).
        if (delta > 0 && isMainFeedNow()) {
            loadRecentFeedAuthors();
            String nextAuthor =
                    feedOrderAuthorKey(feedItems.get(next));
            if (recentFeedAuthors.contains(nextAuthor)) {
                for (int i = next + 1; i < feedItems.size(); i++) {
                    VideoStore.VideoItem other = feedItems.get(i);
                    boolean unplayable = other.remote
                            && !RemoteVideos.isPlayableFeedUri(
                                    other.uri);
                    if (unplayable || isBrokenFeedVideo(other)
                            || shouldHideCached(other)) {
                        continue;
                    }
                    if (!recentFeedAuthors.contains(
                            feedOrderAuthorKey(other))) {
                        feedItems.set(i, feedItems.get(next));
                        feedItems.set(next, other);
                        break;
                    }
                }
            }
        }
        feedIndex = next;
        userPausedVideo = false;
        renderFeedItem(feedItems.get(feedIndex));
        return true;
    }

    // Canal oficial Via Láxia/@vialaxia: os vídeos de exemplo foram
    // removidos a pedido do Marco. O canal fica vazio até ele postar
    // um anúncio novo; vídeos de outros usuários não são afetados.
    private List<VideoStore.VideoItem> seedCatalog() {
        return new ArrayList<>();
    }

    private List<VideoStore.VideoItem> buildCatalogForFeed() {
        List<VideoStore.VideoItem> all = new ArrayList<>();
        // Locais primeiro (arquivo neste aparelho toca), depois vídeos
        // públicos aprovados do servidor.
        all.addAll(VideoStore.loadForAccount(this, AccountSync.currentUid(), false));
        all.addAll(seedCatalog());
        all.addAll(remoteVideos);
        all.addAll(exampleCatalog());
        return all;
    }

    private void renderFeed() {
        updateTopTabs();
        updateCategoryTabs();
        mainFeedQueue = true;
        profileFeedMode = false;
        feedIndex = 0;
        feedItems = new ArrayList<>();
        loadNextFeedPage();
        if (feedItems.isEmpty() && !showingSearchResults
                && searchQuery.isEmpty()
                && "all".equals(categoryFilter)
                && "for_you".equals(feedTab)) {
            // 0.47.65 (Marco: as vezes nem tem video): catalogo
            // ainda carregando nao vira tela vazia definitiva;
            // busca compartimento/Firebase e a chegada redesenha.
            // Se o catalogo existe mas tudo esta na memoria de
            // vistos, libera a metade antiga (nunca a sessao) e
            // tenta de novo antes de mostrar vazio.
            if (remoteVideos.isEmpty()) {
                loadFeedCacheInBackground();
                refreshRemoteVideos();
            } else if (feedCatalogLoaded) {
                loadPersistentSeen();
                if (!seenFeedIds.isEmpty()) {
                    int toFree = Math.max(1, seenFeedIds.size() / 2);
                    java.util.Iterator<String> it =
                            seenFeedIds.iterator();
                    while (toFree > 0 && it.hasNext()) {
                        String id = it.next();
                        if (!sessionSeenFeedIds.contains(id)
                                && !sessionSeenFeedKeys.contains(id)) {
                            it.remove();
                            toFree--;
                        }
                    }
                    savePersistentSeen();
                    loadNextFeedPage();
                }
            }
        }
        if (feedItems.isEmpty()) {
            String title = "following".equals(feedTab) ? "Seguindo" : "Nenhum vídeo encontrado";
            String message = "following".equals(feedTab)
                    ? "Você ainda não segue ninguém neste teste.\n\nVolte para Para você e toque em Seguir na bolinha do dono do vídeo."
                    : (!remoteVideosError.isEmpty()
                            ? remoteVideosError
                            : "Ainda não há vídeos publicados para mostrar aqui. "
                                    + "Toque no + para publicar um vídeo.");
            showSimpleFeedMessage(title, message);
            return;
        }
        if (feedIndex < 0) feedIndex = 0;
        if (feedIndex >= feedItems.size()) feedIndex = feedItems.size() - 1;
        renderFeedItem(feedItems.get(feedIndex));
    }

    private void showSimpleFeedMessage(String title, String message) {
        pauseCurrentVideo();
        feedContainer.removeAllViews();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(28), dp(28), dp(28), dp(28));
        box.setBackgroundResource(R.drawable.bg_video_placeholder);
        TextView titleView = text(title, "#FFFFFF", 30, true);
        titleView.setGravity(Gravity.CENTER);
        TextView messageView = text(message, "#FFFFFF", 18, false);
        messageView.setGravity(Gravity.CENTER);
        messageView.setPadding(0, dp(16), 0, 0);
        box.addView(titleView);
        box.addView(messageView);
        Button support = button("🎧 Suporte ao cliente", false);
        support.setOnClickListener(v -> show("support"));
        box.addView(support);
        if (!searchQuery.isEmpty() || !"all".equals(categoryFilter)
                || !"for_you".equals(feedTab)) {
            Button all = button("Ver todos os vídeos", true);
            all.setOnClickListener(v -> {
                searchQuery = "";
                showingSearchResults = false;
                searchResults.clear();
                categoryFilter = "all";
                feedTab = "for_you";
                feedIndex = 0;
                show("home");
            });
            box.addView(all);
        }
        feedContainer.addView(box, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // Vídeo externo (YouTube) no feed: o VideoView não toca URL de
    // embed, por isso abre um mini-player WebView dentro do app. A lista
    // de resultados não mostra marca do YouTube; o player é o embed
    // padrão — não dá para tocar vídeo do YouTube sem nenhuma UI dele.
    private boolean isYoutubeEmbed(String uri) {
        return uri != null && uri.startsWith("https://www.youtube.com/embed/");
    }

    private String youtubeEmbedId(String embedUrl) {
        if (embedUrl == null) return "";
        int at = embedUrl.indexOf("/embed/");
        if (at < 0) return "";
        String id = embedUrl.substring(at + 7);
        int cut = id.length();
        for (char sep : new char[]{'?', '&', '#', '/'}) {
            int i = id.indexOf(sep);
            if (i >= 0 && i < cut) cut = i;
        }
        return id.substring(0, cut).trim();
    }

    // 0.47.13 — Erro 153 ("Erro de configuração do leitor de
    // vídeo"): o YouTube exige a identidade de quem incorpora o
    // embed (EMBEDDER_IDENTITY_MISSING_REFERRER). Carregar o embed
    // sem referer, como na 0.47.12, devolve a tela de erro. A
    // correção, testada contra o próprio YouTube: mandar o header
    // Referer do aplicativo e o parâmetro origin combinando.
    private static final String YOUTUBE_ORIGIN = "https://com.mvvideo.app";

    private String youtubePlayerUrl(String videoId, boolean autoplay,
                                    boolean nocookie) {
        return youtubePlayerUrl(videoId, autoplay, nocookie, 0);
    }

    private String youtubePlayerUrl(String videoId, boolean autoplay,
                                    boolean nocookie, int attempt) {
        // 0.47.18: SEM loop — acabou o vídeo curto, o feed já
        // joga o próximo no lugar (watchYoutubeEnded). Sem vídeos
        // relacionados de outros canais e com controles mínimos.
        return (nocookie ? "https://www.youtube-nocookie.com/embed/"
                : "https://www.youtube.com/embed/") + videoId
                + "?autoplay=" + (autoplay ? "1" : "0")
                + (autoplay ? "" : "&mute=1")
                + "&playsinline=1&rel=0&modestbranding=1&controls=0"
                + "&fs=0&vq=" + suggestedVideoQuality(attempt)
                + "&enablejsapi=1&origin=" + YOUTUBE_ORIGIN;
    }

    // 0.47.26 (nitidez): pede ao player a maior qualidade que a
    // tela realmente mostra, em tempo real, sem forçar uma
    // qualidade pesada que trave o vídeo. No Wi-Fi (rede não
    // medida) e tela grande pede 1080p; nos dados móveis limita
    // a 720p para não engasgar nem gastar o pacote do usuário.
    // É sugestão ao player: se a rede cair, ele reduz sozinho
    // em vez de congelar (qualidade adaptativa continua ativa).
    private String suggestedVideoQuality() {
        return suggestedVideoQuality(0);
    }

    // 0.47.29 (compatibilidade): resolução que o aparelho e a
    // rede realmente reproduzem. Aparelho fraco (pouca memória),
    // tela pequena ou rede lenta começam leves (360p/480p) e o
    // player adaptativo só sobe se aguentar; aparelho bom no
    // Wi-Fi recebe a melhor resolução da tela. Retentativa após
    // falha rebaixa para 360p — nunca começa numa resolução que
    // o aparelho não reproduz gerando tela preta/aviso.
    private String suggestedVideoQuality(int attempt) {
        if (attempt > 0) return "medium";
        try {
            android.util.DisplayMetrics metrics =
                    getResources().getDisplayMetrics();
            int maiorLado = Math.max(metrics.widthPixels,
                    metrics.heightPixels);
            boolean medida = true;
            ConnectivityManager manager = (ConnectivityManager)
                    getSystemService(CONNECTIVITY_SERVICE);
            if (manager != null) {
                medida = manager.isActiveNetworkMetered();
            }
            // Rede lenta (3G): 360p abre na hora em vez de
            // ficar preto esperando resolução maior.
            if (isSlowNetwork()) return "medium";
            // Aparelho fraco: pouca memória ou tela pequena
            // começa leve (480p) e sobe sozinho se aguentar.
            android.app.ActivityManager am =
                    (android.app.ActivityManager)
                    getSystemService(ACTIVITY_SERVICE);
            boolean fraco = maiorLado < 1100 || (am != null
                    && (am.isLowRamDevice()
                    || am.getMemoryClass() <= 128));
            if (fraco) return "large";
            // Dados móveis: teto 720p. Wi-Fi bom: melhor da tela.
            if (medida) return "hd720";
            if (maiorLado >= 1600) return "hd1080";
            return "hd720";
        } catch (Exception ignored) {
            return "large";
        }
    }

    // 0.47.27: rede lenta de verdade (3G): celular com banda
    // estimada baixa. Wi-Fi e 4G/5G não entram aqui.
    private boolean isWeakDeviceForPreload() {
        try {
            android.util.DisplayMetrics metrics =
                    getResources().getDisplayMetrics();
            int maiorLado = Math.max(metrics.widthPixels,
                    metrics.heightPixels);
            android.app.ActivityManager am =
                    (android.app.ActivityManager)
                    getSystemService(ACTIVITY_SERVICE);
            return maiorLado < 1100 || (am != null
                    && (am.isLowRamDevice()
                    || am.getMemoryClass() <= 128));
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isSlowNetwork() {
        try {
            ConnectivityManager manager = (ConnectivityManager)
                    getSystemService(CONNECTIVITY_SERVICE);
            if (manager == null) return false;
            android.net.Network network = manager.getActiveNetwork();
            if (network == null) return true;
            android.net.NetworkCapabilities caps =
                    manager.getNetworkCapabilities(network);
            if (caps == null) return true;
            int kbps = caps.getLinkDownstreamBandwidthKbps();
            if (caps.hasTransport(
                    android.net.NetworkCapabilities.TRANSPORT_CELLULAR)) {
                return kbps > 0 && kbps < 2000;
            }
            // Wi-Fi fraco/desconhecido tratado como lento:
            // começa leve e sobe, em vez de pedir 1080p e travar.
            return kbps > 0 && kbps < 5000;
        } catch (Exception ignored) {
            return false;
        }
    }

    // Fila longa de cache (até 400 vídeos): só Wi-Fi/Ethernet
    // sem medição e com banda boa. Dados móveis, Wi-Fi medido
    // (hotspot) ou rede fraca não entram, para não gastar o
    // plano nem roubar rede do vídeo que está na tela.
    private boolean isGoodUnmeteredNetworkForCacheQueue() {
        try {
            ConnectivityManager manager = (ConnectivityManager)
                    getSystemService(CONNECTIVITY_SERVICE);
            if (manager == null
                    || manager.isActiveNetworkMetered()) {
                return false;
            }
            android.net.Network network = manager.getActiveNetwork();
            if (network == null) return false;
            android.net.NetworkCapabilities caps =
                    manager.getNetworkCapabilities(network);
            if (caps == null
                    || !(caps.hasTransport(
                            android.net.NetworkCapabilities
                                    .TRANSPORT_WIFI)
                            || caps.hasTransport(
                                    android.net.NetworkCapabilities
                                            .TRANSPORT_ETHERNET))
                    || !caps.hasCapability(
                            android.net.NetworkCapabilities
                                    .NET_CAPABILITY_NOT_METERED)
                    || !caps.hasCapability(
                            android.net.NetworkCapabilities
                                    .NET_CAPABILITY_INTERNET)) {
                return false;
            }
            int kbps = caps.getLinkDownstreamBandwidthKbps();
            return (kbps == 0 || kbps >= 10000)
                    && !isSlowNetwork();
        } catch (Exception ignored) {
            return false;
        }
    }

    private java.util.Map<String, String> youtubeHeaders() {
        java.util.Map<String, String> headers = new HashMap<>();
        headers.put("Referer", YOUTUBE_ORIGIN + "/");
        return headers;
    }

    private void loadYoutubePlayer(WebView webView, String videoId,
                                   boolean autoplay) {
        int attempt = youtubeAttempts.containsKey(videoId)
                ? youtubeAttempts.get(videoId) : 0;
        webView.setTag(videoId);
        webView.loadUrl(youtubePlayerUrl(videoId, autoplay,
                attempt > 0, attempt), youtubeHeaders());
    }

    // Vigia do leitor: se o player mostrar erro (153, indisponível,
    // incorporação recusada), tenta de novo pelo domínio nocookie e,
    // se ainda falhar, pula para o próximo vídeo do feed em vez de
    // travar na tela de erro. Teto de pulos seguidos para não
    // varrer o feed inteiro quando o problema é a internet.
    private int youtubeWatchGen = 0;

    private void watchYoutubePlayer(WebView webView) {
        final int gen = ++youtubeWatchGen;
        // 0.47.15: primeira conferência em ~1 s (antes 2,8 s) e
        // prazo total de ~4 s por vídeo: se não tocar nesse tempo,
        // pula para o próximo em vez de deixar o usuário esperando.
        final long startedAt = youtubeWatchStartedAt;
        handler.postDelayed(() -> {
            if (gen != youtubeWatchGen
                    || webView != currentYoutubeWebView
                    || !"home".equals(section)) return;
            if (userPausedVideo) {
                // Pausa da pessoa é respeitada: o vigia espera
                // sem mandar tocar e sem gastar o prazo.
                youtubeWatchStartedAt = System.currentTimeMillis();
                handler.postDelayed(
                        () -> watchYoutubePlayer(webView), 900);
                return;
            }
            // 0.47.64 (ANR): conferir so o <video> no caminho
            // normal. Ler innerText a cada vigia forca layout da
            // pagina pesada do YouTube; texto de erro so perto
            // do prazo, quando ainda nao tocou.
            boolean scanErrorText = youtubeLoadingChecks >= 3;
            String watcherJs = "(function(){var v=document.querySelector('video');"
                    + "if(v&&v.paused&&!v.ended){var p=v.play();"
                    + "if(p&&p.catch)p.catch(function(){});}"
                    + "if(v&&!v.paused&&v.currentTime>0.15"
                    + "&&v.readyState>=3&&v.videoWidth>0)return 'ok';"
                    + (scanErrorText
                    ? "var t=document.body?(document.body.innerText||'').slice(0,600):'';"
                    // 0.47.68 (Marco): so erro explicito forte.
                    // Palavra solta na pagina (idade, restricted,
                    // watch on youtube) pulava video bom antes
                    // de reproduzir.
                    + "if(/Erro 153|Error 153|"
                    + "este vídeo não está disponível|"
                    + "this video is unavailable|"
                    + "video unavailable|playback error|"
                    + "sign in to confirm your age|"
                    + "confirm your age|"
                    + "this video is private|"
                    + "embedding disabled|"
                    + "playback on other websites has been "
                    + "disabled/i.test(t))"
                    + "return 'error';"
                    : "")
                    + "return 'loading';})()";
            webView.evaluateJavascript(watcherJs,
                    value -> {
                        // 0.47.70 (ANR): vigia velho nao revive.
                        if (gen != youtubeWatchGen
                                || webView != currentYoutubeWebView
                                || !"home".equals(section)) return;
                        String state = value == null ? ""
                                : value.replace("\"", "");
                        if ("ok".equals(state)) {
                            currentYoutubePlaying = true;
                            // Tocando de verdade: para a vibração.
                            stopEntryVibration();
                            consecutiveYoutubeSkips = 0;
                            consecutiveBrokenSkips = 0;
                            hideFeedThumb();
                            youtubeLoadingChecks = 0;
                            // 0.47.27: pré-carga só depois que o
                            // vídeo da tela já toca — antes ela
                            // roubava a rede dele (tela preta no 3G).
                            preloadNextYoutubeVideos();
                            preloadNextDirectVideo();
                            prefetchQueueThumbnails();
                            watchYoutubeEnded(webView);
                            return;
                        }
                        long elapsed = System.currentTimeMillis()
                                - youtubeWatchStartedAt;
                        // 0.47.27: prazo curto no Wi-Fi; no 3G um
                        // pouco mais, com a miniatura visível o
                        // tempo todo (nunca preto puro).
                        // 0.47.68 (Marco): video da tela reproduz
                        // do comeco ao fim; timer nao pula antes
                        // de reproduzir. Prazo longo so para
                        // erro real/sem rede, com miniatura.
                        long deadline = isSlowNetwork()
                                ? 20000 : 12000;
                        if (!"error".equals(state)
                                && elapsed < deadline
                                && ++youtubeLoadingChecks < 40) {
                            // Ainda carregando dentro do prazo de
                            // ~4 s: confere de novo rapidinho.
                            watchYoutubePlayer(webView);
                            return;
                        }
                        youtubeLoadingChecks = 0;
                        String videoId = String.valueOf(webView.getTag());
                        int attempt = youtubeAttempts.containsKey(videoId)
                                ? youtubeAttempts.get(videoId) : 0;
                        if (attempt < 1) {
                            // Uma tentativa pelo domínio nocookie
                            // com qualidade rebaixada (360p), que
                            // toca em qualquer aparelho, antes de
                            // pular — sem aviso para o usuário.
                            if (youtubeAttempts.size() > 1000) {
                                youtubeAttempts.clear();
                            }
                            youtubeAttempts.put(videoId, 1);
                            youtubeWatchStartedAt =
                                    System.currentTimeMillis();
                            loadYoutubePlayer(webView, videoId, true);
                            watchYoutubePlayer(webView);
                            return;
                        }
                        // Timeout pode ser só internet caída: não
                        // condena vídeo bom para sempre. Só erro
                        // explícito do player marca quebrado.
                        if ("error".equals(state)) {
                            markYoutubeBroken(videoId);
                        }
                        consecutiveYoutubeSkips++;
                        if (consecutiveYoutubeSkips >= 5) {
                            // Rede provavelmente caiu: para de
                            // varrer o catálogo, mantém miniatura
                            // visível e deixa deslizar/tentar.
                            consecutiveYoutubeSkips = 0;
                            Toast.makeText(MainActivity.this,
                                    "A internet está lenta. Deslize para tentar outro vídeo.",
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (!advanceFeed(1)) {
                            // Sem beco: carrega outra página e,
                            // se ainda assim não houver, remonta o
                            // feed já sem os quebrados. Nunca fica
                            // parado na tela preta/de erro.
                            loadNextFeedPage();
                            if (!advanceFeed(1)) {
                                consecutiveYoutubeSkips = 0;
                                renderFeed();
                            }
                        }
                    });
        }, youtubeLoadingChecks == 0 ? 900 : 1800);
        // 0.47.31: primeira conferência em ~0,45 s — detecta o
        // vídeo tocando, tira a miniatura e manda tocar mais
        // cedo; prazo total e pulos continuam os mesmos.
    }

    // 0.47.18: acabou um vídeo, já joga outro no lugar. Confere
    // o fim do player sem travar a tela; se o usuário pausou ou
    // saiu do feed, não avança sozinho.
    // 0.47.57 (anti-travamento): geração do vigia de fim — voltar
    // ao aplicativo/retomar criava outra cadeia de conferência do
    // mesmo vídeo (várias consultando o player a cada 2,5 s e risco
    // de pular dois vídeos no fim). Só a cadeia mais nova vive.
    private int youtubeEndedGen = 0;

    private void watchYoutubeEnded(WebView webView) {
        watchYoutubeEnded(webView, ++youtubeEndedGen);
    }

    private void watchYoutubeEnded(WebView webView, int gen) {
        handler.postDelayed(() -> {
            if (gen != youtubeEndedGen
                    || webView != currentYoutubeWebView
                    || !"home".equals(section)) return;
            if (userPausedVideo) {
                // Pausado pela pessoa: continua vigiando para
                // avançar quando retomar e o vídeo acabar.
                watchYoutubeEnded(webView, gen);
                return;
            }
            webView.evaluateJavascript(
                    // 0.47.68: fim real confirmado — tocou de
                    // verdade e chegou ao fim. ended prematuro
                    // de previa/metadado nao pula o video.
                    "(function(){var v=document.querySelector('video');"
                    + "if(!v)return 'none';"
                    + "if(v.duration>3&&v.currentTime>2"
                    + "&&v.currentTime>=v.duration-0.35)"
                    + "return 'ended';"
                    + "if(v.ended&&v.duration>0"
                    + "&&v.currentTime>=v.duration-1)"
                    + "return 'ended';"
                    + "return 'playing';})()",
                    value -> {
                        if (gen != youtubeEndedGen
                                || webView != currentYoutubeWebView
                                || !"home".equals(section)) return;
                        String state = value == null ? ""
                                : value.replace("\"", "");
                        if ("ended".equals(state)) {
                            // 0.47.70 (ANR): so monta pagina nova
                            // perto do fim da fila. Antes cada fim
                            // de video varria o catalogo inteiro
                            // (3.876) na tela principal e a fila
                            // crescia sem teto atras do video.
                            if (feedIndex >= feedItems.size() - 6) {
                                loadNextFeedPage();
                            }
                            if (!advanceFeed(1)) {
                                // Último da lista: repete este em
                                // vez de deixar a tela parada.
                                webView.evaluateJavascript(
                                        "var v=document.querySelector('video');"
                                        + "if(v){v.currentTime=0;v.play();}",
                                        null);
                                watchYoutubeEnded(webView, gen);
                            }
                        } else {
                            watchYoutubeEnded(webView, gen);
                        }
                    });
        // 0.47.59 (ANR no feed): conferir o fim a cada 3,5 s
        // basta e disputa menos com o vídeo tocando.
        }, 3500);
    }

    private WebView createYoutubeWebView() {
        WebView webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        // Sem isto o autoplay do embed fica esperando um toque que
        // nunca vem no feed e o vídeo parece indisponível.
        settings.setMediaPlaybackRequiresUserGesture(false);
        // 0.47.26 (nitidez): renderiza o player no tamanho exato
        // da tela do aparelho, pixel a pixel. Antes a página era
        // montada numa largura larga genérica e depois esticada/
        // encolhida para caber, o que borrava a imagem. Sem zoom
        // de texto: 100% é o tamanho real.
        settings.setLoadWithOverviewMode(false);
        settings.setUseWideViewPort(false);
        settings.setTextZoom(100);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        // 0.47.29 (compatibilidade): WebView antiga/fraca toca
        // o player sem bloquear conteúdo misto nem travar o
        // desenho do vídeo.
        settings.setMixedContentMode(
                WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        settings.setAllowContentAccess(true);
        settings.setDatabaseEnabled(true);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        webView.setBackgroundColor(Color.TRANSPARENT);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view,
                    WebResourceRequest request) {
                String host = request.getUrl() == null ? ""
                        : String.valueOf(request.getUrl().getHost());
                // Só o player fica dentro do app; qualquer outro
                // destino não abre por cima do feed.
                return !(host.endsWith("youtube.com")
                        || host.endsWith("youtube-nocookie.com")
                        || host.endsWith("googlevideo.com")
                        || host.endsWith("ytimg.com")
                        || host.endsWith("gstatic.com")
                        || host.endsWith("google.com"));
            }

            @Override
            public void onReceivedError(WebView view,
                    WebResourceRequest request,
                    android.webkit.WebResourceError error) {
                // Falha de rede no player da tela: o vigia decide
                // entre tentar de novo e pular o vídeo.
                if (request != null && request.isForMainFrame()
                        && view == currentYoutubeWebView) {
                    watchYoutubePlayer(view);
                }
            }
        });
        return webView;
    }

    // Pega a WebView do pool (pré-carregada) ou cria uma nova,
    // respeitando o teto de 5. Quem sai do pool é destruído.
    private WebView obtainYoutubeWebView(String videoId, boolean autoplay) {
        WebView webView = youtubePool.remove(videoId);
        boolean preloaded = webView != null
                && videoId.equals(String.valueOf(webView.getTag()));
        if (webView == null && spareYoutubeWebView != null) {
            webView = spareYoutubeWebView;
            spareYoutubeWebView = null;
        }
        if (webView == null) webView = createYoutubeWebView();
        if (webView.getParent() instanceof ViewGroup) {
            ((ViewGroup) webView.getParent()).removeView(webView);
        }
        youtubePool.put(videoId, webView);
        while (youtubePool.size() > YOUTUBE_POOL_MAX) {
            String eldest = youtubePool.keySet().iterator().next();
            if (eldest.equals(videoId)
                    || eldest.equals(currentYoutubeId)) break;
            destroyYoutubeWebView(youtubePool.remove(eldest));
        }
        webView.onResume();
        if (preloaded) {
            // 0.47.15: já estava pré-carregada — NÃO recarrega a
            // página (era isso que fazia a troca demorar); só manda
            // tocar. Se não tocar, o vigia de ~4 s pula/recupera.
            webView.evaluateJavascript(
                    "(function(){var v=document.querySelector('video');"
                    + "if(v){v.muted=false;var p=v.play();"
                    + "if(p&&p.catch)p.catch(function(){});}})()",
                    null);
        } else {
            loadYoutubePlayer(webView, videoId, autoplay);
        }
        return webView;
    }

    private void destroyYoutubeWebView(WebView webView) {
        if (webView == null) return;
        try {
            if (webView.getParent() instanceof ViewGroup) {
                ((ViewGroup) webView.getParent()).removeView(webView);
            }
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.onPause();
            webView.destroy();
        } catch (Exception ignored) {
        }
    }

    // Pré-carrega as próximas reproduções do feed (pausadas, sem som)
    // depois que a da tela já começou, para não competir com ela.
    // Tira do pool o player mais antigo que não é o da tela,
    // para pré-carga nova não ficar bloqueada por vídeo velho.
    private void pruneYoutubePool(String keepId) {
        while (youtubePool.size() >= YOUTUBE_POOL_MAX) {
            String eldest = null;
            for (String key : youtubePool.keySet()) {
                if (!key.equals(currentYoutubeId)
                        && !key.equals(keepId)) {
                    eldest = key;
                    break;
                }
            }
            if (eldest == null) return;
            destroyYoutubeWebView(youtubePool.remove(eldest));
        }
    }

    // 0.47.65 (Marco: previa pronta): miniaturas dos proximos
    // da fila baixadas/decodificadas fora da tela principal,
    // depois que o atual ja toca. So imagem leve em cache
    // (memoria+disco), nunca os arquivos dos videos.
    private void prefetchQueueThumbnails() {
        if (!"home".equals(section)) return;
        // 0.47.70 (ANR): deslizar rapido enfileirava tarefas de
        // ate 8 miniaturas sem teto atras do video da tela.
        if (!thumbPrefetchRunning.compareAndSet(false, true)) {
            return;
        }
        int count = isSlowNetwork() ? 2 : 4;
        java.util.List<String> urls = new ArrayList<>();
        for (int i = feedIndex + 1;
                i < feedItems.size() && urls.size() < count; i++) {
            VideoStore.VideoItem v = feedItems.get(i);
            String url = v.thumbnailUrl != null
                    && v.thumbnailUrl.startsWith("https://")
                    ? v.thumbnailUrl : "";
            if (url.isEmpty() && isYoutubeEmbed(v.uri)) {
                String id = youtubeEmbedId(v.uri);
                if (!id.isEmpty()) {
                    url = "https://i.ytimg.com/vi/" + id
                            + "/hqdefault.jpg";
                }
            }
            if (!url.isEmpty()) urls.add(url);
        }
        if (urls.isEmpty()) {
            thumbPrefetchRunning.set(false);
            return;
        }
        THUMB_EXECUTOR.execute(() -> {
          try {
            for (String url : urls) {
                try {
                    synchronized (thumbCache) {
                        if (thumbCache.containsKey(url)) continue;
                    }
                    java.io.File dir = new java.io.File(
                            getCacheDir(), "thumbs");
                    java.io.File file = new java.io.File(dir,
                            Math.abs(url.hashCode()) + "_hd.jpg");
                    Bitmap bitmap = null;
                    if (file.isFile() && file.length() > 0) {
                        bitmap = decodeSampledFile(
                                file.getAbsolutePath(), 720);
                    }
                    if (bitmap == null) {
                        bitmap = downloadSharpThumbnail(url,
                                isSlowNetwork());
                        if (bitmap != null
                                && bitmap.getWidth() >= 640) {
                            dir.mkdirs();
                            java.io.FileOutputStream out =
                                    new java.io.FileOutputStream(
                                            file);
                            bitmap.compress(
                                    Bitmap.CompressFormat.JPEG,
                                    92, out);
                            out.close();
                            pruneThumbDiskCache(dir);
                        }
                    }
                    if (bitmap != null) {
                        synchronized (thumbCache) {
                            thumbCache.put(url, bitmap);
                            trimThumbCacheLocked();
                        }
                    }
                } catch (Exception ignored) { }
            }
          } finally {
            thumbPrefetchRunning.set(false);
          }
        });
    }

    private void preloadNextYoutubeVideos() {
        preloadNextYoutubeVideos(false);
    }

    private void preloadNextYoutubeVideos(boolean currentIsDirect) {
        // 0.47.27: nada de pré-carregar competindo com o vídeo
        // da tela; no 3G, só o próximo e com respiro maior.
        if (!currentYoutubePlaying && !currentIsDirect) return;
        // ANR (Marco): um player de cada vez. Direto/socorrista
        // tocando nao ganha WebView do YouTube carregando atras;
        // o proximo YouTube carrega ao deslizar, com miniatura.
        if (currentExoPlayer != null
                || multiEngineRouter.isActive()
                || currentVideoView != null) return;
        boolean slow = isSlowNetwork();
        // 0.47.64 (ANR concreto): no aparelho fraco ou 3G nao
        // nasce um segundo player YouTube completo atras do
        // video da tela. Deslizar carrega o proximo na hora,
        // com miniatura visivel; o video atual fica leve.
        if (slow || isWeakDeviceForPreload()) return;
        // 0.47.25 (ANR): pré-carga escalonada — um player por vez,
        // com respiro entre eles, para nunca travar toque/swipe.
        // Ordem: próximo, anterior, seguintes (deslizar para baixo
        // também instantâneo).
        // 0.47.48 (ANR): só próximo (e anterior em rede boa).
        // Pré-carregar 4 players de uma vez era a maior fonte
        // de saturação depois que o vídeo da tela começava.
        // 0.47.60 (ANR): so o proximo. Anterior + proximo eram
        // dois players YouTube completos carregando atras do
        // video da tela no aparelho fraco.
        int[] order = new int[]{feedIndex + 1};
        int slot = 0;
        for (int i : order) {
            if (slot >= YOUTUBE_POOL_MAX - 1) break;
            if (i < 0 || i >= feedItems.size()) continue;
            VideoStore.VideoItem next = feedItems.get(i);
            if (!isYoutubeEmbed(next.uri)) continue;
            String id = youtubeEmbedId(next.uri);
            if (id.isEmpty() || youtubePool.containsKey(id)
                    || brokenYoutubeIds.contains(id)) continue;
            final String preloadId = id;
            handler.postDelayed(() -> {
                if (!"home".equals(section)) return;
                if (youtubePool.containsKey(preloadId)) return;
                // Deslizou rápido: só pré-carrega se ainda for o
                // próximo/anterior do vídeo da tela.
                boolean stillNear = false;
                for (int near : new int[]{feedIndex + 1,
                        feedIndex - 1}) {
                    if (near >= 0 && near < feedItems.size()
                            && preloadId.equals(youtubeEmbedId(
                                    feedItems.get(near).uri))) {
                        stillNear = true;
                    }
                }
                if (!stillNear) return;
                pruneYoutubePool(preloadId);
                if (youtubePool.size() >= YOUTUBE_POOL_MAX) return;
                WebView preloaded = createYoutubeWebView();
                loadYoutubePlayer(preloaded, preloadId, false);
                youtubePool.put(preloadId, preloaded);
            }, (slow ? 2500L : 1800L) + slot * 900L);
            slot++;
        }
    }

    // 0.47.31 (velocidade): aquece o motor do player em paralelo
    // com a leitura do compartimento, para o primeiro vídeo da
    // abertura não pagar o custo de criar a primeira WebView.
    private void warmUpYoutubePlayer() {
        try {
            if (spareYoutubeWebView == null && youtubePool.isEmpty()
                    && currentExoPlayer == null
                    && currentYoutubeWebView == null
                    && !multiEngineRouter.isActive()) {
                spareYoutubeWebView = createYoutubeWebView();
                spareYoutubeWebView.loadUrl("about:blank");
            }
        } catch (Exception ignored) {
            spareYoutubeWebView = null;
        }
    }

    // 0.47.31 (perfil oficial rápido): pré-carrega um vídeo do
    // perfil oficial (pausado, sem som) para o toque reproduzir
    // em ~0,5-1 s em rede boa. Respeita o teto do pool: sai o
    // player mais antigo que não é o da tela. No 3G a qualidade
    // já nasce leve (360p) pela regra da 0.47.29.
    private void preloadOfficialVideo(String videoId) {
        if (videoId == null || videoId.isEmpty()
                || youtubePool.containsKey(videoId)
                || brokenYoutubeIds.contains(videoId)) return;
        while (youtubePool.size() >= YOUTUBE_POOL_MAX) {
            String eldest = null;
            for (String key : youtubePool.keySet()) {
                if (!key.equals(currentYoutubeId)) {
                    eldest = key;
                    break;
                }
            }
            if (eldest == null) return;
            destroyYoutubeWebView(youtubePool.remove(eldest));
        }
        WebView preloaded = spareYoutubeWebView != null
                ? spareYoutubeWebView : createYoutubeWebView();
        spareYoutubeWebView = null;
        loadYoutubePlayer(preloaded, videoId, false);
        youtubePool.put(videoId, preloaded);
    }

    // Pré-carga escalonada dos primeiros vídeos visíveis da
    // grade oficial: um player por vez, com respiro (sem ANR e
    // sem roubar a rede das miniaturas). No 3G, só o primeiro.
    private void preloadOfficialVideos(int from) {
        int count = 1;
        int slot = 0;
        for (int i = from; i < officialVideos.size()
                && slot < count; i++) {
            VideoStore.VideoItem video = officialVideos.get(i);
            if (!isYoutubeEmbed(video.uri)) continue;
            String id = youtubeEmbedId(video.uri);
            if (id.isEmpty() || youtubePool.containsKey(id)
                    || brokenYoutubeIds.contains(id)) continue;
            final String preloadId = id;
            handler.postDelayed(() -> {
                if (!"official_profile".equals(section)) return;
                preloadOfficialVideo(preloadId);
            }, 400L + slot * 900L);
            slot++;
        }
    }

    // Miniatura imediata atrás do player: o usuário vê o vídeo em
    // menos de 5 s enquanto o player termina de carregar por cima.
    private ImageView addThumbnailBehind(FrameLayout page,
            VideoStore.VideoItem video, String videoId) {
        String thumbUrl = video.thumbnailUrl != null
                && video.thumbnailUrl.startsWith("https://")
                ? video.thumbnailUrl
                : (videoId == null || videoId.isEmpty() ? ""
                        : "https://i.ytimg.com/vi/" + videoId
                                + "/hqdefault.jpg");
        ImageView thumb = new ImageView(this);
        thumb.setClickable(false);
        thumb.setFocusable(false);
        // Por CIMA do player (que nasce preto) até tocar de
        // verdade; botões/textos do feed ficam acima dela.
        thumb.setElevation(dp(2));
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        // Nunca tela preta: fundo colorido do vídeo enquanto a
        // miniatura chega.
        thumb.setBackgroundColor(video.coverColor != 0
                ? video.coverColor : 0xFF263238);
        page.addView(thumb, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        if (thumbUrl.isEmpty()) return thumb;
        Bitmap cached;
        synchronized (thumbCache) {
            cached = thumbCache.get(thumbUrl);
        }
        if (cached != null) {
            setSharpBitmap(thumb, cached);
            return thumb;
        }
        thumb.setTag(thumbUrl);
        THUMB_EXECUTOR.execute(() -> {
            try {
                if (thumb.getParent() == null) return;
                // 0.47.17: miniatura guardada no aparelho — ao abrir
                // de novo ela aparece na hora, sem baixar de novo.
                // 0.47.26 (nitidez): nome novo "_hd" para não reusar
                // a miniatura pequena/borrada guardada antes.
                java.io.File thumbFile = new java.io.File(
                        new java.io.File(getCacheDir(), "thumbs"),
                        Math.abs(thumbUrl.hashCode()) + "_hd.jpg");
                Bitmap bitmap = null;
                if (thumbFile.isFile() && thumbFile.length() > 0) {
                    bitmap = decodeSampledFile(
                            thumbFile.getAbsolutePath(), 720);
                }
                if (bitmap == null) {
                    // 0.47.26 (nitidez): baixa a miniatura na maior
                    // resolução que existe (1280px em vez de 480px),
                    // para ela não esticar borrada na tela inteira
                    // enquanto o vídeo carrega. Se o vídeo não tiver
                    // versão grande, volta para a miniatura comum.
                    bitmap = downloadSharpThumbnail(thumbUrl,
                            isSlowNetwork());
                    if (bitmap != null && bitmap.getWidth() >= 640) {
                        try {
                            thumbFile.getParentFile().mkdirs();
                            java.io.FileOutputStream out =
                                    new java.io.FileOutputStream(thumbFile);
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out);
                            out.close();
                            pruneThumbDiskCache(
                                    thumbFile.getParentFile());
                        } catch (Exception ignored) { }
                    }
                }
                if (bitmap == null) return;
                synchronized (thumbCache) {
                    thumbCache.put(thumbUrl, bitmap);
                    trimThumbCacheLocked();
                }
                final Bitmap shown = bitmap;
                runOnUiThread(() -> {
                    if (thumb.getParent() != null) {
                        setSharpBitmap(thumb, shown);
                    }
                });
            } catch (Exception ignored) {
            }
        });
        return thumb;
    }

    // 0.47.26 (nitidez): versão grande da miniatura do YouTube.
    // A comum (hqdefault) tem 480px e borra esticada na tela
    // inteira; a maxresdefault tem 1280px. Só troca o nome do
    // arquivo na mesma URL — nenhuma outra fonte é inventada.
    static String sharpThumbnailUrl(String thumbUrl) {
        if (thumbUrl == null
                || !thumbUrl.contains("i.ytimg.com/vi/")) {
            return thumbUrl;
        }
        return thumbUrl
                .replace("/hqdefault.jpg", "/maxresdefault.jpg")
                .replace("/mqdefault.jpg", "/maxresdefault.jpg")
                .replace("/sddefault.jpg", "/maxresdefault.jpg")
                .replace("/default.jpg", "/maxresdefault.jpg");
    }

    // Baixa a miniatura grande; se ela não existir para este
    // vídeo (erro ou imagem-placeholder minúscula), baixa a
    // comum. Roda fora da tela (thread), sem travar o feed.
    static Bitmap downloadSharpThumbnail(String thumbUrl) {
        return downloadSharpThumbnail(thumbUrl, false);
    }

    // 0.47.27: em rede lenta baixa a miniatura leve (480px,
    // poucos KB) direto — ela aparece na hora atrás do player
    // em vez de a tela ficar preta esperando a grande.
    static Bitmap downloadSharpThumbnail(String thumbUrl,
                                         boolean fast) {
        if (fast) return downloadBitmap(thumbUrl);
        String sharpUrl = sharpThumbnailUrl(thumbUrl);
        if (sharpUrl != null && !sharpUrl.equals(thumbUrl)) {
            Bitmap sharp = downloadBitmap(sharpUrl);
            if (sharp != null && sharp.getWidth() >= 640) {
                return sharp;
            }
        }
        return downloadBitmap(thumbUrl);
    }

    // 0.47.60 (ANR): miniatura decodificada no tamanho da tela
    // (max. 720px de largura), nao em 1280px cheio na memoria.
    private static Bitmap decodeSampledBytes(byte[] data,
                                             int maxWidth) {
        try {
            android.graphics.BitmapFactory.Options bounds =
                    new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeByteArray(
                    data, 0, data.length, bounds);
            android.graphics.BitmapFactory.Options options =
                    new android.graphics.BitmapFactory.Options();
            int sample = 1;
            while (bounds.outWidth / sample > maxWidth) {
                sample *= 2;
            }
            options.inSampleSize = sample;
            return android.graphics.BitmapFactory.decodeByteArray(
                    data, 0, data.length, options);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Bitmap decodeSampledFile(String path,
                                            int maxWidth) {
        try {
            android.graphics.BitmapFactory.Options bounds =
                    new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(path, bounds);
            android.graphics.BitmapFactory.Options options =
                    new android.graphics.BitmapFactory.Options();
            int sample = 1;
            while (bounds.outWidth / sample > maxWidth) {
                sample *= 2;
            }
            options.inSampleSize = sample;
            return android.graphics.BitmapFactory.decodeFile(
                    path, options);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Bitmap downloadBitmap(String url) {
        java.net.HttpURLConnection conn = null;
        try {
            conn = (java.net.HttpURLConnection)
                    new java.net.URL(url).openConnection();
            conn.setConnectTimeout(2500);
            conn.setReadTimeout(3000);
            if (conn.getResponseCode() != 200) return null;
            java.io.ByteArrayOutputStream bytes =
                    new java.io.ByteArrayOutputStream();
            java.io.InputStream in = conn.getInputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                if (bytes.size() + read > 2_000_000) return null;
                bytes.write(buffer, 0, read);
            }
            in.close();
            return decodeSampledBytes(bytes.toByteArray(), 720);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    // 0.47.26 (nitidez) + 0.47.31 (natural e limpa): ao encaixar
    // a miniatura na tela, usa filtragem de verdade na escala
    // (sem serrilhado nem borrão extra) e NENHUM filtro de cor,
    // contraste ou sharpen artificial — a imagem fica como o
    // olho vê, na resolução certa da tela e da rede (0.47.29).
    // Custo zero: é o desenho normal do Android.
    private void setSharpBitmap(ImageView image, Bitmap bitmap) {
        image.setImageBitmap(bitmap);
        if (image.getDrawable()
                instanceof android.graphics.drawable.BitmapDrawable) {
            android.graphics.drawable.BitmapDrawable drawable =
                    (android.graphics.drawable.BitmapDrawable)
                            image.getDrawable();
            drawable.setFilterBitmap(true);
            drawable.setAntiAlias(true);
        }
    }

    // 0.47.22: some a miniatura só quando o vídeo já está tocando.
    private void hideFeedThumb() {
        final ImageView thumb = currentFeedThumb;
        if (thumb != null) {
            thumb.animate().alpha(0f).setDuration(180)
                    .withEndAction(() -> thumb.setVisibility(View.GONE))
                    .start();
        }
    }

    // 0.47.22: vídeo que não toca em poucos segundos pula sozinho
    // para o próximo, sem travar na tela preta e sem aviso chato.
    private void skipBrokenFeedVideo() {
        if (!"home".equals(section) || userPausedVideo) return;
        consecutiveBrokenSkips++;
        if (consecutiveBrokenSkips >= 5) {
            consecutiveBrokenSkips = 0;
            Toast.makeText(this,
                    "A internet está lenta. Deslize para tentar outro vídeo.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (advanceFeed(1)) return;
        loadNextFeedPage();
        if (advanceFeed(1)) return;
        // Último recurso: remonta sem quebrados/vistos recentes.
        // Se nem assim houver vídeo, renderFeed mostra aviso com
        // botão — nunca tela preta parada.
        consecutiveBrokenSkips = 0;
        renderFeed();
    }

    // Retoma o player vivo ao voltar para os vídeos.
    private void resumeCurrentPlayback() {
        try {
            if (currentYoutubeWebView != null) {
                currentYoutubeWebView.onResume();
                currentYoutubeWebView.evaluateJavascript(
                        "var v=document.querySelector('video');"
                        + "if(v){v.muted=false;var p=v.play();"
                        + "if(p&&p.catch)p.catch(function(){});}",
                        null);
                youtubeWatchStartedAt = System.currentTimeMillis();
                if (currentYoutubePlaying) {
                    watchYoutubeEnded(currentYoutubeWebView);
                } else {
                    watchYoutubePlayer(currentYoutubeWebView);
                }
            } else if (currentExoPlayer != null) {
                currentExoPlayer.setPlayWhenReady(true);
            } else if (multiEngineRouter.isActive()) {
                multiEngineRouter.resume();
            } else if (currentVideoView != null
                    && !currentVideoView.isPlaying()) {
                currentVideoView.start();
            }
        } catch (Exception ignored) { }
    }

    // ---- 0.47.51: Media3/ExoPlayer híbrido (só arquivo direto) ----
    // O YouTube incorporado continua na WebView: ele não entrega
    // arquivo direto ao ExoPlayer e nada aqui tenta extrair stream
    // nem baixar/re-hospedar vídeo protegido. Vídeo local do
    // aparelho também continua no VideoView de sempre. Este caminho
    // só recebe MP4/M4V https (livre ou do usuário com URL direta),
    // com decodificação por hardware do aparelho (MediaCodec, o
    // padrão do ExoPlayer), buffer curto para vídeo curto e
    // pré-carga pausada/muda do próximo direto, quando houver.

    // MP4/M4V direto, HLS (.m3u8) e MPEG-DASH (.mpd): o tipo
    // vai explícito para o ExoPlayer escolher o módulo certo
    // mesmo quando a URL tem parâmetros depois da extensão.
    private MediaItem directMediaItem(String uri) {
        String clean = uri == null ? ""
                : uri.toLowerCase(Locale.ROOT);
        int q = clean.indexOf('?');
        if (q >= 0) clean = clean.substring(0, q);
        int hash = clean.indexOf('#');
        if (hash >= 0) clean = clean.substring(0, hash);
        MediaItem.Builder builder = new MediaItem.Builder()
                .setUri(uri);
        if (clean.endsWith(".m3u8")) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8);
        } else if (clean.endsWith(".mpd")) {
            builder.setMimeType(MimeTypes.APPLICATION_MPD);
        }
        return builder.build();
    }

    // SimpleCache único do aparelho (Marco): vídeo já baixado
    // volta do cache sem baixar de novo; teto de 512 MB com
    // descarte do menos usado. CacheDataSource ignora erro de
    // cache e segue direto da rede, para nunca travar por isso.
    // ANR (Marco): abrir o cache/banco NUNCA na thread principal
    // ("não está respondendo"). Nasce em segundo plano; enquanto
    // não está pronto, o vídeo toca direto da rede, sem esperar.
    private static volatile SimpleCache mediaCache;
    private static volatile boolean mediaCacheStarting;

    private SimpleCache mediaCache() {
        SimpleCache ready = mediaCache;
        if (ready != null) return ready;
        if (!mediaCacheStarting) {
            mediaCacheStarting = true;
            final android.content.Context app =
                    getApplicationContext();
            new Thread(() -> {
                try {
                    java.io.File dir = new java.io.File(
                            app.getCacheDir(), "media-cache");
                    mediaCache = new SimpleCache(dir,
                            new LeastRecentlyUsedCacheEvictor(
                                    512L * 1024L * 1024L),
                            new StandaloneDatabaseProvider(app));
                } catch (Throwable ignored) {
                    mediaCacheStarting = false;
                }
            }, "vialaxia-cache-init").start();
        }
        return null;
    }

    // Rede do vídeo direto (0.47.80): timeout curto para não
    // ficar pendurado em servidor morto (o socorro entra logo),
    // redirecionamento http<->https permitido e identificação
    // própria. Vale para o player e para o aquecimento do cache.
    private DefaultHttpDataSource.Factory directHttpFactory() {
        return new DefaultHttpDataSource.Factory()
                .setConnectTimeoutMs(8000)
                .setReadTimeoutMs(8000)
                .setAllowCrossProtocolRedirects(true)
                .setUserAgent("ViaLaxia/0.47.80 (Android)");
    }

    private ExoPlayer buildDirectExoPlayer() {
        // Buffer pensado para clipe curto: começa com pouco (não
        // espera baixar tudo) e guarda alguns segundos à frente
        // para a internet fraca não picotar a cada instante. Em
        // rede lenta, teto menor para não gastar dados à toa de
        // quem desliza rápido.
        boolean slow = isSlowNetwork();
        // 0.47.80: começa a tocar com menos buffer (700 ms) e
        // guarda mais à frente (60 s) para não picotar; depois
        // de uma travada, retoma com 1,2 s. Rede lenta mantém
        // teto menor para não gastar dados de quem desliza.
        // ANR/memoria (Marco): DefaultLoadControl com teto de
        // tempo E de bytes. Clipe curto nao precisa guardar
        // 60 s em cada player; comecar rapido e guardar o
        // bastante para nao picotar, sem encher a memoria.
        DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                        slow ? 10000 : 15000,
                        slow ? 25000 : 30000,
                        slow ? 800 : 700,
                        slow ? 1500 : 1200)
                .setTargetBufferBytes(
                        slow ? 4 * 1024 * 1024
                                : 12 * 1024 * 1024)
                .setPrioritizeTimeOverSizeThresholds(false)
                .build();
        DefaultTrackSelector trackSelector =
                new DefaultTrackSelector(this,
                new AdaptiveTrackSelection.Factory());
        // Nitidez do desenvolvedor: + pede imagem maior/melhor
        // nos próximos players; - alivia. Rede lenta continua
        // mandando no teto para não gastar dados nem travar.
        int sharpness = developerSharpnessPercent();
        int maxWidth = slow ? 854 : (sharpness > 0 ? 2560
                : sharpness < 0 ? 1280 : 1920);
        int maxHeight = slow ? 480 : (sharpness > 0 ? 1440
                : sharpness < 0 ? 720 : 1080);
        int maxBitrate = slow ? 900_000 : (sharpness > 0 ? 8_000_000
                : sharpness < 0 ? 2_500_000 : 5_000_000);
        trackSelector.setParameters(trackSelector.buildUponParameters()
                .setMaxVideoSize(maxWidth, maxHeight)
                .setMaxVideoBitrate(maxBitrate)
                .setAllowVideoMixedMimeTypeAdaptiveness(true));
        // Motor por baixo (Marco): ExoPlayer/Media3 usando o
        // codec por hardware do chip de cada celular do Brasil
        // (Snapdragon, Exynos, MediaTek, Unisoc, Tensor), com
        // troca automática para outro decodificador do aparelho
        // se o primeiro falhar. Se mesmo assim travar/der erro,
        // a cadeia de socorro desliga o Media3 e liga o
        // MediaPlayer/VideoView (tryVideoRescue), um de cada vez.
        DefaultRenderersFactory renderers =
                new DefaultRenderersFactory(this)
                        .setEnableDecoderFallback(true)
                        .setExtensionRendererMode(
                                DefaultRenderersFactory
                                        .EXTENSION_RENDERER_MODE_ON);
        ExoPlayer.Builder builder =
                new ExoPlayer.Builder(this, renderers);
        SimpleCache cache = mediaCache();
        if (cache != null) {
            CacheDataSource.Factory cacheFactory =
                    new CacheDataSource.Factory()
                            .setCache(cache)
                            .setUpstreamDataSourceFactory(
                                    directHttpFactory())
                            .setFlags(CacheDataSource
                                    .FLAG_IGNORE_CACHE_ON_ERROR);
            builder.setMediaSourceFactory(
                    new DefaultMediaSourceFactory(this)
                            .setDataSourceFactory(cacheFactory));
        } else {
            // Cache ainda abrindo em segundo plano: mesmo assim
            // usa a rede com timeout/redirect do vídeo direto.
            builder.setMediaSourceFactory(
                    new DefaultMediaSourceFactory(this)
                            .setDataSourceFactory(
                                    directHttpFactory()));
        }
        ExoPlayer player = builder
                .setLoadControl(loadControl)
                .setTrackSelector(trackSelector)
                .build();
        try {
            player.setPlaybackSpeed(
                    developerSpeedPercent() / 100f);
        } catch (Throwable ignored) {
        }
        return player;
    }

    private void releaseCurrentExo() {
        if (currentExoPlayer != null) {
            try {
                currentExoPlayer.setPlayWhenReady(false);
                currentExoPlayer.clearVideoSurfaceView(
                        currentExoSurface);
                currentExoPlayer.release();
            } catch (Throwable ignored) {
            }
            currentExoPlayer = null;
        }
        currentExoSurface = null;
        currentExoUri = "";
        currentExoRendered = false;
    }

    private void releasePreloadExo() {
        if (preloadExoPlayer != null) {
            try {
                preloadExoPlayer.setPlayWhenReady(false);
                preloadExoPlayer.release();
            } catch (Throwable ignored) {
            }
            preloadExoPlayer = null;
        }
        preloadExoUri = "";
    }

    // Pré-carrega o próximo arquivo direto (pausado e mudo) só
    // depois que o atual já está tocando, para não roubar rede de
    // quem está na tela. Qualquer falha aqui é silenciosa: o
    // próximo simplesmente carrega na hora, como hoje.
    private void preloadNextDirectVideo() {
        // Janela de 3 (Marco): próximo pronto no player e os
        // dois seguintes aquecendo no cache, um download por
        // vez. O aquecimento roda mesmo se o próximo for
        // YouTube ou já estiver pré-carregado.
        warmNextVideosCache();
        try {
            if (preloadExoPlayer != null
                    || isSlowNetwork()
                    || isWeakDeviceForPreload()
                    || !"home".equals(section)
                    // ANR (Marco): um player de cada vez. Com
                    // YouTube/socorrista na tela, o proximo
                    // direto so aquece no cache, sem nascer um
                    // segundo decodificador atras dele.
                    || currentYoutubeWebView != null
                    || multiEngineRouter.isActive()) {
                return;
            }
            int nextIndex = feedIndex + 1;
            if (nextIndex < 0 || nextIndex >= feedItems.size()) return;
            VideoStore.VideoItem next = feedItems.get(nextIndex);
            if (!isExoDirectVideo(next.uri)
                    || isBrokenFeedVideo(next)
                    || shouldHideCached(next)) {
                return;
            }
            ExoPlayer player = buildDirectExoPlayer();
            // Pré-carga que falhou não é adotada depois: solta
            // na hora e o próximo carrega limpo ao deslizar.
            player.addListener(new Player.Listener() {
                @Override
                public void onPlayerError(
                        PlaybackException error) {
                    if (preloadExoPlayer == player) {
                        releasePreloadExo();
                    }
                }
            });
            player.setVolume(0f);
            player.setRepeatMode(Player.REPEAT_MODE_OFF);
            player.setMediaItem(directMediaItem(next.uri));
            player.setPlayWhenReady(false);
            player.prepare();
            preloadExoPlayer = player;
            preloadExoUri = next.uri;
            warmNextVideosCache();
        } catch (Throwable ignored) {
            releasePreloadExo();
        }
    }

    // Cache da fileira (Marco, 0.47.79): durante a contagem
    // 1-250, só a janela da frente (2 seguintes completos, um
    // por vez) — não baixa a fila inteira durante a contagem.
    // Depois que a tela de vídeos é liberada, uma fila de até
    // 400 vídeos diretos da fileira do usuário,
    // sem repetir id/URL, baixa por inteiro em segundo plano,
    // um por vez, começando pelos mais próximos e avançando.
    // A fila longa só anda em Wi-Fi/Ethernet sem medição e
    // rede boa, e nunca em aparelho fraco. Nunca bloqueia a
    // entrada nem a thread principal: a varredura é limitada
    // e o download roda em thread própria.
    //
    // Limites reais: teto de segurança de 30 MB por vídeo
    // (arquivo maior guarda os primeiros 30 MB e o restante
    // segue da rede) e cache total de 512 MB com descarte do
    // menos usado — 400 vídeos só ficam todos guardados se
    // couberem nesses 512 MB (média de até ~1,28 MB por
    // vídeo); senão os mais antigos saem e a
    // fila continua rolando à frente do usuário. YouTube
    // incorporado não pode ser baixado e HLS/DASH não baixa
    // por inteiro com CacheWriter, então não entram na fila.
    private static final int CACHE_QUEUE_TARGET = 400;
    private static final int CACHE_QUEUE_SCAN_AHEAD = 1200;
    private static final long CACHE_QUEUE_MAX_BYTES_PER_VIDEO =
            30L * 1024L * 1024L;
    private static final long CACHE_WARM_RETRY_MS =
            10L * 60L * 1000L;

    private final java.util.Set<String> cacheWarmedUris =
            java.util.Collections.synchronizedSet(
                    new java.util.LinkedHashSet<>());
    private final java.util.Map<String, Long> cacheWarmFailedAt =
            java.util.Collections.synchronizedMap(
                    new java.util.HashMap<>());

    private volatile boolean cacheWarmRunning;
    private volatile boolean cacheScanRunning;
    private static final java.util.concurrent.ExecutorService
            CACHE_SCAN_EXECUTOR =
            java.util.concurrent.Executors
                    .newSingleThreadExecutor(runnable -> {
                        Thread thread = new Thread(runnable,
                                "vialaxia-cache-scan");
                        thread.setDaemon(true);
                        return thread;
                    });
    private long cacheQueueLastExpandAt = 0L;
    private int cacheQueueExhaustedFeedSize = -1;

    private boolean isCompleteCacheCandidate(
            VideoStore.VideoItem item) {
        if (item == null || !isDirectHttpVideo(item.uri)
                || isBrokenFeedVideo(item)
                || shouldHideCached(item)) {
            return false;
        }
        String clean = item.uri.toLowerCase(Locale.ROOT);
        int q = clean.indexOf('?');
        if (q >= 0) clean = clean.substring(0, q);
        int hash = clean.indexOf('#');
        if (hash >= 0) clean = clean.substring(0, hash);
        // Só arquivo progressivo baixa por inteiro aqui.
        return clean.endsWith(".mp4") || clean.endsWith(".m4v");
    }

    private boolean cacheWarmRecentlyFailed(String uri) {
        Long failedAt = cacheWarmFailedAt.get(uri);
        return failedAt != null
                && System.currentTimeMillis() - failedAt
                        < CACHE_WARM_RETRY_MS;
    }

    private void warmNextVideosCache() {
        if (cacheWarmRunning || mediaCache() == null
                || isWeakDeviceForPreload()) return;
        // Memória da sessão sob controle: o conjunto só evita
        // baixar de novo o que já foi aquecido nesta abertura.
        synchronized (cacheWarmedUris) {
            while (cacheWarmedUris.size() > 1200) {
                cacheWarmedUris.remove(
                        cacheWarmedUris.iterator().next());
            }
        }

        // 1) Janela da frente primeiro: so os proximos DOIS
        // (deslocamentos 2 e 3; o +1 ja esta no player de
        // pre-carga ou no cache), mesmo durante a contagem
        // 1-250 e em rede movel boa. Um download por vez,
        // encadeando: enquanto um toca, os dois seguintes
        // completam por tras. Nada de baixar a fileira
        // inteira competindo com o video da tela (ANR).
        if (!isSlowNetwork()) {
            for (int offset = 2; offset <= 3; offset++) {
                int index = feedIndex + offset;
                if (index < 0 || index >= feedItems.size()) {
                    continue;
                }
                VideoStore.VideoItem item = feedItems.get(index);
                if (isCompleteCacheCandidate(item)
                        && !cacheWarmedUris.contains(item.uri)
                        && !cacheWarmRecentlyFailed(item.uri)) {
                    startCacheWarm(item.uri, false);
                    return;
                }
            }
        }

        // 2) Fila longa de ate 400: so depois da contagem, so
        // na tela principal, so em Wi-Fi/rede boa sem medicao
        // e so com o video da tela ja tocando (nunca competindo
        // com quem ainda esta carregando). A varredura de ate
        // 1.200 itens roda em segundo plano (ANR): a thread
        // principal so recebe o candidato pronto.
        if (!entryLoadingDone || !"home".equals(section)
                || profileFeedMode || showingSearchResults
                || !isGoodUnmeteredNetworkForCacheQueue()
                || cacheScanRunning) {
            return;
        }
        boolean screenPlaying =
                (currentExoPlayer != null && currentExoRendered)
                || currentYoutubePlaying
                || multiEngineRouter.isPlaying()
                || (currentVideoView != null
                        && currentVideoView.isPlaying());
        if (!screenPlaying) return;
        cacheScanRunning = true;
        final java.util.List<VideoStore.VideoItem> snapshot =
                new ArrayList<>(feedItems);
        final int snapshotIndex = feedIndex;
        CACHE_SCAN_EXECUTOR.execute(() -> {
            java.util.Set<String> seenIds = new java.util.HashSet<>();
            java.util.Set<String> seenUris = new java.util.HashSet<>();
            int eligibleAhead = 0;
            String candidateUri = null;
            int scanEnd = Math.min(snapshot.size(),
                    snapshotIndex + 1 + CACHE_QUEUE_SCAN_AHEAD);
            for (int index = snapshotIndex + 1; index < scanEnd
                    && eligibleAhead < CACHE_QUEUE_TARGET; index++) {
                VideoStore.VideoItem item = snapshot.get(index);
                if (!isCompleteCacheCandidate(item)) continue;
                String id = item.id == null ? "" : item.id;
                if ((!id.isEmpty() && !seenIds.add(id))
                        || !seenUris.add(item.uri)) {
                    continue;
                }
                eligibleAhead++;
                if (candidateUri == null
                        && !cacheWarmedUris.contains(item.uri)
                        && !cacheWarmRecentlyFailed(item.uri)) {
                    candidateUri = item.uri;
                }
            }
            final int eligible = eligibleAhead;
            final String candidate = candidateUri;
            final int snapshotSize = snapshot.size();
            handler.post(() -> {
                cacheScanRunning = false;
                if (cacheWarmRunning
                        || !"home".equals(section)
                        || !entryLoadingDone) {
                    return;
                }
                // Fileira ainda curta: traz uma pagina por vez
                // (com freio de 2 s), sem montar 400 itens de
                // uma vez na thread principal.
                if (eligible < CACHE_QUEUE_TARGET
                        && snapshotSize - snapshotIndex
                                <= CACHE_QUEUE_SCAN_AHEAD) {
                    long now = System.currentTimeMillis();
                    boolean exhaustedHere = feedCatalogLoaded
                            && cacheQueueExhaustedFeedSize
                                    == feedItems.size();
                    if (!exhaustedHere
                            && now - cacheQueueLastExpandAt
                                    >= 2000L) {
                        cacheQueueLastExpandAt = now;
                        int before = feedItems.size();
                        int added = 0;
                        try {
                            added = loadNextFeedPage();
                        } catch (Throwable ignored) {
                        }
                        if (added <= 0
                                || feedItems.size() == before) {
                            if (feedCatalogLoaded) {
                                cacheQueueExhaustedFeedSize =
                                        before;
                            }
                        } else if (candidate == null) {
                            handler.postDelayed(
                                    this::warmNextVideosCache,
                                    500L);
                        }
                    }
                }
                if (candidate != null
                        && isGoodUnmeteredNetworkForCacheQueue()) {
                    startCacheWarm(candidate, true);
                }
            });
        });
    }

    private void startCacheWarm(String uri, boolean bulkQueue) {
        if (uri == null || cacheWarmRunning
                || !cacheWarmedUris.add(uri)) {
            return;
        }
        cacheWarmRunning = true;
        new Thread(() -> {
            final boolean[] networkCancelled = {false};
            try {
                CacheDataSource.Factory factory =
                        new CacheDataSource.Factory()
                                .setCache(mediaCache())
                                .setUpstreamDataSourceFactory(
                                        directHttpFactory())
                                .setFlags(CacheDataSource
                                        .FLAG_IGNORE_CACHE_ON_ERROR);
                DataSpec spec = new DataSpec.Builder()
                        .setUri(uri)
                        .setLength(
                                CACHE_QUEUE_MAX_BYTES_PER_VIDEO)
                        .build();
                final CacheWriter[] writerRef = new CacheWriter[1];
                final long[] lastNetworkCheck = {0L};
                CacheWriter writer = new CacheWriter(
                        factory.createDataSource(), spec, null,
                        (requestLength, bytesCached,
                                newBytesCached) -> {
                            // Se a fila longa cair para dados
                            // móveis/rede fraca no meio, cancela
                            // este download; o pedaço já guardado
                            // fica no cache e continua depois.
                            if (!bulkQueue
                                    || networkCancelled[0]) {
                                return;
                            }
                            long now =
                                    System.currentTimeMillis();
                            if (now - lastNetworkCheck[0]
                                    < 2000L) {
                                return;
                            }
                            lastNetworkCheck[0] = now;
                            if (!isGoodUnmeteredNetworkForCacheQueue()
                                    && writerRef[0] != null) {
                                networkCancelled[0] = true;
                                writerRef[0].cancel();
                            }
                        });
                writerRef[0] = writer;
                writer.cache();
                if (!networkCancelled[0]) {
                    cacheWarmFailedAt.remove(uri);
                }
            } catch (Throwable ignored) {
                cacheWarmedUris.remove(uri);
                if (!networkCancelled[0]) {
                    // Falha de rede/servidor: espera 10 min
                    // antes de tentar o mesmo vídeo de novo,
                    // para a fila não martelar endereço quebrado.
                    cacheWarmFailedAt.put(uri,
                            System.currentTimeMillis());
                }
            } finally {
                if (networkCancelled[0]) {
                    cacheWarmedUris.remove(uri);
                }
                cacheWarmRunning = false;
                // Encadeia: terminou um, aquece o seguinte da
                // janela/fila (sempre um por vez).
                handler.postDelayed(
                        this::warmNextVideosCache, 300L);
            }
        }, "vialaxia-cache-warm").start();
    }


    // ---- 0.47.80: Multi Engine Player Fallback Router ----
    // Media3 travou, deu erro ou nao carregou: DESLIGA o
    // Media3 (release, um de cada vez, nunca dois motores
    // juntos) e entrega o mesmo video ao gerente, que liga
    // libVLC (reserva 1), depois libmpv (reserva 2, se um dia
    // for empacotado) e por ultimo o MediaPlayer do aparelho,
    // retomando perto do mesmo ponto. Se todos falharem, ai
    // sim marca quebrado e pula. Devolve false quando nao ha
    // socorro possivel (ja tentou neste video, fora da tela
    // principal ou usuario pausou) - quem chamou pula.
    private boolean tryVideoRescue(FrameLayout page,
            VideoStore.VideoItem video) {
        try {
            if (page == null || video == null
                    || video.uri == null || video.uri.isEmpty()
                    || !"home".equals(section)
                    || userPausedVideo
                    || currentFeedPage != page
                    || multiEngineRouter.isActive()) {
                return false;
            }
            if (!video.uri.equals(rescueUri)) {
                rescueUri = video.uri;
                rescueStage = 0;
            }
            if (rescueStage >= 1) return false;
            rescueStage = 1;

            long resumeMs = 0L;
            if (currentExoPlayer != null && currentExoRendered) {
                resumeMs = Math.max(0L,
                        currentExoPlayer.getCurrentPosition());
            }
            // Desliga o Media3 antes de ligar o socorrista.
            SurfaceView oldSurface = currentExoSurface;
            releaseCurrentExo();
            if (oldSurface != null
                    && oldSurface.getParent() instanceof ViewGroup) {
                ((ViewGroup) oldSurface.getParent())
                        .removeView(oldSurface);
            }
            if (currentVideoView != null) {
                try {
                    currentVideoView.stopPlayback();
                } catch (Throwable ignored) {
                }
                currentVideoView = null;
            }
            if (currentFeedThumb != null
                    && currentFeedThumb.getParent() == page) {
                currentFeedThumb.setVisibility(View.VISIBLE);
                currentFeedThumb.setAlpha(1f);
                page.bringChildToFront(currentFeedThumb);
            }
            // Video ja completo no cache do Media3 toca do
            // arquivo guardado: o socorrista nao baixa de novo.
            String playbackUri = cachedFileUriIfComplete(video.uri);
            boolean started = multiEngineRouter.start(page,
                    playbackUri, resumeMs,
                    developerSpeedPercent() / 100f,
                    isSlowNetwork(),
                    new MultiEnginePlayerRouter.Listener() {
                        @Override
                        public void onPlaying(
                                MultiEnginePlayerRouter.Engine engine) {
                            if (currentFeedPage != page
                                    || !"home".equals(section)) {
                                return;
                            }
                            consecutiveBrokenSkips = 0;
                            stopEntryVibration();
                            hideFeedThumb();
                            preloadNextDirectVideo();
                            preloadNextYoutubeVideos(true);
                            prefetchQueueThumbnails();
                        }

                        @Override
                        public void onEnded(
                                MultiEnginePlayerRouter.Engine engine) {
                            if (currentFeedPage == page
                                    && "home".equals(section)
                                    && !userPausedVideo
                                    && !advanceFeed(1)) {
                                renderFeedItem(video);
                            }
                        }

                        @Override
                        public void onAllFailed(String reason) {
                            if (currentFeedPage != page
                                    || !"home".equals(section)) {
                                return;
                            }
                            // Todos os socorristas falharam:
                            // agora sim e video quebrado (se
                            // for arquivo direto) e pula.
                            if (isDirectHttpVideo(video.uri)) {
                                markDirectBroken(video.uri);
                            }
                            handler.post(MainActivity.this
                                    ::skipBrokenFeedVideo);
                        }
                    });
            if (started && currentFeedThumb != null
                    && currentFeedThumb.getParent() == page) {
                page.bringChildToFront(currentFeedThumb);
            }
            return started;
        } catch (Throwable failed) {
            return false;
        }
    }

    // Se o video direto ja esta inteiro no SimpleCache,
    // devolve o arquivo guardado para o socorrista tocar sem
    // baixar de novo; senao devolve a URL original. Qualquer
    // duvida (cache abrindo, pedaco faltando, HLS/DASH) fica
    // na URL, que e o caminho seguro.
    private String cachedFileUriIfComplete(String uri) {
        try {
            SimpleCache cache = mediaCache();
            if (cache == null || uri == null
                    || !isDirectHttpVideo(uri)) {
                return uri;
            }
            long contentLength = cache.getContentLength(uri);
            if (contentLength <= 0L) return uri;
            for (CacheSpan span : cache.getCachedSpans(uri)) {
                if (span != null && span.isCached
                        && span.position == 0L
                        && span.length >= contentLength
                        && span.file != null
                        && span.file.isFile()
                        && span.file.length() >= contentLength) {
                    return Uri.fromFile(span.file).toString();
                }
            }
        } catch (Throwable ignored) {
        }
        return uri;
    }

    // Devolve false se não conseguiu nem criar o player: quem
    // chamou cai no VideoView atual, sem tela preta.
    private boolean addDirectExoPlayerView(FrameLayout page,
            VideoStore.VideoItem video) {
        ImageView thumb = null;
        SurfaceView surface = null;
        try {
            thumb = addThumbnailBehind(page, video, "");
            currentFeedThumb = thumb;
            surface = new SurfaceView(this);
            currentExoSurface = surface;

            ExoPlayer player;
            boolean adopted = preloadExoPlayer != null
                    && video.uri.equals(preloadExoUri)
                    && preloadExoPlayer.getPlayerError() == null;
            if (adopted) {
                // Já vinha pré-carregado: só liga a tela e o som.
                player = preloadExoPlayer;
                preloadExoPlayer = null;
                preloadExoUri = "";
            } else {
                releasePreloadExo();
                player = buildDirectExoPlayer();
                player.setMediaItem(directMediaItem(video.uri));
            }
            currentExoPlayer = player;
            currentExoUri = video.uri;
            currentExoRendered = false;
            rescueUri = video.uri;
            rescueStage = 0;
            player.setVolume(1f);
            player.setRepeatMode(Player.REPEAT_MODE_OFF);
            player.setVideoScalingMode(
                    C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
            final ExoPlayer watched = player;
            final SurfaceView watchedSurface = surface;
            player.addListener(new Player.Listener() {
                @Override
                public void onRenderedFirstFrame() {
                    if (currentExoPlayer != watched) return;
                    currentExoRendered = true;
                    consecutiveBrokenSkips = 0;
                    stopEntryVibration();
                    // Miniatura por cima até tocar de verdade.
                    hideFeedThumb();
                    preloadNextDirectVideo();
                    preloadNextYoutubeVideos(true);
                    prefetchQueueThumbnails();
                }

                @Override
                public void onVideoSizeChanged(VideoSize size) {
                    if (currentExoPlayer != watched
                            || size.width <= 0 || size.height <= 0) {
                        return;
                    }
                    // Tela cheia com corte no centro, igual ao
                    // vídeo direto de hoje (sem faixa preta enorme).
                    watchedSurface.post(() -> {
                        try {
                            if (currentExoSurface != watchedSurface) {
                                return;
                            }
                            int pageWidth = page.getWidth();
                            int pageHeight = page.getHeight();
                            if (pageWidth <= 0 || pageHeight <= 0) return;
                            float scale = Math.max(
                                    (float) pageWidth / size.width,
                                    (float) pageHeight / size.height);
                            watchedSurface.setLayoutParams(
                                    new FrameLayout.LayoutParams(
                                            Math.round(size.width * scale),
                                            Math.round(size.height * scale),
                                            Gravity.CENTER));
                        } catch (Throwable ignored) {
                        }
                    });
                }

                @Override
                public void onPlaybackStateChanged(int state) {
                    // Travou no meio (buffering longo sem andar):
                    // socorro troca para a reserva no mesmo ponto.
                    if (state == Player.STATE_BUFFERING
                            && currentExoPlayer == watched
                            && "home".equals(section)
                            && !userPausedVideo) {
                        long now = System.currentTimeMillis();
                        if (now - lastBufferWatchAt < 5000L) return;
                        lastBufferWatchAt = now;
                        final long pos =
                                watched.getCurrentPosition();
                        handler.postDelayed(() -> {
                            try {
                                if (currentExoPlayer == watched
                                        && "home".equals(section)
                                        && !userPausedVideo
                                        && watched
                                                .getPlaybackState()
                                                == Player
                                                .STATE_BUFFERING
                                        && watched
                                                .getCurrentPosition()
                                                <= pos + 250) {
                                    if (!tryVideoRescue(
                                            page, video)) {
                                        skipBrokenFeedVideo();
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                        }, isSlowNetwork() ? 18000 : 10000);
                        return;
                    }
                    if (state != Player.STATE_ENDED
                            || currentExoPlayer != watched
                            || !"home".equals(section)
                            || userPausedVideo) {
                        return;
                    }
                    // Terminou, avança sozinho na mesma fila.
                    if (!advanceFeed(1)) {
                        watched.seekTo(0);
                        watched.play();
                    }
                }

                @Override
                public void onPlayerError(PlaybackException error) {
                    if (currentExoPlayer != watched) return;
                    // Socorro primeiro: desliga o Media3 e tenta
                    // a reserva no mesmo vídeo. Só marca quebrado
                    // e pula se o socorro não for possível; se a
                    // reserva falhar, ela marca e pula.
                    if (tryVideoRescue(page, video)) return;
                    // Erro de rede passageiro não condena o vídeo
                    // para sempre; formato/decodificador/arquivo
                    // ruim marca quebrado e ele não volta ao feed.
                    int code = error == null ? 0 : error.errorCode;
                    if (isDirectHttpVideo(video.uri)
                            && code != PlaybackException
                            .ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                            && code != PlaybackException
                            .ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT) {
                        markDirectBroken(video.uri);
                    }
                    userPausedVideo = false;
                    handler.post(
                            MainActivity.this::skipBrokenFeedVideo);
                }
            });
            page.addView(surface, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            // Miniatura visível por cima até o primeiro frame;
            // informações e botões laterais entram depois dela.
            page.bringChildToFront(thumb);
            player.setVideoSurfaceView(surface);
            if (!adopted) player.prepare();
            player.setPlayWhenReady(!userPausedVideo
                    && "home".equals(section));
            // Vigia: não carregou/não começou no prazo, o
            // socorro desliga o Media3 e tenta a reserva; só
            // pula se não houver socorro (sem marcar quebrado:
            // pode ser só rede fraca).
            handler.postDelayed(() -> {
                try {
                    if (currentExoPlayer == watched
                            && "home".equals(section)
                            && !userPausedVideo
                            && !currentExoRendered
                            && watched.getCurrentPosition() <= 0
                            && !watched.isPlaying()) {
                        if (!tryVideoRescue(page, video)) {
                            skipBrokenFeedVideo();
                        }
                    }
                } catch (Throwable ignored) {
                }
            }, isSlowNetwork() ? 20000 : 12000);
            return true;
        } catch (Throwable failed) {
            // Criar o ExoPlayer falhou: limpa e devolve false para
            // o caminho atual (VideoView) tocar como sempre.
            releaseCurrentExo();
            try {
                if (surface != null
                        && surface.getParent() instanceof ViewGroup) {
                    ((ViewGroup) surface.getParent())
                            .removeView(surface);
                }
                if (thumb != null
                        && thumb.getParent() instanceof ViewGroup) {
                    ((ViewGroup) thumb.getParent()).removeView(thumb);
                }
            } catch (Throwable ignored) {
            }
            return false;
        }
    }

    private void addYoutubeEmbedView(FrameLayout page,
            VideoStore.VideoItem video) {
        String videoId = youtubeEmbedId(video.uri);
        ImageView thumb = addThumbnailBehind(page, video, videoId);
        currentFeedThumb = thumb;
        // Embed direto na WebView, com referer/origem do aplicativo
        // (0.47.13, correção do Erro 153): o player oficial toca
        // dentro do app e o vigia pula vídeo que falhar.
        currentYoutubeId = videoId;
        currentYoutubePlaying = false;
        WebView webView = obtainYoutubeWebView(videoId, true);
        webView.setElevation(0);
        currentYoutubeWebView = webView;
        youtubeLoadingChecks = 0;
        youtubeWatchStartedAt = System.currentTimeMillis();
        watchYoutubePlayer(webView);
        page.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // Miniatura por cima do player preto até tocar de verdade;
        // informações e botões laterais entram depois, por cima dela.
        page.bringChildToFront(thumb);
        // Pré-carga dos próximos: o vigia chama quando este
        // vídeo já estiver tocando (0.47.27).
    }

    // 0.47.25: depois de instalar uma atualização pela setinha, na
    // primeira abertura o aplicativo reinicia sozinho uma única vez
    // (sai e entra de novo já na versão nova, tela principal limpa).
    // A versão guardada evita qualquer loop de reinício.
    private boolean restartAfterUpdateIfNeeded() {
        try {
            if (getIntent() != null && getIntent().getBooleanExtra(
                    "restarted_after_update", false)) {
                return false;
            }
            int current = currentVersionCode();
            if (current <= 0) return false;
            android.content.SharedPreferences prefs =
                    VideoStore.prefs(this);
            int lastSeen = prefs.getInt("last_seen_version_code", 0);
            prefs.edit().putInt("last_seen_version_code", current)
                    .apply();
            if (lastSeen > 0 && lastSeen < current) {
                android.content.Intent intent =
                        new android.content.Intent(this, MainActivity.class);
                intent.putExtra("restarted_after_update", true);
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                        | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
                return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    // 0.47.40: entrada sem gatinho dançando e sem vibração —
    // enquanto o primeiro vídeo não surge, aparece a frase das
    // diretrizes em letras um pouquinho maiores, SEM piscar.
    // Some assim que o primeiro vídeo toca (trava de 10 s).
    private FrameLayout entryKittenOverlay;
    private boolean entryKittenDone;

    private void startEntryVibration() {
        try {
            if (entryKittenOverlay != null) return;
            FrameLayout overlay = new FrameLayout(this);
            overlay.setBackgroundColor(Color.rgb(0, 97, 131));
            overlay.setClickable(false);
            overlay.setFocusable(false);
            TextView phrase = text(
                    "Respeite as diretrizes.\n\n"
                            + "E evite o banimento permanente "
                            + "da sua conta.",
                    "#FFFFFF", 30, true);
            phrase.setGravity(Gravity.CENTER);
            phrase.setLineSpacing(dp(6), 1.15f);
            phrase.setShadowLayer(8, 0, 2, Color.BLACK);
            FrameLayout.LayoutParams phraseParams =
                    new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.CENTER);
            phraseParams.leftMargin = dp(36);
            phraseParams.rightMargin = dp(36);
            overlay.addView(phrase, phraseParams);
            ViewGroup root = (ViewGroup) getWindow().getDecorView();
            root.addView(overlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            entryKittenOverlay = overlay;
            // Segurança: a frase nunca fica para sempre.
            new android.os.Handler(android.os.Looper.getMainLooper())
                    .postDelayed(this::stopEntryVibration, 10000);
        } catch (Exception ignored) { }
    }

    private void stopEntryVibration() {
        if (entryKittenDone) return;
        entryKittenDone = true;
        try {
            if (entryKittenOverlay != null
                    && entryKittenOverlay.getParent() instanceof ViewGroup) {
                ((ViewGroup) entryKittenOverlay.getParent())
                        .removeView(entryKittenOverlay);
            }
            entryKittenOverlay = null;
        } catch (Exception ignored) { }
    }

    private void renderFeedItem(VideoStore.VideoItem video) {
        // 0.47.40: a frase de entrada só some quando o
        // vídeo está TOCANDO de verdade (vigia do player ou
        // primeiro frame do vídeo direto), não só ao aparecer a
        // miniatura. Trava de segurança de 10 s continua valendo.
        // 0.47.23: item do servidor sem URL reproduzível nunca
        // é exibido — pula direto para o próximo.
        if (video.remote
                && !RemoteVideos.isPlayableFeedUri(video.uri)) {
            handler.post(this::skipBrokenFeedVideo);
            return;
        }
        // 0.47.31 (moderação): vídeo removido/bloqueado/
        // denunciado nunca é exibido, venha de qualquer lista.
        if (shouldHideCached(video)) {
            handler.post(() -> {
                if (!advanceFeed(1)) loadNextFeedPage();
            });
            return;
        }
        // 0.47.27: já falhou nesta sessão? Nem mostra: pula
        // direto para o próximo tocável, sem tela preta parada.
        // Vale para YouTube e para arquivo direto quebrado.
        if (isBrokenFeedVideo(video)) {
            handler.post(() -> {
                if (!advanceFeed(1)) loadNextFeedPage();
            });
            return;
        }
        VideoStore.addHistory(this, video);
        markFeedVideoSeen(video);
        if (isMainFeedNow()) recordRecentFeedAuthor(video);
        pauseCurrentVideo();
        // Pré-carga direta só sobrevive se for exatamente este
        // vídeo; senão solta o decodificador/rede na hora.
        if (preloadExoPlayer != null
                && !preloadExoUri.equals(video.uri)) {
            releasePreloadExo();
        }
        feedContainer.removeAllViews();

        FrameLayout page = new FrameLayout(this);
        currentFeedPage = page;
        page.setBackgroundColor(Color.BLACK);
        feedContainer.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (isYoutubeEmbed(video.uri)) {
            addYoutubeEmbedView(page, video);
        } else if (video.uri != null && !video.uri.isEmpty()) {
            // 0.47.51 (Media3 híbrido): MP4/M4V direto https toca
            // no ExoPlayer (decodificação do aparelho, buffer e
            // pré-carga do próximo direto). Se criar o player
            // falhar por qualquer motivo, cai no VideoView atual,
            // sem mudar fila, deslize, corações ou botões.
            boolean exoStarted = isExoDirectVideo(video.uri)
                    && addDirectExoPlayerView(page, video);
            if (!exoStarted) {
            // Miniatura atrás também no vídeo direto: troca com
            // clareza, sem tela escura enquanto o próximo carrega.
            ImageView thumb = addThumbnailBehind(page, video, "");
            currentFeedThumb = thumb;
            VideoView videoView = new VideoView(this);
            currentVideoView = videoView;
            page.addView(videoView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            page.bringChildToFront(thumb);
            videoView.setVideoURI(Uri.parse(video.uri));
            // Vigia do vídeo direto: não preparou/tocou em 4 s
            // (formato recusado, arquivo pesado, rede), pula sozinho.
            handler.postDelayed(() -> {
                if (currentVideoView == videoView
                        && "home".equals(section) && !userPausedVideo
                        && videoView.getCurrentPosition() <= 0
                        && !videoView.isPlaying()) {
                    skipBrokenFeedVideo();
                }
            }, isSlowNetwork() ? 20000 : 12000);
            videoView.setOnPreparedListener(mp -> {
                // 0.47.18: sem loop — terminou, avança sozinho.
                mp.setLooping(false);
                try {
                    mp.setPlaybackParams(new PlaybackParams()
                            .setSpeed(developerSpeedPercent() / 100f));
                } catch (Throwable ignored) {
                }
                // Tela cheia de verdade: amplia e corta no centro
                // (center-crop) até encostar na barrinha inferior,
                // sem faixa preta enorme em cima/embaixo.
                try {
                    int videoWidth = mp.getVideoWidth();
                    int videoHeight = mp.getVideoHeight();
                    int pageWidth = page.getWidth();
                    int pageHeight = page.getHeight();
                    if (videoWidth > 0 && videoHeight > 0
                            && pageWidth > 0 && pageHeight > 0) {
                        float scale = Math.max(
                                (float) pageWidth / videoWidth,
                                (float) pageHeight / videoHeight);
                        int width = Math.round(videoWidth * scale);
                        int height = Math.round(videoHeight * scale);
                        FrameLayout.LayoutParams cropParams =
                                new FrameLayout.LayoutParams(width, height,
                                        Gravity.CENTER);
                        videoView.setLayoutParams(cropParams);
                    }
                } catch (Exception ignored) {
                }
                // Só toca na tela atual: se já saiu para um perfil,
                // o vídeo do feed não volta a falar lá dentro.
                if (!userPausedVideo && "home".equals(section)
                        && currentVideoView == videoView) {
                    videoView.start();
                    consecutiveBrokenSkips = 0;
                    handler.postDelayed(() -> {
                        if (currentVideoView == videoView
                                && videoView.isPlaying()) {
                            stopEntryVibration();
                            hideFeedThumb();
                        }
                    }, 350);
                }
            });
            videoView.setOnCompletionListener(mp -> {
                if (currentVideoView == videoView
                        && "home".equals(section) && !userPausedVideo) {
                    if (!advanceFeed(1)) {
                        videoView.seekTo(0);
                        videoView.start();
                    }
                }
            });
            videoView.setOnInfoListener((mp, what, extra) -> {
                if (what == android.media.MediaPlayer
                        .MEDIA_INFO_VIDEO_RENDERING_START
                        && currentVideoView == videoView) {
                    consecutiveBrokenSkips = 0;
                    stopEntryVibration();
                    hideFeedThumb();
                }
                return false;
            });
            videoView.setOnErrorListener((mp, what, extra) -> {
                // Sem aviso e sem tela preta: pula para o próximo.
                if (currentVideoView == videoView) {
                    handler.post(this::skipBrokenFeedVideo);
                }
                return true;
            });
            }
        } else {
            View cover = new View(this);
            int baseColor = video.coverColor == 0 ? 0xFF263238 : video.coverColor;
            GradientDrawable gradientCover = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{baseColor, Color.rgb(8, 8, 14), baseColor});
            cover.setBackground(gradientCover);
            page.addView(cover, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            TextView play = text(video.coverIcon == null || video.coverIcon.isEmpty() ? "▶" : video.coverIcon,
                    "#FFFFFF", 110, true);
            play.setGravity(Gravity.CENTER);
            play.setShadowLayer(10, 0, 3, Color.BLACK);
            FrameLayout.LayoutParams playParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
            playParams.bottomMargin = dp(90);
            page.addView(play, playParams);
            coverAnimator = ObjectAnimator.ofFloat(play, "scaleX", 1f, 1.18f);
            coverAnimator.setDuration(900);
            coverAnimator.setRepeatMode(ValueAnimator.REVERSE);
            coverAnimator.setRepeatCount(ValueAnimator.INFINITE);
            coverAnimator.start();
            coverFloatAnimator = ObjectAnimator.ofFloat(play, "translationY", 0f, -dp(18));
            coverFloatAnimator.setDuration(1200);
            coverFloatAnimator.setRepeatMode(ValueAnimator.REVERSE);
            coverFloatAnimator.setRepeatCount(ValueAnimator.INFINITE);
            coverFloatAnimator.start();
        }

        // Selo próprio do Via Láxia no canto: só vídeo publicado e
        // aprovado na moderação, com direitos autorais respeitados.
        // Não é certificação externa nem entidade inventada.
        boolean verifiedSeal = "approved".equals(video.status)
                && (video.remote || video.own
                        || "vialaxia".equals(video.ownerUsername));
        if (verifiedSeal) {
            TextView seal = text("✓ Via Láxia verificado", "#FFFFFF", 12, true);
            seal.setGravity(Gravity.CENTER);
            seal.setBackgroundResource(R.drawable.bg_seal);
            seal.setPadding(dp(10), dp(5), dp(10), dp(5));
            FrameLayout.LayoutParams sealParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.START);
            sealParams.setMargins(dp(12), dp(12), 0, 0);
            seal.setOnClickListener(v -> Toast.makeText(this,
                    "Vídeo verificado e analisado pela moderação do Via Láxia. "
                            + "Direitos autorais respeitados: publique só conteúdo seu "
                            + "ou com licença. Selo próprio do Via Láxia.",
                    Toast.LENGTH_LONG).show());
            page.addView(seal, sealParams);
        }

        View gradient = new View(this);
        gradient.setBackgroundResource(R.drawable.bg_feed_gradient);
        FrameLayout.LayoutParams gradientParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(280), Gravity.BOTTOM);
        page.addView(gradient, gradientParams);

        LinearLayout info = new LinearLayout(this);
        info.setElevation(dp(4));
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(16), dp(12), dp(92), dp(18));
        FrameLayout.LayoutParams infoParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        page.addView(info, infoParams);

        String ownerLabel = (video.aiContent || video.aiInterference ? "IA " : "")
                + video.ownerName
                + (video.ownerUsername != null && !video.ownerUsername.isEmpty()
                        ? "  @" + video.ownerUsername : "")
                + "  ·  " + timeAgo(video.createdAt);
        TextView owner = text(ownerLabel, "#FFFFFF", 18, true);
        owner.setShadowLayer(6, 0, 1, Color.BLACK);
        owner.setOnClickListener(v -> openOwnerProfile(video));
        info.addView(owner);
        TextView title = text(displayTitle(video), "#FFFFFF", 20, true);
        title.setShadowLayer(6, 0, 1, Color.BLACK);
        title.setPadding(0, dp(6), 0, 0);
        info.addView(title);
        // Feed limpo: sem legenda/textos de modelo, sem texto longo
        // de IA e sem posição/categoria. Se for IA, só "IA" na frente
        // do nome do usuário, acima.

        LinearLayout actions = new LinearLayout(this);
        actions.setElevation(dp(4));
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setGravity(Gravity.CENTER_HORIZONTAL);
        actions.setPadding(dp(4), dp(8), dp(8), dp(12));
        FrameLayout.LayoutParams actionsParams = new FrameLayout.LayoutParams(
                dp(86), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.BOTTOM);
        actionsParams.bottomMargin = dp(12);
        page.addView(actions, actionsParams);

        // 0.47.78 (Marco, foto da nova interface): coluna da
        // direita igual à foto — bolinha com foto e Seguir,
        // coração, balão de comentários, setinha de encaminhar,
        // setinha de baixar/salvar e, no lugar do disco preto,
        // o suporte ao cliente.
        // 0.47.80 (Marco): o quadradinho vermelho de Acesso
        // Privado saiu da tela inicial/coluna do feed; fica só
        // debaixo, no menu do perfil.
        actions.addView(ownerAvatar(video));
        if (!video.own) {
            boolean realOwner = video.remote && video.ownerId != null
                    && !video.ownerId.isEmpty()
                    && !video.ownerId.equals(AccountSync.currentUid());
            boolean following = VideoStore.isFollowing(this, video.ownerName)
                    || (realOwner && VideoStore.isFollowing(this, "uid:" + video.ownerId));
            TextView follow = text(following ? "Seguindo" : "Seguir", "#FFFFFF", 13, true);
            follow.setGravity(Gravity.CENTER);
            follow.setBackgroundResource(following ? R.drawable.bg_following_pill : R.drawable.bg_follow_pill);
            LinearLayout.LayoutParams followParams = new LinearLayout.LayoutParams(dp(76), dp(34));
            followParams.topMargin = dp(6);
            followParams.bottomMargin = dp(10);
            follow.setLayoutParams(followParams);
            follow.setOnClickListener(v -> {
                if (!realOwner) {
                    boolean next = VideoStore.toggleFollowing(this, video.ownerName);
                    Toast.makeText(this, next ? "Você está seguindo " + video.ownerName + "." : "Você deixou de seguir " + video.ownerName + ".", Toast.LENGTH_SHORT).show();
                    follow.setText(next ? "Seguindo" : "Seguir");
                    follow.setBackgroundResource(next
                            ? R.drawable.bg_following_pill
                            : R.drawable.bg_follow_pill);
                    return;
                }
                follow.setEnabled(false);
                follow.setText("...");
                RealFollows.setFollowing(video.ownerId, !following,
                        new RealFollows.Callback() {
                            @Override public void onSuccess(boolean nowFollowing) {
                                setLocalFollowingKeys(video.ownerName,
                                        video.ownerUsername, video.ownerId, nowFollowing);
                                Toast.makeText(MainActivity.this, nowFollowing
                                        ? "Você está seguindo " + video.ownerName + "."
                                        : "Você deixou de seguir " + video.ownerName + ".",
                                        Toast.LENGTH_SHORT).show();
                                follow.setEnabled(true);
                                follow.setText(nowFollowing
                                        ? "Seguindo" : "Seguir");
                                follow.setBackgroundResource(nowFollowing
                                        ? R.drawable.bg_following_pill
                                        : R.drawable.bg_follow_pill);
                            }
                            @Override public void onError(String message) {
                                Toast.makeText(MainActivity.this, message,
                                        Toast.LENGTH_LONG).show();
                                follow.setEnabled(true);
                                follow.setText(following
                                        ? "Seguindo" : "Seguir");
                            }
                        });
            });
            actions.addView(follow);
        } else {
            TextView mine = text("Seu vídeo", "#35A05E", 13, true);
            mine.setGravity(Gravity.CENTER);
            mine.setPadding(0, dp(6), 0, dp(10));
            actions.addView(mine);
        }

        boolean liked = VideoStore.isLiked(this, video.id);
        Integer realLikes = remoteLikeCounts.get(video.id);
        int likeCount = realLikes != null ? realLikes
                : video.baseLikes + (liked ? 1 : 0);
        LinearLayout likeButton = actionButton(liked ? "♥" : "♡", formatCount(likeCount), liked ? "#FF2E4D" : "#FFFFFF", v -> {
            // Curtir e descurtir: tocar no coração curte, tocar de novo
            // descurte. Só solta os coraçõezinhos quando curte.
            boolean next = VideoStore.toggleLike(this, video.id);
            Integer knownLikes = remoteLikeCounts.get(video.id);
            if (knownLikes != null) {
                remoteLikeCounts.put(video.id,
                        Math.max(0, knownLikes + (next ? 1 : -1)));
            }
            // Só o botão muda: reconstruir o item reiniciava o
            // vídeo do começo e despausava quem tinha pausado.
            updateActionButton(v, next ? "♥" : "♡",
                    formatCount(Math.max(0, (knownLikes != null
                            ? remoteLikeCounts.get(video.id)
                            : video.baseLikes + (next ? 1 : 0)))),
                    next ? "#FF2E4D" : "#FFFFFF");
            if (next) burstHearts(currentFeedPage);
            // Vídeo real registrado no servidor: curtida cruza para o dono
            // em até 25 segundos e aparece no painel dele com coração.
            boolean realVideo = video.remote
                    || (video.own && "synced".equals(video.syncState));
            if (realVideo && AccountSync.isSignedIn()) {
                RealLikes.setLiked(video.id, next, new RealLikes.Callback() {
                    @Override public void onSuccess(boolean nowLiked) {
                        RealLikes.count(video.id, new RealLikes.LikesCallback() {
                            @Override public void onResult(List<String> likers, boolean mine) {
                                remoteLikeCounts.put(video.id, likers.size());
                                updateActionButton(v,
                                        VideoStore.isLiked(
                                                MainActivity.this,
                                                video.id) ? "♥" : "♡",
                                        formatCount(likers.size()),
                                        VideoStore.isLiked(
                                                MainActivity.this,
                                                video.id)
                                                ? "#FF2E4D" : "#FFFFFF");
                            }
                            @Override public void onError(String message) {}
                        });
                    }
                    @Override public void onError(String message) {
                        VideoStore.toggleLike(MainActivity.this, video.id);
                        Integer currentLikes = remoteLikeCounts.get(video.id);
                        if (knownLikes != null && currentLikes != null) {
                            remoteLikeCounts.put(video.id, Math.max(0,
                                    currentLikes + (next ? -1 : 1)));
                        }
                        Toast.makeText(MainActivity.this, message,
                                Toast.LENGTH_LONG).show();
                        boolean nowLiked = VideoStore.isLiked(
                                MainActivity.this, video.id);
                        Integer shown = remoteLikeCounts.get(video.id);
                        updateActionButton(v, nowLiked ? "♥" : "♡",
                                formatCount(shown != null ? shown
                                        : video.baseLikes
                                                + (nowLiked ? 1 : 0)),
                                nowLiked ? "#FF2E4D" : "#FFFFFF");
                    }
                });
            }
        });
        // 0.47.16: marca o botão de coração para os coraçõezinhos
        // subirem até o nível dele ao curtir.
        likeButton.setTag("like_button");
        actions.addView(likeButton);

        Integer realComments = remoteCommentCounts.get(video.id);
        int commentCount = realComments != null ? realComments
                : video.baseComments + VideoStore.comments(this, video.id).size();
        actions.addView(commentDotsButton(video, commentCount));
        actions.addView(actionButton("➦", !video.own && video.forbidShare ? "Sem encaminhar" : formatCount(VideoStore.shareCount(this, video)), "#FFFFFF", v -> shareVideo(video)));
        // Setinha para baixo: baixar e salvar no perfil de uma
        // vez (sem botão separado de Salvar na coluna).
        actions.addView(actionButton("⬇", video.own || video.allowDownload || video.allowVideoOnlyDownload ? "Baixar" : "Sem baixar", "#FFFFFF", v -> {
            if (!VideoStore.isSaved(this, video.id)) {
                VideoStore.toggleSaved(this, video.id);
                if (video.remote || (video.own && "synced".equals(video.syncState))) {
                    CloudSync.setSaved(video.id, true);
                }
            }
            downloadVideo(video);
        }));
        // No lugar do disco preto: suporte ao cliente (apoio).
        actions.addView(audioDiscButton(video));

        if (profileFeedMode) {
            TextView backArrow = text("←", "#FFFFFF", 34, true);
            backArrow.setGravity(Gravity.CENTER);
            backArrow.setShadowLayer(8, 0, 2, Color.BLACK);
            FrameLayout.LayoutParams backParams = new FrameLayout.LayoutParams(
                    dp(56), dp(56), Gravity.TOP | Gravity.START);
            backParams.setMargins(dp(6), dp(44), 0, 0);
            backArrow.setLayoutParams(backParams);
            backArrow.setOnClickListener(v -> show(profileFeedReturn));
            page.addView(backArrow);
            // 0.47.14: sem setinhas de anterior/próximo na tela —
            // próximo e anterior é só deslizar o dedo para cima
            // ou para baixo, também no perfil.
        }

        // Pausa sem mostrar botão nenhum: clicou na tela, o vídeo
        // para; clicou de novo, volta. Nada aparece no meio.

        // Marca d'água móvel do criador: o nome do dono/usuário
        // aparece numa quina de baixo, some devagar e aparece na
        // outra quina, sucessivamente, como logo do criador.
        String watermarkName = video.ownerUsername != null
                && !video.ownerUsername.isEmpty()
                ? "@" + video.ownerUsername : video.ownerName;
        if (watermarkName != null && !watermarkName.trim().isEmpty()) {
            TextView watermark = text("◆ " + watermarkName.trim(),
                    "#FFFFFF", 14, true);
            watermark.setShadowLayer(6, 0, 1, Color.BLACK);
            watermark.setPadding(dp(10), dp(5), dp(10), dp(5));
            watermark.setBackgroundColor(Color.argb(70, 0, 0, 0));
            watermark.setAlpha(0f);
            FrameLayout.LayoutParams wmParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.START);
            wmParams.setMargins(dp(14), 0, dp(14), dp(178));
            page.addView(watermark, wmParams);
            boolean[] rightCorner = {false};
            watermarkView = watermark;
            final int gen = ++watermarkGen;
            watermarkCycle = new Runnable() {
                @Override public void run() {
                    if (gen != watermarkGen
                            || page.getParent() == null) return;
                    wmParams.gravity = Gravity.BOTTOM
                            | (rightCorner[0] ? Gravity.END : Gravity.START);
                    // Na quina direita, sobe acima dos botões laterais.
                    wmParams.bottomMargin = rightCorner[0] ? dp(430) : dp(178);
                    watermark.setLayoutParams(wmParams);
                    watermark.animate().alpha(0.85f).setDuration(900)
                            .withEndAction(() -> {
                                if (gen != watermarkGen) return;
                                watermark.animate()
                                    .alpha(0f).setStartDelay(2200)
                                    .setDuration(1200)
                                    .withEndAction(() -> {
                                        if (gen != watermarkGen) return;
                                        rightCorner[0] = !rightCorner[0];
                                        if (watermarkCycle != null) {
                                            handler.postDelayed(
                                                    watermarkCycle, 350);
                                        }
                                    }).start();
                            })
                            .start();
                }
            };
            handler.postDelayed(watermarkCycle, 600);
        }

        GestureDetector detector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            // 0.47.31 (sensibilidade): passou o dedo levemente
            // para cima, a tela já empurra o vídeo e vem o
            // próximo; para baixo volta o anterior. Limiar bem
            // pequeno (18dp) com dominância vertical, para não
            // confundir com toque de pausar nem com movimento
            // de lado. Comentários/grade têm rolagem própria e
            // não passam por este gesto.
            private float scrollAcc;
            private float scrollAccX;
            private boolean scrollDone;

            @Override
            public boolean onDown(MotionEvent e) {
                scrollAcc = 0;
                scrollAccX = 0;
                scrollDone = false;
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2,
                    float distanceX, float distanceY) {
                if (scrollDone) return true;
                scrollAcc += distanceY;
                scrollAccX += distanceX;
                if (Math.abs(scrollAcc) < dp(18)) return true;
                if (Math.abs(scrollAcc)
                        < Math.abs(scrollAccX) * 1.2f) return true;
                scrollDone = true;
                if (scrollAcc > 0) {
                    if (!advanceFeed(1)) {
                        Toast.makeText(MainActivity.this, "Você viu todos os vídeos desta lista. Troque de categoria para ver mais.", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    advanceFeed(-1);
                }
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (scrollDone || e1 == null || e2 == null) return false;
                float dy = e2.getY() - e1.getY();
                float dx = e2.getX() - e1.getX();
                if (Math.abs(dy) < Math.abs(dx) * 1.2f) return false;
                if (Math.abs(dy) < dp(14)
                        && Math.abs(velocityY) < 250) return false;
                if (dy < 0) {
                    if (!advanceFeed(1)) {
                        Toast.makeText(MainActivity.this, "Você viu todos os vídeos desta lista. Troque de categoria para ver mais.", Toast.LENGTH_SHORT).show();
                    }
                    return true;
                }
                if (dy > 0) return advanceFeed(-1);
                return false;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (currentYoutubeWebView != null) {
                    // 0.47.14: tocar no vídeo pausa/toca SEM mostrar
                    // ícone nenhum (sem os dois pauzinhos de pausa e
                    // sem triângulo de próximo/anterior do YouTube).
                    // Próximo/anterior é só deslizar o dedo.
                    userPausedVideo = !userPausedVideo;
                    currentYoutubeWebView.evaluateJavascript(
                            "var v=document.querySelector('video');"
                            + (userPausedVideo
                                    ? "if(v){v.pause();}"
                                    : "if(v){v.muted=false;v.play();}"),
                            null);
                    if (!userPausedVideo) {
                        youtubeWatchStartedAt =
                                System.currentTimeMillis();
                        if (currentYoutubePlaying) {
                            watchYoutubeEnded(currentYoutubeWebView);
                        } else {
                            watchYoutubePlayer(currentYoutubeWebView);
                        }
                    }
                } else if (currentExoPlayer != null) {
                    // Mesmo toque de sempre: pausa/toca, sem ícone.
                    if (currentExoPlayer.isPlaying()) {
                        userPausedVideo = true;
                        currentExoPlayer.pause();
                    } else {
                        userPausedVideo = false;
                        currentExoPlayer.play();
                    }
                } else if (multiEngineRouter.isActive()) {
                    if (multiEngineRouter.isPlaying()) {
                        userPausedVideo = true;
                        multiEngineRouter.pause();
                    } else {
                        userPausedVideo = false;
                        multiEngineRouter.resume();
                    }
                } else if (currentVideoView != null) {
                    // Clicou, pausa e fica pausado até clicar de novo
                    // para despausar. Nada retoma o som sozinho.
                    if (currentVideoView.isPlaying()) {
                        userPausedVideo = true;
                        currentVideoView.pause();
                    } else {
                        userPausedVideo = false;
                        currentVideoView.start();
                    }
                } else if (video.uri == null || video.uri.isEmpty()) {
                    // Sem arquivo tocável: pula para o próximo em
                    // silêncio, sem aviso no feed.
                    if (video.remote) skipBrokenFeedVideo();
                }
                return true;
            }
        });
        page.setOnTouchListener((v, event) -> detector.onTouchEvent(event));
        // O toque também vale direto na superfície do vídeo, para
        // pausar/despausar e passar o dedo sem depender da página.
        if (currentVideoView != null) {
            currentVideoView.setOnTouchListener(
                    (v, event) -> detector.onTouchEvent(event));
        }
        if (currentExoSurface != null) {
            currentExoSurface.setOnTouchListener(
                    (v, event) -> detector.onTouchEvent(event));
        }
        if (currentYoutubeWebView != null) {
            // 0.47.14: o toque no vídeo do YouTube fica com o Via
            // Láxia, não com o player do YouTube — assim não
            // aparecem os ícones de pausa/próximo/anterior dele e
            // o deslize para cima (próximo) e para baixo (anterior)
            // funciona também nos vídeos semeados.
            currentYoutubeWebView.setOnTouchListener((v, event) -> {
                detector.onTouchEvent(event);
                return true;
            });
        }
    }

    // Perfil da casa: foto é a imagem/ícone do aplicativo, nunca só "V".
    private boolean isHouseName(String name) {
        return name != null && ("Via Láxia".equals(name.trim())
                || "vialaxia".equalsIgnoreCase(name.trim())
                || "@vialaxia".equalsIgnoreCase(name.trim()));
    }

    private boolean applyHousePhoto(ImageView photo, String name) {
        if (!isHouseName(name)) return false;
        android.graphics.Bitmap bitmap = CoverImage.bitmap(this);
        if (bitmap == null) return false;
        photo.setImageBitmap(bitmap);
        return true;
    }

    private FrameLayout ownerAvatar(VideoStore.VideoItem video) {
        FrameLayout frame = new FrameLayout(this);
        frame.setLayoutParams(new LinearLayout.LayoutParams(dp(58), dp(58)));
        ImageView photo = new ImageView(this);
        photo.setBackgroundResource(R.drawable.bg_avatar);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setClipToOutline(true);
        photo.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        // Anel branco em volta da bolinha, estilo Kwai: a foto redonda
        // do autor fica bem visível na lateral, com o "Seguir" embaixo.
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Color.TRANSPARENT);
        ring.setStroke(dp(2), Color.WHITE);
        frame.setBackground(ring);
        String photoUri = video.ownerPhotoUri;
        if ((photoUri == null || photoUri.isEmpty()) && video.own) {
            photoUri = VideoStore.prefs(this).getString("profile_photo", "");
        }
        boolean housePhoto = applyHousePhoto(photo, video.ownerName)
                || applyHousePhoto(photo, video.ownerUsername);
        if (!housePhoto && photoUri != null && !photoUri.isEmpty()) {
            loadPhotoAsync(photo, photoUri);
        }
        FrameLayout.LayoutParams photoParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        photoParams.setMargins(dp(2), dp(2), dp(2), dp(2));
        frame.addView(photo, photoParams);
        if (!housePhoto && (photoUri == null || photoUri.isEmpty())) {
            String initial = video.ownerName == null || video.ownerName.isEmpty()
                    ? "M" : video.ownerName.substring(0, 1).toUpperCase(Locale.ROOT);
            TextView letter = text(initial, "#FFFFFF", 26, true);
            letter.setGravity(Gravity.CENTER);
            frame.addView(letter, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        frame.setOnClickListener(v -> openOwnerProfile(video));
        return frame;
    }


    // Curtir no coração solta milhares
    // de corações coloridos por 5 segundos, em aurora ilustrativa única.
    // Uma só View no Canvas, otimizada para não travar o celular.
    private void burstHearts(FrameLayout page) {
        if (page == null) return;
        View old = page.findViewWithTag("hearts_overlay");
        if (old instanceof HeartsOverlayView) {
            ((HeartsOverlayView) old).stop();
        }
        if (old != null) page.removeView(old);
        HeartsOverlayView overlay = new HeartsOverlayView(this);
        overlay.setTag("hearts_overlay");
        page.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        // 0.47.16: um monte de corações coloridos sobe pela tela
        // até chegar no nível do coração que foi apertado (centro
        // do botão de curtir), sem ícone nenhum no meio da tela.
        page.post(() -> {
            View like = page.findViewWithTag("like_button");
            if (like != null && page.getWidth() > 0
                    && page.getHeight() > 0) {
                int[] pagePos = new int[2];
                int[] likePos = new int[2];
                page.getLocationOnScreen(pagePos);
                like.getLocationOnScreen(likePos);
                float centerX = (likePos[0] - pagePos[0]
                        + like.getWidth() / 2f) / page.getWidth();
                float centerY = (likePos[1] - pagePos[1]
                        + like.getHeight() / 2f) / page.getHeight();
                overlay.setTargetLevel(centerX, centerY);
            }
            overlay.start(() -> page.removeView(overlay));
        });
    }

    private void updateActionButton(View button, String icon,
                                    String label, String color) {
        if (!(button instanceof LinearLayout)) return;
        LinearLayout box = (LinearLayout) button;
        if (box.getChildCount() < 2) return;
        TextView iconView = (TextView) box.getChildAt(0);
        TextView labelView = (TextView) box.getChildAt(1);
        iconView.setText(icon);
        iconView.setTextColor(Color.parseColor(color));
        labelView.setText(label);
    }

    private LinearLayout actionButton(String icon, String label, String color, View.OnClickListener listener) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(0, dp(5), 0, dp(5));
        box.setOnClickListener(listener);
        TextView iconView = text(icon, color, 28, true);
        iconView.setGravity(Gravity.CENTER);
        iconView.setShadowLayer(7, 0, 1, Color.BLACK);
        TextView labelView = text(label, "#FFFFFF", 13, true);
        labelView.setGravity(Gravity.CENTER);
        labelView.setShadowLayer(7, 0, 1, Color.BLACK);
        box.addView(iconView);
        box.addView(labelView);
        return box;
    }

    private void showComments(VideoStore.VideoItem video) {
        if (!video.own && video.forbidComments) {
            Toast.makeText(this, "O dono proibiu comentar neste vídeo.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        boolean realVideo = (video.remote
                || (video.own && "synced".equals(video.syncState)))
                && AccountSync.isSignedIn();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(8), dp(18), dp(8));
        LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(listBox);
        Runnable renderLocal = () -> {
            listBox.removeAllViews();
            List<String> comments = new ArrayList<>(VideoStore.comments(this, video.id));
            comments.addAll(VideoStore.seedComments(video));
            if (comments.isEmpty()) {
                listBox.addView(text("Ainda não há comentários. Seja o primeiro.",
                        "#333333", 16, false));
            } else {
                for (String comment : comments) {
                    TextView view = text(comment, "#222222", 16, false);
                    view.setPadding(0, dp(7), 0, dp(7));
                    listBox.addView(view);
                }
            }
        };
        renderLocal.run();
        EditText input = new EditText(this);
        input.setHint("Escreva um comentário");
        input.setSingleLine(false);
        input.setMinLines(2);
        box.addView(input);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        final ListenerRegistration[] registration = new ListenerRegistration[1];
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Comentários")
                .setView(scroll)
                .setPositiveButton("Comentar", null)
                .setNegativeButton("Fechar", null)
                .show();
        dialog.setOnDismissListener(d -> {
            if (registration[0] != null) registration[0].remove();
        });
        if (realVideo) {
            listBox.removeAllViews();
            listBox.addView(text("Carregando comentários...", "#333333", 16, false));
            registration[0] = RealComments.listen(video.id,
                    new RealComments.CommentsCallback() {
                        @Override public void onResult(List<RealComments.Comment> comments) {
                            remoteCommentCounts.put(video.id, comments.size());
                            listBox.removeAllViews();
                            if (comments.isEmpty()) {
                                listBox.addView(text("Ainda não há comentários. Seja o primeiro.",
                                        "#333333", 16, false));
                                return;
                            }
                            for (RealComments.Comment comment : comments) {
                                TextView view = text("💬 " + comment.text,
                                        "#222222", 16, false);
                                view.setPadding(0, dp(7), 0, dp(7));
                                listBox.addView(view);
                                PublicProfileSearch.findByUid(comment.authorUid,
                                        new PublicProfileSearch.Callback() {
                                            @Override public void onResult(
                                                    List<PublicProfileSearch.PublicProfile> profiles) {
                                                if (!profiles.isEmpty()) {
                                                    view.setText(profiles.get(0).displayName
                                                            + ": " + comment.text);
                                                }
                                            }
                                            @Override public void onError(String message) {}
                                        });
                            }
                        }
                        @Override public void onError(String message) {
                            renderLocal.run();
                        }
                    });
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (value.isEmpty()) {
                Toast.makeText(this, "Escreva um comentário primeiro.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            String author = VideoStore.prefs(this).getString("profile_name", "Meu perfil");
            if (!realVideo) {
                VideoStore.addComment(this, video.id, author, value);
                dialog.dismiss();
                renderFeedItem(video);
                return;
            }
            // Comentário real: cruza para o dono em até 30 segundos e
            // acende a bolinha vermelha no sininho dele.
            RealComments.send(video.id, value, new RealComments.Callback() {
                @Override public void onSuccess(RealComments.Comment comment) {
                    input.setText("");
                    Toast.makeText(MainActivity.this, "Comentário publicado.",
                            Toast.LENGTH_SHORT).show();
                }
                @Override public void onError(String message) {
                    Toast.makeText(MainActivity.this, message,
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void shareVideo(VideoStore.VideoItem video) {
        if (!video.own && video.forbidShare) {
            Toast.makeText(this, "O dono proibiu encaminhar este vídeo.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Encaminhar vídeo")
                .setItems(new CharSequence[]{
                        "💬 WhatsApp Business (inclusive status)",
                        "Para pessoas no Via Láxia",
                        "Compartilhar fora do Via Láxia"}, (dialog, which) -> {
                    if (which == 0) shareWhatsApp(video);
                    else if (which == 1) showForwardInside(video);
                    else shareOutside(video);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showForwardInside(VideoStore.VideoItem video) {
        List<String> people = new ArrayList<>();
        for (VideoStore.VideoItem item : buildAllFeedItems()) {
            if (!item.own && VideoStore.isFollowing(this, item.ownerName) && !people.contains(item.ownerName)) {
                people.add(item.ownerName);
            }
            if (people.size() >= 12) break;
        }
        String[] contacts = {"Maria Clara", "João Pedro", "Ana Beatriz", "Carlos Eduardo",
                "Fernanda Lima", "Lucas Santos", "Juliana Costa", "Família Comunidade"};
        for (String contact : contacts) if (!people.contains(contact)) people.add(contact);
        CharSequence[] names = people.toArray(new CharSequence[0]);
        new AlertDialog.Builder(this)
                .setTitle("Encaminhar para quem?")
                .setItems(names, (dialog, which) -> {
                    String person = people.get(which);
                    VideoStore.addForward(this, video, person);
                    Toast.makeText(this, "Vídeo encaminhado para " + person + " no Via Láxia (teste local).", Toast.LENGTH_LONG).show();
                    renderFeedItem(video);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // 0.47.41: compartilhar direto pelo WhatsApp Business
    // (preferência do Marco), inclusive
    // para o status. Arquivo só quando é baixável/livre (próprio
    // ou dono permite e é arquivo direto); embed de terceiros
    // vai como link + texto, sem baixar nem repostar protegido.
    private void shareWhatsApp(VideoStore.VideoItem video) {
        String link = video.uri != null
                && video.uri.startsWith("http") ? video.uri : "";
        String text = displayTitle(video)
                + (video.caption == null || video.caption.isEmpty()
                        ? "" : "\n" + video.caption)
                + (link.isEmpty() ? "" : "\n\n" + link)
                + "\n\nVi no Via Láxia 💚 Baixe o aplicativo: "
                + "https://tvlgmnbv-del.github.io/MV-VIDEO/";
        boolean canFile = video.uri != null && !video.uri.isEmpty()
                && (video.own || video.allowDownload
                        || video.allowVideoOnlyDownload)
                && (video.uri.startsWith("content://")
                        || video.uri.startsWith("file://")
                        || isDirectVideoFile(video.uri));
        if (!canFile) {
            sendWhatsAppText(text, video);
            return;
        }
        if (video.uri.startsWith("content://")
                || video.uri.startsWith("file://")) {
            sendWhatsAppVideo(Uri.parse(video.uri), text, video);
            return;
        }
        Toast.makeText(this, "Preparando o vídeo para o WhatsApp Business…",
                Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            Uri saved = null;
            try { saved = saveVideoForShare(video); }
            catch (Exception ignored) { }
            Uri result = saved;
            runOnUiThread(() -> {
                if (result != null) {
                    sendWhatsAppVideo(result, text, video);
                } else {
                    sendWhatsAppText(text, video);
                }
            });
        }).start();
    }

    private boolean isDirectVideoFile(String uri) {
        String lower = uri.toLowerCase();
        int query = lower.indexOf('?');
        if (query > 0) lower = lower.substring(0, query);
        return lower.endsWith(".mp4") || lower.endsWith(".m4v")
                || lower.endsWith(".mov");
    }

    private Uri saveVideoForShare(VideoStore.VideoItem video)
            throws Exception {
        String fileName = "via-laxia-"
                + System.currentTimeMillis() + ".mp4";
        try (InputStream input = getContentResolver()
                .openInputStream(Uri.parse(video.uri))) {
            if (input == null) return null;
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, "video/mp4");
                values.put(MediaStore.Downloads.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/Via Láxia");
                Uri target = getContentResolver().insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (target == null) return null;
                try (OutputStream output =
                             getContentResolver().openOutputStream(target)) {
                    if (output == null) return null;
                    copy(input, output);
                }
                return target;
            }
            File dir = new File(getExternalFilesDir(
                    Environment.DIRECTORY_DOWNLOADS), "Via Láxia");
            if (!dir.exists() && !dir.mkdirs()) return null;
            File target = new File(dir, fileName);
            try (OutputStream output = new FileOutputStream(target)) {
                copy(input, output);
            }
            return Uri.fromFile(target);
        }
    }

    private void sendWhatsAppVideo(Uri stream, String text,
            VideoStore.VideoItem video) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("video/*");
        intent.putExtra(Intent.EXTRA_STREAM, stream);
        intent.putExtra(Intent.EXTRA_TEXT, text);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (!startWhatsAppPreferred(intent)) {
            shareOutside(video);
            return;
        }
        VideoStore.addShare(this, video);
        renderFeedItem(video);
    }

    // Preferência do Marco: WhatsApp Business primeiro
    // (com.whatsapp.w4b, inclusive status); se não estiver
    // instalado, WhatsApp comum (com.whatsapp).
    private boolean startWhatsAppPreferred(Intent intent) {
        String[] packages = {"com.whatsapp.w4b", "com.whatsapp"};
        for (String pkg : packages) {
            try {
                Intent attempt = new Intent(intent);
                attempt.setPackage(pkg);
                startActivity(attempt);
                return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    private void sendWhatsAppText(String text,
            VideoStore.VideoItem video) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, text);
        if (!startWhatsAppPreferred(intent)) {
            shareOutside(video);
            return;
        }
        VideoStore.addShare(this, video);
        renderFeedItem(video);
    }

    private void shareOutside(VideoStore.VideoItem video) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType(video.uri != null && !video.uri.isEmpty() ? "video/*" : "text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, displayTitle(video));
        intent.putExtra(Intent.EXTRA_TEXT, displayTitle(video) + "\n" + video.caption + "\n\nVi no Via Láxia.");
        if (video.uri != null && !video.uri.isEmpty()) {
            intent.putExtra(Intent.EXTRA_STREAM, Uri.parse(video.uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        try {
            startActivity(Intent.createChooser(intent, "Encaminhar vídeo"));
            VideoStore.addShare(this, video);
            renderFeedItem(video);
        } catch (Exception e) {
            Toast.makeText(this, "Não encontrei aplicativo para encaminhar.", Toast.LENGTH_LONG).show();
        }
    }

    // Botão de comentar estilo Kwai (0.47.7): uma bolinha com três
    // pontinhos dentro, com a quantidade de comentários embaixo. Quem
    // toca abre os comentários do vídeo, como era antigamente.
    private View commentDotsButton(VideoStore.VideoItem video, int commentCount) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(4), dp(5), dp(4), dp(5));
        TextView dots = new TextView(this);
        // Balãozinho de comentários da foto da nova interface.
        dots.setText("💬");
        dots.setTextSize(34);
        dots.setGravity(Gravity.CENTER);
        dots.setShadowLayer(7, 0, 1, Color.BLACK);
        dots.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        box.addView(dots);
        TextView label = text(!video.own && video.forbidComments ? "Sem comentar" : formatCount(commentCount), "#FFFFFF", 13, true);
        label.setGravity(Gravity.CENTER);
        label.setShadowLayer(7, 0, 1, Color.BLACK);
        box.addView(label);
        box.setOnClickListener(v -> showComments(video));
        // 0.47.31: segurar os três pontinhos denuncia o vídeo —
        // ele some na hora para quem denunciou (moderação).
        box.setOnLongClickListener(v -> {
            if (!video.own) {
                showReportDialog("video", video.ownerName, video);
            }
            return true;
        });
        return box;
    }

    // Cantinho perto do perfil: sem ícone de baixar áudio/música.
    // No lugar, o Suporte ao cliente (0.47.7): um fone de ouvido dentro
    // de uma bolinha, com o texto "suporte ao cliente" embaixo. Quem toca
    // manda uma mensagem que cai na central do Marco, pelo Firebase —
    // nunca para o assistente (Muse).
    private View audioDiscButton(VideoStore.VideoItem video) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(4), dp(6), dp(4), dp(6));
        TextView headphone = new TextView(this);
        headphone.setText("🎧");
        headphone.setTextSize(26);
        headphone.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.argb(200, 20, 20, 30));
        circle.setStroke(dp(2), Color.parseColor("#FFD700"));
        headphone.setBackground(circle);
        headphone.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        box.addView(headphone);
        TextView label = text("suporte ao\ncliente", "#FFFFFF", 11, true);
        label.setGravity(Gravity.CENTER);
        box.addView(label);
        box.setOnClickListener(v -> show("support"));
        return box;
    }

    // Suporte ao cliente (0.47.6): tela de conversa ligada à central do
    // Marco pelo Firebase (coleções support_chats + support_sessions, no
    // mesmo projeto mv-video-d3ed0). A mensagem cai direto na central e o
    // Marco responde por lá. Nada vai para o Muse.
    private void showSupportScreen() {
        addLightHeader("🎧 Suporte ao cliente", "home");
        LinearLayout intro = lightCard();
        TextView robot = text("🤖🎧", "#111111", 40, true);
        robot.setGravity(Gravity.CENTER);
        intro.addView(robot);
        intro.addView(text("Olá! Eu sou o suporte do Via Láxia. Escreva sua "
                + "dúvida ou o erro que apareceu e o Marco responde para você por aqui.",
                "#333333", 16, false));
        content.addView(intro);
        // 0.47.7 — suporte SEM verificação nenhuma: qualquer usuário
        // pode clicar no fone e mandar mensagem, sem login, sem e-mail,
        // sem senha. Se ainda não houver identidade, cria uma identidade
        // anônima do aparelho (só para a mensagem ter um remetente) e
        // abre a conversa; a mensagem cai na central do Marco.
        if (!AccountSync.isSignedIn()) {
            content.addView(text("Ligando o suporte…", "#666666", 15, false));
            AccountSync.ensureAnonymousIdentity(new AccountSync.Callback() {
                @Override public void onSuccess(String message) {
                    show("support");
                }
                @Override public void onError(String message) {
                    Toast.makeText(MainActivity.this,
                            "Não consegui ligar o suporte agora. Verifique a internet e toque no fone de novo.",
                            Toast.LENGTH_LONG).show();
                    show("home");
                }
            });
            return;
        }
        final String myUid = AccountSync.currentUid();
        final LinearLayout chatBox = lightCard();
        content.addView(chatBox);
        if (supportChatListener != null) supportChatListener.remove();
        supportChatListener = FirebaseBackend.firestore()
                .collection("support_chats").document(myUid).collection("messages")
                .orderBy("createdAt",
                        com.google.firebase.firestore.Query
                                .Direction.DESCENDING)
                .limit(100)
                .addSnapshotListener((snap, err) -> {
                    if (snap == null || !"support".equals(section)) return;
                    // 0.47.64 (ANR): assinatura leve, sem concatenar
                    // texto e sem tocar foto/audio base64.
                    StringBuilder sig = new StringBuilder();
                    for (com.google.firebase.firestore.DocumentSnapshot d
                            : snap.getDocuments()) {
                        Object rawText = d.get("text");
                        sig.append(d.getId()).append(':')
                           .append(String.valueOf(d.get("createdAt")))
                           .append(':').append(String.valueOf(d.get("type")))
                           .append(':').append(String.valueOf(d.get("from")))
                           .append(':').append(rawText == null ? 0
                                   : String.valueOf(rawText).length())
                           .append(';');
                    }
                    String signature = sig.toString();
                    if (signature.equals(supportChatSignature)) return;
                    supportChatSignature = signature;
                    chatBox.removeAllViews();
                    if (snap.isEmpty()) {
                        chatBox.addView(text("Nenhuma mensagem ainda. Escreva abaixo. 🙂",
                                "#666666", 15, false));
                        return;
                    }
                    // Vieram as 100 mais recentes (desc): mostra
                    // em ordem de conversa, resposta nova visível.
                    java.util.List<com.google.firebase.firestore
                            .DocumentSnapshot> docs =
                            new ArrayList<>(snap.getDocuments());
                    Collections.reverse(docs);
                    for (com.google.firebase.firestore.DocumentSnapshot doc : docs) {
                        String from = String.valueOf(doc.get("from"));
                        boolean mine = "user".equals(from);
                        String type = doc.getString("type");
                        Object rawText = doc.get("text");
                        String textMsg = rawText == null ? ""
                                : String.valueOf(rawText);
                        String who = mine ? "Você: " : "Marco (suporte): ";
                        String color = mine ? "#0D47A1" : "#111111";
                        if ("photo".equals(type)) {
                            // A foto em si fica só com o Marco no
                            // Apoio; aqui aparece o registro dela.
                            chatBox.addView(text(who
                                    + "📷 Foto do rosto enviada ao suporte",
                                    color, 16, !mine));
                        } else if ("audio".equals(type)) {
                            long seconds = Math.max(1,
                                    supportAudioSeconds(doc));
                            TextView audioView = text(who + "🎧 Áudio ("
                                    + seconds + "s) — toque para ouvir",
                                    color, 16, !mine);
                            final String audioData =
                                    doc.getString("audioBase64");
                            audioView.setOnClickListener(v ->
                                    playSupportAudio(audioData));
                            chatBox.addView(audioView);
                        } else {
                            chatBox.addView(text(who + textMsg,
                                    color, 16, !mine));
                        }
                    }
                    if ("support".equals(section)) {
                        scrollConversationToEnd();
                    }
                });
        // 0.47.57 (Marco, foto da tela): para o usuário só
        // aparece mandar mensagem e foto, e apagar a conversa.
        // Sem cartão de foto, sem bloco de ajuda remota, sem
        // microfone e sem acesso ao dispositivo nesta tela; o
        // código de áudio/remoto fica dormente, sem entrada
        // visível aqui. A foto continua com consentimento antes,
        // câmera da frente por padrão e troca frente/trás, só
        // para o Marco no Apoio, nunca publicada, sem galeria.
        // Apagar a conversa: botão claro, com confirmação para
        // não apagar sem querer. Só apaga a conversa de suporte
        // do próprio usuário (support_chats/{uid dele}).
        Button deleteConversation = button(
                "🗑 Apagar conversa", false);
        deleteConversation.setTextColor(Color.parseColor("#B71C1C"));
        deleteConversation.setContentDescription(
                "Apagar conversa de suporte");
        deleteConversation.setOnClickListener(v ->
                askDeleteSupportConversation(myUid,
                        deleteConversation));
        content.addView(deleteConversation);
        final TextView status = text("", "#0D47A1", 15, true);
        status.setPadding(dp(4), dp(12), dp(4), 0);
        content.addView(status);
        supportStatusView = status;

        // 0.47.57 (Marco, desenho da foto): campo "Escreva sua
        // mensagem aqui..." e, à direita, a setinha laranja de
        // enviar apontando para CIMA; logo ABAIXO da setinha, a
        // camerazinha da foto. Nada mais nesta barra: sem
        // microfone visível (áudio dormente, sem entrada aqui).
        cancelSupportRecording();
        supportMicButton = null;
        LinearLayout sendRow = new LinearLayout(this);
        sendRow.setOrientation(LinearLayout.HORIZONTAL);
        sendRow.setGravity(Gravity.TOP);
        sendRow.setPadding(0, dp(8), 0, dp(6));
        final EditText messageInput =
                input("Escreva sua mensagem aqui...", "");
        messageInput.setSingleLine(false);
        messageInput.setMinLines(1);
        messageInput.setMaxLines(4);
        messageInput.setMinHeight(dp(52));
        LinearLayout.LayoutParams inputParams =
                new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        inputParams.setMargins(0, 0, 0, 0);
        messageInput.setLayoutParams(inputParams);
        sendRow.addView(messageInput);
        // Coluna da direita: setinha de enviar em cima, câmera
        // pequena logo abaixo dela, como o Marco desenhou.
        LinearLayout sendColumn = new LinearLayout(this);
        sendColumn.setOrientation(LinearLayout.VERTICAL);
        sendColumn.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams columnParams =
                new LinearLayout.LayoutParams(
                        dp(56), ViewGroup.LayoutParams.WRAP_CONTENT);
        columnParams.setMargins(dp(8), 0, 0, 0);
        sendColumn.setLayoutParams(columnParams);
        TextView sendArrow = new TextView(this);
        sendArrow.setText("↑");
        sendArrow.setTextSize(30);
        sendArrow.setTypeface(null, android.graphics.Typeface.BOLD);
        sendArrow.setTextColor(Color.WHITE);
        sendArrow.setGravity(Gravity.CENTER);
        sendArrow.setContentDescription("Enviar mensagem");
        GradientDrawable sendCircle = new GradientDrawable();
        sendCircle.setShape(GradientDrawable.OVAL);
        sendCircle.setColor(Color.parseColor("#FF5722"));
        sendArrow.setBackground(sendCircle);
        sendArrow.setLayoutParams(
                new LinearLayout.LayoutParams(dp(52), dp(52)));
        sendArrow.setOnClickListener(v -> {
            if (supportDeletingConversation) {
                Toast.makeText(this, "Espere terminar de apagar "
                        + "a conversa.", Toast.LENGTH_SHORT).show();
                return;
            }
            String message = messageInput.getText().toString().trim();
            if (message.isEmpty()) {
                Toast.makeText(this, "Escreva sua mensagem primeiro.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            sendArrow.setEnabled(false);
            sendSupportChatMessage(myUid, message, messageInput,
                    sendArrow);
        });
        sendColumn.addView(sendArrow);
        TextView cameraButton = text("📷", "#111111", 20, false);
        cameraButton.setGravity(Gravity.CENTER);
        cameraButton.setContentDescription(
                "Câmera do suporte: tirar foto do rosto");
        GradientDrawable cameraCircle = new GradientDrawable();
        cameraCircle.setShape(GradientDrawable.OVAL);
        cameraCircle.setColor(Color.parseColor("#FFE0B2"));
        cameraCircle.setStroke(dp(2), Color.parseColor("#FF5722"));
        cameraButton.setBackground(cameraCircle);
        LinearLayout.LayoutParams cameraParams =
                new LinearLayout.LayoutParams(dp(40), dp(40));
        cameraParams.setMargins(0, dp(6), 0, 0);
        cameraParams.gravity = Gravity.CENTER_HORIZONTAL;
        cameraButton.setLayoutParams(cameraParams);
        cameraButton.setOnClickListener(
                v -> askSupportPhotoConsent(myUid));
        sendColumn.addView(cameraButton);
        // 0.47.65 (Marco): so UMA camera no suporte. O segundo
        // botao e galeria/arquivo; captura do problema fica
        // dentro do menu da camera, sem duas cameras na tela.
        TextView shotButton = text("🖼", "#111111", 18, false);
        shotButton.setGravity(Gravity.CENTER);
        shotButton.setContentDescription(
                "Galeria e arquivos: escolher foto para o suporte");
        GradientDrawable shotCircle = new GradientDrawable();
        shotCircle.setShape(GradientDrawable.OVAL);
        shotCircle.setColor(Color.parseColor("#E1F5FE"));
        shotCircle.setStroke(dp(2), Color.parseColor("#0288D1"));
        shotButton.setBackground(shotCircle);
        LinearLayout.LayoutParams shotParams =
                new LinearLayout.LayoutParams(dp(40), dp(40));
        shotParams.setMargins(0, dp(6), 0, 0);
        shotParams.gravity = Gravity.CENTER_HORIZONTAL;
        shotButton.setLayoutParams(shotParams);
        shotButton.setOnClickListener(
                v -> askSupportGalleryConsent(myUid));
        sendColumn.addView(shotButton);
        TextView speakerButton = text("🔊", "#111111", 18, false);
        speakerButton.setGravity(Gravity.CENTER);
        speakerButton.setContentDescription(
                "Alto-falante: acompanhamento do suporte com voz");
        GradientDrawable speakerCircle = new GradientDrawable();
        speakerCircle.setShape(GradientDrawable.OVAL);
        speakerCircle.setColor(Color.parseColor("#E8F5E9"));
        speakerCircle.setStroke(dp(2), Color.parseColor("#2E7D32"));
        speakerButton.setBackground(speakerCircle);
        LinearLayout.LayoutParams speakerParams =
                new LinearLayout.LayoutParams(dp(40), dp(40));
        speakerParams.setMargins(0, dp(6), 0, 0);
        speakerParams.gravity = Gravity.CENTER_HORIZONTAL;
        speakerButton.setLayoutParams(speakerParams);
        speakerButton.setOnClickListener(
                v -> askSupportSpeakerConsent(myUid));
        sendColumn.addView(speakerButton);
        sendRow.addView(sendColumn);
        content.addView(sendRow);
        // Tocando na camerazinha, o consentimento aparece antes.
        // 0.47.65: foto pela camera do sistema (a interna
        // Camera2 jogava a pessoa para fora em aparelho fraco
        // com WebView/ExoPlayer vivos); galeria ao lado.
        supportPhotoInlineBox = new LinearLayout(this);
        supportPhotoInlineBox.setOrientation(LinearLayout.VERTICAL);
        supportPhotoInlineBox.setVisibility(View.GONE);
        content.addView(supportPhotoInlineBox);
        // Teclado aberto empurra a barra para cima dele (a barra é
        // o último item da tela; rolar até o fim a deixa visível
        // logo acima do teclado, igual bate-papo).
        sendRow.setOnApplyWindowInsetsListener((view, insets) -> {
            int ime = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
            }
            view.setPadding(0, dp(8), 0,
                    ime > 0 ? ime + dp(6) : dp(6));
            if (ime > 0 && "support".equals(section)) {
                scrollConversationToEnd();
            }
            return insets;
        });
        sendRow.requestApplyInsets();
        messageInput.requestFocus();
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(messageInput, InputMethodManager.SHOW_IMPLICIT);
        } catch (Exception ignored) {}
        scrollConversationToEnd();
    }


    // 0.47.58: captura de tela do problema, só com permissão
    // explícita na hora. Captura só a tela do Via Láxia, vai
    // para o Marco no Apoio na conversa da pessoa e some em
    // até 24 horas ou quando ele apagar. Sem acesso escondido.
    private void askSupportScreenshotConsent(String uid) {
        new AlertDialog.Builder(this)
            .setTitle("📸 Enviar captura do problema?")
            .setMessage("O Via Láxia tira uma captura desta tela "
                + "e manda para o Marco no Apoio, para ele ver "
                + "o problema. Só esta tela do Via Láxia, só "
                + "agora, com a sua permissão. Não é publicada "
                + "e some em até 24 horas, ou quando o Marco "
                + "apagar depois de atender.")
            .setPositiveButton("Permitir e enviar", (d, w) ->
                captureAndSendScreenshot(uid))
            .setNegativeButton("Não enviar", null)
            .show();
    }

    private void captureAndSendScreenshot(String uid) {
        try {
            View root = getWindow().getDecorView().getRootView();
            int w = Math.max(2, root.getWidth() / 2);
            int h = Math.max(2, root.getHeight() / 2);
            Bitmap shot = Bitmap.createBitmap(w, h,
                    Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas =
                    new android.graphics.Canvas(shot);
            canvas.scale(0.5f, 0.5f);
            root.draw(canvas);
            if (supportStatusView != null)
                supportStatusView.setText(
                        "Enviando captura do problema…");
            new Thread(() -> {
                String base64 = encodeSupportPhoto(shot);
                runOnUiThread(() -> {
                    if (base64 == null || base64.isEmpty()) {
                        Toast.makeText(this, "Captura grande "
                            + "demais para enviar agora.",
                            Toast.LENGTH_LONG).show();
                        return;
                    }
                    Map<String, Object> msg = new HashMap<>();
                    fillSupportIdentity(msg, uid,
                            VideoStore.prefs(this));
                    msg.put("type", "photo");
                    msg.put("text",
                            "📸 Captura de tela do problema");
                    msg.put("photoBase64", base64);
                    msg.put("photoMime", "image/jpeg");
                    sendSupportMediaMessage(uid, msg,
                            "📸 Captura de tela do problema",
                            null, null);
                });
            }).start();
        } catch (Exception e) {
            Toast.makeText(this, "Não consegui capturar a tela "
                    + "agora. Descreva o problema por mensagem.",
                    Toast.LENGTH_LONG).show();
        }
    }

    // 0.47.58: alto-falante de acompanhamento. Clicou e
    // permitiu: abre o acompanhamento consentido já existente
    // (Marco vê a tela/câmera onde está o problema e a pessoa
    // ouve a voz dele), com aviso visível e parar a qualquer
    // momento. Sem bloco grande na tela de suporte.
    private void askSupportSpeakerConsent(String uid) {
        new AlertDialog.Builder(this)
            .setTitle("🔊 Acompanhamento do suporte?")
            .setMessage("Se você permitir, o Marco (suporte) "
                + "vê a tela do Via Láxia onde está o problema "
                + "e você ouve a voz dele pelo alto-falante, "
                + "para ele te guiar. Só nesta sessão, com "
                + "aviso visível o tempo todo, e você pode "
                + "parar a qualquer momento. Ele não controla "
                + "seu celular e não vê senha, banco, fotos "
                + "nem mensagens.")
            .setPositiveButton("Permitir acompanhamento", (d, w) -> {
                Intent intent = new Intent(this,
                        RemoteSupportActivity.class);
                intent.putExtra("uid", uid);
                startActivity(intent);
            })
            .setNegativeButton("Agora não", null)
            .show();
    }

    private void sendSupportChatMessage(String uid, String message,
                                        EditText messageInput,
                                        View sendArrow) {
        SharedPreferences prefs = VideoStore.prefs(this);
        String senderName = prefs.getString("profile_name", "");
        if (senderName == null || senderName.trim().isEmpty()) senderName = "Usuário do Via Láxia";
        long userNumber = prefs.getLong("profile_member_number", 0L);
        String identification = prefs.getString("profile_identification", "");
        String username = prefs.getString("profile_username", "")
                .replace("@", "").trim();
        String photoUrl = prefs.getString("profile_photo", "");
        if (!photoUrl.startsWith("https://")) photoUrl = "";
        Map<String, Object> chat = new HashMap<>();
        chat.put("uid", uid);
        chat.put("userName", senderName);
        chat.put("username", username);
        chat.put("photoUrl", photoUrl);
        chat.put("userNumber", userNumber);
        chat.put("memberNumber", userNumber);
        chat.put("identification", identification);
        chat.put("userEmail", prefs.getString("profile_email", ""));
        chat.put("lastMessage", message);
        chat.put("status", "open");
        chat.put("updatedAt", FieldValue.serverTimestamp());
        Map<String, Object> msg = new HashMap<>();
        msg.put("from", "user");
        msg.put("senderName", senderName);
        msg.put("userName", senderName);
        msg.put("userNumber", userNumber);
        msg.put("memberNumber", userNumber);
        msg.put("identification", identification);
        msg.put("username", username);
        msg.put("photoUrl", photoUrl);
        msg.put("userEmail", prefs.getString("profile_email", ""));
        msg.put("uid", uid);
        msg.put("text", message);
        msg.put("createdAt", FieldValue.serverTimestamp());
        // 0.47.9: conversa + mensagem no mesmo lote. Antes eram duas
        // gravações separadas e qualquer recusa (ex.: documento antigo da
        // conversa sem o campo uid) derrubava o envio com a mensagem
        // genérica de "verifique a internet", mesmo com internet boa.
        com.google.firebase.firestore.DocumentReference chatRef =
                FirebaseBackend.firestore().collection("support_chats").document(uid);
        com.google.firebase.firestore.WriteBatch batch =
                FirebaseBackend.firestore().batch();
        batch.set(chatRef, chat, SetOptions.merge());
        batch.set(chatRef.collection("messages").document(), msg);
        batch.commit()
                .addOnSuccessListener(ignored -> {
                    sendArrow.setEnabled(true);
                    messageInput.setText("");
                    Toast.makeText(this,
                            "Mensagem enviada ao suporte! O Marco vai responder "
                                    + "para você por aqui.",
                            Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(e -> {
                    sendArrow.setEnabled(true);
                    Toast.makeText(this, supportSendError(e),
                            Toast.LENGTH_LONG).show();
                });
    }

    // Motivo real, em linguagem simples: recusa de regra NÃO é internet.
    private String supportSendError(Exception e) {
        if (e instanceof com.google.firebase.firestore.FirebaseFirestoreException) {
            com.google.firebase.firestore.FirebaseFirestoreException.Code code =
                    ((com.google.firebase.firestore.FirebaseFirestoreException) e).getCode();
            if (code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return "O Firebase recusou a mensagem (permissão da conversa). "
                        + "Sua mensagem ficou escrita aqui; toque em enviar de novo "
                        + "depois de atualizar o aplicativo.";
            }
            if (code == com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAUTHENTICATED) {
                return "Sua identidade do suporte expirou. Feche e abra o suporte "
                        + "pelo fone e envie de novo; sua mensagem ficou escrita aqui.";
            }
            if (code == com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE) {
                return "Sem conexão com o Firebase agora. Verifique a internet e "
                        + "envie de novo; sua mensagem ficou escrita aqui.";
            }
        }
        return "Não consegui enviar sua mensagem agora. Sua mensagem ficou "
                + "escrita aqui; tente de novo em instantes.";
    }

    // ---------- 0.47.57: apagar a conversa de suporte ----------
    // Confirmação antes, para não apagar sem querer. Apaga só a
    // conversa do próprio usuário: todas as mensagens de
    // support_chats/{uid dele}/messages (texto, foto e respostas
    // que estão nela) e depois o resumo support_chats/{uid dele}.
    // Nunca toca na conversa de outra pessoa: o caminho é sempre
    // o uid logado e a regra do Firebase só libera o dono (ou o
    // admin) apagar ali. A tela só limpa pelo listener, depois
    // que o Firebase confirma; se ele recusar (regra velha em
    // aparelho sem atualizar), mostra o erro de verdade e não
    // finge que apagou.
    private void askDeleteSupportConversation(String uid,
                                              Button deleteButton) {
        new AlertDialog.Builder(this)
                .setTitle("🗑 Apagar conversa")
                .setMessage("Apagar todas as mensagens desta "
                        + "conversa de suporte, inclusive foto "
                        + "enviada?\n\nNão dá para desfazer. "
                        + "Só a sua conversa é apagada.")
                .setPositiveButton("Apagar tudo", (d, w) -> {
                    supportDeletingConversation = true;
                    closeSupportPhotoCapture();
                    cancelSupportRecording();
                    deleteButton.setEnabled(false);
                    if (supportStatusView != null) {
                        supportStatusView.setText(
                                "Apagando conversa…");
                    }
                    com.google.firebase.firestore.DocumentReference
                            chatRef = FirebaseBackend.firestore()
                            .collection("support_chats")
                            .document(uid);
                    deleteSupportMessagesPage(chatRef, deleteButton, 0);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // Apaga as mensagens em lotes de até 400 (limite do lote do
    // Firebase é 500) até não sobrar nenhuma; só então apaga o
    // resumo da conversa. Se um lote falhar, para e avisa quantas
    // já foram apagadas, sem limpar a tela na mão.
    private void deleteSupportMessagesPage(
            com.google.firebase.firestore.DocumentReference chatRef,
            Button deleteButton, int deletedSoFar) {
        chatRef.collection("messages").limit(400).get()
                .addOnSuccessListener(snap -> {
                    if (snap.isEmpty()) {
                        chatRef.delete()
                                .addOnSuccessListener(ignored -> {
                                    supportDeletingConversation = false;
                                    deleteButton.setEnabled(true);
                                    if (supportStatusView != null
                                            && "support".equals(section)) {
                                        supportStatusView.setText(
                                                "Conversa apagada ✅");
                                    }
                                    Toast.makeText(this,
                                            "Conversa de suporte "
                                                    + "apagada.",
                                            Toast.LENGTH_LONG).show();
                                })
                                .addOnFailureListener(e -> {
                                    supportDeletingConversation = false;
                                    deleteButton.setEnabled(true);
                                    String error = deletedSoFar > 0
                                            ? "As mensagens foram "
                                                    + "apagadas, mas o "
                                                    + "resumo da conversa "
                                                    + "ficou. "
                                                    + supportDeleteError(
                                                            e, 0)
                                            : supportDeleteError(e, 0);
                                    showSupportDeleteError(error);
                                });
                        return;
                    }
                    com.google.firebase.firestore.WriteBatch batch =
                            FirebaseBackend.firestore().batch();
                    for (com.google.firebase.firestore
                            .DocumentSnapshot doc
                            : snap.getDocuments()) {
                        batch.delete(doc.getReference());
                    }
                    int pageSize = snap.size();
                    batch.commit()
                            .addOnSuccessListener(ignored ->
                                    deleteSupportMessagesPage(chatRef,
                                            deleteButton,
                                            deletedSoFar + pageSize))
                            .addOnFailureListener(e -> {
                                supportDeletingConversation = false;
                                deleteButton.setEnabled(true);
                                showSupportDeleteError(
                                        supportDeleteError(e,
                                                deletedSoFar));
                            });
                })
                .addOnFailureListener(e -> {
                    supportDeletingConversation = false;
                    deleteButton.setEnabled(true);
                    showSupportDeleteError(
                            supportDeleteError(e, deletedSoFar));
                });
    }

    private void showSupportDeleteError(String error) {
        if (supportStatusView != null && "support".equals(section)) {
            supportStatusView.setText(error);
        }
        Toast.makeText(this, error, Toast.LENGTH_LONG).show();
    }

    // Motivo real, em linguagem simples: recusa de regra NÃO é
    // internet e NÃO apagou o que ficou.
    private String supportDeleteError(Exception e, int deletedSoFar) {
        String prefix = deletedSoFar > 0
                ? "Apaguei " + deletedSoFar + " mensagem(ns), mas "
                        + "o restante da conversa ficou. "
                : "Não apaguei a conversa. ";
        if (e instanceof com.google.firebase.firestore
                .FirebaseFirestoreException) {
            com.google.firebase.firestore.FirebaseFirestoreException
                    .Code code = ((com.google.firebase.firestore
                    .FirebaseFirestoreException) e).getCode();
            if (code == com.google.firebase.firestore
                    .FirebaseFirestoreException.Code
                    .PERMISSION_DENIED) {
                return prefix + "O Firebase recusou apagar "
                        + "(permissão da conversa). Atualize o "
                        + "aplicativo e tente de novo.";
            }
            if (code == com.google.firebase.firestore
                    .FirebaseFirestoreException.Code.UNAUTHENTICATED) {
                return prefix + "Sua identidade do suporte expirou. "
                        + "Feche e abra o suporte pelo fone e tente "
                        + "de novo.";
            }
            if (code == com.google.firebase.firestore
                    .FirebaseFirestoreException.Code.UNAVAILABLE) {
                return prefix + "Sem conexão com o Firebase agora. "
                        + "Verifique a internet e tente de novo.";
            }
        }
        return prefix + "Tente de novo em instantes.";
    }

    // ---------- 0.47.57: foto do rosto + áudio no suporte ----------
    // Esquema no Firebase (mesma conversa do suporte):
    // support_chats/{uid}/messages/{autoId}
    //   foto:  from="user", type="photo", text="📷 Foto do rosto",
    //          photoBase64 (JPEG, máx. ~650 mil caracteres),
    //          photoMime="image/jpeg",
    //          cameraFacing="front"|"back", senderName, userName,
    //          userNumber (long, 0 se ainda não tem), userEmail,
    //          uid, createdAt (serverTimestamp)
    //   áudio: from="user", type="audio", text="🎧 Áudio (Xs)",
    //          audioBase64 (AAC/MPEG-4, máx. 500 KB de arquivo),
    //          audioMime="audio/mp4", audioDurationMs (long),
    //          senderName, userName, userNumber, userEmail, uid,
    //          createdAt (serverTimestamp)
    // O documento da conversa (support_chats/{uid}) continua só com
    // uid/userName/userEmail/lastMessage/status/updatedAt, igual
    // à mensagem de texto — nada muda para quem já usa.
    private long supportAudioSeconds(
            com.google.firebase.firestore.DocumentSnapshot doc) {
        Object value = doc.get("audioDurationMs");
        if (value instanceof Number) {
            return ((Number) value).longValue() / 1000L;
        }
        return 1L;
    }

    private String supportSenderName(SharedPreferences prefs) {
        String name = prefs.getString("profile_name", "");
        if (name == null || name.trim().isEmpty()) {
            name = "Usuário do Via Láxia";
        }
        return name;
    }

    // Nome/número/e-mail vão junto da foto/áudio para o Marco saber
    // quem mandou sem precisar procurar em outro lugar.
    private void fillSupportIdentity(Map<String, Object> msg,
                                     String uid,
                                     SharedPreferences prefs) {
        String name = supportSenderName(prefs);
        msg.put("from", "user");
        msg.put("senderName", name);
        msg.put("userName", name);
        long userNumber = prefs.getLong("profile_member_number", 0L);
        msg.put("userNumber", userNumber);
        msg.put("memberNumber", userNumber);
        msg.put("identification",
                prefs.getString("profile_identification", ""));
        msg.put("username", prefs.getString("profile_username", "")
                .replace("@", "").trim());
        String photoUrl = prefs.getString("profile_photo", "");
        msg.put("photoUrl",
                photoUrl.startsWith("https://") ? photoUrl : "");
        msg.put("userEmail", prefs.getString("profile_email", ""));
        msg.put("uid", uid);
        msg.put("createdAt", FieldValue.serverTimestamp());
    }

    // Conversa + mensagem no mesmo lote, igual ao texto. O rótulo
    // (lastMessage) faz o Apoio apitar/mostrar sem abrir a foto.
    private void sendSupportMediaMessage(String uid,
                                         Map<String, Object> msg,
                                         String label,
                                         Runnable onSuccess,
                                         Runnable onFailure) {
        SharedPreferences prefs = VideoStore.prefs(this);
        Map<String, Object> chat = new HashMap<>();
        long userNumber = prefs.getLong("profile_member_number", 0L);
        chat.put("uid", uid);
        chat.put("userName", supportSenderName(prefs));
        chat.put("userNumber", userNumber);
        chat.put("memberNumber", userNumber);
        chat.put("identification",
                prefs.getString("profile_identification", ""));
        chat.put("username", prefs.getString("profile_username", "")
                .replace("@", "").trim());
        String photoUrl = prefs.getString("profile_photo", "");
        chat.put("photoUrl",
                photoUrl.startsWith("https://") ? photoUrl : "");
        chat.put("userEmail", prefs.getString("profile_email", ""));
        chat.put("lastMessage", label);
        chat.put("status", "open");
        chat.put("updatedAt", FieldValue.serverTimestamp());
        com.google.firebase.firestore.DocumentReference chatRef =
                FirebaseBackend.firestore()
                        .collection("support_chats").document(uid);
        com.google.firebase.firestore.WriteBatch batch =
                FirebaseBackend.firestore().batch();
        batch.set(chatRef, chat, SetOptions.merge());
        batch.set(chatRef.collection("messages").document(), msg);
        batch.commit()
                .addOnSuccessListener(ignored -> {
                    if (supportStatusView != null
                            && "support".equals(section)) {
                        supportStatusView.setText(label
                                + " enviado ao suporte ✅ O Marco "
                                + "responde por aqui.");
                    }
                    Toast.makeText(this, label
                            + " enviado ao suporte! O Marco vai "
                            + "responder para você por aqui.",
                            Toast.LENGTH_LONG).show();
                    if (onSuccess != null) onSuccess.run();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, supportSendError(e),
                            Toast.LENGTH_LONG).show();
                    if (onFailure != null) onFailure.run();
                });
    }

    // Consentimento claro ANTES de abrir a câmera; cancelar não
    // abre nada e nada é enviado. 0.47.65 (Marco): uma camera
    // so + galeria/arquivo. A foto sai pela camera do sistema:
    // a Camera2 interna (TextureView 1280x720 + thread propria,
    // com WebViews do YouTube e ExoPlayer vivos no mesmo
    // processo sem largeHeap) jogava a pessoa para fora do app
    // em aparelho fraco. Camera do sistema roda fora do
    // processo, nao precisa permissao CAMERA do Via Laxia e
    // devolve a foto para confirmar antes de enviar.
    private void askSupportPhotoConsent(String uid) {
        if (supportDeletingConversation) {
            Toast.makeText(this, "Espere terminar de apagar "
                    + "a conversa.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("📷 Tirar foto do rosto")
                .setMessage("A foto vai só para o Marco, no Apoio "
                        + "(suporte ao cliente). Ela não é publicada, "
                        + "não aparece no seu perfil e ninguém mais "
                        + "vê.\n\nVocê vê a foto e confirma antes de "
                        + "enviar. Pode cancelar quando quiser — "
                        + "sem enviar nada.\n\nSe o problema é na "
                        + "tela, toque em Captura do problema.")
                .setPositiveButton("Tirar foto", (d, w) ->
                        launchSupportSystemCamera(uid))
                .setNeutralButton("Captura do problema", (d, w) ->
                        askSupportScreenshotConsent(uid))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void launchSupportSystemCamera(String uid) {
        supportPhotoPendingUid = uid;
        VideoStore.prefs(this).edit()
                .putString("support_photo_pending_uid", uid)
                // ANR: apply, nao commit sincrono do arquivo
                // inteiro de preferencias na tela. O Android
                // descarrega a gravacao antes da pausa.
                .apply();
        try {
            Intent intent = new Intent(
                    android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
            // Pede a camera da frente quando o aparelho aceita;
            // quem nao aceita abre a camera normal e a pessoa
            // troca la dentro, sem sair do fluxo.
            intent.putExtra(
                    "android.intent.extras.CAMERA_FACING", 1);
            intent.putExtra(
                    "android.intent.extra.USE_FRONT_CAMERA", true);
            startActivityForResult(intent,
                    REQ_SUPPORT_PHOTO_CAMERA);
        } catch (Exception e) {
            supportPhotoPendingUid = "";
            Toast.makeText(this, "Não consegui abrir a câmera "
                    + "deste celular. Use a galeria 🖼 ao lado "
                    + "ou escreva sua mensagem.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void askSupportGalleryConsent(String uid) {
        if (supportDeletingConversation) {
            Toast.makeText(this, "Espere terminar de apagar "
                    + "a conversa.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("🖼 Escolher foto da galeria")
                .setMessage("A foto escolhida vai só para o Marco, "
                        + "no Apoio (suporte ao cliente). Ela não é "
                        + "publicada e ninguém mais vê.\n\nVocê vê "
                        + "a foto e confirma antes de enviar. Pode "
                        + "cancelar quando quiser — sem enviar nada.")
                .setPositiveButton("Escolher arquivo", (d, w) ->
                        launchSupportGallery(uid))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void launchSupportGallery(String uid) {
        supportGalleryPendingUid = uid;
        VideoStore.prefs(this).edit()
                .putString("support_gallery_pending_uid", uid)
                .apply();
        try {
            Intent intent = new Intent(
                    Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQ_SUPPORT_GALLERY);
        } catch (Exception e) {
            supportGalleryPendingUid = "";
            Toast.makeText(this, "Não consegui abrir a galeria "
                    + "deste celular. Use a câmera 📷 ao lado.",
                    Toast.LENGTH_LONG).show();
        }
    }

    // Foto da galeria decodificada reduzida fora da tela
    // principal (executor; app Java, sem biblioteca nova):
    // arquivo grande nao estoura memoria nem trava a tela.
    private void handleSupportGalleryPhoto(String uid, Uri uri) {
        THUMB_EXECUTOR.execute(() -> {
            Bitmap photo = null;
            try {
                android.graphics.BitmapFactory.Options bounds =
                        new android.graphics.BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (java.io.InputStream in = getContentResolver()
                        .openInputStream(uri)) {
                    if (in != null) {
                        android.graphics.BitmapFactory
                                .decodeStream(in, null, bounds);
                    }
                }
                int sample = 1;
                while (Math.max(bounds.outWidth, bounds.outHeight)
                        / sample > 960) {
                    sample *= 2;
                }
                android.graphics.BitmapFactory.Options options =
                        new android.graphics.BitmapFactory.Options();
                options.inSampleSize = sample;
                try (java.io.InputStream in = getContentResolver()
                        .openInputStream(uri)) {
                    if (in != null) {
                        photo = android.graphics.BitmapFactory
                                .decodeStream(in, null, options);
                    }
                }
            } catch (Exception ignored) { }
            if (photo != null) {
                try (java.io.InputStream in = getContentResolver()
                        .openInputStream(uri)) {
                    if (in != null) {
                        android.media.ExifInterface exif =
                                new android.media.ExifInterface(in);
                        int orientation = exif.getAttributeInt(
                                android.media.ExifInterface
                                        .TAG_ORIENTATION,
                                android.media.ExifInterface
                                        .ORIENTATION_NORMAL);
                        int degrees = orientation
                                == android.media.ExifInterface
                                        .ORIENTATION_ROTATE_90 ? 90
                                : orientation
                                == android.media.ExifInterface
                                        .ORIENTATION_ROTATE_180 ? 180
                                : orientation
                                == android.media.ExifInterface
                                        .ORIENTATION_ROTATE_270
                                        ? 270 : 0;
                        if (degrees != 0) {
                            android.graphics.Matrix matrix =
                                    new android.graphics.Matrix();
                            matrix.postRotate(degrees);
                            photo = Bitmap.createBitmap(photo, 0, 0,
                                    photo.getWidth(),
                                    photo.getHeight(), matrix, true);
                        }
                    }
                } catch (Exception ignored) { }
            }
            final Bitmap decoded = photo;
            runOnUiThread(() -> {
                if (decoded == null) {
                    Toast.makeText(this, "Não consegui abrir "
                            + "essa foto. Escolha outra da "
                            + "galeria 🖼.", Toast.LENGTH_LONG).show();
                    return;
                }
                handler.postDelayed(() ->
                        confirmSupportPhoto(uid, decoded, false,
                                "🖼 Foto da galeria"), 300);
            });
        });
    }

    // Tela de captura visível: prévia ao vivo, trocar frente/trás,
    // tirar foto ou cancelar. Sem acesso oculto, sem galeria.
    private void openSupportPhotoCapture(String uid) {
        if (supportPhotoPreview != null
                || (supportPhotoDialog != null
                        && supportPhotoDialog.isShowing())) {
            return;
        }
        // Prévia abrindo logo abaixo da barra: teclado sai da
        // frente para a câmera aparecer inteira na conversa.
        try {
            InputMethodManager imm = (InputMethodManager)
                    getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && getCurrentFocus() != null) {
                imm.hideSoftInputFromWindow(
                        getCurrentFocus().getWindowToken(), 0);
            }
        } catch (Exception ignored) { }
        supportPhotoUid = uid;
        supportPhotoFrontCamera = true;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(12));
        box.addView(text("📷 Foto para o suporte", "#111111", 20, true));
        supportPhotoFacingView = text(
                "Câmera da frente. Só você está vendo agora 🔒",
                "#333333", 15, false);
        box.addView(supportPhotoFacingView);
        supportPhotoPreview = new TextureView(this);
        supportPhotoPreview.setBackgroundColor(Color.BLACK);
        LinearLayout.LayoutParams previewParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(380));
        previewParams.setMargins(0, dp(10), 0, dp(10));
        supportPhotoPreview.setLayoutParams(previewParams);
        box.addView(supportPhotoPreview);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button switchButton = button("🔄 Trocar câmera", false);
        switchButton.setLayoutParams(new LinearLayout.LayoutParams(
                0, dp(56), 1));
        switchButton.setOnClickListener(v -> switchSupportCamera());
        row.addView(switchButton);
        Button shotButton = button("📸 Tirar foto", true);
        LinearLayout.LayoutParams shotParams =
                new LinearLayout.LayoutParams(0, dp(56), 1);
        shotParams.setMargins(dp(8), 0, 0, 0);
        shotButton.setLayoutParams(shotParams);
        shotButton.setOnClickListener(v -> captureSupportPhoto());
        row.addView(shotButton);
        box.addView(row);
        Button cancelButton = button("Cancelar", false);
        cancelButton.setOnClickListener(v -> {
            closeSupportPhotoCapture();
            Toast.makeText(this,
                    "Foto cancelada. Nada foi enviado.",
                    Toast.LENGTH_SHORT).show();
        });
        box.addView(cancelButton);
        if (supportPhotoInlineBox != null
                && supportPhotoInlineBox.getParent() != null
                && "support".equals(section)) {
            // Integrada na conversa, logo abaixo da barra de
            // escrever (Marco). Fechar/sair/minimizar desliga a
            // câmera igual ao diálogo (closeSupportPhotoCapture).
            supportPhotoInlineBox.removeAllViews();
            supportPhotoInlineBox.addView(box);
            supportPhotoInlineBox.setVisibility(View.VISIBLE);
            scrollConversationToEnd();
        } else {
            supportPhotoDialog = new AlertDialog.Builder(this)
                    .setView(box)
                    .setCancelable(true)
                    .setOnCancelListener(d -> closeSupportCamera())
                    .setOnDismissListener(d -> closeSupportCamera())
                    .create();
            supportPhotoDialog.show();
        }
        if (supportPhotoPreview.isAvailable()) {
            openSupportCamera();
        } else {
            supportPhotoPreview.setSurfaceTextureListener(
                    new TextureView.SurfaceTextureListener() {
                        @Override public void onSurfaceTextureAvailable(
                                SurfaceTexture surface, int w, int h) {
                            openSupportCamera();
                        }
                        @Override public void onSurfaceTextureSizeChanged(
                                SurfaceTexture surface, int w, int h) { }
                        @Override public boolean onSurfaceTextureDestroyed(
                                SurfaceTexture surface) {
                            closeSupportCamera();
                            return true;
                        }
                        @Override public void onSurfaceTextureUpdated(
                                SurfaceTexture surface) { }
                    });
        }
    }

    // [frente, trás] — qualquer um pode vir vazio se o aparelho
    // não tiver aquela câmera.
    private String[] supportCameraIds() {
        String front = "";
        String back = "";
        try {
            CameraManager manager = (CameraManager)
                    getSystemService(Context.CAMERA_SERVICE);
            if (manager != null) {
                for (String id : manager.getCameraIdList()) {
                    Integer facing = manager
                            .getCameraCharacteristics(id)
                            .get(CameraCharacteristics.LENS_FACING);
                    if (facing != null && facing
                            == CameraCharacteristics.LENS_FACING_FRONT
                            && front.isEmpty()) {
                        front = id;
                    } else if (facing != null && facing
                            == CameraCharacteristics.LENS_FACING_BACK
                            && back.isEmpty()) {
                        back = id;
                    }
                }
            }
        } catch (Exception ignored) { }
        return new String[]{front, back};
    }

    private void openSupportCamera() {
        closeSupportCameraDevice();
        if (supportPhotoPreview == null) return;
        if (checkSelfPermission(Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Sem permissão de câmera, "
                    + "nenhuma foto foi tirada.",
                    Toast.LENGTH_LONG).show();
            closeSupportPhotoCapture();
            return;
        }
        String[] ids = supportCameraIds();
        String chosen = supportPhotoFrontCamera ? ids[0] : ids[1];
        if (chosen.isEmpty()) {
            chosen = supportPhotoFrontCamera ? ids[1] : ids[0];
            if (!chosen.isEmpty()) {
                supportPhotoFrontCamera = !supportPhotoFrontCamera;
            }
        }
        if (chosen.isEmpty()) {
            Toast.makeText(this,
                    "Não encontrei câmera neste celular.",
                    Toast.LENGTH_LONG).show();
            closeSupportPhotoCapture();
            return;
        }
        if (supportPhotoFacingView != null) {
            supportPhotoFacingView.setText(supportPhotoFrontCamera
                    ? "Câmera da frente ligada. Só você está vendo agora 🔒"
                    : "Câmera de trás ligada. Só você está vendo agora 🔒");
        }
        final int gen = ++supportCameraGen;
        try {
            supportCameraThread = new HandlerThread("support-photo");
            supportCameraThread.start();
            supportCameraHandler =
                    new Handler(supportCameraThread.getLooper());
            CameraManager manager = (CameraManager)
                    getSystemService(Context.CAMERA_SERVICE);
            manager.openCamera(chosen,
                    new CameraDevice.StateCallback() {
                        @Override public void onOpened(CameraDevice device) {
                            // Fechou/trocou/minimizou enquanto abria:
                            // esta câmera não é mais a da tela.
                            if (gen != supportCameraGen
                                    || supportPhotoPreview == null) {
                                device.close();
                                return;
                            }
                            supportCamera = device;
                            startSupportPreview(gen);
                        }
                        @Override public void onDisconnected(
                                CameraDevice device) {
                            device.close();
                            if (supportCamera == device) {
                                supportCamera = null;
                            }
                        }
                        @Override public void onError(CameraDevice device,
                                                      int error) {
                            device.close();
                            if (supportCamera == device) {
                                supportCamera = null;
                            }
                            runOnUiThread(() -> Toast.makeText(
                                    MainActivity.this,
                                    "Não consegui abrir a câmera. "
                                            + "Tente de novo.",
                                    Toast.LENGTH_LONG).show());
                        }
                    }, supportCameraHandler);
        } catch (Exception e) {
            // Falhou ao abrir: solta thread/câmera na hora, sem
            // deixar nada preso atrás da tela.
            closeSupportCameraDevice();
            Toast.makeText(this, "Não consegui abrir a câmera. "
                    + "Tente de novo.", Toast.LENGTH_LONG).show();
        }
    }

    private void startSupportPreview(final int gen) {
        try {
            if (supportPhotoPreview == null || supportCamera == null) {
                return;
            }
            SurfaceTexture texture =
                    supportPhotoPreview.getSurfaceTexture();
            if (texture == null) return;
            texture.setDefaultBufferSize(1280, 720);
            Surface surface = new Surface(texture);
            supportPreviewSurface = surface;
            CaptureRequest.Builder builder = supportCamera
                    .createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            builder.addTarget(surface);
            supportCamera.createCaptureSession(
                    Collections.singletonList(surface),
                    new CameraCaptureSession.StateCallback() {
                        @Override public void onConfigured(
                                CameraCaptureSession session) {
                            if (gen != supportCameraGen
                                    || supportPhotoPreview == null) {
                                session.close();
                                return;
                            }
                            supportCameraSession = session;
                            try {
                                builder.set(
                                        CaptureRequest.CONTROL_AF_MODE,
                                        CaptureRequest
                                                .CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                session.setRepeatingRequest(
                                        builder.build(), null,
                                        supportCameraHandler);
                            } catch (Exception ignored) { }
                        }
                        @Override public void onConfigureFailed(
                                CameraCaptureSession session) {
                            runOnUiThread(() -> Toast.makeText(
                                    MainActivity.this,
                                    "Não consegui mostrar a câmera. "
                                            + "Tente de novo.",
                                    Toast.LENGTH_LONG).show());
                        }
                    }, supportCameraHandler);
        } catch (Exception ignored) { }
    }

    private void switchSupportCamera() {
        String[] ids = supportCameraIds();
        if (ids[0].isEmpty() || ids[1].isEmpty()) {
            Toast.makeText(this,
                    "Este celular só tem uma câmera para usar aqui.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        supportPhotoFrontCamera = !supportPhotoFrontCamera;
        openSupportCamera();
    }

    private void closeSupportCameraDevice() {
        // Invalida abertura/configuração ainda a caminho.
        supportCameraGen++;
        try {
            if (supportCameraSession != null) {
                supportCameraSession.close();
            }
        } catch (Exception ignored) { }
        supportCameraSession = null;
        try {
            if (supportCamera != null) supportCamera.close();
        } catch (Exception ignored) { }
        supportCamera = null;
        if (supportPreviewSurface != null) {
            try { supportPreviewSurface.release(); }
            catch (Exception ignored) { }
            supportPreviewSurface = null;
        }
        if (supportCameraThread != null) {
            supportCameraThread.quitSafely();
        }
        supportCameraThread = null;
        supportCameraHandler = null;
    }

    private void closeSupportCamera() {
        closeSupportCameraDevice();
    }

    private void closeSupportPhotoCapture() {
        if (supportPhotoDialog != null && supportPhotoDialog.isShowing()) {
            supportPhotoDialog.dismiss();
        }
        supportPhotoDialog = null;
        if (supportPhotoInlineBox != null) {
            supportPhotoInlineBox.removeAllViews();
            supportPhotoInlineBox.setVisibility(View.GONE);
        }
        supportPhotoPreview = null;
        supportPhotoFacingView = null;
        closeSupportCamera();
    }

    private void captureSupportPhoto() {
        Bitmap shot = null;
        try {
            if (supportPhotoPreview != null) {
                int w = Math.max(2, supportPhotoPreview.getWidth());
                int h = Math.max(2, supportPhotoPreview.getHeight());
                float scale = Math.min(1f, 960f / Math.max(w, h));
                shot = supportPhotoPreview.getBitmap(
                        Math.max(2, Math.round(w * scale)),
                        Math.max(2, Math.round(h * scale)));
            }
        } catch (Exception ignored) { }
        if (shot == null) {
            Toast.makeText(this, "Não consegui tirar a foto. "
                    + "Espere a câmera aparecer e tente de novo.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        final String uid = supportPhotoUid;
        final boolean front = supportPhotoFrontCamera;
        final Bitmap captured = shot;
        closeSupportPhotoCapture();
        confirmSupportPhoto(uid, captured, front);
    }

    // A pessoa vê a própria foto e só envia se confirmar.
    private void confirmSupportPhoto(String uid, Bitmap photo,
                                     boolean front) {
        confirmSupportPhoto(uid, photo, front, "📷 Foto do rosto");
    }

    private void confirmSupportPhoto(String uid, Bitmap photo,
                                     boolean front, String label) {
        ImageView image = new ImageView(this);
        image.setImageBitmap(photo);
        image.setAdjustViewBounds(true);
        image.setMaxHeight(dp(420));
        image.setPadding(dp(16), dp(8), dp(16), dp(8));
        new AlertDialog.Builder(this)
                .setTitle("📷 Enviar esta foto ao Marco?")
                .setMessage("Ela vai só para o Marco no Apoio e "
                        + "não é publicada.")
                .setView(image)
                .setPositiveButton("Enviar ao Marco", (d, w) ->
                        sendSupportPhoto(uid, photo, front, label))
                .setNeutralButton("Trocar foto", (d, w) -> {
                    if (label.startsWith("🖼")) {
                        launchSupportGallery(uid);
                    } else {
                        launchSupportSystemCamera(uid);
                    }
                })
                .setNegativeButton("Cancelar", (d, w) ->
                        Toast.makeText(this,
                                "Foto cancelada. Nada foi enviado.",
                                Toast.LENGTH_SHORT).show())
                .show();
    }

    private void sendSupportPhoto(String uid, Bitmap photo,
                                  boolean front, String label) {
        if (supportPhotoSending) return;
        supportPhotoSending = true;
        if (supportStatusView != null) {
            supportStatusView.setText("Enviando foto ao suporte…");
        }
        new Thread(() -> {
            String base64 = encodeSupportPhoto(photo);
            runOnUiThread(() -> {
                if (base64 == null || base64.isEmpty()) {
                    supportPhotoSending = false;
                    Toast.makeText(this, "Foto grande demais para "
                            + "enviar agora. Tire outra, com menos "
                            + "detalhe atrás.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                Map<String, Object> msg = new HashMap<>();
                fillSupportIdentity(msg, uid, VideoStore.prefs(this));
                msg.put("type", "photo");
                msg.put("text", label);
                msg.put("photoBase64", base64);
                msg.put("photoMime", "image/jpeg");
                msg.put("cameraFacing", front ? "front" : "back");
                sendSupportMediaMessage(uid, msg, label,
                        () -> supportPhotoSending = false,
                        () -> supportPhotoSending = false);
            });
        }).start();
    }

    // JPEG reduzido até caber com folga num documento do Firestore
    // (limite de 1 MB): base64 de no máximo ~650 mil caracteres.
    private String encodeSupportPhoto(Bitmap photo) {
        try {
            int[] sides = {960, 720, 540};
            int[] qualities = {80, 65, 50, 40};
            for (int maxSide : sides) {
                Bitmap scaled = photo;
                int w = photo.getWidth();
                int h = photo.getHeight();
                if (Math.max(w, h) > maxSide) {
                    float scale = (float) maxSide / Math.max(w, h);
                    scaled = Bitmap.createScaledBitmap(photo,
                            Math.max(2, Math.round(w * scale)),
                            Math.max(2, Math.round(h * scale)), true);
                }
                for (int quality : qualities) {
                    java.io.ByteArrayOutputStream out =
                            new java.io.ByteArrayOutputStream();
                    scaled.compress(Bitmap.CompressFormat.JPEG,
                            quality, out);
                    String encoded = android.util.Base64
                            .encodeToString(out.toByteArray(),
                                    android.util.Base64.NO_WRAP);
                    if (encoded.length() <= 650_000) return encoded;
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    // Áudio do suporte igual ao do bate-papo: AAC 16 kbps, até
    // 60 s, base64 no documento. Toque no 🎙 grava, toque de novo
    // termina, setinha laranja ↑ envia.
    private void toggleSupportRecording(String uid, TextView status) {
        if (supportRecorder != null) {
            stopSupportRecording(status);
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            supportAudioPendingUid = uid;
            requestPermissions(new String[]{
                    Manifest.permission.RECORD_AUDIO}, REQ_SUPPORT_MIC);
            return;
        }
        startSupportRecording(uid, status);
    }

    private void startSupportRecording(String uid, TextView status) {
        if (supportRecorder != null) return;
        try {
            supportAudioFile = new java.io.File(getCacheDir(),
                    "support_audio_" + System.currentTimeMillis()
                            + ".m4a");
            supportRecorder = new MediaRecorder();
            supportRecorder.setAudioSource(
                    MediaRecorder.AudioSource.MIC);
            supportRecorder.setOutputFormat(
                    MediaRecorder.OutputFormat.MPEG_4);
            supportRecorder.setAudioEncoder(
                    MediaRecorder.AudioEncoder.AAC);
            supportRecorder.setAudioEncodingBitRate(16000);
            supportRecorder.setAudioSamplingRate(16000);
            supportRecorder.setMaxDuration(60000);
            supportRecorder.setOutputFile(
                    supportAudioFile.getAbsolutePath());
            supportRecorder.setOnInfoListener((recorder, what, extra) -> {
                if (what == MediaRecorder
                        .MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    runOnUiThread(() -> stopSupportRecording(status));
                }
            });
            supportRecorder.prepare();
            supportRecorder.start();
            supportAudioStartedAt = System.currentTimeMillis();
            supportAudioReady = false;
            if (supportMicButton != null) {
                supportMicButton.setText("⏹");
            }
            status.setText("🎙 Gravando… toque no ⏹ para terminar. "
                    + "O áudio vai só para o Marco no Apoio.");
        } catch (Exception e) {
            // Solta o microfone mesmo se falhar ao começar.
            if (supportRecorder != null) {
                try { supportRecorder.release(); }
                catch (Exception ignored) { }
                supportRecorder = null;
            }
            Toast.makeText(this, "Não consegui gravar o áudio "
                    + "neste aparelho.", Toast.LENGTH_LONG).show();
        }
    }

    private void stopSupportRecording(TextView status) {
        if (supportRecorder == null) return;
        supportAudioDurationMs = System.currentTimeMillis()
                - supportAudioStartedAt;
        try {
            supportRecorder.stop();
        } catch (Exception ignored) { }
        try {
            supportRecorder.release();
        } catch (Exception ignored) { }
        supportRecorder = null;
        if (supportMicButton != null) supportMicButton.setText("🎙");
        if (supportAudioDurationMs < 700 || supportAudioFile == null
                || !supportAudioFile.isFile()
                || supportAudioFile.length() == 0) {
            supportAudioReady = false;
            status.setText("Áudio muito curto. Toque no 🎙 e fale "
                    + "um pouco mais.");
            return;
        }
        supportAudioReady = true;
        long seconds = Math.max(1, supportAudioDurationMs / 1000);
        status.setText("🎧 Áudio gravado (" + seconds + "s) — aperte "
                + "a setinha laranja ↑ para enviar ao Marco, ou "
                + "toque no 🎙 para gravar outro.");
    }

    private void cancelSupportRecording() {
        if (supportRecorder != null) {
            try {
                supportRecorder.stop();
            } catch (Exception ignored) { }
            try {
                supportRecorder.release();
            } catch (Exception ignored) { }
            supportRecorder = null;
        }
        supportAudioReady = false;
        if (supportMicButton != null) supportMicButton.setText("🎙");
    }

    private void sendSupportAudio(String uid, TextView status,
                                  View sendArrow) {
        status.setText("Enviando áudio ao suporte…");
        final java.io.File file = supportAudioFile;
        final long duration = supportAudioDurationMs;
        new Thread(() -> {
            String base64 = "";
            try {
                byte[] bytes = java.nio.file.Files.readAllBytes(
                        file.toPath());
                if (bytes.length <= 500_000) {
                    base64 = android.util.Base64.encodeToString(
                            bytes, android.util.Base64.NO_WRAP);
                }
            } catch (Exception ignored) { }
            final String audioData = base64;
            runOnUiThread(() -> {
                sendArrow.setEnabled(true);
                if (audioData.isEmpty()) {
                    status.setText("Áudio grande demais (máximo 60 "
                            + "segundos). Grave um mais curto.");
                    return;
                }
                long seconds = Math.max(1, duration / 1000);
                Map<String, Object> msg = new HashMap<>();
                fillSupportIdentity(msg, uid, VideoStore.prefs(this));
                msg.put("type", "audio");
                msg.put("text", "🎧 Áudio (" + seconds + "s)");
                msg.put("audioBase64", audioData);
                msg.put("audioMime", "audio/mp4");
                msg.put("audioDurationMs", duration);
                sendSupportMediaMessage(uid, msg,
                        "🎧 Áudio (" + seconds + "s)",
                        () -> {
                            supportAudioReady = false;
                            try {
                                if (file != null) file.delete();
                            } catch (Exception ignored) { }
                        },
                        () -> status.setText("Não consegui enviar o "
                                + "áudio agora. Ele ficou gravado: "
                                + "aperte a setinha ↑ de novo."));
            });
        }).start();
    }

    private void playSupportAudio(String audioBase64) {
        if (audioBase64 == null || audioBase64.isEmpty()) {
            Toast.makeText(this, "Áudio ainda não chegou inteiro.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(() -> {
            try {
                byte[] bytes = android.util.Base64.decode(audioBase64,
                        android.util.Base64.DEFAULT);
                java.io.File file = new java.io.File(getCacheDir(),
                        "support_play_"
                                + System.currentTimeMillis() + ".m4a");
                java.io.FileOutputStream out =
                        new java.io.FileOutputStream(file);
                out.write(bytes);
                out.close();
                runOnUiThread(() -> {
                    try {
                        if (localPlayer != null) localPlayer.release();
                        localPlayer = new MediaPlayer();
                        final MediaPlayer player = localPlayer;
                        player.setDataSource(file.getAbsolutePath());
                        // Terminou/errou: solta o tocador e apaga o
                        // arquivo temporário (não acumula no cache).
                        player.setOnCompletionListener(done -> {
                            if (localPlayer == player) {
                                localPlayer = null;
                            }
                            try { player.release(); }
                            catch (Exception ignored) { }
                            try { file.delete(); }
                            catch (Exception ignored) { }
                        });
                        player.setOnErrorListener((mp, what, extra) -> {
                            if (localPlayer == player) {
                                localPlayer = null;
                            }
                            try { player.release(); }
                            catch (Exception ignored) { }
                            try { file.delete(); }
                            catch (Exception ignored) { }
                            return true;
                        });
                        player.prepare();
                        player.start();
                    } catch (Exception e) {
                        Toast.makeText(this,
                                "Não consegui tocar este áudio.",
                                Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception ignored) { }
        }).start();
    }

    // Pedido de ajuda com a tela: cria support_sessions/{uid} para a
    // central ver. O usuário confirma ("Sim, pode ver a minha tela") e
    // pode parar quando quiser. A transmissão de vídeo da tela
    // (MediaProjection) ainda não está ligada nesta versão: a central
    // mostra "aguardando" e o Marco orienta pelo chat.
    private void requestScreenHelp(String uid) {
        SharedPreferences prefs = VideoStore.prefs(this);
        Map<String, Object> session = new HashMap<>();
        session.put("uid", uid);
        session.put("userName", prefs.getString("profile_name", ""));
        session.put("status", "requested");
        session.put("consent", "no");
        session.put("streamUrl", "");
        session.put("createdAt", FieldValue.serverTimestamp());
        FirebaseBackend.firestore().collection("support_sessions").document(uid)
                .set(session, SetOptions.merge())
                .addOnSuccessListener(ignored -> new AlertDialog.Builder(this)
                        .setTitle("🖥️ Ajuda com a tela")
                        .setMessage("Pedido enviado ao suporte! Quando o Marco "
                                + "pedir para ver sua tela, confirme aqui.\n\n"
                                + "Nesta versão a imagem da tela ainda não é "
                                + "transmitida: o Marco te orienta pelo chat "
                                + "enquanto isso.")
                        .setPositiveButton("Sim, pode ver a minha tela", (d, w) ->
                                FirebaseBackend.firestore()
                                        .collection("support_sessions").document(uid)
                                        .update("consent", "yes", "status", "sharing")
                                        .addOnSuccessListener(x -> Toast.makeText(this,
                                                "Você permitiu a ajuda com a tela. "
                                                        + "Pode parar quando quiser.",
                                                Toast.LENGTH_LONG).show()))
                        .setNegativeButton("Agora não", null)
                        .show())
                .addOnFailureListener(e -> Toast.makeText(this,
                        "Não consegui pedir ajuda agora. Tente de novo.",
                        Toast.LENGTH_LONG).show());
    }

    private void endScreenHelp(String uid) {
        FirebaseBackend.firestore().collection("support_sessions").document(uid)
                .update("consent", "no", "status", "ended")
                .addOnSuccessListener(ignored -> Toast.makeText(this,
                        "Ajuda com a tela parada.", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> Toast.makeText(this,
                        "Não consegui parar agora. Tente de novo.",
                        Toast.LENGTH_SHORT).show());
    }

    private void downloadAudioOnly(VideoStore.VideoItem video) {
        if (!video.own && !video.allowAudioDownload) {
            Toast.makeText(this, "O dono deste vídeo não permitiu baixar "
                    + "nem o áudio. Direitos respeitados.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, "💿 Extraindo só o áudio do vídeo…",
                Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String result;
            try {
                result = extractAudioToDownloads(video);
            } catch (Exception e) {
                result = null;
            }
            String message = result == null
                    ? "Não consegui extrair o áudio deste vídeo neste aparelho."
                    : "Áudio baixado: " + result;
            runOnUiThread(() -> Toast.makeText(this, message,
                    Toast.LENGTH_LONG).show());
        }).start();
    }

    private String extractAudioToDownloads(VideoStore.VideoItem video)
            throws Exception {
        // Copia o vídeo para cache, extrai a trilha de áudio com
        // MediaExtractor/MediaMuxer e salva .m4a em Downloads.
        File source = new File(getCacheDir(), "audio-source.mp4");
        try (InputStream input = video.uri == null || video.uri.isEmpty()
                ? getResources().openRawResource(R.raw.mv_example)
                : getContentResolver().openInputStream(Uri.parse(video.uri));
             OutputStream output = new FileOutputStream(source)) {
            if (input == null) return null;
            copy(input, output);
        }
        MediaExtractor extractor = new MediaExtractor();
        extractor.setDataSource(source.getAbsolutePath());
        int audioTrack = -1;
        MediaFormat audioFormat = null;
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            MediaFormat format = extractor.getTrackFormat(i);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) {
                audioTrack = i;
                audioFormat = format;
                break;
            }
        }
        if (audioTrack < 0) {
            extractor.release();
            return null;
        }
        extractor.selectTrack(audioTrack);
        File audioFile = new File(getCacheDir(), "audio-extraido.m4a");
        MediaMuxer muxer = new MediaMuxer(audioFile.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int muxerTrack = muxer.addTrack(audioFormat);
        muxer.start();
        java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocate(512 * 1024);
        android.media.MediaCodec.BufferInfo info =
                new android.media.MediaCodec.BufferInfo();
        while (true) {
            int size = extractor.readSampleData(buffer, 0);
            if (size < 0) break;
            info.offset = 0;
            info.size = size;
            info.presentationTimeUs = extractor.getSampleTime();
            info.flags = extractor.getSampleFlags();
            muxer.writeSampleData(muxerTrack, buffer, info);
            extractor.advance();
        }
        muxer.stop();
        muxer.release();
        extractor.release();
        String safeTitle = displayTitle(video)
                .replaceAll("[^A-Za-z0-9 _-]", "").trim();
        if (safeTitle.isEmpty()) safeTitle = "via-laxia-audio";
        String fileName = safeTitle + "-audio-"
                + System.currentTimeMillis() + ".m4a";
        try (InputStream input = new java.io.FileInputStream(audioFile)) {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, "audio/mp4");
                values.put(MediaStore.Downloads.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/Via Láxia");
                Uri target = getContentResolver().insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (target == null) return null;
                try (OutputStream output =
                             getContentResolver().openOutputStream(target)) {
                    if (output == null) return null;
                    copy(input, output);
                }
                return "Downloads/Via Láxia/" + fileName;
            }
            File dir = new File(getExternalFilesDir(
                    Environment.DIRECTORY_DOWNLOADS), "Via Láxia");
            if (!dir.exists() && !dir.mkdirs()) return null;
            File target = new File(dir, fileName);
            try (OutputStream output = new FileOutputStream(target)) {
                copy(input, output);
            }
            return target.getAbsolutePath();
        }
    }

    private void downloadVideo(VideoStore.VideoItem video) {
        if (!video.own && !video.allowDownload && !video.allowVideoOnlyDownload) {
            Toast.makeText(this, "O dono deste vídeo não permitiu baixar.", Toast.LENGTH_LONG).show();
            return;
        }
        // Vídeo de exemplo liberado: baixa o arquivo de exemplo gerado pelo MV.
        // Vídeo real de outra pessoa só baixa quando o dono permite (acima).
        new Thread(() -> {
            String result;
            try {
                result = copyVideoToDownloads(video);
            } catch (Exception e) {
                result = null;
            }
            String message = result == null
                    ? "Não consegui baixar este vídeo neste aparelho."
                    : "Vídeo baixado: " + result;
            runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
        }).start();
    }

    private String copyVideoToDownloads(VideoStore.VideoItem video) throws Exception {
        String safeTitle = displayTitle(video).replaceAll("[^A-Za-z0-9 _-]", "").trim();
        if (safeTitle.isEmpty()) safeTitle = "mv-video";
        String fileName = safeTitle + "-" + System.currentTimeMillis() + ".mp4";
        try (InputStream input = video.uri == null || video.uri.isEmpty()
                ? getResources().openRawResource(R.raw.mv_example)
                : getContentResolver().openInputStream(Uri.parse(video.uri))) {
            if (input == null) return null;
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, "video/mp4");
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Via Láxia");
                Uri target = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (target == null) return null;
                try (OutputStream output = getContentResolver().openOutputStream(target)) {
                    if (output == null) return null;
                    copy(input, output);
                }
                return "Downloads/Via Láxia/" + fileName;
            }
            File dir = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Via Láxia");
            if (!dir.exists() && !dir.mkdirs()) return null;
            File target = new File(dir, fileName);
            try (OutputStream output = new FileOutputStream(target)) {
                copy(input, output);
            }
            return target.getAbsolutePath();
        }
    }

    private void copy(InputStream input, OutputStream output) throws Exception {
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        output.flush();
    }

    private void pauseCurrentVideo() {
        watermarkGen++;
        if (watermarkCycle != null) {
            handler.removeCallbacks(watermarkCycle);
            watermarkCycle = null;
        }
        if (watermarkView != null) {
            watermarkView.animate().cancel();
            watermarkView = null;
        }
        if (coverAnimator != null) {
            coverAnimator.cancel();
            coverAnimator = null;
        }
        if (coverFloatAnimator != null) {
            coverFloatAnimator.cancel();
            coverFloatAnimator = null;
        }
        if (currentVideoView != null) {
            try {
                currentVideoView.stopPlayback();
            } catch (Exception ignored) {
            }
            currentVideoView = null;
        }
        releaseCurrentExo();
        multiEngineRouter.release();
        if (currentYoutubeWebView != null) {
            try {
                // Pausa de verdade (sem som fora da tela) e guarda a
                // WebView no pool para a volta/troca ser instantânea.
                currentYoutubeWebView.evaluateJavascript(
                        "var v=document.querySelector('video');"
                        + "if(v){v.pause();v.muted=true;}", null);
                currentYoutubeWebView.onPause();
                if (currentYoutubeWebView.getParent() instanceof ViewGroup) {
                    ((ViewGroup) currentYoutubeWebView.getParent())
                            .removeView(currentYoutubeWebView);
                }
            } catch (Exception ignored) {
            }
            currentYoutubeWebView = null;
            currentYoutubeId = "";
        }
    }

    private String timeAgo(long createdAt) {
        if (createdAt <= 0) return "agora";
        long diff = Math.max(0, System.currentTimeMillis() - createdAt);
        long minutes = diff / 60000L;
        if (minutes < 1) return "agora";
        if (minutes < 60) return minutes + " min atrás";
        long hours = minutes / 60L;
        if (hours < 24) return hours + "h atrás";
        long days = hours / 24L;
        return days == 1 ? "1 dia atrás" : days + " dias atrás";
    }

    private String formatCount(int value) {
        if (value < 1000) return String.valueOf(value);
        if (value < 1000000) return String.format(Locale.ROOT, "%.1f mil", value / 1000.0).replace(".0", "");
        return String.format(Locale.ROOT, "%.1f mi", value / 1000000.0).replace(".0", "");
    }

    // Músicas no lugar do Jogo: músicas e vídeos com foto publicados.
    private void showMusic() {
        addTitle("🎵 Músicas");
        addText("Músicas e vídeos com foto publicados no Via Láxia. "
                + "Toque no + e escolha Publicar música / vídeo com foto.",
                "#CFCFD8", 16);
        List<VideoStore.VideoItem> music = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (VideoStore.VideoItem video : buildCatalogForFeed()) {
            if (!seen.add(video.id) || video.draft) continue;
            String haystack = (displayTitle(video) + " " + video.caption + " "
                    + video.category).toLowerCase(Locale.ROOT);
            if ("Músicas".equals(video.category)
                    || haystack.contains("música") || haystack.contains("musica")
                    || haystack.contains("forró") || haystack.contains("forro")
                    || haystack.contains("teclado") || haystack.contains("piseiro")
                    || haystack.contains("arrocha") || haystack.contains("sertanejo")
                    || haystack.contains("toquinho")) {
                music.add(video);
            }
            if (music.size() >= 30) break;
        }
        if (music.isEmpty()) {
            addText("Nenhuma música publicada ainda. Toque no + azul e publique "
                    + "a primeira música ou vídeo com foto.", "#CFCFD8", 16);
            return;
        }
        for (VideoStore.VideoItem video : music) addProfileVideo(video);
    }

    // Jogos aleatórios dentro da plataforma (topo, perto da lupa):
    // passatempos simples, sem aposta e sem dinheiro.
    private void showGame() {
        addTitle("🎲 Jogos");
        addText("Passatempos simples dentro do Via Láxia, para todas as idades. "
                + "Sem aposta, sem dinheiro e sem prêmio.", "#CFCFD8", 16);

        LinearLayout city = card();
        city.addView(text("🏙️ Siti Marcoteoflo", "#FFFFFF", 20, true));
        city.addView(text("Jogo de cidade inspirado em Teófilo Otoni: atalho "
                + "preparado aqui dentro. O jogo completo é aplicativo separado "
                + "em construção; quando estiver pronto, este botão abre ele.",
                "#CFCFD8", 16, false));
        Button cityButton = button("Abrir Siti Marcoteoflo (preparado)", true);
        cityButton.setOnClickListener(v -> Toast.makeText(this,
                "Siti Marcoteoflo ainda está em construção como aplicativo "
                        + "separado. O atalho fica aqui no Via Láxia.",
                Toast.LENGTH_LONG).show());
        city.addView(cityButton);
        content.addView(city);

        gameHubButton("🐍 Cobrinha", "Coma as maçãs e cresça sem bater.",
                v -> showSnakeGame());
        gameHubButton("🁢 Dominó", "Encaixe a pedra na ponta igual.",
                v -> showDominoGame());
        gameHubButton("🃏 Baralho", "A próxima carta é maior ou menor?",
                v -> showCardsGame());
        gameHubButton("🎯 Toque no alvo", "Toque no alvo o máximo em 30 segundos.",
                v -> showTargetGame());
        gameHubButton("🎲 Jogo aleatório", "Deixa o Via Láxia escolher um passatempo.",
                v -> {
                    int pick = new Random().nextInt(4);
                    if (pick == 0) showSnakeGame();
                    else if (pick == 1) showDominoGame();
                    else if (pick == 2) showCardsGame();
                    else showTargetGame();
                });
    }

    private void gameHubButton(String title, String body,
                               View.OnClickListener listener) {
        LinearLayout card = card();
        card.addView(text(title, "#FFFFFF", 20, true));
        card.addView(text(body, "#CFCFD8", 16, false));
        Button open = button("Jogar", false);
        open.setOnClickListener(listener);
        card.addView(open);
        content.addView(card);
    }

    // Cobrinha simples em grade de texto.
    private void showSnakeGame() {
        content.removeAllViews();
        addTitle("🐍 Cobrinha");
        addText("Use as setinhas para comer a maçã 🍎 e crescer. Sem aposta.",
                "#CFCFD8", 16);
        final int size = 12;
        final List<int[]> snake = new ArrayList<>();
        snake.add(new int[]{6, 6});
        snake.add(new int[]{5, 6});
        snake.add(new int[]{4, 6});
        final int[] food = {9, 6};
        final int[] dir = {1, 0};
        final boolean[] running = {false};
        final int[] score = {0};
        TextView board = text("", "#7FFFD4", 20, true);
        board.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        board.setPadding(0, dp(14), 0, dp(8));
        content.addView(board);
        TextView scoreView = text("Pontos: 0", "#FFFFFF", 18, true);
        content.addView(scoreView);
        Runnable draw = () -> {
            StringBuilder grid = new StringBuilder();
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    boolean head = snake.get(0)[0] == x && snake.get(0)[1] == y;
                    boolean body = false;
                    for (int i = 1; i < snake.size(); i++) {
                        if (snake.get(i)[0] == x && snake.get(i)[1] == y) body = true;
                    }
                    grid.append(head ? "🐍" : body ? "🟩"
                            : (food[0] == x && food[1] == y ? "🍎" : "⬛"));
                }
                grid.append('\n');
            }
            board.setText(grid.toString());
            scoreView.setText("Pontos: " + score[0]);
        };
        draw.run();
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        Button up = button("⬆", false);
        up.setOnClickListener(v -> { if (dir[1] != 1) { dir[0] = 0; dir[1] = -1; } });
        row1.addView(up);
        content.addView(row1);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        Button left = button("⬅", false);
        left.setOnClickListener(v -> { if (dir[0] != 1) { dir[0] = -1; dir[1] = 0; } });
        Button down = button("⬇", false);
        down.setOnClickListener(v -> { if (dir[1] != -1) { dir[0] = 0; dir[1] = 1; } });
        Button right = button("➡", false);
        right.setOnClickListener(v -> { if (dir[0] != -1) { dir[0] = 1; dir[1] = 0; } });
        row2.addView(left);
        row2.addView(down);
        row2.addView(right);
        content.addView(row2);
        Button start = button("Começar cobrinha", true);
        content.addView(start);
        Button back = button("Voltar aos jogos", false);
        back.setOnClickListener(v -> { stopGame(); show("game"); });
        content.addView(back);
        start.setOnClickListener(v -> {
            stopGame();
            running[0] = true;
            gameRunning = true;
            start.setText("Jogando...");
            gameTicker = new Runnable() {
                @Override public void run() {
                    if (!running[0] || !gameRunning) return;
                    int[] head = {snake.get(0)[0] + dir[0], snake.get(0)[1] + dir[1]};
                    boolean hitWall = head[0] < 0 || head[1] < 0
                            || head[0] >= size || head[1] >= size;
                    boolean hitBody = false;
                    for (int[] part : snake) {
                        if (part[0] == head[0] && part[1] == head[1]) hitBody = true;
                    }
                    if (hitWall || hitBody) {
                        running[0] = false;
                        gameRunning = false;
                        start.setText("Jogar de novo");
                        Toast.makeText(MainActivity.this,
                                "Fim da cobrinha! Pontos: " + score[0],
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    snake.add(0, head);
                    if (head[0] == food[0] && head[1] == food[1]) {
                        score[0] += 10;
                        Random random = new Random();
                        food[0] = random.nextInt(size);
                        food[1] = random.nextInt(size);
                    } else {
                        snake.remove(snake.size() - 1);
                    }
                    draw.run();
                    handler.postDelayed(this, 420);
                }
            };
            handler.postDelayed(gameTicker, 420);
        });
    }

    // Dominó simples: encaixar pedra em ponta igual.
    private void showDominoGame() {
        content.removeAllViews();
        addTitle("🁢 Dominó");
        addText("Toque numa pedra sua que encaixe numa das pontas da mesa. "
                + "Sem encaixe, compre uma pedra. Sem aposta.", "#CFCFD8", 16);
        Random random = new Random();
        final int[] ends = {random.nextInt(7), random.nextInt(7)};
        final List<int[]> hand = new ArrayList<>();
        for (int i = 0; i < 5; i++) hand.add(new int[]{random.nextInt(7), random.nextInt(7)});
        TextView table = text("", "#FFFFFF", 20, true);
        table.setPadding(0, dp(14), 0, dp(8));
        content.addView(table);
        LinearLayout handBox = new LinearLayout(this);
        handBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(handBox);
        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            table.setText("Mesa:  [" + ends[0] + " ··· " + ends[1] + "]"
                    + "\nSuas pedras: " + hand.size());
            handBox.removeAllViews();
            if (hand.isEmpty()) {
                handBox.addView(text("🏆 Você baixou todas as pedras. Parabéns!",
                        "#7FFFD4", 19, true));
                return;
            }
            for (int i = 0; i < hand.size(); i++) {
                int[] tile = hand.get(i);
                Button tileButton = button("[ " + tile[0] + " | " + tile[1] + " ]", false);
                tileButton.setOnClickListener(v -> {
                    if (tile[0] == ends[0]) ends[0] = tile[1];
                    else if (tile[1] == ends[0]) ends[0] = tile[0];
                    else if (tile[0] == ends[1]) ends[1] = tile[1];
                    else if (tile[1] == ends[1]) ends[1] = tile[0];
                    else {
                        Toast.makeText(this, "Essa pedra não encaixa. "
                                + "Compre uma pedra.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    hand.remove(tile);
                    render[0].run();
                });
                handBox.addView(tileButton);
            }
        };
        render[0].run();
        Button drawTile = button("Comprar pedra", true);
        drawTile.setOnClickListener(v -> {
            hand.add(new int[]{random.nextInt(7), random.nextInt(7)});
            render[0].run();
        });
        content.addView(drawTile);
        Button back = button("Voltar aos jogos", false);
        back.setOnClickListener(v -> show("game"));
        content.addView(back);
    }

    // Baralho simples: maior ou menor.
    private void showCardsGame() {
        content.removeAllViews();
        addTitle("🃏 Baralho");
        addText("A próxima carta é maior ou menor? Acerte e some pontos. "
                + "Sem aposta e sem dinheiro.", "#CFCFD8", 16);
        String[] ranks = {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10",
                "J", "Q", "K"};
        String[] suits = {"♠", "♥", "♦", "♣"};
        Random random = new Random();
        final int[] current = {random.nextInt(13)};
        final int[] score = {0};
        TextView cardView = text("", "#FFFFFF", 54, true);
        cardView.setGravity(Gravity.CENTER);
        cardView.setPadding(0, dp(22), 0, dp(10));
        content.addView(cardView);
        TextView scoreView = text("Pontos: 0", "#7FFFD4", 19, true);
        scoreView.setGravity(Gravity.CENTER);
        content.addView(scoreView);
        Runnable draw = () -> cardView.setText(
                ranks[current[0]] + suits[random.nextInt(4)]);
        draw.run();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button higher = button("Maior ⬆", true);
        Button lower = button("Menor ⬇", false);
        row.addView(higher);
        row.addView(lower);
        content.addView(row);
        View.OnClickListener guess = v -> {
            boolean saidHigher = v == higher;
            int next = random.nextInt(13);
            boolean correct = next == current[0]
                    || (saidHigher && next > current[0])
                    || (!saidHigher && next < current[0]);
            score[0] += correct ? 10 : 0;
            current[0] = next;
            draw.run();
            scoreView.setText("Pontos: " + score[0]
                    + (correct ? "  ·  acertou! 🎉" : "  ·  errou, tenta de novo"));
        };
        higher.setOnClickListener(guess);
        lower.setOnClickListener(guess);
        Button back = button("Voltar aos jogos", false);
        back.setOnClickListener(v -> show("game"));
        content.addView(back);
    }

    private void showTargetGame() {
        addTitle("🎯 Toque no alvo");
        addText("Toque no alvo vermelho o máximo de vezes em 30 segundos. Jogo simples local, sem aposta e sem prêmio.", "#CFCFD8", 16);

        TextView score = text("Pontos: 0  ·  Tempo: 30", "#7FFFD4", 20, true);
        score.setPadding(0, dp(16), 0, dp(10));
        content.addView(score);

        FrameLayout arena = new FrameLayout(this);
        arena.setBackgroundResource(R.drawable.bg_video_placeholder);
        LinearLayout.LayoutParams arenaParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(430));
        arenaParams.topMargin = dp(8);
        arena.setLayoutParams(arenaParams);
        content.addView(arena);

        TextView target = text("◎", "#FFFFFF", 42, true);
        target.setGravity(Gravity.CENTER);
        target.setBackgroundResource(R.drawable.bg_plus);
        FrameLayout.LayoutParams targetParams = new FrameLayout.LayoutParams(dp(72), dp(72));
        target.setLayoutParams(targetParams);
        arena.addView(target);

        int best = VideoStore.prefs(this).getInt("game_best", 0);
        TextView bestView = text("Recorde neste aparelho: " + best, "#CFCFD8", 16, false);
        bestView.setPadding(0, dp(12), 0, 0);
        content.addView(bestView);

        Button start = button("Começar jogo", true);
        content.addView(start);
        Random random = new Random();

        Runnable moveTarget = () -> {
            int maxX = Math.max(1, arena.getWidth() - dp(72));
            int maxY = Math.max(1, arena.getHeight() - dp(72));
            target.setX(random.nextInt(maxX));
            target.setY(random.nextInt(maxY));
        };
        arena.post(moveTarget);

        target.setOnClickListener(v -> {
            if (!gameRunning) return;
            gameScore++;
            score.setText("Pontos: " + gameScore + "  ·  Tempo: " + gameSeconds);
            moveTarget.run();
        });

        start.setOnClickListener(v -> {
            stopGame();
            gameRunning = true;
            gameScore = 0;
            gameSeconds = 30;
            start.setText("Jogando...");
            score.setText("Pontos: 0  ·  Tempo: 30");
            moveTarget.run();
            gameTicker = new Runnable() {
                @Override
                public void run() {
                    if (!gameRunning) return;
                    gameSeconds--;
                    score.setText("Pontos: " + gameScore + "  ·  Tempo: " + Math.max(0, gameSeconds));
                    if (gameSeconds <= 0) {
                        gameRunning = false;
                        start.setText("Jogar de novo");
                        int oldBest = VideoStore.prefs(MainActivity.this).getInt("game_best", 0);
                        if (gameScore > oldBest) {
                            VideoStore.prefs(MainActivity.this).edit().putInt("game_best", gameScore).apply();
                            bestView.setText("Novo recorde neste aparelho: " + gameScore);
                        }
                        Toast.makeText(MainActivity.this, "Fim do jogo! Você fez " + gameScore + " pontos.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    handler.postDelayed(this, 1000);
                }
            };
            handler.postDelayed(gameTicker, 1000);
        });
    }

    private void stopGame() {
        gameRunning = false;
        if (gameTicker != null) handler.removeCallbacks(gameTicker);
        gameTicker = null;
    }


    // Novo seguidor quase em tempo real: escuta users/{meuUid}/followers
    // enquanto o aplicativo está aberto, separado por conta. Ao trocar de
    // conta, o listener troca junto; aviso novo vira notificação + toast.
    private void startFollowersListener() {
        if (!AccountSync.isSignedIn()) return;
        String myUid = AccountSync.currentUid();
        if (myUid.equals(followersListenerUid) && followersListener != null) return;
        if (followersListener != null) followersListener.remove();
        followersListenerUid = myUid;
        myFollowersMessage = "";
        followersListener = RealFollows.listenMyFollowers(
                new RealFollows.FollowersCallback() {
                    @Override public void onResult(List<RealFollows.Follower> followers) {
                        if (!myUid.equals(AccountSync.currentUid())
                                || !myUid.equals(followersListenerUid)) return;
                        myFollowers = followers;
                        myFollowersMessage = "";
                        realFollowerCount = followers.size();
                        realCountsUid = myUid;
                        String seenKey = "followers_seen_" + myUid;
                        SharedPreferences prefs = VideoStore.prefs(MainActivity.this);
                        boolean firstTime = !prefs.contains(seenKey);
                        Set<String> seen = new java.util.LinkedHashSet<>();
                        String stored = prefs.getString(seenKey, "");
                        if (!stored.isEmpty()) {
                            for (String uid : stored.split(",")) seen.add(uid);
                        }
                        List<RealFollows.Follower> fresh = new ArrayList<>();
                        for (RealFollows.Follower follower : followers) {
                            if (!seen.contains(follower.uid)) fresh.add(follower);
                            seen.add(follower.uid);
                        }
                        java.util.List<String> cappedFollowers =
                                new ArrayList<>(seen);
                        if (cappedFollowers.size() > 500) {
                            cappedFollowers = cappedFollowers.subList(
                                    cappedFollowers.size() - 500,
                                    cappedFollowers.size());
                        }
                        String followersSeenValue =
                                String.join(",", cappedFollowers);
                        if (!followersSeenValue.equals(stored)) {
                            prefs.edit().putString(seenKey,
                                    followersSeenValue).apply();
                        }
                        if (!firstTime) {
                            for (RealFollows.Follower follower : fresh) {
                                PublicProfileSearch.findByUid(follower.uid,
                                        new PublicProfileSearch.Callback() {
                                            @Override public void onResult(
                                                    List<PublicProfileSearch.PublicProfile> profiles) {
                                                String name = profiles.isEmpty()
                                                        ? "Uma conta do Via Láxia"
                                                        : profiles.get(0).displayName
                                                                + " (@" + profiles.get(0).username + ")";
                                                String notice = name + " começou a seguir você.";
                                                VideoStore.addNotification(
                                                        MainActivity.this, notice);
                                                setUnreadBadge(true);
                                                Toast.makeText(MainActivity.this, notice,
                                                        Toast.LENGTH_LONG).show();
                                                if ("messages".equals(section)) show("messages");
                                            }
                                            @Override public void onError(String message) {
                                                String notice =
                                                        "Uma conta do Via Láxia começou a seguir você.";
                                                VideoStore.addNotification(
                                                        MainActivity.this, notice);
                                                setUnreadBadge(true);
                                                Toast.makeText(MainActivity.this, notice,
                                                        Toast.LENGTH_LONG).show();
                                            }
                                        });
                            }
                        }
                        if ("messages".equals(section) && followersBox != null) {
                            renderMyFollowers(followersBox);
                        }
                    }

                    @Override public void onError(String message) {
                        if (!myUid.equals(AccountSync.currentUid())) return;
                        myFollowersMessage = message;
                        if ("messages".equals(section) && followersBox != null) {
                            renderMyFollowers(followersBox);
                        }
                    }
                });
    }

    private void renderMyFollowers(LinearLayout box) {
        box.removeAllViews();
        if (!myFollowersMessage.isEmpty()) {
            box.addView(text(myFollowersMessage, "#FF8A80", 16, false));
            return;
        }
        if (myFollowers.isEmpty()) {
            box.addView(text("Nenhum seguidor real ainda. Quando alguém seguir você, "
                    + "o aviso aparece aqui quase na mesma hora.", "#CFCFD8", 16, false));
            return;
        }
        for (RealFollows.Follower follower : myFollowers) {
            PublicProfileSearch.PublicProfile profile =
                    conversationProfiles.get(follower.uid);
            String name = profile == null || profile.displayName.isEmpty()
                    ? "Conta Via Láxia" : profile.displayName;
            String username = profile == null ? "" : profile.username;
            LinearLayout card = card();
            card.addView(text("👥 " + name
                    + (username.isEmpty() ? "" : "  @" + username)
                    + " começou a seguir você.", "#FFFFFF", 17, true));
            card.setOnClickListener(v -> PublicProfileSearch.findByUid(follower.uid,
                    new PublicProfileSearch.Callback() {
                        @Override public void onResult(
                                List<PublicProfileSearch.PublicProfile> profiles) {
                            if (!profiles.isEmpty()) {
                                openRemoteProfile(profiles.get(0), "messages");
                            }
                        }
                        @Override public void onError(String message) {
                            Toast.makeText(MainActivity.this, message,
                                    Toast.LENGTH_LONG).show();
                        }
                    }));
            box.addView(card);
            if (profile == null && !conversationProfiles.containsKey(follower.uid)) {
                conversationProfiles.put(follower.uid, null);
                PublicProfileSearch.findByUid(follower.uid,
                        new PublicProfileSearch.Callback() {
                            @Override public void onResult(
                                    List<PublicProfileSearch.PublicProfile> profiles) {
                                if (!profiles.isEmpty()) {
                                    conversationProfiles.put(follower.uid, profiles.get(0));
                                }
                                if ("messages".equals(section) && followersBox != null) {
                                    renderMyFollowers(followersBox);
                                }
                            }
                            @Override public void onError(String message) {}
                        });
            }
        }
    }

    // Vídeo em análise libera em até 1 minuto sem bloqueio conhecido.
    private void scheduleVideoRelease() {
        // 0.47.62 (ANR): um agendamento so, sem reconstruir a
        // tela e sem furar o cache de videos a cada volta ao app.
        if (videoReleaseRunnable != null) {
            handler.removeCallbacks(videoReleaseRunnable);
        }
        videoReleaseRunnable = () -> {
            videoReleaseRunnable = null;
            RemoteVideos.registerPendingLocal(this);
            refreshRemoteVideos();
        };
        handler.postDelayed(videoReleaseRunnable, 62_000L);
    }

    private void setLocalFollowingKeys(String name, String username, String uid,
                                       boolean following) {
        VideoStore.setFollowing(this, name, following);
        if (username != null && !username.isEmpty()) {
            VideoStore.setFollowing(this, "@" + username, following);
        }
        if (uid != null && !uid.isEmpty()) {
            VideoStore.setFollowing(this, "uid:" + uid, following);
        }
    }

    private void showMessages() {
        boolean signedIn = AccountSync.isSignedIn();
        addTitle("💬 MV Chat");
        // Abas: Conversas | Status | Chamadas, sino de notificações e lápis.
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(0, dp(8), 0, dp(4));
        int notifTotal = msgUnreadCount + notifUnreadCount;
        tabs.addView(messagesTabButton("💬 Conversas", "chat"));
        tabs.addView(messagesTabButton("◉ Status", "status"));
        tabs.addView(messagesTabButton("📞 Chamadas", "calls"));
        TextView bell = text("🔔" + (notifTotal > 0
                ? (notifTotal > 99 ? "99+" : String.valueOf(notifTotal)) : ""),
                "#FFFFFF", 20, true);
        bell.setGravity(Gravity.CENTER);
        bell.setBackgroundResource(R.drawable.bg_plus);
        LinearLayout.LayoutParams bellParams = new LinearLayout.LayoutParams(
                dp(54), dp(54));
        bellParams.setMargins(dp(4), 0, dp(4), 0);
        bell.setLayoutParams(bellParams);
        bell.setOnClickListener(v -> {
            messagesTab = "notifications";
            show("messages");
        });
        tabs.addView(bell);
        // Quadradinho com lápis: pesquisar pessoa para mandar mensagem,
        // mesmo se ela nunca mandou mensagem antes.
        TextView pencil = text("✏️", "#FFFFFF", 24, true);
        pencil.setGravity(Gravity.CENTER);
        pencil.setBackgroundResource(R.drawable.bg_plus);
        LinearLayout.LayoutParams pencilParams = new LinearLayout.LayoutParams(
                dp(54), dp(54));
        pencilParams.setMargins(dp(4), 0, dp(4), 0);
        pencil.setLayoutParams(pencilParams);
        pencil.setOnClickListener(v -> showMessageSearch());
        tabs.addView(pencil);
        content.addView(tabs);
        if ("notifications".equals(messagesTab)) {
            clearNotificationBadge();
            showNotificationsTab(signedIn);
            addChatBottomBar();
            return;
        }
        if ("status".equals(messagesTab)) {
            showStatusTab(signedIn);
            addChatBottomBar();
            return;
        }
        if ("calls".equals(messagesTab)) {
            showCallsTab(signedIn);
            addChatBottomBar();
            return;
        }
        // Fileira de fotos das pessoas (conversas recentes).
        if (signedIn && !realConversations.isEmpty()) {
            HorizontalScrollView peopleScroll = new HorizontalScrollView(this);
            peopleScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout peopleRow = new LinearLayout(this);
            peopleRow.setOrientation(LinearLayout.HORIZONTAL);
            peopleRow.setPadding(0, dp(10), 0, dp(4));
            for (RealMessages.Conversation conversation : realConversations) {
                PublicProfileSearch.PublicProfile profile =
                        conversationProfiles.get(conversation.otherUid);
                String personName = profile == null
                        || profile.displayName.isEmpty()
                        ? "Conta" : profile.displayName;
                boolean onlineNow = profile != null && Presence.isOnline(
                        profile.online, profile.lastSeenAt);
                LinearLayout person = new LinearLayout(this);
                person.setOrientation(LinearLayout.VERTICAL);
                person.setGravity(Gravity.CENTER_HORIZONTAL);
                person.setPadding(dp(6), 0, dp(6), 0);
                person.addView(genericAvatarView(personName, "", dp(58), 24,
                        onlineNow));
                TextView personLabel = text(personName.split(" ")[0],
                        "#FFFFFF", 13, false);
                personLabel.setGravity(Gravity.CENTER);
                person.addView(personLabel);
                String personUsername = profile == null ? "" : profile.username;
                person.setOnClickListener(v -> {
                    conversationOwner = personName;
                    conversationUid = conversation.otherUid;
                    conversationUsername = personUsername;
                    conversationReturn = "messages";
                    show("conversation");
                });
                peopleRow.addView(person);
            }
            peopleScroll.addView(peopleRow);
            content.addView(peopleScroll);
        }
        markConversationsSeen();
        addText(signedIn
                ? "Pessoas que mandaram mensagem para você. Toque numa conversa para abrir; "
                        + "mensagem nova aparece aqui e dentro da conversa."
                : "Entre na sua conta para ver conversas reais.", "#CFCFD8", 16);

        addSectionTitle("Bate-papo");
        LinearLayout realBox = new LinearLayout(this);
        realBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(realBox);
        if (!signedIn) {
            realBox.addView(text("Sem login, nenhuma conversa real aparece.",
                    "#CFCFD8", 16, false));
        } else {
            realBox.addView(text("Carregando suas conversas...", "#CFCFD8", 16, false));
            startConversationListListener(realBox);
        }
        showChatExtra();
        addChatBottomBar();
    }

    // Barra de baixo do MV Chat: Conversas, Status, Chamadas, Configurações.
    private void addChatBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundResource(R.drawable.bg_card);
        bar.setPadding(dp(6), dp(8), dp(6), dp(8));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barParams.topMargin = dp(16);
        bar.setLayoutParams(barParams);
        String[][] items = {{"💬", "Conversas", "chat"}, {"◉", "Status", "status"},
                {"📞", "Chamadas", "calls"}, {"⚙️", "Configurações", "settings"}};
        for (String[] item : items) {
            boolean selected = item[2].equals(messagesTab);
            TextView cell = text(item[0] + "\n" + item[1],
                    selected ? "#22C55E" : "#CFCFD8", 13, selected);
            cell.setGravity(Gravity.CENTER);
            cell.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            cell.setOnClickListener(v -> {
                if ("settings".equals(item[2])) show("settings");
                else {
                    messagesTab = item[2];
                    show("messages");
                }
            });
            bar.addView(cell);
        }
        content.addView(bar);
    }

    private void showStatusTab(boolean signedIn) {
        addSectionTitle("Status");
        LinearLayout mine = new LinearLayout(this);
        mine.setOrientation(LinearLayout.HORIZONTAL);
        mine.setGravity(Gravity.CENTER_VERTICAL);
        mine.setBackgroundResource(R.drawable.bg_card);
        mine.setPadding(dp(12), dp(12), dp(12), dp(12));
        mine.addView(genericAvatarView(VideoStore.prefs(this).getString("profile_name", "Meu perfil"), "", dp(58), 24));
        LinearLayout mineTexts = new LinearLayout(this);
        mineTexts.setOrientation(LinearLayout.VERTICAL);
        mineTexts.setPadding(dp(12), 0, 0, 0);
        mineTexts.addView(text("Meu status", "#FFFFFF", 18, true));
        mineTexts.addView(text("Toque para adicionar um status",
                "#CFCFD8", 15, false));
        mine.addView(mineTexts);
        mine.setOnClickListener(v -> Toast.makeText(this,
                "Status preparado: publicar status entra quando o servidor "
                        + "de status estiver ligado. Nada foi publicado ainda.",
                Toast.LENGTH_LONG).show());
        content.addView(mine);
        if (!signedIn || realConversations.isEmpty()) {
            addText("Status das pessoas com quem você conversa aparecem aqui.",
                    "#CFCFD8", 16);
            return;
        }
        addSectionTitle("Atualizações recentes");
        for (RealMessages.Conversation conversation : realConversations) {
            PublicProfileSearch.PublicProfile profile =
                    conversationProfiles.get(conversation.otherUid);
            String name = profile == null || profile.displayName.isEmpty()
                    ? "Conta Via Láxia" : profile.displayName;
            boolean onlineNow = profile != null && Presence.isOnline(
                    profile.online, profile.lastSeenAt);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.addView(genericAvatarView(name, "", dp(58), 24, onlineNow, 100));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(12), 0, 0, 0);
            texts.addView(text(name, "#FFFFFF", 18, true));
            texts.addView(text(onlineNow ? "online agora" : "toque para conversar",
                    onlineNow ? "#22C55E" : "#CFCFD8", 15, false));
            row.addView(texts);
            String username = profile == null ? "" : profile.username;
            row.setOnClickListener(v -> {
                conversationOwner = name;
                conversationUid = conversation.otherUid;
                conversationUsername = username;
                conversationReturn = "messages";
                messagesTab = "chat";
                show("conversation");
            });
            content.addView(row);
        }
    }

    private void showCallsTab(boolean signedIn) {
        addSectionTitle("Chamadas");
        addText("Chamada de voz e vídeo preparada: a ligação real ainda não "
                + "está ligada no servidor, então nenhuma chamada é feita "
                + "por aqui ainda. Quando ligar, você chama com aviso na "
                + "tela e botão para desligar.", "#CFCFD8", 16);
        if (!signedIn || realConversations.isEmpty()) {
            addText("Pessoas com quem você conversa aparecem aqui para ligar.",
                    "#CFCFD8", 16);
            return;
        }
        for (RealMessages.Conversation conversation : realConversations) {
            PublicProfileSearch.PublicProfile profile =
                    conversationProfiles.get(conversation.otherUid);
            String name = profile == null || profile.displayName.isEmpty()
                    ? "Conta Via Láxia" : profile.displayName;
            boolean onlineNow = profile != null && Presence.isOnline(
                    profile.online, profile.lastSeenAt);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_card);
            row.setPadding(dp(12), dp(12), dp(12), dp(12));
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.topMargin = dp(10);
            row.setLayoutParams(rowParams);
            row.addView(genericAvatarView(name, "", dp(58), 24, onlineNow));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(12), 0, dp(8), 0);
            texts.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            texts.addView(text(name, "#FFFFFF", 18, true));
            texts.addView(text(onlineNow ? "online agora" : "offline",
                    onlineNow ? "#22C55E" : "#8E8E99", 15, false));
            row.addView(texts);
            TextView video = text("📹", "#22C55E", 26, true);
            video.setGravity(Gravity.CENTER);
            video.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
            video.setOnClickListener(v -> showCallPreparedDialog(name, true));
            row.addView(video);
            TextView voice = text("📞", "#22C55E", 24, true);
            voice.setGravity(Gravity.CENTER);
            voice.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
            voice.setOnClickListener(v -> showCallPreparedDialog(name, false));
            row.addView(voice);
            content.addView(row);
        }
    }

    private void showCallPreparedDialog(String name, boolean video) {
        new AlertDialog.Builder(this)
                .setTitle(video ? "📹 Chamada de vídeo" : "📞 Chamada de voz")
                .setMessage("Chamada preparada: a ligação real ainda não "
                        + "está ligada no servidor, então nenhuma chamada "
                        + "foi feita para " + name + ". Quando o servidor "
                        + "de chamadas ligar, aqui você liga com aviso na "
                        + "tela e botão para desligar.")
                .setPositiveButton("Entendi", null)
                .show();
    }

    private Button messagesTabButton(String label, String tab) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(17);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        boolean selected = tab.equals(messagesTab);
        button.setTextColor(selected ? Color.WHITE : Color.rgb(6, 35, 31));
        button.setBackgroundResource(selected
                ? R.drawable.bg_button_red : R.drawable.bg_button_aqua);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, dp(54), 1);
        params.setMargins(dp(4), 0, dp(4), 0);
        button.setLayoutParams(params);
        button.setOnClickListener(v -> {
            messagesTab = tab;
            show("messages");
        });
        return button;
    }


    // Lápis ao lado do Bate-papo: pesquisa seguidores/pessoas por nome ou
    // @ semelhante e abre a conversa, mesmo sem mensagem anterior.
    private void showMessageSearch() {
        if (!AccountSync.isSignedIn()) {
            Toast.makeText(this, "Entre na sua conta para mandar mensagem.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(8), dp(18), dp(8));
        EditText query = new EditText(this);
        query.setHint("Nome ou @ da pessoa");
        query.setSingleLine(true);
        box.addView(query);
        Button search = new Button(this);
        search.setText("Pesquisar");
        search.setAllCaps(false);
        box.addView(search);
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(results);
        box.addView(scroll);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("✏️ Nova mensagem")
                .setView(box)
                .setNegativeButton("Fechar", null)
                .show();
        Runnable runSearch = () -> {
            String text = query.getText().toString().trim();
            results.removeAllViews();
            results.addView(text("Pesquisando pessoas...", "#333333", 16, false));
            PublicProfileSearch.search(text, new PublicProfileSearch.Callback() {
                @Override public void onResult(
                        List<PublicProfileSearch.PublicProfile> profiles) {
                    results.removeAllViews();
                    if (profiles.isEmpty()) {
                        results.addView(text("Nenhuma pessoa encontrada com esse "
                                + "nome/@. Confira a escrita e tente de novo.",
                                "#333333", 16, false));
                        return;
                    }
                    for (PublicProfileSearch.PublicProfile profile : profiles) {
                        boolean isMe = profile.uid.equals(AccountSync.currentUid());
                        boolean onlineNow = Presence.isOnline(
                                profile.online, profile.lastSeenAt);
                        TextView row = text((onlineNow ? "🔵 " : "💬 ")
                                + profile.displayName
                                + (onlineNow ? "  · online" : "")
                                + "\n@" + profile.username
                                + (isMe ? "  · você" : "  · toque para conversar"),
                                "#111111", 17, true);
                        row.setPadding(0, dp(10), 0, dp(10));
                        if (!isMe) {
                            row.setOnClickListener(v -> {
                                dialog.dismiss();
                                conversationOwner = profile.displayName;
                                conversationUid = profile.uid;
                                conversationUsername = profile.username;
                                conversationReturn = "messages";
                                messagesTab = "chat";
                                show("conversation");
                            });
                        }
                        results.addView(row);
                    }
                }
                @Override public void onError(String message) {
                    results.removeAllViews();
                    results.addView(text(message, "#B00020", 16, false));
                }
            });
        };
        search.setOnClickListener(v -> runSearch.run());
        runSearch.run();
    }

    private void showNotificationsTab(boolean signedIn) {
        addSectionTitle("Novos seguidores");
        followersBox = new LinearLayout(this);
        followersBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(followersBox);
        if (!signedIn) {
            followersBox.addView(text("Entre na sua conta para ver novos seguidores.",
                    "#CFCFD8", 16, false));
        } else {
            startFollowersListener();
            renderMyFollowers(followersBox);
        }

        addSectionTitle("❤️ Curtidas, seguidores e avisos");
        for (String notification : VideoStore.notifications(this)) {
            LinearLayout card = card();
            card.addView(text("🔔 " + notification, "#FFFFFF", 16, false));
            content.addView(card);
        }

    }

    private void showChatExtra() {
        addSectionTitle("Quem você segue");
        List<String> following = new ArrayList<>();
        for (VideoStore.VideoItem video : buildFeedItems()) {
            if (!video.own && VideoStore.isFollowing(this, video.ownerName) && !following.contains(video.ownerName)) {
                following.add(video.ownerName);
            }
        }
        if (following.isEmpty()) {
            addText("Você ainda não segue ninguém. No feed, toque em Seguir na bolinha do dono do vídeo.", "#CFCFD8", 16);
        } else {
            for (String owner : following) {
                LinearLayout card = card();
                card.addView(text("● " + owner, "#FFFFFF", 18, true));
                card.addView(text("Toque para ver o perfil ou mandar mensagem.", "#CFCFD8", 15, false));
                card.setOnClickListener(v -> openPublicProfile(owner, "messages"));
                content.addView(card);
            }
        }

        List<String> conversations = VideoStore.conversationOwners(this);
        if (!conversations.isEmpty()) {
            addSectionTitle("Conversas de exemplo neste aparelho");
            addText("Estas são só dos perfis de exemplo. Conversa com conta real fica em "
                    + "\"Conversas reais\", acima.", "#8E8E99", 14);
            for (String owner : conversations) {
                List<String> messages = VideoStore.localMessages(this, owner);
                LinearLayout card = card();
                card.addView(text("💬 " + owner, "#FFFFFF", 18, true));
                card.addView(text(messages.isEmpty() ? "Toque para conversar."
                        : messages.get(messages.size() - 1), "#CFCFD8", 15, false));
                card.setOnClickListener(v -> {
                    conversationOwner = owner;
                    conversationUid = "";
                    conversationUsername = "";
                    conversationReturn = "messages";
                    show("conversation");
                });
                content.addView(card);
            }
        }
    }

    private void startConversationListListener(LinearLayout box) {
        String myUid = AccountSync.currentUid();
        stopConversationListListener();
        conversationListUid = myUid;
        realConversationsMessage = "";
        conversationListListener = RealMessages.listenConversations(
                new RealMessages.ConversationsCallback() {
                    @Override public void onResult(List<RealMessages.Conversation> list) {
                        if (!"messages".equals(section)
                                || !myUid.equals(AccountSync.currentUid())
                                || !myUid.equals(conversationListUid)) return;
                        realConversations = list;
                        realConversationsMessage = "";
                        renderRealConversations(box);
                        for (RealMessages.Conversation conversation : list) {
                            if (!conversationProfiles.containsKey(conversation.otherUid)) {
                                // Marca para não buscar o mesmo perfil várias vezes.
                                conversationProfiles.put(conversation.otherUid, null);
                                PublicProfileSearch.findByUid(conversation.otherUid,
                                        new PublicProfileSearch.Callback() {
                                            @Override public void onResult(
                                                    List<PublicProfileSearch.PublicProfile> profiles) {
                                                if (!profiles.isEmpty()) {
                                                    conversationProfiles.put(
                                                            conversation.otherUid, profiles.get(0));
                                                }
                                                if ("messages".equals(section)
                                                        && myUid.equals(AccountSync.currentUid())) {
                                                    renderRealConversations(box);
                                                }
                                            }
                                            @Override public void onError(String message) {
                                                // Mantém nome genérico; conversa continua abrindo.
                                            }
                                        });
                            }
                        }
                    }

                    @Override public void onError(String message) {
                        if (!"messages".equals(section)
                                || !myUid.equals(AccountSync.currentUid())) return;
                        realConversationsMessage = message;
                        renderRealConversations(box);
                    }
                });
    }

    private void renderRealConversations(LinearLayout box) {
        box.removeAllViews();
        if (!realConversationsMessage.isEmpty()) {
            box.addView(text(realConversationsMessage, "#FF8A80", 16, false));
            return;
        }
        if (realConversations.isEmpty()) {
            LinearLayout card = card();
            card.addView(text("Nenhuma conversa real ainda.", "#FFFFFF", 18, true));
            card.addView(text("Procure a outra conta em Adicionar amigos, abra o perfil "
                    + "dela e toque em Mensagem. A conversa aparece aqui para as duas contas.",
                    "#CFCFD8", 16, false));
            box.addView(card);
            return;
        }
        for (RealMessages.Conversation conversation : realConversations) {
            PublicProfileSearch.PublicProfile profile =
                    conversationProfiles.get(conversation.otherUid);
            String name = profile == null || profile.displayName.isEmpty()
                    ? "Conta Via Láxia" : profile.displayName;
            String username = profile == null ? "" : profile.username;
            boolean onlineNow = profile != null && Presence.isOnline(
                    profile.online, profile.lastSeenAt);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_card);
            row.setPadding(dp(12), dp(12), dp(12), dp(12));
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.setMargins(0, dp(10), 0, 0);
            row.setLayoutParams(rowParams);
            row.addView(genericAvatarView(name, "", dp(58), 24, onlineNow));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(12), 0, dp(8), 0);
            texts.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            texts.addView(text(name, "#FFFFFF", 18, true));
            TextView last = text(conversation.lastMessageText.isEmpty()
                    ? "Toque para conversar."
                    : CleanText.clean(conversation.lastMessageText),
                    "#CFCFD8", 15, false);
            last.setSingleLine(true);
            last.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(last);
            row.addView(texts);
            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            right.setGravity(Gravity.END);
            String date = conversation.updatedAt > 0
                    ? new java.text.SimpleDateFormat("dd/MM HH:mm",
                            Locale.ROOT).format(
                            new java.util.Date(conversation.updatedAt))
                    : "";
            long seenAt = VideoStore.prefs(this).getLong(
                    "conv_seen_" + AccountSync.currentUid() + "_"
                            + conversation.id, 0L);
            boolean unread = conversation.updatedAt > seenAt
                    && !conversation.lastMessageText.isEmpty();
            right.addView(text(date, unread ? "#22C55E" : "#8E8E99", 13, unread));
            if (unread) {
                TextView badge = text("1", "#FFFFFF", 13, true);
                badge.setGravity(Gravity.CENTER);
                badge.setBackgroundResource(R.drawable.bg_badge_green);
                badge.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24)));
                right.addView(badge);
            }
            row.addView(right);
            row.setOnClickListener(v -> {
                conversationOwner = name;
                conversationUid = conversation.otherUid;
                conversationUsername = username;
                conversationReturn = "messages";
                show("conversation");
            });
            box.addView(row);
        }
    }

    private void stopSupportChatListener() {
        if (supportChatListener != null) supportChatListener.remove();
        supportChatListener = null;
        supportChatSignature = "";
    }

    private void stopDiamondBalanceListeners() {
        if (diamondWalletListener != null) diamondWalletListener.remove();
        diamondWalletListener = null;
        if (giftShopBalanceListener != null) giftShopBalanceListener.remove();
        giftShopBalanceListener = null;
        if (pixPacksBalanceListener != null) pixPacksBalanceListener.remove();
        pixPacksBalanceListener = null;
    }

    private void stopVoiceSearchAnimator() {
        if (voiceSearchAnimator != null) {
            voiceSearchAnimator.cancel();
            voiceSearchAnimator = null;
        }
        if (voiceSearchMic != null) {
            voiceSearchMic.setRotation(0f);
            voiceSearchMic.setText("🎙");
            voiceSearchMic = null;
        }
    }

    private void cancelRemoteProfileRefresh() {
        if (remoteProfileRefreshRunnable != null) {
            handler.removeCallbacks(remoteProfileRefreshRunnable);
            remoteProfileRefreshRunnable = null;
        }
        if (remoteProfileRedrawRunnable != null) {
            handler.removeCallbacks(remoteProfileRedrawRunnable);
            remoteProfileRedrawRunnable = null;
        }
    }

    // Junta varios retornos do Firebase num redesenho so do
    // perfil remoto, em vez de reconstruir a tela 4 vezes.
    private void scheduleRemoteProfileRefresh(
            PublicProfileSearch.PublicProfile profile) {
        if (remoteProfileRedrawRunnable != null) {
            handler.removeCallbacks(remoteProfileRedrawRunnable);
        }
        remoteProfileRedrawRunnable = () -> {
            remoteProfileRedrawRunnable = null;
            if ("remote_profile".equals(section)
                    && selectedRemoteProfile != null
                    && profile.uid.equals(selectedRemoteProfile.uid)) {
                content.removeAllViews();
                showRemoteProfile();
            }
        };
        handler.postDelayed(remoteProfileRedrawRunnable, 250L);
    }

    private void stopConversationListener() {
        if (conversationListener != null) conversationListener.remove();
        conversationListener = null;
        conversationListenerKey = "";
        conversationRenderSignature = "";
    }

    private void stopConversationListListener() {
        if (conversationListListener != null) conversationListListener.remove();
        conversationListListener = null;
        conversationListUid = "";
    }

    private void stopConversationListeners() {
        stopConversationListener();
        stopConversationListListener();
    }

    // 0.47.61 (ANR perfil): varios avisos do Firebase chegando
    // juntos (curtidas de ate 30 videos, contagens, videos
    // proprios) reconstruiam o perfil inteiro um atras do outro
    // na tela principal. Agora juntam num redesenho so.
    private boolean profileRefreshScheduled = false;
    private long lastProfileRefreshAt = 0L;

    private void scheduleProfileRefresh() {
        if (profileRefreshScheduled) return;
        if (!"profile".equals(section)
                && !"creator".equals(section)) return;
        // 0.47.78 (ANR perfil, foto do Marco): os snapshots
        // iniciais dos ouvintes de curtidas (ate 30), contagens
        // e videos proprios chegam logo apos abrir o perfil e
        // remontavam cabecalho + grade inteira em cascata.
        // Agora no maximo um redesenho automatico a cada 20 s,
        // juntando tudo num so (sem descartar o aviso).
        long elapsed = System.currentTimeMillis()
                - lastProfileRefreshAt;
        long delay = Math.max(800L, 20_000L - elapsed);
        profileRefreshScheduled = true;
        handler.postDelayed(() -> {
            profileRefreshScheduled = false;
            lastProfileRefreshAt = System.currentTimeMillis();
            if ("profile".equals(section)) {
                content.removeAllViews();
                showProfile();
            } else if ("creator".equals(section)) {
                content.removeAllViews();
                showCreatorStats();
            }
        }, delay);
    }

    private void showProfile() {
        lastProfileRefreshAt = System.currentTimeMillis();
        if (!localProfileReady()) {
            showCompleteProfile();
            return;
        }
        SharedPreferences prefs = VideoStore.prefs(this);
        String name = prefs.getString("profile_name", "Meu perfil");
        String username = prefs.getString("profile_username", "");
        if (username.isEmpty()) username = "@" + name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "");
        if (username.equals("@")) username = "@meuperfil";
        String bio = prefs.getString("profile_bio", "");
        String instagram = prefs.getString("profile_instagram", "");
        String email = prefs.getString("profile_email", "");
        String gender = prefs.getString("profile_gender", "");
        String sign = prefs.getString("profile_sign", "");
        List<VideoStore.VideoItem> mine = new ArrayList<>(
                VideoStore.loadForAccount(this, AccountSync.currentUid(), true));
        // Vídeos desta conta que estão no Firebase voltam para o perfil
        // ao entrar com o e-mail, mesmo depois de desinstalar.
        // 0.47.58 (ANR): conjunto de ids, sem laço dentro de laço
        // sobre milhares de vídeos na tela principal.
        java.util.Set<String> mineIds = new java.util.HashSet<>();
        for (VideoStore.VideoItem local : mine) mineIds.add(local.id);
        for (VideoStore.VideoItem remote : remoteVideos) {
            if (remote.own && mineIds.add(remote.id)) mine.add(remote);
        }
        if (AccountSync.isSignedIn()) {
            String uidNow = AccountSync.currentUid();
            if (!uidNow.equals(ownVideosFetchUid)) {
                ownVideosFetchUid = uidNow;
                RemoteVideos.fetchApprovedByOwner(uidNow, new RemoteVideos.FetchCallback() {
                    @Override public void onResult(List<VideoStore.VideoItem> videos) {
                        boolean changed = false;
                        java.util.Set<String> knownIds =
                                new java.util.HashSet<>();
                        for (VideoStore.VideoItem known : remoteVideos)
                            knownIds.add(known.id);
                        for (VideoStore.VideoItem video : videos) {
                            if (knownIds.add(video.id)) {
                                remoteVideos.add(video); changed = true;
                            }
                        }
                        if (changed) scheduleProfileRefresh();
                    }
                    @Override public void onError(String message) {}
                });
            }
        }
        int published = 0;
        for (VideoStore.VideoItem video : mine) {
            if (!video.draft && !VideoStore.isPrivate(this, video.id)) published++;
        }
        String myUid = AccountSync.currentUid();
        int followers = realFollowerCount >= 0 && myUid.equals(realCountsUid)
                ? (int) Math.min(Integer.MAX_VALUE, realFollowerCount)
                : prefs.getInt("profile_followers", 0);
        int following;
        if (realFollowingCount >= 0 && myUid.equals(realCountsUid)) {
            following = (int) Math.min(Integer.MAX_VALUE, realFollowingCount);
        } else {
            // 0.47.78 (ANR perfil): so varre os milhares de
            // videos remotos para contar seguindo quando a
            // contagem real ainda nao chegou; com ela em maos,
            // a varredura era trabalho jogado fora a cada
            // abertura/redesenho do perfil.
            following = 0;
            java.util.Set<String> seenOwners = new java.util.HashSet<>();
            for (VideoStore.VideoItem video : remoteVideos) {
                if (!video.own && video.ownerName != null
                        && seenOwners.add(video.ownerName)
                        && VideoStore.isFollowing(this, video.ownerName)) {
                    following++;
                }
            }
        }
        if (AccountSync.isSignedIn() && !myUid.equals(realCountsUid)) {
            realCountsUid = myUid;
            RealFollows.counts(myUid, new RealFollows.CountCallback() {
                @Override public void onResult(long followerCount, long followingCount) {
                    realFollowerCount = followerCount;
                    realFollowingCount = followingCount;
                    if (myUid.equals(AccountSync.currentUid())) {
                        scheduleProfileRefresh();
                    }
                }
                @Override public void onError(String message) {}
            });
        }
        int likes = receivedLikesCount(mine);

        // Perfil estilo Kwai (0.47.5): foto redonda com anel verde à
        // esquerda, nome + selo + @ + bio à direita, estatísticas em 3
        // colunas, botões Editar/Compartilhar, abas e grade 3 colunas.
        // Os dados são os reais do usuário, do Firebase e do aparelho:
        // nada da imagem de exemplo do Kwai é copiado.
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, dp(16), 0, dp(8));
        TextView topName = text(name, "#FFFFFF", 24, true);
        topName.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(topName);
        // 0.47.78 (Marco): setinha de encaminhar o perfil no topo.
        TextView topShare = text("➦", "#FFFFFF", 30, true);
        topShare.setGravity(Gravity.CENTER);
        topShare.setContentDescription("Encaminhar perfil");
        topShare.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        final String topShareName = name;
        final String topShareUsername = username;
        final String topShareBio = bio;
        topShare.setOnClickListener(v -> shareProfile(
                topShareName, topShareUsername, topShareBio));
        top.addView(topShare);
        TextView topDots = text("⋮", "#FFFFFF", 34, true);
        topDots.setGravity(Gravity.CENTER);
        topDots.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(52)));
        topDots.setOnClickListener(v -> show("profile_menu"));
        top.addView(topDots);
        content.addView(top);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(10), 0, dp(6));
        FrameLayout photoFrame = new FrameLayout(this);
        photoFrame.setLayoutParams(new LinearLayout.LayoutParams(dp(118), dp(118)));
        ImageView photo = new ImageView(this);
        photo.setBackgroundResource(R.drawable.bg_avatar);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setClipToOutline(true);
        photo.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) { outline.setOval(0, 0, view.getWidth(), view.getHeight()); }
        });
        String photoUri = prefs.getString("profile_photo", "");
        if (!photoUri.isEmpty()) {
            loadPhotoAsync(photo, photoUri);
        }
        photoFrame.addView(photo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (photoUri.isEmpty()) {
            TextView initial = text(name.isEmpty() ? "M" : name.substring(0, 1).toUpperCase(Locale.ROOT), "#FFFFFF", 48, true);
            initial.setGravity(Gravity.CENTER);
            photoFrame.addView(initial, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        // Anel verde estilo Kwai ao redor da foto, por baixo da bolinha +.
        kwaiPhotoRing(photoFrame);
        // Bolinha + para adicionar/trocar a foto do perfil, por cima
        // do anel (última a entrar e com elevação maior).
        TextView addPhoto = text("＋", "#FFFFFF", 22, true);
        addPhoto.setGravity(Gravity.CENTER);
        addPhoto.setBackgroundResource(R.drawable.bg_plus);
        addPhoto.setElevation(dp(8));
        FrameLayout.LayoutParams addPhotoParams = new FrameLayout.LayoutParams(
                dp(38), dp(38), Gravity.BOTTOM | Gravity.END);
        photoFrame.addView(addPhoto, addPhotoParams);
        addPhoto.bringToFront();
        if (AccountSync.isSignedIn()) {
            View dot = onlineDot(dp(20));
            dot.setElevation(dp(8));
            photoFrame.addView(dot,
                    new FrameLayout.LayoutParams(dp(20), dp(20),
                            Gravity.BOTTOM | Gravity.START));
            dot.bringToFront();
        }
        // 0.47.78 (Marco): Negociante fofinho em cima da foto
        // do perfil. Tocar nele abre as opções de vender
        // diamantes/saque (10 = R$ 2,00; 500 = R$ 100,00).
        ImageView negociante = new ImageView(this);
        negociante.setImageResource(R.drawable.negociante);
        negociante.setScaleType(ImageView.ScaleType.CENTER_CROP);
        negociante.setClipToOutline(true);
        negociante.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        negociante.setContentDescription(
                "Negociante — vender diamantes");
        negociante.setElevation(dp(10));
        final String negocianteUid = myUid;
        negociante.setOnClickListener(
                v -> showWithdrawDialog(negocianteUid));
        FrameLayout.LayoutParams negocianteParams =
                new FrameLayout.LayoutParams(
                        dp(54), dp(54), Gravity.TOP | Gravity.END);
        photoFrame.addView(negociante, negocianteParams);
        negociante.bringToFront();
        negociante.post(() -> startNegocianteAnimation(negociante));
        photoFrame.setOnClickListener(v -> chooseProfilePhoto());
        header.addView(photoFrame);

        // 0.47.78 (Marco): ao lado da foto, Seguidores / Seguindo /
        // Curtidas com os numeros, no formato da foto de referencia.
        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        stats.setPadding(dp(8), 0, 0, 0);
        stats.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final String ownUid = myUid;
        final String ownName = name;
        stats.addView(profileStatClickable(formatCount(followers), "Seguidores",
                v -> showPeopleList(ownUid, ownName, true)));
        stats.addView(profileStatClickable(formatCount(following), "Seguindo",
                v -> showPeopleList(ownUid, ownName, false)));
        stats.addView(profileStat(formatCount(likes), "Curtidas"));
        header.addView(stats);
        content.addView(header);

        // Embaixo, sem "Distintivo": nome de identificacao sempre
        // acompanhado do numero do usuario, genero e signo.
        long memberNumber = prefs.getLong("profile_member_number", 0);
        String identification = prefs.getString(
                "profile_identification", "").trim();
        if (identification.isEmpty()) {
            identification = username.replace("@", "");
        }
        StringBuilder idLine = new StringBuilder(identification);
        if (memberNumber > 0) {
            idLine.append("  ·  nº ").append(memberNumber);
        }
        idLine.append("   ＋ ")
                .append(gender.isEmpty() ? "Gênero" : gender)
                .append("  ·  ")
                .append(sign.isEmpty() ? "Signo" : sign);
        TextView idView = text(idLine.toString(), "#CFCFD8", 16, false);
        idView.setPadding(0, dp(4), 0, 0);
        idView.setOnClickListener(v -> showEditProfile());
        content.addView(idView);
        // VIP (Alexandrita) / VIP Pro (Diamante), gravado pelo
        // servidor na compra; aqui só mostra e atualiza o cache.
        final TextView vipView = text("", "#FFD700", 16, true);
        vipView.setPadding(0, dp(4), 0, 0);
        String cachedVip = prefs.getString("profile_vip_tier", "");
        if ("vip_pro".equals(cachedVip)) {
            vipView.setText("💎 VIP Pro — entrega maior de vídeos e lives");
        } else if ("vip".equals(cachedVip)) {
            vipView.setText("💜 VIP — compras liberadas");
        }
        content.addView(vipView);
        if (AccountSync.isSignedIn()) {
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("users").document(myUid).get()
                    .addOnSuccessListener(doc -> {
                        if (vipView.getParent() == null || doc == null
                                || !doc.exists()) return;
                        String tier = doc.getString("vipTier");
                        prefs.edit().putString("profile_vip_tier",
                                tier == null ? "" : tier).apply();
                        if ("vip_pro".equals(tier)) {
                            vipView.setText("💎 VIP Pro — entrega maior de vídeos e lives");
                        } else if ("vip".equals(tier)) {
                            vipView.setText("💜 VIP — compras liberadas");
                        } else {
                            vipView.setText("");
                        }
                    });
        }
        // Sem "Adicione uma biografia...": a bio so aparece se a
        // pessoa ja tiver escrito uma.
        if (!bio.isEmpty()) {
            TextView bioView = text(bio, "#FFFFFF", 16, false);
            bioView.setMaxLines(2);
            bioView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            bioView.setPadding(0, dp(6), 0, 0);
            bioView.setOnClickListener(v -> showEditProfile());
            content.addView(bioView);
        }

        // 0.47.79 (Marco): no perfil, "Loja de diamantes" aparece
        // ACIMA do botão verde Loja normal, como botão próprio.
        // Abaixo continuam Loja (presentes) e Mochila, nessa
        // ordem. Compra na Loja (Ferrari, buquê, beijo,
        // chimarrão...) e o objeto vai direto para a Mochila.
        LinearLayout shopBackpack = new LinearLayout(this);
        shopBackpack.setOrientation(LinearLayout.VERTICAL);
        shopBackpack.setGravity(Gravity.CENTER_HORIZONTAL);
        shopBackpack.setPadding(0, dp(10), 0, dp(2));
        final String shopUid = myUid;
        Button diamondShopSquare = button("💎 Loja de diamantes", false);
        diamondShopSquare.setBackgroundResource(
                R.drawable.bg_button_light_blue);
        diamondShopSquare.setLayoutParams(new LinearLayout.LayoutParams(
                dp(220), dp(56)));
        diamondShopSquare.setOnClickListener(
                v -> show("diamond_shop"));
        shopBackpack.addView(diamondShopSquare);
        Button shopSquare = button("🛍 Loja", true);
        LinearLayout.LayoutParams shopParams =
                new LinearLayout.LayoutParams(dp(220), dp(56));
        shopParams.topMargin = dp(8);
        shopSquare.setLayoutParams(shopParams);
        shopSquare.setOnClickListener(
                v -> showGiftShop(shopUid, "presente"));
        shopBackpack.addView(shopSquare);
        Button backpackSquare = button("🎒 Mochila", false);
        LinearLayout.LayoutParams backpackParams =
                new LinearLayout.LayoutParams(dp(220), dp(56));
        backpackParams.topMargin = dp(8);
        backpackSquare.setLayoutParams(backpackParams);
        backpackSquare.setOnClickListener(
                v -> showGiftShop(shopUid, "mochila"));
        shopBackpack.addView(backpackSquare);
        // 0.47.78 (Marco): abaixo da Mochila, quantos diamantes
        // a pessoa tem = valor em reais (10 = R$ 5,00).
        // Ex.: 💎 40 = R$ 20,00. Saldo real (balance), leitura
        // assíncrona: não trava a abertura do perfil.
        TextView diamondValue = text("💎 … = R$ …",
                "#FFD700", 18, true);
        diamondValue.setGravity(Gravity.CENTER);
        diamondValue.setPadding(0, dp(8), 0, 0);
        shopBackpack.addView(diamondValue);
        DiamondStore.fetchBalance(new DiamondStore.WalletCallback() {
            @Override public void onResult(long balance, long received) {
                if (diamondValue.getParent() == null) return;
                long cents = Math.max(0L, balance) * 50L;
                diamondValue.setText("💎 " + balance + " = R$ "
                        + (cents / 100) + ","
                        + String.format(Locale.US, "%02d",
                                cents % 100));
            }
            @Override public void onError(String message) {
                if (diamondValue.getParent() != null) {
                    diamondValue.setText("💎 … = R$ …");
                }
            }
        });
        content.addView(shopBackpack);

        LinearLayout shortcuts = new LinearLayout(this);
        shortcuts.setOrientation(LinearLayout.HORIZONTAL);
        shortcuts.setPadding(0, dp(18), 0, dp(4));
        // 0.47.78 (Marco): Central do Criador e Shop ViaLaxia,
        // sem credito. A Atualizacao (setinha) fica junto para a
        // pessoa continuar recebendo as versoes novas.
        shortcuts.addView(profileShortcut("⚡\nCentral do\nCriador", v -> { creatorReturn = "profile"; show("creator"); }));
        shortcuts.addView(profileShortcut("🛍\nShop\nViaLáxia", v -> show("mv_shop")));
        shortcuts.addView(updateShortcut());
        content.addView(shortcuts);

        // 0.47.78 (Marco): Editar perfil + Adicionar amigos.
        // Encaminhar o perfil foi para a setinha do topo.
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(14), 0, dp(8));
        Button edit = profileButton("Editar perfil");
        edit.setOnClickListener(v -> showEditProfile());
        buttons.addView(edit);
        Button addFriends = profileButton("Adicionar amigos");
        addFriends.setOnClickListener(v -> show("friends"));
        buttons.addView(addFriends);
        content.addView(buttons);

        // 0.47.50 (Marco): botão verde do perfil oficial removido
        // do perfil. O acesso ao perfil oficial continua pela busca
        // ("Via Láxia").

        // Abas estilo Kwai: Publicações / Privado / Curtidos / Salvos.
        // A aba actual mantém-se ao redesenhar (não volta a "videos").
        content.addView(kwaiTabsRow(() -> showProfile()));
        List<VideoStore.VideoItem> shown = profileVideos(mine);
        if (shown.isEmpty()) {
            addText(profileEmptyMessage(), "#CFCFD8", 16);
        } else {
            addProfileGrid(shown);
        }
    }

    private LinearLayout profileStatClickable(String value, String label,
                                              View.OnClickListener listener) {
        LinearLayout box = profileStat(value, label);
        box.setOnClickListener(listener);
        return box;
    }

    private String badgeLine(int published, int likes, int followers) {
        int level = ProfileStore.badgeLevelFor(published, likes, followers);
        return "◉ Nível " + level + " · Distintivo "
                + ProfileStore.badgeNameForLevel(level);
    }

    // Lista quem segue / quem a pessoa segue, com botão Seguir em cada um:
    // Marlon abre o perfil do Marcos, vê os seguidores dele e segue também.
    private void showPeopleList(String uid, String ownerName, boolean followersList) {
        String title = followersList
                ? "Quem segue " + ownerName : "Quem " + ownerName + " segue";
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(8), dp(18), dp(8));
        box.addView(text("Carregando pessoas...", "#333333", 16, false));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(scroll)
                .setNegativeButton("Fechar", null)
                .show();
        RealFollows.FollowersCallback callback = new RealFollows.FollowersCallback() {
            @Override public void onResult(List<RealFollows.Follower> people) {
                box.removeAllViews();
                if (people.isEmpty()) {
                    box.addView(text(followersList
                            ? "Ninguém segue ainda."
                            : "Ainda não segue ninguém.", "#333333", 16, false));
                    return;
                }
                for (RealFollows.Follower person : people) {
                    LinearLayout row = new LinearLayout(MainActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(0, dp(8), 0, dp(8));
                    TextView nameView = text("Conta Via Láxia", "#111111", 17, true);
                    nameView.setLayoutParams(new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                    row.addView(nameView);
                    boolean isMe = person.uid.equals(AccountSync.currentUid());
                    Button followButton = new Button(MainActivity.this);
                    followButton.setText(isMe ? "Você" : "Seguir");
                    followButton.setAllCaps(false);
                    followButton.setTextColor(Color.WHITE);
                    followButton.setBackgroundResource(R.drawable.bg_button_pine);
                    followButton.setEnabled(!isMe);
                    row.addView(followButton);
                    box.addView(row);
                    final PublicProfileSearch.PublicProfile[] holder =
                            new PublicProfileSearch.PublicProfile[1];
                    nameView.setOnClickListener(v -> {
                        if (holder[0] != null) {
                            dialog.dismiss();
                            openRemoteProfile(holder[0], section);
                        }
                    });
                    PublicProfileSearch.findByUid(person.uid,
                            new PublicProfileSearch.Callback() {
                                @Override public void onResult(
                                        List<PublicProfileSearch.PublicProfile> profiles) {
                                    if (!profiles.isEmpty()) {
                                        holder[0] = profiles.get(0);
                                        nameView.setText(profiles.get(0).displayName
                                                + (Presence.isOnline(profiles.get(0).online,
                                                        profiles.get(0).lastSeenAt)
                                                        ? "  🔵 online" : "")
                                                + "\n@" + profiles.get(0).username);
                                    }
                                }
                                @Override public void onError(String message) {}
                            });
                    if (!isMe) {
                        RealFollows.isFollowing(person.uid,
                                new RealFollows.StateCallback() {
                                    @Override public void onResult(boolean following) {
                                        followButton.setText(following ? "Seguindo" : "Seguir");
                                    }
                                    @Override public void onError(String message) {}
                                });
                        followButton.setOnClickListener(v -> {
                            boolean next = !"Seguindo".equals(
                                    followButton.getText().toString());
                            followButton.setEnabled(false);
                            RealFollows.setFollowing(person.uid, next,
                                    new RealFollows.Callback() {
                                        @Override public void onSuccess(boolean nowFollowing) {
                                            followButton.setEnabled(true);
                                            followButton.setText(nowFollowing
                                                    ? "Seguindo" : "Seguir");
                                            if (holder[0] != null) {
                                                setLocalFollowingKeys(
                                                        holder[0].displayName,
                                                        holder[0].username,
                                                        person.uid, nowFollowing);
                                            }
                                            Toast.makeText(MainActivity.this, nowFollowing
                                                    ? "Você está seguindo esta pessoa."
                                                    : "Você deixou de seguir.",
                                                    Toast.LENGTH_SHORT).show();
                                        }
                                        @Override public void onError(String message) {
                                            followButton.setEnabled(true);
                                            Toast.makeText(MainActivity.this, message,
                                                    Toast.LENGTH_LONG).show();
                                        }
                                    });
                        });
                    }
                }
            }
            @Override public void onError(String message) {
                box.removeAllViews();
                box.addView(text(message, "#B00020", 16, false));
            }
        };
        if (followersList) RealFollows.listFollowers(uid, callback);
        else RealFollows.listFollowing(uid, callback);
    }

    private LinearLayout profileStat(String value, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView number = text(value, "#FFFFFF", 25, true);
        number.setGravity(Gravity.CENTER);
        TextView name = text(label, "#CFCFD8", 15, false);
        name.setGravity(Gravity.CENTER);
        box.addView(number);
        box.addView(name);
        return box;
    }

    // Setinha de atualizar com bolinha vermelha logo em cima dela
    // quando há atualização nova; sem atualização, sem bolinha.
    // Tocar continua abrindo a mesma conferência de sempre.
    private FrameLayout updateShortcut() {
        FrameLayout frame = new FrameLayout(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(92), 1);
        params.setMargins(dp(4), 0, dp(4), 0);
        frame.setLayoutParams(params);
        TextView view = profileShortcut("⬇\nAtualização", "#00E5C7",
                v -> checkForUpdate());
        view.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        frame.addView(view);
        View dot = new View(this);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.parseColor("#FF1744"));
        circle.setStroke(dp(2), Color.WHITE);
        dot.setBackground(circle);
        FrameLayout.LayoutParams dotParams =
                new FrameLayout.LayoutParams(dp(14), dp(14));
        dotParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        dotParams.topMargin = dp(4);
        dot.setLayoutParams(dotParams);
        dot.setVisibility(updateAvailable ? View.VISIBLE : View.GONE);
        frame.addView(dot);
        updateDotView = dot;
        frame.setOnClickListener(v -> checkForUpdate());
        return frame;
    }

    private TextView profileShortcut(String label, View.OnClickListener listener) {
        return profileShortcut(label, "#FFFFFF", listener);
    }

    private TextView profileShortcut(String label, String color,
                                     View.OnClickListener listener) {
        TextView view = text(label, color, 16, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(4), dp(12), dp(4), dp(12));
        view.setBackgroundResource(R.drawable.bg_card);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(92), 1);
        params.setMargins(dp(4), 0, dp(4), 0);
        view.setLayoutParams(params);
        view.setOnClickListener(listener);
        return view;
    }

    private Button profileButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(17);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(Color.WHITE);
        // Botão Seguir verde-pinho; os outros do perfil seguem o cartão.
        button.setBackgroundResource(
                "Seguir".equals(label) || "Seguindo".equals(label)
                        ? R.drawable.bg_button_pine : R.drawable.bg_card);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(58), 1);
        params.setMargins(dp(4), 0, dp(4), 0);
        button.setLayoutParams(params);
        return button;
    }

    private LinearLayout profileTabButton(String label, String tab) {
        return profileTabButton(label, tab, () -> showProfile());
    }

    private LinearLayout profileTabButton(String label, String tab, Runnable refresh) {
        boolean selected = tab.equals(profileTab);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView view = text(label, selected ? "#FFFFFF" : "#8E8E99", 22, selected);
        view.setGravity(Gravity.CENTER);
        view.setPadding(0, dp(10), 0, dp(8));
        box.addView(view);
        View underline = new View(this);
        underline.setBackgroundColor(selected ? Color.parseColor("#FF5722") : Color.TRANSPARENT);
        underline.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));
        box.addView(underline);
        box.setOnClickListener(v -> {
            profileTab = tab;
            content.removeAllViews();
            refresh.run();
        });
        return box;
    }

    // Linha de abas estilo Kwai: Publicações / Privado / Curtidos / Salvos.
    private LinearLayout kwaiTabsRow(Runnable refresh) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(12), 0, dp(2));
        row.addView(profileTabButton("▦", "videos", refresh));
        row.addView(profileTabButton("🔒", "private", refresh));
        row.addView(profileTabButton("♡", "liked", refresh));
        row.addView(profileTabButton("🔖", "saved", refresh));
        return row;
    }

    private String profileEmptyMessage() {
        if ("private".equals(profileTab)) return "Nenhum vídeo privado ou rascunho.";
        if ("liked".equals(profileTab)) return "Você ainda não curtiu nenhum vídeo.";
        if ("saved".equals(profileTab)) return "Nenhum vídeo salvo ainda.";
        return "Nenhum vídeo publicado nesta conta ainda. Vídeos de "
                + "outra conta ficam guardados nela e voltam quando você "
                + "entrar nela de novo. Toque no + para publicar.";
    }

    // Vídeos do perfil de outra pessoa na aba actual.
    private List<VideoStore.VideoItem> remoteProfileVideos() {
        List<VideoStore.VideoItem> result = new ArrayList<>();
        if ("videos".equals(profileTab)) {
            result.addAll(selectedRemoteVideos);
        } else if ("liked".equals(profileTab)) {
            for (VideoStore.VideoItem video : selectedRemoteVideos) {
                if (VideoStore.isLiked(this, video.id)) result.add(video);
            }
        } else if ("saved".equals(profileTab)) {
            for (VideoStore.VideoItem video : selectedRemoteVideos) {
                if (VideoStore.isSaved(this, video.id)) result.add(video);
            }
        }
        return result;
    }

    private List<VideoStore.VideoItem> profileVideos(List<VideoStore.VideoItem> mine) {
        List<VideoStore.VideoItem> result = new ArrayList<>();
        if ("videos".equals(profileTab)) {
            for (VideoStore.VideoItem video : mine) if (!video.draft && !VideoStore.isPrivate(this, video.id)) result.add(video);
        } else if ("private".equals(profileTab)) {
            for (VideoStore.VideoItem video : mine) if (video.draft || VideoStore.isPrivate(this, video.id)) result.add(video);
        } else if ("liked".equals(profileTab)
                || "saved".equals(profileTab)) {
            // 0.47.61 (ANR): sem reconstruir/intercalar o feed
            // inteiro so para achar curtidos/salvos.
            boolean likedTab = "liked".equals(profileTab);
            java.util.Set<String> seenIds = new java.util.HashSet<>();
            for (VideoStore.VideoItem video : buildCatalogForFeed()) {
                if (!seenIds.add(video.id) || video.draft) continue;
                if (isBrokenFeedVideo(video)) continue;
                if (shouldHideCached(video)) continue;
                boolean match = likedTab
                        ? VideoStore.isLiked(this, video.id)
                        : VideoStore.isSaved(this, video.id);
                if (match) result.add(video);
                if (result.size() >= 60) break;
            }
        }
        return result;
    }


    // ---- 0.47.28/0.47.30: Perfil oficial Via Láxia (somente leitura) ----
    // Vitrine oficial com os vídeos tocáveis do compartimento
    // embutido (1.885) + os que já estão no aparelho/Firebase.
    // Usuário entra, vê, toca, curte, comenta, baixa e
    // compartilha pelas funções que já existem. NÃO edita nome,
    // foto nem bio, NÃO apaga vídeo: não há nenhum botão de
    // edição aqui — somente leitura para todos. A autoria real
    // de cada vídeo continua visível ao assistir. Arquivos de
    // vídeo inteiros não são embutidos (seriam GBs): a grade
    // carrega miniaturas leves em páginas e o vídeo toca por
    // streaming com a pré-carga do feed, miniatura sempre
    // visível e indisponível pulando sozinho.
    // Vídeo novo que chega do Firebase entra também no perfil
    // oficial (tocável, sem quebrado/webm/sem URL), sem esperar
    // fechar e abrir o aplicativo.
    private void mergeOfficialVideos(
            List<VideoStore.VideoItem> videos) {
        if (videos == null || videos.isEmpty()
                || officialVideos.isEmpty()) return;
        java.util.Set<String> present = new HashSet<>();
        for (VideoStore.VideoItem v : officialVideos) {
            present.add(v.id);
            present.add(feedVideoKey(v));
        }
        int added = 0;
        for (VideoStore.VideoItem v : videos) {
            if (present.contains(v.id)
                    || present.contains(feedVideoKey(v))) continue;
            present.add(v.id);
            present.add(feedVideoKey(v));
            if (v.filePending || v.durationSeconds > 60) continue;
            if (!RemoteVideos.isPlayableFeedUri(v.uri)) continue;
            if (isBrokenFeedVideo(v)) continue;
            if (ModerationStore.shouldHideVideo(this, v.id,
                    v.status, v.title, v.caption)) continue;
            officialVideos.add(v);
            added++;
        }
        if (added > 0 && "official_profile".equals(section)
                && officialShown <= 60) {
            content.removeAllViews();
            showOfficialProfile();
        }
    }

    private void showOfficialProfile() {
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, dp(16), 0, dp(8));
        TextView back = text("‹", "#FFFFFF", 40, true);
        back.setGravity(Gravity.CENTER);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(52)));
        back.setOnClickListener(v -> show(officialReturn));
        top.addView(back);
        TextView topName = text("Via Láxia ✓", "#FFFFFF", 24, true);
        topName.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(topName);
        content.addView(top);

        // 0.47.67 (Marco): capa do Via Laxia no topo da conta
        // oficial, sem contagem de seguidor.
        Bitmap coverIcon = CoverImage.bitmap(this);
        if (coverIcon != null) {
            ImageView cover = new ImageView(this);
            cover.setImageBitmap(coverIcon);
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.setContentDescription("Capa do Via Láxia");
            LinearLayout.LayoutParams coverParams =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            dp(180));
            coverParams.setMargins(0, dp(4), 0, 0);
            cover.setLayoutParams(coverParams);
            content.addView(cover);
        }

        // 0.47.30 (pedido do Marco): perfil igual ao de qualquer
        // usuário — foto do aplicativo redonda no centro, nome
        // logo abaixo, "Conta oficial" em seguida e @/bio
        // centralizados, sem ficar escondido.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(0, dp(14), 0, dp(6));
        FrameLayout photoFrame = new FrameLayout(this);
        photoFrame.setLayoutParams(new LinearLayout.LayoutParams(dp(132), dp(132)));
        // Foto oficial é o ícone do aplicativo (VL azul com
        // gatinho), redondo no centro, igual a um perfil comum.
        Bitmap appIcon = CoverImage.bitmap(this);
        if (appIcon != null) {
            ImageView logo = new ImageView(this);
            logo.setImageBitmap(appIcon);
            logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            logo.setClipToOutline(true);
            logo.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setOval(0, 0, view.getWidth(),
                            view.getHeight());
                }
            });
            photoFrame.addView(logo, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            TextView logo = text("VL", "#FFFFFF", 40, true);
            logo.setGravity(Gravity.CENTER);
            GradientDrawable logoBg = new GradientDrawable();
            logoBg.setShape(GradientDrawable.OVAL);
            logoBg.setColor(Color.rgb(0, 97, 131));
            logo.setBackground(logoBg);
            photoFrame.addView(logo, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }
        kwaiPhotoRing(photoFrame);
        header.addView(photoFrame);
        TextView officialName = text("Via Láxia ✓", "#FFFFFF", 26, true);
        officialName.setGravity(Gravity.CENTER);
        officialName.setPadding(0, dp(12), 0, 0);
        header.addView(officialName);
        TextView officialLabel = text("Conta oficial", "#FFC800", 18, true);
        officialLabel.setGravity(Gravity.CENTER);
        officialLabel.setPadding(0, dp(2), 0, 0);
        header.addView(officialLabel);
        TextView handle = text("nº 0  ·  vialaxia.oficial", "#CFCFD8", 16, false);
        handle.setGravity(Gravity.CENTER);
        handle.setPadding(0, dp(2), 0, 0);
        header.addView(handle);
        TextView bio = text("Perfil oficial e separado do Via Láxia ⭐ "
                + "Aqui você brilha e tem toda a atenção do mundo ✨ "
                + "Todos os vídeos publicados no aplicativo, "
                + "para todo mundo assistir, curtir, comentar e baixar.",
                "#FFFFFF", 16, false);
        bio.setGravity(Gravity.CENTER);
        bio.setPadding(dp(18), dp(8), dp(18), 0);
        header.addView(bio);
        content.addView(header);
        refreshRemoteVideos();

        if (officialVideos.isEmpty() && !officialLoading) {
            officialLoading = true;
            addText("Carregando os vídeos oficiais...", "#CFCFD8", 16);
            // Catálogo embutido fora da thread principal (sem ANR).
            new Thread(() -> {
                List<VideoStore.VideoItem> loaded =
                        RemoteVideos.loadFeedCache(MainActivity.this);
                runOnUiThread(() -> {
                    officialLoading = false;
                    java.util.LinkedHashMap<String, VideoStore.VideoItem>
                            merged = new java.util.LinkedHashMap<>();
                    java.util.Set<String> officialKeys =
                            new HashSet<>();
                    if (loaded != null) {
                        for (VideoStore.VideoItem v : loaded) {
                            if (officialKeys.add(feedVideoKey(v))) {
                                merged.put(v.id, v);
                            }
                        }
                    }
                    for (VideoStore.VideoItem v : remoteVideos) {
                        if (!merged.containsKey(v.id)
                                && officialKeys.add(
                                        feedVideoKey(v))) {
                            merged.put(v.id, v);
                        }
                    }
                    officialVideos = new ArrayList<>();
                    for (VideoStore.VideoItem v : merged.values()) {
                        if (v.uri == null || v.uri.isEmpty()) continue;
                        if (v.filePending) continue;
                        if (!RemoteVideos.isPlayableFeedUri(v.uri)) {
                            continue;
                        }
                        if (isBrokenFeedVideo(v)) continue;
                        if (v.durationSeconds > 60) continue;
                        // 0.47.31 (moderação): removido/bloqueado,
                        // denunciado ou termo proibido fora do
                        // perfil oficial também.
                        if (ModerationStore.shouldHideVideo(
                                MainActivity.this, v.id, v.status,
                                v.title, v.caption)) continue;
                        if (!v.own && VideoStore.isBlocked(
                                MainActivity.this, v.ownerName)) {
                            continue;
                        }
                        // 0.47.37: nada do perfil do usuário vaza
                        // para o perfil dela — rascunho/privado do
                        // aparelho fica fora da grade oficial.
                        if (v.draft || VideoStore.isPrivate(
                                MainActivity.this, v.id)) continue;
                        officialVideos.add(v);
                    }
                    if ("official_profile".equals(section)) {
                        content.removeAllViews();
                        showOfficialProfile();
                    }
                });
            }).start();
            return;
        }
        if (officialLoading) {
            addText("Carregando os vídeos oficiais...", "#CFCFD8", 16);
            return;
        }

        // 0.47.67 (Marco): sem mostrar seguidor nem contagem
        // na conta oficial. So o botao Seguir, para quem quiser.

        // Botões iguais aos de um perfil comum: Seguir (guardado
        // no aparelho) e Compartilhar perfil. Sem Editar perfil:
        // somente leitura, ninguém altera a conta oficial.
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(14), 0, dp(8));
        boolean followingOfficial = VideoStore.isFollowing(
                this, "@vialaxia.oficial");
        Button follow = profileButton(
                followingOfficial ? "Seguindo" : "Seguir");
        if (!followingOfficial) {
            follow.setBackgroundResource(R.drawable.bg_button_red);
        }
        follow.setOnClickListener(v -> {
            boolean next = !VideoStore.isFollowing(
                    this, "@vialaxia.oficial");
            // Só a conta oficial dela; não marca nenhum outro
            // autor/perfil como seguido junto.
            VideoStore.setFollowing(this, "@vialaxia.oficial", next);
            Toast.makeText(this, next
                    ? "Você está seguindo a conta oficial do Via Láxia ⭐"
                    : "Você deixou de seguir a conta oficial.",
                    Toast.LENGTH_SHORT).show();
            content.removeAllViews();
            showOfficialProfile();
        });
        buttons.addView(follow);
        content.addView(buttons);

        // 0.47.37: perfil só dela — uma aba só, Publicações,
        // com todos os vídeos na grade dela. Sem Privado,
        // Curtidos nem Salvos, que são abas do perfil do usuário
        // e misturavam as duas contas.
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(0, dp(12), 0, dp(2));
        LinearLayout tabBox = new LinearLayout(this);
        tabBox.setOrientation(LinearLayout.VERTICAL);
        tabBox.setGravity(Gravity.CENTER);
        tabBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView tabLabel = text("▦ Publicações", "#FFFFFF", 16, true);
        tabLabel.setGravity(Gravity.CENTER);
        tabLabel.setPadding(0, dp(10), 0, dp(8));
        tabBox.addView(tabLabel);
        View underline = new View(this);
        underline.setBackgroundColor(Color.parseColor("#FF5722"));
        underline.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));
        tabBox.addView(underline);
        tabs.addView(tabBox);
        content.addView(tabs);

        addSectionTitle("Todos os vídeos publicados");
        officialShown = 0;
        appendOfficialPage();
    }

    // Grade paginada: 60 miniaturas por vez, para não travar nem
    // estourar a memória com 1.885 vídeos de uma vez.
    private void appendOfficialPage() {
        int from = officialShown;
        int to = Math.min(officialVideos.size(), from + 60);
        LinearLayout row = null;
        for (int i = from; i < to; i++) {
            if ((i - from) % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(3), 0, dp(3));
                content.addView(row);
            }
            row.addView(officialGridItem(i));
        }
        int remainder = (to - from) % 3;
        if (row != null && remainder != 0) {
            for (int i = remainder; i < 3; i++) {
                View spacer = new View(this);
                spacer.setLayoutParams(
                        new LinearLayout.LayoutParams(0, dp(190), 1));
                row.addView(spacer);
            }
        }
        officialShown = to;
        prefetchOfficialThumbnails(to,
                Math.min(officialVideos.size(), to + 60));
        // 0.47.31: os primeiros vídeos desta página já ficam
        // pré-carregados para o toque tocar em ~0,5-1 s.
        preloadOfficialVideos(from);
        if (officialShown < officialVideos.size()) {
            Button more = button("Mostrar mais vídeos", false);
            more.setOnClickListener(v -> {
                content.removeView(more);
                appendOfficialPage();
            });
            content.addView(more);
        } else if (!officialVideos.isEmpty()) {
            addText("Você viu todos os vídeos oficiais ⭐",
                    "#CFCFD8", 15);
        }
    }

    // Previas da proxima pagina oficial prontas no cache,
    // fora da tela principal e sem criar players.
    private void prefetchOfficialThumbnails(int from, int to) {
        if (from >= to) return;
        java.util.List<String> urls = new ArrayList<>();
        for (int i = from; i < to; i++) {
            VideoStore.VideoItem v = officialVideos.get(i);
            String url = v.thumbnailUrl != null
                    && v.thumbnailUrl.startsWith("https://")
                    ? v.thumbnailUrl : "";
            if (url.isEmpty() && isYoutubeEmbed(v.uri)) {
                String id = youtubeEmbedId(v.uri);
                if (!id.isEmpty()) {
                    url = "https://i.ytimg.com/vi/" + id
                            + "/hqdefault.jpg";
                }
            }
            if (!url.isEmpty()) urls.add(url);
        }
        if (urls.isEmpty()) return;
        THUMB_EXECUTOR.execute(() -> {
            for (String url : urls) {
                try {
                    synchronized (thumbCache) {
                        if (thumbCache.containsKey(url)) continue;
                    }
                    java.io.File dir = new java.io.File(
                            getCacheDir(), "thumbs");
                    java.io.File file = new java.io.File(dir,
                            Math.abs(url.hashCode()) + "_grid.jpg");
                    Bitmap bitmap = null;
                    if (file.isFile() && file.length() > 0) {
                        bitmap = android.graphics.BitmapFactory
                                .decodeFile(file.getAbsolutePath());
                    }
                    if (bitmap == null) {
                        bitmap = downloadBitmap(url);
                        if (bitmap != null) {
                            dir.mkdirs();
                            java.io.FileOutputStream out =
                                    new java.io.FileOutputStream(file);
                            bitmap.compress(
                                    Bitmap.CompressFormat.JPEG, 92, out);
                            out.close();
                            pruneThumbDiskCache(dir);
                        }
                    }
                    if (bitmap != null) {
                        synchronized (thumbCache) {
                            thumbCache.put(url, bitmap);
                            trimThumbCacheLocked();
                        }
                    }
                } catch (Exception ignored) { }
            }
        });
    }

    private FrameLayout officialGridItem(int index) {
        VideoStore.VideoItem video = officialVideos.get(index);
        FrameLayout frame = new FrameLayout(this);
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(0, dp(190), 1);
        params.setMargins(dp(2), 0, dp(2), 0);
        frame.setLayoutParams(params);
        ImageView image = new ImageView(this);
        image.setBackgroundResource(R.drawable.bg_video_placeholder);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(image, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        // Miniatura leve (480px) em segundo plano, com cache:
        // aparece rápido mesmo em rede lenta, sem pesar.
        String thumbUrl = video.thumbnailUrl != null
                && video.thumbnailUrl.startsWith("https://")
                ? video.thumbnailUrl
                : (isYoutubeEmbed(video.uri)
                        ? "https://i.ytimg.com/vi/"
                                + youtubeEmbedId(video.uri)
                                + "/hqdefault.jpg" : "");
        if (!thumbUrl.isEmpty()) {
            Bitmap cached;
            synchronized (thumbCache) {
                cached = thumbCache.get(thumbUrl);
            }
            if (cached != null) {
                setSharpBitmap(image, cached);
            } else {
                // 0.47.64 (ANR concreto): grade oficial usava uma
                // thread nova por celula (60 por pagina), sem teto,
                // continuando atras do video. Agora fila de 2.
                THUMB_EXECUTOR.execute(() -> {
                    if (!"official_profile".equals(section)) return;
                    // 0.47.31: miniatura da grade guardada no
                    // aparelho — reabrir o perfil oficial mostra
                    // as fotos na hora e a rede fica livre para
                    // pré-carregar os vídeos.
                    java.io.File gridFile = new java.io.File(
                            new java.io.File(getCacheDir(), "thumbs"),
                            Math.abs(thumbUrl.hashCode())
                                    + "_grid.jpg");
                    Bitmap bitmap = null;
                    if (gridFile.isFile() && gridFile.length() > 0) {
                        bitmap = android.graphics.BitmapFactory
                                .decodeFile(
                                        gridFile.getAbsolutePath());
                    }
                    if (bitmap == null) {
                        bitmap = downloadBitmap(thumbUrl);
                        if (bitmap != null) {
                            try {
                                gridFile.getParentFile().mkdirs();
                                java.io.FileOutputStream out =
                                        new java.io.FileOutputStream(
                                                gridFile);
                                bitmap.compress(
                                        Bitmap.CompressFormat.JPEG,
                                        92, out);
                                out.close();
                                pruneThumbDiskCache(
                                        gridFile.getParentFile());
                            } catch (Exception ignored) { }
                        }
                    }
                    if (bitmap == null) return;
                    synchronized (thumbCache) {
                        thumbCache.put(thumbUrl, bitmap);
                        trimThumbCacheLocked();
                    }
                    final Bitmap shownBitmap = bitmap;
                    runOnUiThread(() -> {
                        if ("official_profile".equals(section)
                                && image.getParent() != null) {
                            setSharpBitmap(image, shownBitmap);
                        }
                    });
                });
            }
        } else if (video.uri != null && !video.uri.isEmpty()) {
            loadThumbnail(image, Uri.parse(video.uri));
        }
        TextView author = text(video.ownerName == null
                ? "" : video.ownerName, "#FFFFFF", 12, true);
        author.setShadowLayer(7, 0, 1, Color.BLACK);
        author.setMaxLines(1);
        author.setEllipsize(android.text.TextUtils.TruncateAt.END);
        author.setPadding(dp(8), dp(6), dp(8), dp(6));
        frame.addView(author, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START));
        // Tocar abre em tela cheia igual ao feed: curtir, comentar,
        // compartilhar, baixar e deslizar para o próximo oficial.
        // Voltar retorna ao perfil oficial. Sem edição nem apagar.
        // 0.47.31: ao encostar o dedo, este vídeo já começa a
        // pré-carregar — quando o toque completa, ele toca em
        // ~0,5-1 s em rede boa (miniatura visível até lá).
        frame.setOnTouchListener((v, event) -> {
            if (event.getAction()
                    == android.view.MotionEvent.ACTION_DOWN
                    && isYoutubeEmbed(video.uri)) {
                preloadOfficialVideo(youtubeEmbedId(video.uri));
            }
            return false;
        });
        frame.setOnClickListener(v -> {
            if (video.filePending) {
                Toast.makeText(this, "Publicação de " + video.ownerName
                        + ": o arquivo ainda está no aparelho do dono e "
                        + "ainda não dá para assistir por aqui.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            VideoStore.addView(this, video);
            feedItems = new ArrayList<>(officialVideos);
            feedIndex = index;
            feedTotal = officialVideos.size();
            profileFeedReturn = "official_profile";
            profileFeedMode = true;
            mainFeedQueue = false;
            userPausedVideo = false;
            show("home");
        });
        return frame;
    }

    private void addProfileGrid(List<VideoStore.VideoItem> videos) {
        // 0.47.61 (ANR): teto de 60 celulas por abertura de grade.
        // 0.47.78 (ANR perfil, foto do Marco): montar as 60
        // celulas de uma vez, dentro de um ScrollView sem
        // reciclagem, media/desenhava tudo num quadro so e
        // enfileirava 60 miniaturas. Agora as 12 primeiras
        // entram na hora e o resto em lotes de 12 entre
        // quadros; se a pessoa sair da tela, os lotes param.
        int shownCount = Math.min(videos.size(), 60);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        content.addView(grid);
        addProfileGridBatch(videos, 0, shownCount, grid);
        if (videos.size() > shownCount) {
            addText("Mostrando os " + shownCount + " vídeos mais "
                    + "recentes de " + videos.size() + ".",
                    "#CFCFD8", 14);
        }
    }

    private void addProfileGridBatch(List<VideoStore.VideoItem> videos,
                                     int from, int shownCount,
                                     LinearLayout grid) {
        int to = Math.min(shownCount, from + 12);
        LinearLayout row = null;
        for (int i = from; i < to; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(3), 0, dp(3));
                grid.addView(row);
            }
            row.addView(profileGridItem(videos, i));
        }
        if (to >= shownCount) {
            int remainder = shownCount % 3;
            if (row != null && remainder != 0) {
                for (int i = remainder; i < 3; i++) {
                    View spacer = new View(this);
                    spacer.setLayoutParams(
                            new LinearLayout.LayoutParams(0, dp(190), 1));
                    row.addView(spacer);
                }
            }
            return;
        }
        final int next = to;
        handler.postDelayed(() -> {
            if (grid.getParent() == null) return;
            addProfileGridBatch(videos, next, shownCount, grid);
        }, 60L);
    }

    private FrameLayout profileGridItem(List<VideoStore.VideoItem> videos, int index) {
        VideoStore.VideoItem video = videos.get(index);
        FrameLayout frame = new FrameLayout(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(190), 1);
        params.setMargins(dp(2), 0, dp(2), 0);
        frame.setLayoutParams(params);
        ImageView image = new ImageView(this);
        image.setBackgroundResource(R.drawable.bg_video_placeholder);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(image, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        String gridThumb = video.thumbnailUrl != null
                && video.thumbnailUrl.startsWith("https://")
                ? video.thumbnailUrl : "";
        if (gridThumb.isEmpty() && isYoutubeEmbed(video.uri)) {
            String ytId = youtubeEmbedId(video.uri);
            if (!ytId.isEmpty()) {
                gridThumb = "https://i.ytimg.com/vi/" + ytId
                        + "/hqdefault.jpg";
            }
        }
        if (!gridThumb.isEmpty()) {
            // 0.47.78 (ANR perfil): a grade do perfil baixava e
            // decodificava a miniatura de novo a cada redesenho,
            // sem usar o cache que a grade oficial ja usava.
            final String thumbUrl = gridThumb;
            image.setTag(thumbUrl);
            Bitmap cachedThumb;
            synchronized (thumbCache) {
                cachedThumb = thumbCache.get(thumbUrl);
            }
            if (cachedThumb != null) {
                setSharpBitmap(image, cachedThumb);
            } else {
                THUMB_EXECUTOR.execute(() -> {
                    if (image.getParent() == null
                            || !thumbUrl.equals(image.getTag())) return;
                    Bitmap bitmap = downloadBitmap(thumbUrl);
                    if (bitmap == null) return;
                    synchronized (thumbCache) {
                        thumbCache.put(thumbUrl, bitmap);
                        trimThumbCacheLocked();
                    }
                    runOnUiThread(() -> {
                        if (image.getParent() != null
                                && thumbUrl.equals(image.getTag())) {
                            setSharpBitmap(image, bitmap);
                        }
                    });
                });
            }
        } else if (video.uri != null && !video.uri.isEmpty()) {
            loadThumbnail(image, Uri.parse(video.uri));
        }
        if (video.filePending) {
            TextView pending = text("🎬 " + displayTitle(video)
                    + "\nPublicado — arquivo ainda no aparelho do dono",
                    "#FFFFFF", 13, true);
            pending.setShadowLayer(7, 0, 1, Color.BLACK);
            pending.setPadding(dp(8), dp(6), dp(8), dp(6));
            frame.addView(pending, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        }
        TextView views = text("▶ " + formatCount(VideoStore.viewCount(this, video)), "#FFFFFF", 15, true);
        views.setShadowLayer(7, 0, 1, Color.BLACK);
        views.setPadding(dp(8), dp(6), dp(8), dp(6));
        FrameLayout.LayoutParams viewsParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        frame.addView(views, viewsParams);
        if (video.own) {
            TextView status = text(VideoStore.statusLabel(video), "#FFFFFF", 12, true);
            status.setShadowLayer(7, 0, 1, Color.BLACK);
            status.setPadding(dp(8), dp(6), dp(8), dp(6));
            frame.addView(status, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));
        }
        if (video.draft || VideoStore.isPrivate(this, video.id)) {
            TextView lock = text("🔒", "#FFFFFF", 18, true);
            lock.setPadding(dp(8), dp(6), dp(8), dp(6));
            frame.addView(lock, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END));
        }
        frame.setOnClickListener(v -> {
            if (video.filePending) {
                Toast.makeText(this, "Publicação de " + video.ownerName
                        + ": o arquivo ainda está no aparelho do dono e "
                        + "ainda não dá para assistir por aqui.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            VideoStore.addView(this, video);
            // Vídeo do perfil abre em tela cheia igual à tela inicial:
            // curtir, comentar, compartilhar, baixar, disco, setinhas,
            // botão + da barra e passar o dedo para o próximo vídeo
            // deste perfil. Voltar retorna ao perfil.
            feedItems = new ArrayList<>(videos);
            feedIndex = index;
            feedTotal = videos.size();
            profileFeedReturn = section;
            profileFeedMode = true;
            mainFeedQueue = false;
            userPausedVideo = false;
            show("home");
        });
        frame.setOnLongClickListener(v -> {
            if (!video.own) return false;
            boolean priv = VideoStore.isPrivate(this, video.id);
            new AlertDialog.Builder(this)
                    .setTitle(displayTitle(video))
                    .setItems(new CharSequence[]{priv ? "Tornar público" : "Tornar privado"}, (dialog, which) -> {
                        VideoStore.setPrivate(this, video.id, !priv);
                        refreshProfileSection();
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
            return true;
        });
        return frame;
    }

    // ---- Perfil público das pessoas ----
    // Neste teste os perfis de exemplo são locais. Com Authentication,
    // Firestore e Storage ativados e as regras publicadas, esta mesma tela
    // lê users/{uid} (público), vídeos públicos e contadores do servidor.

    private void openOwnerProfile(VideoStore.VideoItem video) {
        if (video.own) {
            show("profile");
            return;
        }
        if (video.remote && video.ownerUsername != null && !video.ownerUsername.isEmpty()) {
            openRemoteProfileByUsername(video.ownerUsername, "home");
            return;
        }
        openPublicProfile(video.ownerName, "home");
    }

    private void openRemoteProfileByUsername(String username, String returnSection) {
        // Clicou no perfil de outra pessoa: corta a voz do feed já,
        // sem esperar a procura no servidor terminar.
        pauseCurrentVideo();
        stopLocalPlayer();
        userPausedVideo = false;
        selectedProfileReturn = returnSection;
        Toast.makeText(this, "Procurando @" + ProfileStore.normalizeUsername(username) + "...",
                Toast.LENGTH_SHORT).show();
        PublicProfileSearch.findByUsername(username, new PublicProfileSearch.Callback() {
            @Override public void onResult(List<PublicProfileSearch.PublicProfile> profiles) {
                String wanted = ProfileStore.normalizeUsername(username);
                for (PublicProfileSearch.PublicProfile profile : profiles) {
                    if (wanted.equals(profile.username)) {
                        openRemoteProfile(profile, returnSection);
                        return;
                    }
                }
                Toast.makeText(MainActivity.this,
                        "Não achei perfil público sincronizado com @" + wanted
                                + ". Confira o @ e se a outra conta já completou o perfil.",
                        Toast.LENGTH_LONG).show();
                show(returnSection);
            }
            @Override public void onError(String message) {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                show(returnSection);
            }
        });
    }

    private void openRemoteProfile(PublicProfileSearch.PublicProfile profile, String returnSection) {
        pauseCurrentVideo();
        stopLocalPlayer();
        selectedRemoteProfile = profile;
        selectedProfileReturn = returnSection;
        selectedRemoteVideos = new ArrayList<>();
        selectedRemoteVideosMessage = "Procurando vídeos públicos aprovados desta pessoa...";
        show("remote_profile");
        cancelRemoteProfileRefresh();
        remoteProfileRefreshRunnable = () -> {
            remoteProfileRefreshRunnable = null;
            if ("remote_profile".equals(section) && selectedRemoteProfile != null
                    && profile.uid.equals(selectedRemoteProfile.uid)) {
                openRemoteProfile(profile, returnSection);
            }
        };
        handler.postDelayed(remoteProfileRefreshRunnable, 65_000L);
        RemoteVideos.fetchApprovedByOwner(profile.uid, new RemoteVideos.FetchCallback() {
            @Override public void onResult(List<VideoStore.VideoItem> videos) {
                selectedRemoteVideos = videos;
                selectedRemoteVideosMessage = videos.isEmpty()
                        ? "Nenhuma publicação pública ainda."
                        : "";
                scheduleRemoteProfileRefresh(profile);
                // Curtidas recebidas de verdade, somando os vídeos públicos.
                final int[] remaining = {videos.size()};
                final long[] totalLikes = {0};
                for (VideoStore.VideoItem remoteVideo : videos) {
                    RealLikes.count(remoteVideo.id, new RealLikes.LikesCallback() {
                        @Override public void onResult(List<String> likers, boolean mine) {
                            remoteLikeCounts.put(remoteVideo.id, likers.size());
                            totalLikes[0] += likers.size();
                            if (--remaining[0] <= 0
                                    && profile.likeCount != totalLikes[0]) {
                                profile.likeCount = totalLikes[0];
                                scheduleRemoteProfileRefresh(profile);
                            }
                        }
                        @Override public void onError(String message) {
                            if (--remaining[0] <= 0) {
                                // Mantém o contador que já estava na tela.
                            }
                        }
                    });
                }
            }
            @Override public void onError(String message) {
                selectedRemoteVideosMessage = message;
                scheduleRemoteProfileRefresh(profile);
            }
        });
    }

    // Perfil público real de outra conta: só dados públicos do Firestore.
    private void showRemoteProfile() {
        PublicProfileSearch.PublicProfile profile = selectedRemoteProfile;
        if (profile == null) {
            addTitle("Perfil");
            addText("Perfil não carregado. Volte e procure a pessoa pelo nome ou @.",
                    "#CFCFD8", 16);
            Button back = button("Voltar", false);
            back.setOnClickListener(v -> show(selectedProfileReturn));
            content.addView(back);
            return;
        }
        boolean mine = profile.uid.equals(AccountSync.currentUid());
        String followKey = "@" + profile.username;
        boolean following = remoteFollowingState != null
                && profile.uid.equals(remoteFollowingUid)
                ? remoteFollowingState
                : VideoStore.isFollowing(this, followKey)
                        || VideoStore.isFollowing(this, profile.displayName)
                        || VideoStore.isFollowing(this, "uid:" + profile.uid);
        if (!mine && !profile.uid.equals(remoteFollowingUid)) {
            remoteFollowingUid = profile.uid;
            remoteFollowingState = null;
            RealFollows.isFollowing(profile.uid, new RealFollows.StateCallback() {
                @Override public void onResult(boolean nowFollowing) {
                    remoteFollowingState = nowFollowing;
                    setLocalFollowingKeys(profile.displayName, profile.username,
                            profile.uid, nowFollowing);
                    scheduleRemoteProfileRefresh(profile);
                }
                @Override public void onError(String message) {}
            });
            RealFollows.counts(profile.uid, new RealFollows.CountCallback() {
                @Override public void onResult(long followers, long followingCount) {
                    profile.followerCount = followers;
                    profile.followingCount = followingCount;
                    scheduleRemoteProfileRefresh(profile);
                }
                @Override public void onError(String message) {
                    // Contadores antigos continuam; seguir/mensagem não dependem disso.
                }
            });
        }

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, dp(16), 0, dp(8));
        TextView back = text("←", "#D9C2A3", 34, true);
        back.setGravity(Gravity.CENTER);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        back.setOnClickListener(v -> show(selectedProfileReturn));
        top.addView(back);
        TextView account = text(profile.displayName,
                "#FFFFFF", 20, true);
        account.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(account);
        TextView share = text("➦", "#FFFFFF", 30, true);
        share.setGravity(Gravity.CENTER);
        share.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        share.setOnClickListener(v -> shareProfile(
                profile.displayName, "@" + profile.username, profile.bio));
        top.addView(share);
        TextView remoteDots = text("⋮", "#FFFFFF", 34, true);
        remoteDots.setGravity(Gravity.CENTER);
        remoteDots.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(52)));
        remoteDots.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(profile.displayName)
                .setItems(new CharSequence[]{"Compartilhar perfil",
                        "Quem segue " + profile.displayName,
                        "Quem " + profile.displayName + " segue",
                        "Denunciar perfil"}, (dialog, which) -> {
                    if (which == 0) {
                        shareProfile(profile.displayName,
                                "@" + profile.username, profile.bio);
                    } else if (which == 1) {
                        showPeopleList(profile.uid, profile.displayName, true);
                    } else if (which == 2) {
                        showPeopleList(profile.uid, profile.displayName, false);
                    } else {
                        showReportDialog("profile", profile.displayName);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show());
        top.addView(remoteDots);
        content.addView(top);

        // Cabeçalho estilo Kwai: foto com anel verde + nome/selo/@/bio.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(10), 0, dp(6));
        header.addView(genericAvatarView(profile.displayName, "", dp(118), 48,
                Presence.isOnline(profile.online, profile.lastSeenAt),
                profile.followerCount, true));
        LinearLayout idBox = new LinearLayout(this);
        idBox.setOrientation(LinearLayout.VERTICAL);
        idBox.setPadding(dp(14), 0, 0, 0);
        idBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameRow.addView(text(profile.displayName, "#FFFFFF", 22, true));
        if (ProfileStore.isQualifiedUser(profile.followerCount)) {
            nameRow.addView(text(" ✓", "#2196F3", 22, true));
        }
        idBox.addView(nameRow);
        // 0.47.35: número único visível junto ao @, para qualquer
        // pessoa informar numa denúncia ("qual é o número dele?").
        TextView usernameView = text((profile.memberNumber > 0
                                ? "nº " + profile.memberNumber + "  ·  "
                                        + profile.username
                                : "@" + profile.username)
                        + (mine ? "  ·  sua conta" : ""),
                "#CFCFD8", 16, false);
        usernameView.setPadding(0, dp(2), 0, 0);
        idBox.addView(usernameView);
        if (!profile.bio.isEmpty()) {
            TextView bioView = text(profile.bio, "#FFFFFF", 16, false);
            bioView.setMaxLines(2);
            bioView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            bioView.setPadding(0, dp(6), 0, 0);
            idBox.addView(bioView);
        }
        header.addView(idBox);
        content.addView(header);

        // Estatísticas em 3 colunas, com os números reais da pessoa.
        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setPadding(0, dp(10), 0, dp(4));
        stats.addView(profileStatClickable(
                formatCount((int) Math.min(Integer.MAX_VALUE, profile.followerCount)),
                "Seguidores",
                v -> showPeopleList(profile.uid, profile.displayName, true)));
        stats.addView(profileStatClickable(
                formatCount((int) Math.min(Integer.MAX_VALUE, profile.followingCount)),
                "Seguindo",
                v -> showPeopleList(profile.uid, profile.displayName, false)));
        stats.addView(profileStat(
                formatCount((int) Math.min(Integer.MAX_VALUE, profile.likeCount)),
                "Curtidas"));
        content.addView(stats);

        if (Presence.isOnline(profile.online, profile.lastSeenAt)) {
            addText("🔵 Online agora", "#4FC3F7", 15);
        }
        StringBuilder socials = new StringBuilder();
        if (!profile.instagram.isEmpty()) socials.append("Instagram: @").append(profile.instagram).append("\n");
        if (!profile.twitter.isEmpty()) socials.append("Twitter/X: @").append(profile.twitter).append("\n");
        if (!profile.facebook.isEmpty()) socials.append("Facebook: ").append(profile.facebook).append("\n");
        if (!profile.youtube.isEmpty()) socials.append("YouTube: ").append(profile.youtube);
        if (socials.length() > 0) addText(socials.toString().trim(), "#CFCFD8", 15);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(14), 0, dp(8));
        if (!mine) {
            Button follow = profileButton(following ? "Seguindo" : "Seguir");
            if (!following) follow.setBackgroundResource(R.drawable.bg_button_red);
            follow.setOnClickListener(v -> {
                follow.setEnabled(false);
                follow.setText(following ? "Deixando..." : "Seguindo...");
                RealFollows.setFollowing(profile.uid, !following,
                        new RealFollows.Callback() {
                            @Override public void onSuccess(boolean nowFollowing) {
                                remoteFollowingState = nowFollowing;
                                remoteFollowingUid = profile.uid;
                                setLocalFollowingKeys(profile.displayName,
                                        profile.username, profile.uid, nowFollowing);
                                profile.followerCount = Math.max(0,
                                        profile.followerCount + (nowFollowing ? 1 : -1));
                                Toast.makeText(MainActivity.this, nowFollowing
                                        ? "Você está seguindo " + profile.displayName
                                        + ". Ela recebe o aviso quase na mesma hora."
                                        : "Você deixou de seguir " + profile.displayName + ".",
                                        Toast.LENGTH_SHORT).show();
                                content.removeAllViews();
                                showRemoteProfile();
                            }
                            @Override public void onError(String message) {
                                Toast.makeText(MainActivity.this, message,
                                        Toast.LENGTH_LONG).show();
                                content.removeAllViews();
                                showRemoteProfile();
                            }
                        });
            });
            buttons.addView(follow);
            Button message = profileButton("Mensagem");
            message.setOnClickListener(v -> {
                conversationOwner = profile.displayName;
                conversationUid = profile.uid;
                conversationUsername = profile.username;
                conversationReturn = "remote_profile";
                show("conversation");
            });
            buttons.addView(message);
        }
        Button shareButton = profileButton("Compartilhar perfil");
        shareButton.setOnClickListener(v -> shareProfile(
                profile.displayName, "@" + profile.username, profile.bio));
        buttons.addView(shareButton);
        content.addView(buttons);

        // Abas estilo Kwai (Privado só o dono vê).
        content.addView(kwaiTabsRow(() -> showRemoteProfile()));
        if ("private".equals(profileTab)) {
            addText("Só o dono vê os vídeos privados.", "#CFCFD8", 16);
        } else {
            List<VideoStore.VideoItem> shown = remoteProfileVideos();
            if (shown.isEmpty()) {
                addText(selectedRemoteVideosMessage.isEmpty()
                        ? "Nenhum vídeo nesta aba ainda."
                        : selectedRemoteVideosMessage, "#CFCFD8", 16);
            } else {
                addProfileGrid(shown);
            }
        }
    }

    private void openPublicProfile(String ownerName, String returnSection) {
        pauseCurrentVideo();
        stopLocalPlayer();
        selectedProfileOwner = ownerName;
        selectedProfileReturn = returnSection;
        show("public_profile");
    }

    private List<String> uniqueOwnerNames() {
        List<String> owners = new ArrayList<>();
        for (VideoStore.VideoItem video : buildCatalogForFeed()) {
            if (!video.own && !owners.contains(video.ownerName)) owners.add(video.ownerName);
        }
        return owners;
    }

    private java.util.Set<String> takenUsernames() {
        java.util.Set<String> taken = new HashSet<>();
        for (String owner : uniqueOwnerNames()) taken.add(ProfileStore.usernameForOwner(owner));
        return taken;
    }

    private List<VideoStore.VideoItem> publicProfileVideos(String ownerName) {
        List<VideoStore.VideoItem> result = new ArrayList<>();
        for (VideoStore.VideoItem video : buildCatalogForFeed()) {
            if (video.own || video.draft) continue;
            if (!ownerName.equals(video.ownerName)) continue;
            if (VideoStore.isPrivate(this, video.id)) continue;
            result.add(video);
        }
        return result;
    }

    // Anel colorido ao redor da foto conforme os seguidores; sem
    // texto de nível/distintivo abaixo do perfil.
    private void applyPhotoRing(FrameLayout frame, long followers) {
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Color.TRANSPARENT);
        ring.setStroke(dp(5), ProfileStore.ringColorForFollowers(followers));
        View ringView = new View(this);
        ringView.setBackground(ring);
        frame.addView(ringView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // Anel verde estilo Kwai ao redor da foto do perfil.
    private void kwaiPhotoRing(FrameLayout frame) {
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Color.TRANSPARENT);
        ring.setStroke(dp(5), Color.parseColor("#00E676"));
        View ringView = new View(this);
        ringView.setBackground(ring);
        frame.addView(ringView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private FrameLayout genericAvatarView(String name, String photoUri, int size,
                                          int initialSize) {
        return genericAvatarView(name, photoUri, size, initialSize, false);
    }

    private FrameLayout genericAvatarView(String name, String photoUri, int size,
                                          int initialSize, boolean online) {
        return genericAvatarView(name, photoUri, size, initialSize, online, -1);
    }

    // Avatar com anel verde estilo Kwai (perfis de outras pessoas).
    private FrameLayout genericAvatarView(String name, String photoUri, int size,
                                          int initialSize, boolean online,
                                          long followers, boolean greenRing) {
        FrameLayout frame = genericAvatarView(name, photoUri, size, initialSize, online,
                greenRing ? -1 : followers);
        if (greenRing) kwaiPhotoRing(frame);
        return frame;
    }

    private FrameLayout genericAvatarView(String name, String photoUri, int size,
                                          int initialSize, boolean online,
                                          long followers) {
        FrameLayout frame = new FrameLayout(this);
        frame.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        ImageView photo = new ImageView(this);
        photo.setBackgroundResource(R.drawable.bg_avatar);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setClipToOutline(true);
        photo.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        boolean housePhoto = applyHousePhoto(photo, name);
        if (!housePhoto && photoUri != null && !photoUri.isEmpty()) {
            loadPhotoAsync(photo, photoUri);
        }
        frame.addView(photo, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (!housePhoto && (photoUri == null || photoUri.isEmpty())) {
            String initial = name == null || name.isEmpty()
                    ? "M" : name.substring(0, 1).toUpperCase(Locale.ROOT);
            TextView letter = text(initial, "#FFFFFF", initialSize, true);
            letter.setGravity(Gravity.CENTER);
            frame.addView(letter, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        if (followers >= 0) applyPhotoRing(frame, followers);
        if (online) frame.addView(onlineDot(dp(20)),
                new FrameLayout.LayoutParams(dp(20), dp(20),
                        Gravity.BOTTOM | Gravity.END));
        return frame;
    }

    // Bolinha azul bem pequenininha: pessoa online agora (presença via
    // Firebase, sem localização).
    private View onlineDot(int size) {
        View dot = new View(this);
        dot.setBackgroundResource(R.drawable.bg_online_dot);
        dot.setLayoutParams(new FrameLayout.LayoutParams(size, size));
        return dot;
    }

    private void showPublicProfile() {
        String owner = selectedProfileOwner == null || selectedProfileOwner.isEmpty()
                ? "Criador MV" : selectedProfileOwner;
        String username = ProfileStore.displayUsername(ProfileStore.usernameForOwner(owner));
        String bio = ProfileStore.bioForOwner(owner);
        List<VideoStore.VideoItem> videos = publicProfileVideos(owner);
        if ("Via Láxia".equals(owner)) {
            showHouseProfile(videos);
            return;
        }
        int likes = 0;
        String photoUri = "";
        for (VideoStore.VideoItem video : videos) {
            likes += video.baseLikes + (VideoStore.isLiked(this, video.id) ? 1 : 0);
            if (photoUri.isEmpty() && video.ownerPhotoUri != null) photoUri = video.ownerPhotoUri;
        }
        boolean following = VideoStore.isFollowing(this, owner);
        boolean blocked = VideoStore.isBlocked(this, owner);
        int followers = ProfileStore.exampleFollowers(owner) + (following ? 1 : 0);
        int followingCount = ProfileStore.exampleFollowing(owner);
        String badge = ProfileStore.badgeFor(videos.size(), likes, followers);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, dp(16), 0, dp(8));
        TextView back = text("←", "#D9C2A3", 34, true);
        back.setGravity(Gravity.CENTER);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        back.setOnClickListener(v -> show(selectedProfileReturn));
        top.addView(back);
        TextView account = text(owner, "#FFFFFF", 20, true);
        account.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(account);
        TextView share = text("➦", "#FFFFFF", 30, true);
        share.setGravity(Gravity.CENTER);
        share.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        share.setOnClickListener(v -> shareProfile(owner, username, bio));
        top.addView(share);
        TextView dots = text("⋮", "#FFFFFF", 34, true);
        dots.setGravity(Gravity.CENTER);
        dots.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(52)));
        dots.setOnClickListener(v -> showPublicProfileMenu(owner, username, bio, blocked));
        top.addView(dots);
        content.addView(top);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(10), 0, dp(6));
        header.addView(genericAvatarView(owner, photoUri, dp(118), 48, false, followers));
        header.addView(profileStat(formatCount(followers), "Seguidores"));
        header.addView(profileStat(formatCount(followingCount), "Seguindo"));
        // Curtidas só aparecem dentro da Central do Criador.
        content.addView(header);

        TextView usernameView = text(username, "#CFCFD8", 16, false);
        usernameView.setPadding(0, dp(5), 0, 0);
        content.addView(usernameView);
        TextView bioView = text(bio, "#FFFFFF", 17, false);
        bioView.setPadding(0, dp(10), 0, dp(4));
        content.addView(bioView);
        addText("Perfil de exemplo neste teste local. Com o servidor ligado, foto, bio, Instagram e números vêm da conta real da pessoa.", "#8E8E99", 14);
        addText("Você pode comentar, compartilhar e encaminhar os vídeos desta pessoa. Só o dono pode editar os dados deste perfil.", "#8E8E99", 14);

        if (blocked) {
            LinearLayout banner = card();
            banner.addView(text("🚫 Você bloqueou esta pessoa.", "#FFFFFF", 18, true));
            banner.addView(text("Os vídeos dela somem do seu feed e vocês não trocam mensagens neste aparelho. Toque em Desbloquear para voltar atrás.", "#CFCFD8", 15, false));
            content.addView(banner);
        }

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(14), 0, dp(8));
        Button follow = profileButton(blocked ? "Desbloquear" : (following ? "Seguindo" : "Seguir"));
        if (!following && !blocked) follow.setBackgroundResource(R.drawable.bg_button_red);
        follow.setOnClickListener(v -> {
            if (blocked) {
                confirmBlock(owner, true);
                return;
            }
            boolean next = VideoStore.toggleFollowing(this, owner);
            Toast.makeText(this, next ? "Você está seguindo " + owner + "."
                    : "Você deixou de seguir " + owner + ".", Toast.LENGTH_SHORT).show();
            content.removeAllViews();
            showPublicProfile();
        });
        Button message = profileButton("Mensagem");
        message.setOnClickListener(v -> {
            if (blocked) {
                Toast.makeText(this, "Desbloqueie para mandar mensagem.", Toast.LENGTH_SHORT).show();
                return;
            }
            conversationOwner = owner;
            conversationUid = "";
            conversationUsername = "";
            conversationReturn = "public_profile";
            show("conversation");
        });
        Button shareButton = profileButton("Compartilhar");
        shareButton.setOnClickListener(v -> shareProfile(owner, username, bio));
        buttons.addView(follow);
        buttons.addView(message);
        buttons.addView(shareButton);
        content.addView(buttons);

        TextView videosTitle = text("▦ Vídeos públicos", "#FFFFFF", 19, true);
        videosTitle.setPadding(0, dp(14), 0, dp(6));
        content.addView(videosTitle);
        if (videos.isEmpty()) {
            addText("Nenhum vídeo público ainda.", "#CFCFD8", 16);
        } else {
            addProfileGrid(videos);
        }
    }


    // Perfil da casa Via Láxia/@vialaxia: só foto/capa do aplicativo,
    // faixa preta dourada e vídeos exemplares. Sem seguidores, sem
    // seguindo, sem curtidas e sem botões de conta comum.
    private void showHouseProfile(List<VideoStore.VideoItem> videos) {
        TextView back = text("←", "#D9C2A3", 34, true);
        back.setGravity(Gravity.CENTER);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        back.setOnClickListener(v -> show(selectedProfileReturn));
        content.addView(back);

        ImageView cover = new ImageView(this);
        android.graphics.Bitmap coverBitmap = CoverImage.bitmap(this);
        if (coverBitmap != null) cover.setImageBitmap(coverBitmap);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams coverParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360));
        coverParams.setMargins(0, dp(8), 0, 0);
        cover.setLayoutParams(coverParams);
        content.addView(cover);

        // Foto do perfil da casa: mesma imagem/ícone do aplicativo,
        // redonda, nunca só a letra "V".
        ImageView profilePhoto = new ImageView(this);
        if (coverBitmap != null) profilePhoto.setImageBitmap(coverBitmap);
        profilePhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        profilePhoto.setClipToOutline(true);
        profilePhoto.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        LinearLayout.LayoutParams photoParams = new LinearLayout.LayoutParams(dp(132), dp(132));
        photoParams.gravity = Gravity.CENTER_HORIZONTAL;
        photoParams.setMargins(0, dp(14), 0, 0);
        profilePhoto.setLayoutParams(photoParams);
        content.addView(profilePhoto);

        TextView band = text("Vídeos relevantes e recomendáveis", "#FFD700", 24, true);
        band.setGravity(Gravity.CENTER);
        band.setBackgroundColor(0xFF000000);
        band.setPadding(dp(16), dp(20), dp(16), dp(20));
        band.setShadowLayer(dp(5), dp(3), dp(3), 0xFF00E5FF);
        LinearLayout.LayoutParams bandParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bandParams.setMargins(0, dp(14), 0, dp(14));
        band.setLayoutParams(bandParams);
        content.addView(band);

        if (videos.isEmpty()) {
            addText("Nenhum vídeo exemplar ainda.", "#CFCFD8", 16);
        } else {
            addProfileGrid(videos);
        }
    }

    private void showPublicProfileMenu(String owner, String username, String bio, boolean blocked) {
        new AlertDialog.Builder(this)
                .setTitle(owner)
                .setItems(new CharSequence[]{
                        "Compartilhar perfil",
                        "Denunciar perfil",
                        blocked ? "Desbloquear" : "Bloquear"}, (dialog, which) -> {
                    if (which == 0) shareProfile(owner, username, bio);
                    else if (which == 1) showReportDialog("profile", owner);
                    else confirmBlock(owner, blocked);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }


    // 0.47.35: registra a denúncia no Firebase com uid + número único
    // do denunciado. Se o perfil já está aberto, usa ele; senão procura
    // pelo @/nome. Denúncia repetida da mesma pessoa não conta de novo
    // (documento determinístico no CloudSync).
    private void sendReportResolved(String targetType, String targetName,
                                    VideoStore.VideoItem reportedVideo,
                                    String reason, String details) {
        if (selectedRemoteProfile != null
                && (targetName.equals(selectedRemoteProfile.displayName)
                    || (reportedVideo != null
                        && selectedRemoteProfile.username.equals(
                                reportedVideo.ownerUsername)))) {
            CloudSync.sendReport(targetType, targetName,
                    selectedRemoteProfile.uid, reason, details,
                    selectedRemoteProfile.memberNumber,
                    selectedRemoteProfile.username);
            return;
        }
        String query = reportedVideo != null
                && reportedVideo.ownerUsername != null
                && !reportedVideo.ownerUsername.isEmpty()
                ? "@" + reportedVideo.ownerUsername : targetName;
        PublicProfileSearch.search(query, new PublicProfileSearch.Callback() {
            @Override public void onResult(
                    List<PublicProfileSearch.PublicProfile> profiles) {
                for (PublicProfileSearch.PublicProfile profile : profiles) {
                    if (profile.displayName.equals(targetName)
                            || (reportedVideo != null
                                && profile.username.equals(
                                        reportedVideo.ownerUsername))) {
                        CloudSync.sendReport(targetType, targetName,
                                profile.uid, reason, details,
                                profile.memberNumber, profile.username);
                        return;
                    }
                }
                if (!profiles.isEmpty()) {
                    PublicProfileSearch.PublicProfile profile = profiles.get(0);
                    CloudSync.sendReport(targetType, targetName,
                            profile.uid, reason, details,
                            profile.memberNumber, profile.username);
                }
            }
            @Override public void onError(String message) {}
        });
    }

    private void showReportDialog(String targetType, String targetName) {
        showReportDialog(targetType, targetName, null);
    }

    // 0.47.31 (moderação): denunciar um vídeo esconde ele na
    // hora para quem denunciou e marca para revisão/remoção;
    // motivo proibido também bloqueia o autor neste aparelho.
    private void showReportDialog(String targetType, String targetName,
                                  VideoStore.VideoItem reportedVideo) {
        String[] reasons = {"Sem camisa mostrando o tórax", "Nudez ou partes íntimas", "Sexualização de menor", "Live com exposição do corpo", "Conteúdo impróprio", "Golpe ou spam", "Assédio ou ameaça",
                "Vídeo de outra pessoa", "Outro motivo"};
        new AlertDialog.Builder(this)
                .setTitle("Denunciar " + targetName)
                .setItems(reasons, (dialog, which) -> {
                    EditText details = new EditText(this);
                    details.setHint("Conte mais, se quiser (opcional)");
                    details.setSingleLine(false);
                    details.setMinLines(2);
                    new AlertDialog.Builder(this)
                            .setTitle(reasons[which])
                            .setMessage("Ao enviar, o conteúdo some para você na hora e a denúncia fica registrada no Firebase com o número do usuário. Bloqueio permanente da conta só com duas denúncias de pessoas diferentes contra o mesmo número. Tema sexual com vestimenta adequada, sem mostrar partes íntimas, é permitido.")
                            .setView(details)
                            .setPositiveButton("Enviar denúncia", (d, w) -> {
                                VideoStore.addReport(this, targetType, targetName,
                                        reasons[which], details.getText().toString());
                                sendReportResolved(targetType, targetName,
                                        reportedVideo, reasons[which],
                                        details.getText().toString());
                                ModerationStore.recordReport(this, targetType, targetName, reasons[which]);
                                String reason = reasons[which];
                                // Regra final do Marco: tema sexual
                                // com vestimenta adequada pode;
                                // nudez, sem camisa/tórax, exposição
                                // de partes íntimas e sexualização
                                // de menor, nunca.
                                boolean prohibited = reason.contains("tórax")
                                        || reason.contains("exposição")
                                        || reason.contains("Nudez")
                                        || reason.contains("menor");
                                if (reportedVideo != null) {
                                    ModerationStore.hideReportedVideo(
                                            this, reportedVideo.id);
                                    feedItems.remove(reportedVideo);
                                    officialVideos.remove(reportedVideo);
                                    searchResults.remove(reportedVideo);
                                }
                                if (prohibited && ("profile".equals(targetType)
                                        || reportedVideo != null)) {
                                    // 0.47.35 (regra do Marco): antes de 2
                                    // denúncias de pessoas diferentes, no
                                    // máximo esconder para quem denunciou.
                                    // Bloqueio permanente só no Apoio, ao
                                    // atingir 2 denúncias contra o número.
                                    VideoStore.setBlocked(this, targetName, true);
                                    Toast.makeText(this, "Conteúdo escondido para você. "
                                            + "Denúncia registrada com o número "
                                            + "do usuário para a moderação.",
                                            Toast.LENGTH_LONG).show();
                                    show("home");
                                } else if (reportedVideo != null) {
                                    Toast.makeText(this, "Vídeo escondido para você "
                                            + "e denúncia enviada para a moderação "
                                            + "revisar e remover.",
                                            Toast.LENGTH_LONG).show();
                                    show("home");
                                } else {
                                    Toast.makeText(this, "Denúncia registrada. Obrigado por avisar.",
                                            Toast.LENGTH_LONG).show();
                                }
                            })
                            .setNegativeButton("Cancelar", null)
                            .show();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void confirmBlock(String owner, boolean currentlyBlocked) {
        new AlertDialog.Builder(this)
                .setTitle(currentlyBlocked ? "Desbloquear " + owner + "?" : "Bloquear " + owner + "?")
                .setMessage(currentlyBlocked
                        ? "Os vídeos desta pessoa voltam a aparecer para você."
                        : "Os vídeos desta pessoa somem do seu feed, você deixa de seguir e não troca mensagens com ela neste aparelho.")
                .setPositiveButton(currentlyBlocked ? "Desbloquear" : "Bloquear", (dialog, which) -> {
                    VideoStore.setBlocked(this, owner, !currentlyBlocked);
                    Toast.makeText(this, currentlyBlocked
                            ? owner + " desbloqueado." : owner + " bloqueado.", Toast.LENGTH_SHORT).show();
                    if ("conversation".equals(section)) show("conversation");
                    else {
                        content.removeAllViews();
                        showPublicProfile();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }


    // Três pontinhos do bate-papo: informações do chat, denunciar,
    // bloquear com chavinha e apagar tudo.
    private void showChatMenu(String owner, String otherUid, boolean real,
                              boolean blocked, TextView title) {
        new AlertDialog.Builder(this)
                .setTitle(owner)
                .setItems(new CharSequence[]{
                        "ℹ️ Informações do chat",
                        "🚩 Denunciar",
                        blocked ? "🔓 Bloquear (chavinha ligada)"
                                : "🔒 Bloquear (chavinha)",
                        "🗑️ Apagar tudo"}, (dialog, which) -> {
                    if (which == 0) {
                        new AlertDialog.Builder(this)
                                .setTitle("Informações do chat")
                                .setMessage("Contato: " + owner
                                        + (conversationUsername.isEmpty() ? ""
                                                : "\n@" + conversationUsername)
                                        + "\nTipo: " + (real
                                                ? "conversa real entre contas"
                                                : "conversa de exemplo neste aparelho")
                                        + "\nToque na setinha › do contato para "
                                        + "abrir o perfil e ver seguidores.\n"
                                        + "Mensagens passam pelo filtro de "
                                        + "linguagem ofensiva.")
                                .setPositiveButton("Fechar", null)
                                .show();
                    } else if (which == 1) {
                        showReportDialog("profile", owner);
                    } else if (which == 2) {
                        LinearLayout box = new LinearLayout(this);
                        box.setOrientation(LinearLayout.VERTICAL);
                        box.setPadding(dp(18), dp(8), dp(18), dp(8));
                        Switch blockSwitch = new Switch(this);
                        blockSwitch.setText(blocked
                                ? "Bloqueado (desligue para desbloquear)"
                                : "Bloquear " + owner);
                        blockSwitch.setChecked(blocked);
                        box.addView(blockSwitch);
                        new AlertDialog.Builder(this)
                                .setTitle("Bloquear com chavinha")
                                .setView(box)
                                .setPositiveButton("Salvar", (d, w) -> {
                                    boolean next = blockSwitch.isChecked();
                                    VideoStore.setBlocked(this, owner, next);
                                    if (real && !otherUid.isEmpty()) {
                                        CloudSync.setBlocked(otherUid, next);
                                    }
                                    Toast.makeText(this, next
                                            ? owner + " bloqueado."
                                            : owner + " desbloqueado.",
                                            Toast.LENGTH_SHORT).show();
                                    show("conversation");
                                })
                                .setNegativeButton("Cancelar", null)
                                .show();
                    } else {
                        new AlertDialog.Builder(this)
                                .setTitle("Apagar tudo?")
                                .setMessage(real
                                        ? "Apaga a conversa da sua tela neste "
                                                + "aparelho. As mensagens já "
                                                + "enviadas continuam no servidor "
                                                + "pelas regras atuais."
                                        : "Apaga todas as mensagens desta "
                                                + "conversa neste aparelho.")
                                .setPositiveButton("Apagar tudo", (d, w) -> {
                                    VideoStore.clearLocalConversation(this, owner);
                                    if (real) {
                                        realMessages = new ArrayList<>();
                                        VideoStore.prefs(this).edit().putLong(
                                                "chat_cleared_"
                                                        + AccountSync.currentUid()
                                                        + "_" + otherUid,
                                                System.currentTimeMillis()).apply();
                                    }
                                    Toast.makeText(this, "Conversa apagada.",
                                            Toast.LENGTH_SHORT).show();
                                    show("messages");
                                })
                                .setNegativeButton("Cancelar", null)
                                .show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showConversation() {
        String owner = conversationOwner == null || conversationOwner.isEmpty()
                ? "Criador MV" : conversationOwner;
        String otherUid = conversationUid == null ? "" : conversationUid;
        String myUid = AccountSync.currentUid();
        boolean real = !otherUid.isEmpty() && !otherUid.equals(myUid)
                && AccountSync.isSignedIn();
        boolean blocked = VideoStore.isBlocked(this, owner)
                || (!conversationUsername.isEmpty()
                        && VideoStore.isBlocked(this, "@" + conversationUsername));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, dp(12), 0, dp(8));
        TextView back = text("←", "#FFFFFF", 30, true);
        back.setGravity(Gravity.CENTER);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(52)));
        back.setOnClickListener(v -> show(conversationReturn));
        top.addView(back);
        top.addView(genericAvatarView(owner, "", dp(48), 20));
        LinearLayout nameBox = new LinearLayout(this);
        nameBox.setOrientation(LinearLayout.VERTICAL);
        nameBox.setPadding(dp(10), 0, dp(6), 0);
        nameBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView title = text(owner, "#FFFFFF", 20, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameBox.addView(title);
        TextView presence = text(conversationUsername.isEmpty()
                ? "" : "@" + conversationUsername, "#8E8E99", 14, false);
        nameBox.addView(presence);
        if (real) {
            PublicProfileSearch.findByUid(otherUid, new PublicProfileSearch.Callback() {
                @Override public void onResult(
                        List<PublicProfileSearch.PublicProfile> profiles) {
                    if (profiles.isEmpty() || !"conversation".equals(section)) return;
                    PublicProfileSearch.PublicProfile profile = profiles.get(0);
                    boolean onlineNow = Presence.isOnline(
                            profile.online, profile.lastSeenAt);
                    presence.setText(onlineNow ? "online agora"
                            : (conversationUsername.isEmpty()
                                    ? "offline" : "@" + conversationUsername));
                    presence.setTextColor(Color.parseColor(
                            onlineNow ? "#22C55E" : "#8E8E99"));
                }
                @Override public void onError(String message) {}
            });
        }
        nameBox.setOnClickListener(v -> {
            if (real && selectedRemoteProfile != null
                    && otherUid.equals(selectedRemoteProfile.uid)) {
                selectedProfileReturn = "messages";
                show("remote_profile");
            } else if (real) {
                PublicProfileSearch.findByUid(otherUid, new PublicProfileSearch.Callback() {
                    @Override public void onResult(
                            List<PublicProfileSearch.PublicProfile> profiles) {
                        if (!profiles.isEmpty()) openRemoteProfile(profiles.get(0), "messages");
                    }
                    @Override public void onError(String message) {
                        Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
            } else {
                openPublicProfile(owner, "messages");
            }
        });
        top.addView(nameBox);
        TextView videoCall = text("📹", "#22C55E", 26, true);
        videoCall.setGravity(Gravity.CENTER);
        videoCall.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(52)));
        videoCall.setOnClickListener(v -> showCallPreparedDialog(owner, true));
        top.addView(videoCall);
        TextView voiceCall = text("📞", "#22C55E", 24, true);
        voiceCall.setGravity(Gravity.CENTER);
        voiceCall.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(52)));
        voiceCall.setOnClickListener(v -> showCallPreparedDialog(owner, false));
        top.addView(voiceCall);
        TextView dots = text("⋮", "#FFFFFF", 30, true);
        dots.setGravity(Gravity.CENTER);
        dots.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(52)));
        dots.setOnClickListener(v -> showChatMenu(owner, otherUid, real, blocked,
                title));
        top.addView(dots);
        content.addView(top);

        TextView status = text(real
                ? ""
                : "Conversa de exemplo neste aparelho. Para mensagem real, abra o perfil "
                        + "de uma conta de verdade e toque em Mensagem.", "#8E8E99", 14, false);
        status.setGravity(Gravity.CENTER);
        content.addView(status);

        LinearLayout messagesBox = new LinearLayout(this);
        messagesBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(messagesBox);

        if (blocked) {
            renderLocalConversation(messagesBox, owner);
            addText("🚫 Você bloqueou esta pessoa. Desbloqueie no perfil para voltar a conversar.", "#FF8A80", 16);
            return;
        }

        String draftKey = "chat_draft_" + myUid + "_"
                + (real ? otherUid : owner.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_"));
        String draft = VideoStore.prefs(this).getString(draftKey, "");
        EditText input = new EditText(this);
        input.setHint("Digite uma mensagem");
        input.setText(draft);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.parseColor("#8E8E99"));
        input.setBackgroundResource(R.drawable.bg_chat_input);
        input.setPadding(dp(16), dp(12), dp(16), dp(12));
        input.setSingleLine(false);
        input.setMaxLines(4);
        input.setSelection(input.getText().length());
        chatVoiceInput = input;
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable editable) {
                // Rascunho separado por conta: sair e voltar não apaga o texto.
                VideoStore.prefs(MainActivity.this).edit()
                        .putString(draftKey, editable.toString()).apply();
            }
        });
        Button send = new Button(this);
        send.setText("↑");
        send.setTextSize(20);
        send.setTextColor(Color.WHITE);
        send.setBackgroundResource(R.drawable.bg_mic_green);
        send.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setPadding(0, dp(10), 0, dp(6));
        TextView emojiButton = text("😊", "#FFFFFF", 26, false);
        emojiButton.setGravity(Gravity.CENTER);
        emojiButton.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(52)));
        emojiButton.setOnClickListener(v -> {
            String[] emojis = {"😀", "😂", "❤️", "👍", "🙏", "🎉", "😍",
                    "🤔", "👏", "🔥", "💐", "🧉"};
            new AlertDialog.Builder(this)
                    .setTitle("Escolher emoji")
                    .setItems(emojis, (dialog, which) -> {
                        input.setText(input.getText().toString() + emojis[which]);
                        input.setSelection(input.getText().length());
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
        });
        inputRow.addView(emojiButton);
        input.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        inputRow.addView(input);
        TextView attachButton = text("📎", "#FFFFFF", 24, false);
        attachButton.setGravity(Gravity.CENTER);
        attachButton.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(52)));
        attachButton.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES,
                    new String[]{"image/*", "video/*"});
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(intent, REQ_CHAT_GALLERY);
        });
        inputRow.addView(attachButton);
        TextView cameraButton = text("📷", "#FFFFFF", 24, false);
        cameraButton.setGravity(Gravity.CENTER);
        cameraButton.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(52)));
        cameraButton.setOnClickListener(v -> {
            Intent intent = new Intent(
                    android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
            try {
                startActivityForResult(intent, REQ_CHAT_CAMERA);
            } catch (Exception e) {
                Toast.makeText(this, "Câmera não disponível neste aparelho.",
                        Toast.LENGTH_LONG).show();
            }
        });
        inputRow.addView(cameraButton);
        TextView micButton = text("🎙", "#FFFFFF", 24, true);
        micButton.setGravity(Gravity.CENTER);
        micButton.setBackgroundResource(R.drawable.bg_mic_green);
        LinearLayout.LayoutParams micParams = new LinearLayout.LayoutParams(dp(52), dp(52));
        micParams.setMargins(dp(4), 0, dp(4), 0);
        micButton.setLayoutParams(micParams);
        final float[] micDownY = {0f};
        micButton.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                micDownY[0] = event.getRawY();
                if (chatAudioLocked && chatRecorder != null) {
                    stopChatRecording(status);
                    return true;
                }
                startChatRecording(status);
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_MOVE) {
                // Arrastar para baixo trava a gravação.
                if (chatRecorder != null && !chatAudioLocked
                        && event.getRawY() - micDownY[0] > dp(60)) {
                    chatAudioLocked = true;
                    status.setText("🔒 Gravando travado — toque no "
                            + "microfone de novo para terminar.");
                    status.setTextColor(Color.parseColor("#22C55E"));
                }
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_UP
                    || event.getAction() == MotionEvent.ACTION_CANCEL) {
                if (chatRecorder != null && !chatAudioLocked) {
                    stopChatRecording(status);
                }
                return true;
            }
            return false;
        });
        inputRow.addView(micButton);
        inputRow.addView(send);
        content.addView(inputRow);

        if (real) {
            realMessages = new ArrayList<>();
            renderRealConversation(messagesBox, owner, myUid, "Carregando mensagens...");
            String listenerKey = myUid + "|" + otherUid;
            stopConversationListener();
            conversationListenerKey = listenerKey;
            conversationListener = RealMessages.listen(otherUid,
                    new RealMessages.MessagesCallback() {
                        @Override public void onResult(List<RealMessages.Message> messages) {
                            if (!"conversation".equals(section)
                                    || !listenerKey.equals(conversationListenerKey)
                                    || !myUid.equals(AccountSync.currentUid())
                                    || !otherUid.equals(conversationUid)) return;
                            StringBuilder sig = new StringBuilder();
                            for (RealMessages.Message m : messages) {
                                sig.append(m.id).append(':')
                                   .append(m.createdAt).append(':')
                                   .append(m.pending ? 1 : 0).append(';');
                            }
                            String signature = sig.toString();
                            realMessages = messages;
                            if (signature.equals(conversationRenderSignature)) {
                                return;
                            }
                            conversationRenderSignature = signature;
                            renderRealConversation(messagesBox, owner, myUid, "");
                            scrollConversationToEnd();
                        }

                        @Override public void onError(String message) {
                            if (!"conversation".equals(section)
                                    || !listenerKey.equals(conversationListenerKey)) return;
                            status.setText(message);
                            status.setTextColor(Color.parseColor("#FF8A80"));
                            renderRealConversation(messagesBox, owner, myUid, "");
                        }
                    });
        } else {
            renderLocalConversation(messagesBox, owner);
        }

        send.setOnClickListener(v -> {
            if (sendingMessage) return;
            if (chatAudioReady && chatAudioFile != null
                    && chatAudioFile.isFile()) {
                sendChatAudio(owner, otherUid, real, status,
                        messagesBox, send);
                return;
            }
            String value = input.getText().toString().trim();
            if (value.isEmpty()) {
                Toast.makeText(this, "Escreva uma mensagem primeiro.", Toast.LENGTH_SHORT).show();
                input.requestFocus();
                return;
            }
            if (!real) {
                VideoStore.addLocalMessage(this, owner, value);
                input.setText("");
                VideoStore.prefs(this).edit().remove(draftKey).apply();
                renderLocalConversation(messagesBox, owner);
                scrollConversationToEnd();
                return;
            }
            sendingMessage = true;
            send.setEnabled(false);
            send.setText("…");
            status.setText("Enviando mensagem...");
            status.setTextColor(Color.parseColor("#8E8E99"));
            RealMessages.send(otherUid, value, new RealMessages.SendCallback() {
                @Override public void onSuccess(RealMessages.Message message) {
                    sendingMessage = false;
                    // Só limpa depois que o Firestore confirmou a gravação.
                    if (value.equals(input.getText().toString().trim())) {
                        input.setText("");
                        VideoStore.prefs(MainActivity.this).edit().remove(draftKey).apply();
                    }
                    send.setEnabled(true);
                    send.setText("↑");
                    status.setText("Mensagem enviada.");
                    status.setTextColor(Color.parseColor("#8E8E99"));
                    boolean already = false;
                    for (RealMessages.Message existing : realMessages) {
                        if (existing.id.equals(message.id)) already = true;
                    }
                    if (!already) {
                        realMessages.add(message);
                        renderRealConversation(messagesBox, owner, myUid, "");
                    }
                    scrollConversationToEnd();
                }

                @Override public void onError(String message) {
                    sendingMessage = false;
                    send.setEnabled(true);
                    send.setText("↑");
                    // Não limpa nem pede para digitar de novo: o texto fica no campo.
                    status.setText(message);
                    status.setTextColor(Color.parseColor("#FF8A80"));
                    Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                    input.requestFocus();
                }
            });
        });
    }

    // 0.47.44: áudio do bate-papo — segurar o microfone verde
    // grava a voz, arrastar para baixo trava, soltar (ou tocar de
    // novo travado) termina e mostra o áudio gravado; a setinha
    // para cima envia. Sem Storage/Blaze: áudio curto comprimido
    // (AAC 16 kbps, até 60 s) em base64 no documento da mensagem.
    private TextView chatStatusView;

    private void stopChatRecorderOnLeave() {
        if (chatRecorder != null) {
            try { chatRecorder.stop(); } catch (Exception ignored) { }
            try { chatRecorder.release(); } catch (Exception ignored) { }
            chatRecorder = null;
        }
        chatAudioLocked = false;
        chatAudioReady = false;
    }

    private void startChatRecording(TextView status) {
        chatStatusView = status;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{
                    Manifest.permission.RECORD_AUDIO}, REQ_CHAT_MIC);
            return;
        }
        try {
            chatAudioFile = new java.io.File(getCacheDir(),
                    "chat_audio_" + System.currentTimeMillis() + ".m4a");
            chatRecorder = new MediaRecorder();
            chatRecorder.setAudioSource(
                    MediaRecorder.AudioSource.MIC);
            chatRecorder.setOutputFormat(
                    MediaRecorder.OutputFormat.MPEG_4);
            chatRecorder.setAudioEncoder(
                    MediaRecorder.AudioEncoder.AAC);
            chatRecorder.setAudioEncodingBitRate(16000);
            chatRecorder.setAudioSamplingRate(16000);
            chatRecorder.setMaxDuration(60000);
            chatRecorder.setOutputFile(
                    chatAudioFile.getAbsolutePath());
            chatRecorder.prepare();
            chatRecorder.start();
            chatAudioStartedAt = System.currentTimeMillis();
            chatAudioLocked = false;
            chatAudioReady = false;
            status.setText("🎙 Gravando… solte para terminar, ou "
                    + "arraste para baixo para travar.");
            status.setTextColor(Color.parseColor("#22C55E"));
        } catch (Exception e) {
            if (chatRecorder != null) {
                try { chatRecorder.release(); }
                catch (Exception ignored) { }
                chatRecorder = null;
            }
            Toast.makeText(this, "Não consegui gravar o áudio "
                    + "neste aparelho.", Toast.LENGTH_LONG).show();
        }
    }

    private void stopChatRecording(TextView status) {
        if (chatRecorder == null) return;
        chatAudioDurationMs = System.currentTimeMillis()
                - chatAudioStartedAt;
        try {
            chatRecorder.stop();
        } catch (Exception ignored) { }
        try { chatRecorder.release(); } catch (Exception ignored) { }
        chatRecorder = null;
        chatAudioLocked = false;
        if (chatAudioDurationMs < 700 || chatAudioFile == null
                || !chatAudioFile.isFile()
                || chatAudioFile.length() == 0) {
            chatAudioReady = false;
            status.setText("Áudio muito curto. Segure o microfone "
                    + "verde e fale.");
            status.setTextColor(Color.parseColor("#FF8A80"));
            return;
        }
        chatAudioReady = true;
        long seconds = Math.max(1, chatAudioDurationMs / 1000);
        status.setText("🎧 Áudio gravado (" + seconds
                + "s) — aperte a setinha ↑ para enviar.");
        status.setTextColor(Color.parseColor("#22C55E"));
    }

    private void sendChatAudio(String owner, String otherUid,
                               boolean real, TextView status,
                               LinearLayout messagesBox, Button send) {
        if (!real) {
            VideoStore.addLocalMessage(this, owner,
                    "🎧 Áudio (" + Math.max(1,
                            chatAudioDurationMs / 1000) + "s)");
            chatAudioReady = false;
            renderLocalConversation(messagesBox, owner);
            scrollConversationToEnd();
            return;
        }
        sendingMessage = true;
        send.setEnabled(false);
        status.setText("Enviando áudio...");
        status.setTextColor(Color.parseColor("#8E8E99"));
        final java.io.File file = chatAudioFile;
        final long duration = chatAudioDurationMs;
        new Thread(() -> {
            String base64 = "";
            try {
                byte[] bytes = java.nio.file.Files.readAllBytes(
                        file.toPath());
                if (bytes.length > 700_000) {
                    throw new IllegalStateException("grande");
                }
                base64 = android.util.Base64.encodeToString(
                        bytes, android.util.Base64.NO_WRAP);
            } catch (Exception ignored) { }
            final String audioData = base64;
            runOnUiThread(() -> {
                if (audioData.isEmpty()) {
                    sendingMessage = false;
                    send.setEnabled(true);
                    status.setText("Áudio grande demais (máximo "
                            + "60 segundos). Grave um mais curto.");
                    status.setTextColor(Color.parseColor("#FF8A80"));
                    return;
                }
                RealMessages.sendAudio(otherUid, audioData, duration,
                        new RealMessages.SendCallback() {
                            @Override public void onSuccess(
                                    RealMessages.Message message) {
                                sendingMessage = false;
                                chatAudioReady = false;
                                send.setEnabled(true);
                                status.setText("Áudio enviado.");
                                status.setTextColor(
                                        Color.parseColor("#8E8E99"));
                                boolean already = false;
                                for (RealMessages.Message existing
                                        : realMessages) {
                                    if (existing.id.equals(message.id)) {
                                        already = true;
                                    }
                                }
                                if (!already) {
                                    realMessages.add(message);
                                    renderRealConversation(messagesBox,
                                            owner,
                                            AccountSync.currentUid(), "");
                                }
                                scrollConversationToEnd();
                            }
                            @Override public void onError(String message) {
                                sendingMessage = false;
                                send.setEnabled(true);
                                status.setText(message);
                                status.setTextColor(
                                        Color.parseColor("#FF8A80"));
                                Toast.makeText(MainActivity.this, message,
                                        Toast.LENGTH_LONG).show();
                            }
                        });
            });
        }).start();
    }

    private View chatAudioBubble(RealMessages.Message message,
                                 boolean mine) {
        long seconds = Math.max(1, message.audioDurationMs / 1000);
        View bubble = chatBubble("🎧 Áudio (" + seconds
                + "s) — toque para ouvir", mine, message.createdAt);
        bubble.setOnClickListener(v -> {
            new Thread(() -> {
                try {
                    byte[] bytes = android.util.Base64.decode(
                            message.audioData, android.util.Base64.DEFAULT);
                    java.io.File file = new java.io.File(getCacheDir(),
                            "chat_play_" + message.id + ".m4a");
                    java.io.FileOutputStream out =
                            new java.io.FileOutputStream(file);
                    out.write(bytes);
                    out.close();
                    runOnUiThread(() -> {
                        try {
                            if (localPlayer != null) {
                                localPlayer.release();
                            }
                            localPlayer = new MediaPlayer();
                            localPlayer.setDataSource(
                                    file.getAbsolutePath());
                            localPlayer.prepare();
                            localPlayer.start();
                        } catch (Exception e) {
                            Toast.makeText(this, "Não consegui tocar "
                                    + "este áudio.", Toast.LENGTH_LONG)
                                    .show();
                        }
                    });
                } catch (Exception ignored) { }
            }).start();
        });
        return bubble;
    }

    private View chatBubble(String messageText, boolean mine, long createdAt) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.HORIZONTAL);
        wrapper.setGravity(mine ? Gravity.END : Gravity.START);
        LinearLayout bubble = new LinearLayout(this);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setBackgroundResource(mine
                ? R.drawable.bg_bubble_mine : R.drawable.bg_bubble_theirs);
        bubble.setPadding(dp(14), dp(10), dp(14), dp(8));
        LinearLayout.LayoutParams bubbleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bubbleParams.setMargins(mine ? dp(64) : dp(4), dp(4),
                mine ? dp(4) : dp(64), dp(4));
        bubble.setLayoutParams(bubbleParams);
        bubble.addView(text(messageText, "#FFFFFF", 17, false));
        if (createdAt > 0) {
            String time = new java.text.SimpleDateFormat("HH:mm", Locale.ROOT)
                    .format(new java.util.Date(createdAt));
            TextView timeView = text(time + (mine ? "  ✓✓" : ""),
                    "#B9E7CC", 12, false);
            timeView.setGravity(Gravity.END);
            bubble.addView(timeView);
        }
        wrapper.addView(bubble);
        return wrapper;
    }

    private View chatMediaBubble(RealMessages.Message message,
                                 boolean mine) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.HORIZONTAL);
        wrapper.setGravity(mine ? Gravity.END : Gravity.START);
        LinearLayout bubble = new LinearLayout(this);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setBackgroundResource(mine
                ? R.drawable.bg_bubble_mine : R.drawable.bg_bubble_theirs);
        bubble.setPadding(dp(8), dp(8), dp(8), dp(8));
        LinearLayout.LayoutParams bubbleParams =
                new LinearLayout.LayoutParams(dp(240),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        bubbleParams.setMargins(mine ? dp(64) : dp(4), dp(4),
                mine ? dp(4) : dp(64), dp(4));
        bubble.setLayoutParams(bubbleParams);
        if ("image".equals(message.kind)) {
            ImageView image = new ImageView(this);
            image.setAdjustViewBounds(true);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(240)));
            bubble.addView(image);
            String cacheKey = "chat:" + message.id;
            Bitmap cached;
            synchronized (thumbCache) {
                cached = thumbCache.get(cacheKey);
            }
            if (cached != null) {
                image.setImageBitmap(cached);
            } else {
                // 0.47.64 (ANR): foto do chat decodifica na fila
                // de 2, reduzida para a bolha, com cache. Antes
                // era uma thread e bitmap cheio por foto, a cada
                // snapshot da conversa.
                THUMB_EXECUTOR.execute(() -> {
                    try {
                        if (!"conversation".equals(section)) return;
                        byte[] bytes = android.util.Base64.decode(
                                message.mediaData,
                                android.util.Base64.DEFAULT);
                        android.graphics.BitmapFactory.Options bounds =
                                new android.graphics.BitmapFactory.Options();
                        bounds.inJustDecodeBounds = true;
                        android.graphics.BitmapFactory.decodeByteArray(
                                bytes, 0, bytes.length, bounds);
                        int sample = 1;
                        while (bounds.outWidth / sample > 720
                                || bounds.outHeight / sample > 720) {
                            sample *= 2;
                        }
                        android.graphics.BitmapFactory.Options options =
                                new android.graphics.BitmapFactory.Options();
                        options.inSampleSize = sample;
                        Bitmap bitmap = android.graphics.BitmapFactory
                                .decodeByteArray(bytes, 0, bytes.length,
                                        options);
                        if (bitmap == null) return;
                        synchronized (thumbCache) {
                            thumbCache.put(cacheKey, bitmap);
                            trimThumbCacheLocked();
                        }
                        runOnUiThread(() -> {
                            if ("conversation".equals(section)
                                    && image.getParent() != null) {
                                image.setImageBitmap(bitmap);
                            }
                        });
                    } catch (Exception ignored) { }
                });
            }
        } else {
            TextView play = text("▶ Vídeo — toque para assistir",
                    "#FFFFFF", 17, true);
            play.setGravity(Gravity.CENTER);
            play.setPadding(dp(10), dp(28), dp(10), dp(28));
            bubble.addView(play);
            bubble.setOnClickListener(v -> new Thread(() -> {
                try {
                    byte[] bytes = android.util.Base64.decode(
                            message.mediaData,
                            android.util.Base64.DEFAULT);
                    java.io.File file = new java.io.File(getCacheDir(),
                            "chat_video_" + message.id + ".mp4");
                    java.io.FileOutputStream out =
                            new java.io.FileOutputStream(file);
                    out.write(bytes);
                    out.close();
                    runOnUiThread(() -> {
                        // Toca dentro do Via Láxia mesmo.
                        VideoView player = new VideoView(this);
                        player.setVideoPath(file.getAbsolutePath());
                        android.widget.MediaController controls =
                                new android.widget.MediaController(this);
                        controls.setAnchorView(player);
                        player.setMediaController(controls);
                        AlertDialog dialog = new AlertDialog.Builder(this)
                                .setView(player)
                                .setPositiveButton("Fechar", null)
                                .show();
                        dialog.setOnDismissListener(d -> {
                            try { player.stopPlayback(); }
                            catch (Exception ignored) { }
                        });
                        player.setOnPreparedListener(mp -> player.start());
                        player.setOnErrorListener((mp, what, extra) -> {
                            Toast.makeText(this, "Não consegui tocar "
                                    + "este vídeo neste aparelho.",
                                    Toast.LENGTH_LONG).show();
                            dialog.dismiss();
                            return true;
                        });
                    });
                } catch (Exception ignored) { }
            }).start());
        }
        if (message.createdAt > 0) {
            String time = new java.text.SimpleDateFormat("HH:mm",
                    Locale.ROOT).format(new java.util.Date(
                            message.createdAt));
            TextView timeView = text(time + (mine ? "  ✓✓" : ""),
                    "#B9E7CC", 12, false);
            timeView.setGravity(Gravity.END);
            bubble.addView(timeView);
        }
        wrapper.addView(bubble);
        return wrapper;
    }

    // Clipe/câmera de verdade: foto é reduzida/comprimida e
    // vídeo curtinho vai como arquivo, nos limites atuais sem
    // Storage (base64 no documento, igual ao áudio). Grande
    // demais avisa com clareza — nada de texto fingindo foto.
    private void sendChatMedia(Uri uri, Bitmap cameraBitmap) {
        String owner = conversationOwner == null
                || conversationOwner.isEmpty()
                ? "Criador MV" : conversationOwner;
        if (conversationUid == null || conversationUid.isEmpty()
                || !AccountSync.isSignedIn()) {
            Toast.makeText(this, "Abra o perfil real da outra conta "
                    + "para enviar foto ou vídeo de verdade.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, "Enviando…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String kind = "image";
            String mime = "image/jpeg";
            String label = "📷 Foto";
            String base64 = "";
            String error = "";
            try {
                String type = uri == null ? "image/jpeg"
                        : getContentResolver().getType(uri);
                if (type != null && type.startsWith("video/")) {
                    kind = "video";
                    mime = type;
                    label = "🎬 Vídeo";
                    java.io.InputStream in =
                            getContentResolver().openInputStream(uri);
                    java.io.ByteArrayOutputStream bytes =
                            new java.io.ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        bytes.write(buffer, 0, read);
                        if (bytes.size() > 700_000) break;
                    }
                    in.close();
                    if (bytes.size() > 700_000) {
                        error = "Vídeo grande demais para enviar "
                                + "agora (limite de vídeo bem "
                                + "curtinho). Escolha um menor.";
                    } else {
                        base64 = android.util.Base64.encodeToString(
                                bytes.toByteArray(),
                                android.util.Base64.NO_WRAP);
                    }
                } else {
                    Bitmap bitmap = cameraBitmap;
                    if (bitmap == null && uri != null) {
                        java.io.InputStream in = getContentResolver()
                                .openInputStream(uri);
                        bitmap = android.graphics.BitmapFactory
                                .decodeStream(in);
                        in.close();
                    }
                    if (bitmap == null) {
                        error = "Não consegui ler essa foto.";
                    } else {
                        int maxSide = 960;
                        int w = bitmap.getWidth();
                        int h = bitmap.getHeight();
                        if (Math.max(w, h) > maxSide) {
                            float scale = (float) maxSide
                                    / Math.max(w, h);
                            bitmap = Bitmap.createScaledBitmap(bitmap,
                                    Math.max(1, Math.round(w * scale)),
                                    Math.max(1, Math.round(h * scale)),
                                    true);
                        }
                        java.io.ByteArrayOutputStream bytes =
                                new java.io.ByteArrayOutputStream();
                        int quality = 80;
                        bitmap.compress(Bitmap.CompressFormat.JPEG,
                                quality, bytes);
                        while (bytes.size() > 650_000
                                && quality > 40) {
                            quality -= 15;
                            bytes.reset();
                            bitmap.compress(
                                    Bitmap.CompressFormat.JPEG,
                                    quality, bytes);
                        }
                        if (bytes.size() > 700_000) {
                            error = "Foto grande demais para enviar "
                                    + "agora. Escolha uma menor.";
                        } else {
                            base64 = android.util.Base64
                                    .encodeToString(
                                            bytes.toByteArray(),
                                            android.util.Base64.NO_WRAP);
                        }
                    }
                }
            } catch (Exception e) {
                error = "Não consegui enviar esse arquivo agora.";
            }
            final String fKind = kind;
            final String fMime = mime;
            final String fLabel = label;
            final String fBase64 = base64;
            final String fError = error;
            runOnUiThread(() -> {
                if (!fError.isEmpty() || fBase64.isEmpty()) {
                    Toast.makeText(this, fError.isEmpty()
                            ? "Não consegui enviar esse arquivo agora."
                            : fError, Toast.LENGTH_LONG).show();
                    return;
                }
                RealMessages.sendMedia(conversationUid, fKind, fBase64,
                        fMime, fLabel, new RealMessages.SendCallback() {
                    @Override public void onSuccess(
                            RealMessages.Message message) {
                        Toast.makeText(MainActivity.this,
                                fLabel + " enviado!",
                                Toast.LENGTH_SHORT).show();
                        boolean already = false;
                        for (RealMessages.Message existing
                                : realMessages) {
                            if (existing.id.equals(message.id)) {
                                already = true;
                            }
                        }
                        if (!already) {
                            realMessages.add(message);
                        }
                        if ("conversation".equals(section)) {
                            show("conversation");
                        }
                    }
                    @Override public void onError(String message) {
                        Toast.makeText(MainActivity.this, message,
                                Toast.LENGTH_LONG).show();
                    }
                });
            });
        }).start();
    }

    private void renderRealConversation(LinearLayout box, String owner, String myUid,
                                        String loadingText) {
        box.removeAllViews();
        if (!loadingText.isEmpty() && realMessages.isEmpty()) {
            box.addView(text(loadingText, "#CFCFD8", 16, false));
            return;
        }
        if (realMessages.isEmpty()) {
            box.addView(text("Nenhuma mensagem ainda. Diga oi para " + owner + ".",
                    "#CFCFD8", 16, false));
            return;
        }
        TextView today = text("Hoje", "#CFCFD8", 13, true);
        today.setGravity(Gravity.CENTER);
        today.setPadding(0, dp(10), 0, dp(6));
        box.addView(today);
        // 0.47.64 (ANR): desenha as 100 mais recentes; conversa
        // com 300 baloes/fotos nao reconstrói tudo a cada aviso.
        int start = Math.max(0, realMessages.size() - 100);
        if (start > 0) {
            TextView older = text("Mensagens mais antigas guardadas no Firebase",
                    "#CFCFD8", 13, false);
            older.setGravity(Gravity.CENTER);
            older.setPadding(0, dp(6), 0, dp(6));
            box.addView(older);
        }
        for (int i = start; i < realMessages.size(); i++) {
            RealMessages.Message message = realMessages.get(i);
            boolean mine = myUid.equals(message.senderUid);
            if ("audio".equals(message.kind)
                    && message.audioData != null
                    && !message.audioData.isEmpty()) {
                box.addView(chatAudioBubble(message, mine));
            } else if (("image".equals(message.kind)
                    || "video".equals(message.kind))
                    && message.mediaData != null
                    && !message.mediaData.isEmpty()) {
                box.addView(chatMediaBubble(message, mine));
            } else {
                box.addView(chatBubble(CleanText.clean(message.text)
                        + (message.pending ? "  · enviando..." : ""),
                        mine, message.createdAt));
            }
        }
    }

    private void renderLocalConversation(LinearLayout box, String owner) {
        box.removeAllViews();
        List<String> messages = VideoStore.localMessages(this, owner);
        if (messages.isEmpty()) {
            box.addView(text("Nenhuma mensagem ainda. Diga oi para " + owner + ".",
                    "#CFCFD8", 16, false));
            return;
        }
        TextView today = text("Hoje", "#CFCFD8", 13, true);
        today.setGravity(Gravity.CENTER);
        today.setPadding(0, dp(10), 0, dp(6));
        box.addView(today);
        for (String message : messages) {
            box.addView(chatBubble(CleanText.clean(message), true, 0L));
        }
    }

    private void scrollConversationToEnd() {
        contentScroll.post(() -> contentScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void showCreatorStats() {
        addLightHeader("Central do Criador", creatorReturn);
        SharedPreferences prefs = VideoStore.prefs(this);
        List<VideoStore.VideoItem> mine = VideoStore.loadForAccount(this, AccountSync.currentUid(), true);
        int published = 0;
        int privateOrDraft = 0;
        int views = 0;
        int likes = 0;
        int comments = 0;
        int shares = 0;
        for (VideoStore.VideoItem video : mine) {
            if (!video.draft && !VideoStore.isPrivate(this, video.id)) published++;
            else privateOrDraft++;
            views += VideoStore.viewCount(this, video);
            likes += video.baseLikes + (VideoStore.isLiked(this, video.id) ? 1 : 0);
            comments += video.baseComments + VideoStore.comments(this, video.id).size();
            shares += VideoStore.shareCount(this, video);
        }
        int following = 0;
        for (String owner : uniqueOwnerNames()) {
            if (VideoStore.isFollowing(this, owner)) following++;
        }
        int followers = prefs.getInt("profile_followers", 0);
        if (AccountSync.currentUid().equals(realCountsUid) && realFollowerCount >= 0) {
            followers = (int) Math.min(Integer.MAX_VALUE, realFollowerCount);
        }
        likes = receivedLikesCount(mine);
        final int followerTotal = followers;

        LinearLayout card = lightCard();
        card.addView(text(badgeLine(published, likes, followers), "#111111", 20, true));
        card.addView(text("Vídeos publicados: " + published
                + "\nPrivados/rascunhos: " + privateOrDraft
                + "\nVisualizações: " + formatCount(views)
                + "\nCurtidas: " + formatCount(likes)
                + "\nComentários: " + formatCount(comments)
                + "\nCompartilhamentos: " + formatCount(shares)
                + "\nSeguidores: " + formatCount(followers)
                + "\nSeguindo: " + formatCount(following), "#333333", 17, false));
        content.addView(card);

        // Ganhos por views (preparado, sem promessa de ganho garantido).
        creatorCard("💰 Ganhos por visualizações",
                "Suas visualizações: " + formatCount(views) + ".\n"
                + "Área preparada para ganhos por views quando o programa oficial "
                + "de criadores estiver ligado, com regras claras de pagamento. "
                + "Sem promessa de ganho garantido: depende de views reais, "
                + "regras do programa, impostos e taxas.");

        // Programação de receita de anúncio: 250 seguidores + live.
        boolean adReady = followers >= 250;
        creatorCard("📺 Programação de receita de anúncio",
                (adReady
                    ? "Você já tem 250+ seguidores: requisito de seguidores cumprido "
                            + "para live com anúncios quando o programa oficial abrir.\n"
                    : "Faltam " + (250 - followers) + " seguidores para os 250 da "
                            + "live com receita de anúncio.\n")
                + "Com 250 seguidores e fazendo live, anúncios de empresas grandes "
                + "podem aparecer nas lives — somente depois de parceria/programa "
                + "oficial de anúncios do Via Láxia, com contrato e regras claras. "
                + "Hoje esta tela é preparada: nenhum anúncio real, nenhuma marca "
                + "contratada e nenhuma receita garantida. Sem anúncio de bets, "
                + "casa de aposta ou azar: só mercadorias do dia a dia.");
        Button adInterest = button(prefs.getBoolean("creator_ad_interest", false)
                ? "Interesse em anúncios na live registrado ✓"
                : "Tenho interesse em anúncios na live", false);
        adInterest.setOnClickListener(v -> {
            prefs.edit().putBoolean("creator_ad_interest", true).apply();
            Toast.makeText(this, "Interesse registrado. Avisamos quando o "
                    + "programa oficial de anúncios abrir.", Toast.LENGTH_LONG).show();
            show("creator");
        });
        content.addView(adInterest);

        // Tarefas: remunerada, criador e afiliado (preparadas).
        creatorCard("✅ Tarefa remunerada",
                "Tarefas pagas de empresas parceiras aparecem aqui quando houver "
                + "campanha oficial (ex.: divulgar produto com regras claras). "
                + "Nenhuma tarefa paga ativa neste teste e sem ganho garantido.");
        creatorCard("🎬 Tarefa do criador",
                "Publique vídeos saudáveis toda semana, responda comentários e "
                + "faça live (250+ seguidores) para subir de distintivo e ficar "
                + "pronto para tarefas e anúncios quando o programa abrir.");
        creatorCard("🤝 Tarefa de afiliado",
                "Área preparada para indicar produtos de parceiros oficiais com "
                + "link de afiliado e comissão combinada antes. Sem parceria "
                + "oficial, nenhum link de afiliado é gerado e nada é prometido.");

        // Distintivo.
        creatorCard("🏅 Distintivo",
                badgeLine(published, likes, followers)
                + "\nNíveis: 1 Bronze → 2 Prata → 3 Ouro → 4 Platina → "
                + "5 Água-marinha → 6 Alexandrita → 7 Diamante. "
                + "Sobe com vídeos publicados, curtidas e seguidores.");

        // Comércio do criador: 500 seguidores.
        boolean commerceReady = followers >= 500;
        creatorCard("🛍️ Comércio do criador",
                commerceReady
                    ? "Você tem 500+ seguidores: pode anunciar e vender no "
                            + "comércio do criador respeitando as diretrizes "
                            + "(produto legal, preço claro, nada proibido, "
                            + "direitos autorais respeitados)."
                    : "Com 500 seguidores você libera o comércio do criador para "
                            + "anunciar e vender respeitando as diretrizes. "
                            + "Faltam " + (500 - followers) + " seguidores.");
        Button shop = button(commerceReady
                ? "Abrir Shopping do criador" : "Shopping (libera com 500 seguidores)",
                false);
        shop.setOnClickListener(v -> {
            if (commerceReady) show("mv_shop");
            else Toast.makeText(this, "Faltam " + (500 - followerTotal)
                    + " seguidores para o comércio do criador.",
                    Toast.LENGTH_LONG).show();
        });
        content.addView(shop);

        // Verificação de criador: 500 seguidores.
        boolean verifyReady = followers >= 500;
        boolean verifyAsked = prefs.getBoolean("creator_verify_requested", false);
        creatorCard("✔️ Verificação de criador",
                verifyAsked
                    ? "Pedido de verificação registrado. A equipe confere conta, "
                            + "conteúdo saudável e direitos autorais antes de aprovar."
                    : verifyReady
                    ? "Você tem 500+ seguidores: pode pedir a verificação de "
                            + "criador do Via Láxia."
                    : "Verificação de criador libera com 500 seguidores. Faltam "
                            + (500 - followers) + ".");
        if (verifyReady && !verifyAsked) {
            Button verify = button("Pedir verificação de criador", true);
            verify.setOnClickListener(v -> {
                prefs.edit().putBoolean("creator_verify_requested", true).apply();
                Toast.makeText(this, "Pedido registrado para análise da equipe.",
                        Toast.LENGTH_LONG).show();
                show("creator");
            });
            content.addView(verify);
        }

        // Família: casinha F com 1500 seguidores.
        boolean familyReady = followers >= 1500;
        String familyName = prefs.getString("creator_family_name", "");
        creatorCard("🏠 Família F",
                !familyName.isEmpty()
                    ? "Sua família: " + familyName + "\nMembros: "
                            + prefs.getString("creator_family_members", "—")
                            + "\nDentro da família dá para selecionar pessoas, "
                            + "interagir, publicar e fazer live para a família "
                            + "(live continua pedindo 250+ seguidores e a política "
                            + "saudável vale igual)."
                    : familyReady
                    ? "Você tem 1500+ seguidores: pode criar sua família (casinha F), "
                            + "selecionar pessoas, interagir, publicar e fazer live "
                            + "dentro da família."
                    : "A casinha F (Família) libera com 1500 seguidores para criar "
                            + "família, selecionar pessoas, interagir, publicar e "
                            + "fazer live dentro da família. Faltam "
                            + (1500 - followers) + " seguidores.");
        if (familyReady && familyName.isEmpty()) {
            EditText familyInput = input("Nome da sua família", "");
            content.addView(familyInput);
            EditText membersInput = input("Pessoas da família (@ separados por vírgula)", "");
            content.addView(membersInput);
            Button createFamily = button("Criar família 🏠 F", true);
            createFamily.setOnClickListener(v -> {
                String name = clean(familyInput, "");
                if (name.isEmpty()) {
                    Toast.makeText(this, "Escreva o nome da família.",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                prefs.edit().putString("creator_family_name", name)
                        .putString("creator_family_members",
                                clean(membersInput, "—")).apply();
                Toast.makeText(this, "Família " + name + " criada!",
                        Toast.LENGTH_LONG).show();
                show("creator");
            });
            content.addView(createFamily);
        }
        if (!familyName.isEmpty()) {
            Button familyPost = button("Publicar para a família", false);
            familyPost.setOnClickListener(v -> showPostChooser());
            content.addView(familyPost);
            Button familyLive = button("Live para a família", false);
            familyLive.setOnClickListener(v ->
                    startActivity(new Intent(this, LiveActivity.class)));
            content.addView(familyLive);
        }

        Button gifts = button("🎁 Presentes e diamantes 💎", true);
        gifts.setOnClickListener(v -> show("gifts"));
        content.addView(gifts);
        Button credit = button("Via Láxia Crédito", false);
        credit.setOnClickListener(v -> show("mv_credit"));
        content.addView(credit);

        // Sugestões de pessoas para seguir.
        TextView suggestionsTitle = text("Sugestões de pessoas para seguir",
                "#111111", 22, true);
        suggestionsTitle.setPadding(0, dp(22), 0, dp(6));
        content.addView(suggestionsTitle);
        LinearLayout suggestions = new LinearLayout(this);
        suggestions.setOrientation(LinearLayout.VERTICAL);
        suggestions.addView(text("Carregando sugestões...", "#666666", 16, false));
        content.addView(suggestions);
        if (!AccountSync.isSignedIn()) {
            suggestions.removeAllViews();
            suggestions.addView(text("Entre na sua conta para ver sugestões reais.",
                    "#666666", 16, false));
        } else {
            PublicProfileSearch.search("", new PublicProfileSearch.Callback() {
                @Override public void onResult(
                        List<PublicProfileSearch.PublicProfile> profiles) {
                    if (!"creator".equals(section)) return;
                    suggestions.removeAllViews();
                    int shown = 0;
                    for (PublicProfileSearch.PublicProfile profile : profiles) {
                        if (profile.uid.equals(AccountSync.currentUid())) continue;
                        if (shown++ >= 10) break;
                        LinearLayout row = lightCard();
                        boolean onlineNow = Presence.isOnline(
                                profile.online, profile.lastSeenAt);
                        row.addView(text((onlineNow ? "🔵 " : "👤 ")
                                + profile.displayName + "  @" + profile.username
                                + (onlineNow ? "  · online" : "")
                                + "\nSeguidores: " + formatCount(
                                        (int) Math.min(Integer.MAX_VALUE,
                                                profile.followerCount))
                                + "  ·  Curtidas: " + formatCount(
                                        (int) Math.min(Integer.MAX_VALUE,
                                                profile.likeCount)),
                                "#111111", 16, true));
                        Button follow = button("Seguir", false);
                        follow.setTextColor(Color.WHITE);
                        follow.setBackgroundResource(R.drawable.bg_button_pine);
                        follow.setOnClickListener(v -> {
                            follow.setEnabled(false);
                            RealFollows.setFollowing(profile.uid, true,
                                    new RealFollows.Callback() {
                                        @Override public void onSuccess(
                                                boolean nowFollowing) {
                                            follow.setText(nowFollowing
                                                    ? "Seguindo ✓" : "Seguir");
                                            follow.setEnabled(!nowFollowing);
                                            setLocalFollowingKeys(
                                                    profile.displayName,
                                                    profile.username,
                                                    profile.uid, nowFollowing);
                                        }
                                        @Override public void onError(String message) {
                                            follow.setEnabled(true);
                                            Toast.makeText(MainActivity.this, message,
                                                    Toast.LENGTH_LONG).show();
                                        }
                                    });
                        });
                        row.addView(follow);
                        row.setOnClickListener(v -> openRemoteProfile(profile, "creator"));
                        suggestions.addView(row);
                    }
                    if (shown == 0) {
                        suggestions.addView(text(
                                "Nenhuma sugestão agora. Procure pessoas pelo "
                                        + "lápis do Bate-papo ou em Adicionar amigos.",
                                "#666666", 16, false));
                    }
                }
                @Override public void onError(String message) {
                    if (!"creator".equals(section)) return;
                    suggestions.removeAllViews();
                    suggestions.addView(text(message, "#B00020", 16, false));
                }
            });
        }
    }


    // 0.47.79 (Marco): seção própria da Loja de diamantes,
    // aberta pelo botão acima da Loja normal no perfil.
    // Todos os valores da grade PixDiamonds (2 a 500; 10 =
    // R$ 5,00); escolheu e confirmou em "Continuar para
    // pagamento", o Pix aparece na hora (startPixPayment,
    // mesmo fluxo de sempre). Só botões leves e o ouvinte de
    // saldo já existente, desligado ao sair — sem ANR.
    private void showDiamondShop() {
        addLightHeader("💎 Loja de diamantes", "profile");
        if (!AccountSync.isSignedIn()) {
            creatorCard("💎 Loja de diamantes",
                    "Entre na sua conta para comprar diamantes e ver seu saldo. "
                    + "O saldo fica guardado na sua conta no Firebase, não só "
                    + "neste aparelho.");
            Button login = button("Entrar na minha conta", true);
            login.setOnClickListener(v -> show("account_login"));
            content.addView(login);
            return;
        }
        addPixDiamondPacks(AccountSync.currentUid());
    }

    // Presentes da live e diamantes: compra pelo Pix, presente
    // debitando/creditando na transação, saque como próxima etapa.
    private void showGifts() {
        addLightHeader("Presentes e diamantes", "creator");
        if (!AccountSync.isSignedIn()) {
            creatorCard("💎 Seus diamantes",
                    "Entre na sua conta para comprar diamantes e ver seu saldo. "
                    + "O saldo fica guardado na sua conta no Firebase, não só "
                    + "neste aparelho.");
            Button login = button("Entrar na minha conta", true);
            login.setOnClickListener(v -> show("account_login"));
            content.addView(login);
            return;
        }
        final String myUid = AccountSync.currentUid();

        // Saldo ao vivo: muda na tela assim que o pagamento Pix
        // confirmado é creditado na carteira.
        stopDiamondBalanceListeners();
        LinearLayout balanceCard = lightCard();
        final TextView balanceView = text("💎 Seus diamantes: carregando…",
                "#111111", 20, true);
        final TextView receivedView = text("", "#333333", 16, false);
        balanceCard.addView(balanceView);
        balanceCard.addView(receivedView);
        balanceCard.addView(text("Saldo guardado na sua conta (Firebase). "
                + "Diamante só entra depois do pagamento Pix confirmado.",
                "#666666", 15, false));
        // 0.47.77 (Marco): embaixo do saldo, sacar valores de
        // diamantes pelo Negociante (10 = R$ 2,00; 500 = R$ 100,00), com validação no apoio.
        Button withdrawUnderBalance = button(
                "Sacar valores de diamantes", true);
        withdrawUnderBalance.setOnClickListener(v ->
                showWithdrawDialog(myUid));
        balanceCard.addView(withdrawUnderBalance);
        content.addView(balanceCard);
        diamondWalletListener = DiamondStore.listenBalance(myUid,
                (balance, received) -> {
                    balanceView.setText("💎 Seus diamantes: "
                            + formatCount((int) balance));
                    receivedView.setText("Diamantes recebidos: "
                            + formatCount((int) received) + " 💎");
                });

        // Compra de diamantes é pelo Pix (quadradinhos do
        // Marco), automático quando o servidor estiver no ar e
        // manual pelo Apoio enquanto isso. Sem textos de outra
        // loja nem IDs internos na tela do usuário.
        addPixDiamondPacks(myUid);

        creatorCard("🎁 Loja de presentes da live",
                "Rosa, Açaí, Feijoada, Castelo, Dragão e todos os presentes "
                + "das fotos, com preço em diamantes. Escolha, envie para o "
                + "criador e ele recebe na hora.");
        Button openShop = button("🎁 Abrir loja de presentes", true);
        openShop.setOnClickListener(v -> showGiftShop(myUid, "presente"));
        content.addView(openShop);

        creatorCard("🏦 Sacar valores de diamantes",
                "Negocie com o Negociante: 10 diamantes = R$ 2,00 "
                + "(500 = R$ 100,00). Ao pedir, o aviso chega no apoio com "
                + "sua chave Pix e o Marco verifica antes de pagar. "
                + "Em até um dia útil o dinheiro será creditado em "
                + "sua conta. Nenhum pagamento é automático.");
        SharedPreferences prefs = VideoStore.prefs(this);
        EditText pix = input("Sua chave Pix para saque (privada)",
                prefs.getString("creator_pix_key", ""));
        content.addView(pix);
        Button savePix = button("Salvar chave Pix", false);
        savePix.setOnClickListener(v -> {
            prefs.edit().putString("creator_pix_key", clean(pix, "")).apply();
            Toast.makeText(this, "Chave Pix salva neste aparelho (privada).",
                    Toast.LENGTH_SHORT).show();
        });
        content.addView(savePix);
        EditText withdrawAmount = input(
                "Quantos diamantes sacar? (ex.: 500)", "500");
        withdrawAmount.setInputType(
                android.text.InputType.TYPE_CLASS_NUMBER);
        content.addView(withdrawAmount);
        Button withdraw = button("Sacar valores de diamantes", true);
        withdraw.setOnClickListener(v -> {
            int diamonds;
            try {
                diamonds = Integer.parseInt(clean(withdrawAmount, "0"));
            } catch (NumberFormatException e) {
                diamonds = 0;
            }
            if (clean(pix, "").isEmpty()) {
                Toast.makeText(this, "Informe sua chave Pix primeiro.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if (diamonds < 10) {
                Toast.makeText(this,
                        "Saque mínimo de 10 diamantes.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.edit().putString("creator_pix_key", clean(pix, ""))
                    .apply();
            confirmWithdraw(myUid, diamonds, clean(pix, ""));
        });
        content.addView(withdraw);
    }



    // 0.47.46 — Loja de presentes da live: parte preta inferior,
    // abas Presente/Fãs/Mochila/Acessórios/Vip, grade com nome e
    // preço em diamantes, saldo embaixo, enviar debitando da
    // carteira e creditando quem recebe, aviso animado do presente.
    // 0.47.77 — Saque pelo botão embaixo do saldo.

    /**
     * 0.47.78 (Marco): Negociante caminhando sobre a foto do
     * perfil, de uma ponta à outra, com balanço de caminhada.
     * Nas pontas ele pausa e sacode/olha o diamante (rotação e
     * escala curtas), depois volta a caminhar. Um tique leve a
     * cada 50 ms só neste bonequinho; para sozinho ao sair do
     * perfil (view desanexada), no onPause e no onDestroy.
     */
    private void startNegocianteAnimation(View view) {
        if (view == null) return;
        stopNegocianteAnimation();
        negocianteView = view;
        negocianteStartedAt = System.currentTimeMillis();
        negocianteTicker = new Runnable() {
            @Override public void run() {
                if (negocianteView != view
                        || !view.isAttachedToWindow()) {
                    if (negocianteView == view) {
                        negocianteView = null;
                        negocianteTicker = null;
                    }
                    return;
                }
                long elapsed = (System.currentTimeMillis()
                        - negocianteStartedAt) % 6600L;
                float travel = dp(64); // largura da foto menos o boneco
                float x;
                float bob = 0f;
                float rotation = 0f;
                float scale = 1f;
                if (elapsed < 2400L) {
                    // Caminhando para a outra ponta.
                    float t = elapsed / 2400f;
                    float eased = t * t * (3f - 2f * t);
                    x = -travel * eased;
                    bob = (float) Math.abs(Math.sin(elapsed / 150.0))
                            * dp(2);
                    rotation = (float) Math.sin(elapsed / 150.0) * 4f;
                    view.setScaleX(-1f);
                } else if (elapsed < 3300L) {
                    // Pausa na ponta: sacode/olha o diamante.
                    long p = elapsed - 2400L;
                    x = -travel;
                    rotation = (float) Math.sin(p / 70.0) * 10f;
                    scale = 1f + (float) Math.abs(Math.sin(p / 140.0))
                            * 0.08f;
                    view.setScaleX(scale);
                } else if (elapsed < 5700L) {
                    // Volta caminhando para a ponta inicial.
                    long p = elapsed - 3300L;
                    float t = p / 2400f;
                    float eased = t * t * (3f - 2f * t);
                    x = -travel * (1f - eased);
                    bob = (float) Math.abs(Math.sin(p / 150.0))
                            * dp(2);
                    rotation = (float) Math.sin(p / 150.0) * 4f;
                    view.setScaleX(1f);
                } else {
                    // Pausa na ponta inicial: sacode o diamante.
                    long p = elapsed - 5700L;
                    x = 0f;
                    rotation = (float) Math.sin(p / 70.0) * 10f;
                    scale = 1f + (float) Math.abs(Math.sin(p / 140.0))
                            * 0.08f;
                    view.setScaleX(scale);
                }
                view.setTranslationX(x);
                view.setTranslationY(-bob);
                view.setRotation(rotation);
                view.setScaleY(scale);
                handler.postDelayed(this, 50L);
            }
        };
        handler.post(negocianteTicker);
    }

    private void stopNegocianteAnimation() {
        if (negocianteTicker != null) {
            handler.removeCallbacks(negocianteTicker);
            negocianteTicker = null;
        }
        if (negocianteView != null) {
            negocianteView.setTranslationX(0f);
            negocianteView.setTranslationY(0f);
            negocianteView.setRotation(0f);
            negocianteView.setScaleX(1f);
            negocianteView.setScaleY(1f);
        }
    }

    private void showWithdrawDialog(final String myUid) {
        SharedPreferences prefs = VideoStore.prefs(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), 0);
        final EditText amount = input(
                "Quantos diamantes sacar? (ex.: 500)", "500");
        amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        form.addView(amount);
        final EditText pix = input("Sua chave Pix para saque",
                prefs.getString("creator_pix_key", ""));
        form.addView(pix);
        form.addView(text("Negociante: 10 diamantes = R$ 2,00 "
                + "(500 = R$ 100,00). O pedido vai "
                + "para o apoio com sua chave Pix para o Marco "
                + "verificar. Em até um dia útil o dinheiro será "
                + "creditado em sua conta.",
                "#555555", 15, false));
        new AlertDialog.Builder(this)
                .setTitle("Negociante — vender diamantes")
                .setView(form)
                .setPositiveButton("Pedir saque", (d, w) -> {
                    int diamonds;
                    try {
                        diamonds = Integer.parseInt(clean(amount, "0"));
                    } catch (NumberFormatException e) {
                        diamonds = 0;
                    }
                    if (clean(pix, "").isEmpty() || diamonds < 10) {
                        Toast.makeText(this,
                                "Informe a chave Pix e pelo menos "
                                        + "10 diamantes.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    prefs.edit().putString("creator_pix_key",
                            clean(pix, "")).apply();
                    confirmWithdraw(myUid, diamonds, clean(pix, ""));
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void confirmWithdraw(final String myUid, final int diamonds,
                                 final String pixKey) {
        new AlertDialog.Builder(this)
                .setTitle("Confirmar saque")
                .setMessage("Sacar " + diamonds + " diamantes recebidos = "
                        + MarketBackpack.withdrawValueText(diamonds)
                        + "?\n\nOs diamantes ficam reservados e o "
                        + "pedido chega no apoio com sua chave Pix "
                        + "para o Marco verificar. Em até um dia útil "
                        + "o dinheiro será creditado em sua conta.")
                .setPositiveButton("Confirmar", (d, w) ->
                        MarketBackpack.requestWithdraw(diamonds, pixKey,
                                new MarketBackpack.Callback() {
                            @Override public void onSuccess(String message) {
                                Toast.makeText(MainActivity.this, message,
                                        Toast.LENGTH_LONG).show();
                                VideoStore.addNotification(
                                        MainActivity.this, "🏦 " + message);
                            }
                            @Override public void onError(String message) {
                                Toast.makeText(MainActivity.this, message,
                                        Toast.LENGTH_LONG).show();
                            }
                        }))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private GiftShop.Gift giftSelected;
    private int giftQuantity = 1;


    private void doBuyGift(GiftShop.Gift gift, int quantity,
                           String nickelItemId, Button buy,
                           TextView announce) {
        buy.setEnabled(false);
        MarketBackpack.Callback callback = new MarketBackpack.Callback() {
            @Override public void onSuccess(String message) {
                buy.setEnabled(true);
                if ("Alexandrita".equals(gift.name)) {
                    VideoStore.prefs(MainActivity.this).edit()
                            .putString("profile_vip_tier", "vip").apply();
                } else if ("Diamante".equals(gift.name)) {
                    VideoStore.prefs(MainActivity.this).edit()
                            .putString("profile_vip_tier", "vip_pro")
                            .apply();
                }
                announce.setText(message);
                Toast.makeText(MainActivity.this, message,
                        Toast.LENGTH_LONG).show();
            }
            @Override public void onError(String message) {
                buy.setEnabled(true);
                announce.setText(message);
            }
        };
        if (nickelItemId == null || nickelItemId.isEmpty()) {
            MarketBackpack.buy(gift, quantity, callback);
        } else {
            MarketBackpack.buyWithNickel(gift, quantity,
                    nickelItemId, callback);
        }
    }


    // 0.47.79 (Marco): enviar presente da Mochila pede o número
    // do usuário que vai receber. Confere nome/@ desse número e
    // só envia depois da confirmação — sem cobrar de novo (o
    // presente já está pago). Número que não existe ou repetido
    // em mais de uma conta: avisa e não envia. Tudo assíncrono
    // (consulta limitada a 2), sem travar a tela.
    private void askBackpackRecipientNumber(final String myUid,
                                            final String itemId,
                                            final String label,
                                            final Button sendItem) {
        final EditText numberInput = new EditText(this);
        numberInput.setHint("Número do usuário (ex.: 4)");
        numberInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        numberInput.setSingleLine(true);
        int pad = dp(20);
        numberInput.setPadding(pad, dp(12), pad, dp(12));
        new AlertDialog.Builder(this)
                .setTitle("🎒 Enviar presente da mochila")
                .setMessage("Qual é o número do usuário que vai "
                        + "receber " + label + "?\n\nO presente já "
                        + "está pago: enviar não cobra de novo.")
                .setView(numberInput)
                .setPositiveButton("Conferir", (dialog, which) -> {
                    long number;
                    try {
                        number = Long.parseLong(numberInput.getText()
                                .toString().trim());
                    } catch (Exception e) {
                        Toast.makeText(this, "Digite só o número do "
                                + "usuário que vai receber.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (number <= 0) {
                        Toast.makeText(this, "Digite um número maior "
                                + "que zero.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    sendItem.setEnabled(false);
                    com.google.firebase.firestore.FirebaseFirestore
                            .getInstance().collection("users")
                            .whereEqualTo("memberNumber", number)
                            .limit(2).get()
                            .addOnSuccessListener(snapshot -> {
                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }
                                if (snapshot == null
                                        || snapshot.isEmpty()) {
                                    sendItem.setEnabled(true);
                                    Toast.makeText(this,
                                            "Não achei usuário com o nº "
                                                    + number + ". Confira "
                                                    + "o número — nada "
                                                    + "foi enviado.",
                                            Toast.LENGTH_LONG).show();
                                    return;
                                }
                                if (snapshot.size() > 1) {
                                    sendItem.setEnabled(true);
                                    Toast.makeText(this,
                                            "Atenção: mais de uma conta "
                                                    + "com o nº " + number
                                                    + ". Nada foi enviado; "
                                                    + "confira no apoio.",
                                            Toast.LENGTH_LONG).show();
                                    return;
                                }
                                com.google.firebase.firestore
                                        .DocumentSnapshot doc = snapshot
                                        .getDocuments().get(0);
                                if (doc.getId().equals(myUid)) {
                                    sendItem.setEnabled(true);
                                    Toast.makeText(this,
                                            "Esse número é o seu. "
                                                    + "Você não pode "
                                                    + "presentear a si "
                                                    + "mesmo.",
                                            Toast.LENGTH_LONG).show();
                                    return;
                                }
                                String name = doc.getString("displayName");
                                String username =
                                        doc.getString("username");
                                confirmBackpackSendByNumber(myUid, itemId,
                                        label, sendItem, number,
                                        name == null ? "" : name.trim(),
                                        username == null ? ""
                                                : username.trim());
                            })
                            .addOnFailureListener(e -> {
                                sendItem.setEnabled(true);
                                Toast.makeText(this, "Não consegui "
                                        + "conferir o número agora. "
                                        + "Nada foi enviado; tente de "
                                        + "novo.", Toast.LENGTH_LONG)
                                        .show();
                            });
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void confirmBackpackSendByNumber(final String myUid,
                                             final String itemId,
                                             final String label,
                                             final Button sendItem,
                                             final long number,
                                             String name,
                                             String username) {
        String who = (name.isEmpty() ? "(sem nome)" : name)
                + (username.isEmpty() ? "" : "  @" + username)
                + "\nUsuário nº " + number;
        new AlertDialog.Builder(this)
                .setTitle("Confirmar envio")
                .setMessage("Enviar " + label + " para:\n\n" + who
                        + "\n\nSem cobrar de novo: o presente já "
                        + "está pago e sai da sua mochila.")
                .setPositiveButton("Enviar agora", (dialog, which) ->
                        MarketBackpack.sendFromBackpackByNumber(itemId,
                                number, label,
                                new MarketBackpack.Callback() {
                            @Override public void onSuccess(
                                    String message) {
                                Toast.makeText(MainActivity.this,
                                        message, Toast.LENGTH_LONG)
                                        .show();
                                showGiftShop(myUid, "mochila");
                            }
                            @Override public void onError(
                                    String message) {
                                sendItem.setEnabled(true);
                                Toast.makeText(MainActivity.this,
                                        message, Toast.LENGTH_LONG)
                                        .show();
                            }
                        }))
                .setNegativeButton("Cancelar",
                        (dialog, which) -> sendItem.setEnabled(true))
                .setOnCancelListener(
                        dialog -> sendItem.setEnabled(true))
                .show();
    }

    // 0.47.79 (Marco): "Loja de diamantes" em cima da Loja de
    // presentes — todos os valores da grade PixDiamonds
    // (2, 10, 20, 30, 40, 50, 100, 150, 200 e 500; 10 = R$ 5,00).
    // Tocou no valor e confirmou: startPixPayment abre a tela
    // do Pix na hora (QR Code e copia e cola), igual ao caminho
    // de "Recarregar diamantes". Só monta botões leves, sem
    // rede nem ouvinte novo — sem ANR.
    private void addDiamondShopOnTop(LinearLayout panel,
                                     final String myUid) {
        TextView shopTitle = text("💎 Loja de diamantes",
                "#FFD54F", 20, true);
        shopTitle.setPadding(0, dp(10), 0, dp(2));
        panel.addView(shopTitle);
        panel.addView(text("Escolha o valor e confirme: "
                + "o Pix aparece na hora para pagar.",
                "#CCCCCC", 14, false));
        final java.util.List<Button> packButtons = new ArrayList<>();
        final Button confirm = new Button(this);
        confirm.setAllCaps(false);
        confirm.setTextColor(Color.WHITE);
        confirm.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        confirm.setTextSize(16);
        confirm.setBackgroundResource(R.drawable.bg_button_pine);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        cp.setMargins(0, dp(6), 0, dp(12));
        confirm.setLayoutParams(cp);
        confirm.setText("Confirmar compra — 💎 " + pixSelectedDiamonds
                + " = R$ " + PixDiamonds.amountReais(pixSelectedDiamonds));
        LinearLayout row = null;
        for (int i = 0; i < PixDiamonds.PACK_DIAMONDS.length; i++) {
            if (i % 5 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                panel.addView(row);
            }
            final int diamonds = PixDiamonds.PACK_DIAMONDS[i];
            Button pack = new Button(this);
            pack.setAllCaps(false);
            pack.setText("💎 " + diamonds + "\nR$ "
                    + PixDiamonds.amountReais(diamonds));
            pack.setTextSize(14);
            pack.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                    0, dp(60), 1);
            pp.setMargins(dp(3), dp(3), dp(3), dp(3));
            pack.setLayoutParams(pp);
            if (diamonds == pixSelectedDiamonds) {
                pack.setBackgroundResource(R.drawable.bg_button_red);
                pack.setTextColor(Color.WHITE);
            } else {
                pack.setBackgroundResource(R.drawable.bg_button_aqua);
                pack.setTextColor(Color.rgb(6, 35, 31));
            }
            pack.setOnClickListener(v -> {
                pixSelectedDiamonds = diamonds;
                for (Button b : packButtons) {
                    b.setBackgroundResource(R.drawable.bg_button_aqua);
                    b.setTextColor(Color.rgb(6, 35, 31));
                }
                pack.setBackgroundResource(R.drawable.bg_button_red);
                pack.setTextColor(Color.WHITE);
                confirm.setText("Confirmar compra — 💎 " + diamonds
                        + " = R$ " + PixDiamonds.amountReais(diamonds));
            });
            packButtons.add(pack);
            row.addView(pack);
        }
        confirm.setOnClickListener(v -> {
            // Confirmou, apareceu o Pix: mesma tela de pagamento
            // de sempre, aberta na hora por startPixPayment.
            if (pixPaymentInFlight) return;
            confirm.setEnabled(false);
            startPixPayment(myUid);
        });
        panel.addView(confirm);
    }

    private void showGiftShop(final String myUid, final String tab) {
        content.removeAllViews();
        contentScroll.scrollTo(0, 0);
        contentScroll.post(() -> contentScroll.scrollTo(0, 0));
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.BLACK);
        panel.setPadding(dp(14), dp(14), dp(14), dp(18));
        content.addView(panel);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = text("←", "#FFFFFF", 30, false);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        back.setOnClickListener(v -> show("gifts"));
        header.addView(back);
        TextView title = text("🎁 Presentes da live", "#FFFFFF", 22, true);
        title.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        header.addView(title);
        panel.addView(header);

        // 0.47.79 (Marco): comprar diamantes em cima da Loja,
        // escrito "Loja de diamantes", com diamantes de todos
        // os valores; confirmou, apareceu o Pix (mesmo fluxo
        // PixDiamonds de sempre, sem tela intermediária).
        addDiamondShopOnTop(panel, myUid);

        SharedPreferences prefs = VideoStore.prefs(this);
        final EditText target = new EditText(this);
        target.setHint("@ de quem vai receber (streamer/criador)");
        target.setText(prefs.getString("gift_target_username", ""));
        target.setSingleLine(true);
        target.setTextColor(Color.WHITE);
        target.setHintTextColor(Color.rgb(170, 170, 170));
        target.setBackgroundResource(R.drawable.bg_input);
        target.setPadding(dp(14), dp(10), dp(14), dp(10));
        panel.addView(target);

        String[][] tabs = {{"presente", "Presente"}, {"fas", "Fãs"},
                {"mochila", "Mochila"}, {"acessorios", "Acessórios"},
                {"vip", "Vip"}};
        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setPadding(0, dp(12), 0, dp(8));
        for (String[] t : tabs) {
            TextView tabView = text(t[1],
                    t[0].equals(tab) ? "#FFD54F" : "#FFFFFF", 16,
                    t[0].equals(tab));
            tabView.setGravity(Gravity.CENTER);
            tabView.setPadding(dp(6), dp(8), dp(6), dp(8));
            tabView.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            final String tabId = t[0];
            tabView.setOnClickListener(v -> showGiftShop(myUid, tabId));
            tabRow.addView(tabView);
        }
        panel.addView(tabRow);

        if ("mochila".equals(tab)) {
            // 0.47.77: mochila de verdade — presentes comprados no
            // mercado (backpackItems), sem cobrar de novo ao enviar.
            // 0.47.79 (Marco): clicar em Enviar pede o NÚMERO do
            // usuário que vai receber e confirma nome/@ antes.
            final LinearLayout bagBox = new LinearLayout(this);
            bagBox.setOrientation(LinearLayout.VERTICAL);
            bagBox.addView(text("Carregando sua mochila…",
                    "#FFFFFF", 16, false));
            panel.addView(bagBox);
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("backpackItems")
                    .whereEqualTo("ownerUid", myUid)
                    .limit(100).get()
                    .addOnSuccessListener(snapshot -> {
                        bagBox.removeAllViews();
                        int available = 0;
                        for (com.google.firebase.firestore
                                .QueryDocumentSnapshot doc : snapshot) {
                            Long qty = doc.getLong("quantity");
                            if (qty == null || qty < 1) continue;
                            available++;
                            final String itemId = doc.getId();
                            final String label = doc.getString("giftEmoji")
                                    + " " + doc.getString("giftName");
                            LinearLayout rowItem = new LinearLayout(this);
                            rowItem.setOrientation(
                                    LinearLayout.HORIZONTAL);
                            rowItem.setGravity(Gravity.CENTER_VERTICAL);
                            rowItem.setPadding(0, dp(6), 0, dp(6));
                            TextView itemText = text(label + " x" + qty,
                                    "#FFFFFF", 17, true);
                            itemText.setLayoutParams(
                                    new LinearLayout.LayoutParams(0,
                                            ViewGroup.LayoutParams
                                                    .WRAP_CONTENT, 1));
                            rowItem.addView(itemText);
                            Button sendItem = new Button(this);
                            sendItem.setText("Enviar");
                            sendItem.setAllCaps(false);
                            sendItem.setTextColor(Color.WHITE);
                            sendItem.setBackgroundResource(
                                    R.drawable.bg_button_red);
                            sendItem.setOnClickListener(v ->
                                    askBackpackRecipientNumber(myUid,
                                            itemId, label, sendItem));
                            rowItem.addView(sendItem);
                            bagBox.addView(rowItem);
                        }
                        if (available == 0) {
                            bagBox.addView(text(
                                    "Sua mochila está vazia. Compre um "
                                            + "presente no mercado (toque "
                                            + "no item e em Comprar) e ele "
                                            + "fica guardado aqui para "
                                            + "enviar quando quiser.",
                                    "#FFFFFF", 16, false));
                        }
                    })
                    .addOnFailureListener(e -> {
                        bagBox.removeAllViews();
                        bagBox.addView(text(
                                "Não consegui carregar a mochila agora.",
                                "#FFFFFF", 16, false));
                    });
        } else {
            LinearLayout row = null;
            int shown = 0;
            for (GiftShop.Gift gift : GiftShop.CATALOG) {
                boolean inTab = "presente".equals(tab)
                        || gift.tab.equals(tab);
                if (!inTab) continue;
                if (shown % 4 == 0) {
                    row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    panel.addView(row);
                }
                shown++;
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(dp(4), dp(10), dp(4), dp(10));
                cell.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                if (giftSelected != null
                        && giftSelected.name.equals(gift.name)
                        && giftSelected.price == gift.price) {
                    GradientDrawable bg = new GradientDrawable();
                    bg.setColor(Color.rgb(45, 45, 55));
                    bg.setCornerRadius(dp(14));
                    bg.setStroke(dp(2), Color.rgb(255, 213, 79));
                    cell.setBackground(bg);
                }
                TextView emoji = text(gift.emoji, "#FFFFFF", 34, false);
                emoji.setGravity(Gravity.CENTER);
                cell.addView(emoji);
                TextView name = text(gift.name, "#FFFFFF", 13, false);
                name.setGravity(Gravity.CENTER);
                name.setMaxLines(2);
                cell.addView(name);
                TextView price = text(GiftShop.priceLabel(gift),
                        "#FFD54F", 11, true);
                price.setGravity(Gravity.CENTER);
                cell.addView(price);
                cell.setOnClickListener(v -> {
                    giftSelected = gift;
                    prefs.edit().putString("gift_target_username",
                            clean(target, "")).apply();
                    showGiftShop(myUid, tab);
                });
                row.addView(cell);
            }
        }

        final TextView announce = text("", "#FFD54F", 18, true);
        announce.setGravity(Gravity.CENTER);
        announce.setPadding(0, dp(12), 0, 0);
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(0, dp(14), 0, 0);
        final TextView balance = text("💎 …", "#FFD54F", 18, true);
        balance.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bottom.addView(balance);
        if (giftShopBalanceListener != null) {
            giftShopBalanceListener.remove();
        }
        giftShopBalanceListener = DiamondStore.listenBalance(myUid,
                (bal, received) ->
                balance.setText("💎 " + formatCount((int) bal)));
        TextView minus = text(" − ", "#FFFFFF", 24, true);
        TextView qty = text("x" + giftQuantity, "#FFFFFF", 18, true);
        TextView plus = text(" + ", "#FFFFFF", 24, true);
        minus.setOnClickListener(v -> {
            if (giftQuantity > 1) giftQuantity--;
            qty.setText("x" + giftQuantity);
        });
        plus.setOnClickListener(v -> {
            if (giftQuantity < 99) giftQuantity++;
            qty.setText("x" + giftQuantity);
        });
        bottom.addView(minus);
        bottom.addView(qty);
        bottom.addView(plus);
        Button send = new Button(this);
        send.setText("Enviar");
        send.setAllCaps(false);
        send.setTextColor(Color.WHITE);
        send.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        send.setBackgroundResource(R.drawable.bg_button_red);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                dp(110), dp(52));
        sp.setMargins(dp(10), 0, 0, 0);
        send.setLayoutParams(sp);
        bottom.addView(send);
        // 0.47.77: Comprar guarda o presente na mochila.
        Button buy = new Button(this);
        buy.setText("Comprar");
        buy.setAllCaps(false);
        buy.setTextColor(Color.WHITE);
        buy.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        buy.setBackgroundResource(R.drawable.bg_button_pine);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                dp(104), dp(52));
        bp.setMargins(dp(10), 0, 0, 0);
        buy.setLayoutParams(bp);
        buy.setOnClickListener(v -> {
            if (giftSelected == null) {
                Toast.makeText(this,
                        "Escolha um presente primeiro para comprar.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            final GiftShop.Gift gift = giftSelected;
            final int quantity = giftQuantity;
            final long cost = (long) gift.price * quantity;
            // 0.47.78: confere o saldo real antes de comprar e
            // mostra custo/saldo/restante (ex.: 40 - 20 = 20).
            // Saldo insuficiente só é dito com número na tela.
            buy.setEnabled(false);
            announce.setText("Conferindo seu saldo...");
            DiamondStore.fetchBalance(new DiamondStore.WalletCallback() {
                @Override public void onResult(long balance,
                                               long received) {
                    // Níquel compra tudo: procura níquel na mochila.
                    com.google.firebase.firestore.FirebaseFirestore
                            .getInstance().collection("backpackItems")
                            .whereEqualTo("ownerUid", myUid)
                            .whereEqualTo("giftName", "Níquel")
                            .limit(20).get()
                            .addOnSuccessListener(bag -> {
                                String nickelId = "";
                                for (com.google.firebase.firestore
                                        .QueryDocumentSnapshot doc : bag) {
                                    Long qty = doc.getLong("quantity");
                                    if (qty != null && qty >= quantity) {
                                        nickelId = doc.getId();
                                        break;
                                    }
                                }
                                buy.setEnabled(true);
                                boolean canNickel = !nickelId.isEmpty()
                                        && !"Níquel".equals(gift.name);
                                if (balance < cost && !canNickel) {
                                    announce.setText("Saldo insuficiente: "
                                            + gift.name + " custa 💎 "
                                            + cost + " e seu saldo é 💎 "
                                            + balance + ".");
                                    return;
                                }
                                final String nickelItemId = nickelId;
                                AlertDialog.Builder dialog =
                                        new AlertDialog.Builder(
                                                MainActivity.this)
                                        .setTitle("Comprar para a mochila")
                                        .setMessage(gift.emoji + " "
                                                + gift.name + " x"
                                                + quantity
                                                + "\nPreço: "
                                                + GiftShop.priceLabel(gift)
                                                + "\n\nCusto: 💎 " + cost
                                                + "\nSeu saldo: 💎 "
                                                + balance
                                                + (balance >= cost
                                                        ? "\nVai restar: 💎 "
                                                                + (balance - cost)
                                                        : "")
                                                + "\n\nO presente vai "
                                                + "para a sua mochila e "
                                                + "você envia quando "
                                                + "quiser, sem pagar de "
                                                + "novo.")
                                        .setNegativeButton("Cancelar", null);
                                if (balance >= cost) {
                                    dialog.setPositiveButton("Comprar",
                                            (d, w) -> doBuyGift(gift,
                                                    quantity, "", buy,
                                                    announce));
                                }
                                if (canNickel) {
                                    dialog.setNeutralButton(
                                            "Usar níquel 🪙",
                                            (d, w) -> doBuyGift(gift,
                                                    quantity, nickelItemId,
                                                    buy, announce));
                                }
                                dialog.show();
                            })
                            .addOnFailureListener(e -> {
                                buy.setEnabled(true);
                                announce.setText("Não consegui conferir "
                                        + "sua mochila agora. Tente de novo.");
                            });
                }
                @Override public void onError(String message) {
                    buy.setEnabled(true);
                    announce.setText(message);
                }
            });
        });
        bottom.addView(buy);
        panel.addView(bottom);
        panel.addView(announce);


        send.setOnClickListener(v -> {
            if (giftSelected == null) {
                Toast.makeText(this, "Escolha um presente primeiro.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            String who = clean(target, "").replaceFirst("^@", "").trim();
            if (who.isEmpty()) {
                Toast.makeText(this,
                        "Escreva o @ de quem vai receber o presente.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.edit().putString("gift_target_username", who).apply();
            final GiftShop.Gift gift = giftSelected;
            final int quantity = giftQuantity;
            send.setEnabled(false);
            announce.setText("Enviando " + gift.emoji + " " + gift.name
                    + " x" + quantity + " para @" + who + "…");
            PublicProfileSearch.findByUsername(who,
                    new PublicProfileSearch.Callback() {
                @Override public void onResult(
                        List<PublicProfileSearch.PublicProfile> profiles) {
                    String wanted = ProfileStore.normalizeUsername(who);
                    PublicProfileSearch.PublicProfile found = null;
                    for (PublicProfileSearch.PublicProfile profile : profiles) {
                        if (wanted.equals(profile.username)) {
                            found = profile;
                            break;
                        }
                    }
                    if (found == null) {
                        send.setEnabled(true);
                        announce.setText("Não achei @" + wanted
                                + ". Confira o @ de quem recebe.");
                        return;
                    }
                    if (found.uid == null
                            || found.uid.equals(myUid)) {
                        send.setEnabled(true);
                        announce.setText("Você não pode presentear "
                                + "a si mesmo. Escolha outra pessoa.");
                        return;
                    }
                    String fromName = prefs.getString("profile_name", "");
                    long fromNumber =
                            prefs.getLong("profile_member_number", 0);
                    GiftShop.send(myUid, fromName, fromNumber, found.uid,
                            wanted, gift, quantity,
                            new GiftShop.SendCallback() {
                        @Override public void onSent(long newBalance) {
                            send.setEnabled(true);
                            balance.setText("💎 "
                                    + formatCount((int) newBalance));
                            String who2 = fromName.isEmpty()
                                    ? "Você" : fromName;
                            announce.setText("🎉 " + who2 + " presentear "
                                    + gift.emoji + " " + gift.name
                                    + " x" + quantity + " para @" + wanted
                                    + "!");
                            ObjectAnimator pulse = ObjectAnimator.ofFloat(
                                    announce, "scaleX", 1f, 1.25f, 1f);
                            pulse.setDuration(700);
                            pulse.start();
                            ObjectAnimator pulseY = ObjectAnimator.ofFloat(
                                    announce, "scaleY", 1f, 1.25f, 1f);
                            pulseY.setDuration(700);
                            pulseY.start();
                            VideoStore.addNotification(MainActivity.this,
                                    "🎁 Você presenteou @" + wanted + " com "
                                            + gift.name + " x" + quantity
                                            + " (" + (gift.price * quantity)
                                            + " 💎).");
                        }
                        @Override public void onError(String message) {
                            send.setEnabled(true);
                            announce.setText(message);
                        }
                    });
                }
                @Override public void onError(String message) {
                    send.setEnabled(true);
                    announce.setText(message);
                }
            });
        });
    }

    // 0.47.45 — Diamantes via Pix: quadradinhos na escala do Marco
    // (10 diamantes = 5, 20 = 10, 30 = 15, 40 = 20, 50 = 25...),
    // continuar para pagamento, QR Code em cima, código embaixo,
    // copiar começa a contagem de 4 minutos.
    // 0.47.51 — primeiro tenta o automático: o servidor do Firebase
    // (criarCobrancaDiamantes) cria a cobrança no Mercado Pago e
    // devolve o código copia e cola único daquela compra; o aviso
    // do Mercado Pago libera os diamantes sozinho. Se o servidor
    // ainda não estiver no ar ou falhar por qualquer motivo, cai
    // na reserva manual de sempre (chave de config/pix, Marco
    // confirma no banco e libera pelo Apoio), na mesma tela.
    private int pixSelectedDiamonds = 10;
    private android.os.CountDownTimer pixCountdown;
    private ListenerRegistration pixOrderListener;
    private String pixWatchedOrderId;
    private String pixOrderId; private int pixOrderDiamonds;
    private int pixAttempt; private String pixUid = "";
    private String pixOrderKey; private String pixOrderName; private String pixOrderCity;
    // Código copia e cola pronto, vindo do servidor (automático).
    // Nulo no caminho manual, onde o código é montado da chave Pix.
    private String pixOrderPayload;
    // Estado do pagamento FORA da view (sobrevive a sair para o
    // banco e voltar): já copiou, o que copiou, prazo visual de
    // 4 min, validade real do servidor (30 min), tentativa em
    // andamento e erro guardado — nunca branco infinito.
    private boolean pixCopied;
    private String pixCopiedWhat = "";
    private long pixCopiedAt;
    private long pixVisualDeadlineAt;
    private long pixServerExpiresAt;
    private boolean pixPaymentInFlight;
    private long pixAttemptStartedAt;
    private String pixErrorMessage;
    private boolean pixEmailMissing;
    private boolean pixConfirmedNotified;
    private String pixClientOrderId;
    // 0.47.53: análise de 10 minutos depois de copiar. O aviso
    // de fim do prazo roda mesmo com a pessoa nos vídeos; o
    // ouvinte do pedido continua e confirma antes se o Marco
    // liberar pelo Apoio.
    private android.os.CountDownTimer pixAnalysisCountdown;
    private Runnable pixAnalysisDeadlineRunnable;
    private boolean pixAnalysisDeadlineNotified;
    private boolean pixAnalysisRestored;

    private void addPixDiamondPacks(final String myUid) {
        // 0.47.47: tela branca "Recarregar diamantes" (amostra das
        // fotos do Marco), pacotes na escala dele 10 = 5 reais.
        LinearLayout card = lightCard();
        card.setBackgroundColor(Color.WHITE);
        card.addView(text("💎 Loja de diamantes", "#111111", 24, true));
        final TextView rechargeBalance = text("Saldo: 💎 …",
                "#333333", 17, false);
        card.addView(rechargeBalance);
        if (pixPacksBalanceListener != null) {
            pixPacksBalanceListener.remove();
        }
        pixPacksBalanceListener = DiamondStore.listenBalance(myUid,
                (bal, received) ->
                rechargeBalance.setText("Saldo: 💎 "
                        + formatCount((int) bal)));
        card.addView(text("Após o pagamento, vá ao suporte e envie o "
                + "comprovante para validar.",
                "#555555", 15, false));
        if (pixCopied && pixOrderId != null
                && !pixConfirmedNotified) {
            TextView analysis = text(pixAnalysisSummary(),
                    "#1565C0", 17, true);
            analysis.setPadding(0, dp(8), 0, dp(8));
            card.addView(analysis);
        }
        final TextView selectedValue = text("💎 " + pixSelectedDiamonds
                + " diamantes — R$ "
                + PixDiamonds.amountReais(pixSelectedDiamonds),
                "#111111", 20, true);
        selectedValue.setPadding(0, dp(8), 0, dp(4));
        card.addView(selectedValue);
        final java.util.List<Button> packButtons = new ArrayList<>();
        final Button[] continueHolder = new Button[1];
        LinearLayout row = null;
        for (int i = 0; i < PixDiamonds.PACK_DIAMONDS.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                card.addView(row);
            }
            final int diamonds = PixDiamonds.PACK_DIAMONDS[i];
            Button pack = new Button(this);
            pack.setAllCaps(false);
            pack.setText("💎 " + diamonds + "\nR$ "
                    + PixDiamonds.amountReais(diamonds));
            pack.setTextSize(17);
            pack.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                    0, dp(72), 1);
            pp.setMargins(dp(4), dp(4), dp(4), dp(4));
            pack.setLayoutParams(pp);
            pack.setOnClickListener(v -> {
                pixSelectedDiamonds = diamonds;
                for (Button b : packButtons) {
                    b.setBackgroundResource(R.drawable.bg_button_aqua);
                    b.setTextColor(Color.rgb(6, 35, 31));
                }
                pack.setBackgroundResource(R.drawable.bg_button_red);
                pack.setTextColor(Color.WHITE);
                selectedValue.setText("💎 " + diamonds
                        + " diamantes — R$ "
                        + PixDiamonds.amountReais(diamonds));
                if (continueHolder[0] != null) {
                    continueHolder[0].setText(
                            "Continuar para pagamento — R$ "
                            + PixDiamonds.amountReais(diamonds));
                }
            });
            if (diamonds == pixSelectedDiamonds) {
                pack.setBackgroundResource(R.drawable.bg_button_red);
                pack.setTextColor(Color.WHITE);
            } else {
                pack.setBackgroundResource(R.drawable.bg_button_aqua);
                pack.setTextColor(Color.rgb(6, 35, 31));
            }
            packButtons.add(pack);
            row.addView(pack);
        }
        Button continueButton = button(
                "Continuar para pagamento — R$ "
                + PixDiamonds.amountReais(pixSelectedDiamonds), true);
        continueHolder[0] = continueButton;
        continueButton.setOnClickListener(v -> {
            // 0.47.72 (Marco): clicou no pacote, viu o valor,
            // continuou = abre o QR Pix direto. Sem diálogo
            // intermediário que joga a pessoa para trás.
            if (pixPaymentInFlight) return;
            continueButton.setEnabled(false);
            startPixPayment(myUid);
        });
        card.addView(continueButton);
        content.addView(card);
    }

    // Id da tentativa guardado no aparelho: tentar de novo depois
    // de timeout/offline reusa o mesmo pedido manual, sem duplicar.
    private String pixClientOrderIdFor(String myUid, int diamonds) {
        SharedPreferences prefs = VideoStore.prefs(this);
        String savedId = prefs.getString("pix_client_order_id", "");
        int savedDiamonds = prefs.getInt("pix_client_order_diamonds", 0);
        long savedAt = prefs.getLong("pix_client_order_at", 0L);
        if (!savedId.isEmpty() && savedDiamonds == diamonds
                && savedId.startsWith(myUid + "_")
                && System.currentTimeMillis() - savedAt
                        < PixDiamonds.ORDER_VALIDITY_MS) {
            return savedId;
        }
        String id = myUid + "_" + System.currentTimeMillis()
                + "_" + diamonds;
        prefs.edit().putString("pix_client_order_id", id)
                .putInt("pix_client_order_diamonds", diamonds)
                .putLong("pix_client_order_at",
                        System.currentTimeMillis()).apply();
        return id;
    }

    private void startPixPayment(final String myUid) {
        if (pixPaymentInFlight) return;
        final int diamonds = pixSelectedDiamonds;
        final int attempt = ++pixAttempt;
        pixPaymentInFlight = true;
        pixAttemptStartedAt = System.currentTimeMillis();
        pixErrorMessage = null;
        pixEmailMissing = false;
        pixCopied = false;
        pixCopiedWhat = "";
        pixCopiedAt = 0L;
        pixVisualDeadlineAt = 0L;
        pixServerExpiresAt = 0L;
        pixConfirmedNotified = false;
        pixAnalysisDeadlineNotified = false;
        stopPixAnalysisTimers();
        pixUid = myUid;
        pixOrderId = null; pixOrderDiamonds = diamonds;
        pixOrderKey = null; pixOrderName = null; pixOrderCity = null;
        pixOrderPayload = null;
        pixClientOrderId = pixClientOrderIdFor(myUid, diamonds);
        // Confirmar abre a tela de pagamento NA HORA (branca, com
        // voltar e "preparando"), antes de falar com o servidor.
        show("pix_payment");
        final boolean[] concluded = {false};
        final int[] deadlineGen = {0};
        schedulePixTimeout(attempt, concluded, deadlineGen);
        // 0.47.72 causa concreta: o caminho automático vinha
        // primeiro e, sem servidor/e-mail ou com erro
        // desconhecido, parava em erro em vez de cair na chave
        // Pix de config/pix. Marco mandou manual até janeiro:
        // vai direto à chave que já está no Firebase.
        startManualPixPayment(myUid, diamonds, attempt, concluded);
    }

    private void failPixAttempt(int attempt, boolean[] concluded,
                                String message) {
        if (attempt != pixAttempt || concluded[0]) return;
        concluded[0] = true;
        pixPaymentInFlight = false;
        pixErrorMessage = message;
        if ("pix_payment".equals(section)) showPixError(message);
    }

    private void schedulePixTimeout(final int attempt,
                                    final boolean[] concluded,
                                    final int[] deadlineGen) {
        final int gen = deadlineGen[0];
        handler.postDelayed(() -> {
            if (attempt == pixAttempt && gen == deadlineGen[0]
                    && !concluded[0] && pixOrderId == null) {
                // Timeout não cria outro pedido nem cai na reserva:
                // a cobrança pode ter sido criada e a resposta se
                // perdido. Tentar de novo reusa a mesma tentativa
                // manual; resposta atrasada é ignorada.
                failPixAttempt(attempt, concluded,
                        "A internet demorou para responder. Não criei "
                        + "outro pedido para não duplicar. Confira a "
                        + "conexão e toque em tentar de novo.");
            }
        }, 20000L);
    }

    // Caminho automático: o servidor cria a cobrança e devolve o
    // código copia e cola único daquela compra, com a validade
    // real (expiresAt/validadeMinutos, 30 min). Sem e-mail válido
    // o servidor responde email_ausente: mostra o aviso e NÃO cai
    // em silêncio na reserva manual. Servidor ainda fora do ar
    // (not-found/unavailable/unimplemented) cai na reserva manual
    // uma vez só. Timeout/desconhecido não cai: pode já existir
    // cobrança criada.
    private void startAutomaticPixPayment(final String myUid,
                                          final int diamonds,
                                          final int attempt,
                                          final boolean[] concluded,
                                          final int[] deadlineGen) {
        final boolean[] fallbackStarted = {false};
        Runnable fallback = () -> {
            if (fallbackStarted[0] || concluded[0]
                    || attempt != pixAttempt
                    || !"pix_payment".equals(section)) return;
            fallbackStarted[0] = true;
            deadlineGen[0]++;
            pixAttemptStartedAt = System.currentTimeMillis();
            schedulePixTimeout(attempt, concluded, deadlineGen);
            startManualPixPayment(myUid, diamonds, attempt, concluded);
        };
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("diamonds", diamonds);
            String payerEmail = VideoStore.prefs(this)
                    .getString("profile_email", "");
            if (payerEmail == null || !payerEmail.contains("@")) {
                try {
                    payerEmail = AccountSync.currentEmail();
                } catch (Exception ignored) {
                    payerEmail = "";
                }
            }
            if (payerEmail != null && payerEmail.contains("@")
                    && payerEmail.contains(".")) {
                data.put("payerEmail", payerEmail.trim());
            }
            HttpsCallableReference ref = FirebaseFunctions
                    .getInstance("southamerica-east1")
                    .getHttpsCallable("criarCobrancaDiamantes");
            ref.setTimeout(12L, TimeUnit.SECONDS);
            ref.call(data)
                    .addOnSuccessListener((HttpsCallableResult result) -> {
                        if (attempt != pixAttempt || concluded[0]) return;
                        Object raw = result == null ? null : result.getData();
                        String orderId = null;
                        String qrCode = null;
                        long expiresAt = 0L;
                        if (raw instanceof Map) {
                            Map<?, ?> map = (Map<?, ?>) raw;
                            Object id = map.get("orderId");
                            Object code = map.get("qrCode");
                            if (id instanceof String) orderId = (String) id;
                            if (code instanceof String) qrCode = (String) code;
                            expiresAt = parsePixExpiresAt(
                                    map.get("expiresAt"),
                                    map.get("validadeMinutos"));
                        }
                        if (orderId == null || orderId.isEmpty()
                                || qrCode == null || qrCode.isEmpty()) {
                            fallback.run();
                            return;
                        }
                        concluded[0] = true;
                        pixPaymentInFlight = false;
                        pixErrorMessage = null;
                        pixOrderId = orderId;
                        pixOrderDiamonds = diamonds;
                        pixOrderPayload = qrCode;
                        pixOrderKey = null;
                        pixOrderName = null; pixOrderCity = null;
                        pixServerExpiresAt = expiresAt > 0 ? expiresAt
                                : System.currentTimeMillis()
                                        + PixDiamonds.ORDER_VALIDITY_MS;
                        startPixOrderWatcher(orderId, diamonds);
                        if ("pix_payment".equals(section)) {
                            show("pix_payment");
                        }
                    })
                    .addOnFailureListener(e -> {
                        if (attempt != pixAttempt || concluded[0]) {
                            return;
                        }
                        String code = "";
                        String reason = "";
                        if (e instanceof com.google.firebase.functions
                                .FirebaseFunctionsException) {
                            com.google.firebase.functions
                                    .FirebaseFunctionsException fe =
                                    (com.google.firebase.functions
                                            .FirebaseFunctionsException) e;
                            code = String.valueOf(fe.getCode());
                            Object details = fe.getDetails();
                            if (details instanceof Map) {
                                Object r = ((Map<?, ?>) details)
                                        .get("reason");
                                if (r != null) reason = String.valueOf(r);
                            }
                        }
                        if ("email_ausente".equals(reason)
                                || "FAILED_PRECONDITION".equals(code)) {
                            concluded[0] = true;
                            pixPaymentInFlight = false;
                            pixEmailMissing = true;
                            pixErrorMessage = "Complete seu e-mail no "
                                    + "perfil para pagar com Pix. "
                                    + "É rapidinho: Perfil → Editar "
                                    + "perfil → e-mail.";
                            if ("pix_payment".equals(section)) {
                                showPixError(pixErrorMessage);
                            }
                            return;
                        }
                        if ("NOT_FOUND".equals(code)
                                || "UNAVAILABLE".equals(code)
                                || "UNIMPLEMENTED".equals(code)) {
                            fallback.run();
                            return;
                        }
                        // Timeout/erro desconhecido: a cobrança pode
                        // ter sido criada. Não duplica com reserva.
                        failPixAttempt(attempt, concluded,
                                "Não consegui confirmar a cobrança "
                                + "agora e não criei outro pedido "
                                + "para não duplicar. Confira a "
                                + "internet e toque em tentar de novo.");
                    });
        } catch (Throwable e) {
            fallback.run();
        }
    }

    private long parsePixExpiresAt(Object expiresAt,
                                   Object validadeMinutos) {
        try {
            if (expiresAt instanceof Number) {
                long value = ((Number) expiresAt).longValue();
                if (value > 0 && value < 100000000000L) {
                    value *= 1000L;
                }
                if (value > System.currentTimeMillis()) return value;
            } else if (expiresAt instanceof String) {
                String text = ((String) expiresAt).trim();
                try {
                    long value = Long.parseLong(text);
                    if (value > 0 && value < 100000000000L) {
                        value *= 1000L;
                    }
                    if (value > System.currentTimeMillis()) {
                        return value;
                    }
                } catch (NumberFormatException ignored) {
                    long value = java.time.Instant.parse(text)
                            .toEpochMilli();
                    if (value > System.currentTimeMillis()) {
                        return value;
                    }
                }
            }
            if (validadeMinutos instanceof Number) {
                long minutes = ((Number) validadeMinutos).longValue();
                if (minutes > 0) {
                    return System.currentTimeMillis()
                            + minutes * 60000L;
                }
            }
        } catch (Exception ignored) { }
        return 0L;
    }

    // Reserva manual (fluxo de sempre): chave Pix de config/pix,
    // pedido em diamondOrders com id da tentativa (sem duplicar),
    // Marco confirma e libera pelo Apoio.
    private void startManualPixPayment(final String myUid,
                                       final int diamonds,
                                       final int attempt,
                                       final boolean[] concluded) {
        PixDiamonds.loadConfig(new PixDiamonds.ConfigCallback() {
            @Override public void onConfig(String pixKey, String name,
                                           String city) {
                if (attempt != pixAttempt || concluded[0]) return;
                // Guarda a última chave boa: se o Firebase falhar
                // numa próxima compra, o QR ainda abre com ela.
                VideoStore.prefs(MainActivity.this).edit()
                        .putString("pix_config_key", pixKey)
                        .putString("pix_config_name", name)
                        .putString("pix_config_city", city)
                        .apply();
                openManualPixQr(myUid, diamonds, attempt, concluded,
                        pixKey, name, city);
            }
            @Override public void onError(String message) {
                if (attempt != pixAttempt || concluded[0]) return;
                SharedPreferences prefs =
                        VideoStore.prefs(MainActivity.this);
                String cachedKey = prefs.getString("pix_config_key", "");
                if (cachedKey != null && !cachedKey.isEmpty()) {
                    openManualPixQr(myUid, diamonds, attempt, concluded,
                            cachedKey,
                            prefs.getString("pix_config_name", ""),
                            prefs.getString("pix_config_city", ""));
                    return;
                }
                failPixAttempt(attempt, concluded, message);
            }
        });
    }

    // 0.47.72: QR na tela assim que a chave chega, ANTES de
    // registrar o pedido. Registrar atrás nunca derruba o QR:
    // se falhar, tenta de novo uma vez e a pessoa continua na
    // tela do pagamento (voltar só se ela tocar em voltar).
    private void openManualPixQr(final String myUid,
                                 final int diamonds,
                                 final int attempt,
                                 final boolean[] concluded,
                                 final String pixKey,
                                 final String name,
                                 final String city) {
        if (attempt != pixAttempt || concluded[0]) return;
        concluded[0] = true;
        pixPaymentInFlight = false;
        pixErrorMessage = null;
        pixOrderId = pixClientOrderId;
        pixOrderDiamonds = diamonds;
        pixOrderKey = pixKey; pixOrderName = name; pixOrderCity = city;
        pixOrderPayload = null;
        pixServerExpiresAt = System.currentTimeMillis()
                + PixDiamonds.ORDER_VALIDITY_MS;
        if ("pix_payment".equals(section)) {
            show("pix_payment");
        }
        registerManualPixOrder(myUid, diamonds, attempt, true);
    }

    private void registerManualPixOrder(final String myUid,
                                        final int diamonds,
                                        final int attempt,
                                        final boolean retryOnce) {
        SharedPreferences prefs = VideoStore.prefs(this);
        long memberNumber = prefs.getLong("profile_member_number", 0);
        String userName = prefs.getString("profile_name", "");
        String userEmail = prefs.getString("profile_email", "");
        if (userEmail == null || !userEmail.contains("@")) {
            try { userEmail = AccountSync.currentEmail(); }
            catch (Exception ignored) { userEmail = ""; }
        }
        PixDiamonds.createOrder(myUid, memberNumber, userName,
                prefs.getString("profile_username", ""),
                prefs.getString("profile_identification", ""),
                userEmail == null ? "" : userEmail,
                diamonds, pixClientOrderId,
                new PixDiamonds.OrderCallback() {
            @Override public void onCreated(String orderId) {
                if (attempt != pixAttempt) return;
                startPixOrderWatcher(orderId, diamonds);
            }
            @Override public void onError(String message) {
                if (attempt != pixAttempt || !retryOnce) return;
                handler.postDelayed(() -> {
                    if (attempt == pixAttempt) {
                        registerManualPixOrder(myUid, diamonds,
                                attempt, false);
                    }
                }, 5000L);
            }
        });
    }

    private void stopPixCountdown() {
        if (pixCountdown != null) {
            pixCountdown.cancel();
            pixCountdown = null;
        }
    }

    private void stopPixPaymentWatch() {
        stopPixCountdown();
        stopPixAnalysisTimers();
        if (pixOrderListener != null) {
            pixOrderListener.remove();
            pixOrderListener = null;
        }
        pixWatchedOrderId = null;
    }

    // Ouvinte do pedido independente da tela: fica vivo com a
    // pessoa já nos vídeos e avisa UMA vez quando confirmar.
    private void startPixOrderWatcher(final String orderId,
                                      final int diamonds) {
        if (orderId == null || orderId.equals(pixWatchedOrderId)) {
            return;
        }
        if (pixOrderListener != null) pixOrderListener.remove();
        pixWatchedOrderId = orderId;
        pixOrderListener = com.google.firebase.firestore
                .FirebaseFirestore.getInstance()
                .collection("diamondOrders").document(orderId)
                .addSnapshotListener((doc, error) -> {
                    if (doc == null || pixConfirmedNotified) return;
                    String orderStatus = doc.getString("status");
                    if ("recusado".equals(orderStatus)
                            || "invalido".equals(orderStatus)) {
                        pixConfirmedNotified = true;
                        stopPixCountdown();
                        stopPixAnalysisTimers();
                        clearPixAnalysisPrefs();
                        Toast.makeText(this, "Pagamento não confirmado. "
                                + "Os diamantes não foram liberados. "
                                + "Confira o Pix ou fale com o apoio.",
                                Toast.LENGTH_LONG).show();
                        stopPixPaymentWatch();
                        return;
                    }
                    if (!"concluido".equals(orderStatus)) {
                        return;
                    }
                    pixConfirmedNotified = true;
                    pixCopied = false;
                    stopPixCountdown();
                    stopPixAnalysisTimers();
                    clearPixAnalysisPrefs();
                    Toast.makeText(this, "✅ Pagamento confirmado! +"
                            + diamonds + " 💎 na sua conta!",
                            Toast.LENGTH_LONG).show();
                    if ("pix_payment".equals(section)) {
                        handler.postDelayed(() -> {
                            if ("pix_payment".equals(section)) {
                                show("home");
                            }
                        }, 1200L);
                    }
                    stopPixPaymentWatch();
                });
    }

    // Voltar do banco sem ter copiado: redesenha o estado real
    // (código pronto, preparando com prazo, ou erro com tentar de
    // novo) — nunca branco infinito nem código verde reiniciado.
    private void resumePixPaymentScreen() {
        if (pixOrderId != null && pixOrderPayload != null) {
            showPixPaymentPayload(pixOrderId, pixOrderDiamonds,
                    pixOrderPayload);
        } else if (pixOrderId != null && pixOrderKey != null) {
            showPixPayment(pixOrderId, pixOrderDiamonds, pixOrderKey,
                    pixOrderName, pixOrderCity);
        } else if (pixPaymentInFlight
                && System.currentTimeMillis() - pixAttemptStartedAt
                        < 20000L) {
            showPixLoading();
        } else if (pixErrorMessage != null) {
            showPixError(pixErrorMessage);
        } else {
            pixPaymentInFlight = false;
            pixErrorMessage = "Não consegui abrir o pagamento. "
                    + "Toque em tentar de novo ou volte aos vídeos.";
            showPixError(pixErrorMessage);
        }
    }

    private void showPixLoading() {
        section = "pix_payment";
        contentScroll.setBackgroundColor(Color.WHITE);
        contentScroll.setVisibility(View.VISIBLE);
        feedContainer.setVisibility(View.GONE);
        content.removeAllViews();
        addLightHeader("Pagamento Pix", "home");
        LinearLayout card = lightCard();
        card.setBackgroundColor(Color.WHITE);
        card.addView(text("💎 " + pixOrderDiamonds + " diamantes — R$ "
                + PixDiamonds.amountReais(pixOrderDiamonds),
                "#111111", 22, true));
        card.addView(text("Preparando o QR Code e o código Pix…\n"
                + "Só um instante. Se a internet estiver lenta, "
                + "esta tela avisa e você pode tentar de novo ou "
                + "voltar aos vídeos.", "#333333", 17, false));
        Button back = button("← Voltar aos vídeos", false);
        back.setOnClickListener(v -> show("home"));
        card.addView(back);
        content.addView(card);
        contentScroll.scrollTo(0, 0);
        contentScroll.post(() -> contentScroll.scrollTo(0, 0));
    }

    private void showPixError(String message) {
        section = "pix_payment";
        contentScroll.setBackgroundColor(Color.WHITE);
        contentScroll.setVisibility(View.VISIBLE);
        feedContainer.setVisibility(View.GONE);
        content.removeAllViews();
        addLightHeader("Pagamento Pix", "home");
        LinearLayout card = lightCard();
        card.setBackgroundColor(Color.WHITE);
        card.addView(text(pixEmailMissing
                        ? "Falta seu e-mail no perfil"
                        : "Não consegui abrir o pagamento",
                "#B00020", 21, true));
        card.addView(text(message == null || message.isEmpty()
                ? "Tente de novo." : message, "#333333", 17, false));
        if (pixEmailMissing) {
            Button complete = button("Completar e-mail no perfil", true);
            complete.setOnClickListener(v -> show("complete_profile"));
            card.addView(complete);
        }
        Button retry = button("Tentar de novo", true);
        retry.setOnClickListener(v -> {
            if (pixPaymentInFlight) return;
            retry.setEnabled(false);
            startPixPayment(pixUid);
        });
        card.addView(retry);
        Button back = button("← Voltar aos vídeos", false);
        back.setOnClickListener(v -> show("home"));
        card.addView(back);
        content.addView(card);
        contentScroll.scrollTo(0, 0);
    }

    // Caminho manual: o código é montado aqui da chave Pix.
    private void showPixPayment(final String orderId, final int diamonds,
                                String pixKey, String name, String city) {
        try {
            final String payload = PixDiamonds.payload(
                    pixKey, name, city, PixDiamonds.amountReais(diamonds),
                    orderId);
            showPixPaymentReady(orderId, diamonds, payload, pixKey);
        } catch (Throwable e) {
            showPixError("Não consegui abrir o pagamento Pix. "
                    + "Tente de novo.");
        }
    }

    // Caminho automático: código já vem pronto do servidor; não
    // há chave Pix para mostrar, só o código daquela compra.
    private void showPixPaymentPayload(final String orderId,
                                       final int diamonds,
                                       String payload) {
        showPixPaymentReady(orderId, diamonds, payload, null);
    }

    // A MESMA tela branca de sempre: QR grande em cima, código
    // verde que fica azul ao copiar de verdade, contagem visual
    // de 4 minutos, voltar aos vídeos. Estado (copiado/prazo)
    // vem dos campos, então redesenhar não reinicia nada.
    private void showPixPaymentReady(final String orderId,
                                     final int diamonds,
                                     final String payload,
                                     final String pixKey) {
      try {
        section = "pix_payment";
        contentScroll.setBackgroundColor(Color.WHITE);
        contentScroll.setVisibility(View.VISIBLE);
        feedContainer.setVisibility(View.GONE);
        final int amount = PixDiamonds.amountReais(diamonds);
        content.removeAllViews();
        addLightHeader("Pagamento Pix", "home");
        LinearLayout card = lightCard();
        card.addView(text("💎 " + diamonds + " diamantes — R$ " + amount,
                "#111111", 22, true));
        card.addView(text("Toque no QR Code ou no código para copiar. "
                + "Depois cole no Pix do seu banco e pague. "
                + "Você tem 4 minutos depois de copiar.",
                "#333333", 16, false));
        ImageView qr = new ImageView(this);
        qr.setBackgroundColor(Color.WHITE);
        qr.setContentDescription("QR Code Pix — gerando…");
        final TextView qrWarning = text(
                "⚠️ O QR Code não carregou. Copie o código Pix "
                + "abaixo e cole no seu banco — funciona igual.",
                "#B00020", 16, true);
        qrWarning.setVisibility(View.GONE);
        new Thread(() -> {
            Bitmap qrBitmap = PixDiamonds.qrBitmap(payload, dp(280));
            runOnUiThread(() -> {
                if (qrBitmap != null) {
                    qr.setImageBitmap(qrBitmap);
                } else {
                    qr.setContentDescription("Use o código Pix abaixo");
                    qrWarning.setVisibility(View.VISIBLE);
                }
            });
        }).start();
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(
                dp(280), dp(280));
        qp.gravity = Gravity.CENTER_HORIZONTAL;
        qp.setMargins(0, dp(14), 0, dp(6));
        qr.setLayoutParams(qp);
        card.addView(qr);
        card.addView(qrWarning);
        final TextView keyView = pixKey == null || pixKey.isEmpty()
                ? null
                : text("Chave Pix: " + pixKey,
                        pixCopied && "key".equals(pixCopiedWhat)
                                ? "#1565C0" : "#1B8A2A", 15, true);
        if (keyView != null) {
            keyView.setPadding(0, dp(8), 0, 0);
            card.addView(keyView);
        }
        final TextView codeView = text(payload,
                pixCopied && "code".equals(pixCopiedWhat)
                        ? "#1565C0" : "#1B8A2A", 13, false);
        codeView.setTextIsSelectable(true);
        codeView.setPadding(0, dp(8), 0, dp(8));
        card.addView(codeView);
        final TextView timerView = text(
                "Copie o código para começar a contagem de 4 minutos.",
                "#B00020", 17, true);
        card.addView(timerView);
        final TextView statusView = text(
                pixCopied ? pixAnalysisSummary()
                        : "Aguardando pagamento… depois de copiar e "
                        + "pagar no banco, fica em análise e daqui "
                        + "a 10 minutos damos um retorno.",
                pixCopied ? "#1565C0" : "#333333", 16, pixCopied);
        card.addView(statusView);
        Button copy = button("Copiar código Pix", true);
        card.addView(copy);
        Button backVideos = button("← Voltar aos vídeos", false);
        backVideos.setOnClickListener(v -> show("home"));
        card.addView(backVideos);
        content.addView(card);
        contentScroll.scrollTo(0, 0);
        contentScroll.post(() -> contentScroll.scrollTo(0, 0));

        if (pixCopied && pixVisualDeadlineAt > 0) {
            startPixVisualCountdown(timerView);
            startPixAnalysisCountdown(statusView);
        }

        View.OnClickListener copyCode = v -> {
            if (!copyToClipboard("Pix Via Láxia", payload)) {
                Toast.makeText(this, "Não consegui copiar agora. "
                        + "Segure o código e copie manualmente.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            codeView.setTextColor(Color.rgb(21, 101, 192));
            Toast.makeText(this, "Código Pix copiado! "
                    + "Cole no banco e pague em até 4 minutos.",
                    Toast.LENGTH_LONG).show();
            markPixCopied(orderId, "code", timerView, statusView);
        };
        qr.setOnClickListener(copyCode);
        codeView.setOnClickListener(copyCode);
        copy.setOnClickListener(copyCode);
        if (keyView != null) {
            // Tocar na chave copia A CHAVE (não o código).
            keyView.setOnClickListener(v -> {
                if (!copyToClipboard("Chave Pix Via Láxia", pixKey)) {
                    Toast.makeText(this, "Não consegui copiar a "
                            + "chave agora. Segure e copie "
                            + "manualmente.", Toast.LENGTH_LONG).show();
                    return;
                }
                keyView.setTextColor(Color.rgb(21, 101, 192));
                Toast.makeText(this, "Chave Pix copiada! "
                        + "Cole no banco e pague em até 4 minutos.",
                        Toast.LENGTH_LONG).show();
                markPixCopied(orderId, "key", timerView, statusView);
            });
        }
        startPixOrderWatcher(orderId, diamonds);
      } catch (Throwable e) {
        showPixError("Não consegui abrir o pagamento Pix. "
                + "Tente de novo.");
      }
    }

    // Só diz "copiado" (azul) se copiar de verdade.
    private boolean copyToClipboard(String label, String value) {
        try {
            ClipboardManager clipboard = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null) return false;
            clipboard.setPrimaryClip(
                    ClipData.newPlainText(label, value));
            try {
                if (clipboard.hasPrimaryClip()
                        && clipboard.getPrimaryClip() != null
                        && clipboard.getPrimaryClip()
                                .getItemCount() > 0) {
                    CharSequence copied = clipboard.getPrimaryClip()
                            .getItemAt(0).coerceToText(this);
                    return copied != null
                            && value.equals(copied.toString());
                }
            } catch (Exception ignored) {
                // Alguns aparelhos não deixam reler: confia na
                // gravação que não deu erro.
                return true;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void markPixCopied(String orderId, String what,
                               TextView timerView,
                               TextView statusView) {
        if (!pixCopied) {
            pixCopied = true;
            pixCopiedAt = System.currentTimeMillis();
            pixVisualDeadlineAt = pixCopiedAt + 4L * 60L * 1000L;
            pixAnalysisDeadlineNotified = false;
            // Grava só copiedAt; validade real (30 min) fica. O
            // Apoio deriva o prazo de análise de copiedAt + 10 min.
            PixDiamonds.markCopied(orderId);
            savePixAnalysisPrefs(orderId);
            startPixVisualCountdown(timerView);
            startPixAnalysisCountdown(statusView);
            schedulePixAnalysisDeadlineNotice();
        }
        pixCopiedWhat = what;
        if (statusView != null) {
            statusView.setText(pixAnalysisSummary());
            statusView.setTextColor(Color.rgb(21, 101, 192));
            statusView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
    }

    private String pixAnalysisSummary() {
        long deadline = PixDiamonds.analysisDeadlineAt(pixCopiedAt);
        long remaining = deadline - System.currentTimeMillis();
        if (remaining <= 0) {
            return "🔎 Pagamento em análise. Os 10 minutos "
                    + "passaram e ainda não houve confirmação. "
                    + "Se você já pagou, fale com o suporte ao "
                    + "cliente pelo fone de ouvido; não pague de novo.";
        }
        long seconds = (remaining + 999L) / 1000L;
        return String.format(Locale.ROOT,
                "🔎 Pagamento em análise. Daqui a 10 minutos "
                + "damos um retorno. Tempo de análise: %d:%02d. "
                + "Você pode voltar aos vídeos; se confirmar "
                + "antes, os diamantes entram na sua carteira.",
                seconds / 60L, seconds % 60L);
    }

    private void startPixAnalysisCountdown(final TextView statusView) {
        if (pixAnalysisCountdown != null) {
            pixAnalysisCountdown.cancel();
            pixAnalysisCountdown = null;
        }
        long remaining = PixDiamonds.analysisDeadlineAt(pixCopiedAt)
                - System.currentTimeMillis();
        if (statusView == null) return;
        statusView.setText(pixAnalysisSummary());
        if (remaining <= 0) return;
        pixAnalysisCountdown = new android.os.CountDownTimer(
                remaining, 1000L) {
            @Override public void onTick(long millisLeft) {
                statusView.setText(pixAnalysisSummary());
            }
            @Override public void onFinish() {
                statusView.setText(pixAnalysisSummary());
            }
        }.start();
    }

    private void stopPixAnalysisTimers() {
        if (pixAnalysisCountdown != null) {
            pixAnalysisCountdown.cancel();
            pixAnalysisCountdown = null;
        }
        if (pixAnalysisDeadlineRunnable != null) {
            handler.removeCallbacks(pixAnalysisDeadlineRunnable);
            pixAnalysisDeadlineRunnable = null;
        }
    }

    private void schedulePixAnalysisDeadlineNotice() {
        if (pixAnalysisDeadlineRunnable != null) {
            handler.removeCallbacks(pixAnalysisDeadlineRunnable);
        }
        long remaining = PixDiamonds.analysisDeadlineAt(pixCopiedAt)
                - System.currentTimeMillis();
        pixAnalysisDeadlineRunnable = () -> {
            if (pixConfirmedNotified || pixAnalysisDeadlineNotified
                    || pixOrderId == null) return;
            pixAnalysisDeadlineNotified = true;
            VideoStore.prefs(this).edit()
                    .putBoolean("pix_analysis_deadline_notified", true)
                    .apply();
            Toast.makeText(this, pixAnalysisSummary(),
                    Toast.LENGTH_LONG).show();
        };
        handler.postDelayed(pixAnalysisDeadlineRunnable,
                Math.max(0L, remaining));
    }

    private void savePixAnalysisPrefs(String orderId) {
        VideoStore.prefs(this).edit()
                .putString("pix_analysis_order_id", orderId)
                .putInt("pix_analysis_diamonds", pixOrderDiamonds)
                .putLong("pix_analysis_copied_at", pixCopiedAt)
                .putBoolean("pix_analysis_deadline_notified", false)
                .apply();
    }

    private void clearPixAnalysisPrefs() {
        VideoStore.prefs(this).edit()
                .remove("pix_analysis_order_id")
                .remove("pix_analysis_diamonds")
                .remove("pix_analysis_copied_at")
                .remove("pix_analysis_deadline_notified")
                .apply();
    }

    // Fechou e reabriu dentro da análise: retoma ouvinte e prazo
    // do mesmo pedido, sem criar outro nem prender nos vídeos.
    private void restorePixAnalysisIfNeeded() {
        if (pixAnalysisRestored || pixOrderId != null) return;
        pixAnalysisRestored = true;
        SharedPreferences prefs = VideoStore.prefs(this);
        String orderId = prefs.getString("pix_analysis_order_id", "");
        long copiedAt = prefs.getLong("pix_analysis_copied_at", 0L);
        if (orderId.isEmpty() || copiedAt <= 0) return;
        // Pedido velho demais (validade real de 30 min): limpa.
        if (System.currentTimeMillis() - copiedAt
                > PixDiamonds.ORDER_VALIDITY_MS) {
            clearPixAnalysisPrefs();
            return;
        }
        pixOrderId = orderId;
        pixOrderDiamonds = prefs.getInt("pix_analysis_diamonds", 0);
        pixCopied = true;
        pixCopiedAt = copiedAt;
        pixVisualDeadlineAt = copiedAt + 4L * 60L * 1000L;
        pixAnalysisDeadlineNotified = prefs.getBoolean(
                "pix_analysis_deadline_notified", false);
        startPixOrderWatcher(orderId, pixOrderDiamonds);
        schedulePixAnalysisDeadlineNotice();
    }

    private void startPixVisualCountdown(final TextView timerView) {
        stopPixCountdown();
        long remaining = pixVisualDeadlineAt
                - System.currentTimeMillis();
        if (remaining <= 0) {
            timerView.setText("⏱ Os 4 minutos acabaram. Se você já "
                    + "pagou, aguarde a confirmação; senão, volte e "
                    + "faça um novo pedido.");
            return;
        }
        pixCountdown = new android.os.CountDownTimer(remaining,
                1000L) {
            @Override public void onTick(long millisLeft) {
                long seconds = millisLeft / 1000L;
                timerView.setText(String.format(Locale.ROOT,
                        "⏱ Tempo para pagar: %d:%02d",
                        seconds / 60L, seconds % 60L));
            }
            @Override public void onFinish() {
                timerView.setText("⏱ Os 4 minutos acabaram. Se você "
                        + "já pagou, aguarde a confirmação; senão, "
                        + "volte e faça um novo pedido.");
            }
        }.start();
    }

    private void creatorCard(String title, String body) {
        LinearLayout card = lightCard();
        card.addView(text(title, "#111111", 19, true));
        card.addView(text(body, "#333333", 16, false));
        content.addView(card);
    }

    private void refreshProfileSection() {
        content.removeAllViews();
        if ("public_profile".equals(section)) showPublicProfile();
        else showProfile();
    }

    private Button signChooserButton(EditText signInput) {
        Button choose = button("Escolher signo", false);
        String[] signs = {"Áries", "Touro", "Gêmeos", "Câncer", "Leão", "Virgem",
                "Libra", "Escorpião", "Sagitário", "Capricórnio", "Aquário", "Peixes"};
        choose.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Escolha seu signo")
                .setItems(signs, (dialog, which) -> signInput.setText(signs[which]))
                .setNegativeButton("Cancelar", null)
                .show());
        return choose;
    }

    private boolean validAge(String value) {
        if (value == null || value.trim().isEmpty()) return true;
        try {
            int age = Integer.parseInt(value.trim());
            return age >= 5 && age <= 120;
        } catch (Exception e) {
            return false;
        }
    }

    private void showEditProfile() {
        showCompleteProfile();
    }

    // Data de nascimento real: dia, mês e ano de verdade (15/58/2008 não
    // passa). Calendar com setLenient(false) só valida ao ler o tempo, por
    // isso getTimeInMillis() é chamado de propósito aqui.
    // Aceita a data junta sem barra (18092000) e também com barra
    // (18/09/2000). Devolve {dia, mês, ano} ou null se não der para ler.
    private int[] birthDateParts(String value) {
        if (value == null) return null;
        String cleanValue = value.trim();
        try {
            if (cleanValue.matches("\\d{8}")) {
                return new int[]{
                        Integer.parseInt(cleanValue.substring(0, 2)),
                        Integer.parseInt(cleanValue.substring(2, 4)),
                        Integer.parseInt(cleanValue.substring(4, 8))};
            }
            String[] parts = cleanValue.split("/", -1);
            if (parts.length != 3
                    || parts[0].trim().length() > 2
                    || parts[1].trim().length() > 2
                    || parts[2].trim().length() != 4) return null;
            return new int[]{
                    Integer.parseInt(parts[0].trim()),
                    Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim())};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String birthDateError(String value) {
        String cleanValue = value == null ? "" : value.trim();
        int[] parts = birthDateParts(cleanValue);
        if (parts == null) {
            return "Data de nascimento inválida. Escreva tudo junto, ex.: 18092000, ou com barra 18/09/2000.";
        }
        int day = parts[0];
        int month = parts[1];
        int year = parts[2];
        if (month < 1 || month > 12) {
            return "Mês inválido: o mês vai de 01 a 12. Confira a data de nascimento.";
        }
        if (day < 1 || day > 31) {
            return "Dia inválido: o dia vai de 01 a 31. Confira a data de nascimento.";
        }
        java.util.Calendar now = java.util.Calendar.getInstance();
        if (year < now.get(java.util.Calendar.YEAR) - 120
                || year > now.get(java.util.Calendar.YEAR)) {
            return "Ano inválido. Confira o ano de nascimento, ex.: 1990.";
        }
        try {
            java.util.Calendar birth = java.util.Calendar.getInstance();
            birth.clear();
            birth.setLenient(false);
            birth.set(year, month - 1, day);
            birth.getTimeInMillis();
            if (birth.after(now)) {
                return "Data de nascimento no futuro. Confira dia/mês/ano.";
            }
        } catch (IllegalArgumentException e) {
            return "Essa data não existe no calendário. Confira dia/mês/ano, ex.: 12/12/1990.";
        }
        int age = ageFromBirthDate(cleanValue);
        if (age < 0) {
            return "Confira a data de nascimento: dia/mês/ano, ex.: 12/12/1990.";
        }
        return null;
    }

    private String normalizedBirthDate(String value) {
        int[] parts = birthDateParts(value);
        if (parts == null) return value == null ? "" : value.trim();
        return String.format(Locale.ROOT, "%02d/%02d/%04d",
                parts[0], parts[1], parts[2]);
    }

    private int ageFromBirthDate(String value) {
        try {
            int[] parts = birthDateParts(value);
            if (parts == null) return -1;
            int day = parts[0];
            int month = parts[1];
            int year = parts[2];
            if (day < 1 || day > 31 || month < 1 || month > 12) return -1;
            java.util.Calendar birth = java.util.Calendar.getInstance();
            birth.clear();
            birth.setLenient(false);
            birth.set(year, month - 1, day);
            birth.getTimeInMillis();
            java.util.Calendar now = java.util.Calendar.getInstance();
            if (birth.after(now)) return -1;
            int age = now.get(java.util.Calendar.YEAR) - year;
            if (now.get(java.util.Calendar.MONTH) < month - 1
                    || (now.get(java.util.Calendar.MONTH) == month - 1
                    && now.get(java.util.Calendar.DAY_OF_MONTH) < day)) age--;
            return age >= 5 && age <= 120 ? age : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    private void showCompleteProfile() {
        SharedPreferences prefs = VideoStore.prefs(this);
        content.removeAllViews();
        addTitle("Seu perfil");
        addText("Nome completo, foto, apelido/@ e e-mail. "
                + "O e-mail registra sua conta no Firebase: tudo que você "
                + "postar, comentar e curtir fica ligado a ele. Se "
                + "desinstalar e entrar com o mesmo e-mail, seu perfil e "
                + "seus dados voltam do mesmo jeito.",
                "#CFCFD8", 16);
        Button photoButton = button("Colocar foto do perfil", false);
        photoButton.setOnClickListener(v -> chooseProfilePhoto());
        content.addView(photoButton);
        String suggestedName = prefs.getString("profile_name", "");
        if (suggestedName.trim().isEmpty()) suggestedName = AccountSync.currentDisplayName();
        EditText nameInput = input("Nome completo", suggestedName);
        String suggestedUsername = prefs.getString("profile_username", "");
        if (suggestedUsername.trim().isEmpty() && !suggestedName.trim().isEmpty()) {
            suggestedUsername = "@" + ProfileStore.usernameForOwner(suggestedName);
        }
        EditText usernameInput = input("Apelido/@, ex.: @meunome", suggestedUsername);
        content.addView(nameInput);
        content.addView(usernameInput);
        // 0.47.35: número único de entrada, na ordem de registro,
        // para sempre dele (aparece junto ao @ no perfil).
        long myMemberNumber = prefs.getLong("profile_member_number", 0);
        addText(myMemberNumber > 0
                        ? "Seu número de usuário: nº " + myMemberNumber
                                + " (único, nunca se repete, é seu para sempre)"
                        : "Ao confirmar, a plataforma coloca automaticamente "
                                + "o seu número de usuário único junto ao @, "
                                + "na ordem de entrada (ex.: se já entraram "
                                + "duas pessoas, o seu é o nº 3).",
                "#FFD54F", 15);
        String registeredEmail = AccountSync.currentEmail();
        EditText emailInput = input("E-mail (registra sua conta)",
                registeredEmail.isEmpty()
                        ? prefs.getString("profile_email", "") : registeredEmail);
        emailInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        content.addView(emailInput);
        if (!AccountSync.hasRegisteredEmail()) {
            addText("Depois de salvar, confirme o e-mail em Conta / "
                    + "Entrar para registrar a conta. Sem confirmar, os "
                    + "dados ficam só neste aparelho.", "#F5A623", 14);
        }
        Button save = button("Confirmar", true);
        save.setOnClickListener(v -> {
            String name = clean(nameInput, "");
            if (name.isEmpty()) {
                Toast.makeText(this, "Escreva seu nome completo.", Toast.LENGTH_LONG).show();
                return;
            }
            String usernameError = ProfileStore.usernameError(clean(usernameInput, ""), takenUsernames());
            if (usernameError != null) {
                Toast.makeText(this, usernameError, Toast.LENGTH_LONG).show();
                return;
            }
            String email = clean(emailInput, "");
            if (email.isEmpty()) {
                emailInput.setError("Informe seu e-mail.");
                emailInput.requestFocus();
                return;
            }
            if (!email.matches("^[^@ ]+@[^@ ]+\\.[^@ ]+$")) {
                emailInput.setError("Confira o e-mail, ex.: nome@email.com");
                emailInput.requestFocus();
                return;
            }
            prefs.edit()
                    .putString("profile_owner_uid", AccountSync.currentUid())
                    .putString("profile_name", name)
                    .putString("profile_username", ProfileStore.displayUsername(clean(usernameInput, "")))
                    .putString("profile_email", email)
                    .putBoolean("profile_completed_local", true)
                    .putLong("terms_accepted_at", System.currentTimeMillis())
                    .apply();
            if (AccountSync.isSignedIn()) {
                prefs.edit().putString("profile_completed_uid",
                        AccountSync.currentUid()).apply();
                AccountSync.saveCurrentProfileCache(this);
            }
            Toast.makeText(this, "Nome e e-mail confirmados e salvos. Já pode usar e publicar!",
                    Toast.LENGTH_LONG).show();
            // Identidade segura por trás, sem pedir e-mail/senha e sem
            // travar o uso se o servidor ainda não estiver liberado.
            ensureIdentityInBackground();
            autoSyncProfile(true);
            show("profile");
        });
        content.addView(save);
        Button back = button("Voltar aos vídeos", false);
        back.setOnClickListener(v -> show("home"));
        content.addView(back);
    }

    private void chooseProfilePhoto() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQ_PHOTO);
    }

    private String profileShareText(String name, String username, String bio) {
        String link = PublicProfileSearch.profileLink(username);
        StringBuilder text = new StringBuilder();
        text.append(name).append(" (").append(ProfileStore.displayUsername(username))
                .append(") no Via Láxia");
        if (bio != null && !bio.trim().isEmpty()) text.append("\n").append(bio.trim());
        if (!link.isEmpty()) {
            text.append("\n\nAbra meu perfil no Via Láxia: ").append(link);
            text.append("\nSe não abrir, copie o link, abra o Via Láxia e toque em "
                    + "Perfil > Adicionar amigos > Colar link do perfil.");
        }
        return text.toString();
    }

    private void shareProfile(String name, String username, String bio) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, "Perfil no Via Láxia");
        intent.putExtra(Intent.EXTRA_TEXT, profileShareText(name, username, bio));
        try { startActivity(Intent.createChooser(intent, "Compartilhar perfil")); }
        catch (Exception e) { Toast.makeText(this, "Não encontrei aplicativo para compartilhar.", Toast.LENGTH_LONG).show(); }
    }

    // 0.47.15: compartilha o link oficial do Via Láxia (sempre a
    // versão mais nova) pelo compartilhamento do Android —
    // WhatsApp e demais aplicativos aparecem na lista.
    private void shareAppLink() {
        // 0.47.78: compartilhar genérico do aplicativo. Link de
        // convite uso único só é gerado no Apoio, pelo Marco.
        String link = "https://tvlgmnbv-del.github.io/MV-VIDEO/";
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, "Via Láxia");
        intent.putExtra(Intent.EXTRA_TEXT,
                "Vem para o Via Láxia comigo! Toque no link, baixe e "
                + "instale o aplicativo e abra para montar seu perfil: "
                + link);
        try { startActivity(Intent.createChooser(intent,
                "Compartilhar link do aplicativo")); }
        catch (Exception e) { Toast.makeText(this,
                "Não encontrei aplicativo para compartilhar.",
                Toast.LENGTH_LONG).show(); }
    }

    private void copyMyProfileLink() {
        if (AccountSync.isSignedIn()) {
            AccountSync.prepareLocalProfileForUid(this, AccountSync.currentUid());
        }
        String username = VideoStore.prefs(this).getString("profile_username", "");
        String link = PublicProfileSearch.profileLink(username);
        if (link.isEmpty()) {
            Toast.makeText(this, "Complete seu perfil com um @ válido para gerar o link.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("Perfil Via Láxia", link));
        }
        Toast.makeText(this, "Link copiado: " + link
                + "\nEnvie para a outra conta/pessoa tocar ou colar em Adicionar amigos.",
                Toast.LENGTH_LONG).show();
    }

    private void pasteProfileLink() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        String pasted = "";
        if (clipboard != null && clipboard.hasPrimaryClip()
                && clipboard.getPrimaryClip() != null
                && clipboard.getPrimaryClip().getItemCount() > 0) {
            CharSequence value = clipboard.getPrimaryClip().getItemAt(0).coerceToText(this);
            if (value != null) pasted = value.toString();
        }
        String username = PublicProfileSearch.extractUsername(pasted);
        if (username.isEmpty()) {
            Toast.makeText(this, "Não achei link de perfil copiado. Copie o link "
                    + "vialaxia://perfil/@nome e toque aqui de novo.", Toast.LENGTH_LONG).show();
            return;
        }
        friendSearchQuery = "@" + username;
        openRemoteProfileByUsername(username, "friends");
    }


    // De hora em hora, com o aplicativo aberto: vibra 10 segundos sem
    // parar e uma voz de mulher/menina suave fala "Via Láxia".
    private void scheduleHourlyViaLaxia() {
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    android.os.Vibrator vibrator = (android.os.Vibrator)
                            getSystemService(Context.VIBRATOR_SERVICE);
                    if (vibrator != null) {
                        long[] pattern = {0, 10000};
                        if (Build.VERSION.SDK_INT >= 26) {
                            vibrator.vibrate(android.os.VibrationEffect
                                    .createWaveform(pattern, -1));
                        } else {
                            vibrator.vibrate(pattern, -1);
                        }
                    }
                } catch (Exception ignored) { }
                speakViaLaxiaSoft();
                handler.postDelayed(this, 60L * 60L * 1000L);
            }
        }, 60L * 60L * 1000L);
    }

    private void speakViaLaxiaSoft() {
        try {
            if (museTts != null && museTtsReady) {
                museTts.setPitch(1.45f);
                museTts.setSpeechRate(0.88f);
                try {
                    for (android.speech.tts.Voice voice : museTts.getVoices()) {
                        String n = voice.getName().toLowerCase();
                        if (n.contains("female") || n.contains("mulher")
                                || n.contains("maria") || n.contains("luciana")) {
                            museTts.setVoice(voice);
                            break;
                        }
                    }
                } catch (Exception ignored) { }
                museTts.speak("Via Láxia", TextToSpeech.QUEUE_ADD,
                        null, "via-laxia-hour");
                return;
            }
        } catch (Exception ignored) { }
        speakMuse("Via Láxia");
    }

    // Loja virtual: produto com nome e valor; confirma a música,
    // publica o vídeo e o link embaixo direciona para o perfil,
    // contato e mensagem do vendedor.
    private void showVirtualStore() {
        addLightHeader("🛒 Loja virtual", "profile");
        SharedPreferences prefs = VideoStore.prefs(this);
        LinearLayout card = lightCard();
        card.addView(text("Carrinho vermelho e branco, cor do Via Láxia. "
                + "Cadastre o produto, confirme a música e publique o "
                + "vídeo. Embaixo do produto fica o link para o perfil, "
                + "contato e mensagem.", "#222222", 16, false));
        content.addView(card);
        EditText productName = input("Nome do produto", "");
        EditText productValue = input("Valor (ex.: R$ 49,90)", "");
        EditText productMusic = input("Música do vídeo (nome ou link)", "");
        content.addView(productName);
        content.addView(productValue);
        content.addView(productMusic);
        Button confirm = button("Confirmar música e publicar vídeo", true);
        confirm.setOnClickListener(v -> {
            String name = productName.getText().toString().trim();
            String value = productValue.getText().toString().trim();
            String music = productMusic.getText().toString().trim();
            if (name.isEmpty() || value.isEmpty()) {
                Toast.makeText(this, "Preencha nome e valor do produto.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            String saved = prefs.getString("virtual_store_products", "");
            String entry = name + "\u0001" + value + "\u0001" + music;
            prefs.edit().putString("virtual_store_products",
                    saved.isEmpty() ? entry : entry + "\u0002" + saved).apply();
            Toast.makeText(this, "Produto confirmado com a música. "
                    + "Agora publique o vídeo.", Toast.LENGTH_LONG).show();
            showPostChooser();
        });
        content.addView(confirm);
        String saved = prefs.getString("virtual_store_products", "");
        if (!saved.isEmpty()) {
            addText("Produtos da loja", "#111111", 20);
            for (String entry : saved.split("\u0002")) {
                String[] parts = entry.split("\u0001", -1);
                if (parts.length < 2) continue;
                LinearLayout item = lightCard();
                item.addView(text(parts[0], "#111111", 19, true));
                item.addView(text(parts[1], "#C62828", 18, true));
                if (parts.length > 2 && !parts[2].isEmpty()) {
                    item.addView(text("🎵 " + parts[2], "#555555", 15, false));
                }
                TextView link = text("Ver perfil · contato · mensagem ›",
                        "#1565C0", 16, true);
                link.setPadding(0, dp(8), 0, 0);
                link.setOnClickListener(v -> show("messages"));
                item.addView(link);
                content.addView(item);
            }
        }
    }

    private void showPreparedProfilePage(String title, String message) {
        addLightHeader(title, isProfileMenuPage(section) ? "profile_menu" : "profile");
        LinearLayout card = lightCard();
        card.addView(text(message, "#222222", 17, false));
        content.addView(card);
    }

    private void showAddFriends() {
        addTitle("Adicionar amigos");
        addText("Procure pessoas reais pelo nome ou @, cole o link de um perfil "
                + "(vialaxia://perfil/@nome) ou envie o link do seu perfil para outra "
                + "conta/pessoa. Só aparece o perfil público sincronizado; e-mail, "
                + "telefone nunca aparecem.", "#CFCFD8", 16);

        // Garante que o próprio perfil público esteja sincronizado para a
        // outra conta conseguir achar esta. Uma tentativa silenciosa por
        // abertura; o estado aparece abaixo, sem fingir que sincronizou.
        if (AccountSync.isSignedIn() && profileGatePassed() && !ownProfileSyncTried) {
            ownProfileSyncTried = true;
            autoSyncProfile(false);
        }
        String syncState = AccountSync.currentUid().equals(
                VideoStore.prefs(this).getString("profile_sync_uid", ""))
                ? VideoStore.prefs(this).getString("profile_sync_state", "") : "";
        String myUsername = VideoStore.prefs(this).getString("profile_username", "");
        LinearLayout mine = card();
        mine.addView(text("Via Lacta 0.35.0 (teste)", "#8E8E99", 13, false));
        mine.addView(text("Seu perfil público: "
                + (myUsername.isEmpty() ? "sem @ ainda" : myUsername), "#FFFFFF", 17, true));
        mine.addView(text("synced".equals(syncState)
                ? "Sincronizado no servidor. Outra conta pode procurar pelo seu nome ou @."
                : "Ainda não sincronizou no servidor nesta conta. Toque em "
                        + "\"Atualizar meu perfil público agora\" e espere a confirmação; "
                        + "sem sincronizar, outra conta não acha você na busca.",
                "#CFCFD8", 15, false));
        Button syncNow = button("Atualizar meu perfil público agora", false);
        syncNow.setOnClickListener(v -> AccountSync.syncProfile(this, toastCallback()));
        mine.addView(syncNow);
        Button copyLink = button("Copiar link do meu perfil", false);
        copyLink.setOnClickListener(v -> copyMyProfileLink());
        mine.addView(copyLink);
        Button sendLink = button("Enviar link do meu perfil para outra conta/pessoa", true);
        sendLink.setOnClickListener(v -> shareProfile(
                VideoStore.prefs(this).getString("profile_name", "Meu perfil"),
                myUsername.isEmpty() ? "@meuperfil" : myUsername,
                VideoStore.prefs(this).getString("profile_bio", "")));
        mine.addView(sendLink);
        content.addView(mine);

        EditText search = input("Procurar pessoa real pelo nome, @ ou link", friendSearchQuery);
        content.addView(search);
        Button find = button("Procurar pessoas reais", true);
        find.setOnClickListener(v -> {
            friendSearchQuery = search.getText().toString().trim();
            searchOnlinePeople(friendSearchQuery);
        });
        content.addView(find);
        Button paste = button("Colar link do perfil", false);
        paste.setOnClickListener(v -> pasteProfileLink());
        content.addView(paste);

        String query = friendSearchQuery.trim();
        addText(query.isEmpty() ? "Pessoas reais no Via Láxia" : "Resultado: pessoas reais",
                "#FFFFFF", 19);
        if (onlinePeopleLoading) {
            addText("Procurando no servidor...", "#CFCFD8", 16);
        } else if (onlinePeopleQuery == null) {
            addText("Procurando pessoas reais no servidor...", "#CFCFD8", 16);
            handler.post(() -> {
                if ("friends".equals(section) && onlinePeopleQuery == null) {
                    searchOnlinePeople(friendSearchQuery);
                }
            });
        } else if (!onlinePeopleMessage.isEmpty()) {
            LinearLayout warning = card();
            warning.addView(text("⚠ " + onlinePeopleMessage, "#FFFFFF", 16, true));
            content.addView(warning);
        }
        if (!onlinePeopleLoading && onlinePeopleQuery != null && onlinePeople.isEmpty()
                && onlinePeopleMessage.isEmpty()) {
            addText("Não achei perfil público sincronizado com esse nome ou @. "
                    + "Confira o @ exato e se a outra conta entrou, completou o perfil "
                    + "e sincronizou. Conta só criada, sem completar perfil, não aparece.",
                    "#CFCFD8", 16);
        }
        for (PublicProfileSearch.PublicProfile profile : onlinePeople) {
            LinearLayout person = card();
            boolean isMine = profile.uid.equals(AccountSync.currentUid());
            person.addView(text(profile.displayName + "  @" + profile.username
                    + (isMine ? "  ·  sua conta" : ""), "#FFFFFF", 18, true));
            person.addView(text(profile.bio.isEmpty()
                    ? "Perfil público no Via Láxia. Toque para abrir."
                    : profile.bio, "#CFCFD8", 15, false));
            person.setOnClickListener(v -> openRemoteProfile(profile, "friends"));
            content.addView(person);
        }

        // Exemplos locais continuam, claramente separados das pessoas reais.
        String localQuery = PublicProfileSearch.searchKey(query.replace("@", ""));
        addText("Exemplos neste aparelho (não são contas reais)", "#FFFFFF", 19);
        int shownPeople = 0;
        for (String owner : uniqueOwnerNames()) {
            String username = ProfileStore.usernameForOwner(owner);
            if (!localQuery.isEmpty()
                    && !PublicProfileSearch.searchKey(owner).contains(localQuery)
                    && !username.contains(localQuery.replace(" ", "_"))) continue;
            if (shownPeople >= 12) break;
            shownPeople++;
            LinearLayout person = card();
            person.addView(text(owner + "  @" + username, "#FFFFFF", 18, true));
            person.addView(text(VideoStore.isBlocked(this, owner)
                    ? "Você bloqueou esta pessoa. Toque para ver o perfil."
                    : ProfileStore.bioForOwner(owner), "#CFCFD8", 15, false));
            person.setOnClickListener(v -> openPublicProfile(owner, "friends"));
            content.addView(person);
        }
        if (shownPeople == 0) {
            addText("Nenhum exemplo local com esse nome ou @.", "#CFCFD8", 16);
        }

        // Agenda só é pedida quando a pessoa toca aqui — nunca ao abrir o aplicativo.
        Button agenda = button("📇 Encontrar pessoas na agenda do celular", false);
        agenda.setOnClickListener(v -> openAgendaContacts());
        content.addView(agenda);
        addText("A agenda só é usada se você liberar. Os contatos ficam neste aparelho neste teste e nada é enviado para fora.", "#CFCFD8", 15);
        if (showAgendaContacts) addAgendaContacts();

        Button back = button("Voltar ao perfil", false);
        back.setOnClickListener(v -> show("profile"));
        content.addView(back);
    }

    private void searchOnlinePeople(String query) {
        String linked = PublicProfileSearch.extractUsername(query == null ? "" : query);
        String lower = query == null ? "" : query.toLowerCase(Locale.ROOT);
        if ((lower.contains("vialaxia://") || lower.contains("vialike://"))
                && !linked.isEmpty()) {
            friendSearchQuery = "@" + linked;
            openRemoteProfileByUsername(linked, "friends");
            return;
        }
        onlinePeopleLoading = true;
        onlinePeopleQuery = query;
        onlinePeopleMessage = "";
        onlinePeople = new ArrayList<>();
        show("friends");
        PublicProfileSearch.search(query, new PublicProfileSearch.Callback() {
            @Override public void onResult(List<PublicProfileSearch.PublicProfile> profiles) {
                onlinePeopleLoading = false;
                onlinePeople = profiles;
                onlinePeopleMessage = "";
                if ("friends".equals(section)) show("friends");
            }
            @Override public void onError(String message) {
                onlinePeopleLoading = false;
                onlinePeople = new ArrayList<>();
                onlinePeopleMessage = message;
                if ("friends".equals(section)) show("friends");
            }
        });
    }

    private void openAgendaContacts() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, REQ_CONTACTS);
            return;
        }
        showAgendaContacts = true;
        show("friends");
    }

    private void addAgendaContacts() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            addText("Agenda não liberada. Você pode convidar pelo WhatsApp ou procurar pelo @ quando o servidor estiver ligado.", "#CFCFD8", 16);
            return;
        }
        Map<String, String> contacts = new LinkedHashMap<>();
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER},
                    null, null,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC");
            if (cursor != null) {
                int nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME);
                int numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER);
                while (cursor.moveToNext() && contacts.size() < 100) {
                    String name = nameIndex >= 0 ? cursor.getString(nameIndex) : "";
                    String number = numberIndex >= 0 ? cursor.getString(numberIndex) : "";
                    if (name == null || name.trim().isEmpty()) continue;
                    String key = name.trim().toLowerCase(Locale.ROOT) + "|" + (number == null ? "" : number.replaceAll("[^0-9]", ""));
                    if (!contacts.containsKey(key)) contacts.put(key, name.trim());
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        if (contacts.isEmpty()) {
            addText("Não encontrei contatos com telefone na agenda deste celular.", "#CFCFD8", 16);
            return;
        }
        addText("Pessoas da sua agenda (só neste aparelho)", "#FFFFFF", 19);
        for (String name : contacts.values()) {
            LinearLayout card = card();
            card.addView(text(name, "#FFFFFF", 19, true));
            card.addView(text("Convide para conhecer seu perfil no Via Láxia.", "#CFCFD8", 15, false));
            Button invite = button("Convidar", false);
            invite.setOnClickListener(v -> shareProfile(
                    VideoStore.prefs(this).getString("profile_name", "Meu perfil"),
                    VideoStore.prefs(this).getString("profile_username", "@meuperfil"),
                    VideoStore.prefs(this).getString("profile_bio", "")));
            card.addView(invite);
            content.addView(card);
        }
    }

    private void addProfileVideo(VideoStore.VideoItem video) {
        LinearLayout card = card();
        ImageView image = new ImageView(this);
        image.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(260)));
        image.setBackgroundResource(R.drawable.bg_video_placeholder);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(image);
        String gridThumb = video.thumbnailUrl != null
                && video.thumbnailUrl.startsWith("https://")
                ? video.thumbnailUrl : "";
        if (gridThumb.isEmpty() && isYoutubeEmbed(video.uri)) {
            String ytId = youtubeEmbedId(video.uri);
            if (!ytId.isEmpty()) {
                gridThumb = "https://i.ytimg.com/vi/" + ytId
                        + "/hqdefault.jpg";
            }
        }
        if (!gridThumb.isEmpty()) {
            final String thumbUrl = gridThumb;
            THUMB_EXECUTOR.execute(() -> {
                if (image.getParent() == null) return;
                Bitmap bitmap = downloadBitmap(thumbUrl);
                if (bitmap != null) {
                    runOnUiThread(() -> {
                        if (image.getParent() != null) {
                            setSharpBitmap(image, bitmap);
                        }
                    });
                }
            });
        } else if (video.uri != null && !video.uri.isEmpty()) {
            loadThumbnail(image, Uri.parse(video.uri));
        }
        if (video.filePending) {
            TextView pending = text("🎬 " + displayTitle(video)
                    + "\nPublicado — arquivo ainda no aparelho do dono",
                    "#FFFFFF", 13, true);
            pending.setShadowLayer(7, 0, 1, Color.BLACK);
            pending.setPadding(dp(8), dp(6), dp(8), dp(6));
            card.addView(pending);
        }
        card.addView(text((video.draft ? "Rascunho: " : "▶ ") + displayTitle(video), "#FFFFFF", 20, true));
        if (video.caption != null && !video.caption.trim().isEmpty()) {
            card.addView(text(video.caption, "#CFCFD8", 16, false));
        }
        card.addView(text("♥ " + formatCount(video.baseLikes + (VideoStore.isLiked(this, video.id) ? 1 : 0))
                + "   💬 " + formatCount(video.baseComments + VideoStore.comments(this, video.id).size())
                + "   ➦ " + formatCount(VideoStore.shareCount(this, video)), "#FFFFFF", 15, false));
        card.setOnClickListener(v -> {
            if (video.uri == null || video.uri.isEmpty()) return;
            Intent intent = new Intent(this, PlayerActivity.class);
            intent.putExtra("uri", video.uri);
            intent.putExtra("title", displayTitle(video));
            intent.putExtra("caption", video.caption);
            startActivity(intent);
        });
        content.addView(card);
    }

    private boolean isLightSection(String value) {
        return "gifts".equals(value) || "diamond_shop".equals(value) || "pix_payment".equals(value) || "profile_menu".equals(value) || "history".equals(value) || "offline".equals(value)
                || "qr".equals(value) || "earn_money".equals(value) || "creator".equals(value)
                || "boost".equals(value) || "mv_shop".equals(value) || "mv_credit".equals(value)
                || "request_publications".equals(value) || "favorite_materials".equals(value)
                || "settings".equals(value) || "support".equals(value) || isSettingsSubpage(value);
    }

    private boolean isProfileMenuPage(String value) {
        return "history".equals(value) || "offline".equals(value) || "qr".equals(value)
                || "earn_money".equals(value) || "creator".equals(value) || "boost".equals(value)
                || "mv_shop".equals(value) || "mv_credit".equals(value)
                || "request_publications".equals(value) || "favorite_materials".equals(value);
    }

    private boolean isSettingsSubpage(String value) {
        return "language".equals(value) || "phone_link".equals(value) || "account_management".equals(value)
                || "privacy_settings".equals(value) || "push_notifications".equals(value)
                || "other_notifications".equals(value) || "wallet".equals(value)
                || "parental".equals(value) || "help".equals(value) || "about".equals(value)
                || "switch_account".equals(value) || "server".equals(value) || "account_login".equals(value)
                || "permissions".equals(value);
    }

    private void addLightHeader(String title, String backSection) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(12), 0, dp(12));
        TextView back = text("←", "#556B2F", 34, false);
        back.setGravity(Gravity.CENTER);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        back.setOnClickListener(v -> show(backSection));
        header.addView(back);
        TextView titleView = text(title, "#111111", 24, false);
        titleView.setGravity(Gravity.CENTER);
        titleView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        header.addView(titleView);
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        header.addView(spacer);
        content.addView(header);
        addDivider();
    }

    private void addDivider() {
        View divider = new View(this);
        divider.setBackgroundColor(Color.rgb(232, 232, 232));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        divider.setLayoutParams(params);
        content.addView(divider);
    }

    private LinearLayout lightCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(Color.rgb(247, 247, 247));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(14), 0, 0);
        card.setLayoutParams(params);
        return card;
    }

    private void addMenuRow(String icon, String label, String badge, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(13), dp(2), dp(13));
        TextView iconView = text(icon, "#111111", 27, false);
        iconView.setGravity(Gravity.CENTER);
        iconView.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        row.addView(iconView);
        TextView labelView = text(label, "#111111", 20, false);
        labelView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(labelView);
        if (badge != null && !badge.isEmpty()) {
            TextView badgeView = text(badge, "#FFFFFF", 13, true);
            badgeView.setGravity(Gravity.CENTER);
            badgeView.setBackgroundResource(R.drawable.bg_follow_pill);
            badgeView.setPadding(dp(10), dp(3), dp(10), dp(3));
            row.addView(badgeView);
        }
        row.setOnClickListener(listener);
        content.addView(row);
    }

    private void showProfileMenu() {
        View handle = new View(this);
        handle.setBackgroundColor(Color.rgb(220, 220, 220));
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(dp(54), dp(5));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.setMargins(0, dp(14), 0, dp(18));
        handle.setLayoutParams(handleParams);
        content.addView(handle);
        addMenuRow("◷", "Histórico de visualização", "Novo", v -> show("history"));
        addMenuRow("▦", "Ler QR Code", "", v -> show("qr"));
        addMenuRow("$", "Ganhar dinheiro", "", v -> show("earn_money"));
        addMenuRow("⚡", "Central do criador", "", v -> { creatorReturn = "profile_menu"; show("creator"); });
        addMenuRow("🛍", "Shopping", "", v -> show("mv_shop"));
        addMenuRow("🔴", "Acesso Privado", "", v -> show("access_board"));
        addMenuRow("💳", "Crédito shopping", "", v -> show("mv_credit"));
        addMenuRow("☝", "Solicitar novas publicações", "", v -> show("request_publications"));
        addMenuRow("⚙", "Configurações", "", v -> show("settings"));
    }

    private void addVideoListRow(VideoStore.VideoItem video, String detail) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        ImageView image = new ImageView(this);
        image.setBackgroundResource(R.drawable.bg_video_placeholder);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setLayoutParams(new LinearLayout.LayoutParams(dp(72), dp(96)));
        row.addView(image);
        String gridThumb = video.thumbnailUrl != null
                && video.thumbnailUrl.startsWith("https://")
                ? video.thumbnailUrl : "";
        if (gridThumb.isEmpty() && isYoutubeEmbed(video.uri)) {
            String ytId = youtubeEmbedId(video.uri);
            if (!ytId.isEmpty()) {
                gridThumb = "https://i.ytimg.com/vi/" + ytId
                        + "/hqdefault.jpg";
            }
        }
        if (!gridThumb.isEmpty()) {
            final String thumbUrl = gridThumb;
            THUMB_EXECUTOR.execute(() -> {
                if (image.getParent() == null) return;
                Bitmap bitmap = downloadBitmap(thumbUrl);
                if (bitmap != null) {
                    runOnUiThread(() -> {
                        if (image.getParent() != null) {
                            setSharpBitmap(image, bitmap);
                        }
                    });
                }
            });
        } else if (video.uri != null && !video.uri.isEmpty()) {
            loadThumbnail(image, Uri.parse(video.uri));
        }
        if (video.filePending) {
            TextView pending = text("🎬 " + displayTitle(video)
                    + "\nPublicado — arquivo ainda no aparelho do dono",
                    "#FFFFFF", 13, true);
            pending.setShadowLayer(7, 0, 1, Color.BLACK);
            pending.setPadding(dp(8), dp(6), dp(8), dp(6));
            row.addView(pending);
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(14), 0, 0, 0);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        texts.addView(text(displayTitle(video), "#111111", 18, true));
        texts.addView(text(video.ownerName + (detail == null || detail.isEmpty() ? "" : "  ·  " + detail), "#777777", 15, false));
        row.addView(texts);
        row.setOnClickListener(v -> {
            VideoStore.addView(this, video);
            if (video.uri != null && !video.uri.isEmpty()) {
                Intent intent = new Intent(this, PlayerActivity.class);
                intent.putExtra("uri", video.uri);
                intent.putExtra("title", displayTitle(video));
                intent.putExtra("caption", video.caption);
                startActivity(intent);
            } else {
                Toast.makeText(this, "Vídeo de exemplo neste teste local.", Toast.LENGTH_SHORT).show();
            }
        });
        content.addView(row);
        addDivider();
    }

    private void showWatchHistory() {
        addLightHeader("Histórico de visualização", "profile_menu");
        List<VideoStore.VideoItem> history = VideoStore.history(this);
        if (history.isEmpty()) {
            LinearLayout card = lightCard();
            card.addView(text("Nenhum vídeo assistido ainda.", "#111111", 18, true));
            card.addView(text("Os vídeos que você abrir no feed aparecem aqui neste aparelho.", "#666666", 16, false));
            content.addView(card);
            return;
        }
        for (VideoStore.VideoItem video : history) addVideoListRow(video, "assistido");
        Button clear = button("Apagar histórico", false);
        clear.setOnClickListener(v -> {
            VideoStore.clearHistory(this);
            Toast.makeText(this, "Histórico apagado neste aparelho.", Toast.LENGTH_SHORT).show();
            show("history");
        });
        content.addView(clear);
    }

    private void showOfflineMode() {
        SharedPreferences prefs = VideoStore.prefs(this);
        addLightHeader("Modo Offline", "profile_menu");
        addToggleRow("☁", "Modo Offline", prefs.getBoolean("offline_mode", false), (buttonView, isChecked) -> {
            prefs.edit().putBoolean("offline_mode", isChecked).apply();
            Toast.makeText(this, isChecked ? "Modo Offline ligado neste aparelho." : "Modo Offline desligado.", Toast.LENGTH_SHORT).show();
        });
        LinearLayout card = lightCard();
        card.addView(text("Vídeos guardados neste aparelho", "#111111", 18, true));
        card.addView(text("Seus vídeos e materiais salvos continuam acessíveis no teste local. Download de vídeo de outra pessoa só acontece quando o dono permite.", "#666666", 16, false));
        content.addView(card);
        List<VideoStore.VideoItem> offline = new ArrayList<>();
        for (VideoStore.VideoItem video : buildFeedItems()) {
            if (video.own || VideoStore.isSaved(this, video.id)) offline.add(video);
        }
        if (offline.isEmpty()) addText("Nenhum vídeo guardado ainda. Salve um vídeo ou publique o seu.", "#666666", 16);
        else for (VideoStore.VideoItem video : offline) addVideoListRow(video, video.own ? "seu vídeo" : "salvo");
    }

    private void showQrCode() {
        addLightHeader("Ler código QR", "profile_menu");
        LinearLayout card = lightCard();
        card.addView(text("Scanner preparado", "#111111", 20, true));
        card.addView(text("O leitor de QR será ligado com a câmera e o servidor para abrir perfis e convites do Via Láxia. Neste teste, nenhuma leitura falsa é feita.", "#666666", 16, false));
        content.addView(card);
        Button scan = button("Ler código QR agora", true);
        scan.setOnClickListener(v -> {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_QR_CAMERA);
            } else {
                Toast.makeText(this, "Câmera liberada. O leitor de QR liga junto com o servidor.", Toast.LENGTH_LONG).show();
            }
        });
        content.addView(scan);
        addPermissionCard("📷 Câmera", "Necessária para ler código QR, gravar vídeos e fazer live. Só é pedida quando você usa essas funções.", Manifest.permission.CAMERA);
    }

    private void showBoost() {
        addLightHeader("Impulsionar", "profile_menu");
        LinearLayout card = lightCard();
        card.addView(text("Impulsionamento preparado", "#111111", 20, true));
        card.addView(text("Quando o servidor estiver ligado, você poderá escolher um vídeo seu, público e dentro das regras para alcançar mais pessoas. Neste teste não há cobrança nem promessa de visualizações.", "#666666", 16, false));
        content.addView(card);
        List<VideoStore.VideoItem> mine = VideoStore.loadForAccount(this, AccountSync.currentUid(), false);
        if (mine.isEmpty()) addText("Publique um vídeo primeiro para ele aparecer aqui.", "#666666", 16);
        else for (VideoStore.VideoItem video : mine) {
            if (!VideoStore.isPrivate(this, video.id)) addVideoListRow(video, "pode impulsionar depois");
        }
    }

    private void showRequestPublications() {
        SharedPreferences prefs = VideoStore.prefs(this);
        addLightHeader("Solicitar novas publicações", "profile_menu");
        LinearLayout card = lightCard();
        card.addView(text("Peça um tema ou formato", "#111111", 20, true));
        card.addView(text("Sua solicitação fica salva neste aparelho neste teste. Com o servidor, ela poderá ser enviada para a equipe do Via Láxia.", "#666666", 16, false));
        content.addView(card);
        EditText request = input("Ex.: quero publicar vídeos de forró no teclado", prefs.getString("publication_request", ""));
        request.setSingleLine(false);
        request.setMinLines(4);
        content.addView(request);
        Button save = button("Salvar solicitação", true);
        save.setOnClickListener(v -> {
            prefs.edit().putString("publication_request", clean(request, "")).apply();
            Toast.makeText(this, "Solicitação salva neste aparelho.", Toast.LENGTH_SHORT).show();
        });
        content.addView(save);
    }

    private void showFavoriteMaterials() {
        addLightHeader("Materiais favoritos", "profile_menu");
        List<VideoStore.VideoItem> favorites = new ArrayList<>();
        for (VideoStore.VideoItem video : buildFeedItems()) {
            if (VideoStore.isSaved(this, video.id) || VideoStore.isLiked(this, video.id)) favorites.add(video);
        }
        if (favorites.isEmpty()) {
            LinearLayout card = lightCard();
            card.addView(text("Nenhum material favorito ainda.", "#111111", 18, true));
            card.addView(text("Curta ou salve um vídeo no feed para ele aparecer aqui.", "#666666", 16, false));
            content.addView(card);
            return;
        }
        for (VideoStore.VideoItem video : favorites) {
            String detail = VideoStore.isSaved(this, video.id) ? "salvo" : "curtido";
            addVideoListRow(video, detail);
        }
    }

    private void addSettingsRow(String icon, String label, String right, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(15), dp(2), dp(15));
        TextView iconView = text(icon, "#111111", 26, false);
        iconView.setGravity(Gravity.CENTER);
        iconView.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        row.addView(iconView);
        TextView labelView = text(label, "#111111", 20, false);
        labelView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(labelView);
        if (right != null && !right.isEmpty()) {
            TextView rightView = text(right, "#AAAAAA", 16, false);
            rightView.setPadding(dp(8), 0, dp(8), 0);
            row.addView(rightView);
        }
        TextView chevron = text("›", "#111111", 30, false);
        chevron.setGravity(Gravity.CENTER);
        chevron.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(52)));
        row.addView(chevron);
        if (listener != null) row.setOnClickListener(listener);
        content.addView(row);
    }

    private void addToggleRow(String icon, String label, boolean checked,
                              android.widget.CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(15), dp(2), dp(15));
        TextView iconView = text(icon, "#111111", 26, false);
        iconView.setGravity(Gravity.CENTER);
        iconView.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        row.addView(iconView);
        TextView labelView = text(label, "#111111", 20, false);
        labelView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(labelView);
        Switch toggle = new Switch(this);
        toggle.setChecked(checked);
        toggle.setOnCheckedChangeListener(listener);
        row.addView(toggle);
        content.addView(row);
    }

    private boolean accountProtected(SharedPreferences prefs) {
        return !prefs.getString("profile_phone", "").trim().isEmpty()
                && !prefs.getString("profile_email", "").trim().isEmpty();
    }

    // Apagar a conta: confirmação clara em duas etapas, digitando APAGAR.
    private void confirmDeleteAccount() {
        if (!AccountSync.isSignedIn()) {
            Toast.makeText(this, "Entre na conta que você quer apagar primeiro.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Apagar todos os dados da conta?")
                .setMessage("Isso apaga o perfil, o @, os vídeos publicados, "
                        + "seguidores/seguindo, bloqueios, salvos e os dados "
                        + "desta conta neste aparelho, sem deixar nada dela aqui. "
                        + "Não tem volta.\n\nMensagens já enviadas para outra pessoa "
                        + "e curtidas de outras pessoas podem continuar no servidor "
                        + "porque as regras só deixam cada um apagar o que é seu.")
                .setPositiveButton("Continuar", (dialog, which) -> {
                    EditText confirm = new EditText(this);
                    confirm.setHint("Digite APAGAR para confirmar");
                    new AlertDialog.Builder(this)
                            .setTitle("Tem certeza?")
                            .setMessage("Digite APAGAR para apagar a conta "
                                    + AccountSync.currentEmail() + " para sempre.")
                            .setView(confirm)
                            .setPositiveButton("Apagar tudo", (d, w) -> {
                                if (!"APAGAR".equals(
                                        confirm.getText().toString().trim())) {
                                    Toast.makeText(this,
                                            "Não apagado. Digite APAGAR para confirmar.",
                                            Toast.LENGTH_LONG).show();
                                    return;
                                }
                                deleteAccountNow();
                            })
                            .setNegativeButton("Cancelar", null)
                            .show();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void deleteAccountNow() {
        String uid = AccountSync.currentUid();
        Toast.makeText(this, "Apagando os dados da conta...", Toast.LENGTH_LONG).show();
        AccountSync.deleteAllAccountData(this, new AccountSync.Callback() {
            @Override public void onSuccess(String message) {
                clearLocalAccountData(uid);
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                show("account_login");
            }
            @Override public void onError(String message) {
                clearLocalAccountData(uid);
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                show("account_login");
            }
        });
    }

    private void clearLocalAccountData(String uid) {
        // Vídeos locais desta conta somem do aparelho; outras contas ficam.
        List<VideoStore.VideoItem> all = VideoStore.load(this, true);
        List<VideoStore.VideoItem> kept = new ArrayList<>();
        for (VideoStore.VideoItem video : all) {
            boolean mine = uid.equals(video.accountUid)
                    || (video.own && uid.equals(video.ownerId));
            if (!mine) kept.add(video);
            else if (video.uri != null && video.uri.startsWith("file:")) {
                try {
                    new java.io.File(Uri.parse(video.uri).getPath()).delete();
                } catch (Exception ignored) {}
            }
        }
        VideoStore.saveAllPublic(this, kept);
        SharedPreferences prefs = VideoStore.prefs(this);
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : new ArrayList<>(prefs.getAll().keySet())) {
            if (key.contains(uid) || key.startsWith("profile_")
                    || key.equals("notifications") || key.equals("unread_badge")
                    || key.equals("notif_unread_count")
                    || key.equals("terms_accepted_at")
                    || key.equals("pending_email_link_email")) {
                editor.remove(key);
            }
        }
        editor.apply();
        msgUnreadCount = 0;
        notifUnreadCount = 0;
        updateNav();
    }

    private void showSettings() {
        // Configurações só com duas funções, como pedido: o e-mail
        // registrado (um só, o que a pessoa entrou) e apagar a conta.
        // Permissões continuam pedidas na hora de usar câmera/microfone/
        // galeria, e a moderação continua valendo no aplicativo inteiro.
        addLightHeader("Configurações", "profile");
        String email = AccountSync.currentEmail();
        if (email.isEmpty()) {
            email = VideoStore.prefs(this).getString("profile_email", "");
        }
        LinearLayout emailCard = lightCard();
        emailCard.addView(text("📧 E-mail registrado", "#111111", 20, true));
        emailCard.addView(text(email.isEmpty()
                ? "Nenhum e-mail registrado ainda."
                : email + "\nÉ um e-mail por conta: este é o e-mail que você entrou. "
                        + "Todos os dados registrados no aplicativo são salvos "
                        + "automaticamente no Firebase em até 30 segundos.",
                "#333333", 16, false));
        content.addView(emailCard);
        addDivider();
        addSettingsRow("🌐", "Idioma",
                currentLanguageName(), v -> show("language"));
        addDivider();
        addSettingsRow("⚠️", "Apagar conta",
                "Apagar todos os dados", v -> confirmDeleteAccount());
    }

    private String currentLanguageName() {
        String tag = VideoStore.prefs(this).getString("app_language", "");
        if (tag == null || tag.isEmpty()) return "Português (Brasil)";
        Locale locale = Locale.forLanguageTag(tag);
        String name = locale.getDisplayName(locale);
        return name == null || name.isEmpty() ? tag : name;
    }

    // Idioma (0.47.7): lista completa de idiomas que o Android conhece —
    // incluindo os da África e do resto do mundo. Quem baixar o aplicativo
    // procura o idioma dele, toca, e o aplicativo troca na hora e salva.
    private void showLanguageSettings() {
        addLightHeader("🌐 Idioma", "settings");
        LinearLayout card = lightCard();
        card.addView(text("Escolha o idioma do aplicativo", "#111111", 20, true));
        card.addView(text("O idioma muda na hora e fica salvo neste aparelho. Os textos do sistema (datas, números e voz) passam a usar o idioma escolhido.",
                "#666666", 16, false));
        content.addView(card);
        final EditText search = input("Procurar idioma…", "");
        content.addView(search);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        content.addView(list);
        fillLanguageList(list, "");
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                fillLanguageList(list, String.valueOf(s));
            }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private void fillLanguageList(LinearLayout list, String filter) {
        list.removeAllViews();
        String q = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        String current = VideoStore.prefs(this).getString("app_language", "");
        for (Locale locale : languageLocales()) {
            final String tag = locale.toLanguageTag();
            final String nativeName = locale.getDisplayName(locale);
            String englishName = locale.getDisplayName(Locale.ENGLISH);
            String hay = (nativeName + " " + englishName + " " + tag).toLowerCase(Locale.ROOT);
            if (!q.isEmpty() && !hay.contains(q)) continue;
            String label = nativeName + (englishName.equalsIgnoreCase(nativeName) ? "" : "  ·  " + englishName);
            if (tag.equals(current)) label = "✓ " + label;
            TextView row = text(label, "#111111", 17, tag.equals(current));
            row.setPadding(dp(4), dp(14), dp(4), dp(14));
            row.setOnClickListener(v -> {
                applyAppLanguage(tag);
                Toast.makeText(MainActivity.this, "Idioma alterado para " + nativeName + ".", Toast.LENGTH_SHORT).show();
            });
            list.addView(row);
        }
        if (list.getChildCount() == 0) {
            list.addView(text("Nenhum idioma encontrado.", "#666666", 16, false));
        }
    }

    private java.util.List<Locale> languageLocales() {
        java.util.Map<String, Locale> byTag = new java.util.TreeMap<>();
        for (Locale locale : Locale.getAvailableLocales()) {
            if (locale.getLanguage() == null || locale.getLanguage().isEmpty()) continue;
            String tag = locale.toLanguageTag();
            if (!byTag.containsKey(tag)) byTag.put(tag, locale);
        }
        java.util.List<Locale> out = new java.util.ArrayList<>(byTag.values());
        out.sort((a, b) -> {
            String ta = a.toLanguageTag(), tb = b.toLanguageTag();
            if ("pt-BR".equals(ta)) return -1;
            if ("pt-BR".equals(tb)) return 1;
            return a.getDisplayName(a).compareToIgnoreCase(b.getDisplayName(b));
        });
        return out;
    }

    private void showPhoneLink() {
        SharedPreferences prefs = VideoStore.prefs(this);
        addLightHeader("Número de telefone", "settings");
        LinearLayout card = lightCard();
        card.addView(text("Ligar telefone à conta", "#111111", 20, true));
        card.addView(text("Guarde seu número neste aparelho para preparar a proteção da conta. A confirmação por SMS entra quando o servidor estiver ligado; nenhum código é pedido aqui.", "#666666", 16, false));
        content.addView(card);
        EditText phone = input("Número de telefone com DDD", prefs.getString("profile_phone", ""));
        phone.setInputType(InputType.TYPE_CLASS_PHONE);
        content.addView(phone);
        Button save = button("Salvar número", true);
        save.setOnClickListener(v -> {
            prefs.edit().putString("profile_phone", clean(phone, "")).apply();
            Toast.makeText(this, "Número salvo neste aparelho.", Toast.LENGTH_SHORT).show();
            show("settings");
        });
        content.addView(save);
    }

    private void showAccountManagement() {
        SharedPreferences prefs = VideoStore.prefs(this);
        addLightHeader("Gestão de Conta", "settings");
        LinearLayout status = lightCard();
        status.addView(text(accountProtected(prefs) ? "Conta protegida" : "Conta desprotegida", "#111111", 20, true));
        status.addView(text(AccountSync.isSignedIn()
                ? "Conectado como " + AccountSync.currentEmail() + ". Ao salvar, o perfil sincroniza na conta (o @ é reservado no servidor)."
                : "Você ainda não entrou na conta. Sem login, os dados ficam só neste aparelho.", "#666666", 16, false));
        content.addView(status);
        EditText name = input("Nome da conta", prefs.getString("profile_name", "Meu perfil"));
        EditText username = input("Nome de usuário, ex.: @meunome", prefs.getString("profile_username", ""));
        EditText email = input("E-mail ou Hotmail", prefs.getString("profile_email", ""));
        email.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText instagram = input("Nome do Instagram, se precisar", prefs.getString("profile_instagram", ""));
        EditText bio = input("Minha bio", prefs.getString("profile_bio", ""));
        bio.setSingleLine(false);
        bio.setMinLines(3);
        EditText phone = input("Telefone com DDD (privado)", prefs.getString("profile_phone", ""));
        phone.setInputType(InputType.TYPE_CLASS_PHONE);
        content.addView(name);
        content.addView(username);
        content.addView(email);
        content.addView(phone);
        content.addView(instagram);
        content.addView(bio);
        Button save = button("Salvar conta", true);
        save.setOnClickListener(v -> {
            String usernameError = ProfileStore.usernameError(clean(username, ""), takenUsernames());
            if (usernameError != null) {
                Toast.makeText(this, usernameError, Toast.LENGTH_LONG).show();
                return;
            }
            String user = ProfileStore.displayUsername(clean(username, ""));
            prefs.edit()
                    .putString("profile_name", clean(name, "Meu perfil"))
                    .putString("profile_username", user)
                    .putString("profile_email", clean(email, ""))
                    .putString("profile_phone", clean(phone, ""))
                    .putString("profile_instagram", clean(instagram, ""))
                    .putString("profile_bio", clean(bio, ""))
                    .apply();
            if (AccountSync.isSignedIn()) {
                Toast.makeText(this, "Conta salva. Sincronizando...", Toast.LENGTH_SHORT).show();
                AccountSync.syncProfile(this, toastCallback());
            } else {
                Toast.makeText(this, "Conta salva neste aparelho. Entre para sincronizar.", Toast.LENGTH_LONG).show();
            }
            show("settings");
        });
        content.addView(save);
        Button login = button(AccountSync.isSignedIn() ? "Conta / sair" : "Entrar / Criar conta", false);
        login.setOnClickListener(v -> show("account_login"));
        content.addView(login);
        Button server = button(FirebaseBackend.isConfigured(this) ? "Servidor / Firebase — conectado" : "Servidor / Firebase", false);
        server.setOnClickListener(v -> show("server"));
        content.addView(server);
    }

    private void showPrivacySettings() {
        SharedPreferences prefs = VideoStore.prefs(this);
        addLightHeader("Configurações de privacidade", "settings");
        addToggleRow("👁", "Conta privada", prefs.getBoolean("private_account", false),
                (buttonView, isChecked) -> prefs.edit().putBoolean("private_account", isChecked).apply());
        addToggleRow("💬", "Permitir comentários", prefs.getBoolean("allow_comments", true),
                (buttonView, isChecked) -> prefs.edit().putBoolean("allow_comments", isChecked).apply());
        addToggleRow("⬇", "Permitir baixar meus vídeos", prefs.getBoolean("allow_downloads", true),
                (buttonView, isChecked) -> prefs.edit().putBoolean("allow_downloads", isChecked).apply());
        addDivider();
        TextView blockedTitle = text("Pessoas bloqueadas", "#111111", 22, true);
        blockedTitle.setPadding(0, dp(20), 0, dp(4));
        content.addView(blockedTitle);
        List<String> blocked = VideoStore.blockedOwners(this);
        if (blocked.isEmpty()) {
            addText("Você não bloqueou ninguém. No perfil de uma pessoa, toque nos três pontinhos para bloquear ou denunciar.", "#666666", 16);
        } else {
            for (String owner : blocked) {
                LinearLayout row = lightCard();
                row.addView(text("🚫 " + owner, "#111111", 18, true));
                Button unblock = button("Desbloquear", false);
                unblock.setOnClickListener(v -> {
                    VideoStore.setBlocked(this, owner, false);
                    Toast.makeText(this, owner + " desbloqueado.", Toast.LENGTH_SHORT).show();
                    show("privacy_settings");
                });
                row.addView(unblock);
                content.addView(row);
            }
        }
        addText(ModerationStore.POLICY_TEXT, "#333333", 16);
        addText("Suas advertências de moderação neste aparelho: " + ModerationStore.warnings(this)
                + " de " + ModerationStore.MAX_WARNINGS_BEFORE_BAN + ".", "#666666", 15);
        addText("Denúncias feitas neste aparelho: " + VideoStore.reportCount(this)
                + ". Com o servidor ligado, elas vão para a moderação do Via Láxia.", "#666666", 15);
        if (ModerationStore.commitmentRequired(this)) {
            Button sign = button("Assinar Termo de Compromisso e Danos Morais", true);
            sign.setOnClickListener(v -> showCommitmentDialog());
            content.addView(sign);
        }
        if (ModerationStore.isSuspended(this)) {
            addText(ModerationStore.suspensionMessage(this), "#B3261E", 16);
        } else {
            addText("Sua conta não está suspensa. O Via Láxia é saudável para todas as "
                    + "idades: sem camisa mostrando o tórax, dança sexual, nudez ou conteúdo "
                    + "adulto é removido e bloqueado imediatamente pela moderação, sem "
                    + "explicação, e a conta fica suspensa por "
                    + ModerationStore.SUSPENSION_DAYS + " dias, com termo de compromisso "
                    + "para assinar no aplicativo. Não assinar bane permanentemente na regra "
                    + "do aplicativo.", "#666666", 15);
        }
        addDivider();
        TextView permissionsTitle = text("Permissões do aparelho", "#111111", 22, true);
        permissionsTitle.setPadding(0, dp(20), 0, dp(4));
        content.addView(permissionsTitle);
        addText("Câmera, microfone, agenda, galeria e notificações só são pedidos quando você usa a função. Se negar, o Via Láxia continua funcionando nas outras partes.", "#666666", 16);
        addAllPermissionCards();
        Button system = button("Abrir permissões no celular", false);
        system.setOnClickListener(v -> openSystemPermissions());
        content.addView(system);
        Button server = button(FirebaseBackend.isConfigured(this) ? "Servidor / Firebase — conectado" : "Servidor / Firebase", false);
        server.setOnClickListener(v -> show("server"));
        content.addView(server);
    }

    private void showNotificationSettings(boolean push) {
        SharedPreferences prefs = VideoStore.prefs(this);
        addLightHeader(push ? "Notificações push" : "Outras notificações", "settings");
        if (push) {
            addNotificationPermissionCard();
        }
        String prefix = push ? "push_" : "other_";
        addToggleRow("💬", "Mensagens", prefs.getBoolean(prefix + "messages", true),
                (buttonView, isChecked) -> prefs.edit().putBoolean(prefix + "messages", isChecked).apply());
        addToggleRow("👥", "Novos seguidores", prefs.getBoolean(prefix + "followers", true),
                (buttonView, isChecked) -> prefs.edit().putBoolean(prefix + "followers", isChecked).apply());
        addToggleRow("♥", "Curtidas", prefs.getBoolean(prefix + "likes", true),
                (buttonView, isChecked) -> prefs.edit().putBoolean(prefix + "likes", isChecked).apply());
        addToggleRow("💬", "Comentários", prefs.getBoolean(prefix + "comments", true),
                (buttonView, isChecked) -> prefs.edit().putBoolean(prefix + "comments", isChecked).apply());
        addToggleRow("🔴", "Lives", prefs.getBoolean(prefix + "lives", true),
                (buttonView, isChecked) -> prefs.edit().putBoolean(prefix + "lives", isChecked).apply());
        LinearLayout card = lightCard();
        card.addView(text("Avisos reais de outras pessoas chegam quando o servidor/Firebase estiver ligado. Suas escolhas já ficam salvas neste aparelho.", "#666666", 16, false));
        content.addView(card);
    }

    private void showWallet() {
        addLightHeader("Carteira", "settings");
        LinearLayout card = lightCard();
        final TextView balanceView = text("💎 Diamantes: carregando…",
                "#111111", 20, true);
        card.addView(balanceView);
        card.addView(text("Seus diamantes ficam guardados na sua conta. "
                + "Comprar, presentear e ver o histórico é na tela de diamantes.",
                "#666666", 16, false));
        content.addView(card);
        if (AccountSync.isSignedIn()) {
            DiamondStore.getWallet(new DiamondStore.WalletCallback() {
                @Override public void onResult(long balance, long received) {
                    balanceView.setText("💎 Diamantes: " + formatCount((int) balance)
                            + "  ·  Recebidos: " + formatCount((int) received));
                }

                @Override public void onError(String message) {
                    balanceView.setText("💎 Diamantes: não consegui ver o saldo agora.");
                }
            });
        } else {
            balanceView.setText("💎 Diamantes: entre na sua conta para ver o saldo.");
        }
        Button diamonds = button("💎 Comprar diamantes", true);
        diamonds.setOnClickListener(v -> show("gifts"));
        content.addView(diamonds);
        Button credit = button("Ver Via Láxia Crédito", false);
        credit.setOnClickListener(v -> show("mv_credit"));
        content.addView(credit);
    }

    private void showParentalControl() {
        SharedPreferences prefs = VideoStore.prefs(this);
        addLightHeader("Modo Controle Parental", "settings");
        addToggleRow("🏠", "Controle parental", prefs.getBoolean("parental_control", false),
                (buttonView, isChecked) -> prefs.edit().putBoolean("parental_control", isChecked).apply());
        addToggleRow("🔞", "Bloquear conteúdo adulto", prefs.getBoolean("block_adult", true),
                (buttonView, isChecked) -> prefs.edit().putBoolean("block_adult", isChecked).apply());
        addToggleRow("💬", "Limitar mensagens de desconhecidos", prefs.getBoolean("limit_stranger_messages", true),
                (buttonView, isChecked) -> prefs.edit().putBoolean("limit_stranger_messages", isChecked).apply());
        LinearLayout card = lightCard();
        card.addView(text("Proteção preparada para a família. Com o servidor, responsáveis poderão revisar limites, denúncias e bloqueios. Nenhuma senha é pedida neste teste.", "#666666", 16, false));
        content.addView(card);
    }


    // Acesso de Marco Lopes: área de trabalho só do desenvolvedor.
    // O antigo Player/MV Música foi removido por completo daqui.
    private void showLocalPlayer() {
        stopLocalPlayer();
        TextView title = text("Acesso de Marco Lopes", "#FFFFFF", 30, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(12), 0, dp(4));
        content.addView(title);
        TextView sub = text("Área de trabalho do desenvolvedor", "#B9F6CA", 18, false);
        sub.setGravity(Gravity.CENTER);
        content.addView(sub);
        TextView status = text("Conferindo acesso…", "#E8E8E8", 17, false);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(16), dp(24), dp(16), dp(12));
        content.addView(status);
        String uid = AccountSync.currentUid();
        developerIsMarco = false;
        if (uid == null || uid.isEmpty()) {
            status.setText("🔒 Acesso restrito. Entre com a conta do Marco Lopes.");
            return;
        }
        // Conferência no servidor, assíncrona (sem ANR): só o usuário
        // nº 1 com identificação Marco01, ou admin do apoio, entra.
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (!"player".equals(section)) return;
                    Long number = doc == null ? null : doc.getLong("memberNumber");
                    String identification = doc == null ? null
                            : doc.getString("identification");
                    boolean marco = number != null && number == 1L
                            && identification != null
                            && identification.equalsIgnoreCase("Marco01");
                    if (marco) {
                        developerIsMarco = true;
                        showDeveloperPassword(status);
                    } else {
                        com.google.firebase.firestore.FirebaseFirestore
                                .getInstance().collection("supportAdmins")
                                .document(uid).get()
                                .addOnSuccessListener(admin -> {
                                    if (!"player".equals(section)) return;
                                    if (admin != null && admin.exists()) {
                                        showDeveloperPassword(status);
                                    } else {
                                        status.setText("🔒 Acesso restrito ao desenvolvedor Marco Lopes.");
                                    }
                                })
                                .addOnFailureListener(e -> {
                                    if ("player".equals(section)) {
                                        status.setText("🔒 Acesso restrito ao desenvolvedor Marco Lopes.");
                                    }
                                });
                    }
                })
                .addOnFailureListener(e -> {
                    if ("player".equals(section)) {
                        status.setText("Não foi possível conferir o acesso agora. Tente de novo.");
                    }
                });
    }


    // Segunda trava da área: depois de conferir a conta
    // (Marco nº 1 ou admin do apoio), pede a senha de acesso
    // a cada abertura. A senha nunca aparece escrita na tela;
    // aqui fica só o resumo dela para conferência.
    private static final String DEVELOPER_PASSWORD_SHA256 =
            "948f5ae7a41fb7da7fbbad43e98817dad8ffd41d238144de12624e70f44add98";

    private boolean developerPasswordMatches(String typed) {
        try {
            byte[] digest = java.security.MessageDigest
                    .getInstance("SHA-256").digest(typed.getBytes(
                            java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format(Locale.US, "%02x", b));
            }
            return java.security.MessageDigest.isEqual(
                    hex.toString().getBytes(
                            java.nio.charset.StandardCharsets.UTF_8),
                    DEVELOPER_PASSWORD_SHA256.getBytes(
                            java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }

    private void showDeveloperPassword(TextView status) {
        if (!"player".equals(section)) return;
        status.setText("Conta conferida. Digite a senha de acesso.");
        LinearLayout passwordCard = card();
        passwordCard.addView(text("🔐 Senha de acesso",
                "#FFFFFF", 22, true));
        passwordCard.addView(text("Digite a senha de 4 caracteres "
                + "da área do desenvolvedor.", "#E8E8E8", 16, false));
        EditText password = input("Senha de acesso", "");
        password.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(4)});
        password.setImeOptions(EditorInfo.IME_ACTION_DONE);
        passwordCard.addView(password);
        TextView feedback = text("", "#FFCDD2", 16, false);
        feedback.setPadding(0, dp(10), 0, 0);
        passwordCard.addView(feedback);
        Button enter = button("Entrar", true);
        passwordCard.addView(enter);
        content.addView(passwordCard);

        final int[] attempts = {0};
        Runnable tryEnter = () -> {
            if (!"player".equals(section)) return;
            String typed = password.getText().toString();
            password.setText("");
            if (developerPasswordMatches(typed)) {
                if (passwordCard.getParent() instanceof ViewGroup) {
                    ((ViewGroup) passwordCard.getParent())
                            .removeView(passwordCard);
                }
                showDeveloperWorkspace(status);
                return;
            }
            attempts[0]++;
            if (attempts[0] >= 5) {
                password.setEnabled(false);
                enter.setEnabled(false);
                feedback.setText("Senha incorreta várias vezes. "
                        + "Saia desta tela e abra de novo para tentar.");
                status.setText("🔒 Acesso não liberado.");
            } else {
                feedback.setText("Senha incorreta. Tente de novo.");
                password.requestFocus();
            }
        };
        enter.setOnClickListener(v -> tryEnter.run());
        password.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                tryEnter.run();
                return true;
            }
            return false;
        });
        password.requestFocus();
    }

    // Comandos do desenvolvedor (Marco): velocidade fica no
    // aparelho; nitidez é global — o Marco ajusta aqui, manda
    // ao Firebase na mesma hora e todos os aplicativos
    // detectam e aplicam automaticamente.
    private int developerSpeedPercent() {
        int value = VideoStore.prefs(this).getInt(
                "developer_video_speed_percent", 100);
        return Math.max(50, Math.min(200, value));
    }

    private int developerSharpnessPercent() {
        return GlobalSharpness.current(this);
    }

    private void applyDeveloperPlaybackSpeed() {
        float speed = developerSpeedPercent() / 100f;
        try {
            if (currentExoPlayer != null) {
                currentExoPlayer.setPlaybackSpeed(speed);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (preloadExoPlayer != null) {
                preloadExoPlayer.setPlaybackSpeed(speed);
            }
        } catch (Throwable ignored) {
        }
        try {
            multiEngineRouter.setSpeed(speed);
        } catch (Throwable ignored) {
        }
        // VideoView de reserva pega a velocidade ao preparar o
        // próximo vídeo; ExoPlayer e socorristas mudam na hora.
    }

    private void applyDeveloperSharpness() {
        int sharpness = developerSharpnessPercent();
        lastAppliedSharpness = sharpness;
        // Nitidez segura: contraste/cor por matriz, sem filtro
        // pesado por quadro e sem mexer no arquivo. A resolução
        // preferida dos próximos players também sobe/desce em
        // buildDirectExoPlayer(), lendo o mesmo valor guardado.
        GlobalSharpness.apply(sharpness,
                feedContainer, contentScroll);
    }

    // Ouvinte da nitidez global: um documento só no Firebase
    // (config/appSharpness). Mudou lá, muda aqui na hora —
    // inclusive com o aplicativo aberto em outra tela, porque
    // o valor já fica guardado e a camada já é reaplicada.
    private void startGlobalSharpnessListener() {
        if (globalSharpnessListener != null) return;
        globalSharpnessListener = GlobalSharpness.listen(this,
                (percent, exists, pendingWrites) -> {
                    globalSharpnessLoaded = true;
                    globalSharpnessExists = exists;
                    if (!exists) {
                        // Primeira vez: se o Marco já está na
                        // tela privada, vincula o ajuste atual
                        // dele ao Firebase para todos lerem.
                        maybePublishInitialSharpness();
                        return;
                    }
                    if (percent == lastAppliedSharpness) return;
                    applyDeveloperSharpness();
                    if (developerSharpnessRefresh != null) {
                        developerSharpnessRefresh.run();
                    }
                    if (developerSharpnessStatus != null
                            && !pendingWrites) {
                        developerSharpnessStatus.setText(
                                "Nitidez recebida do Firebase e "
                                        + "aplicada automaticamente.");
                    }
                });
    }

    private void maybePublishInitialSharpness() {
        if (!developerIsMarco || !globalSharpnessLoaded
                || globalSharpnessExists
                || globalSharpnessPublishTried) {
            return;
        }
        globalSharpnessPublishTried = true;
        publishDeveloperSharpness(developerSharpnessPercent(),
                developerSharpnessPercent());
    }

    // Ajuste na tela privada: aplica aqui na hora e manda a
    // informação ao Firebase na mesma hora. Só o Marco nº 1
    // grava (regras do Firestore conferem); se a gravação for
    // recusada, volta ao valor anterior para este aparelho
    // não ficar diferente dos outros.
    private void setDeveloperSharpness(int next) {
        int value = GlobalSharpness.normalize(next);
        if (!developerIsMarco) {
            String notice = "Só o Marco nº 1 pode mudar a "
                    + "nitidez de todos os aplicativos.";
            if (developerSharpnessStatus != null) {
                developerSharpnessStatus.setText(notice);
            }
            Toast.makeText(this, notice,
                    Toast.LENGTH_LONG).show();
            return;
        }
        int previous = developerSharpnessPercent();
        GlobalSharpness.saveLocal(this, value);
        applyDeveloperSharpness();
        if (developerSharpnessRefresh != null) {
            developerSharpnessRefresh.run();
        }
        publishDeveloperSharpness(value, previous);
    }

    private void publishDeveloperSharpness(int value,
            int previous) {
        final int generation = ++sharpnessWriteGeneration;
        if (developerSharpnessStatus != null) {
            developerSharpnessStatus.setText(
                    "Enviando a nitidez ao Firebase…");
        }
        GlobalSharpness.publish(value,
                AccountSync.currentUid(),
                () -> {
                    if (generation != sharpnessWriteGeneration) {
                        return;
                    }
                    globalSharpnessExists = true;
                    if (developerSharpnessStatus != null) {
                        developerSharpnessStatus.setText(
                                "Nitidez enviada ao Firebase: "
                                        + "todos os aplicativos "
                                        + "mudam automaticamente.");
                    }
                },
                error -> {
                    if (generation != sharpnessWriteGeneration
                            || developerSharpnessPercent()
                                    != value) {
                        return;
                    }
                    GlobalSharpness.saveLocal(this, previous);
                    applyDeveloperSharpness();
                    if (developerSharpnessRefresh != null) {
                        developerSharpnessRefresh.run();
                    }
                    String notice = "Não foi para o Firebase. "
                            + "Só o Marco nº 1 pode gravar a "
                            + "nitidez de todos os aplicativos.";
                    if (developerSharpnessStatus != null) {
                        developerSharpnessStatus.setText(notice);
                    }
                    Toast.makeText(this, notice,
                            Toast.LENGTH_LONG).show();
                });
    }

    private Button developerRoundButton(String label, String bg,
            String fg) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(24);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(Color.parseColor(fg));
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(Color.parseColor(bg));
        shape.setStroke(dp(2), Color.parseColor("#BDBDBD"));
        button.setBackground(shape);
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(dp(64), dp(64));
        params.setMargins(dp(6), dp(8), dp(6), dp(8));
        button.setLayoutParams(params);
        return button;
    }

    private Button developerCenterButton(String bg, String fg) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setTextSize(19);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(Color.parseColor(fg));
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setCornerRadius(dp(32));
        shape.setColor(Color.parseColor(bg));
        shape.setStroke(dp(2), Color.parseColor("#BDBDBD"));
        button.setBackground(shape);
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(0, dp(64), 1f);
        params.setMargins(dp(6), dp(8), dp(6), dp(8));
        button.setLayoutParams(params);
        return button;
    }

    private void addDeveloperCommands(LinearLayout parent) {
        SharedPreferences prefs = VideoStore.prefs(this);

        LinearLayout speedCard = card();
        speedCard.addView(text("🟢 Velocidade dos vídeos",
                "#FFFFFF", 22, true));
        speedCard.addView(text("Acelera ou diminui a reprodução "
                + "dos vídeos no aplicativo em geral, de 10 em 10. "
                + "Toque no botão azul do meio para voltar ao normal.",
                "#E8E8E8", 16, false));
        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        speedRow.setGravity(Gravity.CENTER_VERTICAL);
        Button speedMinus = developerRoundButton(
                "−", "#00C853", "#FFFFFF");
        Button speedCenter = developerCenterButton(
                "#1565C0", "#FFFFFF");
        Button speedPlus = developerRoundButton(
                "+", "#00C853", "#FFFFFF");
        Runnable refreshSpeed = () -> speedCenter.setText(
                developerSpeedPercent() + "%"
                        + (developerSpeedPercent() == 100
                                ? " • normal" : ""));
        refreshSpeed.run();
        speedMinus.setOnClickListener(v -> {
            int next = Math.max(50, developerSpeedPercent() - 10);
            prefs.edit().putInt(
                    "developer_video_speed_percent", next).apply();
            applyDeveloperPlaybackSpeed();
            refreshSpeed.run();
        });
        speedPlus.setOnClickListener(v -> {
            int next = Math.min(200, developerSpeedPercent() + 10);
            prefs.edit().putInt(
                    "developer_video_speed_percent", next).apply();
            applyDeveloperPlaybackSpeed();
            refreshSpeed.run();
        });
        speedCenter.setOnClickListener(v -> {
            prefs.edit().putInt(
                    "developer_video_speed_percent", 100).apply();
            applyDeveloperPlaybackSpeed();
            refreshSpeed.run();
            Toast.makeText(this, "Velocidade normal (100%).",
                    Toast.LENGTH_SHORT).show();
        });
        speedRow.addView(speedMinus);
        speedRow.addView(speedCenter);
        speedRow.addView(speedPlus);
        speedCard.addView(speedRow);
        parent.addView(speedCard);

        LinearLayout sharpCard = card();
        sharpCard.addView(text("⚪ Nitidez de todos os aplicativos",
                "#FFFFFF", 22, true));
        sharpCard.addView(text("Mais nitidez ou menos, de 10 em 10. "
                + "Ajustou aqui, manda ao Firebase na mesma hora e "
                + "todos os aplicativos ViaLáxia detectam e aplicam "
                + "automaticamente. Toque no botão branco do meio "
                + "para voltar ao normal em todos.",
                "#E8E8E8", 16, false));
        LinearLayout sharpRow = new LinearLayout(this);
        sharpRow.setOrientation(LinearLayout.HORIZONTAL);
        sharpRow.setGravity(Gravity.CENTER_VERTICAL);
        Button sharpMinus = developerRoundButton(
                "−", "#FFFFFF", "#111111");
        Button sharpCenter = developerCenterButton(
                "#FFFFFF", "#111111");
        Button sharpPlus = developerRoundButton(
                "+", "#FFFFFF", "#111111");
        Runnable refreshSharp = () -> {
            int value = developerSharpnessPercent();
            sharpCenter.setText(value == 0 ? "0 • normal"
                    : (value > 0 ? "+" + value : String.valueOf(value)));
        };
        refreshSharp.run();
        developerSharpnessRefresh = refreshSharp;
        sharpMinus.setOnClickListener(v ->
                setDeveloperSharpness(
                        developerSharpnessPercent() - 10));
        sharpPlus.setOnClickListener(v ->
                setDeveloperSharpness(
                        developerSharpnessPercent() + 10));
        sharpCenter.setOnClickListener(v -> {
            setDeveloperSharpness(0);
            if (developerIsMarco) {
                Toast.makeText(this,
                        "Nitidez normal em todos os aplicativos.",
                        Toast.LENGTH_SHORT).show();
            }
        });
        sharpRow.addView(sharpMinus);
        sharpRow.addView(sharpCenter);
        sharpRow.addView(sharpPlus);
        sharpCard.addView(sharpRow);
        developerSharpnessStatus = text(
                "Firebase avisa todos os aplicativos na hora "
                        + "que a nitidez mudar.",
                "#B9F6CA", 15, false);
        developerSharpnessStatus.setPadding(
                dp(4), dp(2), dp(4), dp(8));
        sharpCard.addView(developerSharpnessStatus);
        parent.addView(sharpCard);
        // Se o documento ainda não existe no Firebase, o
        // ajuste atual do Marco já fica vinculado para todos.
        maybePublishInitialSharpness();

        addDeveloperNotifications(parent);
        addDeveloperSupportInbox(parent);
        addDeveloperPurchases(parent);
        addDeveloperUserSearch(parent);
    }

    // Notificação para os meus usuários: botão verde QUADRADO
    // (velocidade/nitidez são redondos), logo abaixo da nitidez.
    // Abre a lista de todos os usuários vinculados, online ou
    // não, em páginas de 30 e lotes de 10 cartões por quadro,
    // sem ANR. Só dados públicos do perfil. O envio passa pela
    // Cloud Function sendDeveloperNotification, que confere de
    // novo no servidor se é o Marco nº 1 ou admin do apoio e
    // reaproveita notifications/{uid}/items + FCM existentes.
    private void addDeveloperNotifications(LinearLayout parent) {
        LinearLayout notifCard = card();
        Button open = new Button(this);
        open.setText("🔔 Notificação para os meus usuários");
        open.setAllCaps(false);
        open.setTextSize(20);
        open.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        open.setTextColor(Color.WHITE);
        GradientDrawable square = new GradientDrawable();
        square.setShape(GradientDrawable.RECTANGLE);
        square.setCornerRadius(dp(6));
        square.setColor(Color.parseColor("#00C853"));
        square.setStroke(dp(2), Color.parseColor("#B9F6CA"));
        open.setBackground(square);
        LinearLayout.LayoutParams openParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(72));
        open.setLayoutParams(openParams);
        notifCard.addView(open);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setVisibility(View.GONE);
        notifCard.addView(panel);

        EditText message = input(
                "Mensagem da notificação para os usuários", "");
        message.setSingleLine(false);
        message.setMinLines(2);
        message.setGravity(Gravity.TOP);
        panel.addView(message);

        TextView status = text("", "#E8E8E8", 16, false);
        status.setPadding(0, dp(12), 0, 0);

        Button sendAll = button("Enviar para todos os usuários", true);
        sendAll.setOnClickListener(v -> confirmDeveloperNotification(
                message, null, "todos os usuários", status));
        panel.addView(sendAll);
        panel.addView(status);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        panel.addView(list);

        Button more = button("Carregar mais usuários", false);
        more.setVisibility(View.GONE);
        panel.addView(more);

        final com.google.firebase.firestore.DocumentSnapshot[] last =
                {null};
        final int[] loaded = {0};
        final boolean[] loading = {false};
        final boolean[] started = {false};
        final Runnable[] loadPage = new Runnable[1];
        loadPage[0] = () -> {
            if (loading[0]) return;
            loading[0] = true;
            more.setEnabled(false);
            if (loaded[0] == 0) {
                status.setText("Carregando usuários…");
            }
            com.google.firebase.firestore.Query query =
                    com.google.firebase.firestore.FirebaseFirestore
                            .getInstance().collection("users")
                            .orderBy("memberNumber")
                            .limit(30);
            if (last[0] != null) query = query.startAfter(last[0]);
            query.get()
                    .addOnSuccessListener(snapshot -> {
                        loading[0] = false;
                        more.setEnabled(true);
                        if (!"player".equals(section)) return;
                        java.util.List<com.google.firebase.firestore
                                .DocumentSnapshot> docs = snapshot == null
                                ? java.util.Collections.emptyList()
                                : snapshot.getDocuments();
                        if (!docs.isEmpty()) {
                            last[0] = docs.get(docs.size() - 1);
                        }
                        loaded[0] += docs.size();
                        status.setText(loaded[0]
                                + " usuário(s) carregado(s), online ou não. "
                                + "Toque em Notificar numa pessoa ou envie "
                                + "para todos.");
                        more.setVisibility(docs.size() >= 30
                                ? View.VISIBLE : View.GONE);
                        if (docs.isEmpty() && loaded[0] == 0) {
                            list.addView(text(
                                    "Nenhum usuário vinculado ainda.",
                                    "#E8E8E8", 16, false));
                            return;
                        }
                        renderDeveloperUserBatch(
                                list, docs, 0, message, status);
                    })
                    .addOnFailureListener(e -> {
                        loading[0] = false;
                        more.setEnabled(true);
                        if ("player".equals(section)) {
                            status.setText("Não consegui carregar os "
                                    + "usuários agora. Confira a internet "
                                    + "e toque de novo.");
                        }
                    });
        };
        more.setOnClickListener(v -> loadPage[0].run());
        open.setOnClickListener(v -> {
            boolean showPanel = panel.getVisibility() != View.VISIBLE;
            panel.setVisibility(showPanel ? View.VISIBLE : View.GONE);
            if (showPanel && !started[0]) {
                started[0] = true;
                loadPage[0].run();
            }
        });
        parent.addView(notifCard);
    }

    // Lotes de 10 cartões por quadro: lista enorme sem ANR.
    private void renderDeveloperUserBatch(LinearLayout list,
            java.util.List<com.google.firebase.firestore
                    .DocumentSnapshot> docs, int index,
            EditText message, TextView status) {
        if (!"player".equals(section) || list.getParent() == null) {
            return;
        }
        int end = Math.min(docs.size(), index + 10);
        for (int i = index; i < end; i++) {
            list.addView(developerUserRow(
                    docs.get(i), message, status));
        }
        if (end < docs.size()) {
            list.postDelayed(() -> renderDeveloperUserBatch(
                    list, docs, end, message, status), 16);
        }
    }

    private LinearLayout developerUserRow(
            com.google.firebase.firestore.DocumentSnapshot doc,
            EditText message, TextView status) {
        String uid = doc.getId();
        String name = developerText(doc, "displayName");
        String username = developerText(doc, "username");
        String identification = developerText(doc, "identification");
        String photoUrl = developerText(doc, "photoUrl");
        String bio = developerText(doc, "bio");
        String vip = developerText(doc, "vipTier");
        Long number = doc.getLong("memberNumber");
        Boolean online = doc.getBoolean("online");
        Long followers = doc.getLong("followerCount");
        Long following = doc.getLong("followingCount");
        Long likes = doc.getLong("likeCount");

        LinearLayout rowCard = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        ImageView photo = new ImageView(this);
        photo.setBackgroundResource(R.drawable.bg_avatar);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setClipToOutline(true);
        photo.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0,
                        view.getWidth(), view.getHeight());
            }
        });
        photo.setLayoutParams(
                new LinearLayout.LayoutParams(dp(56), dp(56)));
        if (photoUrl.startsWith("https://")) {
            photo.setTag(photoUrl);
            THUMB_EXECUTOR.execute(() -> {
                Bitmap bitmap = downloadBitmap(photoUrl);
                if (bitmap != null) {
                    runOnUiThread(() -> {
                        if (photo.getParent() != null
                                && photoUrl.equals(photo.getTag())) {
                            setSharpBitmap(photo, bitmap);
                        }
                    });
                }
            });
        }
        row.addView(photo);

        StringBuilder info = new StringBuilder();
        info.append(Boolean.TRUE.equals(online) ? "🟢 " : "⚪ ");
        info.append(name.isEmpty() ? "(sem nome)" : name);
        if (!username.isEmpty()) info.append("  @").append(username);
        info.append("\nNº ")
                .append(number == null ? "—" : number)
                .append(" • Identificação: ")
                .append(identification.isEmpty()
                        ? "—" : identification)
                .append(" • ")
                .append(Boolean.TRUE.equals(online)
                        ? "online" : "offline");
        info.append("\nSeguidores ")
                .append(followers == null ? 0 : followers)
                .append(" • Seguindo ")
                .append(following == null ? 0 : following)
                .append(" • Curtidas ")
                .append(likes == null ? 0 : likes);
        if (!vip.isEmpty()) info.append(" • ").append(vip);
        if (!bio.isEmpty()) info.append("\n").append(bio);
        TextView infoView = text(info.toString(), "#FFFFFF", 16, false);
        LinearLayout.LayoutParams infoParams =
                new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        infoParams.setMargins(dp(12), 0, dp(8), 0);
        infoView.setLayoutParams(infoParams);
        row.addView(infoView);
        rowCard.addView(row);

        String who = (name.isEmpty() ? "usuário" : name)
                + (number == null ? "" : " (nº " + number + ")");
        Button notify = button("🔔 Notificar " + who, false);
        notify.setOnClickListener(v -> confirmDeveloperNotification(
                message, uid, who, status));
        rowCard.addView(notify);
        return rowCard;
    }

    private void confirmDeveloperNotification(EditText messageInput,
            String targetUid, String who, TextView status) {
        String body = messageInput.getText().toString().trim();
        if (body.isEmpty()) {
            status.setText("Escreva a mensagem da notificação primeiro.");
            messageInput.requestFocus();
            return;
        }
        if (body.length() > 500) {
            status.setText("Mensagem muito longa: no máximo 500 letras.");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Enviar notificação?")
                .setMessage("Para: " + who + "\n\n" + body)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Enviar", (dialog, which) ->
                        sendDeveloperNotification(
                                body, targetUid, who, status))
                .show();
    }

    private void sendDeveloperNotification(String body,
            String targetUid, String who, TextView status) {
        status.setText("Enviando notificação para " + who + "…");
        Map<String, Object> data = new HashMap<>();
        data.put("title", "Via Láxia");
        data.put("body", body);
        if (targetUid == null) {
            data.put("all", true);
        } else {
            data.put("targetUid", targetUid);
        }
        HttpsCallableReference ref = FirebaseFunctions
                .getInstance("southamerica-east1")
                .getHttpsCallable("sendDeveloperNotification");
        ref.setTimeout(60L, TimeUnit.SECONDS);
        ref.call(data)
                .addOnSuccessListener(result -> {
                    Object raw = result == null ? null : result.getData();
                    long sent = 0;
                    if (raw instanceof Map) {
                        Object value = ((Map<?, ?>) raw).get("sent");
                        if (value instanceof Number) {
                            sent = ((Number) value).longValue();
                        }
                    }
                    String done = "✅ Notificação enviada para " + who
                            + (sent > 0
                                    ? " (" + sent + " usuário(s))."
                                    : ".");
                    Toast.makeText(this, done, Toast.LENGTH_LONG).show();
                    if ("player".equals(section)) {
                        status.setText(done);
                    }
                })
                .addOnFailureListener(e -> {
                    String fail = "Não consegui enviar agora. Confira a "
                            + "internet e se a função do servidor já "
                            + "foi publicada.";
                    Toast.makeText(this, fail, Toast.LENGTH_LONG).show();
                    if ("player".equals(section)) {
                        status.setText(fail);
                    }
                });
    }

    // Recebedor de mensagens dos usuários (apoio): o caminho
    // continua ViaLáxia -> Firebase -> apoio/Muse, mas as
    // conversas ficam registradas e visíveis aqui, na conta
    // do Marco, e ele responde por aqui mesmo. A resposta
    // grava em support_chats/{uid}/messages com from="admin",
    // igual ao Apoio, então o usuário vê na tela de suporte
    // dele e a central/Muse continuam enxergando tudo.
    // admin_messages (compras, saques e avisos) aparece como
    // registro de leitura; responder é na conversa do usuário.
    // Só chega aqui quem passou na conferência Marco nº 1 /
    // supportAdmins, e as regras do Firestore conferem de
    // novo no servidor. Listas em páginas e lotes de 10
    // cartões por quadro, sem ANR.
    private String developerSupportTime(
            com.google.firebase.firestore.DocumentSnapshot doc,
            String field) {
        Object value = doc == null ? null : doc.get(field);
        long millis = 0L;
        if (value instanceof com.google.firebase.Timestamp) {
            millis = ((com.google.firebase.Timestamp) value)
                    .toDate().getTime();
        } else if (value instanceof Number) {
            millis = ((Number) value).longValue();
        }
        if (millis <= 0L) return "";
        return new java.text.SimpleDateFormat(
                "dd/MM HH:mm", java.util.Locale.getDefault())
                .format(new java.util.Date(millis));
    }

    private void developerSupportPhoto(ImageView photo, String url) {
        if (url == null || !url.startsWith("https://")) return;
        photo.setTag(url);
        THUMB_EXECUTOR.execute(() -> {
            Bitmap bitmap = downloadBitmap(url);
            if (bitmap != null) {
                runOnUiThread(() -> {
                    if (photo.getParent() != null
                            && url.equals(photo.getTag())) {
                        setSharpBitmap(photo, bitmap);
                    }
                });
            }
        });
    }

    private void addDeveloperSupportInbox(LinearLayout parent) {
        LinearLayout inboxCard = card();
        inboxCard.addView(text("📥 Mensagens dos usuários (apoio)",
                "#FFFFFF", 22, true));
        inboxCard.addView(text("As mensagens do suporte ficam "
                + "registradas aqui. Abra a conversa e responda "
                + "por aqui mesmo, sem sair da ViaLáxia.",
                "#E8E8E8", 16, false));
        Button open = button("📥 Abrir mensagens do apoio", true);
        inboxCard.addView(open);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setVisibility(View.GONE);
        inboxCard.addView(panel);

        TextView status = text("", "#E8E8E8", 16, false);
        status.setPadding(0, dp(12), 0, 0);
        panel.addView(status);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        panel.addView(list);

        Button more = button("Carregar mais conversas", false);
        more.setVisibility(View.GONE);
        panel.addView(more);

        LinearLayout detail = new LinearLayout(this);
        detail.setOrientation(LinearLayout.VERTICAL);
        panel.addView(detail);

        panel.addView(text("🔔 Avisos registrados (compras, "
                + "saques e comandos)", "#FFFFFF", 19, true));
        TextView noticeStatus = text("", "#E8E8E8", 15, false);
        panel.addView(noticeStatus);
        LinearLayout notices = new LinearLayout(this);
        notices.setOrientation(LinearLayout.VERTICAL);
        panel.addView(notices);
        Button moreNotices = button("Carregar mais avisos", false);
        moreNotices.setVisibility(View.GONE);
        panel.addView(moreNotices);

        final com.google.firebase.firestore.DocumentSnapshot[] lastChat =
                {null};
        final com.google.firebase.firestore.DocumentSnapshot[] lastNotice =
                {null};
        final boolean[] loadingChats = {false};
        final boolean[] loadingNotices = {false};
        final boolean[] started = {false};
        final Runnable[] loadChats = new Runnable[1];
        final Runnable[] loadNotices = new Runnable[1];

        loadChats[0] = () -> {
            if (loadingChats[0]) return;
            loadingChats[0] = true;
            more.setEnabled(false);
            status.setText("Carregando conversas do apoio…");
            com.google.firebase.firestore.Query query =
                    FirebaseBackend.firestore()
                            .collection("support_chats")
                            .orderBy("updatedAt",
                                    com.google.firebase.firestore.Query
                                            .Direction.DESCENDING)
                            .limit(30);
            if (lastChat[0] != null) {
                query = query.startAfter(lastChat[0]);
            }
            query.get()
                    .addOnSuccessListener(snap -> {
                        loadingChats[0] = false;
                        more.setEnabled(true);
                        if (!"player".equals(section)) return;
                        if (snap == null || snap.isEmpty()) {
                            status.setText(lastChat[0] == null
                                    ? "Nenhuma conversa de apoio ainda."
                                    : "Não há mais conversas.");
                            more.setVisibility(View.GONE);
                            return;
                        }
                        java.util.List<com.google.firebase.firestore
                                .DocumentSnapshot> docs =
                                snap.getDocuments();
                        lastChat[0] = docs.get(docs.size() - 1);
                        status.setText("Conversas mais recentes "
                                + "primeiro. Toque em Abrir conversa "
                                + "para ler e responder.");
                        more.setVisibility(docs.size() >= 30
                                ? View.VISIBLE : View.GONE);
                        renderDeveloperSupportChatBatch(
                                list, docs, 0, detail, status);
                    })
                    .addOnFailureListener(e -> {
                        loadingChats[0] = false;
                        more.setEnabled(true);
                        if ("player".equals(section)) {
                            status.setText("Não consegui carregar "
                                    + "as conversas agora. Confira "
                                    + "a internet e a permissão do "
                                    + "apoio nas regras do Firebase.");
                        }
                    });
        };
        more.setOnClickListener(v -> loadChats[0].run());

        loadNotices[0] = () -> {
            if (loadingNotices[0]) return;
            loadingNotices[0] = true;
            moreNotices.setEnabled(false);
            noticeStatus.setText("Carregando avisos…");
            com.google.firebase.firestore.Query query =
                    FirebaseBackend.firestore()
                            .collection("admin_messages")
                            .orderBy("createdAt",
                                    com.google.firebase.firestore.Query
                                            .Direction.DESCENDING)
                            .limit(20);
            if (lastNotice[0] != null) {
                query = query.startAfter(lastNotice[0]);
            }
            query.get()
                    .addOnSuccessListener(snap -> {
                        loadingNotices[0] = false;
                        moreNotices.setEnabled(true);
                        if (!"player".equals(section)) return;
                        if (snap == null || snap.isEmpty()) {
                            noticeStatus.setText(lastNotice[0] == null
                                    ? "Nenhum aviso registrado ainda."
                                    : "Não há mais avisos.");
                            moreNotices.setVisibility(View.GONE);
                            return;
                        }
                        java.util.List<com.google.firebase.firestore
                                .DocumentSnapshot> docs =
                                snap.getDocuments();
                        lastNotice[0] = docs.get(docs.size() - 1);
                        noticeStatus.setText("Avisos mais recentes "
                                + "primeiro (registro de leitura).");
                        moreNotices.setVisibility(docs.size() >= 20
                                ? View.VISIBLE : View.GONE);
                        renderDeveloperSupportNoticeBatch(
                                notices, docs, 0);
                    })
                    .addOnFailureListener(e -> {
                        loadingNotices[0] = false;
                        moreNotices.setEnabled(true);
                        if ("player".equals(section)) {
                            noticeStatus.setText("Não consegui "
                                    + "carregar os avisos agora.");
                        }
                    });
        };
        moreNotices.setOnClickListener(v -> loadNotices[0].run());

        open.setOnClickListener(v -> {
            boolean showPanel = panel.getVisibility() != View.VISIBLE;
            panel.setVisibility(showPanel ? View.VISIBLE : View.GONE);
            open.setText(showPanel
                    ? "📥 Fechar mensagens do apoio"
                    : "📥 Abrir mensagens do apoio");
            if (showPanel && !started[0]) {
                started[0] = true;
                loadChats[0].run();
                loadNotices[0].run();
            }
        });
        parent.addView(inboxCard);
    }

    private void renderDeveloperSupportChatBatch(LinearLayout list,
            java.util.List<com.google.firebase.firestore
                    .DocumentSnapshot> docs,
            int index, LinearLayout detail, TextView status) {
        if (!"player".equals(section) || list.getParent() == null) {
            return;
        }
        int end = Math.min(docs.size(), index + 10);
        for (int i = index; i < end; i++) {
            list.addView(developerSupportChatRow(
                    docs.get(i), detail, status));
        }
        if (end < docs.size()) {
            list.postDelayed(() -> renderDeveloperSupportChatBatch(
                    list, docs, end, detail, status), 16);
        }
    }

    private LinearLayout developerSupportChatRow(
            com.google.firebase.firestore.DocumentSnapshot doc,
            LinearLayout detail, TextView status) {
        String chatId = doc.getId();
        final String[] name = {developerText(doc, "userName")};
        final String[] username = {developerText(doc, "username")
                .replace("@", "")};
        final String[] identification = {
                developerText(doc, "identification")};
        final String[] photoUrl = {developerText(doc, "photoUrl")};
        Long numberValue = doc.getLong("memberNumber");
        if (numberValue == null) numberValue = doc.getLong("userNumber");
        final Long[] number = {numberValue};
        String lastMessage = developerText(doc, "lastMessage");
        String lastFrom = developerText(doc, "lastFrom");
        String chatStatus = developerText(doc, "status");
        String when = developerSupportTime(doc, "updatedAt");

        LinearLayout rowCard = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        ImageView photo = new ImageView(this);
        photo.setBackgroundResource(R.drawable.bg_avatar);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setClipToOutline(true);
        photo.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0,
                        view.getWidth(), view.getHeight());
            }
        });
        photo.setLayoutParams(
                new LinearLayout.LayoutParams(dp(56), dp(56)));
        developerSupportPhoto(photo, photoUrl[0]);
        row.addView(photo);

        TextView info = text("", "#FFFFFF", 16, false);
        LinearLayout.LayoutParams infoParams =
                new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        infoParams.setMargins(dp(12), 0, dp(8), 0);
        info.setLayoutParams(infoParams);
        Runnable refreshInfo = () -> {
            StringBuilder sb = new StringBuilder();
            sb.append(name[0].isEmpty() ? "(sem nome)" : name[0]);
            if (!username[0].isEmpty()) {
                sb.append("  @").append(username[0]);
            }
            sb.append("\nNº ")
                    .append(number[0] == null || number[0] == 0L
                            ? "—" : number[0])
                    .append(" • Identificação: ")
                    .append(identification[0].isEmpty()
                            ? "—" : identification[0]);
            if (!when.isEmpty()) sb.append(" • ").append(when);
            if (!chatStatus.isEmpty()) {
                sb.append(" • ").append(chatStatus);
            }
            if (!lastMessage.isEmpty()) {
                sb.append("\n")
                        .append("admin".equals(lastFrom)
                                ? "Você: " : "Usuário: ")
                        .append(lastMessage);
            }
            info.setText(sb.toString());
        };
        refreshInfo.run();
        row.addView(info);
        rowCard.addView(row);

        // Conversas antigas podem não ter @/foto/número no
        // resumo: completa pelo perfil público, sem travar.
        if (username[0].isEmpty() || photoUrl[0].isEmpty()
                || number[0] == null || number[0] == 0L
                || identification[0].isEmpty()) {
            FirebaseBackend.firestore().collection("users")
                    .document(chatId).get()
                    .addOnSuccessListener(user -> {
                        if (!"player".equals(section)
                                || user == null || !user.exists()
                                || rowCard.getParent() == null) {
                            return;
                        }
                        if (name[0].isEmpty()) {
                            name[0] = developerText(user, "displayName");
                        }
                        if (username[0].isEmpty()) {
                            username[0] = developerText(user, "username")
                                    .replace("@", "");
                        }
                        if (identification[0].isEmpty()) {
                            identification[0] = developerText(
                                    user, "identification");
                        }
                        if (number[0] == null || number[0] == 0L) {
                            number[0] = user.getLong("memberNumber");
                        }
                        if (photoUrl[0].isEmpty()) {
                            photoUrl[0] = developerText(user, "photoUrl");
                            developerSupportPhoto(photo, photoUrl[0]);
                        }
                        refreshInfo.run();
                    });
        }

        Button openChat = button("💬 Abrir conversa e responder",
                false);
        openChat.setOnClickListener(v -> openDeveloperSupportChat(
                chatId, name, username, identification, number,
                detail, status));
        rowCard.addView(openChat);
        return rowCard;
    }

    private void openDeveloperSupportChat(String chatId,
            String[] name, String[] username,
            String[] identification, Long[] number,
            LinearLayout detail, TextView status) {
        detail.removeAllViews();
        String who = (name[0].isEmpty() ? "Usuário" : name[0])
                + (username[0].isEmpty() ? "" : " @" + username[0])
                + (number[0] == null || number[0] == 0L
                        ? "" : " • nº " + number[0]);
        detail.addView(text("💬 Conversa com " + who,
                "#FFFFFF", 20, true));
        TextView detailStatus = text("Carregando mensagens…",
                "#E8E8E8", 15, false);
        detail.addView(detailStatus);
        LinearLayout messagesBox = new LinearLayout(this);
        messagesBox.setOrientation(LinearLayout.VERTICAL);
        detail.addView(messagesBox);

        EditText reply = input("Responder para o usuário…", "");
        reply.setSingleLine(false);
        reply.setMinLines(2);
        reply.setGravity(Gravity.TOP);
        detail.addView(reply);
        Button send = button("Enviar resposta", true);
        detail.addView(send);
        send.setOnClickListener(v -> {
            String body = reply.getText().toString().trim();
            if (body.isEmpty()) {
                Toast.makeText(this, "Escreva a resposta primeiro.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if (body.length() > 4000) {
                Toast.makeText(this, "Resposta muito longa: "
                        + "no máximo 4000 letras.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            send.setEnabled(false);
            detailStatus.setText("Enviando resposta…");
            Map<String, Object> msg = new HashMap<>();
            msg.put("from", "admin");
            msg.put("senderName", "Marco (suporte)");
            msg.put("text", body);
            msg.put("type", "text");
            msg.put("uid", chatId);
            if (number[0] != null && number[0] != 0L) {
                msg.put("userNumber", number[0]);
                msg.put("memberNumber", number[0]);
            }
            if (!identification[0].isEmpty()) {
                msg.put("identification", identification[0]);
            }
            if (!username[0].isEmpty()) {
                msg.put("username", username[0]);
            }
            msg.put("createdAt", FieldValue.serverTimestamp());
            Map<String, Object> summary = new HashMap<>();
            summary.put("uid", chatId);
            summary.put("lastMessage", body);
            summary.put("lastFrom", "admin");
            summary.put("lastMessageKind", "text");
            summary.put("status", "open");
            summary.put("updatedAt", FieldValue.serverTimestamp());
            com.google.firebase.firestore.DocumentReference chatRef =
                    FirebaseBackend.firestore()
                            .collection("support_chats")
                            .document(chatId);
            com.google.firebase.firestore.WriteBatch batch =
                    FirebaseBackend.firestore().batch();
            batch.set(chatRef.collection("messages").document(), msg);
            batch.set(chatRef, summary, SetOptions.merge());
            batch.commit()
                    .addOnSuccessListener(ignored -> {
                        send.setEnabled(true);
                        reply.setText("");
                        Toast.makeText(this,
                                "Resposta enviada ao usuário ✅",
                                Toast.LENGTH_LONG).show();
                        if ("player".equals(section)) {
                            status.setText("✅ Resposta enviada para "
                                    + who + ".");
                            openDeveloperSupportChat(chatId, name,
                                    username, identification, number,
                                    detail, status);
                        }
                    })
                    .addOnFailureListener(e -> {
                        send.setEnabled(true);
                        if ("player".equals(section)) {
                            detailStatus.setText("Não consegui "
                                    + "enviar agora. Confira a "
                                    + "internet e a permissão do "
                                    + "apoio nas regras do Firebase. "
                                    + "Sua resposta ficou escrita.");
                        }
                    });
        });

        FirebaseBackend.firestore().collection("support_chats")
                .document(chatId).collection("messages")
                .orderBy("createdAt",
                        com.google.firebase.firestore.Query
                                .Direction.DESCENDING)
                .limit(50).get()
                .addOnSuccessListener(snap -> {
                    if (!"player".equals(section)
                            || detail.getParent() == null) return;
                    messagesBox.removeAllViews();
                    if (snap == null || snap.isEmpty()) {
                        detailStatus.setText(
                                "Nenhuma mensagem nesta conversa.");
                        return;
                    }
                    detailStatus.setText("Últimas "
                            + snap.size() + " mensagens, "
                            + "mais recentes embaixo.");
                    java.util.List<com.google.firebase.firestore
                            .DocumentSnapshot> docs =
                            new ArrayList<>(snap.getDocuments());
                    Collections.reverse(docs);
                    renderDeveloperSupportMessageBatch(
                            messagesBox, docs, 0);
                })
                .addOnFailureListener(e -> {
                    if ("player".equals(section)) {
                        detailStatus.setText("Não consegui carregar "
                                + "as mensagens agora.");
                    }
                });
    }

    private void renderDeveloperSupportMessageBatch(
            LinearLayout box,
            java.util.List<com.google.firebase.firestore
                    .DocumentSnapshot> docs, int index) {
        if (!"player".equals(section) || box.getParent() == null) {
            return;
        }
        int end = Math.min(docs.size(), index + 10);
        for (int i = index; i < end; i++) {
            com.google.firebase.firestore.DocumentSnapshot doc =
                    docs.get(i);
            boolean admin = "admin".equals(
                    developerText(doc, "from"));
            String type = developerText(doc, "type");
            String body = developerText(doc, "text");
            String when = developerSupportTime(doc, "createdAt");
            String who = admin ? "Marco (suporte)" : "Usuário";
            String shown;
            if ("photo".equals(type)) {
                shown = "📷 Foto enviada ao suporte";
            } else if ("audio".equals(type)) {
                shown = "🎧 Áudio — toque para ouvir";
            } else {
                shown = body;
            }
            TextView view = text(who
                    + (when.isEmpty() ? "" : " • " + when)
                    + "\n" + shown,
                    admin ? "#B9F6CA" : "#FFFFFF", 16, admin);
            view.setPadding(dp(10), dp(8), dp(10), dp(8));
            if ("audio".equals(type)) {
                final String audioData = doc.getString("audioBase64");
                view.setOnClickListener(v ->
                        playSupportAudio(audioData));
            }
            box.addView(view);
        }
        if (end < docs.size()) {
            box.postDelayed(() -> renderDeveloperSupportMessageBatch(
                    box, docs, end), 16);
        }
    }

    private void renderDeveloperSupportNoticeBatch(LinearLayout box,
            java.util.List<com.google.firebase.firestore
                    .DocumentSnapshot> docs, int index) {
        if (!"player".equals(section) || box.getParent() == null) {
            return;
        }
        int end = Math.min(docs.size(), index + 10);
        for (int i = index; i < end; i++) {
            com.google.firebase.firestore.DocumentSnapshot doc =
                    docs.get(i);
            String body = developerText(doc, "text");
            if (body.isEmpty()) body = developerText(doc, "message");
            String source = developerText(doc, "source");
            String noticeStatus = developerText(doc, "status");
            String senderName = developerText(doc, "senderName");
            String username = developerText(doc, "username")
                    .replace("@", "");
            Long number = doc.getLong("memberNumber");
            if (number == null) number = doc.getLong("userNumber");
            String when = developerSupportTime(doc, "createdAt");
            StringBuilder sb = new StringBuilder();
            if (!when.isEmpty()) sb.append(when).append(" • ");
            if (!source.isEmpty()) sb.append(source).append(" • ");
            if (!noticeStatus.isEmpty()) sb.append(noticeStatus);
            if (!senderName.isEmpty() || !username.isEmpty()
                    || (number != null && number != 0L)) {
                sb.append("\n");
                if (!senderName.isEmpty()) sb.append(senderName);
                if (!username.isEmpty()) {
                    sb.append(" @").append(username);
                }
                if (number != null && number != 0L) {
                    sb.append(" • nº ").append(number);
                }
            }
            if (!body.isEmpty()) sb.append("\n").append(body);
            TextView view = text(sb.toString().trim(),
                    "#E8E8E8", 15, false);
            view.setPadding(dp(10), dp(8), dp(10), dp(8));
            box.addView(view);
        }
        if (end < docs.size()) {
            box.postDelayed(() -> renderDeveloperSupportNoticeBatch(
                    box, docs, end), 16);
        }
    }

    // Liberação de compras dentro da ViaLáxia: segunda
    // segurança do Marco se o apoio der problema. A compra
    // continua registrada no Firebase (diamondOrders) e o
    // aviso continua indo ao apoio/Muse; aqui ele confere o
    // Pix e libera/recusa pela mesma Cloud Function
    // decideDiamondOrder, que credita uma vez só na transação
    // e confere de novo no servidor se é Marco nº 1/apoio.
    private long developerOrderMillis(
            com.google.firebase.firestore.DocumentSnapshot doc,
            String field) {
        Object value = doc == null ? null : doc.get(field);
        if (value instanceof com.google.firebase.Timestamp) {
            return ((com.google.firebase.Timestamp) value)
                    .toDate().getTime();
        }
        return value instanceof Number
                ? ((Number) value).longValue() : 0L;
    }

    private double developerOrderNumber(
            com.google.firebase.firestore.DocumentSnapshot doc,
            String... fields) {
        for (String field : fields) {
            Object value = doc == null ? null : doc.get(field);
            if (value instanceof Number) {
                return ((Number) value).doubleValue();
            }
        }
        return 0d;
    }

    private void addDeveloperPurchases(LinearLayout parent) {
        LinearLayout purchaseCard = card();
        purchaseCard.addView(text("💎 Compras aguardando liberação",
                "#FFFFFF", 22, true));
        purchaseCard.addView(text("Segunda segurança: confira se "
                + "o Pix caiu e libere por aqui mesmo. Sem "
                + "pagamento, recuse e nada é creditado.",
                "#E8E8E8", 16, false));
        Button open = button("💎 Ver compras aguardando", true);
        purchaseCard.addView(open);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setVisibility(View.GONE);
        purchaseCard.addView(panel);
        TextView status = text("", "#E8E8E8", 16, false);
        status.setPadding(0, dp(12), 0, 0);
        panel.addView(status);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        panel.addView(list);
        Button refresh = button("Atualizar compras", false);
        panel.addView(refresh);

        final boolean[] loading = {false};
        final boolean[] started = {false};
        Runnable load = () -> {
            if (loading[0]) return;
            loading[0] = true;
            refresh.setEnabled(false);
            status.setText("Buscando compras aguardando…");
            FirebaseBackend.firestore().collection("diamondOrders")
                    .whereEqualTo("status", "aguardando")
                    .limit(50).get()
                    .addOnSuccessListener(snapshot -> {
                        loading[0] = false;
                        refresh.setEnabled(true);
                        if (!"player".equals(section)) return;
                        list.removeAllViews();
                        java.util.List<com.google.firebase.firestore
                                .DocumentSnapshot> docs =
                                snapshot == null
                                        ? java.util.Collections
                                                .emptyList()
                                        : new java.util.ArrayList<>(
                                                snapshot.getDocuments());
                        docs.sort((a, b) -> Long.compare(
                                developerOrderMillis(b, "createdAt"),
                                developerOrderMillis(a, "createdAt")));
                        if (docs.isEmpty()) {
                            status.setText("Nenhuma compra "
                                    + "aguardando liberação.");
                            return;
                        }
                        status.setText(docs.size() + " compra(s) "
                                + "aguardando sua conferência do Pix"
                                + (docs.size() >= 50
                                        ? " (primeiras 50; decida e "
                                                + "atualize para ver mais)."
                                        : "."));
                        renderDeveloperPurchaseBatch(
                                list, docs, 0, status);
                    })
                    .addOnFailureListener(e -> {
                        loading[0] = false;
                        refresh.setEnabled(true);
                        if ("player".equals(section)) {
                            status.setText("Não consegui buscar as "
                                    + "compras agora. Confira a "
                                    + "internet e se as regras do "
                                    + "Firebase já foram publicadas.");
                        }
                    });
        };
        refresh.setOnClickListener(v -> load.run());
        open.setOnClickListener(v -> {
            boolean showPanel = panel.getVisibility() != View.VISIBLE;
            panel.setVisibility(showPanel ? View.VISIBLE : View.GONE);
            if (showPanel && !started[0]) {
                started[0] = true;
                load.run();
            }
        });
        parent.addView(purchaseCard);
    }

    private void renderDeveloperPurchaseBatch(LinearLayout list,
            java.util.List<com.google.firebase.firestore
                    .DocumentSnapshot> docs, int index,
            TextView status) {
        if (!"player".equals(section) || list.getParent() == null) {
            return;
        }
        int end = Math.min(docs.size(), index + 10);
        for (int i = index; i < end; i++) {
            list.addView(developerPurchaseRow(
                    list, docs.get(i), status));
        }
        if (end < docs.size()) {
            list.postDelayed(() -> renderDeveloperPurchaseBatch(
                    list, docs, end, status), 16);
        }
    }

    private LinearLayout developerPurchaseRow(LinearLayout list,
            com.google.firebase.firestore.DocumentSnapshot doc,
            TextView status) {
        String orderId = doc.getId();
        String name = developerText(doc, "userName");
        if (name.isEmpty()) name = developerText(doc, "displayName");
        if (name.isEmpty()) name = developerText(doc, "name");
        String username = developerText(doc, "username")
                .replace("@", "");
        String identification = developerText(doc, "identification");
        long number = Math.round(developerOrderNumber(
                doc, "memberNumber", "userNumber"));
        long diamonds = Math.round(developerOrderNumber(
                doc, "diamonds", "diamantes"));
        double amount = developerOrderNumber(
                doc, "amountReais", "valorReais", "amount", "valor");
        String created = developerSupportTime(doc, "createdAt");
        String expires = developerSupportTime(doc, "expiresAt");

        StringBuilder info = new StringBuilder();
        info.append(name.isEmpty() ? "(sem nome)" : name);
        if (!username.isEmpty()) info.append("  @").append(username);
        info.append("\nNº ").append(number > 0 ? number : "—")
                .append(" • Identificação: ")
                .append(identification.isEmpty()
                        ? "—" : identification);
        info.append("\n💎 ").append(diamonds)
                .append(" diamantes = ")
                .append(String.format(new Locale("pt", "BR"),
                        "R$ %.2f", amount));
        if (!created.isEmpty()) {
            info.append("\nPedido em ").append(created);
        }
        if (!expires.isEmpty()) {
            info.append(" • validade até ").append(expires);
        }
        info.append("\nPedido: ").append(orderId);

        LinearLayout rowCard = card();
        rowCard.addView(text(info.toString(), "#FFFFFF", 16, false));
        String who = (name.isEmpty() ? "usuário" : name)
                + (number > 0 ? " (nº " + number + ")" : "");
        Button approve = button(
                "✅ Liberar — permissão concedida", true);
        Button reject = button("Recusar (sem pagamento)", false);
        approve.setOnClickListener(v -> confirmDeveloperPurchase(
                list, rowCard, orderId, true, who, diamonds,
                amount, approve, reject, status));
        reject.setOnClickListener(v -> confirmDeveloperPurchase(
                list, rowCard, orderId, false, who, diamonds,
                amount, approve, reject, status));
        rowCard.addView(approve);
        rowCard.addView(reject);
        return rowCard;
    }

    private void confirmDeveloperPurchase(LinearLayout list,
            LinearLayout rowCard, String orderId, boolean approve,
            String who, long diamonds, double amount,
            Button approveButton, Button rejectButton,
            TextView status) {
        String money = String.format(new Locale("pt", "BR"),
                "R$ %.2f", amount);
        new AlertDialog.Builder(this)
                .setTitle(approve ? "Liberar compra?"
                        : "Recusar compra?")
                .setMessage(approve
                        ? "O Pix de " + money + " de " + who
                                + " caiu? Liberar " + diamonds
                                + " diamantes agora?"
                        : "Recusar a compra de " + who + " ("
                                + diamonds + " diamantes = " + money
                                + ") por falta de pagamento? "
                                + "Nada será creditado.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton(approve
                                ? "Liberar — permissão concedida"
                                : "Recusar",
                        (dialog, which) -> decideDeveloperPurchase(
                                list, rowCard, orderId, approve,
                                who, diamonds, approveButton,
                                rejectButton, status))
                .show();
    }

    private void decideDeveloperPurchase(LinearLayout list,
            LinearLayout rowCard, String orderId, boolean approve,
            String who, long diamonds, Button approveButton,
            Button rejectButton, TextView status) {
        approveButton.setEnabled(false);
        rejectButton.setEnabled(false);
        status.setText(approve
                ? "Liberando diamantes para " + who + "…"
                : "Recusando compra de " + who + "…");
        Map<String, Object> data = new HashMap<>();
        data.put("orderId", orderId);
        data.put("approve", approve);
        HttpsCallableReference ref = FirebaseFunctions
                .getInstance("southamerica-east1")
                .getHttpsCallable("decideDiamondOrder");
        ref.setTimeout(60L, TimeUnit.SECONDS);
        ref.call(data)
                .addOnSuccessListener(result -> {
                    Object raw = result == null ? null : result.getData();
                    boolean already = false;
                    String decidedStatus = "";
                    long balance = -1L;
                    if (raw instanceof Map) {
                        Map<?, ?> map = (Map<?, ?>) raw;
                        already = Boolean.TRUE.equals(
                                map.get("alreadyDecided"));
                        Object value = map.get("status");
                        decidedStatus = value == null
                                ? "" : String.valueOf(value);
                        Object balanceValue = map.get("balance");
                        if (balanceValue instanceof Number) {
                            balance = ((Number) balanceValue)
                                    .longValue();
                        }
                    }
                    String done;
                    if (already) {
                        done = "Esta compra já tinha sido decidida"
                                + (decidedStatus.isEmpty() ? "."
                                        : " (" + decidedStatus + ").")
                                + " Nada foi creditado de novo.";
                    } else if (approve) {
                        done = "✅ Permissão concedida: " + diamonds
                                + " diamantes liberados para " + who
                                + (balance >= 0
                                        ? ". Saldo agora: " + balance
                                                + "."
                                        : ".");
                    } else {
                        done = "Compra de " + who + " recusada. "
                                + "Nada foi creditado.";
                    }
                    Toast.makeText(this, done,
                            Toast.LENGTH_LONG).show();
                    if ("player".equals(section)) {
                        status.setText(done);
                        if (rowCard.getParent() == list) {
                            list.removeView(rowCard);
                        }
                        if (list.getChildCount() == 0) {
                            status.setText(done + "\nNenhuma outra "
                                    + "compra aguardando nesta lista.");
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    approveButton.setEnabled(true);
                    rejectButton.setEnabled(true);
                    String fail = "Não consegui decidir agora. "
                            + "Confira a internet e se a função do "
                            + "servidor já foi publicada. Nada foi "
                            + "alterado nesta tentativa.";
                    Toast.makeText(this, fail,
                            Toast.LENGTH_LONG).show();
                    if ("player".equals(section)) {
                        status.setText(fail);
                    }
                });
    }

    // Busca por número para denúncia: acha a conta, mostra o
    // que está acontecendo e permite suspender/bloquear pela
    // moderação existente (moderation/{uid}). Só chega aqui
    // quem passou na conferência Marco nº 1/supportAdmins.
    private void addDeveloperUserSearch(LinearLayout parent) {
        LinearLayout searchCard = card();
        searchCard.addView(text("🔎 Buscar usuário por número",
                "#FFFFFF", 22, true));
        searchCard.addView(text("Para denúncia: digite o número "
                + "do usuário, veja a conta e tome a providência.",
                "#E8E8E8", 16, false));
        EditText numberInput = input("Número do usuário (ex.: 4)", "");
        numberInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        searchCard.addView(numberInput);
        TextView result = text("", "#E8E8E8", 16, false);
        result.setPadding(0, dp(12), 0, 0);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        Button search = button("Buscar pelo número", true);
        search.setOnClickListener(v -> {
            String typed = numberInput.getText().toString().trim();
            long number;
            try {
                number = Long.parseLong(typed);
            } catch (Exception e) {
                result.setText("Digite só o número do usuário.");
                return;
            }
            if (number <= 0) {
                result.setText("Digite um número maior que zero.");
                return;
            }
            result.setText("Procurando usuário nº " + number + "…");
            actions.removeAllViews();
            com.google.firebase.firestore.FirebaseFirestore
                    .getInstance().collection("users")
                    .whereEqualTo("memberNumber", number)
                    .limit(2).get()
                    .addOnSuccessListener(snapshot -> {
                        if (!"player".equals(section)) return;
                        if (snapshot == null || snapshot.isEmpty()) {
                            result.setText("Não achei usuário com o nº "
                                    + number + ".");
                            return;
                        }
                        if (snapshot.size() > 1) {
                            result.setText("Atenção: mais de uma conta "
                                    + "com o nº " + number
                                    + ". Confira no apoio antes de agir.");
                            return;
                        }
                        com.google.firebase.firestore.DocumentSnapshot doc =
                                snapshot.getDocuments().get(0);
                        showDeveloperFoundUser(doc, number,
                                result, actions);
                    })
                    .addOnFailureListener(e -> {
                        if ("player".equals(section)) {
                            result.setText("Não consegui buscar agora. "
                                    + "Confira a internet e tente de novo.");
                        }
                    });
        });
        searchCard.addView(search);
        searchCard.addView(result);
        searchCard.addView(actions);
        parent.addView(searchCard);
    }

    private String developerText(
            com.google.firebase.firestore.DocumentSnapshot doc,
            String field) {
        String value = doc == null ? null : doc.getString(field);
        return value == null ? "" : value.trim();
    }

    private void showDeveloperFoundUser(
            com.google.firebase.firestore.DocumentSnapshot doc,
            long number, TextView result, LinearLayout actions) {
        String uid = doc.getId();
        String name = developerText(doc, "displayName");
        String username = developerText(doc, "username");
        String identification = developerText(doc, "identification");
        Boolean online = doc.getBoolean("online");
        String vip = developerText(doc, "vipTier");
        StringBuilder info = new StringBuilder();
        info.append("Usuário nº ").append(number).append("\n");
        info.append(name.isEmpty() ? "(sem nome)" : name);
        if (!username.isEmpty()) info.append("  @").append(username);
        info.append("\nIdentificação: ")
                .append(identification.isEmpty()
                        ? "(sem identificação)" : identification);
        info.append("\nAgora: ")
                .append(Boolean.TRUE.equals(online)
                        ? "online" : "offline");
        if (!vip.isEmpty()) info.append("\nPlano: ").append(vip);
        result.setText(info.toString());
        actions.removeAllViews();

        Button profile = button("Ver perfil", false);
        profile.setOnClickListener(v -> {
            PublicProfileSearch.PublicProfile found =
                    new PublicProfileSearch.PublicProfile();
            found.uid = uid;
            found.displayName = name;
            found.username = username;
            found.identification = identification;
            found.memberNumber = number;
            found.bio = developerText(doc, "bio");
            found.photoUrl = developerText(doc, "photoUrl");
            found.online = Boolean.TRUE.equals(online);
            openRemoteProfile(found, "player");
        });
        actions.addView(profile);

        Button suspend = button("Suspender por 7 dias", false);
        suspend.setOnClickListener(v -> confirmDeveloperModeration(
                uid, number, name, false, result));
        actions.addView(suspend);

        Button block = button("Bloquear conta", true);
        block.setOnClickListener(v -> confirmDeveloperModeration(
                uid, number, name, true, result));
        actions.addView(block);

        // O que está acontecendo: moderação atual, live e
        // publicações recentes. Leituras assíncronas e limitadas.
        com.google.firebase.firestore.FirebaseFirestore db =
                com.google.firebase.firestore.FirebaseFirestore
                        .getInstance();
        db.collection("moderation").document(uid).get()
                .addOnSuccessListener(mod -> {
                    if (!"player".equals(section)) return;
                    String state;
                    if (mod == null || !mod.exists()) {
                        state = "Moderação: nenhuma suspensão/bloqueio.";
                    } else {
                        Boolean banned = mod.getBoolean("banned");
                        Long until = mod.getLong("suspendedUntil");
                        Long warnings = mod.getLong("warnings");
                        Long reports = mod.getLong("reportCount");
                        state = "Moderação: "
                                + (Boolean.TRUE.equals(banned)
                                        ? "conta bloqueada"
                                        : until != null && until
                                                > System.currentTimeMillis()
                                                ? "suspenso até "
                                                        + new java.text
                                                                .SimpleDateFormat(
                                                                "dd/MM/yyyy HH:mm",
                                                                Locale.getDefault())
                                                                .format(new java.util.Date(until))
                                                : "sem suspensão ativa")
                                + " • advertências "
                                + (warnings == null ? 0 : warnings)
                                + " • denúncias "
                                + (reports == null ? 0 : reports);
                    }
                    result.setText(result.getText() + "\n" + state);
                })
                .addOnFailureListener(e -> {
                    if ("player".equals(section)) {
                        result.setText(result.getText()
                                + "\nModeração: não consegui ler agora.");
                    }
                });
        db.collection("liveSessions").document(uid).get()
                .addOnSuccessListener(live -> {
                    if (!"player".equals(section)
                            || live == null || !live.exists()) return;
                    Boolean active = live.getBoolean("active");
                    if (Boolean.TRUE.equals(active)) {
                        result.setText(result.getText()
                                + "\n🔴 Está em live agora.");
                    }
                });
        db.collection("videos")
                .whereEqualTo("ownerUid", uid)
                .whereEqualTo("visibility", "public")
                .whereEqualTo("status", "approved")
                .limit(5).get()
                .addOnSuccessListener(videos -> {
                    if (!"player".equals(section)
                            || videos == null || videos.isEmpty()) return;
                    StringBuilder recent = new StringBuilder(
                            "\nPublicações públicas recentes:");
                    for (com.google.firebase.firestore
                            .DocumentSnapshot video
                            : videos.getDocuments()) {
                        String caption = developerText(video, "caption");
                        if (caption.isEmpty()) {
                            caption = developerText(video, "title");
                        }
                        String status = developerText(video, "status");
                        recent.append("\n• ")
                                .append(caption.isEmpty()
                                        ? "(sem legenda)" : caption)
                                .append(status.isEmpty()
                                        ? "" : " [" + status + "]");
                    }
                    result.setText(result.getText()
                            + recent.toString());
                });
    }

    private void confirmDeveloperModeration(String uid, long number,
            String name, boolean block, TextView result) {
        String who = (name == null || name.isEmpty()
                ? "usuário" : name) + " (nº " + number + ")";
        new AlertDialog.Builder(this)
                .setTitle(block ? "Bloquear conta?" : "Suspender por 7 dias?")
                .setMessage(block
                        ? "Bloquear a conta de " + who + "? "
                                + "Ela não publica nem faz live."
                        : "Suspender " + who + " por 7 dias? "
                                + "Nesse período não publica nem faz live.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton(block ? "Bloquear" : "Suspender",
                        (dialog, which) -> {
                            long now = System.currentTimeMillis();
                            Map<String, Object> data = new HashMap<>();
                            data.put("memberNumber", number);
                            data.put("updatedAt", now);
                            data.put("suspensionReason",
                                    "Denúncia analisada pelo desenvolvedor");
                            if (block) {
                                data.put("banned", true);
                            } else {
                                data.put("suspendedFrom", now);
                                data.put("suspendedUntil",
                                        now + 7L * 24 * 60 * 60 * 1000);
                            }
                            com.google.firebase.firestore
                                    .FirebaseFirestore.getInstance()
                                    .collection("moderation")
                                    .document(uid)
                                    .set(data, SetOptions.merge())
                                    .addOnSuccessListener(done -> {
                                        Toast.makeText(this,
                                                block ? "Conta bloqueada."
                                                        : "Usuário suspenso por 7 dias.",
                                                Toast.LENGTH_LONG).show();
                                        if ("player".equals(section)) {
                                            result.setText(result.getText()
                                                    + "\n✅ "
                                                    + (block
                                                            ? "Conta bloqueada agora."
                                                            : "Suspenso por 7 dias agora."));
                                        }
                                    })
                                    .addOnFailureListener(e ->
                                            Toast.makeText(this,
                                                    "Não consegui aplicar agora. "
                                                            + "Confira a internet/permissão do apoio.",
                                                    Toast.LENGTH_LONG).show());
                        })
                .show();
    }

    private void showDeveloperWorkspace(TextView status) {
        status.setText("✅ Acesso liberado, Marco Lopes.");
        LinearLayout card = card();
        // Ícone pedido pelo Marco para ficar dentro da tela
        // privada do Acesso de Marco Lopes (0.47.80).
        TextView adultIcon = text("🔞", "#FFFFFF", 56, true);
        adultIcon.setGravity(Gravity.CENTER);
        adultIcon.setPadding(0, dp(4), 0, dp(8));
        adultIcon.setContentDescription("🔞");
        card.addView(adultIcon);
        card.addView(text("🛠️ Área de trabalho", "#FFFFFF", 22, true));
        card.addView(text("Espaço só seu para anotações e comandos de trabalho. Nada do antigo Player ficou aqui.", "#E8E8E8", 16, false));
        content.addView(card);
        addDeveloperCommands(content);
        SharedPreferences prefs = VideoStore.prefs(this);
        EditText notes = input("Anotações de trabalho do Marco",
                prefs.getString("developer_notes", ""));
        notes.setMinLines(5);
        notes.setGravity(Gravity.TOP);
        content.addView(notes);
        Button save = button("Salvar anotações", true);
        save.setOnClickListener(v -> {
            prefs.edit().putString("developer_notes",
                    notes.getText().toString()).apply();
            Toast.makeText(this, "Anotações salvas.", Toast.LENGTH_SHORT).show();
        });
        content.addView(save);
        Button support = button("Abrir apoio", false);
        support.setOnClickListener(v -> show("support"));
        content.addView(support);
        Button update = button("Conferir atualização", false);
        update.setOnClickListener(v -> checkForUpdate(false));
        content.addView(update);
    }

    private void stopLocalPlayer() {
        if (localPlayer != null) {
            try { localPlayer.stop(); } catch (Exception ignored) {}
            try { localPlayer.release(); } catch (Exception ignored) {}
            localPlayer = null;
        }
        localPlayingTitle = "";
        localPlayingArtist = "";
        localPlayerPaused = false;
    }

    private void showHelpCenter() {
        SharedPreferences prefs = VideoStore.prefs(this);
        addLightHeader("Central de Ajuda", "settings");
        LinearLayout card = lightCard();
        card.addView(text("Conte o problema", "#111111", 20, true));
        card.addView(text("Descreva erro, dúvida ou sugestão. Neste teste fica salvo neste aparelho; com o servidor, poderá ser enviado para suporte.", "#666666", 16, false));
        content.addView(card);
        EditText help = input("Escreva sua dúvida ou reclamação", prefs.getString("help_request", ""));
        help.setSingleLine(false);
        help.setMinLines(4);
        content.addView(help);
        Button save = button("Salvar pedido de ajuda", true);
        save.setOnClickListener(v -> {
            prefs.edit().putString("help_request", clean(help, "")).apply();
            Toast.makeText(this, "Pedido salvo neste aparelho.", Toast.LENGTH_SHORT).show();
        });
        content.addView(save);
        Button share = button("Compartilhar pedido", false);
        share.setOnClickListener(v -> {
            String message = clean(help, "");
            if (message.isEmpty()) {
                Toast.makeText(this, "Escreva o problema primeiro.", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_SUBJECT, "Ajuda no Via Láxia");
            intent.putExtra(Intent.EXTRA_TEXT, message);
            try { startActivity(Intent.createChooser(intent, "Compartilhar pedido de ajuda")); }
            catch (Exception e) { Toast.makeText(this, "Não encontrei aplicativo para compartilhar.", Toast.LENGTH_LONG).show(); }
        });
        content.addView(share);
    }

    private void showAbout() {
        addLightHeader("Sobre nós", "settings");
        LinearLayout card = lightCard();
        card.addView(text("Via Láxia", "#111111", 24, true));
        card.addView(text("Aplicativo de vídeos curtos para publicar, assistir, comentar, compartilhar e fazer live.\n\nVersão de teste 0.42.0, conectada ao projeto MV VIDEO no Firebase. Entrada limpa por e-mail com link de confirmação, sininho com bolinha vermelha, curtidas reais no painel do dono, listas de seguidores/seguindo e distintivos por nível e sincronização de perfil já funciona.", "#666666", 16, false));
        content.addView(card);
    }

    private void showSwitchAccount() {
        SharedPreferences prefs = VideoStore.prefs(this);
        addLightHeader("Alternar Conta", "settings");
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(16), 0, dp(16));
        row.addView(genericAvatarView(prefs.getString("profile_name", "Meu perfil"), "", dp(72), 30));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(16), 0, 0, 0);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        texts.addView(text(prefs.getString("profile_name", "Meu perfil"), "#111111", 20, true));
        String username = prefs.getString("profile_username", "@meuperfil");
        texts.addView(text(username.isEmpty() ? "@meuperfil" : username, "#777777", 16, false));
        texts.addView(text(AccountSync.isSignedIn() ? "Conectado: " + AccountSync.currentEmail() : "Sem login neste aparelho", "#26A69A", 15, true));
        row.addView(texts);
        content.addView(row);
        addDivider();
        Button add = button(AccountSync.isSignedIn() ? "Entrar com outra conta" : "Entrar / Criar conta", false);
        add.setOnClickListener(v -> show("account_login"));
        content.addView(add);
        if (AccountSync.isSignedIn()) {
            Button signOut = button("Sair da conta", false);
            signOut.setOnClickListener(v -> {
                AccountSync.signOut();
                Toast.makeText(this, "Você saiu da conta. O perfil local continua neste aparelho.", Toast.LENGTH_LONG).show();
                show("switch_account");
            });
            content.addView(signOut);
        }
        Button edit = button("Editar conta atual", true);
        edit.setOnClickListener(v -> show("account_management"));
        content.addView(edit);
    }

    private long cacheSize() {
        long total = directorySize(getCacheDir());
        File external = getExternalCacheDir();
        if (external != null) total += directorySize(external);
        return total;
    }

    private long directorySize(File file) {
        if (file == null || !file.exists()) return 0;
        if (file.isFile()) return file.length();
        long total = 0;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) total += directorySize(child);
        return total;
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private void confirmClearCache() {
        new AlertDialog.Builder(this)
                .setTitle("Apagar cache")
                .setMessage("Apagar " + formatBytes(cacheSize()) + " de arquivos temporários deste aparelho? Seus vídeos e perfil não serão apagados.")
                .setPositiveButton("Apagar", (dialog, which) -> {
                    deleteRecursively(getCacheDir());
                    File external = getExternalCacheDir();
                    if (external != null) deleteRecursively(external);
                    Toast.makeText(this, "Cache apagado.", Toast.LENGTH_SHORT).show();
                    show("settings");
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        // Mantém a pasta principal de cache e apaga somente o conteúdo.
        if (!file.equals(getCacheDir()) && !file.equals(getExternalCacheDir())) {
            try { file.delete(); } catch (Exception ignored) {}
        }
    }

    private void addPermissionCard(String title, String description, String permission) {
        LinearLayout card = lightCard();
        boolean granted = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
        card.addView(text(title, "#111111", 20, true));
        card.addView(text(description, "#666666", 16, false));
        card.addView(text(granted ? "Liberada" : "Não liberada", granted ? "#00897B" : "#D32F2F", 16, true));
        if (!granted) {
            Button button = button("Liberar pelo Android", false);
            button.setOnClickListener(v -> requestPermissions(new String[]{permission}, REQ_PERMISSION));
            card.addView(button);
        }
        content.addView(card);
    }

    private void showPermissions() {
        addLightHeader("Permissões do aparelho", "settings");
        LinearLayout intro = lightCard();
        intro.addView(text("Você escolhe cada acesso", "#111111", 20, true));
        intro.addView(text("O Via Láxia não pede tudo de uma vez ao abrir. Cada permissão só é pedida quando você usa a função: gravar, fazer live, ler QR, escolher da galeria, trocar a foto, encontrar pessoas na agenda ou receber avisos. Se negar, o aplicativo continua funcionando nas outras partes.", "#666666", 16, false));
        content.addView(intro);
        addAllPermissionCards();
        Button system = button("Abrir permissões no celular", false);
        system.setOnClickListener(v -> openSystemPermissions());
        content.addView(system);
    }

    private void openSystemPermissions() {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Abra Ajustes > Aplicativos > Via Láxia > Permissões.", Toast.LENGTH_LONG).show();
        }
    }

    private void addAllPermissionCards() {
        addPermissionCard("📷 Câmera", "Para gravar vídeos, fazer live e ler código QR. Pedida só ao gravar, entrar na live ou ler QR.", Manifest.permission.CAMERA);
        addPermissionCard("🎙 Microfone", "Para gravar o som dos vídeos e da live. Pedido só ao gravar ou entrar na live.", Manifest.permission.RECORD_AUDIO);
        addPermissionCard("📇 Agenda do celular", "Para encontrar pessoas e adicionar amigos. Pedida só ao tocar em encontrar pessoas na agenda. Os contatos ficam neste aparelho neste teste.", Manifest.permission.READ_CONTACTS);
        if (Build.VERSION.SDK_INT >= 33) {
            addPermissionCard("🎬 Vídeos da galeria", "Para escolher vídeo já gravado e publicar. Você também pode escolher um vídeo sem liberar tudo, pelo seletor do celular.", Manifest.permission.READ_MEDIA_VIDEO);
            addPermissionCard("🖼 Fotos da galeria", "Para trocar a foto do perfil. Você também pode escolher uma foto sem liberar tudo, pelo seletor do celular.", Manifest.permission.READ_MEDIA_IMAGES);
        } else {
            addPermissionCard("🖼 Galeria (fotos e vídeos)", "Para escolher vídeo já gravado, publicar e trocar a foto do perfil.", Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        addNotificationPermissionCard();
    }

    private void addNotificationPermissionCard() {
        if (Build.VERSION.SDK_INT >= 33) {
            addPermissionCard("🔔 Notificações", "Para avisar mensagens, novos seguidores, curtidas e comentários.", Manifest.permission.POST_NOTIFICATIONS);
        } else {
            LinearLayout card = lightCard();
            card.addView(text("🔔 Notificações", "#111111", 20, true));
            card.addView(text("Para avisar mensagens, novos seguidores, curtidas e comentários. Neste Android, os avisos são controlados nos Ajustes do celular.", "#666666", 16, false));
            card.addView(text("Liberada", "#00897B", 16, true));
            content.addView(card);
        }
    }

    private void showServer() {
        addLightHeader("Servidor / Firebase", "settings");
        boolean configured = FirebaseBackend.isConfigured(this);
        addText("Estado real do Via Láxia no Firebase, sem fingir sincronização.", "#666666", 16);

        LinearLayout status = lightCard();
        status.addView(text("Estado atual", "#111111", 20, true));
        status.addView(text(configured
                ? "✅ Conectado ao projeto " + FirebaseBackend.PROJECT_DISPLAY_NAME
                : "Firebase ainda não inicializou neste aparelho.", configured ? "#00897B" : "#B26A00", 17, true));
        status.addView(text("• Entrar com Google e link por e-mail: código pronto; liberar em Authentication > Método de login"
                + "\n• Conta antiga por e-mail/senha: continua acessível"
                + "\n• Banco de dados (Firestore): criado em modo de produção"
                + "\n• Regras de segurança do Firestore: publicadas pelo dono"
                + "\n• Armazenamento de vídeos (Storage): pendente, pede plano Blaze/faturamento"
                + "\n• Conta neste aparelho: " + (AccountSync.isSignedIn()
                        ? "conectada (" + AccountSync.currentEmail() + ")"
                        : "sem login"), "#333333", 16, false));
        content.addView(status);

        LinearLayout sync = lightCard();
        sync.addView(text("Conta e perfil", "#111111", 20, true));
        sync.addView(text("Entrar com Google ou link por e-mail não pede senha nova nem verificação facial. "
                + "Perfil público, dados privados e reserva do @ sincronizam no Firestore; "
                + "sem login ou sem internet, tudo continua neste aparelho.", "#666666", 16, false));
        content.addView(sync);
        Button login = button(AccountSync.isSignedIn() ? "Conta / sair" : "Entrar / Criar conta", true);
        login.setOnClickListener(v -> show("account_login"));
        content.addView(login);
        if (AccountSync.isSignedIn()) {
            Button syncNow = button("Sincronizar perfil agora", false);
            syncNow.setOnClickListener(v -> AccountSync.syncProfile(this, toastCallback()));
            content.addView(syncNow);
        }

        LinearLayout videos = lightCard();
        videos.addView(text("Vídeos de usuários", "#111111", 20, true));
        videos.addView(text(VideoStorageGateway.statusText()
                + "\n\nCaminho gratuito preparado: armazenamento com plano gratuito sem cartão + URL de upload assinada por servidor, "
                + "validando o login, sem segredo no aplicativo e com limite claro (não é ilimitado). "
                + "Vídeo novo entra para revisão antes de aparecer para outras pessoas.", "#666666", 16, false));
        content.addView(videos);

        LinearLayout next = lightCard();
        next.addView(text("Próximos passos", "#111111", 20, true));
        next.addView(text("1. Publicar firestore.rules no console do Firebase."
                + "\n2. Configurar o armazenamento gratuito de vídeos com URL assinada."
                + "\n3. Ligar publicação, curtidas, comentários, seguidores e mensagens reais."
                + "\n4. Moderação para aprovar vídeos e revisar denúncias antes de abrir para todo mundo.", "#666666", 16, false));
        content.addView(next);
    }

    private AccountSync.Callback toastCallback() {
        return new AccountSync.Callback() {
            @Override public void onSuccess(String message) {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
            @Override public void onError(String message) {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        };
    }


    // Tela inicial Entrar/Criar conta: fundo marrom escuro confortável,
    // sem branco forte nem vermelho/verde neon, para não cansar as vistas.
    private void addLoginHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(12), 0, dp(12));
        TextView back = text("←", "#D9C2A3", 34, false);
        back.setGravity(Gravity.CENTER);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        back.setOnClickListener(v -> show("settings"));
        header.addView(back);
        TextView titleView = text("Entrar / Criar conta", "#F5E9DC", 24, false);
        titleView.setGravity(Gravity.CENTER);
        titleView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        header.addView(titleView);
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        header.addView(spacer);
        content.addView(header);
        View divider = new View(this);
        divider.setBackgroundColor(Color.rgb(90, 61, 40));
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        content.addView(divider);
    }

    private LinearLayout loginCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_login_card);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(14), 0, 0);
        card.setLayoutParams(params);
        return card;
    }

    private EditText loginInput(String hint, String value) {
        EditText input = input(hint, value);
        input.setTextColor(Color.rgb(245, 233, 220));
        input.setHintTextColor(Color.rgb(201, 175, 150));
        input.setBackgroundResource(R.drawable.bg_login_input);
        return input;
    }

    private Button loginButton(String label, int background, String textColor) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(17);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(Color.parseColor(textColor));
        button.setBackgroundResource(background);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(58));
        params.setMargins(0, dp(14), 0, 0);
        button.setLayoutParams(params);
        return button;
    }

    private void showAccountLogin() {
        SharedPreferences prefs = VideoStore.prefs(this);
        if (AccountSync.hasRegisteredEmail()) {
            addLoginHeader();
            LinearLayout card = loginCard();
            card.addView(text("Conta conectada", "#F5E9DC", 20, true));
            card.addView(text(AccountSync.currentEmail()
                    + "\nSeu perfil e seus dados ficam nesta conta no Firebase. Sair ou desinstalar não apaga nada: entre com este e-mail para voltar.", "#D8C3B0", 16, false));
            content.addView(card);
            Button syncNow = loginButton("Sincronizar perfil agora", R.drawable.bg_button_light_blue, "#17384A");
            syncNow.setOnClickListener(v -> AccountSync.syncProfile(this, toastCallback()));
            content.addView(syncNow);
            Button load = loginButton("Baixar perfil da conta", R.drawable.bg_button_soft_sand, "#3A2417");
            load.setOnClickListener(v -> AccountSync.loadProfile(this, new AccountSync.Callback() {
                @Override public void onSuccess(String message) {
                    Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                    show("profile");
                }
                @Override public void onError(String message) {
                    Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }));
            content.addView(load);
            Button signOut = loginButton("Sair da conta", R.drawable.bg_button_soft_outline, "#F5E9DC");
            signOut.setOnClickListener(v -> {
                AccountSync.signOut();
                Toast.makeText(this, "Você saiu da conta. Entre de novo para continuar.", Toast.LENGTH_LONG).show();
                show("account_login");
            });
            content.addView(signOut);
            return;
        }

        // Tela de entrada limpa: capa, Termos/Política rigorosa, barra
        // "Adicione seu e-mail" e botão laranja Entrar com e-mail.
        // Sem barra inferior, sem @, sem senha de conta antiga nesta tela.
        ImageView cover = new ImageView(this);
        android.graphics.Bitmap coverBitmap = CoverImage.bitmap(this);
        if (coverBitmap != null) cover.setImageBitmap(coverBitmap);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams coverParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(210));
        coverParams.setMargins(0, dp(18), 0, 0);
        cover.setLayoutParams(coverParams);
        content.addView(cover);

        AccountSync.Callback afterAuth = new AccountSync.Callback() {
            @Override public void onSuccess(String message) {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                SharedPreferences authPrefs = VideoStore.prefs(MainActivity.this);
                authPrefs.edit().putBoolean("profile_pending_new_account", false).apply();
                AccountSync.prepareLocalProfileForUid(
                        MainActivity.this, AccountSync.currentUid());
                SharedPreferences.Editor prefill = authPrefs.edit();
                if (!AccountSync.currentEmail().isEmpty()) {
                    prefill.putString("profile_email", AccountSync.currentEmail());
                }
                if (authPrefs.getString("profile_name", "").trim().isEmpty()
                        && !AccountSync.currentDisplayName().trim().isEmpty()) {
                    prefill.putString("profile_name", AccountSync.currentDisplayName().trim());
                }
                prefill.apply();
                ownProfileSyncTried = false;
                AccountSync.loadProfile(MainActivity.this, new AccountSync.Callback() {
                    @Override public void onSuccess(String syncMessage) {
                        autoSyncProfile(true);
                        startFollowersListener();
                        startUnreadListener();
                        startLikesListener();
        startCommentsListener();
                        show("home");
                    }
                    @Override public void onError(String syncMessage) {
                        Toast.makeText(MainActivity.this, syncMessage, Toast.LENGTH_LONG).show();
                        autoSyncProfile(false);
                        startFollowersListener();
                        startUnreadListener();
                        startLikesListener();
        startCommentsListener();
                        show("home");
                    }
                });
            }
            @Override public void onError(String message) {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        };

        LinearLayout welcome = loginCard();
        welcome.addView(text("Seja bem-vindo ao Via Láxia! 💛\n\nAqui é uma plataforma de respeito, para todas as idades, feita para você crescer, mostrar seu talento e construir sua audiência com responsabilidade. Com dedicação e conteúdo bom, você pode abrir portas para ganhar dinheiro, fama e publicidade — sem promessa de ganho garantido: o resultado depende do seu trabalho, da sua constância e do respeito às regras.\n\nViu conteúdo abusivo ou proibido? Denuncie pelos três pontinhos ou pelo triângulo Denúncia: a moderação remove e pune.\n\nA equipe do Via Láxia agradece a sua presença. Boa sorte e boas publicações!", "#F5E9DC", 16, false));
        content.addView(welcome);

        CheckBox termsAccept = new CheckBox(this);
        termsAccept.setText("Li e aceito os Termos de licença e a Política de privacidade rigorosa");
        termsAccept.setTextColor(Color.rgb(245, 233, 220));
        termsAccept.setTextSize(15);
        termsAccept.setChecked(prefs.getLong("terms_accepted_at", 0L) > 0L);
        LinearLayout.LayoutParams termsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        termsParams.setMargins(0, dp(18), 0, 0);
        termsAccept.setLayoutParams(termsParams);
        content.addView(termsAccept);
        TextView termsLink = text("Ver Termos e Política rigorosa", "#F5A623", 15, true);
        termsLink.setPadding(dp(8), dp(6), dp(8), dp(6));
        termsLink.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Termos e Política do Via Láxia")
                .setMessage(ModerationStore.TERMS_TEXT)
                .setPositiveButton("Fechar", null)
                .show());
        content.addView(termsLink);

        EditText emailInput = loginInput("Adicione seu e-mail", prefs.getString("profile_email", ""));
        emailInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        content.addView(emailInput);

        Button enterEmail = loginButton("Entrar com e-mail",
                R.drawable.bg_button_orange, "#FFFFFF");
        enterEmail.setOnClickListener(v -> {
            if (!termsAccept.isChecked()) {
                Toast.makeText(this, "Para entrar, aceite os Termos e a Política rigorosa.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            String email = clean(emailInput, "");
            if (email.isEmpty() || !email.contains("@")) {
                Toast.makeText(this, "Adicione seu e-mail para entrar.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            prefs.edit()
                    .putBoolean("profile_pending_new_account", false)
                    .putLong("terms_accepted_at", System.currentTimeMillis())
                    .putString("profile_email", email)
                    .apply();
            // Segurança: só digitar o e-mail não libera a conta de outra
            // pessoa. O link enviado ao e-mail confirma que ele é seu;
            // depois, dentro do aplicativo, você completa o perfil e cria
            // a senha de confirmação da conta.
            AccountSync.sendEmailSignInLink(this, email, toastCallback());
        });
        content.addView(enterEmail);
        TextView safety = text("Enviamos um link para o seu e-mail. Toque no link "
                + "azul para confirmar que o e-mail é seu e entrar. Se abrir o "
                + "navegador, copie o link e cole no botão abaixo. Dentro do "
                + "aplicativo você coloca nome, idade e apelido.",
                "#D8C3B0", 14, false);
        safety.setPadding(dp(4), dp(10), dp(4), 0);
        content.addView(safety);

        // Se o link azul do e-mail abrir o navegador/Firebase em vez do
        // aplicativo, a pessoa copia o link e cola aqui dentro. O link
        // nunca deve ser mandado no chat para ninguém.
        Button pasteLink = loginButton("Colar link do e-mail e entrar",
                R.drawable.bg_button_soft_outline, "#F5E9DC");
        pasteLink.setOnClickListener(v -> {
            if (!termsAccept.isChecked()) {
                Toast.makeText(this, "Para entrar, aceite os Termos e a Política rigorosa.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            EditText linkInput = new EditText(this);
            linkInput.setHint("Cole aqui o link azul do e-mail");
            linkInput.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_VARIATION_URI);
            try {
                ClipboardManager clipboard =
                        (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (clipboard != null && clipboard.hasPrimaryClip()
                        && clipboard.getPrimaryClip() != null
                        && clipboard.getPrimaryClip().getItemCount() > 0) {
                    CharSequence copied = clipboard.getPrimaryClip()
                            .getItemAt(0).coerceToText(this);
                    if (copied != null && AccountSync.isEmailSignInLink(copied.toString())) {
                        linkInput.setText(copied.toString().trim());
                    }
                }
            } catch (Exception ignored) {
            }
            new AlertDialog.Builder(this)
                    .setTitle("Colar link do e-mail")
                    .setMessage("No e-mail, segure o link azul e toque em Copiar. "
                            + "Volte aqui, cole o link e toque em Entrar. "
                            + "Não mande esse link para ninguém no chat.")
                    .setView(linkInput)
                    .setPositiveButton("Entrar", (d, w) -> {
                        prefs.edit()
                                .putLong("terms_accepted_at", System.currentTimeMillis())
                                .putString("profile_email", clean(emailInput, ""))
                                .apply();
                        handleEmailLink(linkInput.getText().toString(),
                                clean(emailInput, ""));
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
        });
        content.addView(pasteLink);
        TextView pasteHelp = text("O link abriu o navegador? Segure o link azul "
                + "no e-mail, copie, volte ao Via Láxia e toque no botão acima.",
                "#D8C3B0", 14, false);
        pasteHelp.setPadding(dp(4), dp(10), dp(4), 0);
        content.addView(pasteHelp);

        // Ajuda discreta para quem já tinha conta: Google ou senha antiga
        // não ficam na tela inicial, mas ninguém fica trancado fora.
        TextView help = text("Problemas para entrar?", "#A9D6E8", 15, true);
        help.setGravity(Gravity.CENTER);
        help.setPadding(dp(8), dp(18), dp(8), dp(6));
        help.setOnClickListener(v -> {
            if (!termsAccept.isChecked()) {
                Toast.makeText(this, "Para entrar, aceite os Termos e a Política rigorosa.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle("Problemas para entrar?")
                    .setItems(new CharSequence[]{"Entrar com conta Google",
                            "Entrar com senha da conta antiga",
                            "Esqueci minha senha",
                            "Registrar este e-mail com senha"}, (dialog, which) -> {
                        prefs.edit()
                                .putLong("terms_accepted_at", System.currentTimeMillis())
                                .apply();
                        if (which == 0) {
                            AccountSync.signInWithGoogle(this, afterAuth);
                        } else if (which == 2) {
                            AccountSync.sendPasswordReset(
                                    clean(emailInput, ""), toastCallback());
                        } else if (which == 3) {
                            EditText passwordInput = new EditText(this);
                            passwordInput.setHint("Crie uma senha (6 ou mais caracteres)");
                            passwordInput.setInputType(InputType.TYPE_CLASS_TEXT
                                    | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                            new AlertDialog.Builder(this)
                                    .setTitle("Registrar e-mail")
                                    .setMessage("O e-mail da barra acima registra "
                                            + "esta conta no Firebase, sem apagar "
                                            + "nada do que você já postou.")
                                    .setView(passwordInput)
                                    .setPositiveButton("Registrar", (d, w) -> {
                                        String email = clean(emailInput, "");
                                        String password = passwordInput.getText().toString();
                                        if (email.isEmpty() || !email.contains("@")
                                                || password.length() < 6) {
                                            Toast.makeText(this,
                                                    "Escreva o e-mail e uma senha de 6 ou mais caracteres.",
                                                    Toast.LENGTH_LONG).show();
                                            return;
                                        }
                                        prefs.edit().putString("profile_email", email).apply();
                                        AccountSync.createAccount(email, password, afterAuth);
                                    })
                                    .setNegativeButton("Cancelar", null)
                                    .show();
                        } else {
                            EditText passwordInput = new EditText(this);
                            passwordInput.setHint("Senha da conta antiga");
                            passwordInput.setInputType(InputType.TYPE_CLASS_TEXT
                                    | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                            new AlertDialog.Builder(this)
                                    .setTitle("Conta antiga")
                                    .setMessage("Use o e-mail da barra acima e sua senha.")
                                    .setView(passwordInput)
                                    .setPositiveButton("Entrar", (d, w) -> {
                                        String email = clean(emailInput, "");
                                        String password = passwordInput.getText().toString();
                                        if (email.isEmpty() || password.isEmpty()) {
                                            Toast.makeText(this,
                                                    "Escreva e-mail e senha para entrar.",
                                                    Toast.LENGTH_LONG).show();
                                            return;
                                        }
                                        AccountSync.signIn(email, password, afterAuth);
                                    })
                                    .setNegativeButton("Cancelar", null)
                                    .show();
                        }
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
        });
        content.addView(help);
        TextView version = text("Via Lacta 0.35.0 (teste)", "#8E8E99", 13, false);
        version.setGravity(Gravity.CENTER);
        version.setPadding(0, dp(10), 0, dp(18));
        content.addView(version);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FACE_VERIFICATION) {
            faceVerificationOpen = false;
            if (resultCode == RESULT_OK) {
                facePendingContinuedUid = AccountSync.currentUid();
            }
            autoSyncProfile(false);
            show("home");
            return;
        }
        if (requestCode == REQ_SEARCH_VOICE) {
            stopVoiceSearchAnimator();
            String spoken = "";
            if (resultCode == RESULT_OK && data != null) {
                java.util.ArrayList<String> results = data.getStringArrayListExtra(
                        RecognizerIntent.EXTRA_RESULTS);
                if (results != null && !results.isEmpty()) {
                    spoken = results.get(0) == null ? "" : results.get(0).trim();
                }
            }
            if (spoken.isEmpty()) {
                Toast.makeText(this, "Não ouvi nada. Toque na lupa 🔍 e "
                        + "tente falar de novo.", Toast.LENGTH_LONG).show();
                showSearch();
                return;
            }
            // A fala vira texto na barra e pesquisa com a lupa rodando.
            pendingVoiceSearch = spoken;
            runSearch(spoken);
            return;
        }
        if (requestCode == REQ_CHAT_VOICE) {
            String spoken = "";
            if (resultCode == RESULT_OK && data != null) {
                java.util.ArrayList<String> results = data.getStringArrayListExtra(
                        RecognizerIntent.EXTRA_RESULTS);
                if (results != null && !results.isEmpty()) {
                    spoken = results.get(0) == null ? "" : results.get(0).trim();
                }
            }
            if (!spoken.isEmpty() && chatVoiceInput != null) {
                String current = chatVoiceInput.getText().toString();
                chatVoiceInput.setText(current.isEmpty() ? spoken : current + " " + spoken);
                chatVoiceInput.setSelection(chatVoiceInput.getText().length());
            } else if (spoken.isEmpty()) {
                Toast.makeText(this, "Não ouvi nada. Toque no microfone e fale de novo.",
                        Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (requestCode == REQ_SUPPORT_PHOTO_CAMERA) {
            String uid = supportPhotoPendingUid;
            supportPhotoPendingUid = "";
            if (uid == null || uid.isEmpty()) {
                uid = VideoStore.prefs(this).getString(
                        "support_photo_pending_uid", "");
            }
            VideoStore.prefs(this).edit()
                    .remove("support_photo_pending_uid").apply();
            if (uid == null || uid.isEmpty()) {
                uid = AccountSync.currentUid();
            }
            if (resultCode != RESULT_OK) {
                Toast.makeText(this, "Foto cancelada. Nada foi "
                        + "enviado.", Toast.LENGTH_SHORT).show();
                if ("support".equals(section)) show("support");
                return;
            }
            Bitmap photo = null;
            if (data != null && data.getExtras() != null) {
                Object raw = data.getExtras().get("data");
                if (raw instanceof Bitmap) photo = (Bitmap) raw;
            }
            if (photo == null) {
                Toast.makeText(this, "Não consegui pegar a foto "
                        + "da câmera. Tente de novo ou use a "
                        + "galeria 🖼.", Toast.LENGTH_LONG).show();
                if ("support".equals(section)) show("support");
            } else {
                if ("support".equals(section)) show("support");
                final String photoUid = uid;
                final Bitmap captured = photo;
                // Resultado chega antes do onResume, que
                // reconstrói a tela: confirma depois dele.
                handler.postDelayed(() ->
                        confirmSupportPhoto(photoUid, captured, true),
                        700);
            }
            return;
        }
        if (requestCode == REQ_SUPPORT_GALLERY) {
            String uid = supportGalleryPendingUid;
            supportGalleryPendingUid = "";
            if (uid == null || uid.isEmpty()) {
                uid = VideoStore.prefs(this).getString(
                        "support_gallery_pending_uid", "");
            }
            VideoStore.prefs(this).edit()
                    .remove("support_gallery_pending_uid").apply();
            if (uid == null || uid.isEmpty()) {
                uid = AccountSync.currentUid();
            }
            if (resultCode != RESULT_OK || data == null
                    || data.getData() == null) {
                Toast.makeText(this, "Nenhuma foto escolhida. "
                        + "Nada foi enviado.",
                        Toast.LENGTH_SHORT).show();
                if ("support".equals(section)) show("support");
                return;
            }
            if ("support".equals(section)) show("support");
            handleSupportGalleryPhoto(uid, data.getData());
            return;
        }
        if (requestCode == REQ_CHAT_CAMERA && resultCode == RESULT_OK) {
            Bitmap photo = null;
            if (data != null && data.getExtras() != null) {
                Object raw = data.getExtras().get("data");
                if (raw instanceof Bitmap) photo = (Bitmap) raw;
            }
            if (photo == null) {
                Toast.makeText(this, "Não consegui pegar a foto da "
                        + "câmera. Tente de novo.",
                        Toast.LENGTH_LONG).show();
            } else {
                sendChatMedia(null, photo);
            }
            return;
        }
        if (requestCode == REQ_CHAT_GALLERY && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            sendChatMedia(data.getData(), null);
            return;
        }
        if (requestCode == REQ_PHOTO && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
            VideoStore.prefs(this).edit().putString("profile_photo", uri.toString()).apply();
            Toast.makeText(this, "Foto do perfil salva.", Toast.LENGTH_SHORT).show();
            show(localProfileReady() ? "profile" : "complete_profile");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == REQ_CONTACTS) {
            if (granted) {
                showAgendaContacts = true;
                show("friends");
            } else {
                Toast.makeText(this, "Sem acesso à agenda, você ainda pode convidar pelo WhatsApp ou procurar pelo @.", Toast.LENGTH_LONG).show();
                show("friends");
            }
        } else if (requestCode == REQ_QR_CAMERA) {
            Toast.makeText(this, granted
                    ? "Câmera liberada. O leitor de QR liga junto com o servidor."
                    : "Sem câmera, o restante do Via Láxia continua funcionando.", Toast.LENGTH_LONG).show();
            show("qr");
        } else if (requestCode == REQ_AUDIO) {
            if (!granted) Toast.makeText(this, "Sem permissão de áudio, o Player não lista as músicas do aparelho.", Toast.LENGTH_LONG).show();
            show("player");
        } else if (requestCode == REQ_NOTIFICATIONS) {
            if (granted) {
                recreate();
            } else {
                showNotificationGate();
            }
        } else if (requestCode == REQ_CHAT_MIC) {
            Toast.makeText(this, granted
                    ? "Microfone liberado. Segure o microfone verde para gravar."
                    : "Sem microfone, não dá para gravar áudio.",
                    Toast.LENGTH_LONG).show();
        } else if (requestCode == REQ_SUPPORT_CAMERA) {
            if (granted && !supportPhotoPendingUid.isEmpty()) {
                String uid = supportPhotoPendingUid;
                supportPhotoPendingUid = "";
                launchSupportSystemCamera(uid);
            } else {
                supportPhotoPendingUid = "";
                Toast.makeText(this, "Sem câmera, nenhuma foto foi "
                        + "tirada. Você pode escrever sua mensagem "
                        + "no suporte.",
                        Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_SUPPORT_MIC) {
            if (granted && !supportAudioPendingUid.isEmpty()
                    && supportStatusView != null) {
                String uid = supportAudioPendingUid;
                supportAudioPendingUid = "";
                startSupportRecording(uid, supportStatusView);
            } else {
                supportAudioPendingUid = "";
                Toast.makeText(this, "Sem microfone, não dá para "
                        + "gravar áudio. Você pode escrever ou "
                        + "tirar foto no suporte.",
                        Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_PERMISSION) {
            if (!granted) Toast.makeText(this, "Permissão não liberada. O Via Láxia continua funcionando nas outras partes.", Toast.LENGTH_LONG).show();
            show(section);
        }
    }

    // 0.47.61 (ANR): foto de perfil fora da tela principal,
    // tamanho reduzido (setImageURI decodificava foto inteira
    // na thread da interface a cada abertura de perfil).
    private void loadPhotoAsync(ImageView image, String uriText) {
        if (uriText == null || uriText.isEmpty()) return;
        THUMB_EXECUTOR.execute(() -> {
            try {
                java.io.InputStream in = getContentResolver()
                        .openInputStream(Uri.parse(uriText));
                if (in == null) return;
                java.io.ByteArrayOutputStream bytes =
                        new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    bytes.write(buffer, 0, read);
                }
                in.close();
                Bitmap bitmap = decodeSampledBytes(
                        bytes.toByteArray(), 360);
                if (bitmap != null) {
                    runOnUiThread(() -> {
                        if (image.getParent() != null) {
                            image.setImageBitmap(bitmap);
                        }
                    });
                }
            } catch (Exception ignored) { }
        });
    }

    private static final java.util.Set<String> LOCAL_THUMB_IN_FLIGHT =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    private void loadThumbnail(ImageView image, Uri uri) {
        // 0.47.65 (ANR perfil): frame local em resolucao cheia,
        // sem cache e repetido a cada rebuild da grade, retinha
        // varios MB por celula e enfileirava retrievers sem teto.
        String uriText = uri == null ? "" : uri.toString();
        if (uriText.isEmpty() || uriText.startsWith("http://")
                || uriText.startsWith("https://")) return;
        String cacheKey = "local:" + uriText;
        image.setTag(cacheKey);
        Bitmap cached;
        synchronized (thumbCache) {
            cached = thumbCache.get(cacheKey);
        }
        if (cached != null) {
            image.setImageBitmap(cached);
            return;
        }
        if (!LOCAL_THUMB_IN_FLIGHT.add(cacheKey)) return;
        THUMB_EXECUTOR.execute(() -> {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                if (image.getParent() == null
                        || !cacheKey.equals(image.getTag())) return;
                retriever.setDataSource(this, uri);
                Bitmap bitmap;
                if (Build.VERSION.SDK_INT >= 27) {
                    bitmap = retriever.getScaledFrameAtTime(
                            1_000_000,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            360, 570);
                } else {
                    Bitmap full = retriever.getFrameAtTime(
                            1_000_000,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    bitmap = full == null ? null
                            : Bitmap.createScaledBitmap(full, 360, 570, true);
                    if (full != null && bitmap != full) full.recycle();
                }
                if (bitmap == null) return;
                synchronized (thumbCache) {
                    thumbCache.put(cacheKey, bitmap);
                    trimThumbCacheLocked();
                }
                runOnUiThread(() -> {
                    if (image.getParent() != null
                            && cacheKey.equals(image.getTag())) {
                        image.setImageBitmap(bitmap);
                    }
                });
            } catch (Exception ignored) {
            } finally {
                LOCAL_THUMB_IN_FLIGHT.remove(cacheKey);
                try { retriever.release(); } catch (Exception ignored) {}
            }
        });
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(14), 0, 0);
        card.setLayoutParams(params);
        return card;
    }

    private void addTitle(String value) {
        TextView title = text(value, "#FFFFFF", 28, true);
        title.setPadding(0, dp(18), 0, dp(4));
        content.addView(title);
    }

    private void addSectionTitle(String value) {
        TextView title = text(value, "#FFFFFF", 22, true);
        title.setPadding(0, dp(24), 0, dp(8));
        content.addView(title);
    }

    private void addText(String value, String color, int size) {
        content.addView(text(value, color, size, false));
    }

    private TextView text(String value, String color, int size, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(Color.parseColor(color));
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setLineSpacing(0, 1.12f);
        return view;
    }

    private EditText input(String hint, String value) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setText(value);
        input.setSingleLine(true);
        input.setTextColor(Color.rgb(17, 17, 24));
        input.setHintTextColor(Color.rgb(119, 119, 119));
        input.setBackgroundResource(R.drawable.bg_input);
        input.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(10), 0, 0);
        input.setLayoutParams(params);
        return input;
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(17);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(primary ? Color.WHITE : Color.rgb(6, 35, 31));
        button.setBackgroundResource(primary ? R.drawable.bg_button_red : R.drawable.bg_button_aqua);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(58));
        params.setMargins(0, dp(14), 0, 0);
        button.setLayoutParams(params);
        return button;
    }

    private String clean(EditText input, String fallback) {
        String value = input.getText().toString().trim();
        return value.isEmpty() ? fallback : value;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
