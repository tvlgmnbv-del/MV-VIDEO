package com.mvvideo.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Capa realista do Via Láxia (mulher ajoelhada com câmera verde comprida,
 * fundo marrom escuro). A imagem viaja como texto base64 em res/raw porque
 * o envio ao GitHub só aceita texto; é decodificada ao abrir a tela.
 * O ícone do launcher continua vetorial: o ícone adaptativo não aceitou a
 * foto e quebrava a compilação.
 */
final class CoverImage {
    private static Bitmap cached;

    private CoverImage() {}

    static Bitmap bitmap(Context context) {
        if (cached != null) return cached;
        try (InputStream in = context.getResources().openRawResource(R.raw.via_like_cover_b64)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            String text = new String(out.toByteArray(), StandardCharsets.UTF_8)
                    .replaceAll("\\s", "");
            byte[] bytes = Base64.decode(text, Base64.DEFAULT);
            cached = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (Exception ignored) {
            cached = null;
        }
        return cached;
    }
}
