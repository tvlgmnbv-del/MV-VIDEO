package com.mvvideo.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Regras de moderação do Via Láxia.
 *
 * Vídeo publicado entra em análise (pending_review) antes de aparecer para
 * outras pessoas. Nudez ou conteúdo voltado para relação sexual não publica:
 * é bloqueado na moderação. Na live, tirar a camisa ou expor qualquer parte
 * do corpo de forma inadequada encerra/bloqueia a live. Persistir em nudez
 * ou conteúdo sexual gera advertências e pode banir a conta.
 *
 * Honestidade: ainda não há servidor de live nem análise automática real de
 * imagem. Vídeo comum sem bloqueio conhecido é liberado após 1 minuto pelas
 * regras do Firestore; conteúdo proibido continua proibido e é retirado por
 * denúncia/moderação, com suspensão de 7 dias e banimento se persistir.
 */
final class ModerationStore {
    static final int MAX_WARNINGS_BEFORE_BAN = 3;
    static final int SUSPENSION_DAYS = 7;
    private static final long DAY_MS = 24L * 60L * 60L * 1000L;

    static final String TERMS_TEXT =
            "Termos e Política do Via Láxia (rigorosa)\n\n"
            + "O Via Láxia é um aplicativo saudável, para todas as idades. Ao criar conta, "
            + "você aceita estas regras. Quem não aceita, não usa o Via Láxia.\n\n"
            + "1. PROIBIDO: dança sexual, conteúdo adulto/sexual, nudez e vídeo ou live sem "
            + "camisa mostrando o tórax. Não importa a intenção: sem camisa mostrando o "
            + "tórax não pode no Via Láxia.\n"
            + "2. Todo vídeo publicado fica em análise por no máximo 1 minuto. Conteúdo "
            + "proibido, ao ser denunciado ou visto pela moderação, é REMOVIDO E BLOQUEADO "
            + "IMEDIATAMENTE, sem explicação e sem discussão, conforme esta política. Na "
            + "live, a câmera e a live são FECHADAS NAQUELE MOMENTO.\n"
            + "3. Postou sem camisa mostrando o tórax, dança sexual ou conteúdo adulto: o "
            + "vídeo é removido e a conta fica BANIDA/SUSPENSA POR 7 DIAS, sem publicar "
            + "vídeo nem fazer live. Para voltar, a pessoa assina no aplicativo o Termo de "
            + "Compromisso e Danos Morais do Via Láxia. Se não assinar, a conta fica BANIDA "
            + "PERMANENTEMENTE na regra do aplicativo.\n"
            + "4. Persistir depois da suspensão gera novas advertências e pode BANIR a conta "
            + "de vez.\n"
            + "5. Honestidade: ainda não há detecção automática real de imagem ligada. A "
            + "remoção/bloqueio é feita por denúncia e moderação, e a liberação em 1 minuto "
            + "não é aprovação de conteúdo proibido. Denuncie pelos três pontinhos: na "
            + "denúncia de conteúdo proibido, os vídeos da pessoa somem do seu feed na hora "
            + "e a denúncia vai para a moderação remover e punir.\n"
            + "6. A assinatura do termo é um registro dentro do aplicativo (nome, data e "
            + "aceite). Ela vale como compromisso com as regras do Via Láxia; o aplicativo "
            + "não promete efeito jurídico além do próprio Via Láxia.\n"
            + "7. Cada usuário só edita o próprio perfil. Seus dados privados (e-mail, "
            + "telefone) não aparecem no perfil público.\n"
            + "8. O Via Láxia não pede verificação facial para criar conta, entrar ou "
            + "publicar vídeo. Só o teste para live usa a câmera da frente, com a "
            + "cabeça dentro do arco e os movimentos pedidos na tela.\n"
            + "9. LGPD e privacidade: coletamos só os dados necessários para a conta "
            + "funcionar (perfil, vídeos, mensagens e presença online sem localização). "
            + "E-mail/telefone ficam privados, não vendemos dados pessoais e você pode "
            + "apagar sua conta e seus dados em Configurações.\n"
            + "10. Direitos autorais: publique só vídeo/música seus ou com licença. Vídeo "
            + "publicado e aprovado na moderação recebe no canto o selo próprio "
            + "“✓ Via Láxia verificado” (vídeo verificado e analisado, licenças autorais "
            + "respeitadas). É selo do próprio Via Láxia, não certificação externa. "
            + "Conteúdo de outra pessoa sem licença pode ser removido por denúncia.\n"
            + "11. Denúncias: conta com 3 denúncias confirmadas pela moderação fica "
            + "BANIDA/SUSPENSA POR 2 MESES. Com 6 denúncias de usuários diferentes "
            + "confirmadas, a conta é BANIDA PERMANENTEMENTE. A contagem é feita pela "
            + "moderação (denúncia falsa/abuso de denúncia também pune quem denuncia). "
            + "O Via Láxia não encaminha denúncia automaticamente para a polícia; em "
            + "caso grave (crime, ameaça, exploração), procure a autoridade competente "
            + "conforme a lei e guarde as provas.\n"
            + "12. Anúncios: no Via Láxia NÃO há anúncio de bets, casa de aposta ou "
            + "jogo de azar, nem divulgação disso por usuários. Só anúncios de "
            + "mercadorias do dia a dia (produtos, lojas e serviços comuns), com "
            + "regras claras e respeito ao consumidor.";

    static final String COMMITMENT_TEXT =
            "Termo de Compromisso e Danos Morais — Via Láxia\n\n"
            + "Eu reconheço que publiquei conteúdo proibido pela política do Via Láxia "
            + "(sem camisa mostrando o tórax, dança sexual ou conteúdo adulto/sexual), "
            + "que o vídeo foi removido e minha conta ficou suspensa por 7 dias.\n\n"
            + "Comprometo-me a não repetir: nada de sem camisa mostrando o tórax, dança "
            + "sexual, nudez ou conteúdo adulto em vídeo ou live. Sei que o Via Láxia é um "
            + "aplicativo saudável para todas as idades e que repetir pode banir minha "
            + "conta permanentemente, sem explicação, conforme a política.\n\n"
            + "Reconheço os danos morais causados à comunidade do Via Láxia e aceito as "
            + "regras do aplicativo. Esta assinatura é um registro dentro do aplicativo "
            + "(nome, data e aceite), sem promessa de efeito jurídico além do Via Láxia. "
            + "Se eu não assinar, minha conta fica banida permanentemente na regra do "
            + "aplicativo.";

    static final String POLICY_TEXT = TERMS_TEXT;

    private ModerationStore() {}

    // Moderação é DA CONTA, não do aparelho: ao trocar de conta
    // no mesmo celular, advertências/suspensão/bloqueio de live/
    // vídeos escondidos da conta anterior são guardados separados
    // e os da nova conta são restaurados. Sem servidor de
    // moderação (escrita em moderation/{uid} é só do Apoio), este
    // é o máximo local; bloqueio de live também vai ao Firebase
    // em liveBlocks/{uid}.
    private static final String[] ACCOUNT_KEYS = {
            "moderation_warnings", "moderation_banned",
            "moderation_suspended_from", "moderation_suspended_until",
            "moderation_suspension_reason", "moderation_last_reason",
            "moderation_commitment_required",
            "moderation_commitment_signed",
            "moderation_commitment_name", "moderation_commitment_at",
            "moderation_commitment_refused",
            "moderation_reports_against_me",
            "moderation_distinct_reporters",
            "moderation_reports_sent", "moderation_last_report",
            "moderation_hidden_videos", "live_blocked_permanent",
            "live_blocked_reason", "live_blocked_at"
    };

    private static String currentScope(Context context) {
        try {
            String uid = AccountSync.currentUid();
            if (uid != null && !uid.isEmpty()) return uid;
        } catch (Exception ignored) { }
        return "local";
    }

    private static void copyKey(SharedPreferences prefs,
                                SharedPreferences.Editor editor,
                                String from, String to) {
        Object value = prefs.getAll().get(from);
        if (value instanceof Boolean) {
            editor.putBoolean(to, (Boolean) value);
        } else if (value instanceof Integer) {
            editor.putInt(to, (Integer) value);
        } else if (value instanceof Long) {
            editor.putLong(to, (Long) value);
        } else if (value instanceof String) {
            editor.putString(to, (String) value);
        } else if (value instanceof java.util.Set) {
            java.util.Set<String> set = new java.util.HashSet<>();
            for (Object item : (java.util.Set<?>) value) {
                set.add(String.valueOf(item));
            }
            editor.putStringSet(to, set);
        }
    }

    static synchronized void ensureAccountScope(Context context) {
        try {
            SharedPreferences prefs = VideoStore.prefs(context);
            String scope = currentScope(context);
            String stored = prefs.getString(
                    "moderation_scope_uid", "");
            if (scope.equals(stored)) return;
            SharedPreferences.Editor editor = prefs.edit();
            if (!stored.isEmpty()) {
                for (String key : ACCOUNT_KEYS) {
                    String saved = "modscope_" + stored + "_" + key;
                    editor.remove(saved);
                    if (prefs.contains(key)) {
                        copyKey(prefs, editor, key, saved);
                    }
                }
            }
            // Primeira vez: o que já existia fica com a conta
            // atual (não apaga punição/bloqueio já registrado).
            if (!stored.isEmpty()) {
                for (String key : ACCOUNT_KEYS) {
                    editor.remove(key);
                    String saved = "modscope_" + scope + "_" + key;
                    if (prefs.contains(saved)) {
                        copyKey(prefs, editor, saved, key);
                    }
                }
            }
            editor.putString("moderation_scope_uid", scope).apply();
            HIDE_CACHE.clear();
        } catch (Exception ignored) { }
    }

    static int warnings(Context context) {
        ensureAccountScope(context);
        return VideoStore.prefs(context).getInt("moderation_warnings", 0);
    }

    static boolean isBannedLocally(Context context) {
        ensureAccountScope(context);
        return VideoStore.prefs(context).getBoolean("moderation_banned", false)
                || warnings(context) >= MAX_WARNINGS_BEFORE_BAN;
    }

    /** Suspende a conta por 7 dias a partir de agora (registro local). */
    static void suspendSevenDays(Context context, String reason) {
        ensureAccountScope(context);
        long now = System.currentTimeMillis();
        VideoStore.prefs(context).edit()
                .putLong("moderation_suspended_from", now)
                .putLong("moderation_suspended_until", now + SUSPENSION_DAYS * DAY_MS)
                .putString("moderation_suspension_reason", reason == null ? "" : reason)
                .apply();
        VideoStore.addNotification(context,
                "Conta suspensa por " + SUSPENSION_DAYS + " dias: " + reason
                        + ". Durante a suspensão não pode publicar vídeo nem fazer live.");
    }

    static long suspendedUntil(Context context) {
        ensureAccountScope(context);
        return VideoStore.prefs(context).getLong("moderation_suspended_until", 0L);
    }

    static boolean isSuspended(Context context) {
        return suspendedUntil(context) > System.currentTimeMillis();
    }

    /** Dias que faltam para acabar a suspensão (arredonda para cima). */
    static int suspensionDaysLeft(Context context) {
        long left = suspendedUntil(context) - System.currentTimeMillis();
        if (left <= 0) return 0;
        return (int) Math.max(1, (left + DAY_MS - 1) / DAY_MS);
    }

    static String suspensionMessage(Context context) {
        String until = new SimpleDateFormat("dd/MM/yyyy", Locale.ROOT)
                .format(new Date(suspendedUntil(context)));
        return "Conta suspensa por moderação. Faltam " + suspensionDaysLeft(context)
                + " dia(s) (até " + until + "). Durante a suspensão não pode publicar "
                + "vídeo nem fazer live. Persistir pode banir a conta.";
    }

    /** Registra advertência local e devolve o total. */
    static int addWarning(Context context, String reason) {
        ensureAccountScope(context);
        SharedPreferences prefs = VideoStore.prefs(context);
        int total = warnings(context) + 1;
        prefs.edit()
                .putInt("moderation_warnings", total)
                .putString("moderation_last_reason", reason == null ? "" : reason)
                .putBoolean("moderation_banned", total >= MAX_WARNINGS_BEFORE_BAN)
                .apply();
        VideoStore.addNotification(context,
                "Advertência de moderação (" + total + " de " + MAX_WARNINGS_BEFORE_BAN + "): "
                        + reason + ". Persistir pode banir a conta.");
        String r = reason == null ? "" : reason.toLowerCase(Locale.ROOT);
        if (r.contains("nudez") || r.contains("exposi")
                || r.contains("sem camisa") || r.contains("torax")
                || r.contains("tórax") || r.contains("menor")) {
            suspendSevenDays(context, reason);
            requireCommitment(context);
        }
        return total;
    }

    /** Depois de conteúdo proibido, precisa assinar o termo para voltar. */
    static void requireCommitment(Context context) {
        ensureAccountScope(context);
        VideoStore.prefs(context).edit()
                .putBoolean("moderation_commitment_required", true)
                .putBoolean("moderation_commitment_signed", false)
                .apply();
    }

    static boolean commitmentRequired(Context context) {
        ensureAccountScope(context);
        return VideoStore.prefs(context)
                .getBoolean("moderation_commitment_required", false)
                && !commitmentSigned(context);
    }

    static boolean commitmentSigned(Context context) {
        ensureAccountScope(context);
        return VideoStore.prefs(context)
                .getBoolean("moderation_commitment_signed", false);
    }

    /** Assina o termo no aplicativo: nome, data e aceite registrados. */
    static void signCommitment(Context context, String fullName) {
        ensureAccountScope(context);
        VideoStore.prefs(context).edit()
                .putBoolean("moderation_commitment_signed", true)
                .putString("moderation_commitment_name",
                        fullName == null ? "" : fullName.trim())
                .putLong("moderation_commitment_at", System.currentTimeMillis())
                .apply();
        VideoStore.addNotification(context,
                "Termo de Compromisso e Danos Morais assinado no Via Láxia. "
                        + "A suspensão de 7 dias continua valendo até o fim.");
    }

    /** Não assinar: banimento permanente na regra do aplicativo. */
    static void refuseCommitment(Context context) {
        ensureAccountScope(context);
        VideoStore.prefs(context).edit()
                .putBoolean("moderation_banned", true)
                .putBoolean("moderation_commitment_refused", true)
                .apply();
        VideoStore.addNotification(context,
                "Termo de compromisso não assinado: conta banida permanentemente "
                        + "na regra do Via Láxia.");
    }

    /** 3 denúncias confirmadas: suspensão de 2 meses. */
    static void suspendTwoMonths(Context context, String reason) {
        ensureAccountScope(context);
        long now = System.currentTimeMillis();
        long until = now + 60L * DAY_MS;
        if (suspendedUntil(context) < until) {
            VideoStore.prefs(context).edit()
                    .putLong("moderation_suspended_from", now)
                    .putLong("moderation_suspended_until", until)
                    .putString("moderation_suspension_reason",
                            reason == null ? "" : reason)
                    .apply();
        }
        VideoStore.addNotification(context,
                "Conta suspensa por 2 meses: 3 denúncias confirmadas pela "
                        + "moderação. 6 denúncias de usuários diferentes banem "
                        + "permanentemente.");
    }

    /**
     * Aplica a regra de denúncias contra esta conta, conforme contagem
     * confirmada pela moderação/servidor: 3 denúncias = 2 meses de
     * suspensão; 6 de usuários diferentes = banimento permanente.
     * Não encaminha nada automaticamente para a polícia.
     */
    static void applyReportThresholds(Context context, int confirmedReports,
                                      int distinctReporters) {
        ensureAccountScope(context);
        VideoStore.prefs(context).edit()
                .putInt("moderation_reports_against_me", confirmedReports)
                .putInt("moderation_distinct_reporters", distinctReporters)
                .apply();
        if (distinctReporters >= 6) {
            VideoStore.prefs(context).edit()
                    .putBoolean("moderation_banned", true).apply();
            VideoStore.addNotification(context,
                    "Conta banida permanentemente: 6 denúncias de usuários "
                            + "diferentes confirmadas pela moderação.");
        } else if (confirmedReports >= 3) {
            suspendTwoMonths(context, "3 denúncias confirmadas");
        }
    }

    static void recordReport(Context context, String targetType, String targetName, String reason) {
        ensureAccountScope(context);
        SharedPreferences prefs = VideoStore.prefs(context);
        int total = prefs.getInt("moderation_reports_sent", 0) + 1;
        prefs.edit()
                .putInt("moderation_reports_sent", total)
                .putString("moderation_last_report",
                        targetType + ": " + targetName + " — " + reason)
                .apply();
    }

    // 0.47.31 (moderação com autonomia): filtro de texto na
    // publicação e na exibição. Honestidade: sem servidor de IA
    // de imagem (Functions/Blaze adiados), detecção automática
    // perfeita de imagem não existe — o que funciona de verdade
    // é este filtro de termos + denúncia que esconde na hora +
    // lista de bloqueio + status removido/bloqueado nunca exibido.
    // Regra final do Marco: tema sexual com vestimenta
    // adequada, sem mostrar partes íntimas, PODE. Proibido é
    // nudez, vídeo sem camisa e qualquer sexualização de menor
    // (proibição absoluta, remoção imediata).
    private static final String[] PROHIBITED_TERMS = {
            "nudez", "nudes", "pelada", "pelado", "sem roupa",
            "sem camisa", "torax", "partes intimas",
            "pornografia", "porno", "striptease", "strip tease",
            "pedofilia", "abuso infantil", "sexualizacao de menor",
            "menor sexualizada", "menor sexualizado", "gesto sexual",
            "objeto sexual", "regioes intimas", "genital",
            "crianca sexualizada", "crianca sexualizado"
    };

    private static final java.util.regex.Pattern DIACRITICS =
            java.util.regex.Pattern.compile("\\p{M}");

    private static String normalizeText(String text) {
        if (text == null) return "";
        String lowered = text.toLowerCase(Locale.ROOT);
        return DIACRITICS.matcher(java.text.Normalizer.normalize(
                        lowered, java.text.Normalizer.Form.NFD))
                .replaceAll("");
    }

    /** Título/descrição com termo proibido não publica nem aparece. */
    static boolean containsProhibitedText(String... texts) {
        StringBuilder joined = new StringBuilder();
        if (texts != null) {
            for (String text : texts) {
                joined.append(' ').append(normalizeText(text));
            }
        }
        String haystack = joined.toString();
        for (String term : PROHIBITED_TERMS) {
            if (haystack.contains(term)) return true;
        }
        return false;
    }

    /** Status de remoção/bloqueio da moderação: nunca exibir. */
    static boolean isRemovedStatus(String status) {
        if (status == null) return false;
        String s = normalizeText(status);
        return s.contains("removed") || s.contains("removido")
                || s.contains("blocked") || s.contains("bloqueado")
                || s.contains("banned") || s.contains("banido")
                || s.contains("rejected") || s.contains("rejeitado")
                || s.contains("hidden") || s.contains("oculto");
    }

    /** Denúncia esconde o vídeo na hora para quem denunciou. */
    static void hideReportedVideo(Context context, String videoId) {
        ensureAccountScope(context);
        if (videoId == null || videoId.isEmpty()) return;
        java.util.Set<String> hidden = new java.util.HashSet<>(
                VideoStore.prefs(context).getStringSet(
                        "moderation_hidden_videos",
                        new java.util.HashSet<>()));
        hidden.add(videoId);
        HIDE_CACHE.clear();
        VideoStore.prefs(context).edit()
                .putStringSet("moderation_hidden_videos", hidden)
                .apply();
    }

    static boolean isHiddenReportedVideo(Context context,
                                         String videoId) {
        ensureAccountScope(context);
        if (videoId == null || videoId.isEmpty()) return false;
        return VideoStore.prefs(context)
                .getStringSet("moderation_hidden_videos",
                        new java.util.HashSet<>())
                .contains(videoId);
    }

    /**
     * Vídeo que não pode aparecer no feed, no perfil oficial nem
     * na busca: removido/bloqueado pela moderação, denunciado por
     * este usuário, ou com termo proibido no título/descrição.
     */
    // 0.47.36: bloqueio PERMANENTE só da live nesta conta
    // (menor detectado no teste facial ou gesto/objeto sexual /
    // partes íntimas durante a live). O resto da conta continua
    // normal; conta em si só cai nas regras gerais de denúncia.
    static boolean isLiveBlocked(Context context) {
        ensureAccountScope(context);
        return VideoStore.prefs(context).getBoolean("live_blocked_permanent", false);
    }

    static void blockLivePermanently(Context context, String reason) {
        ensureAccountScope(context);
        VideoStore.prefs(context).edit()
                .putBoolean("live_blocked_permanent", true)
                .putString("live_blocked_reason", reason == null ? "" : reason)
                .putLong("live_blocked_at", System.currentTimeMillis())
                .apply();
        VideoStore.addNotification(context,
                "Live bloqueada permanentemente nesta conta: " + reason
                        + ". O resto da sua conta continua normal.");
    }

    // 0.47.48 (ANR): decisão lembrada por vídeo. Antes cada
    // chamada copiava o conjunto de denunciados das
    // preferências e normalizava título/descrição/status —
    // multiplicado por 1.885 vídeos na tela principal, era
    // uma das raízes do "não está a responder".
    private static final java.util.Map<String, Boolean>
            HIDE_CACHE = new java.util.HashMap<>();

    static boolean shouldHideVideo(Context context, String videoId,
                                   String status, String title,
                                   String caption) {
        String key = videoId + "|" + status + "|"
                + (title == null ? 0 : title.hashCode()) + "|"
                + (caption == null ? 0 : caption.hashCode());
        Boolean cached = HIDE_CACHE.get(key);
        if (cached != null) return cached;
        boolean hide = isRemovedStatus(status)
                || isHiddenReportedVideo(context, videoId)
                || containsProhibitedText(title, caption);
        if (HIDE_CACHE.size() > 6000) HIDE_CACHE.clear();
        HIDE_CACHE.put(key, hide);
        return hide;
    }
}
