package com.mvvideo.app;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Comentários reais em videos/{videoId}/comments/{commentId}, formato já
 * permitido pelas regras publicadas. O dono escuta os comentários dos
 * vídeos dele e recebe o aviso quase na mesma hora (app aberto).
 */
final class RealComments {
    static final class Comment {
        String id = "";
        String authorUid = "";
        String text = "";
        long createdAt;
    }

    interface Callback {
        void onSuccess(Comment comment);
        void onError(String message);
    }

    interface CommentsCallback {
        void onResult(List<Comment> comments);
        void onError(String message);
    }

    private RealComments() {}

    static void send(String videoId, String rawText, Callback callback) {
        String myUid = AccountSync.currentUid();
        String text = CleanText.clean(rawText == null ? "" : rawText.trim());
        if (myUid.isEmpty() || videoId == null || videoId.isEmpty()) {
            callback.onError("Entre na sua conta para comentar.");
            return;
        }
        if (text.isEmpty()) {
            callback.onError("Escreva um comentário primeiro.");
            return;
        }
        if (text.length() > 1000) text = text.substring(0, 1000);
        Map<String, Object> data = new HashMap<>();
        data.put("authorUid", myUid);
        data.put("text", text);
        data.put("status", "visible");
        data.put("createdAt", FieldValue.serverTimestamp());
        data.put("editedAt", FieldValue.serverTimestamp());
        com.google.firebase.firestore.DocumentReference ref =
                FirebaseBackend.commentsCollection(videoId).document();
        final String finalText = text;
        ref.set(data)
                .addOnSuccessListener(ignored -> {
                    Comment comment = new Comment();
                    comment.id = ref.getId();
                    comment.authorUid = myUid;
                    comment.text = finalText;
                    comment.createdAt = System.currentTimeMillis();
                    callback.onSuccess(comment);
                })
                .addOnFailureListener(error -> callback.onError(friendlyError(error)));
    }

    static ListenerRegistration listen(String videoId, CommentsCallback callback) {
        if (videoId == null || videoId.isEmpty()) return null;
        return FirebaseBackend.commentsCollection(videoId).limit(300)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        callback.onError(friendlyError(error));
                        return;
                    }
                    List<Comment> comments = new ArrayList<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            Comment comment = new Comment();
                            comment.id = doc.getId();
                            String author = doc.getString("authorUid");
                            comment.authorUid = author == null ? "" : author;
                            String text = doc.getString("text");
                            comment.text = text == null ? "" : text;
                            com.google.firebase.Timestamp ts = doc.getTimestamp("createdAt");
                            comment.createdAt = ts == null ? 0 : ts.toDate().getTime();
                            if (!comment.text.isEmpty()) comments.add(comment);
                        }
                    }
                    Collections.sort(comments,
                            (a, b) -> Long.compare(a.createdAt, b.createdAt));
                    callback.onResult(comments);
                });
    }

    static String friendlyError(Exception error) {
        if (error instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) error).getCode()
                        == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            return "O Firebase recusou o comentário agora. Confira se o vídeo "
                    + "já foi registrado no servidor e se ninguém bloqueou a outra conta.";
        }
        if (error instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) error).getCode()
                        == FirebaseFirestoreException.Code.UNAVAILABLE) {
            return "Sem internet agora. Tente comentar de novo quando voltar.";
        }
        return "Não deu para comentar agora. Tente de novo com internet.";
    }
}
