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
 * Escala confirmada pelo Marco: 10 diamantes = 5 reais, 20 = 10,
 * 30 = 15, 40 = 20, 50 = 25 e seguindo (2 diamantes por real).
 * A chave Pix vive em config/pix no Firebase (chave aleatória do
 * Marco), nunca gravada no código do aplicativo. O pedido fica em
 * diamondOrders aguardando; o Marco confirma o pagamento no banco e
 * libera pelo Apoio ("Comunicação com Firebase"). Nenhuma
 * transferência é feita pelo aplicativo: quem paga é o usuário, no
 * banco dele, copiando o código ou lendo o QR Code.
 */
final class PixDiamonds {

    static final int[] PACK_DIAMONDS = {10, 20, 30, 40, 50, 100, 150, 200};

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

    static void createOrder(String uid, long memberNumber, String userName,
                            int diamonds, OrderCallback callback) {
        long now = System.currentTimeMillis();
        Map<String, Object> order = new HashMap<>();
        order.put("uid", uid);
        order.put("memberNumber", memberNumber);
        order.put("userName", userName == null ? "" : userName);
        order.put("diamonds", diamonds);
        order.put("amountReais", amountReais(diamonds));
        order.put("status", "aguardando");
        order.put("createdAt", now);
        // A contagem de 4 minutos começa quando o usuário copia o
        // código; expiresAt é atualizado nesse momento.
        order.put("expiresAt", 0L);
        FirebaseFirestore.getInstance().collection("diamondOrders")
                .add(order)
                .addOnSuccessListener(ref -> callback.onCreated(ref.getId()))
                .addOnFailureListener(e -> callback.onError(
                        "Não consegui registrar o pedido. "
                        + "Verifique a internet e tente de novo."));
    }

    static void markCopied(String orderId) {
        if (orderId == null || orderId.isEmpty()) return;
        long now = System.currentTimeMillis();
        Map<String, Object> update = new HashMap<>();
        update.put("copiedAt", now);
        update.put("expiresAt", now + 4L * 60L * 1000L);
        FirebaseFirestore.getInstance().collection("diamondOrders")
                .document(orderId).update(update);
    }

    /** Payload Pix copia-e-cola (BR Code / EMV) com valor fechado. */
    static String payload(String pixKey, String receiverName,
                          String receiverCity, int amountReais,
                          String txid) {
        String merchant = field("00", "br.gov.bcb.pix")
                + field("01", pixKey);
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
        return v.length() > 25 ? v.substring(0, 25) : v;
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
