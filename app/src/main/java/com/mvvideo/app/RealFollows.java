package com.mvvideo.app;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Seguir/deixar de seguir reais entre contas.
 *
 * users/{meuUid}/following/{outroUid}
 * users/{outroUid}/followers/{meuUid}
 *
 * Os dois documentos são gravados/apagados juntos. A conta seguida
 * escuta users/{uid dela}/followers e recebe o aviso quase em tempo
 * real enquanto o aplicativo está aberto, e ao abrir Mensagens.
 * Contadores do perfil continuam do servidor; a tela conta os
 * documentos following/followers quando as regras permitem listar.
 */
final class RealFollows {
    static final class Follower {
        String uid = "";
        long createdAt;
    }

    interface Callback {
        void onSuccess(boolean following);
        void onError(String message);
    }

    interface StateCallback {
        void onResult(boolean following);
        void onError(String message);
    }

    interface FollowersCallback {
        void onResult(List<Follower> followers);
        void onError(String message);
    }

    interface CountCallback {
        void onResult(long followers, long following);
        void onError(String message);
    }

    private RealFollows() {}

    static void setFollowing(String otherUid, boolean follow, Callback callback) {
        String myUid = AccountSync.currentUid();
        if (myUid.isEmpty()) {
            callback.onError("Entre na sua conta para seguir outra conta.");
            return;
        }
        if (otherUid == null || otherUid.isEmpty() || otherUid.equals(myUid)) {
            callback.onError("Abra o perfil real da outra conta para seguir.");
            return;
        }
        FirebaseFirestore db = FirebaseBackend.firestore();
        WriteBatch batch = db.batch();
        if (follow) {
            Map<String, Object> data = new HashMap<>();
            data.put("followerUid", myUid);
            data.put("targetUid", otherUid);
            data.put("createdAt", FieldValue.serverTimestamp());
            batch.set(FirebaseBackend.followingCollection(myUid).document(otherUid), data);
            batch.set(FirebaseBackend.followersCollection(otherUid).document(myUid), data);
        } else {
            batch.delete(FirebaseBackend.followingCollection(myUid).document(otherUid));
            batch.delete(FirebaseBackend.followersCollection(otherUid).document(myUid));
        }
        batch.commit()
                .addOnSuccessListener(ignored -> callback.onSuccess(follow))
                .addOnFailureListener(error -> callback.onError(friendlyError(error)));
    }

    static void isFollowing(String otherUid, StateCallback callback) {
        String myUid = AccountSync.currentUid();
        if (myUid.isEmpty() || otherUid == null || otherUid.isEmpty()) {
            callback.onResult(false);
            return;
        }
        FirebaseBackend.followingCollection(myUid).document(otherUid).get()
                .addOnSuccessListener(doc ->
                        callback.onResult(doc != null && doc.exists()))
                .addOnFailureListener(error -> callback.onError(friendlyError(error)));
    }

    /** Escuta quem segue a conta conectada (notificação de novo seguidor). */
    static ListenerRegistration listenMyFollowers(FollowersCallback callback) {
        String myUid = AccountSync.currentUid();
        if (myUid.isEmpty()) {
            callback.onError("Entre na sua conta para ver novos seguidores.");
            return null;
        }
        return FirebaseBackend.followersCollection(myUid)
                .limit(200)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        callback.onError(friendlyError(error));
                        return;
                    }
                    List<Follower> followers = new ArrayList<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            Follower follower = new Follower();
                            follower.uid = doc.getId();
                            com.google.firebase.Timestamp ts = doc.getTimestamp("createdAt");
                            follower.createdAt = ts == null ? 0 : ts.toDate().getTime();
                            if (!follower.uid.isEmpty()) followers.add(follower);
                        }
                    }
                    Collections.sort(followers,
                            (a, b) -> Long.compare(b.createdAt, a.createdAt));
                    callback.onResult(followers);
                });
    }

    /** Quem segue esta conta (lista pública para outra conta ver e seguir). */
    static void listFollowers(String uid, FollowersCallback callback) {
        listPeople(FirebaseBackend.followersCollection(uid), callback);
    }

    /** Quem esta conta segue (lista pública para outra conta ver e seguir). */
    static void listFollowing(String uid, FollowersCallback callback) {
        listPeople(FirebaseBackend.followingCollection(uid), callback);
    }

    private static void listPeople(
            com.google.firebase.firestore.CollectionReference collection,
            FollowersCallback callback) {
        collection.limit(200).get()
                .addOnSuccessListener(snapshot -> {
                    List<Follower> people = new ArrayList<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            Follower person = new Follower();
                            person.uid = doc.getId();
                            com.google.firebase.Timestamp ts = doc.getTimestamp("createdAt");
                            person.createdAt = ts == null ? 0 : ts.toDate().getTime();
                            if (!person.uid.isEmpty()) people.add(person);
                        }
                    }
                    Collections.sort(people,
                            (a, b) -> Long.compare(b.createdAt, a.createdAt));
                    callback.onResult(people);
                })
                .addOnFailureListener(error -> callback.onError(friendlyError(error)));
    }

    /** Contadores reais contando documentos (sem mexer nos contadores do servidor). */
    static void counts(String uid, CountCallback callback) {
        if (uid == null || uid.isEmpty()) {
            callback.onResult(0, 0);
            return;
        }
        FirebaseBackend.followersCollection(uid).limit(500).get()
                .addOnSuccessListener(followers ->
                        FirebaseBackend.followingCollection(uid).limit(500).get()
                                .addOnSuccessListener(following -> callback.onResult(
                                        followers == null ? 0 : followers.size(),
                                        following == null ? 0 : following.size()))
                                .addOnFailureListener(error ->
                                        callback.onError(friendlyError(error))))
                .addOnFailureListener(error -> callback.onError(friendlyError(error)));
    }

    static String friendlyError(Exception error) {
        if (error instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code code =
                    ((FirebaseFirestoreException) error).getCode();
            if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return "O Firebase recusou seguir agora. Confira se as duas contas "
                        + "sincronizaram o perfil e se ninguém bloqueou a outra.";
            }
            if (code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                return "Sem internet agora. Tente seguir de novo quando voltar.";
            }
        }
        return "Não deu para seguir agora. Tente de novo com internet.";
    }
}
