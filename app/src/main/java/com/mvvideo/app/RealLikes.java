package com.mvvideo.app;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Curtidas reais em videos/{videoId}/likes/{uid}, formato já permitido
 * pelas regras publicadas. O dono escuta as curtidas dos vídeos dele e
 * recebe "Fulano curtiu seu vídeo" quase na mesma hora (app aberto).
 */
final class RealLikes {
    interface Callback {
        void onSuccess(boolean liked);
        void onError(String message);
    }

    interface LikesCallback {
        void onResult(List<String> likerUids, boolean likedByMe);
        void onError(String message);
    }

    private RealLikes() {}

    static void setLiked(String videoId, boolean like, Callback callback) {
        String myUid = AccountSync.currentUid();
        if (myUid.isEmpty() || videoId == null || videoId.isEmpty()) {
            callback.onError("Entre na sua conta para curtir.");
            return;
        }
        if (like) {
            Map<String, Object> data = new HashMap<>();
            data.put("uid", myUid);
            data.put("createdAt", FieldValue.serverTimestamp());
            FirebaseBackend.likesCollection(videoId).document(myUid).set(data)
                    .addOnSuccessListener(ignored -> callback.onSuccess(true))
                    .addOnFailureListener(error -> callback.onError(friendlyError(error)));
        } else {
            FirebaseBackend.likesCollection(videoId).document(myUid).delete()
                    .addOnSuccessListener(ignored -> callback.onSuccess(false))
                    .addOnFailureListener(error -> callback.onError(friendlyError(error)));
        }
    }

    static ListenerRegistration listen(String videoId, LikesCallback callback) {
        if (videoId == null || videoId.isEmpty()) return null;
        String myUid = AccountSync.currentUid();
        return FirebaseBackend.likesCollection(videoId).limit(500)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        callback.onError(friendlyError(error));
                        return;
                    }
                    List<String> likers = new ArrayList<>();
                    boolean mine = false;
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            likers.add(doc.getId());
                            if (doc.getId().equals(myUid)) mine = true;
                        }
                    }
                    callback.onResult(likers, mine);
                });
    }

    static void count(String videoId, LikesCallback callback) {
        if (videoId == null || videoId.isEmpty()) {
            callback.onResult(new ArrayList<>(), false);
            return;
        }
        String myUid = AccountSync.currentUid();
        FirebaseBackend.likesCollection(videoId).limit(500).get()
                .addOnSuccessListener(snapshot -> {
                    List<String> likers = new ArrayList<>();
                    boolean mine = false;
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            likers.add(doc.getId());
                            if (doc.getId().equals(myUid)) mine = true;
                        }
                    }
                    callback.onResult(likers, mine);
                })
                .addOnFailureListener(error -> callback.onError(friendlyError(error)));
    }

    static String friendlyError(Exception error) {
        if (error instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) error).getCode()
                        == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            return "O Firebase recusou a curtida agora. Confira se o vídeo "
                    + "já foi registrado no servidor e se ninguém bloqueou a outra conta.";
        }
        if (error instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) error).getCode()
                        == FirebaseFirestoreException.Code.UNAVAILABLE) {
            return "Sem internet agora. Tente curtir de novo quando voltar.";
        }
        return "Não deu para curtir agora. Tente de novo com internet.";
    }
}
