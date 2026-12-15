package com.mvvideo.app;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Filtro de mensagens ofensivas do Via Láxia (aplicativo saudável para
 * todas as idades).
 *
 * Remove xingamentos comuns em português — como "otário" — da frase e
 * entrega a frase limpa, sem bloquear a conversa inteira quando dá para
 * limpar. Vale para mensagens e comentários, ao enviar e ao mostrar
 * (mensagem antiga ou de versão sem filtro também aparece limpa).
 *
 * Se a frase inteira for só xingamento, vira um aviso curto e educado.
 */
final class CleanText {
    // Palavras ofensivas comuns (sem acento, minúsculas). A comparação
    // ignora acento, caixa e trocas simples tipo 0->o, 1->i, 3->e, 4->a.
    private static final String[] BAD_WORDS = {
            "otario", "otaria", "idiota", "imbecil", "estupido", "estupida", "cretino", "cretina", "babaca",
            "trouxa", "palhaco", "palhaca", "merda", "bosta",
            "porra", "caralho", "cacete", "foda", "fodase", "foda-se",
            "puta", "puto", "putaria", "vagabundo", "vagabunda",
            "safado", "safada", "canalha", "maldito", "maldita",
            "desgracado", "desgracada", "arrombado", "arrombada",
            "cuzao", "buceta", "piroca", "pau no cu",
            "filho da puta", "filha da puta", "vai se foder",
            "vai tomar no cu", "toma no cu", "cala a boca", "cala boca",
            "seu lixo", "seu merda", "nojento", "nojenta",
            "ridiculo", "ridicula", "patetico", "patetica",
            "inutil", "fracassado", "fracassada", "corno", "corna",
            "chifrudo", "viado", "bicha", "boiola", "sapatao",
            "preto safado", "neguinho", "crioulo",
            "retardado", "retardada", "mongol", "mongoloide",
            "aleijado", "aleijada", "ceguinho", "surdinho",
            "gordo nojento", "gorda nojenta", "baleia",
            "velho babao", "velha babona", "piranha", 
            "vadia", "prostituta", "garota de programa",
            "bandido safado", "vagabundo safado",
            "sem vergonha", "safadeza", "puta que pariu", "pqp",
            "vsf", "tnc", "fdp", "krl", "crl", "merdinha",
            "bostinha", "porrinha", "caralhinho", "otariozinho",
            "idiotinha", "babacão", "babacao", "trouxão", "trouxao"
    };

    private CleanText() {}

    private static String normalize(String text) {
        String normalized = Normalizer.normalize(
                text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return normalized
                .replace('0', 'o').replace('1', 'i').replace('3', 'e')
                .replace('4', 'a').replace('@', 'a').replace('$', 's');
    }

    /**
     * Compartilhar código/link de plataforma de aposta: a mensagem é
     * suspensa/bloqueada antes de chegar ao outro usuário. Vale para
     * mensagens, comentários e comentários de live (todos passam por
     * clean()).
     */
    static boolean hasBettingPromo(String text) {
        if (text == null || text.isEmpty()) return false;
        String normalized = normalize(text);
        String padded = " " + normalized.replaceAll("[^a-z0-9./:_-]", " ") + " ";
        String[] phrases = {
                "casa de aposta", "plataforma de aposta", "site de aposta",
                "codigo de aposta", "link de aposta", "aposta esportiva",
                "apostas esportivas", "jogo de azar", "cassino", "casino",
                "tigrinho", "fortune tiger", "slot", "caca niquel",
                "roleta", "bet365", "superbet", "sportingbet", "betano",
                "betfair", "blaze", "pixbet", "estrelabet", "f12 bet",
                "bet nacional", "aposta ganha", "ganhe apostando",
                "deposite e ganhe", "bonus de aposta", "odds"
        };
        for (String phrase : phrases) {
            if (padded.contains(" " + phrase + " ")
                    || normalized.contains(phrase)) return true;
        }
        // Link/código com "bet" no endereço ou convite de cadastro.
        if (normalized.matches(".*(https?://|www\\.|\\.bet\\b|\\.vip\\b).*")
                && (normalized.contains("bet") || normalized.contains("aposta")
                        || normalized.contains("cassino")
                        || normalized.contains("bonus"))) {
            return true;
        }
        String[] tokens = padded.trim().split("\\s+");
        for (String token : tokens) {
            if (token.equals("bet") || token.startsWith("bet.")
                    || token.endsWith(".bet") || token.contains("bet365")) {
                return true;
            }
        }
        return false;
    }

    static final String BETTING_BLOCKED_MESSAGE =
            "Mensagem suspensa pelo Via Láxia: compartilhar código ou link de "
                    + "plataforma de aposta é proibido.";

    /** True se o texto tem alguma palavra ofensiva conhecida. */
    static boolean hasOffense(String text) {
        if (text == null || text.isEmpty()) return false;
        String normalized = " " + normalize(text).replaceAll("[^a-z ]", " ") + " ";
        normalized = normalized.replaceAll("\\s+", " ");
        for (String bad : BAD_WORDS) {
            String word = normalize(bad).replaceAll("[^a-z ]", " ").trim();
            if (word.isEmpty()) continue;
            if (normalized.contains(" " + word + " ")
                    || normalized.contains(" " + word + "s ")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Remove as palavras ofensivas e entrega a frase limpa.
     * Ex.: "você é um otário, parabéns pelo vídeo" -> "parabéns pelo vídeo"
     * (trechos ofensivos somem; o resto da conversa continua).
     */
    static String clean(String text) {
        if (text == null) return "";
        String result = text.trim();
        if (hasBettingPromo(result)) return BETTING_BLOCKED_MESSAGE;
        if (result.isEmpty() || !hasOffense(result)) return result;
        // Remove palavra por palavra, comparando normalizado.
        String[] tokens = result.split("\\s+");
        StringBuilder kept = new StringBuilder();
        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i];
            String plain = normalize(token).replaceAll("[^a-z]", "");
            boolean bad = false;
            for (String badWord : BAD_WORDS) {
                String word = normalize(badWord).replaceAll("[^a-z]", "");
                if (!word.isEmpty() && (plain.equals(word)
                        || plain.equals(word + "s"))) {
                    bad = true;
                    break;
                }
            }
            // Frases ofensivas de várias palavras: testa janela de até 4.
            if (!bad && i + 1 < tokens.length) {
                StringBuilder window = new StringBuilder(plain);
                for (int j = i + 1; j < Math.min(tokens.length, i + 4); j++) {
                    window.append(' ').append(
                            normalize(tokens[j]).replaceAll("[^a-z]", ""));
                    String phrase = window.toString().trim();
                    for (String badWord : BAD_WORDS) {
                        if (phrase.equals(normalize(badWord).trim())) {
                            bad = true;
                            i = j;
                            break;
                        }
                    }
                    if (bad) break;
                }
            }
            if (bad) continue;
            if (kept.length() > 0) kept.append(' ');
            kept.append(token);
        }
        String cleaned = kept.toString()
                .replaceAll("\\s+([,.!?;:])", "$1")
                .replaceAll("^[,.;:!?\\s]+", "")
                .replaceAll("\\s+", " ")
                .trim();
        // Remove restos tipo "você é um" solto no começo/fim quando a
        // ofensa era o resto da frase.
        cleaned = cleaned.replaceAll("(?i)^(você|voce|tu|seu|sua|é|e|um|uma|o|a)(\\s+(você|voce|tu|seu|sua|é|e|um|uma|o|a))*[,\\s]+", "");
        if (cleaned.isEmpty() || cleaned.length() < 2) {
            return "Mensagem filtrada pelo Via Láxia (linguagem ofensiva removida).";
        }
        // Primeira letra maiúscula se a limpeza cortou o começo.
        if (Character.isLowerCase(cleaned.charAt(0))
                && !Character.isLowerCase(result.charAt(0))) {
            cleaned = Character.toUpperCase(cleaned.charAt(0))
                    + cleaned.substring(1);
        }
        return cleaned;
    }
}
