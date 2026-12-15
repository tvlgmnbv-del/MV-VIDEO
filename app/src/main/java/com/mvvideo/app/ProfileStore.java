package com.mvvideo.app;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Regras locais de perfil do Via Láxia.
 *
 * O @ é guardado sem "@", em letras minúsculas, para a reserva única no
 * Firebase (coleção usernames). Aqui só validamos o formato e os nomes
 * reservados/exemplo; a unicidade real entre contas é garantida pelas
 * regras do Firestore quando Authentication/Firestore forem ativados.
 */
final class ProfileStore {
    static final int LIVE_MIN_FOLLOWERS = 250;
    static final int LIVE_MIN_LIKES = 7800;

    private static final Set<String> RESERVED = new HashSet<>();
    static {
        String[] reserved = {"mvvideo", "mv_video", "vialaxia", "vialike", "admin", "administrador", "suporte",
                "oficial", "firebase", "google", "sistema", "moderacao", "ajuda"};
        for (String value : reserved) RESERVED.add(value);
    }

    private ProfileStore() {}

    static String normalizeUsername(String raw) {
        if (raw == null) return "";
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (value.startsWith("@")) value = value.substring(1);
        value = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("\\s+", "_");
        return value;
    }

    static String displayUsername(String raw) {
        String normalized = normalizeUsername(raw);
        return normalized.isEmpty() ? "" : "@" + normalized;
    }

    /** Retorna null quando o @ está válido, ou a mensagem de erro para a pessoa. */
    static String usernameError(String raw, Set<String> takenUsernames) {
        String username = normalizeUsername(raw);
        if (username.isEmpty()) return "Escolha um nome de usuário, ex.: @meunome.";
        if (username.length() < 3 || username.length() > 30) {
            return "O @ precisa ter de 3 a 30 letras, números, ponto ou underline.";
        }
        if (!username.matches("[a-z0-9]([a-z0-9._]*[a-z0-9])?")) {
            return "Use só letras sem acento, números, ponto ou underline no @, sem começar ou terminar com ponto.";
        }
        if (username.contains("..")) return "O @ não pode ter dois pontos seguidos.";
        if (RESERVED.contains(username)) return "Esse @ é reservado do Via Láxia. Escolha outro.";
        if (takenUsernames != null && takenUsernames.contains(username)) {
            return "Esse @ já está em uso neste teste. Escolha outro.";
        }
        return null;
    }

    static String usernameForOwner(String ownerName) {
        String slug = normalizeUsername(ownerName == null ? "" : ownerName)
                .replaceAll("[^a-z0-9._]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^[._]+|[._]+$", "");
        if (slug.length() > 30) slug = slug.substring(0, 30).replaceAll("[._]+$", "");
        return slug.isEmpty() ? "criador_mv" : slug;
    }

    // Nome de identificação único: primeiro nome + número de entrada,
    // sem muitos zeros. Ex.: Gabriel03 (3º a entrar), Gabriel184,
    // Matheus2ML (2 mil), Matheus250ML (250 mil), Ana2M (2 milhões).
    static String formatMemberNumber(long number) {
        long n = Math.max(1, number);
        if (n < 10) return "0" + n;
        if (n < 1000) return String.valueOf(n);
        if (n < 1_000_000) {
            long thousands = n / 1000;
            long rest = n % 1000;
            return rest == 0 ? thousands + "ML" : thousands + "ML" + rest;
        }
        long millions = n / 1_000_000;
        long rest = n % 1_000_000;
        if (rest == 0) return millions + "M";
        if (rest % 1000 == 0) return millions + "M" + (rest / 1000) + "ML";
        return millions + "M" + rest;
    }

    static String identificationFor(String displayName, long memberNumber) {
        String first = displayName == null ? "" : displayName.trim().split("\\s+")[0];
        first = Normalizer.normalize(first, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^A-Za-z]", "");
        if (first.isEmpty()) first = "Criador";
        first = first.substring(0, 1).toUpperCase(Locale.ROOT)
                + first.substring(1).toLowerCase(Locale.ROOT);
        return first + formatMemberNumber(memberNumber);
    }

    static String identificationKey(String identification) {
        return normalizeUsername(identification).replace("_", "").replace(".", "");
    }

    static String bioForOwner(String ownerName) {
        String name = ownerName == null ? "" : ownerName.toLowerCase(Locale.ROOT);
        if (name.contains("marcela")) {
            return "Oi, eu sou a Marcela! Comédia rapidinha de 10 segundos para rir comigo. 😂 Perfil de IA do Via Láxia.";
        }
        if (name.contains("forró") || name.contains("forro")) {
            return "Forró, teclado e alegria para dançar coladinho. 🎹";
        }
        if (name.contains("fé") || name.contains("mensagen")) {
            return "Mensagens de fé, força e esperança para o seu dia. 🙏";
        }
        if (name.contains("risada") || name.contains("comédia") || name.contains("comedia")) {
            return "Comédia leve para rir com a família. 😂";
        }
        if (name.contains("cozinha")) return "Receitas simples, passo a passo, para fazer em casa.";
        if (name.contains("horta")) return "Horta, plantas e cuidados em casa, sem complicação.";
        if (name.contains("oficina") || name.contains("aprenda")) {
            return "Aprenda a fazer: consertos e ideias úteis para o dia a dia.";
        }
        if (name.contains("família") || name.contains("familia") || name.contains("comunidade")) {
            return "Vídeos da comunidade para compartilhar com quem você ama.";
        }
        if (name.contains("talento") || name.contains("voz")) {
            return "Talentos e vozes do Brasil no Via Láxia.";
        }
        return "Criador no Via Láxia. Curta, comente e compartilhe.";
    }

    // Requisitos da live: 250 seguidores, cerca de 7.800 curtidas e
    // nenhuma denúncia confirmada. Cumprindo, live aprovada.
    static boolean canGoLive(int followers, int likes, int reportsAgainst) {
        return followers >= LIVE_MIN_FOLLOWERS
                && likes >= LIVE_MIN_LIKES
                && reportsAgainst <= 0;
    }

    static boolean canGoLive(int followers) {
        return followers >= LIVE_MIN_FOLLOWERS;
    }

    static int likesMissingForLive(int likes) {
        return Math.max(0, LIVE_MIN_LIKES - Math.max(0, likes));
    }

    static String liveRequirementsText(int followers, int likes,
                                       int reportsAgainst) {
        return "Requisitos da live: "
                + (followers >= LIVE_MIN_FOLLOWERS ? "✅" : "⬜")
                + " 250 seguidores (" + followers + ") · "
                + (likes >= LIVE_MIN_LIKES ? "✅" : "⬜")
                + " cerca de 7.800 curtidas (" + likes + ") · "
                + (reportsAgainst <= 0 ? "✅" : "⬜")
                + " nenhuma denúncia (" + reportsAgainst + "). "
                + (canGoLive(followers, likes, reportsAgainst)
                        ? "Cumprindo tudo: live aprovada! 🎉"
                        : "Cumprindo tudo, a live é aprovada.");
    }

    static int followersMissingForLive(int followers) {
        return Math.max(0, LIVE_MIN_FOLLOWERS - Math.max(0, followers));
    }

    // Distintivos por nível: Bronze, Prata, Ouro, Platina, Água-marinha,
    // Alexandrita e Diamante (final). Sobe com vídeos, curtidas e seguidores.
    static int badgeLevelFor(int publishedVideos, int likes, int followers) {
        if (publishedVideos >= 500 || likes >= 1000000 || followers >= 5000000) return 7;
        if (publishedVideos >= 200 || likes >= 300000 || followers >= 1000000) return 6;
        if (publishedVideos >= 100 || likes >= 100000 || followers >= 300000) return 5;
        if (publishedVideos >= 50 || likes >= 30000 || followers >= 100000) return 4;
        if (publishedVideos >= 20 || likes >= 10000 || followers >= 50000) return 3;
        if (publishedVideos >= 5 || likes >= 1000 || followers >= 5000) return 2;
        return 1;
    }

    static String badgeNameForLevel(int level) {
        switch (level) {
            case 7: return "Diamante";
            case 6: return "Alexandrita";
            case 5: return "Água-marinha";
            case 4: return "Platina";
            case 3: return "Ouro";
            case 2: return "Prata";
            default: return "Bronze";
        }
    }

    static String badgeFor(int publishedVideos, int likes, int followers) {
        return badgeNameForLevel(badgeLevelFor(publishedVideos, likes, followers));
    }

    // Cor ao redor da foto conforme seguidores, na ordem Bronze,
    // Prata, Ouro, Platina, Água-marinha, Alexandrita e Diamante.
    // 100 prata, 200 ouro, 300 platina, 500 água-marinha,
    // 1.000 alexandrita, 10.000 diamante e 30.000 platina final
    // com selo de usuário qualificado.
    static String ringNameForFollowers(long followers) {
        if (followers >= 30000) return "Platina final";
        if (followers >= 10000) return "Diamante";
        if (followers >= 1000) return "Alexandrita";
        if (followers >= 500) return "Água-marinha";
        if (followers >= 300) return "Platina";
        if (followers >= 200) return "Ouro";
        if (followers >= 100) return "Prata";
        return "Bronze";
    }

    static int ringColorForFollowers(long followers) {
        if (followers >= 30000) return 0xFFF4F6FF;
        if (followers >= 10000) return 0xFFB9F2FF;
        if (followers >= 1000) return 0xFFB565D8;
        if (followers >= 500) return 0xFF7FFFD4;
        if (followers >= 300) return 0xFFE5E4E2;
        if (followers >= 200) return 0xFFFFD700;
        if (followers >= 100) return 0xFFC0C0C0;
        return 0xFFCD7F32;
    }

    static boolean isQualifiedUser(long followers) {
        return followers >= 30000;
    }

    // Números estáveis dos perfis de exemplo locais (não são pessoas reais).
    // Quando o servidor ligar, seguidores/seguindo vêm do Firebase.
    static int exampleFollowers(String ownerName) {
        int hash = Math.abs((ownerName == null ? "" : ownerName).hashCode());
        return 420 + (hash % 48000);
    }

    static int exampleFollowing(String ownerName) {
        int hash = Math.abs(((ownerName == null ? "" : ownerName) + "#seguindo").hashCode());
        return 35 + (hash % 1800);
    }
}
