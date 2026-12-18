package com.mvvideo.app;

import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;
import com.google.firebase.functions.HttpsCallableResult;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 0.47.77 — Mercado, mochila e saque (pedido do Marco).
 * Comprar no mercado guarda o presente na mochila (backpackItems);
 * enviar da mochila não cobra de novo; saque reserva diamantes
 * recebidos e avisa o apoio para o Marco validar antes de pagar.
 * Toda movimentação de saldo é transação no servidor
 * (functions/market.js), na carteira única diamondWallets/{uid}.
 */
final class MarketBackpack {

    private static FirebaseFunctions functions() {
        return FirebaseFunctions.getInstance("southamerica-east1");
    }

    interface Callback {
        void onSuccess(String message);
        void onError(String message);
    }

    static void buy(GiftShop.Gift gift, int quantity, Callback callback) {
        buy(gift, quantity, "", callback);
    }

    /** Níquel compra tudo: consome o níquel da mochila no servidor. */
    static void buyWithNickel(GiftShop.Gift gift, int quantity,
                              String nickelItemId, Callback callback) {
        buy(gift, quantity, nickelItemId, callback);
    }

    private static void buy(GiftShop.Gift gift, int quantity,
                            String paymentItemId, Callback callback) {
        Map<String, Object> data = new HashMap<>();
        data.put("giftName", gift.name);
        data.put("quantity", Math.max(1, quantity));
        data.put("requestId", UUID.randomUUID().toString());
        if (paymentItemId != null && !paymentItemId.isEmpty()) {
            data.put("paymentItemId", paymentItemId);
        }
        functions().getHttpsCallable("buyBackpackGift").call(data)
                .addOnSuccessListener(result -> {
                    String remaining = "";
                    Object balance = resultData(result).get("balance");
                    if (balance instanceof Number) {
                        remaining = " Saldo restante: 💎 "
                                + ((Number) balance).longValue() + ".";
                    }
                    String vip = "";
                    Object tier = resultData(result).get("vipTier");
                    if ("vip_pro".equals(tier)) {
                        vip = " Sua conta virou VIP Pro 💎";
                    } else if ("vip".equals(tier)) {
                        vip = " Seu perfil virou VIP 💜";
                    }
                    callback.onSuccess(
                            gift.emoji + " " + gift.name + " x"
                                    + Math.max(1, quantity)
                                    + " guardado na sua mochila 🎒"
                                    + remaining + vip);
                })
                .addOnFailureListener(e -> callback.onError(message(e,
                        "Não consegui comprar agora. Seu saldo não "
                                + "foi mexido. Tente de novo.")));
    }

    static void sendFromBackpack(String itemId, String toUid,
                                 String toUsername, String giftLabel,
                                 Callback callback) {
        sendFromBackpack(itemId, toUid, toUsername, giftLabel,
                "", "", callback);
    }

    /**
     * Presente da mochila dentro da live: o servidor consome o
     * item, credita o dono e publica o aviso (balão/animação)
     * para todos na mesma transação.
     */
    static void sendFromBackpackToLive(String itemId, String hostUid,
                                       String hostUsername,
                                       String liveId, String giftLabel,
                                       Callback callback) {
        sendFromBackpack(itemId, hostUid, hostUsername, giftLabel,
                hostUid, liveId, callback);
    }

    private static void sendFromBackpack(String itemId, String toUid,
                                         String toUsername,
                                         String giftLabel,
                                         String liveHostUid,
                                         String liveId,
                                         Callback callback) {
        Map<String, Object> data = new HashMap<>();
        data.put("itemId", itemId);
        data.put("toUid", toUid);
        data.put("toUsername", toUsername == null ? "" : toUsername);
        if (liveHostUid != null && !liveHostUid.isEmpty()) {
            data.put("liveHostUid", liveHostUid);
            data.put("liveId", liveId == null ? "" : liveId);
        }
        data.put("requestId", UUID.randomUUID().toString());
        functions().getHttpsCallable("sendBackpackGift").call(data)
                .addOnSuccessListener(result -> callback.onSuccess(
                        "🎉 " + giftLabel + " enviado da mochila para @"
                                + toUsername + "!"))
                .addOnFailureListener(e -> callback.onError(message(e,
                        "Não consegui enviar da mochila agora. "
                                + "Tente de novo.")));
    }

    /**
     * 0.47.79 (Marco): enviar da mochila pelo NÚMERO do usuário.
     * Só o número vai daqui; o servidor (sendBackpackGift) resolve
     * o número para um usuário único e recusa se não achar ou se
     * houver mais de uma conta com esse número. Sem cobrar de
     * novo: consome 1 unidade já paga da mochila.
     */
    static void sendFromBackpackByNumber(String itemId,
                                         long toMemberNumber,
                                         String giftLabel,
                                         Callback callback) {
        Map<String, Object> data = new HashMap<>();
        data.put("itemId", itemId);
        data.put("toMemberNumber", toMemberNumber);
        data.put("requestId", UUID.randomUUID().toString());
        functions().getHttpsCallable("sendBackpackGift").call(data)
                .addOnSuccessListener(result -> {
                    Map<String, Object> out = resultData(result);
                    Object name = out.get("toName");
                    Object username = out.get("toUsername");
                    String who = "";
                    if (name instanceof String
                            && !((String) name).trim().isEmpty()) {
                        who = ((String) name).trim();
                    }
                    if (username instanceof String
                            && !((String) username).trim().isEmpty()) {
                        who += (who.isEmpty() ? "" : " ")
                                + "@" + ((String) username).trim();
                    }
                    if (who.isEmpty()) {
                        who = "usuário nº " + toMemberNumber;
                    }
                    callback.onSuccess("🎉 " + giftLabel
                            + " enviado da mochila para " + who
                            + " (nº " + toMemberNumber + ")!");
                })
                .addOnFailureListener(e -> callback.onError(message(e,
                        "Não consegui enviar da mochila agora. "
                                + "Nada foi enviado. Tente de novo.")));
    }


    /**
     * Presente na live pagando com diamantes: quem confere o
     * saldo, desconta, credita o dono da live e avisa todo
     * mundo é o servidor (sendLiveGift). O celular só manda
     * qual presente e de quem é a live — preço nunca vai daqui.
     */
    static void sendLiveGift(GiftShop.Gift gift, String hostUid,
                             String liveId, Callback callback) {
        Map<String, Object> data = new HashMap<>();
        data.put("giftName", gift.name);
        data.put("hostUid", hostUid == null ? "" : hostUid);
        data.put("liveId", liveId == null ? "" : liveId);
        data.put("quantity", 1);
        data.put("requestId", UUID.randomUUID().toString());
        functions().getHttpsCallable("sendLiveGift").call(data)
                .addOnSuccessListener(result -> {
                    String remaining = "";
                    Object balance = resultData(result).get("balance");
                    if (balance instanceof Number) {
                        remaining = " Saldo: 💎 "
                                + ((Number) balance).longValue() + ".";
                    }
                    callback.onSuccess(gift.emoji + " " + gift.name
                            + " enviado para o dono da live!"
                            + remaining);
                })
                .addOnFailureListener(e -> callback.onError(message(e,
                        "Não consegui enviar o presente agora. "
                                + "Seu saldo não foi mexido. "
                                + "Tente de novo.")));
    }

    /** Negociante: 10 diamantes = R$ 2,00 (R$ 0,20 por diamante; 500 = R$ 100,00). */
    static String withdrawValueText(int diamonds) {
        long cents = diamonds * 20L;
        return "R$ " + (cents / 100) + ","
                + String.format(java.util.Locale.US, "%02d", cents % 100);
    }

    static void requestWithdraw(int diamonds, String pixKey,
                                Callback callback) {
        Map<String, Object> data = new HashMap<>();
        data.put("diamonds", diamonds);
        data.put("pixKey", pixKey == null ? "" : pixKey.trim());
        data.put("requestId", UUID.randomUUID().toString());
        functions().getHttpsCallable("requestDiamondWithdraw").call(data)
                .addOnSuccessListener(result -> callback.onSuccess(
                        "Pedido de saque de " + diamonds + " diamantes ("
                                + withdrawValueText(diamonds)
                                + ") confirmado. Em até um dia útil "
                                + "o dinheiro será creditado em sua "
                                + "conta, depois da verificação do "
                                + "apoio."))
                .addOnFailureListener(e -> callback.onError(message(e,
                        "Não consegui pedir o saque agora. Seus "
                                + "diamantes não foram mexidos. "
                                + "Tente de novo.")));
    }

    private static Map<String, Object> resultData(
            HttpsCallableResult result) {
        Object data = result == null ? null : result.getData();
        if (data instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) data;
            return map;
        }
        return new HashMap<>();
    }

    /**
     * 0.47.78: erro de saldo só quando o servidor diz que é saldo.
     * Função ainda não publicada/indisponível (NOT_FOUND,
     * UNIMPLEMENTED, UNAVAILABLE, INTERNAL) é erro do serviço da
     * loja — nunca mandar conferir saldo de quem tem saldo.
     */
    private static String message(Exception e, String fallback) {
        String m = e == null ? "" : String.valueOf(e.getMessage());
        if (m.contains("Não achei usuário")
                || m.contains("mais de uma conta")
                || m.contains("presentear a si mesmo")) {
            return m;
        }
        if (e instanceof FirebaseFunctionsException) {
            FirebaseFunctionsException.Code code =
                    ((FirebaseFunctionsException) e).getCode();
            if (code == FirebaseFunctionsException.Code.NOT_FOUND
                    || code == FirebaseFunctionsException.Code.UNIMPLEMENTED
                    || code == FirebaseFunctionsException.Code.UNAVAILABLE
                    || code == FirebaseFunctionsException.Code.INTERNAL) {
                return "O serviço da loja está indisponível no "
                        + "momento. Seu saldo não foi mexido. "
                        + "Tente de novo mais tarde.";
            }
            if (code == FirebaseFunctionsException.Code.UNAUTHENTICATED
                    || code == FirebaseFunctionsException.Code.PERMISSION_DENIED) {
                return "Entre na sua conta de novo para continuar. "
                        + "Seu saldo não foi mexido.";
            }
            if (code == FirebaseFunctionsException.Code.FAILED_PRECONDITION
                    && !m.isEmpty() && !"null".equals(m)) {
                return m;
            }
        }
        if (m.contains("insuficiente") || m.contains("live já encerrou")
                || m.contains("live não está no ar")
                || m.contains("mínimo")
                || m.contains("chave Pix") || m.contains("mochila")
                || m.contains("si mesmo")) {
            return m;
        }
        return fallback;
    }
}
