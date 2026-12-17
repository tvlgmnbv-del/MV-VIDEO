package com.mvvideo.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 0.47.56 — Ordem do feed principal (regra do Marco, 2026-12-17):
 * mistura aleatória de todo o catálogo tocável, nenhum vídeo
 * repetido (quem chama já exclui vistos/enfileirados) e o mesmo
 * autor só volta depois de pelo menos 10 vídeos de OUTROS autores.
 *
 * Classe pura (sem Android) para a regra poder ser testada fora do
 * aparelho com simulação. O relaxamento só acontece quando é
 * impossível manter a janela: se restam poucos autores distintos
 * (menos de 11, a janela de 10 não cabe), escolhe o autor que está
 * há mais tempo sem aparecer — nunca trava e nunca repete vídeo.
 */
final class FeedOrder {

    /** Vídeos de outros autores exigidos antes do autor voltar. */
    static final int AUTHOR_GAP = 10;

    interface AuthorKey<T> {
        String of(T item);
    }

    private FeedOrder() {
    }

    /**
     * Ordena até {@code limit} itens de {@code candidates}.
     *
     * @param initialWindow autores dos últimos vídeos já exibidos /
     *                      já enfileirados antes desta página, do
     *                      mais antigo para o mais recente (só os
     *                      últimos {@link #AUTHOR_GAP} importam).
     *                      É o que mantém a regra ao voltar de outra
     *                      tela, reabrir o app e virar de página.
     */
    static <T> List<T> order(List<T> candidates, AuthorKey<T> authorKey,
                             List<String> initialWindow, int limit,
                             Random random) {
        List<T> result = new ArrayList<>();
        if (candidates == null || candidates.isEmpty() || limit <= 0) {
            return result;
        }
        // Fila por autor: dentro do autor, ordem embaralhada (quem
        // chama já embaralha o catálogo; embaralhar de novo aqui
        // garante mistura mesmo vindo de lista ordenada).
        Map<String, List<T>> byAuthor = new LinkedHashMap<>();
        for (T item : candidates) {
            String key = authorKey.of(item);
            if (key == null) key = "";
            List<T> queue = byAuthor.get(key);
            if (queue == null) {
                queue = new ArrayList<>();
                byAuthor.put(key, queue);
            }
            queue.add(item);
        }
        List<String> authors = new ArrayList<>(byAuthor.keySet());
        Map<String, Integer> nextIndex = new HashMap<>();
        for (String author : authors) {
            Collections.shuffle(byAuthor.get(author), random);
            nextIndex.put(author, 0);
        }
        Collections.shuffle(authors, random);

        // Janela deslizante dos últimos autores (exibidos + os que
        // forem entrando nesta página), mais recente no fim.
        List<String> window = new ArrayList<>();
        if (initialWindow != null) {
            for (String author : initialWindow) {
                if (author != null && !author.isEmpty()) {
                    window.add(author);
                }
            }
        }
        trimWindow(window);

        int cursor = authors.isEmpty() ? 0
                : random.nextInt(authors.size());
        while (result.size() < limit) {
            String chosen = null;
            // Janela cheia primeiro; só relaxa (10 -> 9 -> ... -> 0)
            // quando nenhum autor restante cabe fora da janela.
            for (int gap = AUTHOR_GAP; gap >= 0 && chosen == null; gap--) {
                for (int i = 0; i < authors.size(); i++) {
                    String author = authors.get(
                            (cursor + i) % authors.size());
                    if (nextIndex.get(author)
                            >= byAuthor.get(author).size()) {
                        continue;
                    }
                    if (inLast(window, author, gap)) continue;
                    chosen = author;
                    cursor = (cursor + i + 1) % authors.size();
                    break;
                }
            }
            if (chosen == null) break; // acabaram os candidatos
            int at = nextIndex.get(chosen);
            result.add(byAuthor.get(chosen).get(at));
            nextIndex.put(chosen, at + 1);
            window.add(chosen);
            trimWindow(window);
        }
        return result;
    }

    private static void trimWindow(List<String> window) {
        while (window.size() > AUTHOR_GAP) {
            window.remove(0);
        }
    }

    /** O autor está entre os últimos {@code gap} da janela? */
    private static boolean inLast(List<String> window, String author,
                                  int gap) {
        int from = Math.max(0, window.size() - gap);
        for (int i = from; i < window.size(); i++) {
            if (author.equals(window.get(i))) return true;
        }
        return false;
    }
}
