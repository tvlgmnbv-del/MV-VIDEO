package com.mvvideo.app;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Interpretação local da pesquisa (sem Gemini por agora).
 *
 * O Gemini NÃO é fonte de vídeo: ele só serviria para entender melhor a
 * pesquisa. Enquanto não houver chave do Gemini, a interpretação é feita
 * aqui, com um mapa pequeno de sinónimos em pt-BR. Ponto de ligação
 * futuro: se um dia houver BuildConfig.GEMINI_API_KEY, chamar a API do
 * Gemini só para expandir os termos e, sem chave, cair neste mapa local.
 */
final class QueryInterpreter {

    private static final Map<String, List<String>> SYNONYMS = new LinkedHashMap<>();

    static {
        SYNONYMS.put("carro", Arrays.asList("carro", "turbo", "carros", "automovel", "arrancada", "drift"));
        SYNONYMS.put("turbo", Arrays.asList("carro", "turbo", "carros", "automovel", "arrancada"));
        SYNONYMS.put("turbinado", Arrays.asList("carro", "turbo", "carros", "automovel", "arrancada"));
        SYNONYMS.put("violao", Arrays.asList("violao", "guitarra", "musica", "som", "acustico"));
        SYNONYMS.put("guitarra", Arrays.asList("violao", "guitarra", "musica", "som"));
        SYNONYMS.put("piada", Arrays.asList("piada", "humor", "comedia", "engracado", "risada"));
        SYNONYMS.put("comedia", Arrays.asList("comedia", "piada", "humor", "engracado"));
        SYNONYMS.put("musica", Arrays.asList("musica", "cancao", "som", "violao", "guitarra", "cantor"));
        SYNONYMS.put("cancao", Arrays.asList("cancao", "musica", "cantor", "som"));
        SYNONYMS.put("aula", Arrays.asList("aula", "ensinar", "aprender", "curso", "tutorial"));
        SYNONYMS.put("ensinar", Arrays.asList("ensinar", "aula", "aprender", "tutorial", "como fazer"));
        SYNONYMS.put("destruicao", Arrays.asList("destruicao", "quebrar", "destruir", "demolicao"));
        SYNONYMS.put("futebol", Arrays.asList("futebol", "gol", "jogo", "bola"));
        SYNONYMS.put("receita", Arrays.asList("receita", "culinaria", "cozinha", "comida"));
        SYNONYMS.put("animais", Arrays.asList("animais", "cachorro", "gato", "pet"));
    }

    private QueryInterpreter() {}

    /** Minúsculas, sem acentos, espaços normalizados. */
    static String normalize(String text) {
        return PublicProfileSearch.searchKey(text);
    }

    /** Termos da pesquisa + sinónimos em pt-BR (sem duplicar). */
    static List<String> expand(String rawQuery) {
        String normalized = normalize(rawQuery);
        List<String> terms = new ArrayList<>();
        if (normalized.isEmpty()) return terms;
        terms.add(normalized);
        for (String word : normalized.split(" ")) {
            List<String> synonyms = SYNONYMS.get(word);
            if (synonyms == null) continue;
            for (String synonym : synonyms) {
                if (!terms.contains(synonym)) terms.add(synonym);
            }
        }
        return terms;
    }
}
