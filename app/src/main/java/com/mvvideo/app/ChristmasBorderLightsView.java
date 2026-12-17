package com.mvvideo.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import java.util.Calendar;

/**
 * Papai Noel pequenininho num trenó puxado por renas, fazendo
 * voltas ao redor da tela inteira, por dentro (pedido do Marco:
 * no lugar do pisca-pisca, que foi removido). Um só Papai Noel,
 * um só trenó, com um rastro de luzinhas coloridas piscando atrás
 * dele, tipo rabiola de pipa (0.47.15). Desenho vetorial leve,
 * sem imagem externa.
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
    /** Uma volta completa ao redor da tela a cada tantos segundos. */
    private static final float LAP_SECONDS = 18f;
    // 0.47.60 (ANR): ~3 quadros/s e redesenho só das faixas
    // onde o trenó/nome estão. Antes invalidava a tela
    // inteira 20x/s por cima do vídeo, sem parar, em dezembro.
    private static final long TICK_MS = 500;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint goldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path borderPath = new Path();
    private final PathMeasure borderMeasure = new PathMeasure();
    private final float[] pos = new float[2];
    private final float[] tan = new float[2];
    private final float[] trailPos = new float[2];
    private final float[] trailTan = new float[2];
    /** Cores das luzinhas da rabiola atrás do trenó (0.47.15). */
    private static final int[] TRAIL_COLORS = {
            0xFF29B6F6, // azul
            Color.WHITE, // branca
            0xFFAB47BC, // violeta
            0xFFFFCA28, // dourada
            0xFF66BB6A, // verde
            0xFFEC407A, // rosa
            0xFFFF7043, // laranja
            0xFF26C6DA, // ciano
    };
    private static final int TRAIL_LIGHTS = 12;
    private float borderLength = 0f;
    private float distance = 0f;
    private float bobPhase = 0f;
    private float nameOffset = 0f;
    private boolean running = false;
    private long lastTickAt = 0L;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            long now = System.currentTimeMillis();
            float dt = lastTickAt == 0L ? TICK_MS / 1000f
                    : Math.min(0.25f, (now - lastTickAt) / 1000f);
            lastTickAt = now;
            if (borderLength > 0f) {
                distance = (distance + borderLength / LAP_SECONDS * dt)
                        % borderLength;
            }
            bobPhase += dt * 6f;
            // Só a faixa do nome dourado e a borda onde o trenó
            // passa; o meio da tela (o vídeo) não redesenha.
            int w = getWidth(), h = getHeight();
            if (w > 0 && h > 0) {
                int band = (int) dp(56);
                invalidate(0, 0, w, band);
                invalidate(0, h - band, w, h);
                invalidate(0, 0, band, h);
                invalidate(w - band, 0, w, h);
            } else {
                invalidate();
            }
            postDelayed(this, TICK_MS);
        }
    };

    public ChristmasBorderLightsView(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeCap(Paint.Cap.ROUND);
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

    /** Coloca (ou traz para frente) o Papai Noel nesta tela. */
    public static void install(Activity activity) {
        try {
            if (activity == null || !isChristmasSeason()) return;
            ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
            View existing = decor.findViewWithTag(TAG);
            if (existing != null) {
                existing.bringToFront();
                return;
            }
            ChristmasBorderLightsView santa =
                    new ChristmasBorderLightsView(activity);
            santa.setTag(TAG);
            decor.addView(santa, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            santa.bringToFront();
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
            lastTickAt = 0L;
            postDelayed(tick, TICK_MS);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        // Caminho arredondado por dentro da borda da tela: o trenó
        // segue esse caminho e vira suave nas esquinas.
        float inset = dp(24);
        borderPath.reset();
        if (w > inset * 2 && h > inset * 2) {
            borderPath.addRoundRect(
                    new RectF(inset, inset, w - inset, h - inset),
                    dp(36), dp(36), Path.Direction.CW);
        }
        borderMeasure.setPath(borderPath, true);
        borderLength = borderMeasure.getLength();
        if (borderLength > 0f) distance %= borderLength;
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

        // 0.47.64 (ANR): nome dourado so no letreiro do topo;
        // aqui ele era desenhado de novo por cima do video.
        if (borderLength <= 0f) return;
        if (!borderMeasure.getPosTan(distance, pos, tan)) return;
        float angle = (float) Math.toDegrees(Math.atan2(tan[1], tan[0]));

        drawLightTrail(canvas);

        canvas.save();
        canvas.translate(pos[0], pos[1] + (float) Math.sin(bobPhase) * dp(1.5f));
        canvas.rotate(angle);
        drawSleighWithSanta(canvas);
        canvas.restore();
    }

    /**
     * Um só Papai Noel, um só trenó, puxado por duas renas.
     * Coordenadas locais: frente do trenó para +x, tamanho total
     * pequenininho (cerca de 96dp de comprimento).
     */
    private void drawSleighWithSanta(Canvas canvas) {
        float u = dp(1); // unidade

        // Rédeas: do trenó até as renas.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.1f * u);
        paint.setColor(0xFF8D6E63);
        canvas.drawLine(-14 * u, -8 * u, 26 * u, -7 * u, paint);
        canvas.drawLine(-14 * u, -6 * u, 44 * u, -6 * u, paint);

        // Duas renas em fila, a da frente com nariz vermelho.
        drawReindeer(canvas, 34 * u, -2 * u, u, bobPhase, false);
        drawReindeer(canvas, 52 * u, -3 * u, u, bobPhase + 1.6f, true);

        // Saco de presentes atrás do Papai Noel.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF2E7D32);
        canvas.drawCircle(-30 * u, -10 * u, 7 * u, paint);
        paint.setColor(0xFF43A047);
        canvas.drawCircle(-32 * u, -13 * u, 4.5f * u, paint);

        // Papai Noel sentado no trenó.
        // Corpo (roupa vermelha).
        paint.setColor(0xFFD32F2F);
        canvas.drawRoundRect(new RectF(-26 * u, -16 * u, -14 * u, -2 * u),
                5 * u, 5 * u, paint);
        // Cinto preto com fivela dourada.
        paint.setColor(0xFF212121);
        canvas.drawRect(-26 * u, -8 * u, -14 * u, -5.5f * u, paint);
        paint.setColor(0xFFFFD700);
        canvas.drawRect(-21.5f * u, -8 * u, -18.5f * u, -5.5f * u, paint);
        // Braço segurando as rédeas.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3.4f * u);
        paint.setColor(0xFFD32F2F);
        canvas.drawLine(-16 * u, -13 * u, -9 * u, -8 * u, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFCCBC);
        canvas.drawCircle(-8.5f * u, -7.8f * u, 2 * u, paint);
        // Barba branca.
        paint.setColor(Color.WHITE);
        canvas.drawCircle(-18 * u, -17 * u, 5.5f * u, paint);
        canvas.drawCircle(-15.5f * u, -14.5f * u, 3.5f * u, paint);
        // Rosto.
        paint.setColor(0xFFFFCCBC);
        canvas.drawCircle(-18.5f * u, -20 * u, 4.2f * u, paint);
        // Olho e nariz.
        paint.setColor(0xFF212121);
        canvas.drawCircle(-16.8f * u, -20.5f * u, 0.7f * u, paint);
        paint.setColor(0xFFEF9A9A);
        canvas.drawCircle(-14.8f * u, -19.3f * u, 1.1f * u, paint);
        // Gorro vermelho com faixa e pompom brancos.
        Path hat = new Path();
        hat.moveTo(-23 * u, -22.5f * u);
        hat.lineTo(-14 * u, -22.5f * u);
        hat.lineTo(-24 * u, -29 * u);
        hat.close();
        paint.setColor(0xFFD32F2F);
        canvas.drawPath(hat, paint);
        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(new RectF(-23.5f * u, -24 * u, -13.5f * u, -21.5f * u),
                1.2f * u, 1.2f * u, paint);
        canvas.drawCircle(-24.5f * u, -29.5f * u, 2.2f * u, paint);

        // Trenó vermelho com detalhe dourado.
        Path sleigh = new Path();
        sleigh.moveTo(-36 * u, -8 * u);
        sleigh.lineTo(-6 * u, -8 * u);
        sleigh.quadTo(-2 * u, -8 * u, -3 * u, -2 * u);
        sleigh.quadTo(-4 * u, 3 * u, -12 * u, 3.5f * u);
        sleigh.lineTo(-30 * u, 3.5f * u);
        sleigh.quadTo(-37 * u, 3 * u, -36 * u, -8 * u);
        sleigh.close();
        paint.setColor(0xFFC62828);
        canvas.drawPath(sleigh, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.6f * u);
        paint.setColor(0xFFFFD700);
        canvas.drawLine(-35 * u, -6.5f * u, -7 * u, -6.5f * u, paint);
        // Patins do trenó, dourados, com a ponta virada para cima.
        paint.setStrokeWidth(1.8f * u);
        Path runner = new Path();
        runner.moveTo(-38 * u, 8 * u);
        runner.lineTo(-2 * u, 8 * u);
        runner.quadTo(4 * u, 8 * u, 5 * u, 2 * u);
        canvas.drawPath(runner, paint);
        canvas.drawLine(-32 * u, 3.5f * u, -32 * u, 8 * u, paint);
        canvas.drawLine(-12 * u, 3.5f * u, -12 * u, 8 * u, paint);
        paint.setStyle(Paint.Style.FILL);

    }


    /**
     * Rastro de luzinhas atrás do trenó, tipo rabiola de pipa
     * (pedido do Marco na 0.47.15): pelo menos seis luzinhas
     * piscando de cores diferentes (azul, branca, violeta e
     * outras bonitas), acompanhando o trenó por uns 3 cm, de
     * fora a fora atrás dele. As luzinhas seguem o mesmo caminho
     * ao redor da tela (amostrado atrás da posição do trenó, por
     * isso viram junto nas esquinas), ligadas por um fiozinho e
     * balançando de leve como rabiola.
     */
    private void drawLightTrail(Canvas canvas) {
        // ~3 cm físicos atrás do trenó.
        float trailLength = 30f * getResources().getDisplayMetrics().ydpi / 25.4f;
        float start = dp(40); // logo atrás do trenó/saco de presentes
        float[] xs = new float[TRAIL_LIGHTS];
        float[] ys = new float[TRAIL_LIGHTS];
        for (int i = 0; i < TRAIL_LIGHTS; i++) {
            float back = start + trailLength * i / (TRAIL_LIGHTS - 1f);
            float d = ((distance - back) % borderLength + borderLength)
                    % borderLength;
            if (!borderMeasure.getPosTan(d, trailPos, trailTan)) return;
            float len = (float) Math.hypot(trailTan[0], trailTan[1]);
            float nx = len > 0 ? -trailTan[1] / len : 0f;
            float ny = len > 0 ? trailTan[0] / len : 0f;
            // Balanço de rabiola: cresce para a ponta do rastro.
            float sway = (float) Math.sin(bobPhase * 1.6f - i * 0.85f)
                    * dp(2 + i * 0.9f);
            xs[i] = trailPos[0] + nx * sway;
            ys[i] = trailPos[1]
                    + (float) Math.sin(bobPhase) * dp(1.5f) + ny * sway;
        }
        // Fiozinho ligando as luzinhas, de fora a fora.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.1f));
        paint.setColor(0xAAFFFFFF);
        Path wire = new Path();
        wire.moveTo(xs[0], ys[0]);
        for (int i = 1; i < TRAIL_LIGHTS; i++) wire.lineTo(xs[i], ys[i]);
        canvas.drawPath(wire, paint);
        // Luzinhas piscando, cada uma na sua cor e no seu ritmo.
        paint.setStyle(Paint.Style.FILL);
        for (int i = TRAIL_LIGHTS - 1; i >= 0; i--) {
            float blink = 0.55f + 0.45f
                    * (float) Math.sin(bobPhase * 3.2f + i * 1.7f);
            int color = TRAIL_COLORS[i % TRAIL_COLORS.length];
            float radius = dp(3.4f - i * 0.12f) * (0.8f + 0.35f * blink);
            // Brilho ao redor da luzinha.
            paint.setColor(color);
            paint.setAlpha((int) (70 * blink));
            canvas.drawCircle(xs[i], ys[i], radius * 2.1f, paint);
            // Miolo aceso.
            paint.setAlpha((int) (140 + 115 * blink));
            canvas.drawCircle(xs[i], ys[i], radius, paint);
            paint.setColor(Color.WHITE);
            paint.setAlpha((int) (120 * blink));
            canvas.drawCircle(xs[i] - radius * 0.3f,
                    ys[i] - radius * 0.3f, radius * 0.4f, paint);
        }
        paint.setAlpha(255);
    }

    /** Rena pequenininha galopando, de perfil, olhando para +x. */
    private void drawReindeer(Canvas canvas, float cx, float cy, float u,
                              float phase, boolean redNose) {
        float legSwing = (float) Math.sin(phase * 2.2f) * 4 * u;

        // Pernas galopando.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f * u);
        paint.setColor(0xFF6D4C41);
        canvas.drawLine(cx - 5 * u, cy + 3 * u,
                cx - 7 * u - legSwing, cy + 9 * u, paint);
        canvas.drawLine(cx - 3 * u, cy + 3 * u,
                cx - 2 * u + legSwing, cy + 9 * u, paint);
        canvas.drawLine(cx + 5 * u, cy + 3 * u,
                cx + 7 * u + legSwing, cy + 9 * u, paint);
        canvas.drawLine(cx + 7 * u, cy + 3 * u,
                cx + 10 * u - legSwing, cy + 9 * u, paint);

        // Corpo e pescoço.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF8D6E63);
        canvas.drawOval(new RectF(cx - 8 * u, cy - 4 * u,
                cx + 8 * u, cy + 4.5f * u), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4.5f * u);
        canvas.drawLine(cx + 6 * u, cy - 2 * u, cx + 10 * u, cy - 8 * u, paint);
        paint.setStyle(Paint.Style.FILL);

        // Coleira vermelha com sininho dourado.
        paint.setColor(0xFFD32F2F);
        canvas.drawCircle(cx + 8.5f * u, cy - 5 * u, 2.6f * u, paint);
        paint.setColor(0xFFFFD700);
        canvas.drawCircle(cx + 8.5f * u, cy - 2.2f * u, 1.2f * u, paint);

        // Cabeça e focinho.
        paint.setColor(0xFF8D6E63);
        canvas.drawCircle(cx + 11 * u, cy - 9 * u, 3.6f * u, paint);
        paint.setColor(0xFFBCAAA4);
        canvas.drawOval(new RectF(cx + 12 * u, cy - 11 * u,
                cx + 17 * u, cy - 7 * u), paint);
        // Nariz (vermelho na rena da frente).
        paint.setColor(redNose ? 0xFFFF1744 : 0xFF4E342E);
        canvas.drawCircle(cx + 16.5f * u, cy - 9 * u, 1.5f * u, paint);
        // Olho.
        paint.setColor(0xFF212121);
        canvas.drawCircle(cx + 11.5f * u, cy - 10 * u, 0.8f * u, paint);

        // Chifres.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.3f * u);
        paint.setColor(0xFF5D4037);
        canvas.drawLine(cx + 10 * u, cy - 12 * u, cx + 7 * u, cy - 18 * u, paint);
        canvas.drawLine(cx + 8.5f * u, cy - 15 * u, cx + 5 * u, cy - 16 * u, paint);
        canvas.drawLine(cx + 12 * u, cy - 12 * u, cx + 11 * u, cy - 18.5f * u, paint);
        canvas.drawLine(cx + 11.5f * u, cy - 15.5f * u, cx + 14 * u, cy - 17 * u, paint);
        paint.setStyle(Paint.Style.FILL);

        // Rabinho.
        paint.setColor(Color.WHITE);
        canvas.drawCircle(cx - 8.5f * u, cy - 2 * u, 1.8f * u, paint);
    }

    /** Nome dourado passando no topo, perto da câmera, sem parar. */
    private float goldNameWidth = 0f;

    private void drawGoldName(Canvas canvas, int width) {
        // 0.47.60 (ANR): largura medida uma vez e sem camada de
        // sombra (shadowLayer redesenhava o texto borrado a cada
        // quadro por cima do video). O dourado continua o mesmo.
        if (goldNameWidth <= 0f) {
            goldPaint.setTextSize(dp(15));
            goldNameWidth = goldPaint.measureText(GOLD_NAME);
        }
        float textWidth = goldNameWidth;
        if (textWidth <= 0) return;
        float y = dp(26);
        float start = -(nameOffset % textWidth);
        for (float x = start; x < width; x += textWidth) {
            canvas.drawText(GOLD_NAME, x, y, goldPaint);
        }
    }
}
