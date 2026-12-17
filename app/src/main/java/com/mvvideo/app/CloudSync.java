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

    // 0.47.35: denúncia registrada no Firebase com o número único do
    // denunciado. O documento é determinístico (denunciado_denunciante):
    // a mesma pessoa denunciando de novo não conta duas vezes — só
    // denúncias de pessoas diferentes somam para o bloqueio permanente
    // (2 denúncias, regra do Marco, aplicado no Apoio).
    static void sendReport(String targetType, String targetId,
                           String targetOwnerUid, String reason, String details,
                           long targetMemberNumber, String targetUsername) {
        String uid = AccountSync.currentUid();
        if (uid.isEmpty() || targetOwnerUid == null
                || targetOwnerUid.isEmpty()
                || targetOwnerUid.equals(uid)) return;
        Map<String, Object> data = new HashMap<>(FirebaseBackend.reportPayload(
                uid, targetType, targetId, targetOwnerUid,
                reason, details, targetMemberNumber, targetUsername));
        FirebaseBackend.reportsCollection()
                .document(targetOwnerUid + "_" + uid).set(data);
    }
}
