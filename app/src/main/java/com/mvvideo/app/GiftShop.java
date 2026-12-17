package com.mvvideo.app;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * 0.47.46 — Loja de presentes da live (pedido do Marco, estilo das
 * fotos que ele mandou, com ícones próprios em emoji e nomes/preços
 * das fotos; nenhuma arte ou marca de outra plataforma).
 *
 * Enviar presente: transação no Firestore que debita o saldo de quem
 * manda, credita "received" de quem recebe e registra giftEvents.
 * As regras só deixam diminuir o próprio balance e aumentar o
 * received de outro; ninguém aumenta o próprio saldo pelo aparelho.
 */
final class GiftShop {

    static final class Gift {
        final String emoji;
        final String name;
        final int price;
        final String tab; // presente, fas, acessorios, vip

        Gift(String emoji, String name, int price, String tab) {
            this.emoji = emoji;
            this.name = name;
            this.price = price;
            this.tab = tab;
        }
    }

    static final Gift[] CATALOG = {
            new Gift("🌹", "Rosa", 10, "fas"),
            new Gift("✈️", "Avião de Papel", 1, "fas"),
            new Gift("🎵", "Nota Musical", 1, "fas"),
            new Gift("🐼", "Panda", 1, "fas"),
            new Gift("👐", "Mãozinhas", 1, "fas"),
            new Gift("🍦", "Sorvete", 5, "fas"),
            new Gift("🩴", "Chinelos", 10, "fas"),
            new Gift("⭐", "Estrela", 10, "fas"),
            new Gift("🍀", "Trevo", 15, "fas"),
            new Gift("💖", "Te Amo", 20, "fas"),
            new Gift("🧀", "Pão de queijo", 49, "presente"),
            new Gift("🌍", "Viagem mundial", 50, "presente"),
            new Gift("💰", "Saco de Ouro", 50, "presente"),
            new Gift("🍗", "Coxinha", 69, "presente"),
            new Gift("🍲", "Feijoada", 79, "presente"),
            new Gift("🫐", "Açaí", 99, "presente"),
            new Gift("☕", "Café", 99, "presente"),
            new Gift("🏆", "Troféu", 99, "presente"),
            new Gift("🍧", "Gelado", 99, "presente"),
            new Gift("👑", "Coroa", 199, "acessorios"),
            new Gift("📿", "Colar", 399, "acessorios"),
            new Gift("🪘", "Bongô", 399, "presente"),
            new Gift("🥁", "Djembê", 399, "presente"),
            new Gift("🪸", "Coral", 399, "presente"),
            new Gift("🐼", "Pandas", 499, "presente"),
            new Gift("🦜", "Arara", 699, "presente"),
            new Gift("🦄", "Unicórnio", 2599, "vip"),
            new Gift("🎡", "Roda-gigante", 1999, "vip"),
            new Gift("💍", "Case Comigo", 1999, "vip"),
            new Gift("💘", "Cupido", 1999, "vip"),
            new Gift("🐆", "Leopardo", 1999, "vip"),
            new Gift("🦪", "Pérola", 1299, "acessorios"),
            new Gift("🔫", "Pistola de Diamantes Via Láxia", 999, "vip"),
            new Gift("🐳", "Baleia", 3999, "vip"),
            new Gift("🐋", "Baleia Azul", 7999, "vip"),
            new Gift("🔥", "Fênix", 2999, "vip"),
            new Gift("🐉", "Dragão", 2999, "vip"),
            new Gift("🐲", "Dragão Dourado", 11999, "vip"),
            new Gift("🚢", "Cruzeiro", 5999, "vip"),
            new Gift("🏰", "Castelo", 5999, "vip"),
            new Gift("🦁", "Leão", 5999, "vip"),
            new Gift("🫎", "Alce", 4999, "vip"),
            new Gift("🏝️", "Ilha do Amor", 9999, "vip"),
            new Gift("🦜", "Arara Vermelha", 999, "vip"),
            new Gift("💐", "Buquê", 10, "fas"),
            new Gift("🧉", "Chimarrão", 20, "fas"),
            new Gift("✨", "Brinco", 50, "acessorios"),
            new Gift("💍", "Aliança", 200, "acessorios"),
            new Gift("🍫", "Chocolate", 259, "presente"),
            new Gift("🏎️", "Ferrari", 1000, "vip"),
    };

    interface SendCallback {
        void onSent(long newBalance);
        void onError(String message);
    }

    static void send(String fromUid, String fromName, long fromNumber,
                     String toUid, String toUsername, Gift gift, int quantity,
                     SendCallback callback) {
        final int cost = gift.price * Math.max(1, quantity);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference senderWallet =
                db.collection("diamondWallets").document(fromUid);
        DocumentReference receiverWallet =
                db.collection("diamondWallets").document(toUid);
        DocumentReference event = db.collection("giftEvents").document();
        db.runTransaction(transaction -> {
            com.google.firebase.firestore.DocumentSnapshot sender =
                    transaction.get(senderWallet);
            long balance = sender.exists() && sender.getLong("balance") != null
                    ? sender.getLong("balance") : 0L;
            if (balance < cost) {
                throw new IllegalStateException("insuficiente");
            }
            com.google.firebase.firestore.DocumentSnapshot receiver =
                    transaction.get(receiverWallet);
            long received = receiver.exists()
                    && receiver.getLong("received") != null
                    ? receiver.getLong("received") : 0L;
            long receiverBalance = receiver.exists()
                    && receiver.getLong("balance") != null
                    ? receiver.getLong("balance") : 0L;
            long now = System.currentTimeMillis();
            Map<String, Object> senderUpdate = new HashMap<>();
            senderUpdate.put("balance", balance - cost);
            senderUpdate.put("received", sender.exists()
                    && sender.getLong("received") != null
                    ? sender.getLong("received") : 0L);
            senderUpdate.put("updatedAt", now);
            transaction.set(senderWallet, senderUpdate);
            Map<String, Object> receiverUpdate = new HashMap<>();
            receiverUpdate.put("balance", receiverBalance);
            receiverUpdate.put("received", received + cost);
            receiverUpdate.put("updatedAt", now);
            transaction.set(receiverWallet, receiverUpdate);
            Map<String, Object> giftEvent = new HashMap<>();
            giftEvent.put("fromUid", fromUid);
            giftEvent.put("fromName", fromName == null ? "" : fromName);
            giftEvent.put("fromNumber", fromNumber);
            giftEvent.put("toUid", toUid);
            giftEvent.put("toUsername", toUsername == null ? "" : toUsername);
            giftEvent.put("giftName", gift.name);
            giftEvent.put("giftEmoji", gift.emoji);
            giftEvent.put("quantity", Math.max(1, quantity));
            giftEvent.put("cost", cost);
            giftEvent.put("createdAt", now);
            transaction.set(event, giftEvent);
            return balance - cost;
        }).addOnSuccessListener(newBalance ->
                callback.onSent(newBalance == null ? 0L : newBalance))
          .addOnFailureListener(e -> callback.onError(
                e != null && String.valueOf(e.getMessage())
                        .contains("insuficiente")
                        ? "Diamantes insuficientes: compre mais pelo Pix "
                                + "para presentear."
                        : "Não consegui enviar o presente agora. "
                                + "Confira o @ de quem recebe e tente de novo."));
    }
}
