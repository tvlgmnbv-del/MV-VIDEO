package com.mvvideo.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Busca de vídeos: Firebase primeiro, fallback YouTube.
 *
 * 1. Firebase primeiro: vídeos públicos aprovados da coleção videos,
 *    filtrados localmente por título/legenda/dono/categoria (ainda não há
 *    searchTitle nos documentos antigos, por isso a filtragem local é o
 *    comportamento real hoje; as publicações novas já gravam searchTitle).
 * 2. Se o Firebase não tiver a resposta, fallback automático para a
 *    YouTube Data API v3, só com vídeos de até 60 segundos. Os vídeos
 *    novos entram no resultado e a próxima busca já pode achá-los no
 *    Firebase se forem salvos lá.
 * 3. O Gemini NÃO é fonte de vídeo: só interpretaria a pesquisa para
 *    trazer a resposta mais precisa (ver QueryInterpreter).
 *
 * A lista de resultados não mostra marca do YouTube. O usuário só vê o
 * Láxia Vídeo na tela de busca; o player dos itens do YouTube é o embed
 * padrão (WebView) — não dá para tocar vídeo do YouTube sem nenhuma UI
 * do YouTube.
 */
final class VideoSearch {

    interface Callback {
        void onResult(List<VideoStore.VideoItem> videos);
        void onError(String message);
    }

    private static final String TAG = "VideoSearch";
    private static final long CACHE_TTL_MS = 5 * 60 * 1000L;
    private static final int CACHE_MAX = 20;
    private static final int MAX_RESULTS = 25;

    private static final LinkedHashMap<String, CachedResult> CACHE = new LinkedHashMap<>();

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

    static void searchVideos(Context context, String rawQuery, Callback callback) {
        String normalized = QueryInterpreter.normalize(rawQuery);
        if (normalized.isEmpty()) {
            callback.onResult(new ArrayList<>());
            return;
        }
        CachedResult cached;
        synchronized (CACHE) {
            cached = CACHE.get(normalized);
        }
        if (cached != null && System.currentTimeMillis() - cached.at < CACHE_TTL_MS) {
            callback.onResult(new ArrayList<>(cached.videos));
            return;
        }
        // Firebase primeiro: resposta rápida quando os vídeos já estão
        // no banco (em até 5 segundos).
        RemoteVideos.fetchApproved(new RemoteVideos.FetchCallback() {
            @Override public void onResult(List<VideoStore.VideoItem> videos) {
                List<VideoStore.VideoItem> scored = filterAndScore(videos, normalized);
                if (!scored.isEmpty()) {
                    putCache(normalized, scored);
                    callback.onResult(scored);
                    return;
                }
                searchYoutube(normalized, callback);
            }

            @Override public void onError(String message) {
                searchYoutube(normalized, callback);
            }
        });
    }

    private static List<VideoStore.VideoItem> filterAndScore(
            List<VideoStore.VideoItem> videos, String normalizedQuery) {
        List<String> terms = QueryInterpreter.expand(normalizedQuery);
        List<Scored> scored = new ArrayList<>();
        for (VideoStore.VideoItem video : videos) {
            if (video.durationSeconds > 60) continue;
            String haystack = PublicProfileSearch.searchKey(
                    safeText(video.title) + " " + safeText(video.caption) + " "
                    + safeText(video.ownerName) + " " + safeText(video.category) + " "
                    + safeText(video.ownerUsername));
            int score = 0;
            if (haystack.contains(normalizedQuery)) {
                score = 2;
            } else {
                for (String term : terms) {
                    if (!term.equals(normalizedQuery) && haystack.contains(term)) {
                        score = 1;
                        break;
                    }
                }
            }
            if (score > 0) scored.add(new Scored(video, score));
        }
        Collections.sort(scored, (a, b) -> {
            int byScore = Integer.compare(b.score, a.score);
            return byScore != 0 ? byScore : Long.compare(b.video.createdAt, a.video.createdAt);
        });
        List<VideoStore.VideoItem> out = new ArrayList<>();
        for (Scored item : scored) out.add(item.video);
        return out;
    }

    private static String safeText(String value) {
        return value == null ? "" : value;
    }

    private static void putCache(String key, List<VideoStore.VideoItem> videos) {
        synchronized (CACHE) {
            CACHE.put(key, new CachedResult(new ArrayList<>(videos), System.currentTimeMillis()));
            while (CACHE.size() > CACHE_MAX) {
                String oldest = CACHE.keySet().iterator().next();
                CACHE.remove(oldest);
            }
        }
    }

    // ---- Fallback YouTube (só se o Firebase não tiver a resposta) ----

    private static void searchYoutube(String normalizedQuery, Callback callback) {
        String apiKey = BuildConfig.YOUTUBE_API_KEY;
        if (apiKey == null || apiKey.isEmpty()) {
            // Sem chave: fallback desactivado; a busca fica só no Firebase.
            Log.i(TAG, "Fallback YouTube desactivado (sem YOUTUBE_API_KEY).");
            callback.onResult(new ArrayList<>());
            return;
        }
        new Thread(() -> {
            List<VideoStore.VideoItem> results = fetchYoutube(normalizedQuery, apiKey);
            new Handler(Looper.getMainLooper()).post(() -> {
                putCache(normalizedQuery, results);
                callback.onResult(results);
            });
        }).start();
    }

    private static List<VideoStore.VideoItem> fetchYoutube(String query, String apiKey) {
        try {
            String searchUrl = "https://www.googleapis.com/youtube/v3/search"
                    + "?part=snippet&type=video&videoDuration=short&maxResults=" + MAX_RESULTS
                    + "&order=relevance&q=" + URLEncoder.encode(query, "UTF-8")
                    + "&key=" + URLEncoder.encode(apiKey, "UTF-8");
            JSONObject search = new JSONObject(httpGet(searchUrl));
            JSONArray items = search.optJSONArray("items");
            if (items == null || items.length() == 0) return new ArrayList<>();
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
            if (ids.isEmpty()) return new ArrayList<>();
            // videoDuration=short aceita até 4 min: confirmar a duração
            // real e manter só vídeos de até 60 segundos.
            String detailsUrl = "https://www.googleapis.com/youtube/v3/videos"
                    + "?part=contentDetails&id=" + URLEncoder.encode(joinIds(ids), "UTF-8")
                    + "&key=" + URLEncoder.encode(apiKey, "UTF-8");
            JSONObject details = new JSONObject(httpGet(detailsUrl));
            JSONArray detailItems = details.optJSONArray("items");
            Map<String, Long> durations = new LinkedHashMap<>();
            if (detailItems != null) {
                for (int i = 0; i < detailItems.length(); i++) {
                    JSONObject item = detailItems.optJSONObject(i);
                    if (item == null) continue;
                    JSONObject content = item.optJSONObject("contentDetails");
                    if (content == null) continue;
                    durations.put(item.optString("id", ""),
                            parseIso8601Seconds(content.optString("duration", "")));
                }
            }
            List<VideoStore.VideoItem> out = new ArrayList<>();
            for (String videoId : ids) {
                long seconds = durations.containsKey(videoId) ? durations.get(videoId) : -1;
                if (seconds > 60) continue;
                JSONObject snippet = snippets.get(videoId);
                if (snippet == null) continue;
                String title = snippet.optString("title", "Vídeo");
                String channel = snippet.optString("channelTitle", "YouTube");
                long publishedAt = parsePublishedAt(snippet.optString("publishedAt", ""));
                VideoStore.VideoItem video = new VideoStore.VideoItem(
                        "yt_" + videoId,
                        "https://www.youtube.com/embed/" + videoId,
                        title, channel, false, publishedAt,
                        channel, "", false, true, false, 0, 0, 0);
                video.ownerUsername = "";
                video.remote = true;
                video.status = "approved";
                video.durationSeconds = seconds;
                video.category = "Alegria";
                out.add(video);
            }
            return out;
        } catch (Exception e) {
            Log.w(TAG, "Fallback YouTube falhou: " + e.getMessage());
            return new ArrayList<>();
        }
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
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setRequestMethod("GET");
        InputStream input = connection.getInputStream();
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, "UTF-8"));
        StringBuilder out = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) out.append(line);
        reader.close();
        return out.toString();
    }

    private static long parseIso8601Seconds(String value) {
        if (value == null || value.isEmpty()) return -1;
        Matcher matcher = Pattern.compile("PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?")
                .matcher(value);
        if (!matcher.matches()) return -1;
        long seconds = 0;
        if (matcher.group(1) != null) seconds += Long.parseLong(matcher.group(1)) * 3600;
        if (matcher.group(2) != null) seconds += Long.parseLong(matcher.group(2)) * 60;
        if (matcher.group(3) != null) seconds += Long.parseLong(matcher.group(3));
        return seconds;
    }

    private static long parsePublishedAt(String value) {
        if (value == null || value.isEmpty()) return System.currentTimeMillis();
        try {
            SimpleDateFormat format =
                    new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            return format.parse(value).getTime();
        } catch (Exception e) {
            return System.currentTimeMillis();
        }
    }
}
