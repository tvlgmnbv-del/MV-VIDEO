package com.mvvideo.app;

import android.content.Context;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.List;

/**
 * Vídeos publicados: metadados públicos no Firestore (videos/{videoId}).
 *
 * Ao publicar, o aplicativo registra dono, título, legenda, categoria,
 * permissão de baixar, marca de IA e status "pending_review" (análise).
 * Sem bloqueio conhecido, depois de 1 minuto o dono libera o vídeo
 * (status "approved") conforme a regra nova do Firestore. Isso NÃO é
 * análise automática de imagem: nudez/conteúdo sexual continua proibido
 * e é retirado por denúncia/moderação, com suspensão de 7 dias.
 * O ARQUIVO do vídeo ainda depende do armazenamento gratuito sem cartão
 * (docs/VIDEO_STORAGE.md): até ele ser ligado, o arquivo fica neste
 * aparelho, storageStatus fica "pending_storage" e playbackUrl vazio.
 * Outra conta só assiste depois de o vídeo ser aprovado na análise E o
 * arquivo estar no armazenamento — o aplicativo avisa isso sem fingir.
 */
final class RemoteVideos {
    interface RegisterCallback {
        void onRegistered(String message);
        void onPending(String message);
    }

    interface FetchCallback {
        void onResult(List<VideoStore.VideoItem> videos);
        void onError(String message);
    }

    private RemoteVideos() {}

    /** Registra os metadados do vídeo publicado, se ainda não existirem. */
    static void registerPublished(Context context, VideoStore.VideoItem item,
                                  RegisterCallback callback) {
        if (item == null || item.draft) {
            callback.onPending("Rascunho fica só neste aparelho.");
            return;
        }
        if (!AccountSync.isSignedIn()) {
            callback.onPending("Vídeo salvo neste aparelho. Entre na sua conta para "
                    + "registrar a publicação no servidor.");
            return;
        }
        String uid = AccountSync.currentUid();
        String ownerName = VideoStore.prefs(context).getString("profile_name", "Meu perfil");
        String ownerUsername = ProfileStore.normalizeUsername(
                VideoStore.prefs(context).getString("profile_username", ""));
        String storagePath = "videos/" + uid + "/" + item.id + "/video.mp4";
        java.util.Map<String, Object> payload = FirebaseBackend.videoPayload(
                uid, ownerName, ownerUsername, item.title, item.caption,
                item.category == null || item.category.isEmpty() ? "Alegria" : item.category,
                storagePath, true, item.allowDownload, item.aiContent);
        payload.put("allowAudioDownload", item.allowAudioDownload);
        payload.put("allowVideoOnlyDownload", item.allowVideoOnlyDownload);
        payload.put("aiInterference", item.aiInterference);
        payload.put("forbidShare", item.forbidShare);
        payload.put("forbidComments", item.forbidComments);
        // Duração real do arquivo local (para o filtro de até 60 s no
        // feed): só grava se der para ler; se não der, publica sem o
        // campo e não trava nada.
        try {
            android.media.MediaMetadataRetriever retriever =
                    new android.media.MediaMetadataRetriever();
            retriever.setDataSource(context, android.net.Uri.parse(item.uri));
            String duration = retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            retriever.release();
            if (duration != null) {
                payload.put("durationSeconds",
                        Math.max(0, Long.parseLong(duration) / 1000L));
            }
        } catch (Exception ignored) {
        }
        // Grava direto, sem get antes: vídeo ainda não registrado
        // voltava PERMISSION_DENIED nas regras antigas (documento
        // inexistente) e nunca era criado. Se já existir aprovado,
        // a gravação é recusada e confirmamos pela leitura.
        FirebaseBackend.videoDocument(item.id).set(payload)
                .addOnSuccessListener(unused -> {
                    VideoStore.updateSyncState(context, item.id, "synced");
                    callback.onRegistered(
                        "Vídeo registrado no servidor, em análise por no máximo "
                                + "1 minuto. Sem bloqueio conhecido, depois ele aparece "
                                + "publicado no perfil/feed. O arquivo ainda fica neste "
                                + "aparelho até ligar o armazenamento gratuito sem cartão; "
                                + "outra conta vê a publicação, mas só assiste ao arquivo "
                                + "quando ele estiver no armazenamento.");
                })
                .addOnFailureListener(e -> {
                    // Regras antigas ainda não aceitam as chavinhas novas:
                    // tenta de novo sem elas, sem travar a publicação.
                    if (payload.containsKey("allowAudioDownload")) {
                        payload.remove("allowAudioDownload");
                        payload.remove("allowVideoOnlyDownload");
                        payload.remove("aiInterference");
                        payload.remove("forbidShare");
                        payload.remove("forbidComments");
                        payload.remove("searchTitle");
                        payload.remove("durationSeconds");
                        FirebaseBackend.videoDocument(item.id).set(payload)
                            .addOnSuccessListener(unused2 -> {
                                VideoStore.updateSyncState(context, item.id, "synced");
                                callback.onRegistered("Vídeo registrado no servidor, "
                                        + "em análise por no máximo 1 minuto.");
                            })
                            .addOnFailureListener(e2 ->
                                callback.onPending(pendingMessage(e2)));
                        return;
                    }
                    FirebaseBackend.videoDocument(item.id).get()
                        .addOnSuccessListener(existing -> {
                            if (existing.exists()) {
                                VideoStore.updateSyncState(context, item.id, "synced");
                                callback.onRegistered("Vídeo já registrado no servidor. "
                                        + "Sem bloqueio conhecido, libera em até 1 minuto. "
                                        + "O arquivo ainda fica neste aparelho até ligar o "
                                        + "armazenamento gratuito.");
                            } else {
                                callback.onPending(pendingMessage(e));
                            }
                        })
                        .addOnFailureListener(ignored ->
                                callback.onPending(pendingMessage(e)));
                });
    }

    /** Registra de novo e libera os vídeos próprios que já passaram de 1 minuto. */
    static void registerPendingLocal(Context context) {
        if (!AccountSync.isSignedIn()) return;
        releaseDueRemote(null);
        for (VideoStore.VideoItem item : VideoStore.loadForAccount(context, AccountSync.currentUid(), false)) {
            if (!item.own || item.draft) continue;
            if (!"pending_review".equals(item.status)) continue;
            registerPublished(context, item, new RegisterCallback() {
                @Override public void onRegistered(String message) {
                    releaseIfDue(context, item);
                }
                @Override public void onPending(String message) {}
            });
        }
    }

    /**
     * Libera após 1 minuto se não houver bloqueio conhecido neste aparelho.
     * A regra nova do Firestore também exige 60 segundos no servidor e
     * conta sem banimento/suspensão registrada em moderation/{uid}.
     * Sem a regra nova publicada, o Firestore recusa e o vídeo continua
     * em análise, sem fingir que publicou.
     */
    static void releaseIfDue(Context context, VideoStore.VideoItem item) {
        if (item == null || item.draft || !AccountSync.isSignedIn()) return;
        if (!"pending_review".equals(item.status)) return;
        if (ModerationStore.isSuspended(context) || ModerationStore.isBannedLocally(context)) {
            return;
        }
        long age = System.currentTimeMillis() - item.createdAt;
        if (age < 61_000L) return;
        java.util.Map<String, Object> update = new java.util.HashMap<>();
        update.put("status", "approved");
        update.put("updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp());
        FirebaseBackend.videoDocument(item.id).update(update)
                .addOnSuccessListener(ignored -> {
                    VideoStore.updateStatus(context, item.id, "approved");
                    VideoStore.updateSyncState(context, item.id, "synced");
                })
                .addOnFailureListener(error -> {
                    // Regra nova ainda não publicada ou bloqueio no servidor:
                    // continua em análise e tenta de novo ao abrir/voltar.
                });
    }

    /**
     * Libera vídeos públicos em análise há mais de 1 minuto, mesmo se o
     * dono trocou de conta logo depois de publicar. A regra nova permite
     * a qualquer conta logada só virar pending_review -> approved depois
     * de 60s, sem banimento/suspensão do dono; nenhum outro campo muda.
     */
    static void releaseDueRemote(String ownerUid) {
        if (!AccountSync.isSignedIn()) return;
        com.google.firebase.firestore.Query query = FirebaseBackend.videosCollection()
                .whereEqualTo("visibility", "public")
                .whereEqualTo("status", "pending_review");
        if (ownerUid != null && !ownerUid.isEmpty()) {
            query = query.whereEqualTo("ownerUid", ownerUid);
        }
        query.limit(50).get()
                .addOnSuccessListener(snapshot -> {
                    long now = System.currentTimeMillis();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        com.google.firebase.Timestamp ts = doc.getTimestamp("createdAt");
                        if (ts == null || now - ts.toDate().getTime() < 61_000L) continue;
                        java.util.Map<String, Object> update = new java.util.HashMap<>();
                        update.put("status", "approved");
                        update.put("updatedAt",
                                com.google.firebase.firestore.FieldValue.serverTimestamp());
                        doc.getReference().update(update);
                    }
                })
                .addOnFailureListener(ignored -> {});
    }

    /** Vídeos públicos aprovados do servidor, para o feed de outra conta. */
    static void fetchApproved(FetchCallback callback) {
        if (!AccountSync.isSignedIn()) {
            callback.onError("Entre na sua conta para ver vídeos de outras pessoas.");
            return;
        }
        releaseDueRemote(null);
        // 0.47.12: feed rápido (meta: resultado em até 5 s). Aprovados
        // e em-análise-vencidos buscam em paralelo, não um depois do
        // outro; o resultado sai assim que os aprovados chegam e os
        // vencidos só entram se chegarem antes/junto.
        final List<VideoStore.VideoItem> approved = new ArrayList<>();
        final List<VideoStore.VideoItem> due = new ArrayList<>();
        final boolean[] done = {false, false};
        final boolean[] delivered = {false};
        Runnable deliver = () -> {
            if (delivered[0]) return;
            delivered[0] = true;
            java.util.Set<String> seen = new java.util.HashSet<>();
            List<VideoStore.VideoItem> all = new ArrayList<>();
            for (VideoStore.VideoItem v : approved) if (seen.add(v.id)) all.add(v);
            for (VideoStore.VideoItem v : due) if (seen.add(v.id)) all.add(v);
            if (all.isEmpty()) {
                callback.onError("Ainda não consegui buscar os vídeos do "
                        + "servidor. Confira a internet e tente de novo.");
            } else {
                callback.onResult(all);
            }
        };
        fetchApprovedFast(videos -> {
            approved.addAll(videos);
            done[0] = true;
            // Aprovados na mão: entrega já, sem esperar os vencidos.
            // Se vier vazio, espera os vencidos antes de desistir.
            if (!approved.isEmpty() || done[1]) deliver.run();
        });
        fetchDuePendingList(null, videos -> {
            due.addAll(videos);
            done[1] = true;
            if (done[0]) deliver.run();
        });
    }

    // Aprovados em ordem aleatória de verdade: começa num ponto
    // sorteado do randomOrder gravado na semeadura e limita a 30
    // documentos — resposta leve e rápida do Firebase, feed misturado
    // por autor, sem baixar a coleção inteira. Sem o índice composto,
    // cai para a consulta simples com o mesmo limite.
    private static void fetchApprovedFast(
            java.util.function.Consumer<List<VideoStore.VideoItem>> done) {
        double start = Math.random();
        FirebaseBackend.videosCollection()
                .whereEqualTo("visibility", "public")
                .whereEqualTo("status", "approved")
                .orderBy("randomOrder")
                .startAt(start)
                .limit(20)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<VideoStore.VideoItem> videos = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        VideoStore.VideoItem video = fromDocument(doc);
                        if (video != null) videos.add(video);
                    }
                    if (videos.size() >= 8) {
                        done.accept(videos);
                        return;
                    }
                    // Perto do fim da faixa sorteada: completa do início.
                    FirebaseBackend.videosCollection()
                            .whereEqualTo("visibility", "public")
                            .whereEqualTo("status", "approved")
                            .orderBy("randomOrder")
                            .startAt(0.0)
                            .limit(20)
                            .get()
                            .addOnSuccessListener(wrap -> {
                                java.util.Set<String> seen =
                                        new java.util.HashSet<>();
                                for (VideoStore.VideoItem v : videos) seen.add(v.id);
                                for (DocumentSnapshot doc : wrap.getDocuments()) {
                                    VideoStore.VideoItem video = fromDocument(doc);
                                    if (video != null && seen.add(video.id)) {
                                        videos.add(video);
                                    }
                                }
                                done.accept(videos);
                            })
                            .addOnFailureListener(e -> done.accept(videos));
                })
                .addOnFailureListener(e -> FirebaseBackend.videosCollection()
                        .whereEqualTo("visibility", "public")
                        .whereEqualTo("status", "approved")
                        .limit(20)
                        .get()
                        .addOnSuccessListener(snapshot -> {
                            List<VideoStore.VideoItem> videos = new ArrayList<>();
                            for (DocumentSnapshot doc : snapshot.getDocuments()) {
                                VideoStore.VideoItem video = fromDocument(doc);
                                if (video != null) videos.add(video);
                            }
                            java.util.Collections.shuffle(videos);
                            done.accept(videos);
                        })
                        .addOnFailureListener(e2 -> done.accept(new ArrayList<>())));
    }

    private static void fetchDuePendingList(String ownerUid,
            java.util.function.Consumer<List<VideoStore.VideoItem>> done) {
        com.google.firebase.firestore.Query query = FirebaseBackend.videosCollection()
                .whereEqualTo("visibility", "public")
                .whereEqualTo("status", "pending_review");
        if (ownerUid != null && !ownerUid.isEmpty()) {
            query = query.whereEqualTo("ownerUid", ownerUid);
        }
        query.limit(10).get()
                .addOnSuccessListener(snapshot -> {
                    long now = System.currentTimeMillis();
                    List<VideoStore.VideoItem> videos = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        long created = createdAtMillis(doc);
                        if (created <= 0 || now - created < 61_000L) continue;
                        VideoStore.VideoItem video = fromDocument(doc);
                        if (video != null) {
                            video.status = "approved";
                            videos.add(video);
                        }
                    }
                    done.accept(videos);
                })
                .addOnFailureListener(e -> done.accept(new ArrayList<>()));
    }

    private static void fetchApprovedQuery(String ownerUid, FetchCallback callback) {
        com.google.firebase.firestore.Query query = FirebaseBackend.videosCollection()
                .whereEqualTo("visibility", "public")
                .whereEqualTo("status", "approved");
        if (ownerUid != null && !ownerUid.isEmpty()) {
            query = query.whereEqualTo("ownerUid", ownerUid);
        }
        query.limit(50).get()
                .addOnSuccessListener(snapshot -> {
                    List<VideoStore.VideoItem> videos = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        VideoStore.VideoItem video = fromDocument(doc);
                        if (video != null) videos.add(video);
                    }
                    // Em análise há mais de 1 minuto entra como publicado
                    // mesmo se a liberação ainda está a caminho.
                    fetchDuePending(ownerUid, videos, callback);
                })
                .addOnFailureListener(e -> fetchDuePending(ownerUid,
                        new ArrayList<>(), callback));
    }

    private static void fetchDuePending(String ownerUid,
                                        List<VideoStore.VideoItem> videos,
                                        FetchCallback callback) {
        com.google.firebase.firestore.Query query = FirebaseBackend.videosCollection()
                .whereEqualTo("visibility", "public")
                .whereEqualTo("status", "pending_review");
        if (ownerUid != null && !ownerUid.isEmpty()) {
            query = query.whereEqualTo("ownerUid", ownerUid);
        }
        query.limit(50).get()
                .addOnSuccessListener(snapshot -> {
                    long now = System.currentTimeMillis();
                    java.util.Set<String> seen = new java.util.HashSet<>();
                    for (VideoStore.VideoItem v : videos) seen.add(v.id);
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        long created = createdAtMillis(doc);
                        if (created <= 0 || now - created < 61_000L) continue;
                        VideoStore.VideoItem video = fromDocument(doc);
                        if (video != null && seen.add(video.id)) {
                            video.status = "approved";
                            videos.add(video);
                        }
                    }
                    videos.sort((a, b) -> Long.compare(b.createdAt, a.createdAt));
                    callback.onResult(videos);
                })
                .addOnFailureListener(e -> {
                    videos.sort((a, b) -> Long.compare(b.createdAt, a.createdAt));
                    if (videos.isEmpty()) callback.onError(friendlyFetchError(e));
                    else callback.onResult(videos);
                });
    }

    /** Vídeos públicos aprovados de um dono, para o perfil dele. */
    static void fetchApprovedByOwner(String ownerUid, FetchCallback callback) {
        if (!AccountSync.isSignedIn() || ownerUid == null || ownerUid.isEmpty()) {
            callback.onResult(new ArrayList<>());
            return;
        }
        releaseDueRemote(ownerUid);
        fetchApprovedQuery(ownerUid, callback);
    }


    // 0.47.17: cache local do último feed. Ao abrir, o aplicativo
    // mostra e toca estes vídeos na hora, sem esperar o Firebase;
    // a busca nova corre em paralelo e só acrescenta vídeos.
    static void saveFeedCache(Context context,
                              List<VideoStore.VideoItem> videos) {
        if (context == null || videos == null || videos.isEmpty()) return;
        new Thread(() -> {
            try {
                org.json.JSONArray array = new org.json.JSONArray();
                int count = 0;
                for (VideoStore.VideoItem v : videos) {
                    if (count >= 30) break;
                    if (v == null || v.id == null || v.uri == null
                            || v.uri.isEmpty()) continue;
                    org.json.JSONObject o = new org.json.JSONObject();
                    o.put("id", v.id); o.put("uri", v.uri);
                    o.put("title", v.title == null ? "" : v.title);
                    o.put("caption", v.caption == null ? "" : v.caption);
                    o.put("createdAt", v.createdAt);
                    o.put("ownerName", v.ownerName == null ? "" : v.ownerName);
                    o.put("ownerId", v.ownerId == null ? "" : v.ownerId);
                    o.put("ownerUsername",
                            v.ownerUsername == null ? "" : v.ownerUsername);
                    o.put("thumbnailUrl",
                            v.thumbnailUrl == null ? "" : v.thumbnailUrl);
                    o.put("category", v.category == null ? "" : v.category);
                    o.put("durationSeconds", v.durationSeconds);
                    o.put("allowDownload", v.allowDownload);
                    o.put("aiContent", v.aiContent);
                    o.put("baseLikes", v.baseLikes);
                    o.put("baseComments", v.baseComments);
                    o.put("baseShares", v.baseShares);
                    o.put("coverColor", v.coverColor);
                    array.put(o); count++;
                }
                if (count > 0) {
                    VideoStore.prefs(context).edit()
                            .putString("feed_cache_v1", array.toString())
                            .apply();
                }
            } catch (Exception ignored) { }
        }).start();
    }

    static List<VideoStore.VideoItem> loadFeedCache(Context context) {
        List<VideoStore.VideoItem> result = new ArrayList<>();
        if (context == null) return result;
        try {
            String raw = VideoStore.prefs(context)
                    .getString("feed_cache_v1", "[]");
            org.json.JSONArray array = new org.json.JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                org.json.JSONObject o = array.optJSONObject(i);
                if (o == null) continue;
                String uri = o.optString("uri", "");
                if (uri.isEmpty()) continue;
                VideoStore.VideoItem v = new VideoStore.VideoItem(
                        o.optString("id", ""), uri,
                        o.optString("title", "Vídeo"),
                        o.optString("caption", ""), false,
                        o.optLong("createdAt", 0L),
                        o.optString("ownerName", "Criador Via Láxia"), "",
                        false, o.optBoolean("allowDownload", false),
                        o.optBoolean("aiContent", false),
                        o.optInt("baseLikes", 0),
                        o.optInt("baseComments", 0),
                        o.optInt("baseShares", 0));
                v.ownerId = o.optString("ownerId", v.ownerId);
                v.ownerUsername = o.optString("ownerUsername", "");
                v.thumbnailUrl = o.optString("thumbnailUrl", "");
                String category = o.optString("category", "");
                if (!category.isEmpty()) v.category = category;
                v.durationSeconds = o.optLong("durationSeconds", -1L);
                int cover = o.optInt("coverColor", 0);
                if (cover != 0) v.coverColor = cover;
                v.remote = true;
                v.status = "approved";
                result.add(v);
            }
        } catch (Exception ignored) { }
        return result;
    }

    private static VideoStore.VideoItem fromDocument(DocumentSnapshot doc) {
        if (doc == null || !doc.exists()) return null;
        String ownerUid = text(doc, "ownerUid");
        String ownerName = text(doc, "ownerName");
        if (ownerName.isEmpty()) ownerName = "Criador Via Láxia";
        String playbackUrl = text(doc, "playbackUrl");
        if (!playbackUrl.startsWith("https://")) playbackUrl = "";
        // 0.47.11: vídeo semeado guarda playbackUrl como página de
        // assistir (youtube.com/watch?v=...) e o tocável em embedUrl.
        // Sem preferir o embed, o feed tentava tocar a página no
        // VideoView e o vídeo semeado aparecia preto/sem tocar.
        String embedUrl = text(doc, "embedUrl");
        if (embedUrl.startsWith("https://www.youtube.com/embed/")) {
            playbackUrl = embedUrl;
        } else {
            playbackUrl = youtubeEmbedUrl(playbackUrl);
        }
        long createdAt = createdAtMillis(doc);
        VideoStore.VideoItem video = new VideoStore.VideoItem(
                doc.getId(), playbackUrl,
                text(doc, "title").isEmpty() || "Vídeo sem título".equals(text(doc, "title"))
                        ? ownerName : text(doc, "title"),
                text(doc, "caption"), false, createdAt,
                ownerName, "", ownerUid.equals(AccountSync.currentUid()),
                Boolean.TRUE.equals(doc.getBoolean("allowDownload")),
                Boolean.TRUE.equals(doc.getBoolean("generatedByAi")),
                (int) Math.min(Integer.MAX_VALUE, number(doc, "likeCount")),
                (int) Math.min(Integer.MAX_VALUE, number(doc, "commentCount")),
                (int) Math.min(Integer.MAX_VALUE, number(doc, "viewCount")));
        Boolean audio = doc.getBoolean("allowAudioDownload");
        video.allowAudioDownload = audio != null ? audio : video.allowDownload;
        video.allowVideoOnlyDownload = Boolean.TRUE.equals(doc.getBoolean("allowVideoOnlyDownload"));
        video.aiInterference = Boolean.TRUE.equals(doc.getBoolean("aiInterference"));
        video.forbidShare = Boolean.TRUE.equals(doc.getBoolean("forbidShare"));
        video.forbidComments = Boolean.TRUE.equals(doc.getBoolean("forbidComments"));
        video.ownerId = ownerUid;
        video.ownerUsername = ProfileStore.normalizeUsername(text(doc, "ownerUsername"));
        Long durationSeconds = doc.getLong("durationSeconds");
        if (durationSeconds != null) video.durationSeconds = durationSeconds;
        video.thumbnailUrl = text(doc, "thumbnailUrl");
        video.remote = true;
        video.filePending = playbackUrl.isEmpty();
        video.status = text(doc, "status");
        String category = text(doc, "category");
        if (!category.isEmpty()) video.category = displayCategory(category);
        String coverIcon = text(doc, "coverIcon");
        if (!coverIcon.isEmpty()) video.coverIcon = coverIcon;
        Long coverColor = doc.getLong("coverColor");
        if (coverColor != null && coverColor != 0) video.coverColor = coverColor.intValue();
        return video;
    }


    // watch/shorts/youtu.be -> embed tocável no mini-player do feed.
    private static String youtubeEmbedUrl(String url) {
        if (url == null || url.isEmpty()) return "";
        String id = "";
        int watch = url.indexOf("watch?v=");
        int shorts = url.indexOf("/shorts/");
        int shortHost = url.indexOf("youtu.be/");
        if (watch >= 0) id = url.substring(watch + 8);
        else if (shorts >= 0) id = url.substring(shorts + 8);
        else if (shortHost >= 0) id = url.substring(shortHost + 9);
        else return url;
        int cut = id.length();
        for (char sep : new char[]{'&', '?', '#', '/'}) {
            int at = id.indexOf(sep);
            if (at >= 0 && at < cut) cut = at;
        }
        id = id.substring(0, cut).trim();
        return id.isEmpty() ? url : "https://www.youtube.com/embed/" + id;
    }

    // Categoria semeada vem minúscula/sem acento (alegria, musica):
    // mostra com o nome que o aplicativo usa nas telas.
    private static String displayCategory(String category) {
        String clean = category.trim().toLowerCase(java.util.Locale.ROOT);
        switch (clean) {
            case "alegria": return "Alegria";
            case "tristeza": return "Tristeza";
            case "saudade": return "Saudade";
            case "musica": case "música": case "musicas": case "músicas":
                return "Músicas";
            case "comedia": case "comédia": return "Comédia";
            case "drama": return "Drama";
            case "paz": return "Paz";
            case "emocao": case "emoção": return "Emoção";
            default:
                return clean.isEmpty() ? category
                        : Character.toUpperCase(clean.charAt(0)) + clean.substring(1);
        }
    }

    // createdAt pode vir como Timestamp (servidor) ou número (milissegundos,
    // vídeos antigos/semeados): os dois contam para liberar o pendente.
    private static long createdAtMillis(DocumentSnapshot doc) {
        try {
            com.google.firebase.Timestamp ts = doc.getTimestamp("createdAt");
            if (ts != null) return ts.toDate().getTime();
        } catch (Exception ignored) {
        }
        Long millis = null;
        try { millis = doc.getLong("createdAt"); } catch (Exception ignored) {}
        return millis == null ? 0 : millis;
    }

    private static String text(DocumentSnapshot doc, String field) {
        String value = doc.getString(field);
        return value == null ? "" : value.trim();
    }

    private static long number(DocumentSnapshot doc, String field) {
        Long value = doc.getLong(field);
        return value == null ? 0 : Math.max(0, value);
    }

    private static String pendingMessage(Exception e) {
        if (isPermissionDenied(e)) {
            return "Vídeo salvo neste aparelho, em análise local. O registro no servidor "
                    + "ainda não foi feito: as regras do Firestore precisam ser publicadas "
                    + "no Firebase. Outra conta ainda não consegue assistir.";
        }
        return "Vídeo salvo neste aparelho, em análise local. Não deu para registrar no "
                + "servidor agora; outra conta ainda não consegue assistir.";
    }

    static String friendlyFetchError(Exception e) {
        if (isPermissionDenied(e)) {
            return "Vídeos de outras pessoas ainda não estão ativos: as regras do "
                    + "Firestore precisam ser publicadas no Firebase.";
        }
        if (e instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) e).getCode()
                        == FirebaseFirestoreException.Code.UNAVAILABLE) {
            return "Sem internet para buscar vídeos de outras pessoas agora.";
        }
        return "Não deu para buscar vídeos de outras pessoas agora.";
    }

    private static boolean isPermissionDenied(Exception e) {
        if (e instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) e).getCode()
                        == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            return true;
        }
        return e != null && String.valueOf(e.getMessage()).contains("PERMISSION_DENIED");
    }
}
