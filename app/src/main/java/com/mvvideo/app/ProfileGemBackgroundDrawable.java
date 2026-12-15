package com.mvvideo.app;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import java.util.Random;

/** Fundo só dos perfis: preto de novo, com pequenas manchinhas
 * douradas bem pequenininhas espalhadas (pedido de Marco). */
public class ProfileGemBackgroundDrawable extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int[] GOLD = {0xFFFFD54F, 0xFFFFC107, 0xFFFFECB3, 0xFFD4AF37};

    @Override public void draw(Canvas canvas) {
        Rect b = getBounds(); int w = b.width(), h = b.height();
        if (w <= 0 || h <= 0) return;
        paint.setStyle(Paint.Style.FILL); paint.setShader(null);
        paint.setColor(Color.BLACK); paint.setAlpha(255);
        canvas.drawRect(b, paint);
        Random rnd = new Random(20261215L);
        float unit = Math.max(1f, w / 360f);
        for (int i = 0; i < 260; i++) {
            float cx = rnd.nextFloat() * w, cy = rnd.nextFloat() * h;
            float r = unit * (0.6f + rnd.nextFloat() * 1.4f); // bem pequenininhas
            paint.setColor(GOLD[i % GOLD.length]);
            paint.setAlpha(90 + rnd.nextInt(150));
            canvas.drawCircle(cx, cy, r, paint);
            if (i % 9 == 0) { // brilhinho dourado
                paint.setAlpha(70);
                canvas.drawCircle(cx, cy, r * 2.6f, paint);
            }
        }
        paint.setAlpha(255);
    }
    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
