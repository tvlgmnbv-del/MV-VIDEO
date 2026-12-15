package com.mvvideo.app;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import java.util.Random;

/**
 * Fundo só dos perfis: verde-pinho gelatina clarinho, meio escuro,
 * vidro comprido sem fim atravessando a tela e pedras preciosas
 * transparentes, de diversas cores e formatos, lapidadas.
 */
public class ProfileGemBackgroundDrawable extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int[] GEMS = {
            0xFF7DF9FF, 0xFFFF6B9D, 0xFFB388FF, 0xFFFFD54F,
            0xFF69F0AE, 0xFFFF8A65, 0xFF82B1FF, 0xFFF48FB1
    };

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        int w = b.width();
        int h = b.height();
        if (w <= 0 || h <= 0) return;

        // Verde-pinho gelatina: clarinho em cima, meio escuro embaixo.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, w * 0.35f, h,
                new int[]{Color.parseColor("#7CFFB2"),
                        Color.parseColor("#1FA85A"),
                        Color.parseColor("#0B5C33"),
                        Color.parseColor("#063D24")},
                new float[]{0f, 0.38f, 0.72f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawRect(b, paint);
        paint.setShader(null);

        // Vidro comprido sem fim: faixas diagonais transparentes
        // atravessando a tela inteira, de fora a fora.
        for (int i = -2; i < 7; i++) {
            float x = i * w * 0.28f;
            Path glass = new Path();
            glass.moveTo(x, h);
            glass.lineTo(x + w * 0.55f, 0);
            glass.lineTo(x + w * 0.72f, 0);
            glass.lineTo(x + w * 0.17f, h);
            glass.close();
            paint.setColor(Color.WHITE);
            paint.setAlpha(i % 2 == 0 ? 34 : 18);
            canvas.drawPath(glass, paint);
            // Borda brilhante do vidro.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, w * 0.004f));
            paint.setAlpha(90);
            canvas.drawLine(x + w * 0.55f, 0, x, h, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        paint.setAlpha(255);

        // Pedras preciosas transparentes lapidadas, diversas cores
        // e formatos (losango, hexágono, triângulo, gota facetada).
        Random rnd = new Random(20261215L);
        for (int i = 0; i < 46; i++) {
            float cx = rnd.nextFloat() * w;
            float cy = rnd.nextFloat() * h;
            float r = w * (0.018f + rnd.nextFloat() * 0.045f);
            int color = GEMS[i % GEMS.length];
            int sides = 3 + (i % 4) * 1 + (i % 2); // 3 a 7 lados
            if (sides < 3) sides = 3;
            Path gem = new Path();
            for (int s = 0; s < sides; s++) {
                double a = Math.PI * 2 * s / sides - Math.PI / 2;
                float px = cx + (float) Math.cos(a) * r;
                float py = cy + (float) Math.sin(a) * r * 1.25f;
                if (s == 0) gem.moveTo(px, py); else gem.lineTo(px, py);
            }
            gem.close();
            paint.setColor(color);
            paint.setAlpha(72);
            canvas.drawPath(gem, paint);
            // Facetas lapidadas: linhas do centro às pontas.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, r * 0.06f));
            paint.setColor(Color.WHITE);
            paint.setAlpha(120);
            canvas.drawPath(gem, paint);
            for (int s = 0; s < sides; s++) {
                double a = Math.PI * 2 * s / sides - Math.PI / 2;
                canvas.drawLine(cx, cy,
                        cx + (float) Math.cos(a) * r,
                        cy + (float) Math.sin(a) * r * 1.25f, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            // Brilho na pedra.
            paint.setColor(Color.WHITE);
            paint.setAlpha(190);
            canvas.drawCircle(cx - r * 0.3f, cy - r * 0.45f, r * 0.16f, paint);
        }
        paint.setAlpha(255);
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
