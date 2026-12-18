package com.mvvideo.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Disco verde brilhante do Player: gira com "Vanessa Vieira" escrito
 * ao redor e "Marco Lopes / Desenvolvedor" parado no centro.
 */
public class PlayerDiscView extends View {
    private final Paint discPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerSmallPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    // 0.47.78 (ANR): paints/path reaproveitados; onDraw roda
    // 25x/s e não pode alocar objetos a cada quadro.
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint groovePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path circlePath = new Path();
    private float angle = 0f;
    private boolean spinning = false;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!spinning) return;
            angle = (angle + 1.2f) % 360f;
            invalidate();
            postDelayed(this, 40);
        }
    };

    public PlayerDiscView(Context context) {
        super(context);
        discPaint.setColor(Color.parseColor("#0E7A3D"));
        shinePaint.setColor(Color.parseColor("#35E07A"));
        ringTextPaint.setColor(Color.parseColor("#4DFF7A"));
        ringTextPaint.setFakeBoldText(true);
        ringTextPaint.setTextAlign(Paint.Align.CENTER);
        centerPaint.setColor(Color.parseColor("#35E07A"));
        centerPaint.setFakeBoldText(true);
        centerPaint.setTextAlign(Paint.Align.CENTER);
        centerSmallPaint.setColor(Color.parseColor("#35E07A"));
        centerSmallPaint.setTextAlign(Paint.Align.CENTER);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setColor(Color.parseColor("#00E676"));
        glowPaint.setStrokeWidth(5f);
        glowPaint.setShadowLayer(28f, 0, 0, Color.parseColor("#00E676"));
        groovePaint.setStyle(Paint.Style.STROKE);
        groovePaint.setColor(Color.parseColor("#0A5C2E"));
        groovePaint.setStrokeWidth(3f);
        hubPaint.setColor(Color.parseColor("#08331F"));
    }

    public void setSpinning(boolean value) {
        if (spinning == value) return;
        spinning = value;
        removeCallbacks(tick);
        if (spinning) post(tick);
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        spinning = false;
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float radius = size / 2f - 6f;
        // Halo verde brilhante ao redor do disco.
        canvas.drawCircle(cx, cy, radius, discPaint);
        canvas.drawCircle(cx, cy, radius - 3f, glowPaint);
        canvas.drawCircle(cx, cy, radius * 0.58f, glowPaint);
        // Brilho do disco verde.
        shinePaint.setAlpha(90);
        canvas.drawCircle(cx - radius * 0.35f, cy - radius * 0.4f,
                radius * 0.55f, shinePaint);
        shinePaint.setAlpha(255);
        for (float r = radius * 0.62f; r < radius * 0.95f; r += radius * 0.09f) {
            canvas.drawCircle(cx, cy, r, groovePaint);
        }
        // Nome ao redor, girando junto com o disco.
        ringTextPaint.setTextSize(size * 0.062f);
        float textRadius = radius * 0.82f;
        circlePath.reset();
        circlePath.addCircle(cx, cy, textRadius, Path.Direction.CW);
        canvas.save();
        canvas.rotate(angle, cx, cy);
        canvas.drawTextOnPath("Vanessa Vieira  ★  Vanessa Vieira  ★  Vanessa Vieira  ★  Vanessa Vieira  ★  ",
                circlePath, 0, 0, ringTextPaint);
        canvas.restore();
        // Centro parado.
        canvas.drawCircle(cx, cy, radius * 0.52f, hubPaint);
        centerPaint.setTextSize(size * 0.105f);
        centerSmallPaint.setTextSize(size * 0.07f);
        centerPaint.setTextSize(size * 0.11f);
        canvas.drawText("🎵", cx, cy - size * 0.13f, centerPaint);
        centerPaint.setTextSize(size * 0.105f);
        canvas.drawText("Marco Lopes", cx, cy + size * 0.015f, centerPaint);
        canvas.drawText("Desenvolvedor", cx, cy + size * 0.095f, centerSmallPaint);
        canvas.drawCircle(cx, cy + size * 0.16f, size * 0.018f, shinePaint);
    }
}

/** Equalizador de barrinhas verdes do Player. */
class EqualizerBarsView extends View {
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean playing = false;
    private long seed = 0;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!playing) return;
            seed++;
            invalidate();
            postDelayed(this, 180);
        }
    };

    EqualizerBarsView(Context context) {
        super(context);
        barPaint.setColor(Color.parseColor("#22C55E"));
    }

    void setPlaying(boolean value) {
        if (playing == value) return;
        playing = value;
        removeCallbacks(tick);
        if (playing) post(tick);
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        playing = false;
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
        frame.setStyle(Paint.Style.STROKE);
        frame.setColor(Color.parseColor("#00E676"));
        frame.setStrokeWidth(4f);
        frame.setShadowLayer(18f, 0, 0, Color.parseColor("#00E676"));
        canvas.drawRoundRect(4, 4, getWidth() - 4, getHeight() - 4, 24, 24, frame);
        int bars = 28;
        float w = getWidth() / (float) bars;
        for (int i = 0; i < bars; i++) {
            double wave = playing
                    ? 0.35 + 0.6 * Math.abs(Math.sin(seed * 0.7 + i * 1.3))
                    : 0.18;
            float h = (float) (getHeight() * wave);
            canvas.drawRoundRect(i * w + 2, getHeight() - h,
                    (i + 1) * w - 2, getHeight(), 6, 6, barPaint);
        }
    }
}
