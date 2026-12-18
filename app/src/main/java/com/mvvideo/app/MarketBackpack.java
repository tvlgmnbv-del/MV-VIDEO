package com.mvvideo.app;

import com.google.firebase.functions.FirebaseFunctions;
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
        Map<String, Object> data = new HashMap<>();
        data.put("giftName", gift.name);
        data.put("quantity", Math.max(1, quantity));
        data.put("requestId", UUID.randomUUID().toString());
        functions().getHttpsCallable("buyBackpackGift").call(data)
                .addOnSuccessListener(result -> callback.onSuccess(
                        gift.emoji + " " + gift.name + " x"
                                + Math.max(1, quantity)
                                + " guardado na sua mochila 🎒"))
                .addOnFailureListener(e -> callback.onError(message(e,
                        "Não consegui comprar agora. Confira seu saldo "
                                + "e tente de novo.")));
    }

    static void sendFromBackpack(String itemId, String toUid,
                                 String toUsername, String giftLabel,
                                 Callback callback) {
        Map<String, Object> data = new HashMap<>();
        data.put("itemId", itemId);
        data.put("toUid", toUid);
        data.put("toUsername", toUsername == null ? "" : toUsername);
        data.put("requestId", UUID.randomUUID().toString());
        functions().getHttpsCallable("sendBackpackGift").call(data)
                .addOnSuccessListener(result -> callback.onSuccess(
                        "🎉 " + giftLabel + " enviado da mochila para @"
                                + toUsername + "!"))
                .addOnFailureListener(e -> callback.onError(message(e,
                        "Não consegui enviar da mochila agora. "
                                + "Tente de novo.")));
    }

    /** Saque: 10 diamantes = R$ 5,00 (R$ 0,50 por diamante), sem teto. */
    static String withdrawValueText(int diamonds) {
        long cents = diamonds * 50L;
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
                                + ") confirmado. Daqui a mais ou menos "
                                + "uma hora será creditado em sua conta, "
                                + "ou até menos: é só o tempo de receber "
                                + "a resposta do apoio."))
                .addOnFailureListener(e -> callback.onError(message(e,
                        "Não consegui pedir o saque agora. Confira os "
                                + "diamantes recebidos e tente de novo.")));
    }

    private static String message(Exception e, String fallback) {
        String m = e == null ? "" : String.valueOf(e.getMessage());
        if (m.contains("insuficiente") || m.contains("mínimo")
                || m.contains("chave Pix") || m.contains("mochila")
                || m.contains("si mesmo")) {
            return m;
        }
        return fallback;
    }
}
