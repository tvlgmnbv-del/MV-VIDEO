package com.mvvideo.app;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Mensagens reais entre contas no Firestore.
 *
 * conversations/{uidA_uidB}
 *   participantUids, lastMessageText, createdAt, updatedAt
 * conversations/{id}/messages/{messageId}
 *   senderUid, text, createdAt
 *
 * É exatamente o formato permitido pelas regras fechadas já publicadas.
 * A conversa é criada antes da primeira mensagem; depois, mensagem e
 * resumo da conversa são gravados juntos. Nada é fingido localmente:
 * sucesso só volta depois que o Firestore confirma a gravação.
 */
final class RealMessages {
    static final class Message {
        String id = "";
        String senderUid = "";
        String text = "";
        String kind = "text";
        String audioData = "";
        String mediaData = "";
        String mediaMime = "";
        long audioDurationMs;
        long createdAt;
        boolean pending;
    }

    static final class Conversation {
        String id = "";
        String otherUid = "";
        String lastMessageText = "";
        String lastSenderUid = "";
        long updatedAt;
    }

    interface MessagesCallback {
        void onResult(List<Message> messages);
        void onError(String message);
    }

    interface ConversationsCallback {
        void onResult(List<Conversation> conversations);
        void onError(String message);
    }

    interface SendCallback {
        void onSuccess(Message message);
        void onError(String message);
    }

    private interface EnsureCallback {
        void onReady(String conversationId);
        void onError(String message);
    }

    private RealMessages() {}

    static String conversationId(String firstUid, String secondUid) {
        return FirebaseBackend.conversationId(firstUid, secondUid);
    }

    /**
     * Escuta a conversa em tempo real. Se ela ainda não existe, cria o
     * documento da conversa primeiro (as regras exigem o pai para ler/
     * criar mensagens) e só então liga o listener.
     */
    static ListenerRegistration listen(String otherUid, MessagesCallback callback) {
        String myUid = AccountSync.currentUid();
        if (myUid.isEmpty()) {
            callback.onError("Entre na sua conta para ver mensagens reais.");
            return null;
        }
        if (otherUid == null || otherUid.isEmpty() || otherUid.equals(myUid)) {
            callback.onError("Abra o perfil real da outra conta para conversar.");
            return null;
        }
        final ListenerRegistration[] holder = new ListenerRegistration[1];
        final boolean[] cancelled = {false};
        ensureConversation(myUid, otherUid, new EnsureCallback() {
            @Override public void onReady(String conversationId) {
                if (cancelled[0]) return;
                // Sem orderBy no servidor: ordena no aparelho e evita
                // depender de índice composto.
                // Últimas 300 (não as 300 mais antigas): em
                // conversa longa a mensagem nova não some.
                holder[0] = FirebaseBackend.messagesCollection(conversationId)
                        .orderBy("createdAt", Query.Direction.DESCENDING)
                        .limit(300)
                        .addSnapshotListener((snapshot, error) -> {
                            if (cancelled[0]) return;
                            if (error != null) {
                                callback.onError(friendlyError(error));
                                return;
                            }
                            List<Message> messages = new ArrayList<>();
                            if (snapshot != null) {
                                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                                    Message message = new Message();
                                    message.id = doc.getId();
                                    message.senderUid = text(doc, "senderUid");
                                    message.text = text(doc, "text");
                                    message.kind = text(doc, "kind");
                                    if (message.kind.isEmpty()) {
                                        message.kind = "text";
                                    }
                                    String audio = doc.getString("audioData");
                                    message.audioData = audio == null
                                            ? "" : audio;
                                    String media = doc.getString("mediaData");
                                    message.mediaData = media == null
                                            ? "" : media;
                                    message.mediaMime = text(doc, "mediaMime");
                                    Long audioDuration =
                                            doc.getLong("audioDurationMs");
                                    message.audioDurationMs =
                                            audioDuration == null
                                                    ? 0 : audioDuration;
                                    Long createdAt = doc.getLong("createdAt");
                                    message.createdAt = createdAt == null ? 0 : createdAt;
                                    message.pending = doc.getMetadata().hasPendingWrites();
                                    if (!message.text.isEmpty()
                                            || !message.audioData.isEmpty()
                                            || !message.mediaData.isEmpty()) {
                                        messages.add(message);
                                    }
                                }
                            }
                            Collections.sort(messages, (a, b) -> {
                                int byTime = Long.compare(a.createdAt, b.createdAt);
                                return byTime != 0 ? byTime : a.id.compareTo(b.id);
                            });
                            callback.onResult(messages);
                        });
            }

            @Override public void onError(String message) {
                if (!cancelled[0]) callback.onError(message);
            }
        });
        return () -> {
            cancelled[0] = true;
            if (holder[0] != null) holder[0].remove();
        };
    }

    /** Lista em tempo real as conversas reais da conta conectada. */
    static ListenerRegistration listenConversations(ConversationsCallback callback) {
        String myUid = AccountSync.currentUid();
        if (myUid.isEmpty()) {
            callback.onError("Entre na sua conta para ver suas conversas.");
            return null;
        }
        return FirebaseBackend.conversationsCollection()
                .whereArrayContains("participantUids", myUid)
                .limit(100)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        callback.onError(friendlyError(error));
                        return;
                    }
                    List<Conversation> conversations = new ArrayList<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            Conversation conversation = new Conversation();
                            conversation.id = doc.getId();
                            conversation.lastMessageText = text(doc, "lastMessageText");
                            conversation.lastSenderUid = text(doc, "lastSenderUid");
                            Long updatedAt = doc.getLong("updatedAt");
                            conversation.updatedAt = updatedAt == null ? 0 : updatedAt;
                            Object raw = doc.get("participantUids");
                            if (raw instanceof List) {
                                for (Object uid : (List<?>) raw) {
                                    String value = String.valueOf(uid);
                                    if (!value.equals(myUid) && !value.isEmpty()) {
                                        conversation.otherUid = value;
                                    }
                                }
                            }
                            if (!conversation.otherUid.isEmpty()) {
                                conversations.add(conversation);
                            }
                        }
                    }
                    Collections.sort(conversations,
                            (a, b) -> Long.compare(b.updatedAt, a.updatedAt));
                    callback.onResult(conversations);
                });
    }

    /**
     * Envia na hora ao tocar em Enviar. O callback de sucesso só chega
     * depois da gravação confirmada; quem chama limpa o campo só aí.
     * Se falhar, o texto continua no campo para tentar de novo sem
     * digitar outra vez.
     */
    static void send(String otherUid, String rawText, SendCallback callback) {
        String myUid = AccountSync.currentUid();
        // Filtro: remove xingamento e entrega a frase limpa, sem
        // bloquear a conversa inteira.
        String text = CleanText.clean(rawText == null ? "" : rawText.trim());
        if (myUid.isEmpty()) {
            callback.onError("Entre na sua conta para enviar mensagem.");
            return;
        }
        if (otherUid == null || otherUid.isEmpty() || otherUid.equals(myUid)) {
            callback.onError("Abra o perfil real da outra conta para enviar mensagem.");
            return;
        }
        if (text.isEmpty()) {
            callback.onError("Escreva uma mensagem primeiro.");
            return;
        }
        if (text.length() > 4000) {
            callback.onError("Mensagem muito longa. Encurte um pouco e envie de novo.");
            return;
        }
        ensureConversation(myUid, otherUid, new EnsureCallback() {
            @Override public void onReady(String conversationId) {
                long now = System.currentTimeMillis();
                DocumentReference messageRef = FirebaseBackend
                        .messagesCollection(conversationId).document();
                Map<String, Object> messageData = new HashMap<>();
                messageData.put("senderUid", myUid);
                messageData.put("text", text);
                messageData.put("createdAt", now);

                Map<String, Object> summary = new HashMap<>();
                summary.put("lastMessageText",
                        text.length() > 200 ? text.substring(0, 200) : text);
                summary.put("lastSenderUid", myUid);
                summary.put("updatedAt", now);

                FirebaseFirestore db = FirebaseBackend.firestore();
                WriteBatch batch = db.batch();
                batch.set(messageRef, messageData);
                batch.update(FirebaseBackend.conversationsCollection()
                        .document(conversationId), summary);
                batch.commit()
                        .addOnSuccessListener(ignored -> {
                            Message message = new Message();
                            message.id = messageRef.getId();
                            message.senderUid = myUid;
                            message.text = text;
                            message.createdAt = now;
                            callback.onSuccess(message);
                        })
                        .addOnFailureListener(error ->
                                callback.onError(friendlyError(error)));
            }

            @Override public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    // 0.47.44: áudio curto do bate-papo (base64 no documento,
    // até ~700 KB / 60 s), sem Storage/Blaze.
    static void sendAudio(String otherUid, String audioData,
                          long durationMs, SendCallback callback) {
        String myUid = AccountSync.currentUid();
        if (myUid.isEmpty() || otherUid == null || otherUid.isEmpty()
                || otherUid.equals(myUid)) {
            callback.onError("Abra o perfil real da outra conta "
                    + "para enviar áudio.");
            return;
        }
        if (audioData == null || audioData.isEmpty()
                || audioData.length() > 950_000) {
            callback.onError("Áudio grande demais (máximo 60 "
                    + "segundos). Grave um mais curto.");
            return;
        }
        ensureConversation(myUid, otherUid, new EnsureCallback() {
            @Override public void onReady(String conversationId) {
                long now = System.currentTimeMillis();
                DocumentReference messageRef = FirebaseBackend
                        .messagesCollection(conversationId).document();
                Map<String, Object> messageData = new HashMap<>();
                messageData.put("senderUid", myUid);
                messageData.put("text", "🎧 Áudio");
                messageData.put("kind", "audio");
                messageData.put("audioData", audioData);
                messageData.put("audioDurationMs", durationMs);
                messageData.put("createdAt", now);
                Map<String, Object> summary = new HashMap<>();
                summary.put("lastMessageText", "🎧 Áudio");
                summary.put("lastSenderUid", myUid);
                summary.put("updatedAt", now);
                WriteBatch batch = FirebaseBackend.firestore().batch();
                batch.set(messageRef, messageData);
                batch.update(FirebaseBackend.conversationsCollection()
                        .document(conversationId), summary);
                batch.commit()
                        .addOnSuccessListener(ignored -> {
                            Message message = new Message();
                            message.id = messageRef.getId();
                            message.senderUid = myUid;
                            message.text = "🎧 Áudio";
                            message.kind = "audio";
                            message.audioData = audioData;
                            message.audioDurationMs = durationMs;
                            message.createdAt = now;
                            callback.onSuccess(message);
                        })
                        .addOnFailureListener(error ->
                                callback.onError(friendlyError(error)));
            }
            @Override public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    // Foto/vídeo de verdade nos limites atuais (sem Storage):
    // arquivo curto comprimido em base64 no documento da
    // mensagem, igual ao áudio (teto ~950 mil caracteres).
    static void sendMedia(String otherUid, String kind,
                          String mediaData, String mediaMime,
                          String label, SendCallback callback) {
        String myUid = AccountSync.currentUid();
        if (myUid.isEmpty() || otherUid == null || otherUid.isEmpty()
                || otherUid.equals(myUid)) {
            callback.onError("Abra o perfil real da outra conta "
                    + "para enviar foto ou vídeo.");
            return;
        }
        if (mediaData == null || mediaData.isEmpty()
                || mediaData.length() > 950_000) {
            callback.onError("Arquivo grande demais para enviar "
                    + "agora. Escolha uma foto ou um vídeo bem "
                    + "curtinho.");
            return;
        }
        ensureConversation(myUid, otherUid, new EnsureCallback() {
            @Override public void onReady(String conversationId) {
                long now = System.currentTimeMillis();
                DocumentReference messageRef = FirebaseBackend
                        .messagesCollection(conversationId).document();
                Map<String, Object> messageData = new HashMap<>();
                messageData.put("senderUid", myUid);
                messageData.put("text", label);
                messageData.put("kind", kind);
                messageData.put("mediaData", mediaData);
                messageData.put("mediaMime",
                        mediaMime == null ? "" : mediaMime);
                messageData.put("createdAt", now);
                Map<String, Object> summary = new HashMap<>();
                summary.put("lastMessageText", label);
                summary.put("lastSenderUid", myUid);
                summary.put("updatedAt", now);
                WriteBatch batch = FirebaseBackend.firestore().batch();
                batch.set(messageRef, messageData);
                batch.update(FirebaseBackend.conversationsCollection()
                        .document(conversationId), summary);
                batch.commit()
                        .addOnSuccessListener(ignored -> {
                            Message message = new Message();
                            message.id = messageRef.getId();
                            message.senderUid = myUid;
                            message.text = label;
                            message.kind = kind;
                            message.mediaData = mediaData;
                            message.mediaMime = mediaMime == null
                                    ? "" : mediaMime;
                            message.createdAt = now;
                            callback.onSuccess(message);
                        })
                        .addOnFailureListener(error ->
                                callback.onError(friendlyError(error)));
            }
            @Override public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    private static void ensureConversation(String myUid, String otherUid,
                                           EnsureCallback callback) {
        String conversationId = conversationId(myUid, otherUid);
        DocumentReference ref = FirebaseBackend.conversationsCollection()
                .document(conversationId);
        ref.get()
                .addOnSuccessListener(snapshot -> {
                    if (snapshot != null && snapshot.exists()) {
                        callback.onReady(conversationId);
                        return;
                    }
                    long now = System.currentTimeMillis();
                    String[] pair = {myUid, otherUid};
                    Arrays.sort(pair);
                    Map<String, Object> data = new HashMap<>();
                    data.put("participantUids", Arrays.asList(pair[0], pair[1]));
                    data.put("lastMessageText", "");
                    data.put("createdAt", now);
                    data.put("updatedAt", now);
                    ref.set(data)
                            .addOnSuccessListener(ignored ->
                                    callback.onReady(conversationId))
                            .addOnFailureListener(error -> {
                                // Outra conta pode ter criado no mesmo instante:
                                // confere de novo antes de desistir.
                                ref.get()
                                        .addOnSuccessListener(second -> {
                                            if (second != null && second.exists()) {
                                                callback.onReady(conversationId);
                                            } else {
                                                callback.onError(friendlyError(error));
                                            }
                                        })
                                        .addOnFailureListener(secondError ->
                                                callback.onError(friendlyError(error)));
                            });
                })
                .addOnFailureListener(error -> {
                    // Conversa ainda não existe: nas regras antigas o get
                    // volta PERMISSION_DENIED (resource nulo). Tenta criar
                    // direto; a regra de create só aceita participante.
                    long now = System.currentTimeMillis();
                    String[] pair = {myUid, otherUid};
                    Arrays.sort(pair);
                    Map<String, Object> data = new HashMap<>();
                    data.put("participantUids", Arrays.asList(pair[0], pair[1]));
                    data.put("lastMessageText", "");
                    data.put("createdAt", now);
                    data.put("updatedAt", now);
                    ref.set(data)
                            .addOnSuccessListener(ignored ->
                                    callback.onReady(conversationId))
                            .addOnFailureListener(createError ->
                                    callback.onError(friendlyError(createError)));
                });
    }

    private static String text(DocumentSnapshot doc, String field) {
        String value = doc.getString(field);
        return value == null ? "" : value.trim();
    }

    static String friendlyError(Exception error) {
        if (error instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code code =
                    ((FirebaseFirestoreException) error).getCode();
            if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return "Não deu para enviar: o Firebase recusou esta conversa. "
                        + "Pode ser bloqueio entre as contas ou a proteção "
                        + "de menores (adulto não manda mensagem privada "
                        + "para menor). A mensagem não foi entregue. "
                        + "Seu texto ficou aqui, sem precisar digitar de novo.";
            }
            if (code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                return "Sem internet agora. Seu texto ficou aqui; toque em "
                        + "Enviar de novo quando a conexão voltar.";
            }
            if (code == FirebaseFirestoreException.Code.UNAUTHENTICATED) {
                return "Sua sessão saiu. Entre de novo na conta e toque em Enviar; "
                        + "seu texto ficou aqui.";
            }
        }
        return "Não deu para enviar agora. Seu texto ficou aqui, sem precisar "
                + "digitar de novo; toque em Enviar outra vez.";
    }
}
