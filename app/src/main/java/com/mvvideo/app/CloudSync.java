package com.mvvideo.app;

import java.util.HashMap;
import java.util.Map;

/**
 * Sincronização automática dos dados registrados no aplicativo para o
 * Firebase, em até 30 segundos (na hora, com internet): salvos, bloqueios
 * e denúncias. Perfil, vídeos, curtidas, comentários, seguir e mensagens
 * já gravam direto nas suas coleções.
 */
final class CloudSync {
    private CloudSync() {}

    static void setSaved(String videoId, boolean saved) {
        String uid = AccountSync.currentUid();
        if (uid.isEmpty() || videoId == null || videoId.isEmpty()) return;
        if (saved) {
            FirebaseBackend.savedVideosCollection(uid).document(videoId)
                    .set(FirebaseBackend.savedVideoPayload(uid, videoId));
        } else {
            FirebaseBackend.savedVideosCollection(uid).document(videoId).delete();
        }
    }

    static void setBlocked(String targetUid, boolean blocked) {
        String uid = AccountSync.currentUid();
        if (uid.isEmpty() || targetUid == null || targetUid.isEmpty()
                || targetUid.equals(uid)) return;
        if (blocked) {
            FirebaseBackend.blockedCollection(uid).document(targetUid)
                    .set(FirebaseBackend.blockPayload(uid, targetUid));
        } else {
            FirebaseBackend.blockedCollection(uid).document(targetUid).delete();
        }
    }

    static void sendReport(String targetType, String targetId,
                           String targetOwnerUid, String reason, String details) {
        String uid = AccountSync.currentUid();
        if (uid.isEmpty()) return;
        Map<String, Object> data = new HashMap<>(FirebaseBackend.reportPayload(
                uid, targetType, targetId,
                targetOwnerUid == null || targetOwnerUid.isEmpty()
                        ? "desconhecido" : targetOwnerUid,
                reason, details));
        FirebaseBackend.reportsCollection().document().set(data);
    }
}
