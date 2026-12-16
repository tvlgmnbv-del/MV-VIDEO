package com.mvvideo.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Busca do Via Láxia em duas pistas que aprende (0.47.32).
 *
 * Quem busca é a nossa plataforma: o usuário nunca sai para fora e
 * nunca vê a fonte. O resultado aparece dentro do aplicativo.
 *
 * Pista 1 (imediata): compartimento local (catálogo embutido de
 * 1.885 vídeos + cache do aparelho) e Firebase. Pesquisou, já
 * entrega o que nós temos para assistir sem esperar.
 *
 * Pista 2 (por trás, até ~25 segundos): enquanto o usuário vê os
 * resultados da pista 1, a plataforma busca fora — YouTube Data
 * API quando a chave restrita ao aplicativo estiver ligada na
 * compilação, e Wikimedia Commons (fonte livre, sem chave) — traz
 * os melhores resultados e completa a lista conforme chegam, sem
 * travar a tela e sem pesquisa vazia.
 *
 * Aprendizado: cada vídeo trazido de fora fica VINCULADO na nossa
 * plataforma. Os metadados são registrados no Firestore
 * (videos/yt_<id> ou videos/wm_<hash>) com autor real, título,
 * incorporação/playback, miniatura, duração, categoria da busca,
 * randomOrder e seedBatch de busca, depois do filtro de
 * moderação. Arquivo protegido por direitos autorais NÃO é
 * baixado nem re-hospedado: guarda-se metadado + incorporação.
 * Fonte livre com licença que permite (Wikimedia CC/PD) pode ter
 * download liberado. Na próxima pesquisa igual, o vídeo já está
 * aqui dentro e aparece na pista 1.
 *
 * Regras atuais do Firestore: criar vídeo exige dono = usuário
 * logado (a identidade anônima do aparelho serve), status
 * pending_review e storagePath videos/<uid>/...; vídeo público em
 * análise já é listável e, após 60 s sem bloqueio, pode virar
 * approved. Por isso o registro nasce pending_review — sem
 * afrouxar nenhuma regra.
 */
final class VideoSearch {

    interface Callback {
        void onResult(List<VideoStore.VideoItem> videos);
        void onError(String message);
    }

    private static final String TAG = "VideoSearch";
    private static final long CACHE_TTL_MS = 30 * 60 * 1000L;
    private static final int CACHE_MAX = 20;
    private static final int MAX_EXTERNAL = 10;
    // Orçamento da pista externa (pedido do Marco): ~25 segundos.
    private static final long EXTERNAL_BUDGET_MS = 25_000L;
    private static final int CONNECT_TIMEOUT_MS = 5_000;
    private static final int READ_TIMEOUT_MS = 10_000;

    private static final LinkedHashMap<String, CachedResult> CACHE =
            new LinkedHashMap<>();
    // Vídeos já registrados nesta sessão: não gravar de novo.
    private static final Set<String> REGISTERED = new HashSet<>();

    private static final class CachedResult {
        final List<VideoStore.VideoItem> videos;
        final long at;

        CachedResult(List<VideoStore.VideoItem> videos, long at) {
            this.videos = videos;
            this.at = at;
        }
    }

    private static final class Scored {
        final VideoStore.VideoItem video;
        final int score;

        Scored(VideoStore.VideoItem video, int score) {
            this.video = video;
            this.score = score;
        }
    }

    private VideoSearch() {}

    static void searchVideos(Context context, String rawQuery,
                             Callback callback) {
        String normalized = QueryInterpreter.normalize(rawQuery);
        if (normalized.isEmpty()) {
            callback.onResult(new ArrayList<>());
            return;
        }
        CachedResult cached;
        synchronized (CACHE) {
            cached = CACHE.get(normalized);
        }
        if (cached != null
                && System.currentTimeMillis() - cached.at < CACHE_TTL_MS
                && !cached.videos.isEmpty()) {
            // Pesquisa repetida: responde do cache, sem gastar cota.
            callback.onResult(new ArrayList<>(cached.videos));
            return;
        }
        final long startMs = SystemClock.elapsedRealtime();
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final List<VideoStore.VideoItem> merged = new ArrayList<>();
        final Set<String> seen = new HashSet<>();
        final AtomicBoolean deliveredSomething = new AtomicBoolean(false);

        // Entrega progressiva: pista 1 primeiro, depois cada
        // complemento (Firebase, fonte externa) conforme chega.
        java.util.function.Consumer<List<VideoStore.VideoItem>> deliver =
                videos -> mainHandler.post(() -> {
                    boolean changed = false;
                    for (VideoStore.VideoItem v : videos) {
                        if (v != null && seen.add(v.id)) {
                            merged.add(v);
                            changed = true;
                        }
                    }
                    if (changed || !deliveredSomething.get()) {
                        deliveredSomething.set(true);
                        putCache(normalized, merged);
                        callback.onResult(new ArrayList<>(merged));
                    }
                });

        // Pista 1 imediata: compartimento local, sem esperar rede.
        new Thread(() -> {
            try {
                List<VideoStore.VideoItem> local = filterAndScore(
                        RemoteVideos.loadFeedCache(context), normalized);
                deliver.accept(local);
            } catch (Exception ignored) {
                deliver.accept(new ArrayList<>());
            }
        }).start();

        // Pista 1 no Firebase: o que já foi registrado/aprendido.
        RemoteVideos.fetchApproved(new RemoteVideos.FetchCallback() {
            @Override public void onResult(
                    List<VideoStore.VideoItem> videos) {
                deliver.accept(filterAndScore(videos, normalized));
            }

            @Override public void onError(String message) {
                // Sem Firebase agora, a pista externa continua.
            }
        });

        // Pista 2 por trás: busca fora em até ~25 s, registra o que
        // trouxer e completa a lista sem travar a tela.
        new Thread(() -> {
            List<VideoStore.VideoItem> external = new ArrayList<>();
            try {
                String apiKey = BuildConfig.YOUTUBE_API_KEY;
                if (apiKey != null && !apiKey.isEmpty()) {
                    external.addAll(fetchYoutube(normalized, apiKey,
                            startMs));
                }
                if (external.size() < 4
                        && SystemClock.elapsedRealtime() - startMs
                                < EXTERNAL_BUDGET_MS - 3_000L) {
                    external.addAll(fetchWikimedia(normalized, startMs));
                }
            } catch (Exception e) {
                Log.w(TAG, "Pista externa falhou: " + e.getMessage());
            }
            List<VideoStore.VideoItem> clean = new ArrayList<>();
            for (VideoStore.VideoItem v : external) {
                if (ModerationStore.containsProhibitedText(
                        v.title, v.caption, v.ownerName)) {
                    continue;
                }
                clean.add(v);
            }
            if (!clean.isEmpty()) {
                deliver.accept(clean);
                registerLearned(context, normalized, clean);
            }
        }).start();
    }

    private static List<VideoStore.VideoItem> filterAndScore(
            List<VideoStore.VideoItem> videos, String normalizedQuery) {
        List<String> terms = QueryInterpreter.expand(normalizedQuery);
        List<Scored> scored = new ArrayList<>();
        for (VideoStore.VideoItem video : videos) {
            if (video.durationSeconds > 60) continue;
            if (ModerationStore.isRemovedStatus(video.status)) continue;
            String haystack = PublicProfileSearch.searchKey(
                    safeText(video.title) + " " + safeText(video.caption)
                    + " " + safeText(video.ownerName) + " "
                    + safeText(video.category) + " "
                    + safeText(video.ownerUsername));
            int score = 0;
            if (haystack.contains(normalizedQuery)) {
                score = 2;
            } else {
                for (String term : terms) {
                    if (!term.equals(normalizedQuery)
                            && haystack.contains(term)) {
                        score = 1;
                        break;
                    }
                }
            }
            if (score > 0) scored.add(new Scored(video, score));
        }
        Collections.sort(scored, (a, b) -> {
            int byScore = Integer.compare(b.score, a.score);
            return byScore != 0 ? byScore
                    : Long.compare(b.video.createdAt, a.video.createdAt);
        });
        List<VideoStore.VideoItem> out = new ArrayList<>();
        for (Scored item : scored) out.add(item.video);
        return out;
    }

    private static String safeText(String value) {
        return value == null ? "" : value;
    }

    private static String truncate(String value, int max) {
        String v = safeText(value).trim();
        return v.length() <= max ? v : v.substring(0, max);
    }

    private static void putCache(String key,
                                 List<VideoStore.VideoItem> videos) {
        synchronized (CACHE) {
            CACHE.put(key, new CachedResult(new ArrayList<>(videos),
                    System.currentTimeMillis()));
            while (CACHE.size() > CACHE_MAX) {
                String oldest = CACHE.keySet().iterator().next();
                CACHE.remove(oldest);
            }
        }
    }

    // ---- Aprendizado: registrar no Firestore para o futuro ----

    private static void registerLearned(Context context, String query,
                                        List<VideoStore.VideoItem> videos) {
        AccountSync.ensureAnonymousIdentity(new AccountSync.Callback() {
            @Override public void onSuccess(String message) {
                String uid = AccountSync.currentUid();
                if (uid.isEmpty()) return;
                for (VideoStore.VideoItem v : videos) {
                    synchronized (REGISTERED) {
                        if (!REGISTERED.add(v.id)) continue;
                    }
                    registerOne(uid, query, v);
                }
            }

            @Override public void onError(String message) {
                // Sem identidade agora: o vídeo já foi mostrado; o
                // registro tenta de novo numa próxima pesquisa.
            }
        });
    }

    private static void registerOne(String uid, String query,
                                    VideoStore.VideoItem v) {
        try {
            FirebaseBackend.videoDocument(v.id).get()
                    .addOnSuccessListener(existing -> {
                        if (existing.exists()) return; // já vinculado
                        Map<String, Object> data = new HashMap<>();
                        data.put("ownerUid", uid);
                        data.put("ownerName", truncate(
                                v.ownerName.isEmpty()
                                        ? "Criador Via Láxia"
                                        : v.ownerName, 80));
                        data.put("ownerUsername", "");
                        data.put("title", truncate(
                                v.title.isEmpty() ? query : v.title, 160));
                        data.put("searchTitle",
                                PublicProfileSearch.searchKey(
                                        truncate(v.title, 160)));
                        data.put("caption", truncate(
                                "Encontrado na busca do Via Láxia: "
                                        + query, 1000));
                        data.put("category", truncate(query, 60));
                        data.put("storagePath",
                                "videos/" + uid + "/" + v.id
                                        + "/video.mp4");
                        data.put("storageStatus", "pending_storage");
                        boolean embed = v.uri != null && v.uri.contains(
                                "youtube.com/embed/");
                        data.put("playbackUrl",
                                embed ? "" : safeText(v.uri));
                        data.put("embedUrl",
                                embed ? safeText(v.uri) : "");
                        data.put("thumbnailUrl",
                                safeText(v.thumbnailUrl));
                        data.put("visibility", "public");
                        data.put("allowDownload", v.allowDownload);
                        data.put("generatedByAi", false);
                        data.put("status", "pending_review");
                        data.put("likeCount", 0);
                        data.put("commentCount", 0);
                        data.put("viewCount", 0);
                        data.put("durationSeconds",
                                (int) Math.max(0, v.durationSeconds));
                        data.put("isShort", v.durationSeconds > 0
                                && v.durationSeconds <= 60);
                        data.put("seedBatch", "busca");
                        data.put("randomOrder", Math.random());
                        data.put("coverIcon", "▶");
                        data.put("coverColor", 0xFF263238);
                        data.put("createdAt",
                                com.google.firebase.firestore.FieldValue
                                        .serverTimestamp());
                        data.put("updatedAt",
                                com.google.firebase.firestore.FieldValue
                                        .serverTimestamp());
                        FirebaseBackend.videoDocument(v.id).set(data)
                                .addOnFailureListener(e -> {
                                    synchronized (REGISTERED) {
                                        REGISTERED.remove(v.id);
                                    }
                                    Log.w(TAG, "Registro da busca "
                                            + "recusado: "
                                            + e.getMessage());
                                });
                    })
                    .addOnFailureListener(e -> {
                        synchronized (REGISTERED) {
                            REGISTERED.remove(v.id);
                        }
                    });
        } catch (Exception ignored) {
        }
    }

    // ---- Pista externa: YouTube Data API (chave restrita) ----

    private static List<VideoStore.VideoItem> fetchYoutube(
            String query, String apiKey, long startMs) {
        List<VideoStore.VideoItem> out = new ArrayList<>();
        try {
            String searchUrl = "https://www.googleapis.com/youtube/v3/search"
                    + "?part=snippet&type=video&videoDuration=short"
                    + "&maxResults=" + MAX_EXTERNAL
                    + "&order=relevance&safeSearch=strict&q="
                    + URLEncoder.encode(query, "UTF-8")
                    + "&key=" + URLEncoder.encode(apiKey, "UTF-8");
            JSONObject search = new JSONObject(httpGet(searchUrl));
            JSONArray items = search.optJSONArray("items");
            if (items == null) return out;
            List<String> ids = new ArrayList<>();
            Map<String, JSONObject> snippets = new LinkedHashMap<>();
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;
                JSONObject id = item.optJSONObject("id");
                JSONObject snippet = item.optJSONObject("snippet");
                if (id == null || snippet == null) continue;
                String videoId = id.optString("videoId", "");
                if (videoId.isEmpty()) continue;
                ids.add(videoId);
                snippets.put(videoId, snippet);
            }
            if (ids.isEmpty()
                    || SystemClock.elapsedRealtime() - startMs
                            > EXTERNAL_BUDGET_MS - 2_000L) {
                return out;
            }
            String detailsUrl =
                    "https://www.googleapis.com/youtube/v3/videos"
                    + "?part=contentDetails&id="
                    + URLEncoder.encode(joinIds(ids), "UTF-8")
                    + "&key=" + URLEncoder.encode(apiKey, "UTF-8");
            JSONObject details = new JSONObject(httpGet(detailsUrl));
            Map<String, Long> durations = new LinkedHashMap<>();
            JSONArray detailItems = details.optJSONArray("items");
            if (detailItems != null) {
                for (int i = 0; i < detailItems.length(); i++) {
                    JSONObject item = detailItems.optJSONObject(i);
                    if (item == null) continue;
                    JSONObject content =
                            item.optJSONObject("contentDetails");
                    if (content == null) continue;
                    durations.put(item.optString("id", ""),
                            parseIso8601Seconds(
                                    content.optString("duration", "")));
                }
            }
            for (String videoId : ids) {
                long seconds = durations.containsKey(videoId)
                        ? durations.get(videoId) : -1;
                if (seconds > 60) continue;
                JSONObject snippet = snippets.get(videoId);
                if (snippet == null) continue;
                String title = snippet.optString("title", "Vídeo");
                String channel =
                        snippet.optString("channelTitle", "Criador");
                long publishedAt = parsePublishedAt(
                        snippet.optString("publishedAt", ""));
                VideoStore.VideoItem video = new VideoStore.VideoItem(
                        "yt_" + videoId,
                        "https://www.youtube.com/embed/" + videoId,
                        title, "", false, publishedAt,
                        channel, "", false, false, false, 0, 0, 0);
                video.ownerUsername = "";
                video.remote = true;
                video.status = "approved";
                video.durationSeconds = seconds;
                video.category = truncate(query, 60);
                JSONObject thumbs = snippet.optJSONObject("thumbnails");
                if (thumbs != null) {
                    JSONObject high = thumbs.optJSONObject("high");
                    if (high == null) high = thumbs.optJSONObject("medium");
                    if (high != null) {
                        video.thumbnailUrl = high.optString("url", "");
                    }
                }
                out.add(video);
            }
        } catch (Exception e) {
            // 429/cota ou rede: para a pista externa sem travar nada.
            Log.w(TAG, "Busca externa YouTube parou: " + e.getMessage());
        }
        return out;
    }

    // ---- Pista externa livre: Wikimedia Commons (sem chave) ----

    private static List<VideoStore.VideoItem> fetchWikimedia(
            String query, long startMs) {
        List<VideoStore.VideoItem> out = new ArrayList<>();
        try {
            String url = "https://commons.wikimedia.org/w/api.php"
                    + "?action=query&format=json&generator=search"
                    + "&gsrnamespace=6&gsrlimit=20&gsrsearch="
                    + URLEncoder.encode("filetype:video " + query,
                            "UTF-8")
                    + "&prop=videoinfo"
                    + "&viprop=url|derivatives|mediatype|extmetadata"
                    + "&viurlwidth=640";
            JSONObject root = new JSONObject(httpGet(url));
            JSONObject pages = root.optJSONObject("query") == null
                    ? null
                    : root.optJSONObject("query").optJSONObject("pages");
            if (pages == null) return out;
            JSONArray names = pages.names();
            if (names == null) return out;
            for (int i = 0; i < names.length()
                    && out.size() < MAX_EXTERNAL; i++) {
                if (SystemClock.elapsedRealtime() - startMs
                        > EXTERNAL_BUDGET_MS) break;
                JSONObject page = pages.optJSONObject(names.optString(i));
                if (page == null) continue;
                JSONArray infos = page.optJSONArray("videoinfo");
                if (infos == null || infos.length() == 0) continue;
                JSONObject info = infos.optJSONObject(0);
                if (info == null) continue;
                // Só formato que o aparelho toca: MP4/M4V. WebM/MOV
                // de fora ficam fora (tela preta nas versões antigas).
                String playable = playableMp4(info);
                if (playable.isEmpty()) continue;
                String title = page.optString("title", "")
                        .replaceFirst("(?i)^File:", "")
                        .replaceAll("\\.[A-Za-z0-9]+$", "")
                        .replace('_', ' ');
                String author = "Wikimedia Commons";
                JSONObject meta = info.optJSONObject("extmetadata");
                if (meta != null) {
                    JSONObject artist = meta.optJSONObject("Artist");
                    if (artist != null) {
                        String raw = artist.optString("value", "")
                                .replaceAll("<[^>]+>", "").trim();
                        if (!raw.isEmpty()) author = truncate(raw, 80);
                    }
                }
                String id = "wm_" + Integer.toHexString(
                        Math.abs(playable.hashCode()));
                VideoStore.VideoItem video = new VideoStore.VideoItem(
                        id, playable, title, "", false,
                        System.currentTimeMillis(), author, "", false,
                        true, false, 0, 0, 0);
                video.ownerUsername = "";
                video.remote = true;
                video.status = "approved";
                video.durationSeconds = info.optLong("duration", -1L);
                if (video.durationSeconds > 60) continue;
                video.category = truncate(query, 60);
                video.thumbnailUrl = info.optString("thumburl", "");
                out.add(video);
            }
        } catch (Exception e) {
            Log.w(TAG, "Busca externa Wikimedia parou: "
                    + e.getMessage());
        }
        return out;
    }

    private static String playableMp4(JSONObject info) {
        String url = info.optString("url", "");
        String clean = url.toLowerCase(Locale.ROOT);
        int q = clean.indexOf('?');
        if (q >= 0) {
            url = url.substring(0, q);
            clean = clean.substring(0, q);
        }
        if (clean.endsWith(".mp4") || clean.endsWith(".m4v")) return url;
        JSONArray derivatives = info.optJSONArray("derivatives");
        if (derivatives != null) {
            for (int i = 0; i < derivatives.length(); i++) {
                JSONObject d = derivatives.optJSONObject(i);
                if (d == null) continue;
                String src = d.optString("src", "");
                String low = src.toLowerCase(Locale.ROOT);
                if (low.endsWith(".mp4") || low.endsWith(".m4v")) {
                    return src;
                }
            }
        }
        return "";
    }

    private static String joinIds(List<String> ids) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) out.append(',');
            out.append(ids.get(i));
        }
        return out.toString();
    }

    private static String httpGet(String urlString) throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(urlString).openConnection();
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("User-Agent",
                "ViaLaxia Android (busca interna)");
        int code = connection.getResponseCode();
        if (code == 429) {
            throw new IllegalStateException("cota/limite (429)");
        }
        InputStream input = code >= 200 && code < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
        if (input == null) return "{}";
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, "UTF-8"));
        StringBuilder out = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) out.append(line);
        reader.close();
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP " + code);
        }
        return out.toString();
    }

    private static long parseIso8601Seconds(String value) {
        if (value == null || value.isEmpty()) return -1;
        Matcher matcher = Pattern.compile(
                "PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?").matcher(value);
        if (!matcher.matches()) return -1;
        long seconds = 0;
        if (matcher.group(1) != null) {
            seconds += Long.parseLong(matcher.group(1)) * 3600;
        }
        if (matcher.group(2) != null) {
            seconds += Long.parseLong(matcher.group(2)) * 60;
        }
        if (matcher.group(3) != null) {
            seconds += Long.parseLong(matcher.group(3));
        }
        return seconds;
    }

    private static long parsePublishedAt(String value) {
        if (value == null || value.isEmpty()) {
            return System.currentTimeMillis();
        }
        try {
            SimpleDateFormat format = new SimpleDateFormat(
                    "yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            return format.parse(value).getTime();
        } catch (Exception e) {
            return System.currentTimeMillis();
        }
    }
}
