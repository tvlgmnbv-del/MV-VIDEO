package com.mvvideo.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import java.util.Random;

/**
 * Aurora de corações por 5 segundos numa única View.
 *
 * Versão leve (0.40.0): a anterior desenhava 1.800 caminhos vetoriais por
 * quadro sobre o vídeo em tela cheia e fechava o aplicativo em celular
 * fraco ao clicar de novo no coração. Agora são 240 partículas usando
 * imagens de coração pré-desenhadas (uma por cor, reaproveitadas), sem
 * alocar objetos durante a animação e com no máximo ~30 quadros/segundo.
 * Visualmente continua sendo uma chuva de corações coloridos em aurora.
 * Toque atravessa a camada.
 *
 * 0.47.20: coraçõezinhos pequenos, de várias cores, subindo do
 * botão de curtir até o nível onde o usuário clicou no coração.
 * 0.47.16: os corações sobem em quantidade até chegar no nível do
 * coração que foi apertado (botão de curtir na lateral): nascem
 * embaixo, sobem balançando — a maioria perto da lateral do botão,
 * o resto espalhado pela tela — e somem ao alcançar a altura dele.
 */
final class HeartsOverlayView extends View {
    private static final int PARTICLES = 240;
    private static final long DURATION_MS = 5000L;
    private static final long FRAME_MS = 33L;
    // Azul brilhante vibrante mandando na aurora, com várias cores
    // sensacionais de infância, paixão e saudade ao redor.
    private static final int[] COLORS = {
            Color.rgb(0, 191, 255), Color.rgb(30, 144, 255),
            Color.rgb(0, 229, 255), Color.rgb(65, 105, 225),
            Color.rgb(0, 255, 255), Color.rgb(135, 206, 250),
            Color.rgb(255, 46, 77), Color.rgb(255, 105, 180),
            Color.rgb(255, 213, 79), Color.rgb(255, 140, 0),
            Color.rgb(124, 77, 255), Color.rgb(186, 85, 211),
            Color.rgb(105, 240, 174), Color.rgb(0, 250, 154),
            Color.rgb(255, 255, 255), Color.rgb(255, 182, 213)
    };

    // Sprites compartilhados entre explosões: 10 bitmaps pequenos no total.
    private static Bitmap[] sprites;

    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint auroraPaint = new Paint();
    private final RectF dest = new RectF();
    private final float[] x = new float[PARTICLES];
    private final float[] size = new float[PARTICLES];
    private final float[] speed = new float[PARTICLES];
    private final float[] drift = new float[PARTICLES];
    private final float[] phase = new float[PARTICLES];
    private final float[] delay = new float[PARTICLES];
    private final int[] colorIndex = new int[PARTICLES];
    private float progress;
    // Nível do coração apertado (frações da tela); padrão: lateral
    // direita, um pouco abaixo do meio, onde fica o botão de curtir.
    private float targetX = 0.92f;
    private float targetY = 0.62f;
    private final float[] endJitter = new float[PARTICLES];
    private long lastFrameMs;
    private ValueAnimator animator;
    private Runnable onEnd;
    private boolean ended;

    HeartsOverlayView(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        ensureSprites();
        Random random = new Random();
        for (int i = 0; i < PARTICLES; i++) {
            // Maioria perto da lateral do botão de coração; o resto
            // espalhado pela tela inteira.
            x[i] = random.nextFloat() < 0.7f
                    ? 0.68f + random.nextFloat() * 0.32f
                    : random.nextFloat();
            endJitter[i] = (random.nextFloat() - 0.5f) * 0.08f;
            size[i] = 10f + random.nextFloat() * 20f;
            speed[i] = 0.55f + random.nextFloat() * 0.85f;
            drift[i] = (random.nextFloat() - 0.5f) * 0.16f;
            phase[i] = random.nextFloat() * 6.283f;
            delay[i] = random.nextFloat() * 0.62f;
            // Quase metade azul brilhante; o resto espalha as cores.
            colorIndex[i] = random.nextFloat() < 0.45f
                    ? random.nextInt(6) : random.nextInt(COLORS.length);
        }
    }

    private static synchronized void ensureSprites() {
        if (sprites != null) return;
        int px = 96;
        Bitmap[] created = new Bitmap[COLORS.length];
        Path heart = new Path();
        heart.moveTo(0.5f, 0.88f);
        heart.cubicTo(0.02f, 0.55f, 0.06f, 0.08f, 0.30f, 0.08f);
        heart.cubicTo(0.44f, 0.08f, 0.5f, 0.20f, 0.5f, 0.30f);
        heart.cubicTo(0.5f, 0.20f, 0.56f, 0.08f, 0.70f, 0.08f);
        heart.cubicTo(0.94f, 0.08f, 0.98f, 0.55f, 0.5f, 0.88f);
        heart.close();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < COLORS.length; i++) {
            Bitmap bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            canvas.scale(px, px);
            p.setColor(COLORS[i]);
            canvas.drawPath(heart, p);
            // Brilhinho branco no canto: coração reluzindo, sem custo
            // por quadro (já vai pronto na imagem reaproveitada).
            p.setColor(Color.argb(170, 255, 255, 255));
            canvas.drawOval(0.24f, 0.16f, 0.42f, 0.34f, p);
            created[i] = bitmap;
        }
        sprites = created;
    }

    /** Nível do coração apertado, em frações da largura/altura. */
    void setTargetLevel(float centerXFraction, float centerYFraction) {
        targetX = Math.max(0.05f, Math.min(0.98f, centerXFraction));
        targetY = Math.max(0.08f, Math.min(0.95f, centerYFraction));
    }

    void start(Runnable onEndCallback) {
        onEnd = onEndCallback;
        ended = false;
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(DURATION_MS);
        animator.addUpdateListener(animation -> {
            progress = (Float) animation.getAnimatedValue();
            long now = android.os.SystemClock.uptimeMillis();
            if (now - lastFrameMs >= FRAME_MS || progress >= 1f) {
                lastFrameMs = now;
                invalidate();
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                finish();
            }
            @Override public void onAnimationCancel(Animator animation) {
                finish();
            }
        });
        animator.start();
    }

    /** Para a animação sem disparar o fim de novo (troca de explosão). */
    void stop() {
        ended = true;
        onEnd = null;
        if (animator != null) {
            animator.removeAllListeners();
            animator.removeAllUpdateListeners();
            animator.cancel();
            animator = null;
        }
    }

    private void finish() {
        if (ended) return;
        ended = true;
        Runnable callback = onEnd;
        onEnd = null;
        if (callback != null) callback.run();
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0 || sprites == null) return;
        drawAurora(canvas, width, height);
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < PARTICLES; i++) {
            float local = (progress - delay[i]) / (1f - delay[i]);
            if (local <= 0f || local >= 1f) continue;
            // Sobe de baixo até o nível do coração apertado: no fim
            // do caminho cada coração está na altura do botão
            // (com uma variaçãozinha), e some ali.
            float eased = 1f - (1f - local) * (1f - local);
            float startY = 1.04f;
            float endY = targetY + endJitter[i];
            float px = (x[i] + drift[i] * local
                    + 0.025f * (float) Math.sin(phase[i] + local * 9f)) * width;
            float py = height * (startY + (endY - startY) * eased);
            if (py < -80f || py > height + 80f) continue;
            float fade = local < 0.12f ? local / 0.12f
                    : local > 0.78f ? (1f - local) / 0.22f : 1f;
            paint.setAlpha(Math.max(0, Math.min(255, Math.round(235f * fade))));
            float half = size[i] * density * (0.75f + 0.35f * fade) * 0.5f;
            dest.set(px - half, py - half, px + half, py + half);
            canvas.drawBitmap(sprites[colorIndex[i]], null, dest, paint);
        }
    }

    private void drawAurora(Canvas canvas, int width, int height) {
        float wave = (float) Math.sin(progress * Math.PI);
        if (wave <= 0f) return;
        // Faixas translúcidas simples, sem gradiente novo a cada quadro.
        int alpha = Math.round(34f * wave);
        float top = height * Math.max(0.05f, targetY - 0.34f + 0.1f * progress);
        float bandHeight = height * 0.16f;
        for (int i = 0; i < 4; i++) {
            int base = COLORS[(i * 3) % COLORS.length];
            auroraPaint.setColor(Color.argb(alpha,
                    Color.red(base), Color.green(base), Color.blue(base)));
            float y = top + i * bandHeight;
            canvas.drawRect(0f, y, width, y + bandHeight, auroraPaint);
        }
    }
}
