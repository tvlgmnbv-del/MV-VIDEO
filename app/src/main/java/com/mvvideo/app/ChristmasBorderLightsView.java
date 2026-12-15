package com.mvvideo.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import java.util.Calendar;

/**
 * Pisca-pisca fininho de Natal ao redor da tela inteira, por dentro.
 * Fica por cima de tudo (feed, perfis e demais telas), mas nunca
 * intercepta toque: não é clicável nem focável e devolve todo toque
 * para a tela de baixo, sem atrapalhar nenhuma funcionalidade.
 * Ativo no período natalino (dezembro até 6 de janeiro).
 */
public class ChristmasBorderLightsView extends View {
    private static final String TAG = "via_laxia_christmas_border_lights";
    // Azul, vermelha, violeta, rosa, amarela e roxa.
    private static final int[] COLORS = {
            0xFF2E9BFF, // azul
            0xFFFF3B30, // vermelha
            0xFF8B5CFF, // violeta
            0xFFFF5CA8, // rosa
            0xFFFFD60A, // amarela
            0xFFB03AFF  // roxa
    };

    private final Paint wirePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bulbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int phase = 0;
    private boolean running = false;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            phase = (phase + 1) % COLORS.length;
            invalidate();
            postDelayed(this, 420);
        }
    };

    public ChristmasBorderLightsView(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        wirePaint.setStyle(Paint.Style.STROKE);
        wirePaint.setColor(0x992E7D32);
        bulbPaint.setStyle(Paint.Style.FILL);
    }

    public static boolean isChristmasSeason() {
        Calendar now = Calendar.getInstance();
        int month = now.get(Calendar.MONTH);
        int day = now.get(Calendar.DAY_OF_MONTH);
        return month == Calendar.DECEMBER
                || (month == Calendar.JANUARY && day <= 6);
    }

    /** Coloca (ou traz para frente) o pisca-pisca nesta tela. */
    public static void install(Activity activity) {
        try {
            if (activity == null || !isChristmasSeason()) return;
            ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
            View existing = decor.findViewWithTag(TAG);
            if (existing != null) {
                existing.bringToFront();
                return;
            }
            ChristmasBorderLightsView lights =
                    new ChristmasBorderLightsView(activity);
            lights.setTag(TAG);
            decor.addView(lights, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            lights.bringToFront();
        } catch (Exception ignored) {
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        // Nunca consome o toque: tudo passa para a tela de baixo.
        return false;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!running) {
            running = true;
            postDelayed(tick, 420);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        float inset = dp(5);
        float spacing = dp(20);
        float radius = dp(2.6f);
        float glowRadius = dp(6);

        // Fio fininho ao redor, por dentro da tela.
        wirePaint.setStrokeWidth(Math.max(1f, dp(1)));
        canvas.drawRect(inset, inset, width - inset, height - inset, wirePaint);

        int index = 0;
        // Topo e parte de baixo.
        for (float x = inset; x <= width - inset + 1; x += spacing) {
            drawBulb(canvas, x, inset, index++, radius, glowRadius);
            drawBulb(canvas, x, height - inset, index++, radius, glowRadius);
        }
        // Laterais.
        for (float y = inset + spacing; y < height - inset; y += spacing) {
            drawBulb(canvas, inset, y, index++, radius, glowRadius);
            drawBulb(canvas, width - inset, y, index++, radius, glowRadius);
        }
    }

    private void drawBulb(Canvas canvas, float x, float y, int index,
                          float radius, float glowRadius) {
        int color = COLORS[(index + phase) % COLORS.length];
        boolean dim = ((index + phase) % 3) == 0;
        // Brilho ao redor da miniatura.
        bulbPaint.setColor(color);
        bulbPaint.setAlpha(dim ? 35 : 80);
        canvas.drawCircle(x, y, glowRadius, bulbPaint);
        // Lampadazinha.
        bulbPaint.setAlpha(dim ? 150 : 255);
        canvas.drawCircle(x, y, radius, bulbPaint);
        // Pontinho de luz branca.
        bulbPaint.setColor(Color.WHITE);
        bulbPaint.setAlpha(dim ? 90 : 220);
        canvas.drawCircle(x - radius * 0.35f, y - radius * 0.35f,
                radius * 0.35f, bulbPaint);
        bulbPaint.setAlpha(255);
    }
}
