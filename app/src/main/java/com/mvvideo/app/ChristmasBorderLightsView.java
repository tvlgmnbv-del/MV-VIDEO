package com.mvvideo.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import java.util.Calendar;

/**
 * Pisca-pisca de Natal ao redor da tela inteira, por dentro, com
 * mais brilho, mais luzinhas nas luminárias e lã colorida ao redor
 * do pisca-pisca, igual ao enfeite da vida real.
 * No topo, perto da câmera, o nome dourado passa sem parar:
 * "Marco Lopes, desenvolvedor da Via Láxia".
 * Fica por cima de tudo (feed, perfis e demais telas), mas nunca
 * intercepta toque, sem atrapalhar nenhuma funcionalidade.
 * Ativo no período natalino (dezembro até 6 de janeiro).
 */
public class ChristmasBorderLightsView extends View {
    private static final String TAG = "via_laxia_christmas_border_lights";
    private static final String GOLD_NAME =
            "Marco Lopes, desenvolvedor da Via Láxia  ✦  ";
    // Azul, vermelha, violeta, rosa, amarela e roxa.
    private static final int[] COLORS = {
            0xFF2E9BFF, // azul
            0xFFFF3B30, // vermelha
            0xFF8B5CFF, // violeta
            0xFFFF5CA8, // rosa
            0xFFFFD60A, // amarela
            0xFFB03AFF  // roxa
    };
    // Lã colorida: tons macios, como fio de lã de verdade.
    private static final int[] WOOL = {
            0xFF7FC4FF, 0xFFFF8A80, 0xFFB39DDB,
            0xFFFFABCC, 0xFFFFE082, 0xFFCE93D8
    };

    private final Paint wirePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bulbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint woolPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint goldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int phase = 0;
    private int tickCount = 0;
    private float nameOffset = 0f;
    private boolean running = false;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            tickCount++;
            if (tickCount % 7 == 0) {
                phase = (phase + 1) % COLORS.length;
            }
            nameOffset += dp(1.6f);
            invalidate();
            postDelayed(this, 60);
        }
    };

    public ChristmasBorderLightsView(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        wirePaint.setStyle(Paint.Style.STROKE);
        wirePaint.setColor(0xCC2E7D32);
        bulbPaint.setStyle(Paint.Style.FILL);
        woolPaint.setStyle(Paint.Style.FILL);
        goldPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        goldPaint.setColor(0xFFFFD700);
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
            postDelayed(tick, 60);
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

        float inset = dp(6);
        float spacing = dp(22); // menor e mais afastado, tamanho original
        float radius = dp(2.2f);
        float glowRadius = dp(8); // brilha muito, mas menor

        // Lã colorida ao redor do pisca-pisca, como na vida real:
        // bolinhas macias e sobrepostas abraçando o fio.
        drawWool(canvas, width, height, inset);

        // Fio ao redor, por dentro da tela.
        wirePaint.setStrokeWidth(Math.max(1f, dp(1.2f)));
        canvas.drawRect(inset, inset, width - inset, height - inset, wirePaint);

        int index = 0;
        // Topo e parte de baixo: mais luzinhas nas luminárias.
        for (float x = inset; x <= width - inset + 1; x += spacing) {
            drawBulb(canvas, x, inset, index++, radius, glowRadius);
            drawBulb(canvas, x, height - inset, index++, radius, glowRadius);
        }
        // Laterais.
        for (float y = inset + spacing; y < height - inset; y += spacing) {
            drawBulb(canvas, inset, y, index++, radius, glowRadius);
            drawBulb(canvas, width - inset, y, index++, radius, glowRadius);
        }

        drawGoldName(canvas, width);
    }

    private void drawWool(Canvas canvas, int width, int height, float inset) {
        float step = dp(14);
        float r = dp(3.5f);
        int i = 0;
        for (float x = inset; x <= width - inset + 1; x += step, i++) {
            float wave = (float) Math.sin((x / dp(18)) + phase) * dp(2);
            drawWoolPuff(canvas, x, inset + wave, i, r);
            drawWoolPuff(canvas, x, height - inset - wave, i + 3, r);
        }
        for (float y = inset + step; y < height - inset; y += step, i++) {
            float wave = (float) Math.sin((y / dp(18)) + phase) * dp(2);
            drawWoolPuff(canvas, inset + wave, y, i, r);
            drawWoolPuff(canvas, width - inset - wave, y, i + 3, r);
        }
    }

    private void drawWoolPuff(Canvas canvas, float x, float y, int index, float r) {
        int color = WOOL[(index + phase) % WOOL.length];
        woolPaint.setColor(color);
        woolPaint.setAlpha(70);
        canvas.drawCircle(x, y, r, woolPaint);
        woolPaint.setAlpha(55);
        canvas.drawCircle(x - r * 0.45f, y - r * 0.3f, r * 0.65f, woolPaint);
        canvas.drawCircle(x + r * 0.45f, y + r * 0.3f, r * 0.65f, woolPaint);
        woolPaint.setAlpha(255);
    }

    private void drawBulb(Canvas canvas, float x, float y, int index,
                          float radius, float glowRadius) {
        int color = COLORS[(index + phase) % COLORS.length];
        boolean dim = ((index + phase) % 3) == 0;
        // Brilho forte em camadas ao redor da miniatura.
        bulbPaint.setColor(color);
        bulbPaint.setAlpha(dim ? 45 : 110);
        canvas.drawCircle(x, y, glowRadius, bulbPaint);
        bulbPaint.setAlpha(dim ? 80 : 170);
        canvas.drawCircle(x, y, glowRadius * 0.6f, bulbPaint);
        // Lampadazinha bem acesa.
        bulbPaint.setAlpha(dim ? 190 : 255);
        canvas.drawCircle(x, y, radius, bulbPaint);
        // Pontinho de luz branca.
        bulbPaint.setColor(Color.WHITE);
        bulbPaint.setAlpha(dim ? 140 : 255);
        canvas.drawCircle(x - radius * 0.35f, y - radius * 0.35f,
                radius * 0.4f, bulbPaint);
        bulbPaint.setAlpha(255);
    }

    /** Nome dourado passando no topo, perto da câmera, sem parar. */
    private void drawGoldName(Canvas canvas, int width) {
        goldPaint.setTextSize(dp(15));
        float textWidth = goldPaint.measureText(GOLD_NAME);
        if (textWidth <= 0) return;
        float y = dp(26);
        float start = -(nameOffset % textWidth);
        // Brilho dourado atrás das letras.
        goldPaint.setShadowLayer(dp(6), 0, 0, 0xFFFFAA00);
        for (float x = start; x < width; x += textWidth) {
            canvas.drawText(GOLD_NAME, x, y, goldPaint);
        }
        goldPaint.clearShadowLayer();
    }
}
