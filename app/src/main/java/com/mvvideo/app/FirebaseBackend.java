package com.mvvideo.app;

import android.content.Context;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Estrutura segura do backend do Via Láxia (perfis e interações).
 *
 * Modelo de dados no Firestore:
 * - users/{uid}                      perfil PÚBLICO mínimo (sem e-mail/telefone)
 * - users/{uid}/private/account      dados privados, só o dono lê/escreve
 * - users/{uid}/private/faceVerification  status da verificação facial
 *                                    (sem foto/base64; só status, consentimento
 *                                    e caminho privado da foto)
 * - Storage users/{uid}/private/face/verification.jpg
 *                                    foto facial PRIVADA do dono; nunca pública,
 *                                    nunca no perfil; cliente só envia, não lê;
 *                                    comparação de duplicidade só no servidor
 * - faceReferences/{uid}             referência facial protegida, escrita e
 *                                    leitura SÓ do servidor/serviço facial;
 *                                    o aplicativo nunca lê nem escreve aqui
 * - users/{uid}/following/{target}   quem a pessoa segue
 * - users/{uid}/followers/{follower} espelho de seguidores
 * - users/{uid}/blocked/{target}     bloqueios, só o dono lê
 * - users/{uid}/savedVideos/{video}  vídeos salvos, só o dono lê
 * - usernames/{username}             reserva do @ único -> { uid }
 * - videos/{videoId}                 vídeo (visibility, status de moderação)
 * - videos/{videoId}/likes/{uid}     curtidas
 * - videos/{videoId}/comments/{id}   comentários
 * - conversations/{id}/messages/{id} conversas e mensagens entre participantes
 * - reports/{reportId}               denúncias (usuário cria, não lê)
 * - moderation/{uid}                 advertências, suspensão de 7 dias
 *                                    (suspendedFrom/suspendedUntil) e banimento;
 *                                    leitura do dono, escrita só da moderação
 *
 * Estado do projeto MV VIDEO (2026-12-13): Authentication e-mail/senha
 * ativo, Firestore criado em modo de produção, regras fechadas ainda
 * pendentes de publicação no console e Storage pendente por exigir plano
 * Blaze. Conta e sincronização de perfil ficam em AccountSync.java.
 * Contadores (seguidores/curtidas/comentários), distintivo e status de
 * moderação devem ser mantidos por função/servidor, não pelo aplicativo.
 */
public final class FirebaseBackend {
    public static final String PROJECT_DISPLAY_NAME = "MV VIDEO";

    public static final String COLLECTION_USERS = "users";
    public static final String COLLECTION_USERNAMES = "usernames";
    public static final String COLLECTION_VIDEOS = "videos";
    public static final String COLLECTION_CONVERSATIONS = "conversations";
    public static final String COLLECTION_REPORTS = "reports";
    public static final String COLLECTION_MODERATION = "moderation";
    public static final String COLLECTION_FACE_REFERENCES = "faceReferences";

    public static final String SUBCOLLECTION_PRIVATE = "private";
    public static final String DOCUMENT_PRIVATE_ACCOUNT = "account";
    public static final String DOCUMENT_FACE_VERIFICATION = "faceVerification";
    public static final String SUBCOLLECTION_FOLLOWING = "following";
    public static final String SUBCOLLECTION_FOLLOWERS = "followers";
    public static final String SUBCOLLECTION_BLOCKED = "blocked";
    public static final String SUBCOLLECTION_SAVED_VIDEOS = "savedVideos";
    public static final String SUBCOLLECTION_LIKES = "likes";
    public static final String SUBCOLLECTION_COMMENTS = "comments";
    public static final String SUBCOLLECTION_MESSAGES = "messages";

    private FirebaseBackend() {
    }

    public static boolean isConfigured(Context context) {
        try {
            FirebaseApp app = FirebaseApp.initializeApp(context.getApplicationContext());
            return app != null
                    && app.getOptions().getApplicationId() != null
                    && !app.getOptions().getApplicationId().trim().isEmpty();
        } catch (Exception ignored) {
            return false;
        }
    }

    // Referências usadas por AccountSync (conta/perfil). Vídeos de usuários
    // não sobem pelo Storage nesta etapa (Blaze); ver VideoStorageGateway.
    public static FirebaseAuth auth() {
        return FirebaseAuth.getInstance();
    }

    public static FirebaseFirestore firestore() {
        return FirebaseFirestore.getInstance();
    }

    public static FirebaseStorage storage() {
        return FirebaseStorage.getInstance();
    }

    public static FirebaseMessaging messaging() {
        return FirebaseMessaging.getInstance();
    }

    // ---- Referências de perfil ----
    public static DocumentReference userDocument(String uid) {
        return firestore().collection(COLLECTION_USERS).document(uid);
    }

    public static DocumentReference privateAccountDocument(String uid) {
        return userDocument(uid).collection(SUBCOLLECTION_PRIVATE)
                .document(DOCUMENT_PRIVATE_ACCOUNT);
    }

    public static DocumentReference faceVerificationDocument(String uid) {
        return userDocument(uid).collection(SUBCOLLECTION_PRIVATE)
                .document(DOCUMENT_FACE_VERIFICATION);
    }

    public static DocumentReference usernameDocument(String username) {
        return firestore().collection(COLLECTION_USERNAMES)
                .document(ProfileStore.normalizeUsername(username));
    }

    public static CollectionReference followingCollection(String uid) {
        return userDocument(uid).collection(SUBCOLLECTION_FOLLOWING);
    }

    public static CollectionReference followersCollection(String uid) {
        return userDocument(uid).collection(SUBCOLLECTION_FOLLOWERS);
    }

    public static CollectionReference blockedCollection(String uid) {
        return userDocument(uid).collection(SUBCOLLECTION_BLOCKED);
    }

    public static CollectionReference savedVideosCollection(String uid) {
        return userDocument(uid).collection(SUBCOLLECTION_SAVED_VIDEOS);
    }

    // ---- Referências de vídeo e interação ----
    public static CollectionReference videosCollection() {
        return firestore().collection(COLLECTION_VIDEOS);
    }

    public static DocumentReference videoDocument(String videoId) {
        return videosCollection().document(videoId);
    }

    public static CollectionReference likesCollection(String videoId) {
        return videoDocument(videoId).collection(SUBCOLLECTION_LIKES);
    }

    public static CollectionReference commentsCollection(String videoId) {
        return videoDocument(videoId).collection(SUBCOLLECTION_COMMENTS);
    }

    public static CollectionReference conversationsCollection() {
        return firestore().collection(COLLECTION_CONVERSATIONS);
    }

    /** ID estável da conversa entre duas pessoas (ordem não importa). */
    public static String conversationId(String firstUid, String secondUid) {
        String[] pair = {firstUid, secondUid};
        Arrays.sort(pair);
        return pair[0] + "_" + pair[1];
    }

    public static DocumentReference conversationDocument(String firstUid, String secondUid) {
        return conversationsCollection().document(conversationId(firstUid, secondUid));
    }

    public static CollectionReference messagesCollection(String conversationId) {
        return conversationsCollection().document(conversationId)
                .collection(SUBCOLLECTION_MESSAGES);
    }

    public static CollectionReference reportsCollection() {
        return firestore().collection(COLLECTION_REPORTS);
    }

    // ---- Storage ----
    /** Caminho privado da foto facial: só o dono envia; leitura só do servidor. */
    public static String facePhotoStoragePath(String uid) {
        return "users/" + uid + "/private/face/verification.jpg";
    }

    public static StorageReference facePhotoReference(String uid) {
        return storage().getReference().child("users").child(uid)
                .child("private").child("face").child("verification.jpg");
    }

    public static StorageReference profilePhotoReference(String uid, String fileName) {
        return storage().getReference().child("users").child(uid).child("profile").child(fileName);
    }

    public static StorageReference videoFileReference(String uid, String videoId, String fileName) {
        return storage().getReference().child("videos").child(uid).child(videoId).child(fileName);
    }

    public static StorageReference videoThumbnailReference(String uid, String videoId, String fileName) {
        return storage().getReference().child("videos").child(uid).child(videoId)
                .child("thumb").child(fileName);
    }

    // ---- Formatos de dados (payloads) ----

    /**
     * Perfil público mínimo. E-mail, telefone, gênero e signo NÃO vão aqui;
     * ficam em users/{uid}/private/account. Contadores e distintivo são
     * mantidos pelo servidor e não são enviados pelo aplicativo.
     */
    public static Map<String, Object> userProfilePayload(String uid, String displayName,
                                                           String username, String bio,
                                                           String photoUrl, String instagram,
                                                           String twitter, String facebook,
                                                           String youtube,
                                                           String identification,
                                                           long memberNumber) {
        Map<String, Object> data = new HashMap<>();
        data.put("uid", uid);
        data.put("displayName", safe(displayName, 80));
        // Chave de busca pública (nome sem acento/caixa) para outra conta
        // achar este perfil pelo nome em Adicionar amigos. Só nome público.
        data.put("searchName", safe(PublicProfileSearch.searchKey(displayName), 80));
        data.put("username", ProfileStore.normalizeUsername(username));
        // Nome de identificação pesquisável (Gabriel03, Matheus2ML):
        // primeiro nome + número de entrada, sem muitos zeros.
        String cleanIdentification = safe(identification, 40);
        data.put("identification", cleanIdentification);
        data.put("identificationKey",
                ProfileStore.identificationKey(cleanIdentification));
        data.put("memberNumber", Math.max(0, memberNumber));
        data.put("bio", safe(bio, 300));
        data.put("photoUrl", safe(photoUrl, 500));
        String ig = safe(instagram).replace("@", "");
        data.put("instagram", ig.matches("[A-Za-z0-9._]*") ? safe(ig, 30) : "");
        data.put("twitter", safe(safe(twitter).replace("@", ""), 100));
        data.put("facebook", safe(facebook, 200));
        data.put("youtube", safe(youtube, 200));
        data.put("updatedAt", FieldValue.serverTimestamp());
        return data;
    }

    /** Dados privados da conta: somente o dono lê e escreve (regras). */
    public static Map<String, Object> privateAccountPayload(String email, String phone,
                                                              String gender, String sign,
                                                              String nickname, String age) {
        Map<String, Object> data = new HashMap<>();
        String cleanEmail = safe(email, 254);
        data.put("email", cleanEmail.matches("^[^@ ]+@[^@ ]+\\.[^@ ]+$") ? cleanEmail : "");
        data.put("phone", safe(phone, 20));
        data.put("gender", safe(gender, 40));
        data.put("sign", safe(sign, 40));
        data.put("nickname", safe(nickname, 40));
        try {
            int ageValue = Integer.parseInt(safe(age));
            if (ageValue >= 5 && ageValue <= 120) data.put("age", ageValue);
        } catch (Exception ignored) {
        }
        data.put("updatedAt", FieldValue.serverTimestamp());
        return data;
    }

    /**
     * Status da verificação facial (users/{uid}/private/faceVerification).
     * Nunca leva foto do rosto, base64 nem referência facial: a foto vai para
     * o Storage privado (users/{uid}/private/face/verification.jpg) e a
     * referência/comparação de contas duplicadas fica em faceReferences/{uid},
     * só do servidor/serviço facial. Até o serviço estar ligado,
     * duplicateCheck fica "pending_server" (não fingir que já compara).
     * status: "photo_uploaded_pending_duplicate_check" quando a foto subiu,
     * ou "photo_upload_pending_firebase_activation" quando o Storage/regras
     * ainda não estão ativos no Firebase.
     */
    public static Map<String, Object> faceVerificationPayload(String uid, long consentAt,
                                                                boolean photoUploaded,
                                                                long photoUploadedAt) {
        Map<String, Object> data = new HashMap<>();
        data.put("status", photoUploaded
                ? "photo_uploaded_pending_duplicate_check"
                : "photo_upload_pending_firebase_activation");
        data.put("method", "on_device_face_presence_private_photo");
        data.put("duplicateCheck", "pending_server");
        data.put("consentAt", consentAt);
        data.put("photoStoragePath", facePhotoStoragePath(uid));
        data.put("photoUploadedAt", photoUploaded ? photoUploadedAt : 0L);
        data.put("updatedAt", FieldValue.serverTimestamp());
        return data;
    }

    /** Reserva do @ único: usernames/{username} -> { uid, username }. */
    public static Map<String, Object> usernamePayload(String uid, String username) {
        Map<String, Object> data = new HashMap<>();
        data.put("uid", uid);
        data.put("username", ProfileStore.normalizeUsername(username));
        data.put("createdAt", FieldValue.serverTimestamp());
        return data;
    }

    public static Map<String, Object> followPayload(String followerUid, String targetUid) {
        Map<String, Object> data = new HashMap<>();
        data.put("followerUid", followerUid);
        data.put("targetUid", targetUid);
        data.put("createdAt", FieldValue.serverTimestamp());
        return data;
    }

    public static Map<String, Object> blockPayload(String ownerUid, String targetUid) {
        Map<String, Object> data = new HashMap<>();
        data.put("ownerUid", ownerUid);
        data.put("targetUid", targetUid);
        data.put("createdAt", FieldValue.serverTimestamp());
        return data;
    }

    public static Map<String, Object> savedVideoPayload(String uid, String videoId) {
        Map<String, Object> data = new HashMap<>();
        data.put("uid", uid);
        data.put("videoId", videoId);
        data.put("createdAt", FieldValue.serverTimestamp());
        return data;
    }

    public static Map<String, Object> videoPayload(String ownerUid, String ownerName,
                                                     String ownerUsername, String title,
                                                     String caption, String category,
                                                     String storagePath, boolean isPublic,
                                                     boolean allowDownload,
                                                     boolean generatedByAi) {
        Map<String, Object> data = new HashMap<>();
        data.put("ownerUid", ownerUid);
        // Nome/@ públicos do dono, para feed e perfil de outra conta.
        data.put("ownerName", safe(ownerName, 80));
        data.put("ownerUsername", ProfileStore.normalizeUsername(ownerUsername));
        data.put("title", safe(title).isEmpty() || "Vídeo sem título".equals(safe(title))
                ? safe(ownerName, 160).isEmpty() ? "Via Láxia" : safe(ownerName, 160)
                : safe(title, 160));
        // Título normalizado para a busca no Firebase (publicações novas).
        data.put("searchTitle", PublicProfileSearch.searchKey(safe(title, 160)));
        data.put("caption", safe(caption, 1000));
        data.put("category", safe(category).isEmpty() ? "Alegria" : safe(category, 60));
        data.put("storagePath", safe(storagePath, 500));
        data.put("coverIcon", "▶");
        data.put("coverColor", 0xFF263238);
        // Arquivo ainda neste aparelho até ligar o armazenamento gratuito
        // sem cartão (docs/VIDEO_STORAGE.md); playbackUrl só entra https
        // quando o arquivo estiver no armazenamento.
        data.put("storageStatus", "pending_storage");
        data.put("playbackUrl", "");
        data.put("visibility", isPublic ? "public" : "private");
        data.put("allowDownload", allowDownload);
        data.put("generatedByAi", generatedByAi);
        data.put("status", "pending_review");
        data.put("likeCount", 0);
        data.put("commentCount", 0);
        data.put("viewCount", 0);
        data.put("createdAt", FieldValue.serverTimestamp());
        data.put("updatedAt", FieldValue.serverTimestamp());
        return data;
    }

    public static Map<String, Object> likePayload(String uid) {
        Map<String, Object> data = new HashMap<>();
        data.put("uid", uid);
        data.put("createdAt", FieldValue.serverTimestamp());
        return data;
    }

    public static Map<String, Object> commentPayload(String authorUid, String text) {
        Map<String, Object> data = new HashMap<>();
        data.put("authorUid", authorUid);
        data.put("text", safe(text));
        data.put("status", "visible");
        data.put("createdAt", FieldValue.serverTimestamp());
        return data;
    }

    public static Map<String, Object> conversationPayload(String firstUid, String secondUid) {
        List<String> participants = new ArrayList<>();
        String[] pair = {firstUid, secondUid};
        Arrays.sort(pair);
        participants.add(pair[0]);
        if (!pair[0].equals(pair[1])) participants.add(pair[1]);
        Map<String, Object> data = new HashMap<>();
        data.put("participantUids", participants);
        data.put("lastMessageText", "");
        data.put("createdAt", FieldValue.serverTimestamp());
        data.put("updatedAt", FieldValue.serverTimestamp());
        return data;
    }

    public static Map<String, Object> messagePayload(String senderUid, String text) {
        Map<String, Object> data = new HashMap<>();
        data.put("senderUid", senderUid);
        data.put("text", safe(text));
        data.put("createdAt", FieldValue.serverTimestamp());
        return data;
    }

    /**
     * Denúncia: targetType é "profile", "video", "comment" ou "message".
     * O usuário cria a denúncia, mas não lê nem altera pelo aplicativo;
     * a moderação revisa no console/servidor.
     */
    public static Map<String, Object> reportPayload(String reporterUid, String targetType,
                                                      String targetId, String targetOwnerUid,
                                                      String reason, String details,
                                                      long targetMemberNumber,
                                                      String targetUsername) {
        Map<String, Object> data = new HashMap<>();
        data.put("reporterUid", reporterUid);
        data.put("targetType", safe(targetType));
        data.put("targetId", safe(targetId));
        data.put("targetOwnerUid", safe(targetOwnerUid));
        data.put("reason", safe(reason));
        data.put("details", safe(details));
        data.put("targetMemberNumber", Math.max(0, targetMemberNumber));
        data.put("targetUsername", safe(targetUsername, 30));
        data.put("status", "new");
        data.put("createdAt", FieldValue.serverTimestamp());
        return data;
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }

    private static String safe(String value, int max) {
        String clean = safe(value);
        return clean.length() <= max ? clean : clean.substring(0, max);
    }
}
