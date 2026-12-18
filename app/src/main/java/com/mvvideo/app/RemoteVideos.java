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

    // 0.47.65 (ANR perfil): video pendente ja sincronizado nao
    // pode ser registrado de novo a cada 45 s. O set() renovava
    // createdAt/status no Firebase, a liberacao era recusada e
    // o ciclo repetia MediaMetadataRetriever + escrita sincrona
    // de preferencias na tela principal para sempre.
    private static final java.util.Set<String> REGISTER_IN_FLIGHT =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    private static final java.util.Map<String, Long> REGISTER_LAST_TRY =
            java.util.Collections.synchronizedMap(new java.util.HashMap<>());
    private static final java.util.concurrent.ExecutorService REGISTER_EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    // ANR (Marco): documento do Firebase se processa fora da
    // thread principal (7 fatias de 200 + recentes chegando
    // juntas nao podem segurar o toque/deslize). So o
    // resultado pronto volta para a tela.
    private static final java.util.concurrent.ExecutorService
            PROCESS_EXECUTOR =
            java.util.concurrent.Executors.newFixedThreadPool(2,
                    runnable -> {
                        Thread thread = new Thread(runnable,
                                "vialaxia-firebase");
                        thread.setDaemon(true);
                        return thread;
                    });
    private static final android.os.Handler MAIN_HANDLER =
            new android.os.Handler(
                    android.os.Looper.getMainLooper());

    private static void postMain(Runnable runnable) {
        MAIN_HANDLER.post(runnable);
    }

    /** Registra os metadados do vídeo publicado, se ainda não existirem. */
    static void registerPublished(Context context, VideoStore.VideoItem item,
                                  RegisterCallback callback) {
        if (item == null || item.draft) {
            registerPublishedNow(context, item, callback);
            return;
        }
        long now = System.currentTimeMillis();
        Long last = REGISTER_LAST_TRY.get(item.id);
        if (!REGISTER_IN_FLIGHT.add(item.id)
                || (last != null && now - last < 600_000L)) {
            callback.onPending("Publicacao ja esta sendo sincronizada.");
            return;
        }
        REGISTER_LAST_TRY.put(item.id, now);
        Context appContext = context.getApplicationContext();
        REGISTER_EXECUTOR.execute(() -> {
            try {
                registerPublishedNow(appContext, item, new RegisterCallback() {
                    @Override public void onRegistered(String message) {
                        REGISTER_IN_FLIGHT.remove(item.id);
                        callback.onRegistered(message);
                    }
                    @Override public void onPending(String message) {
                        REGISTER_IN_FLIGHT.remove(item.id);
                        callback.onPending(message);
                    }
                });
            } catch (Exception e) {
                REGISTER_IN_FLIGHT.remove(item.id);
                callback.onPending("Publicacao guardada neste aparelho.");
            }
        });
    }

    private static void registerPublishedNow(Context context, VideoStore.VideoItem item,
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
        // Toda publicação nasce com randomOrder: sem ele o vídeo
        // nunca entrava na busca aleatória do feed.
        if (!payload.containsKey("randomOrder")) {
            payload.put("randomOrder", Math.random());
        }
        // VIP Pro (Diamante): entrega maior de vídeos/lives.
        if ("vip_pro".equals(VideoStore.prefs(context)
                .getString("profile_vip_tier", ""))) {
            payload.put("distributionBoost", 2);
        }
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
                        payload.remove("randomOrder");
                        payload.remove("distributionBoost");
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
    private static volatile long lastPendingLocalCheckAt = 0L;

    static void registerPendingLocal(Context context) {
        if (!AccountSync.isSignedIn() || context == null) return;
        // 0.47.78 (ANR): o ciclo de 45 s chamava isto sem parar;
        // reler/parsear os vídeos locais e consultar pendentes
        // na tela principal disputava com o vídeo. No máximo a
        // cada 2 min e leitura local fora da thread principal.
        long now = System.currentTimeMillis();
        if (now - lastPendingLocalCheckAt < 120_000L) return;
        lastPendingLocalCheckAt = now;
        Context appContext = context.getApplicationContext();
        String uid = AccountSync.currentUid();
        REGISTER_EXECUTOR.execute(() -> {
            releaseDueRemote(null);
            for (VideoStore.VideoItem item : VideoStore.loadForAccount(appContext, uid, false)) {
                if (!item.own || item.draft) continue;
                if (!"pending_review".equals(item.status)) continue;
                if ("synced".equals(item.syncState)) {
                    releaseIfDue(appContext, item);
                    continue;
                }
                registerPublished(appContext, item, new RegisterCallback() {
                    @Override public void onRegistered(String message) {
                        releaseIfDue(appContext, item);
                    }
                    @Override public void onPending(String message) {}
                });
            }
        });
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
                    VideoStore.updateStatusAndSync(
                            context, item.id, "approved", "synced");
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
                .addOnSuccessListener(PROCESS_EXECUTOR, snapshot -> {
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

    // Vídeos novos aparecem de verdade: várias fatias aleatórias
    // (randomOrder) + os mais recentes, em paralelo, filtrando
    // público/aprovado/tocável. As consultas levam visibility e
    // status (as regras de lista exigem) — precisam do índice
    // composto visibility+status+randomOrder (e +createdAt para
    // recentes), em firestore.indexes.json. Sem o índice, cai na
    // reserva por igualdade paginada, que também traz centenas.
    private static void fetchApprovedFast(
            java.util.function.Consumer<List<VideoStore.VideoItem>> done) {
        final java.util.LinkedHashMap<String, VideoStore.VideoItem>
                merged = new java.util.LinkedHashMap<>();
        // Marco (18/12/2026): carregar mais vídeos. Seis fatias
        // aleatórias (antes quatro) + recentes, todas em paralelo
        // e deduplicadas por id; o teto de 6 s abaixo continua
        // valendo, então a tela não espera mais por isso.
        final int slices = 7;
        final int[] remaining = {slices};
        final boolean[] delivered = {false};
        Runnable finish = () -> {
            if (delivered[0]) return;
            delivered[0] = true;
            List<VideoStore.VideoItem> all =
                    new ArrayList<>(merged.values());
            java.util.Collections.shuffle(all);
            done.accept(all);
        };
        // Não segura o feed: entrega o que chegou em até 6 s.
        new android.os.Handler(android.os.Looper.getMainLooper())
                .postDelayed(() -> {
                    if (!merged.isEmpty()) finish.run();
                }, 6000L);
        java.util.function.Consumer<List<VideoStore.VideoItem>> slice =
                videos -> {
                    for (VideoStore.VideoItem v : videos) {
                        merged.put(v.id, v);
                    }
                    if (--remaining[0] <= 0) {
                        if (merged.isEmpty()) {
                            fetchApprovedEqualityFallback(done);
                        } else {
                            finish.run();
                        }
                    }
                };
        for (int i = 0; i < 6; i++) {
            fetchByRandomOrder(Math.random(), slice);
        }
        fetchRecentApproved(slice);
    }

    private static void collectApproved(
            com.google.firebase.firestore.QuerySnapshot snapshot,
            List<VideoStore.VideoItem> out) {
        if (snapshot == null) return;
        for (DocumentSnapshot doc : snapshot.getDocuments()) {
            if (!"public".equals(text(doc, "visibility"))
                    || !"approved".equals(text(doc, "status"))) {
                continue;
            }
            VideoStore.VideoItem video = fromDocument(doc);
            if (video != null && video.durationSeconds <= 60) {
                out.add(video);
            }
        }
    }

    private static void fetchByRandomOrder(double start,
            java.util.function.Consumer<List<VideoStore.VideoItem>> done) {
        FirebaseBackend.videosCollection()
                .whereEqualTo("visibility", "public")
                .whereEqualTo("status", "approved")
                .orderBy("randomOrder")
                .startAt(start)
                .limit(200)
                .get()
                .addOnSuccessListener(PROCESS_EXECUTOR, snapshot -> {
                    List<VideoStore.VideoItem> videos = new ArrayList<>();
                    collectApproved(snapshot, videos);
                    // Perto do fim da faixa: completa do início.
                    if (videos.size() < 40 && start > 0.0) {
                        FirebaseBackend.videosCollection()
                                .whereEqualTo("visibility", "public")
                                .whereEqualTo("status", "approved")
                                .orderBy("randomOrder")
                                .startAt(0.0)
                                .limit(200)
                                .get()
                                .addOnSuccessListener(PROCESS_EXECUTOR, wrap -> {
                                    collectApproved(wrap, videos);
                                    postMain(() -> done.accept(videos));
                                })
                                .addOnFailureListener(
                                        e -> done.accept(videos));
                    } else {
                        postMain(() -> done.accept(videos));
                    }
                })
                .addOnFailureListener(e -> done.accept(new ArrayList<>()));
    }

    private static void fetchRecentApproved(
            java.util.function.Consumer<List<VideoStore.VideoItem>> done) {
        FirebaseBackend.videosCollection()
                .whereEqualTo("visibility", "public")
                .whereEqualTo("status", "approved")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(200)
                .get()
                .addOnSuccessListener(PROCESS_EXECUTOR, snapshot -> {
                    List<VideoStore.VideoItem> videos = new ArrayList<>();
                    collectApproved(snapshot, videos);
                    postMain(() -> done.accept(videos));
                })
                .addOnFailureListener(e -> done.accept(new ArrayList<>()));
    }

    // Reserva sem índice composto: igualdade visibility+status
    // paginada (até 2.000 documentos), embaralhada no aparelho.
    private static void fetchApprovedEqualityFallback(
            java.util.function.Consumer<List<VideoStore.VideoItem>> done) {
        fetchEqualityPage(null, new ArrayList<>(), 0, done);
    }

    private static void fetchEqualityPage(
            DocumentSnapshot after,
            List<VideoStore.VideoItem> collected, int page,
            java.util.function.Consumer<List<VideoStore.VideoItem>> done) {
        Query query = FirebaseBackend.videosCollection()
                .whereEqualTo("visibility", "public")
                .whereEqualTo("status", "approved")
                .limit(500);
        if (after != null) query = query.startAfter(after);
        query.get()
                .addOnSuccessListener(PROCESS_EXECUTOR, snapshot -> {
                    collectApproved(snapshot, collected);
                    if (snapshot != null
                            && snapshot.size() >= 500 && page < 3) {
                        fetchEqualityPage(
                                snapshot.getDocuments().get(
                                        snapshot.size() - 1),
                                collected, page + 1, done);
                    } else {
                        java.util.Collections.shuffle(collected);
                        postMain(() -> done.accept(collected));
                    }
                })
                .addOnFailureListener(e -> {
                    java.util.Collections.shuffle(collected);
                    postMain(() -> done.accept(collected));
                });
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
                .addOnSuccessListener(PROCESS_EXECUTOR, snapshot -> {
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
                    postMain(() -> done.accept(videos));
                })
                .addOnFailureListener(e -> done.accept(new ArrayList<>()));
    }

    private static void fetchApprovedQuery(String ownerUid, FetchCallback callback) {
        // 0.47.44: consulta só por ownerUid (índice simples). A antiga
        // visibility+status+ownerUid exigia índice composto e, somada
        // ao descarte de vídeo sem URL tocável, esvaziava o perfil de
        // quem publicou pelo aplicativo (arquivo pending_storage).
        FirebaseBackend.videosCollection()
                .whereEqualTo("ownerUid", ownerUid)
                .limit(100)
                .get()
                .addOnSuccessListener(PROCESS_EXECUTOR, snapshot -> {
                    List<VideoStore.VideoItem> videos = new ArrayList<>();
                    long now = System.currentTimeMillis();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        if (!"public".equals(text(doc, "visibility"))) continue;
                        String status = text(doc, "status");
                        boolean approved = "approved".equals(status);
                        boolean duePending = "pending_review".equals(status)
                                && createdAtMillis(doc) > 0
                                && now - createdAtMillis(doc) >= 61_000L;
                        if (!approved && !duePending) continue;
                        VideoStore.VideoItem video = fromDocument(doc, true);
                        if (video != null) {
                            if (duePending) video.status = "approved";
                            videos.add(video);
                        }
                    }
                    videos.sort((a, b) -> Long.compare(b.createdAt, a.createdAt));
                    postMain(() -> callback.onResult(videos));
                })
                .addOnFailureListener(e -> callback.onError(friendlyFetchError(e)));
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


    // 0.47.22: COMPARTIMENTO local de vídeos dentro do Via Láxia.
    // Guarda no aparelho uma lista grande (até 300) de vídeos do
    // Firebase — informações + miniaturas em disco, sem baixar os
    // vídeos inteiros. Ao abrir, e quando o Firebase falhar ou
    // demorar, o próprio aplicativo responde do compartimento e
    // toca na hora enquanto busca atrás. Cada busca nova ACUMULA
    // no compartimento (não substitui), então ele enche sozinho
    // com o uso e com a tarefa em segundo plano.
    // 0.47.65 (Marco: todos prontos): compartimento guarda o
    // catalogo inteiro tocavel (3.876) so de informacoes +
    // miniaturas, sem baixar os arquivos dos videos. Parse e
    // gravacao sempre fora da tela principal.
    private static final int COMPARTMENT_MAX = 4000;

    private static String canonicalVideoKey(String uri) {
        if (uri == null) return "";
        String clean = uri.trim().toLowerCase(java.util.Locale.ROOT);
        String embed = "https://www.youtube.com/embed/";
        if (clean.startsWith(embed)) {
            String id = clean.substring(embed.length());
            int cut = id.length();
            for (char sep : new char[]{'?', '&', '#', '/'}) {
                int i = id.indexOf(sep);
                if (i >= 0 && i < cut) cut = i;
            }
            return "yt:" + id.substring(0, cut);
        }
        int q = clean.indexOf('?');
        if (q >= 0) clean = clean.substring(0, q);
        int hash = clean.indexOf('#');
        if (hash >= 0) clean = clean.substring(0, hash);
        return "uri:" + clean;
    }

    private static java.io.File compartmentFile(Context context) {
        return new java.io.File(context.getFilesDir(),
                "feed_compartment_v2.json");
    }

    // 0.47.70 (ANR): um salvamento de catalogo por vez. Sem
    // isto, chamadas juntas re-parseavam 4.000 videos, baixavam
    // 120 miniaturas em dobro e disputavam o mesmo arquivo tmp.
    private static final java.util.concurrent.atomic.AtomicBoolean
            SAVE_CACHE_RUNNING =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    static void saveFeedCache(Context context,
                              List<VideoStore.VideoItem> videos) {
        if (context == null || videos == null || videos.isEmpty()) return;
        if (!SAVE_CACHE_RUNNING.compareAndSet(false, true)) return;
        new Thread(() -> {
            try {
                // Começa pelo que já está no compartimento e junta
                // os novos na frente, sem repetir.
                java.util.LinkedHashMap<String, org.json.JSONObject> all =
                        new java.util.LinkedHashMap<>();
                java.util.Set<String> keys = new java.util.HashSet<>();
                for (VideoStore.VideoItem v : videos) {
                    if (!keys.add(canonicalVideoKey(v.uri))) continue;
                    org.json.JSONObject o = compartmentJson(v);
                    if (o != null) all.put(v.id, o);
                }
                for (VideoStore.VideoItem v : loadFeedCache(context)) {
                    if (!all.containsKey(v.id)
                            && keys.add(canonicalVideoKey(v.uri))) {
                        org.json.JSONObject o = compartmentJson(v);
                        if (o != null) all.put(v.id, o);
                    }
                    if (all.size() >= COMPARTMENT_MAX) break;
                }
                org.json.JSONArray array = new org.json.JSONArray();
                int count = 0;
                for (org.json.JSONObject o : all.values()) {
                    if (count++ >= COMPARTMENT_MAX) break;
                    array.put(o);
                }
                if (array.length() == 0) return;
                java.io.File file = compartmentFile(context);
                java.io.File tmp = new java.io.File(
                        context.getFilesDir(), "feed_compartment_v2.tmp");
                java.io.FileWriter writer = new java.io.FileWriter(tmp);
                writer.write(array.toString());
                writer.close();
                if (!tmp.renameTo(file)) {
                    java.io.FileWriter direct =
                            new java.io.FileWriter(file);
                    direct.write(array.toString());
                    direct.close();
                    tmp.delete();
                }
                // Espelho leve nas preferências (primeiros 60) como
                // reserva se o arquivo sumir.
                org.json.JSONArray mirror = new org.json.JSONArray();
                for (int i = 0; i < Math.min(60, array.length()); i++) {
                    mirror.put(array.get(i));
                }
                VideoStore.prefs(context).edit()
                        .putString("feed_cache_v1", mirror.toString())
                        .apply();
                prefetchThumbnails(context, videos);
            } catch (Exception ignored) {
            } finally {
                SAVE_CACHE_RUNNING.set(false);
            }
        }).start();
    }

    private static org.json.JSONObject compartmentJson(
            VideoStore.VideoItem v) {
        try {
            if (v == null || v.id == null || v.id.isEmpty()
                    || !isPlayableFeedUri(v.uri)) return null;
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
            return o;
        } catch (Exception e) {
            return null;
        }
    }

    // Miniaturas dos próximos vídeos já no aparelho: abrir e
    // deslizar mostram imagem na hora, nunca tela preta.
    private static void prefetchThumbnails(Context context,
            List<VideoStore.VideoItem> videos) {
        try {
            java.io.File dir = new java.io.File(
                    context.getCacheDir(), "thumbs");
            dir.mkdirs();
            int done = 0;
            for (VideoStore.VideoItem v : videos) {
                if (done >= 24) break;
                String thumbUrl = v.thumbnailUrl != null
                        && v.thumbnailUrl.startsWith("https://")
                        ? v.thumbnailUrl : "";
                if (thumbUrl.isEmpty()
                        && v.uri != null
                        && v.uri.startsWith(
                                "https://www.youtube.com/embed/")) {
                    String id = v.uri.substring(
                            "https://www.youtube.com/embed/".length());
                    int cut = id.length();
                    for (char sep : new char[]{'?', '&', '#', '/'}) {
                        int i = id.indexOf(sep);
                        if (i >= 0 && i < cut) cut = i;
                    }
                    thumbUrl = "https://i.ytimg.com/vi/"
                            + id.substring(0, cut) + "/hqdefault.jpg";
                }
                if (thumbUrl.isEmpty()) continue;
                java.io.File file = new java.io.File(dir,
                        Math.abs(thumbUrl.hashCode()) + "_hd.jpg");
                if (file.isFile() && file.length() > 0) continue;
                try {
                    java.net.HttpURLConnection conn =
                            (java.net.HttpURLConnection)
                                    new java.net.URL(thumbUrl)
                                            .openConnection();
                    conn.setConnectTimeout(4000);
                    conn.setReadTimeout(4000);
                    java.io.InputStream in = conn.getInputStream();
                    java.io.FileOutputStream out =
                            new java.io.FileOutputStream(file);
                    byte[] buffer = new byte[8192];
                    int read;
                    int total = 0;
                    while ((read = in.read(buffer)) > 0) {
                        total += read;
                        if (total > 512 * 1024) break;
                        out.write(buffer, 0, read);
                    }
                    out.close();
                    in.close();
                    conn.disconnect();
                    done++;
                } catch (Exception ignored) { }
            }
        } catch (Exception ignored) { }
    }

    static List<VideoStore.VideoItem> loadFeedCache(Context context) {
        List<VideoStore.VideoItem> result = new ArrayList<>();
        if (context == null) return result;
        java.util.Set<String> seen = new java.util.HashSet<>();
        // Compartimento em arquivo primeiro; reserva das
        // preferências depois. Formato que não toca (webm preso
        // de versões anteriores) é descartado aqui também.
        String[] raws = new String[2];
        try {
            java.io.File file = compartmentFile(context);
            if (file.isFile() && file.length() > 0) {
                java.io.FileInputStream in =
                        new java.io.FileInputStream(file);
                java.io.ByteArrayOutputStream bytes =
                        new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    bytes.write(buffer, 0, read);
                }
                in.close();
                raws[0] = bytes.toString("UTF-8");
            }
        } catch (Exception ignored) { }
        raws[1] = VideoStore.prefs(context)
                .getString("feed_cache_v1", "[]");
        for (String raw : raws) {
            if (raw == null || raw.isEmpty()) continue;
            try {
                org.json.JSONArray array = new org.json.JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    if (result.size() >= COMPARTMENT_MAX) break;
                    org.json.JSONObject o = array.optJSONObject(i);
                    if (o == null) continue;
                    String id = o.optString("id", "");
                    String uri = o.optString("uri", "");
                    if (id.isEmpty() || seen.contains(id)
                            || seen.contains(
                                    canonicalVideoKey(uri))) {
                        continue;
                    }
                    seen.add(id);
                    seen.add(canonicalVideoKey(uri));
                    if (!isPlayableFeedUri(uri)) continue;
                    VideoStore.VideoItem v = new VideoStore.VideoItem(
                            id, uri,
                            o.optString("title", "Vídeo"),
                            o.optString("caption", ""), false,
                            o.optLong("createdAt", 0L),
                            o.optString("ownerName",
                                    "Criador Via Láxia"), "",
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
                    v.durationSeconds =
                            o.optLong("durationSeconds", -1L);
                    int cover = o.optInt("coverColor", 0);
                    if (cover != 0) v.coverColor = cover;
                    v.remote = true;
                    v.status = "approved";
                    result.add(v);
                }
            } catch (Exception ignored) { }
        }
        // 0.47.24: compartimento privado embutido no APK
        // (assets/feed_catalog.json, gerado do Firestore): o feed
        // nasce dele e toca de imediato na primeira abertura,
        // mesmo se o Firebase falhar ou demorar. O usuário não
        // acessa a pasta; vê os vídeos pela tela, com os perfis,
        // curtir/descurtir e baixar normalmente. A busca no
        // Firebase corre atrás e mistura/atualiza.
        for (VideoStore.VideoItem v : loadEmbeddedCatalog(context)) {
            if (seen.contains(v.id)
                    || seen.contains(canonicalVideoKey(v.uri))) {
                continue;
            }
            seen.add(v.id);
            seen.add(canonicalVideoKey(v.uri));
            result.add(v);
        }
        return result;
    }

    private static List<VideoStore.VideoItem> embeddedCatalog;

    private static synchronized List<VideoStore.VideoItem>
            loadEmbeddedCatalog(Context context) {
        if (embeddedCatalog != null) return embeddedCatalog;
        List<VideoStore.VideoItem> result = new ArrayList<>();
        java.util.Set<String> embeddedKeys = new java.util.HashSet<>();
        try {
            java.io.InputStream in = context.getAssets()
                    .open("feed_catalog.json");
            java.io.ByteArrayOutputStream bytes =
                    new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int read;
            while ((read = in.read(buffer)) > 0) {
                bytes.write(buffer, 0, read);
            }
            in.close();
            org.json.JSONArray array =
                    new org.json.JSONArray(bytes.toString("UTF-8"));
            for (int i = 0; i < array.length(); i++) {
                org.json.JSONObject o = array.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "");
                String uri = o.optString("uri", "");
                if (id.isEmpty() || !isPlayableFeedUri(uri)
                        || !embeddedKeys.add(
                                canonicalVideoKey(uri))) {
                    continue;
                }
                VideoStore.VideoItem v = new VideoStore.VideoItem(
                        id, uri,
                        o.optString("title", "Vídeo"),
                        o.optString("caption", ""), false, 0L,
                        o.optString("ownerName", "Criador Via Láxia"),
                        "", false,
                        o.optBoolean("allowDownload", false),
                        o.optBoolean("aiContent", false),
                        o.optInt("baseLikes", 0),
                        o.optInt("baseComments", 0),
                        o.optInt("baseShares", 0));
                v.ownerId = o.optString("ownerId", "");
                v.ownerUsername = o.optString("ownerUsername", "");
                v.thumbnailUrl = o.optString("thumbnailUrl", "");
                String category = o.optString("category", "");
                if (!category.isEmpty()) {
                    v.category = displayCategory(category);
                }
                v.durationSeconds = o.optLong("durationSeconds", -1L);
                v.remote = true;
                v.status = "approved";
                result.add(v);
            }
        } catch (Exception ignored) { }
        if (!result.isEmpty()) embeddedCatalog = result;
        return result;
    }

    // 0.47.22: formato que o aparelho toca de verdade no feed.
    // Os vídeos Wikimedia entraram todos em .webm (VP9/Opus, arquivo
    // original pesado): o VideoView de muitos aparelhos não prepara
    // esse formato e a tela ficava preta para sempre. WebM/OGV/MOV
    // de fora ficam fora do feed; YouTube embed e MP4/M4V tocam.
    static boolean isPlayableFeedUri(String uri) {
        if (uri == null || uri.isEmpty()) return false;
        if (uri.startsWith("https://www.youtube.com/embed/")) return true;
        if (!uri.startsWith("https://")) return false;
        String clean = uri.toLowerCase(java.util.Locale.ROOT);
        int q = clean.indexOf('?');
        if (q >= 0) clean = clean.substring(0, q);
        int hash = clean.indexOf('#');
        if (hash >= 0) clean = clean.substring(0, hash);
        // MP4/M4V direto + streaming HLS (.m3u8) e MPEG-DASH
        // (.mpd) pelo Media3/ExoPlayer (módulos gratuitos).
        return clean.endsWith(".mp4") || clean.endsWith(".m4v")
                || clean.endsWith(".m3u8") || clean.endsWith(".mpd");
    }

    private static VideoStore.VideoItem fromDocument(DocumentSnapshot doc) {
        return fromDocument(doc, false);
    }

    // 0.47.44: no perfil do dono, publicação pública aprovada aparece
    // mesmo sem arquivo no servidor (pending_storage): capa/título na
    // grade, sem sumir. No feed continua fora, para não dar tela preta.
    private static VideoStore.VideoItem fromDocument(DocumentSnapshot doc,
                                                     boolean allowFilePending) {
        if (doc == null || !doc.exists()) return null;
        String ownerUid = text(doc, "ownerUid");
        String ownerName = text(doc, "ownerName");
        if (ownerName.isEmpty()) ownerName = "Criador Via Láxia";
        // 0.47.23: vídeo aprovado com URL reproduzível toca direto,
        // venha ela de onde vier. Semeado guarda a página em
        // playbackUrl e o tocável em embedUrl; outras fontes podem
        // usar videoUrl/url/sourceUrl/fileUrl/downloadUrl. Só cai
        // como "arquivo pendente" quem realmente não tem URL nenhuma
        // — e esse nem entra nas listas (ver abaixo).
        String playbackUrl = "";
        for (String field : new String[]{"embedUrl", "playbackUrl",
                "videoUrl", "url", "sourceUrl", "fileUrl",
                "downloadUrl"}) {
            String candidate = youtubeEmbedUrl(text(doc, field));
            if (isPlayableFeedUri(candidate)) {
                playbackUrl = candidate;
                break;
            }
        }
        // Sem URL reproduzível (arquivo de usuário ainda fora do
        // armazenamento, ou formato que o aparelho não toca): fora
        // do feed e das listas. Antes entrava como "arquivo
        // pendente", ficava preto e ao tocar mostrava o aviso de
        // armazenamento gratuito — inclusive para vídeo que está
        // no Firebase. Agora pula em silêncio para o próximo.
        if (playbackUrl.isEmpty() && !allowFilePending) return null;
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
        Long boost = doc.getLong("distributionBoost");
        video.distributionBoost = boost == null ? 0
                : (int) Math.max(0, Math.min(2, boost));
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
