package com.mvvideo.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
        // 0.47.60 (ANR): quem chama ja embaralha o catalogo. Antes
        // esta classe agrupava os milhares de candidatos por autor
        // (uma lista por autor), embaralhava cada lista e todos os
        // autores, so para entregar uma pagina de 30 — na tela
        // principal, com o video tocando. Agora varre a lista ja
        // embaralhada e para assim que a pagina enche, respeitando
        // a janela de 10 autores. So relaxa a janela (10 -> 5 -> 0)
        // se nao houver autores suficientes para encher a pagina.
        List<String> window = new ArrayList<>();
        if (initialWindow != null) {
            for (String author : initialWindow) {
                if (author != null && !author.isEmpty()) {
                    window.add(author);
                }
            }
        }
        trimWindow(window);
        java.util.Set<T> picked = java.util.Collections.newSetFromMap(
                new java.util.IdentityHashMap<>());
        int[] gaps = {AUTHOR_GAP, 5, 0};
        for (int gap : gaps) {
            for (T item : candidates) {
                if (result.size() >= limit) break;
                if (picked.contains(item)) continue;
                String author = authorKey.of(item);
                if (author == null || author.isEmpty()) {
                    author = "item:" + System.identityHashCode(item);
                }
                if (inLast(window, author, gap)) continue;
                picked.add(item);
                result.add(item);
                window.add(author);
                trimWindow(window);
            }
            if (result.size() >= limit) break;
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
