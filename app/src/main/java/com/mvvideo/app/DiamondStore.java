package com.mvvideo.app;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.HttpsCallableResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Via Láxia 0.47.6 — Diamantes: catálogo, carteira e compras.
 *
 * Pacotes (IDs EXATOS — criar os produtos no Play Console com estes
 * mesmos IDs, como produto consumível, senão a compra não aparece):
 *   diamonds_100    = 100 diamantes    (preço sugerido R$ 4,99)
 *   diamonds_500    = 500 diamantes    (preço sugerido R$ 19,99)
 *   diamonds_1000   = 1.000 diamantes  (preço sugerido R$ 34,99)
 *   diamonds_5000   = 5.000 diamantes  (preço sugerido R$ 149,99)
 *   diamonds_10000  = 10.000 diamantes (preço sugerido R$ 279,99)
 * O preço REAL é o que o Marco colocar no Play Console; o preço aqui
 * é só sugestão para a tela quando o Play ainda não respondeu.
 *
 * Carteira no Firebase (nunca só no aparelho):
 *   diamondWallets/{uid}              { balance, received, updatedAt }
 *   diamondTransactions/{uid}/items/{id}  histórico de compras/presentes
 *   diamondPurchases/{sha256(token)}  comprovante de cada compra
 * O aplicativo só LÊ a carteira. Escrever saldo só o servidor
 * (Cloud Function verifyDiamondPurchase / sendDiamondGift) — as
 * regras do Firestore negam escrita do cliente nestas coleções.
 * Por isso o saldo de teste antigo (SharedPreferences) foi removido:
 * saldo de verdade só entra depois da compra confirmada pelo Google.
 */
final class DiamondStore {

    static final String[] PRODUCT_IDS = {
            "diamonds_100", "diamonds_500", "diamonds_1000",
            "diamonds_5000", "diamonds_10000"
    };
    static final int[] PRODUCT_AMOUNTS = {100, 500, 1000, 5000, 10000};
    static final String[] PRODUCT_PRICES_SUGGESTED = {
            "R$ 4,99", "R$ 19,99", "R$ 34,99", "R$ 149,99", "R$ 279,99"
    };

    /** Quantidade de diamantes de um pacote, ou 0 se o ID não existe. */
    static int amountForProduct(String productId) {
        if (productId == null) return 0;
        for (int i = 0; i < PRODUCT_IDS.length; i++) {
            if (PRODUCT_IDS[i].equals(productId)) return PRODUCT_AMOUNTS[i];
        }
        return 0;
    }

    /** Preço sugerido (só para mostrar antes do Play responder). */
    static String suggestedPriceForProduct(String productId) {
        if (productId == null) return "";
        for (int i = 0; i < PRODUCT_IDS.length; i++) {
            if (PRODUCT_IDS[i].equals(productId)) return PRODUCT_PRICES_SUGGESTED[i];
        }
        return "";
    }

    private static FirebaseFunctions functions() {
        // As funções do Via Láxia moram em southamerica-east1 (São Paulo).
        return FirebaseFunctions.getInstance("southamerica-east1");
    }

    interface WalletCallback {
        void onResult(long balance, long received);
        void onError(String message);
    }

    /** Saldo atual da conta (uma leitura, via servidor). */
    static void getWallet(WalletCallback callback) {
        if (!AccountSync.isSignedIn()) {
            callback.onError("Entre na sua conta para ver seus diamantes.");
            return;
        }
        functions().getHttpsCallable("getDiamondWallet")
                .call(new HashMap<String, Object>())
                .addOnSuccessListener(result -> {
                    Map<String, Object> data = resultMap(result);
                    callback.onResult(number(data, "balance"), number(data, "received"));
                })
                .addOnFailureListener(e -> callback.onError(
                        "Não consegui ver seu saldo agora. Verifique a internet e tente de novo."));
    }

    /**
     * 0.47.78: saldo atual lido direto da carteira no Firestore,
     * sem depender de Cloud Function. Usado antes de comprar na
     * Loja para mostrar custo/saldo/restante e só falar em saldo
     * insuficiente quando for verdade.
     */
    static void fetchBalance(WalletCallback callback) {
        if (!AccountSync.isSignedIn()) {
            callback.onError("Entre na sua conta para ver seus diamantes.");
            return;
        }
        FirebaseFirestore.getInstance()
                .collection("diamondWallets")
                .document(AccountSync.currentUid())
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (snapshot == null || !snapshot.exists()) {
                        callback.onResult(0, 0);
                        return;
                    }
                    callback.onResult(number(snapshot, "balance"),
                            number(snapshot, "received"));
                })
                .addOnFailureListener(e -> callback.onError(
                        "Não consegui conferir seu saldo agora. "
                        + "Verifique a internet e tente de novo."));
    }

    interface BalanceListener {
        void onBalance(long balance, long received);
    }

    /** Escuta o saldo ao vivo: muda na tela assim que o servidor credita. */
    static ListenerRegistration listenBalance(String uid, BalanceListener listener) {
        return FirebaseFirestore.getInstance()
                .collection("diamondWallets").document(uid)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || snapshot == null || !snapshot.exists()) {
                        listener.onBalance(0, 0);
                        return;
                    }
                    listener.onBalance(number(snapshot, "balance"), number(snapshot, "received"));
                });
    }

    interface VerifyCallback {
        void onCredited(long amount, long balance);
        void onPending(String message);
        void onError(String message);
    }

    /**
     * Manda o comprovante da compra para o servidor validar no Google
     * Play. O saldo SÓ entra se o servidor confirmar; aqui nunca se
     * credita nada direto.
     */
    static void verifyPurchase(String productId, String purchaseToken,
                               VerifyCallback callback) {
        Map<String, Object> data = new HashMap<>();
        data.put("productId", productId);
        data.put("purchaseToken", purchaseToken);
        functions().getHttpsCallable("verifyDiamondPurchase").call(data)
                .addOnSuccessListener(result -> {
                    Map<String, Object> out = resultMap(result);
                    String status = String.valueOf(out.get("status"));
                    if ("credited".equals(status)) {
                        callback.onCredited(number(out, "amount"), number(out, "balance"));
                    } else if ("pending".equals(status)) {
                        callback.onPending(String.valueOf(out.get("message")));
                    } else {
                        callback.onError("Compra não confirmada. Nenhum diamante foi creditado.");
                    }
                })
                .addOnFailureListener(e -> callback.onError(
                        "Não consegui confirmar sua compra no servidor agora. "
                                + "O dinheiro não foi perdido: abra de novo a tela de "
                                + "diamantes e toque em \"Confirmar compras pendentes\"."));
    }

    interface GiftCallback {
        void onSent(long newBalance);
        void onError(String message);
    }

    /** Envia um presente: o servidor tira do seu saldo e soma para quem recebe. */
    static void sendGift(String targetUsername, int cost, String giftName,
                         GiftCallback callback) {
        Map<String, Object> data = new HashMap<>();
        data.put("targetUsername", targetUsername);
        data.put("cost", cost);
        data.put("giftName", giftName);
        functions().getHttpsCallable("sendDiamondGift").call(data)
                .addOnSuccessListener(result -> {
                    Map<String, Object> out = resultMap(result);
                    callback.onSent(number(out, "newBalance"));
                })
                .addOnFailureListener(e -> callback.onError(
                        e != null && e.getMessage() != null && e.getMessage().contains("insuficiente")
                                ? "Diamantes insuficientes: compre mais para presentear."
                                : "Não consegui enviar o presente agora. Tente de novo."));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> resultMap(HttpsCallableResult result) {
        Object data = result == null ? null : result.getData();
        if (data instanceof Map) return (Map<String, Object>) data;
        return new HashMap<>();
    }

    private static long number(Map<String, Object> data, String key) {
        Object value = data == null ? null : data.get(key);
        if (value instanceof Number) return ((Number) value).longValue();
        return 0;
    }

    private static long number(DocumentSnapshot snapshot, String key) {
        Object value = snapshot == null ? null : snapshot.get(key);
        if (value instanceof Number) return ((Number) value).longValue();
        return 0;
    }

    /** Histórico simples para a tela (últimas transações, se o servidor mandar). */
    static List<String> describeTransactions(Map<String, Object> data) {
        List<String> lines = new ArrayList<>();
        Object list = data == null ? null : data.get("transactions");
        if (!(list instanceof List)) return lines;
        for (Object item : (List<?>) list) {
            if (!(item instanceof Map)) continue;
            Map<?, ?> tx = (Map<?, ?>) item;
            Object type = tx.get("type");
            Object amount = tx.get("amount");
            if ("purchase".equals(String.valueOf(type))) {
                lines.add("+ " + amount + " 💎 — compra confirmada");
            } else if ("gift_sent".equals(String.valueOf(type))) {
                lines.add("- " + amount + " 💎 — presente enviado");
            } else if ("gift_received".equals(String.valueOf(type))) {
                lines.add("+ " + amount + " 💎 — presente recebido");
            }
        }
        return lines;
    }
}
