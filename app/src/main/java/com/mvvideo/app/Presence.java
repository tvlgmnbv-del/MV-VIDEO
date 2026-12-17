package com.mvvideo.app;

import java.util.HashMap;
import java.util.Map;

/**
 * Presença online no Via Láxia (bolinha azul pequenininha no perfil).
 *
 * Com o aplicativo aberto, a conta grava no próprio perfil público do
 * Firebase (users/{uid}) apenas online=true e lastSeenAt=agora, a cada
 * 20 segundos (heartbeat). Ao sair/minimizar, grava online=false.
 * Quem lê considera online só se o último sinal foi há menos de 90
 * segundos, então aplicativo fechado sem aviso também some da bolinha.
 *
 * Sem localização, sem IP, sem nenhum dado privado: só "está no
 * aplicativo agora" e a hora do último sinal.
 *
 * Precisa das regras novas publicadas (campos online/lastSeenAt no
 * perfil público); sem publicar, a gravação é recusada em silêncio e a
 * bolinha simplesmente não aparece para as outras contas.
 */
final class Presence {
    private static final long ONLINE_WINDOW_MS = 90_000L;

    private Presence() {}

    private static long lastHeartbeatAt = 0L;

    static void heartbeat() {
        // 0.47.48 (ANR): no máximo uma escrita a cada 45 s,
        // mesmo com vários chamadores (abertura, volta, ciclo).
        long now = System.currentTimeMillis();
        if (now - lastHeartbeatAt < 45_000L) return;
        lastHeartbeatAt = now;
        write(true);
    }

    static void setOffline() {
        write(false);
    }

    private static void write(boolean online) {
        if (!AccountSync.isSignedIn()) return;
        String uid = AccountSync.currentUid();
        if (uid == null || uid.isEmpty()) return;
        Map<String, Object> data = new HashMap<>();
        data.put("online", online);
        data.put("lastSeenAt", System.currentTimeMillis());
        try {
            FirebaseBackend.userDocument(uid).update(data)
                    .addOnFailureListener(error -> {
                        // Perfil ainda não sincronizado ou regras novas não
                        // publicadas: presença fica desligada, sem travar.
                    });
        } catch (Exception ignored) {
        }
    }

    static boolean isOnline(boolean online, long lastSeenAt) {
        if (!online || lastSeenAt <= 0) return false;
        long age = System.currentTimeMillis() - lastSeenAt;
        return age >= -ONLINE_WINDOW_MS && age < ONLINE_WINDOW_MS;
    }
}
