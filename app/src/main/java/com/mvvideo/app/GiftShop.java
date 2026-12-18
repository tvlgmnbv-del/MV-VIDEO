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
            new Gift("🦅", "Águia", 999, "vip"),
            new Gift("🏹", "Flecha do Cupido", 159, "presente"),
            new Gift("🐯", "Tigre Branco", 25999, "vip"),
            new Gift("🐚", "Concha", 1, "fas"),
            new Gift("💃", "Dançarina", 599, "presente"),
            new Gift("🕺", "Dançarino", 599, "presente"),
            new Gift("💋", "Beijo", 299, "presente"),
            new Gift("🍸", "Coquetel", 1, "fas"),
            new Gift("🥂", "Saúde", 1, "fas"),
            new Gift("🦄", "Unicórnio Rosa", 999, "vip"),
            new Gift("👋", "Tchau-Tchau", 499, "presente"),
            new Gift("😘", "Xavecão", 259, "presente"),
            new Gift("🍾", "Beba champanhe", 159, "presente"),
            new Gift("🌌", "Universo", 45999, "vip"),
            new Gift("💃", "Vamos dançar", 1999, "vip"),
            new Gift("🐚", "Concha Rosa", 5, "fas"),
            new Gift("🦪", "Pérola do Mar", 10, "fas"),
            new Gift("✨", "Concha Estelar", 50, "presente"),
            new Gift("🏛️", "Palácio", 200, "presente"),
            new Gift("🚘", "Limousine", 19999, "vip"),
            new Gift("🕶️", "Óculos Estrela", 99, "acessorios"),
            new Gift("🎤", "Passe o microfone", 359, "presente"),
            new Gift("☄️", "Chuva de Meteoros", 99, "presente"),
            new Gift("⛲", "Fonte dos Desejos", 200, "presente"),
            new Gift("🧉", "Chimarrão da Live", 1, "fas"),
            new Gift("🌹", "Rosa Vermelha", 70, "presente"),
            new Gift("🌸", "Flor", 1, "fas"),
            new Gift("🥥", "Coco", 29, "fas"),
            new Gift("💋", "Beijinho", 1, "fas"),
            new Gift("❤️", "Coração", 1, "fas"),
            new Gift("🔔", "Sino", 5, "fas"),
            new Gift("🇧🇷", "Bandeira Nacional", 20, "fas"),
            new Gift("📖", "A Bíblia", 1, "fas"),
            new Gift("🎂", "Bolo", 50, "presente"),
            new Gift("💎", "Chuva de Diamantes", 600, "vip"),
            new Gift("🔥", "Fogueira", 10, "fas"),
            new Gift("🎉", "Festival", 999, "vip"),
            new Gift("🦜", "Tucano", 199, "presente"),
            new Gift("🎭", "Carro Alegórico", 999, "vip"),
            new Gift("🧰", "Baú", 199, "presente"),
            new Gift("🍬", "Pote de Doces", 89, "presente"),
            new Gift("⭐", "Super Fã", 1, "fas"),
            new Gift("🎈", "Anime-Se", 9, "fas"),
            new Gift("🎀", "Fita", 99, "acessorios"),
            new Gift("💌", "Carta de Amor", 1999, "vip"),
            new Gift("✈️", "Aeronave", 5999, "vip"),
            new Gift("🤫", "Confissão", 199, "presente"),
            new Gift("📸", "Cabina", 199, "presente"),
            new Gift("🕯️", "Jantar à Luz", 699, "presente"),
            // 0.47.78 (Marco): presentes valiosos, sem aposta.
            // Valores convertidos a 10 diamantes = R$ 5,00.
            new Gift("🪙", "Pepita de Ouro", 100, "vip"),
            new Gift("🥈", "20 Prata", 20, "presente"),
            new Gift("🟠", "35 Cobre", 34, "presente"),
            new Gift("⚫", "1 kg de Chumbo", 60, "presente"),
            new Gift("⚙️", "2 Aço", 1, "presente"),
            new Gift("⚪", "Platina", 36, "presente"),
            new Gift("🪙", "Níquel", 220, "vip"),
            new Gift("💠", "Água-marinha", 30, "presente"),
            new Gift("💗", "Turmalina", 100, "vip"),
            new Gift("💜", "Alexandrita", 560, "vip"),
            new Gift("💎", "Diamante", 700, "vip"),
    };

    /** Valores do Marco: 10 diamantes = R$ 5,00. */
    static final int GOLD_NUGGET_DIAMONDS = 100;
    static final int GOLD_NUGGET_REAIS = 50;

    /**
     * 0.47.78 (Marco): nomes valiosos distribuídos por faixa de
     * preço na Loja. É só nome/valor de referência exibido: sem
     * aposta, sem tabela financeira, sem ganho e sem saque pelo
     * item. Por trás continua o débito exato em diamantes.
     * Topázio segue sem valor definido pelo Marco.
     */
    static String priceTierName(int price) {
        if (price < 5) return "chumbo";
        if (price < 10) return "cobre";
        if (price < 20) return "níquel";
        if (price < 50) return "aço";
        if (price < GOLD_NUGGET_DIAMONDS) return "prata";
        if (price < 2 * GOLD_NUGGET_DIAMONDS) return "ouro";
        if (price < 600) return "platina";
        if (price < 1000) return "água-marinha";
        if (price < 2000) return "topázio";
        if (price < 5000) return "turmalina";
        if (price < 10000) return "alexandrita";
        if (price < 20000) return "urânio";
        return "diamante";
    }

    private static String tierReference(String tier) {
        switch (tier) {
            case "ouro": return "1 pepita = R$ 50,00";
            case "prata": return "20 prata = R$ 10,00";
            case "cobre": return "35 cobre = R$ 17,00";
            case "chumbo": return "1 kg = R$ 30,00";
            case "aço": return "aço = R$ 0,25";
            case "platina": return "platina = R$ 18,00";
            case "níquel": return "níquel = R$ 110,00 • compra tudo";
            case "urânio": return "urânio = 25 dólares";
            case "água-marinha": return "1 = R$ 15,00 • função baixa";
            case "turmalina": return "turmalina = 50";
            case "alexandrita":
                return "alexandrita = R$ 280,00 • perfil VIP";
            case "diamante":
                return "diamante = 350 • VIP Pro";
            default: return tier; // topázio: valor ainda não definido
        }
    }

    /** Rótulo exato dos presentes valiosos do Marco. */
    static String priceLabel(Gift gift) {
        if (gift == null) return "";
        String exact = null;
        switch (gift.name) {
            case "Pepita de Ouro":
                exact = "1 pepita de ouro = R$ 50,00"; break;
            case "20 Prata":
                exact = "20 prata = R$ 10,00"; break;
            case "35 Cobre":
                exact = "35 cobre = R$ 17,00"; break;
            case "1 kg de Chumbo":
                exact = "1 kg de chumbo = R$ 30,00"; break;
            case "2 Aço":
                exact = "aço = R$ 0,25 cada"; break;
            case "Platina":
                exact = "platina = R$ 18,00"; break;
            case "Níquel":
                exact = "níquel = R$ 110,00 • compra tudo"; break;
            case "Água-marinha":
                exact = "1 água-marinha = R$ 15,00 • função baixa";
                break;
            case "Turmalina":
                exact = "turmalina = 50"; break;
            case "Alexandrita":
                exact = "alexandrita = R$ 280,00 • perfil VIP";
                break;
            case "Diamante":
                exact = "diamante = 350 • VIP Pro"; break;
            default: break;
        }
        if (exact != null) return exact + " • 💎 " + gift.price;
        return priceLabel(gift.price);
    }

    /** Rótulo da faixa + custo exato em diamantes. */
    static String priceLabel(int price) {
        String tier = priceTierName(price);
        return tierReference(tier) + " • 💎 " + price;
    }

    interface SendCallback {
        void onSent(long newBalance);
        void onError(String message);
    }

    static void send(String fromUid, String fromName, long fromNumber,
                     String toUid, String toUsername, Gift gift, int quantity,
                     SendCallback callback) {
        if (fromUid == null || toUid == null
                || fromUid.equals(toUid)) {
            callback.onError("Você não pode presentear a si mesmo. "
                    + "Escolha outra pessoa.");
            return;
        }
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
