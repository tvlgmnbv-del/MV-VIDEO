package com.mvvideo.app;

import android.graphics.Bitmap;
import android.graphics.Color;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 0.47.45 — Compra manual de diamantes via Pix.
 *
 * Escala confirmada pelo Marco: 2 diamantes = 1 real (pacotinho
 * de teste, ativo na grade junto dos outros), 10 = 5 reais,
 * 20 = 10, 30 = 15, 40 = 20, 50 = 25 e seguindo
 * (2 diamantes por real).
 * A chave Pix vive em config/pix no Firebase (chave aleatória do
 * Marco), nunca gravada no código do aplicativo. O pedido fica em
 * diamondOrders aguardando; o Marco confirma o pagamento no banco e
 * libera pelo Apoio ("Comunicação com Firebase"). Nenhuma
 * transferência é feita pelo aplicativo: quem paga é o usuário, no
 * banco dele, copiando o código ou lendo o QR Code.
 */
final class PixDiamonds {

    static final int[] PACK_DIAMONDS = {2, 10, 20, 30, 40, 50, 100, 150, 200, 500};

    static int amountReais(int diamonds) {
        return diamonds / 2;
    }

    interface ConfigCallback {
        void onConfig(String pixKey, String receiverName, String receiverCity);
        void onError(String message);
    }

    static void loadConfig(ConfigCallback callback) {
        FirebaseFirestore.getInstance().collection("config").document("pix")
                .get()
                .addOnSuccessListener(doc -> {
                    String key = doc.getString("pixKey");
                    if (key == null || key.trim().isEmpty()) {
                        callback.onError("Pagamento Pix ainda não configurado. "
                                + "Tente de novo mais tarde.");
                        return;
                    }
                    String name = doc.getString("receiverName");
                    String city = doc.getString("receiverCity");
                    callback.onConfig(key.trim(),
                            name == null ? "" : name.trim(),
                            city == null ? "" : city.trim());
                })
                .addOnFailureListener(e -> callback.onError(
                        "Não consegui carregar o pagamento Pix. "
                        + "Verifique a internet e tente de novo."));
    }

    interface OrderCallback {
        void onCreated(String orderId);
        void onError(String message);
    }

    // Validade real do pedido no dado: 30 minutos (igual ao
    // servidor automático). A contagem visual de 4 minutos ao
    // copiar é só o pedido de pressa na tela — nunca sobrescreve
    // este prazo, senão o Apoio mostra "expirado" com o Pix
    // ainda válido.
    static final long ORDER_VALIDITY_MS = 30L * 60L * 1000L;

    // 0.47.53: depois de copiar, o pagamento fica "em análise"
    // por 10 minutos — tempo de o Marco ver o Pix cair no Inter
    // e liberar pelo Apoio. Copiar NÃO prova pagamento.
    static final long ANALYSIS_MS = 10L * 60L * 1000L;

    static long analysisDeadlineAt(long copiedAt) {
        return copiedAt > 0 ? copiedAt + ANALYSIS_MS : 0L;
    }

    static void createOrder(String uid, long memberNumber, String userName,
                            String username, String identification,
                            String userEmail,
                            int diamonds, String clientOrderId,
                            OrderCallback callback) {
        // Só pacote da tabela oficial (2 diamantes = R$ 1,00).
        // O servidor confere pacote e preço de novo: o celular
        // nunca decide quanto credita.
        boolean packOk = false;
        for (int pack : PACK_DIAMONDS) if (pack == diamonds) packOk = true;
        if (!packOk || uid == null || uid.isEmpty()) {
            callback.onError("Pacote de diamantes inválido.");
            return;
        }
        long now = System.currentTimeMillis();
        Map<String, Object> order = new HashMap<>();
        order.put("uid", uid);
        order.put("memberNumber", memberNumber);
        order.put("userName", userName == null ? "" : userName);
        order.put("username", username == null ? ""
                : username.replace("@", "").trim());
        order.put("identification",
                identification == null ? "" : identification);
        // E-mail do comprador: vai na mensagem Muse/Firebase do
        // Apoio ("tal e-mail comprou R$ X = Y diamantes").
        order.put("userEmail", userEmail == null ? "" : userEmail.trim());
        order.put("diamonds", diamonds);
        order.put("amountReais", amountReais(diamonds));
        order.put("amountCents", amountReais(diamonds) * 100);
        order.put("status", "aguardando");
        // Nunca nasce liberado: só o Marco confirma e o servidor
        // credita. Copiar o Pix não prova pagamento.
        order.put("liberado", false);
        // Evento para o Apoio avisar uma vez só: "fulano comprou
        // Y diamantes por R$ Z — em análise". Não prova Pix pago.
        order.put("eventType", "compra_diamantes");
        order.put("analysisStatus", "em_analise");
        order.put("createdAt", now);
        order.put("expiresAt", now + ORDER_VALIDITY_MS);
        // Id determinístico da tentativa: tocar duas vezes, dar
        // timeout, tentar de novo ou ficar offline enfileirado
        // grava SEMPRE o mesmo documento — nunca duplica pedido.
        String orderId = clientOrderId == null
                || clientOrderId.isEmpty()
                ? uid + "_" + now : clientOrderId;
        // ID único do pedido também dentro do documento, para
        // nunca confundir uma compra com outra.
        order.put("orderId", orderId);
        com.google.firebase.firestore.DocumentReference ref =
                FirebaseFirestore.getInstance()
                        .collection("diamondOrders").document(orderId);
        ref.set(order)
                .addOnSuccessListener(unused ->
                        callback.onCreated(orderId))
                .addOnFailureListener(e -> {
                    // Se a primeira gravação chegou ao servidor e
                    // só a resposta se perdeu, a segunda vira
                    // "update" e a regra recusa — mas o pedido
                    // existe: confere e trata como criado.
                    ref.get()
                            .addOnSuccessListener(doc -> {
                                if (doc != null && doc.exists()
                                        && uid.equals(
                                                doc.getString("uid"))) {
                                    callback.onCreated(orderId);
                                } else {
                                    callback.onError(
                                            "Não consegui registrar o "
                                            + "pedido. Verifique a "
                                            + "internet e tente de novo.");
                                }
                            })
                            .addOnFailureListener(ignored ->
                                    callback.onError(
                                            "Não consegui registrar o "
                                            + "pedido. Verifique a "
                                            + "internet e tente de novo."));
                });
    }

    // Copiar grava só copiedAt. O prazo (expiresAt) é o do
    // servidor/pedido (30 min) e não é encurtado para 4 min.
    static void markCopied(String orderId) {
        if (orderId == null || orderId.isEmpty()) return;
        Map<String, Object> update = new HashMap<>();
        update.put("copiedAt", System.currentTimeMillis());
        FirebaseFirestore.getInstance().collection("diamondOrders")
                .document(orderId).update(update);
    }

    /** Payload Pix copia-e-cola (BR Code / EMV) com valor fechado. */
    static String payload(String pixKey, String receiverName,
                          String receiverCity, int amountReais,
                          String txid) {
        // 0.47.63: descricao unica por pedido, junto do txid
        // unico, para o banco nao tratar compra nova de mesmo
        // valor/recebedor como repeticao da anterior.
        String merchant = field("00", "br.gov.bcb.pix")
                + field("01", pixKey)
                + field("02", "VIALAXIA " + cleanTxid(txid));
        StringBuilder sb = new StringBuilder();
        sb.append(field("00", "01"));
        sb.append(field("26", merchant));
        sb.append(field("52", "0000"));
        sb.append(field("53", "986"));
        sb.append(field("54", String.format(Locale.US, "%d.00", amountReais)));
        sb.append(field("58", "BR"));
        sb.append(field("59", clean(receiverName, 25)));
        sb.append(field("60", clean(receiverCity, 15)));
        sb.append(field("62", field("05", cleanTxid(txid))));
        sb.append("6304");
        sb.append(crc16(sb.toString()));
        return sb.toString();
    }

    static Bitmap qrBitmap(String payload, int sizePx) {
        try {
            Map<EncodeHintType, Object> hints = new HashMap<>();
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.MARGIN, 2);
            BitMatrix matrix = new QRCodeWriter().encode(
                    payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints);
            Bitmap bitmap = Bitmap.createBitmap(
                    sizePx, sizePx, Bitmap.Config.ARGB_8888);
            for (int x = 0; x < sizePx; x++) {
                for (int y = 0; y < sizePx; y++) {
                    bitmap.setPixel(x, y,
                            matrix.get(x, y) ? Color.BLACK : Color.WHITE);
                }
            }
            return bitmap;
        } catch (Exception e) {
            return null;
        }
    }

    private static String field(String id, String value) {
        return id + String.format(Locale.US, "%02d", value.length()) + value;
    }

    private static String clean(String value, int max) {
        String v = value == null ? "" : value;
        v = Normalizer.normalize(v, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9 ]", "")
                .trim();
        if (v.isEmpty()) v = "VIA LAXIA";
        return v.length() > max ? v.substring(0, max).trim() : v;
    }

    private static String cleanTxid(String txid) {
        String v = txid == null ? "" : txid.replaceAll("[^A-Za-z0-9]", "");
        if (v.isEmpty()) v = "VIALAXIA";
        // 0.47.63 (causa do bloqueio no banco): o id do pedido
        // comeca pelo uid, igual em toda compra; cortar os
        // PRIMEIROS 25 caracteres gerava o MESMO txid sempre e
        // o banco recusava como pagamento repetido. O fim do id
        // traz o instante da compra: unico por pedido.
        return v.length() > 25 ? v.substring(v.length() - 25) : v;
    }

    private static String crc16(String data) {
        int crc = 0xFFFF;
        byte[] bytes = data.getBytes(StandardCharsets.UTF_8);
        for (byte b : bytes) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) != 0
                        ? ((crc << 1) ^ 0x1021) : (crc << 1);
                crc &= 0xFFFF;
            }
        }
        return String.format(Locale.US, "%04X", crc);
    }
}
