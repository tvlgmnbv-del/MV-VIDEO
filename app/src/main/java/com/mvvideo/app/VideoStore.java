package com.mvvideo.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class VideoStore {
    static final String PREFS = "mv_video";

    static final class VideoItem {
        String id;
        String uri;
        String title;
        String caption;
        boolean draft;
        long createdAt;
        String ownerName;
        String ownerId;
        String ownerPhotoUri;
        boolean own;
        boolean allowDownload;
        boolean allowAudioDownload;
        boolean allowVideoOnlyDownload;
        boolean aiContent;
        boolean aiInterference;
        boolean forbidShare;
        boolean forbidComments;
        boolean violatesGuidelines;
        String status;
        int baseLikes;
        int baseComments;
        int baseShares;
        String category;
        String ownerUsername;
        boolean remote;
        boolean filePending;
        String accountUid;
        String syncState;
        String coverIcon;
        int coverColor;
        long durationSeconds = -1;
        String thumbnailUrl = "";
        int distributionBoost;

        VideoItem(String uri, String title, String caption, boolean draft, long createdAt) {
            this.id = "local_" + createdAt + "_" + Math.abs((uri + title).hashCode());
            this.uri = uri;
            this.title = title;
            this.caption = caption;
            this.draft = draft;
            this.createdAt = createdAt;
            this.ownerName = "Meu perfil";
            this.ownerId = "me_local";
            this.ownerPhotoUri = "";
            this.own = true;
            this.allowDownload = true;
            this.allowAudioDownload = true;
            this.allowVideoOnlyDownload = false;
            this.aiContent = false;
            this.aiInterference = false;
            this.forbidShare = false;
            this.forbidComments = false;
            this.violatesGuidelines = false;
            this.status = draft ? "draft" : "pending_review";
            this.category = "Alegria";
            this.coverIcon = "▶";
            this.coverColor = 0xFF263238;
            this.ownerUsername = "";
            this.remote = false;
            this.filePending = false;
            this.accountUid = "";
            this.syncState = "local";
        }

        VideoItem(String id, String uri, String title, String caption, boolean draft, long createdAt,
                  String ownerName, String ownerPhotoUri, boolean own, boolean allowDownload,
                  boolean aiContent, int baseLikes, int baseComments, int baseShares) {
            this.id = id == null || id.isEmpty() ? "local_" + createdAt : id;
            this.uri = uri;
            this.title = title;
            this.caption = caption;
            this.draft = draft;
            this.createdAt = createdAt;
            this.ownerName = ownerName == null || ownerName.isEmpty() ? "Meu perfil" : ownerName;
            this.ownerId = own ? "me_local" : ownerKey(this.ownerName);
            this.ownerPhotoUri = ownerPhotoUri == null ? "" : ownerPhotoUri;
            this.own = own;
            this.allowDownload = allowDownload;
            this.allowAudioDownload = allowDownload;
            this.allowVideoOnlyDownload = false;
            this.aiContent = aiContent;
            this.aiInterference = false;
            this.forbidShare = false;
            this.forbidComments = false;
            this.violatesGuidelines = false;
            this.status = draft ? "draft" : "approved";
            this.baseLikes = baseLikes;
            this.baseComments = baseComments;
            this.baseShares = baseShares;
            this.category = "Alegria";
            this.coverIcon = "▶";
            this.coverColor = 0xFF263238;
            this.ownerUsername = "";
            this.remote = false;
            this.filePending = false;
            this.accountUid = "";
            this.syncState = "local";
        }

        VideoItem withCover(String category, String coverIcon, int coverColor) {
            this.category = category;
            this.coverIcon = coverIcon;
            this.coverColor = coverColor;
            return this;
        }

        VideoItem withOwnerId(String value) {
            if (value != null && !value.trim().isEmpty()) this.ownerId = value.trim();
            return this;
        }

        boolean isExample() {
            return id != null && id.startsWith("ex_");
        }
    }

    private VideoStore() {}

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /**
     * Todos os vídeos locais deste aparelho, de todas as contas.
     * Nunca apaga nada: sair/entrar, trocar de conta, fechar/reabrir ou
     * sincronizar/baixar perfil não mexe nesta lista.
     */
    // 0.47.78 (ANR): load() era chamado várias vezes na tela
    // principal (ouvintes de curtidas/comentários, perfil) e
    // parseava o JSON inteiro de novo a cada chamada. Cache do
    // último parse, invalidado quando o texto salvo muda.
    private static String cachedRaw;
    private static boolean cachedIncludeDrafts;
    private static String cachedProfileKey;
    private static List<VideoItem> cachedLoad;

    static synchronized List<VideoItem> load(Context context,
                                             boolean includeDrafts) {
        SharedPreferences preferences = prefs(context);
        String raw = preferences.getString("videos", "[]");
        String profileName = preferences.getString("profile_name", "Meu perfil");
        String profilePhoto = preferences.getString("profile_photo", "");
        String profileKey = profileName + "\n" + profilePhoto;
        if (cachedLoad != null && raw.equals(cachedRaw)
                && includeDrafts == cachedIncludeDrafts
                && profileKey.equals(cachedProfileKey)) {
            return new ArrayList<>(cachedLoad);
        }
        List<VideoItem> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                boolean draft = obj.optBoolean("draft", false);
                if (draft && !includeDrafts) continue;
                long createdAt = obj.optLong("createdAt", 0L);
                String uri = obj.optString("uri", "");
                String title = obj.optString("title", "Vídeo sem título");
                VideoItem item = new VideoItem(
                        obj.optString("id", "local_" + createdAt + "_" + Math.abs((uri + title).hashCode())),
                        uri,
                        title,
                        obj.optString("caption", ""),
                        draft,
                        createdAt,
                        obj.optString("ownerName", profileName),
                        obj.optString("ownerPhotoUri", profilePhoto),
                        obj.optBoolean("own", true),
                        obj.optBoolean("allowDownload", true),
                        obj.optBoolean("aiContent", false),
                        obj.optInt("baseLikes", 0),
                        obj.optInt("baseComments", 0),
                        obj.optInt("baseShares", 0)
                ).withCover(obj.optString("category", "Alegria"),
                        obj.optString("coverIcon", "▶"),
                        obj.optInt("coverColor", 0xFF263238))
                        .withOwnerId(obj.optString("ownerId", ""));
                item.allowAudioDownload = obj.optBoolean("allowAudioDownload", item.allowDownload);
                item.allowVideoOnlyDownload = obj.optBoolean("allowVideoOnlyDownload", false);
                item.aiInterference = obj.optBoolean("aiInterference", false);
                item.forbidShare = obj.optBoolean("forbidShare", false);
                item.forbidComments = obj.optBoolean("forbidComments", false);
                item.violatesGuidelines = obj.optBoolean("violatesGuidelines", false);
                item.status = obj.optString("status", draft ? "draft" : "approved");
                item.ownerUsername = obj.optString("ownerUsername", "");
                item.accountUid = obj.optString("accountUid", "");
                item.syncState = obj.optString("syncState", "local");
                item.remote = obj.optBoolean("remote", false);
                item.filePending = obj.optBoolean("filePending", false);
                item.thumbnailUrl = obj.optString("thumbnailUrl", "");
                item.durationSeconds = obj.optLong("durationSeconds", -1L);
                result.add(item);
            }
        } catch (JSONException ignored) {
            return result;
        }
        cachedRaw = raw;
        cachedIncludeDrafts = includeDrafts;
        cachedProfileKey = profileKey;
        cachedLoad = new ArrayList<>(result);
        return result;
    }

    /**
     * Vídeos locais de UMA conta. Vídeo antigo, de antes da separação por
     * conta, é reconhecido pelo @/nome do dono; se não der para saber, fica
     * guardado e aparece para a conta atual em vez de sumir.
     */
    static List<VideoItem> loadForAccount(Context context, String accountUid,
                                          boolean includeDrafts) {
        List<VideoItem> result = new ArrayList<>();
        String uid = accountUid == null ? "" : accountUid;
        String myUsername = ProfileStore.normalizeUsername(
                prefs(context).getString("profile_username", ""));
        String myName = prefs(context).getString("profile_name", "");
        for (VideoItem video : load(context, includeDrafts)) {
            if (!video.own) continue;
            if (!uid.isEmpty() && uid.equals(video.accountUid)) {
                result.add(video);
            } else if (video.accountUid == null || video.accountUid.isEmpty()
                    || "me_local".equals(video.accountUid)) {
                boolean matchesOwner = (!myUsername.isEmpty()
                        && myUsername.equals(ProfileStore.normalizeUsername(video.ownerUsername)))
                        || (!myName.isEmpty() && myName.equals(video.ownerName))
                        || (video.ownerUsername == null || video.ownerUsername.isEmpty());
                if (matchesOwner) result.add(video);
            }
        }
        return result;
    }

    /** Salva sem apagar os vídeos das outras contas nem os já publicados. */
    static void add(Context context, VideoItem item) {
        List<VideoItem> all = load(context, true);
        boolean replaced = false;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(item.id)) {
                all.set(i, item);
                replaced = true;
                break;
            }
        }
        if (!replaced) all.add(0, item);
        saveAll(context, all);
    }

    static void updateSyncState(Context context, String videoId, String syncState) {
        List<VideoItem> all = load(context, true);
        boolean changed = false;
        for (VideoItem video : all) {
            if (video.id.equals(videoId) && !syncState.equals(video.syncState)) {
                video.syncState = syncState;
                changed = true;
            }
        }
        if (changed) saveAll(context, all);
    }

    static void updateStatus(Context context, String videoId, String status) {
        List<VideoItem> all = load(context, true);
        boolean changed = false;
        for (VideoItem video : all) {
            if (video.id.equals(videoId) && !status.equals(video.status)) {
                video.status = status;
                changed = true;
            }
        }
        if (changed) saveAll(context, all);
    }

    static void updateStatusAndSync(Context context, String videoId,
                                    String status, String syncState) {
        List<VideoItem> all = load(context, true);
        boolean changed = false;
        for (VideoItem video : all) {
            if (video.id.equals(videoId)
                    && (!status.equals(video.status)
                    || !syncState.equals(video.syncState))) {
                video.status = status;
                video.syncState = syncState;
                changed = true;
            }
        }
        if (changed) saveAll(context, all);
    }

    static void saveAllPublic(Context context, List<VideoItem> all) {
        saveAll(context, all);
    }

    private static void saveAll(Context context, List<VideoItem> all) {
        JSONArray array = new JSONArray();
        for (VideoItem video : all) {
            JSONObject obj = new JSONObject();
            try {
                obj.put("id", video.id);
                obj.put("uri", video.uri);
                obj.put("title", video.title);
                obj.put("caption", video.caption);
                obj.put("draft", video.draft);
                obj.put("createdAt", video.createdAt);
                obj.put("ownerName", video.ownerName);
                obj.put("ownerId", video.ownerId);
                obj.put("ownerUsername", video.ownerUsername == null ? "" : video.ownerUsername);
                obj.put("accountUid", video.accountUid == null ? "" : video.accountUid);
                obj.put("syncState", video.syncState == null ? "local" : video.syncState);
                obj.put("remote", video.remote);
                obj.put("filePending", video.filePending);
                obj.put("thumbnailUrl", video.thumbnailUrl == null ? "" : video.thumbnailUrl);
                obj.put("durationSeconds", video.durationSeconds);
                obj.put("ownerPhotoUri", video.ownerPhotoUri);
                obj.put("own", video.own);
                obj.put("allowDownload", video.allowDownload);
                obj.put("allowAudioDownload", video.allowAudioDownload);
                obj.put("allowVideoOnlyDownload", video.allowVideoOnlyDownload);
                obj.put("aiContent", video.aiContent);
                obj.put("aiInterference", video.aiInterference);
                obj.put("forbidShare", video.forbidShare);
                obj.put("forbidComments", video.forbidComments);
                obj.put("violatesGuidelines", video.violatesGuidelines);
                obj.put("status", video.status == null ? "approved" : video.status);
                obj.put("baseLikes", video.baseLikes);
                obj.put("baseComments", video.baseComments);
                obj.put("baseShares", video.baseShares);
                obj.put("category", video.category);
                obj.put("coverIcon", video.coverIcon);
                obj.put("coverColor", video.coverColor);
            } catch (JSONException ignored) {
            }
            array.put(obj);
        }
        // 0.47.65 (ANR perfil): commit() gravava o arquivo unico
        // inteiro de preferencias de forma sincrona na tela
        // principal a cada sincronizacao de video proprio.
        // apply() atualiza a memoria na hora e grava atras.
        prefs(context).edit().putString("videos", array.toString()).apply();
    }

    /** Status simples para a pessoa: onde o vídeo está agora. */
    static String statusLabel(VideoItem video) {
        if (video.draft) return "Rascunho · neste aparelho";
        String where = "synced".equals(video.syncState) ? "sincronizado" : "neste aparelho";
        if ("pending_review".equals(video.status)) {
            long left = 60_000L - (System.currentTimeMillis() - video.createdAt);
            if (left > 0) return "Em análise · libera em até 1 min · " + where;
            return "Liberando publicação · " + where;
        }
        if ("approved".equals(video.status)) return "Publicado · " + where;
        return "Publicado · " + where;
    }

    static boolean isSaved(Context context, String videoId) {
        return prefs(context).getBoolean("saved_" + videoId, false);
    }

    static boolean toggleSaved(Context context, String videoId) {
        boolean next = !isSaved(context, videoId);
        prefs(context).edit().putBoolean("saved_" + videoId, next).apply();
        return next;
    }

    static boolean isPrivate(Context context, String videoId) {
        return prefs(context).getBoolean("private_" + videoId, false);
    }

    static void setPrivate(Context context, String videoId, boolean value) {
        prefs(context).edit().putBoolean("private_" + videoId, value).apply();
    }

    static int viewCount(Context context, VideoItem video) {
        int base = Math.max(0, video.baseLikes * 3 + video.baseComments * 17 + video.baseShares * 11);
        return base + prefs(context).getInt("views_" + video.id, 0);
    }

    static void addView(Context context, VideoItem video) {
        int count = prefs(context).getInt("views_" + video.id, 0) + 1;
        prefs(context).edit().putInt("views_" + video.id, count).apply();
        addHistory(context, video);
    }

    // 0.47.48 (ANR): histórico fora da tela principal. Antes,
    // cada vídeo exibido lia/reescrevia o JSON do histórico
    // nas preferências na thread da interface.
    private static final java.util.concurrent.ScheduledExecutorService
            HISTORY_EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
    private static long lastHistoryWriteAt = 0L;
    private static VideoItem pendingHistoryVideo;
    private static Context pendingHistoryContext;
    private static boolean historyWriteScheduled = false;

    static void addHistory(Context context, VideoItem video) {
        final Context appContext = context.getApplicationContext();
        // 0.47.64 (ANR): deslizar rapido nao enfileira uma
        // reescrita completa das preferencias por video.
        // Junta os ultimos e grava no maximo a cada 15 s.
        synchronized (VideoStore.class) {
            pendingHistoryContext = appContext;
            pendingHistoryVideo = video;
            if (historyWriteScheduled) return;
            long delay = Math.max(0L,
                    15_000L - (System.currentTimeMillis()
                            - lastHistoryWriteAt));
            historyWriteScheduled = true;
            HISTORY_EXECUTOR.schedule(() -> {
                Context ctx;
                VideoItem item;
                synchronized (VideoStore.class) {
                    ctx = pendingHistoryContext;
                    item = pendingHistoryVideo;
                    pendingHistoryContext = null;
                    pendingHistoryVideo = null;
                    historyWriteScheduled = false;
                    lastHistoryWriteAt = System.currentTimeMillis();
                }
                if (ctx != null && item != null) {
                    addHistoryNow(ctx, item);
                }
            }, delay, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
    }

    private static void addHistoryNow(Context context, VideoItem video) {
        List<VideoItem> all = history(context);
        for (int i = all.size() - 1; i >= 0; i--) {
            if (all.get(i).id.equals(video.id)) all.remove(i);
        }
        all.add(0, video);
        while (all.size() > 50) all.remove(all.size() - 1);
        JSONArray array = new JSONArray();
        for (VideoItem item : all) {
            JSONObject obj = new JSONObject();
            try {
                obj.put("id", item.id);
                obj.put("uri", item.uri);
                obj.put("title", item.title);
                obj.put("caption", item.caption);
                obj.put("draft", item.draft);
                obj.put("createdAt", item.createdAt);
                obj.put("ownerName", item.ownerName);
                obj.put("ownerId", item.ownerId);
                obj.put("ownerPhotoUri", item.ownerPhotoUri);
                obj.put("own", item.own);
                obj.put("allowDownload", item.allowDownload);
                obj.put("allowAudioDownload", item.allowAudioDownload);
                obj.put("allowVideoOnlyDownload", item.allowVideoOnlyDownload);
                obj.put("aiContent", item.aiContent);
                obj.put("aiInterference", item.aiInterference);
                obj.put("forbidShare", item.forbidShare);
                obj.put("forbidComments", item.forbidComments);
                obj.put("violatesGuidelines", item.violatesGuidelines);
                obj.put("status", item.status == null ? "approved" : item.status);
                obj.put("baseLikes", item.baseLikes);
                obj.put("baseComments", item.baseComments);
                obj.put("baseShares", item.baseShares);
                obj.put("category", item.category);
                obj.put("coverIcon", item.coverIcon);
                obj.put("coverColor", item.coverColor);
            } catch (JSONException ignored) {
            }
            array.put(obj);
        }
        prefs(context).edit().putString("watch_history", array.toString()).apply();
    }

    static List<VideoItem> history(Context context) {
        List<VideoItem> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs(context).getString("watch_history", "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                result.add(new VideoItem(
                        obj.optString("id", "history_" + i),
                        obj.optString("uri", ""),
                        obj.optString("title", "Vídeo sem título"),
                        obj.optString("caption", ""),
                        obj.optBoolean("draft", false),
                        obj.optLong("createdAt", 0L),
                        obj.optString("ownerName", "Via Láxia"),
                        obj.optString("ownerPhotoUri", ""),
                        obj.optBoolean("own", false),
                        obj.optBoolean("allowDownload", false),
                        obj.optBoolean("aiContent", false),
                        obj.optInt("baseLikes", 0),
                        obj.optInt("baseComments", 0),
                        obj.optInt("baseShares", 0)
                ).withCover(obj.optString("category", "Alegria"),
                        obj.optString("coverIcon", "▶"),
                        obj.optInt("coverColor", 0xFF263238))
                        .withOwnerId(obj.optString("ownerId", "")));
                VideoItem last = result.get(result.size() - 1);
                last.allowAudioDownload = obj.optBoolean("allowAudioDownload", last.allowDownload);
                last.allowVideoOnlyDownload = obj.optBoolean("allowVideoOnlyDownload", false);
                last.aiInterference = obj.optBoolean("aiInterference", false);
            }
        } catch (JSONException ignored) {
            return result;
        }
        return result;
    }

    static void clearHistory(Context context) {
        prefs(context).edit().remove("watch_history").apply();
    }

    static boolean isLiked(Context context, String videoId) {
        return prefs(context).getBoolean("liked_" + videoId, false);
    }

    /** Curtida permanente: depois de curtido, não descurte. */
    static boolean likePermanently(Context context, String videoId) {
        prefs(context).edit().putBoolean("liked_" + videoId, true).apply();
        return true;
    }

    static boolean toggleLike(Context context, String videoId) {
        boolean next = !isLiked(context, videoId);
        prefs(context).edit().putBoolean("liked_" + videoId, next).apply();
        return next;
    }

    static boolean isFollowing(Context context, String ownerName) {
        return prefs(context).getBoolean("following_" + safe(ownerName), false);
    }

    static void setFollowing(Context context, String ownerName, boolean following) {
        if (ownerName == null || ownerName.isEmpty()) return;
        prefs(context).edit().putBoolean("following_" + safe(ownerName), following).apply();
    }

    static boolean toggleFollowing(Context context, String ownerName) {
        boolean next = !isFollowing(context, ownerName);
        prefs(context).edit().putBoolean("following_" + safe(ownerName), next).apply();
        if (next) addNotification(context, "Você começou a seguir " + ownerName + ".");
        return next;
    }

    static int shareCount(Context context, VideoItem video) {
        return video.baseShares + prefs(context).getInt("shares_" + video.id, 0);
    }

    static void addShare(Context context, VideoItem video) {
        int count = prefs(context).getInt("shares_" + video.id, 0) + 1;
        prefs(context).edit().putInt("shares_" + video.id, count).apply();
    }

    static List<String> comments(Context context, String videoId) {
        List<String> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs(context).getString("comments_" + videoId, "[]"));
            for (int i = 0; i < array.length(); i++) result.add(array.optString(i));
        } catch (JSONException ignored) {
        }
        return result;
    }

    static void addComment(Context context, String videoId, String author, String text) {
        List<String> all = comments(context, videoId);
        all.add(0, author + ": " + CleanText.clean(text));
        JSONArray array = new JSONArray();
        for (String comment : all) array.put(comment);
        prefs(context).edit().putString("comments_" + videoId, array.toString()).apply();
        addNotification(context, "Você comentou em um vídeo.");
    }

    static List<String> seedComments(VideoItem video) {
        List<String> result = new ArrayList<>();
        if (!video.isExample()) return result;
        String[][] byCategory = {
            {"Maria Clara: Que alegria boa! 😄", "João Pedro: Esse vídeo levantou meu dia.", "Ana Beatriz: Compartilhei com minha família."},
            {"Carlos Eduardo: Chorei junto. Força para todo mundo. 🙏", "Fernanda Lima: Mensagem linda e verdadeira.", "Roberto Alves: Deus abençoe quem está passando por isso."},
            {"Lucas Santos: Ri demais aqui 😂", "Juliana Costa: A parte final foi a melhor!", "Marcos Vinícius: Manda mais desse jeito."},
            {"Patrícia Gomes: Aprendi e já vou tentar em casa.", "Rafael Souza: Explicou bem devagar, obrigado!", "Camila Rocha: Salvei para fazer depois."}
        };
        int index = 0;
        if ("Tristeza".equals(video.category)) index = 1;
        else if ("Comédia".equals(video.category)) index = 2;
        else if ("Aprenda a fazer".equals(video.category)) index = 3;
        for (String comment : byCategory[index]) result.add(comment);
        return result;
    }

    static void addForward(Context context, VideoItem video, String person) {
        addShare(context, video);
        addNotification(context, "Você encaminhou \"" + video.title + "\" para " + person + " no Via Láxia (teste local).");
    }

    static List<String> notifications(Context context) {
        List<String> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs(context).getString("notifications", "[]"));
            for (int i = 0; i < array.length(); i++) result.add(array.optString(i));
        } catch (JSONException ignored) {
        }
        if (result.isEmpty()) {
            result.add("Bem-vindo ao Via Láxia. Quando ligar o servidor, mensagens e seguidores reais aparecem aqui.");
            result.add("Teste local: curta, comente, compartilhe e siga criadores para ver avisos nesta tela.");
        }
        return result;
    }

    static void addNotification(Context context, String text) {
        List<String> all = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs(context).getString("notifications", "[]"));
            for (int i = 0; i < array.length(); i++) all.add(array.optString(i));
        } catch (JSONException ignored) {
        }
        all.add(0, text);
        while (all.size() > 50) all.remove(all.size() - 1);
        JSONArray array = new JSONArray();
        for (String item : all) array.put(item);
        prefs(context).edit().putString("notifications", array.toString()).apply();
    }

    // ---- Perfis: bloqueio, denúncia e conversa local ----
    // Neste teste tudo fica neste aparelho. Com o Firebase ligado, bloqueio,
    // denúncia e mensagens usam as coleções/regras de FirebaseBackend e
    // firestore.rules; nada é enviado antes de ativar os serviços.

    static String ownerKey(String ownerName) {
        return safe(ownerName == null ? "" : ownerName);
    }

    static boolean isBlocked(Context context, String ownerName) {
        return prefs(context).getBoolean("blocked_" + ownerKey(ownerName), false);
    }

    static void setBlocked(Context context, String ownerName, boolean blocked) {
        prefs(context).edit().putBoolean("blocked_" + ownerKey(ownerName), blocked).apply();
        List<String> names = blockedOwners(context);
        names.remove(ownerName);
        if (blocked) names.add(0, ownerName);
        JSONArray array = new JSONArray();
        for (String name : names) array.put(name);
        prefs(context).edit().putString("blocked_owners", array.toString()).apply();
        if (blocked && isFollowing(context, ownerName)) toggleFollowing(context, ownerName);
        addNotification(context, blocked
                ? "Você bloqueou " + ownerName + "."
                : "Você desbloqueou " + ownerName + ".");
    }

    static List<String> blockedOwners(Context context) {
        List<String> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs(context).getString("blocked_owners", "[]"));
            for (int i = 0; i < array.length(); i++) {
                String name = array.optString(i);
                if (!name.isEmpty() && isBlocked(context, name) && !result.contains(name)) result.add(name);
            }
        } catch (JSONException ignored) {
        }
        return result;
    }

    static void addReport(Context context, String targetType, String targetName,
                          String reason, String details) {
        JSONArray array;
        try {
            array = new JSONArray(prefs(context).getString("local_reports", "[]"));
        } catch (JSONException ignored) {
            array = new JSONArray();
        }
        JSONObject obj = new JSONObject();
        try {
            obj.put("targetType", targetType);
            obj.put("targetName", targetName);
            obj.put("reason", reason);
            obj.put("details", details == null ? "" : details.trim());
            obj.put("createdAt", System.currentTimeMillis());
            obj.put("status", "local_pending_server");
        } catch (JSONException ignored) {
        }
        JSONArray next = new JSONArray();
        next.put(obj);
        for (int i = 0; i < array.length() && next.length() < 100; i++) next.put(array.opt(i));
        prefs(context).edit().putString("local_reports", next.toString()).apply();
        addNotification(context, "Denúncia registrada neste aparelho para " + targetName + ".");
    }

    static int reportCount(Context context) {
        try {
            return new JSONArray(prefs(context).getString("local_reports", "[]")).length();
        } catch (JSONException ignored) {
            return 0;
        }
    }

    static List<String> localMessages(Context context, String ownerName) {
        List<String> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(
                    prefs(context).getString("chat_" + ownerKey(ownerName), "[]"));
            for (int i = 0; i < array.length(); i++) result.add(array.optString(i));
        } catch (JSONException ignored) {
        }
        return result;
    }

    static void addLocalMessage(Context context, String ownerName, String text) {
        List<String> all = localMessages(context, ownerName);
        all.add("Você: " + CleanText.clean(text.trim()));
        while (all.size() > 200) all.remove(0);
        JSONArray array = new JSONArray();
        for (String message : all) array.put(message);
        List<String> owners = conversationOwners(context);
        owners.remove(ownerName);
        owners.add(0, ownerName);
        JSONArray ownersArray = new JSONArray();
        for (String owner : owners) ownersArray.put(owner);
        prefs(context).edit()
                .putString("chat_" + ownerKey(ownerName), array.toString())
                .putString("conversation_owners", ownersArray.toString())
                .apply();
    }

    /** Apaga tudo da conversa de exemplo neste aparelho. */
    static void clearLocalConversation(Context context, String ownerName) {
        List<String> owners = conversationOwners(context);
        owners.remove(ownerName);
        JSONArray ownersArray = new JSONArray();
        for (String owner : owners) ownersArray.put(owner);
        prefs(context).edit()
                .remove("chat_" + ownerKey(ownerName))
                .putString("conversation_owners", ownersArray.toString())
                .apply();
    }

    static List<String> conversationOwners(Context context) {
        List<String> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs(context).getString("conversation_owners", "[]"));
            for (int i = 0; i < array.length(); i++) {
                String name = array.optString(i);
                if (!name.isEmpty() && !result.contains(name)) result.add(name);
            }
        } catch (JSONException ignored) {
        }
        return result;
    }

    private static String safe(String value) {
        return value == null ? "" : value.toLowerCase().replaceAll("[^a-z0-9]+", "_");
    }
}
