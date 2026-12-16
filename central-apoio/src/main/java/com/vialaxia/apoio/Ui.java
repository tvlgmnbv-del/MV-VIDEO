package com.vialaxia.apoio;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Visual lilás/preto/dourado do Apoio. */
public final class Ui {
    public static final int LILAS = Color.rgb(168, 120, 255);
    public static final int DOURADO = Color.rgb(255, 205, 80);
    public static final int FUNDO = Color.rgb(16, 10, 28);

    public static LinearLayout.LayoutParams lp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(36, 10, 36, 10);
        return p;
    }

    public static TextView label(Activity a, String text, float size, int color) {
        TextView t = new TextView(a);
        t.setText(text); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    public static Button button(Activity a, String text) {
        Button b = new Button(a);
        b.setText(text); b.setTextSize(17);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.rgb(90, 55, 160));
        g.setCornerRadius(28);
        g.setStroke(3, DOURADO);
        b.setBackground(g);
        b.setPadding(24, 26, 24, 26);
        return b;
    }

    public static void bg(LinearLayout root) {
        root.setBackgroundColor(FUNDO);
    }

    /** Modo imersivo: os comandos do celular somem sozinhos e voltam
     *  passando o dedo de baixo para cima (aparecem por instantes e
     *  somem de novo), para nao interferir na barra de mensagem. */
    public static void immersive(Activity a) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsetsController c =
                    a.getWindow().getInsetsController();
                if (c != null) {
                    c.setSystemBarsBehavior(
                        android.view.WindowInsetsController
                            .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    c.hide(WindowInsets.Type.systemBars());
                }
            } else {
                a.getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            }
        } catch (Throwable ignored) {}
    }

    private static int dp(View v, int dp) {
        return Math.round(dp * v.getResources().getDisplayMetrics().density);
    }

    /** Margens do sistema + folga extra generosa: sobe o conteudo bem
     *  acima dos comandos do celular (barra de navegacao), mesmo se o
     *  aparelho informar margem zero, e abaixo da barra de status.
     *  Com o teclado aberto, sobe acima dele com uma folga menor. */
    public static void insets(final View v) { insets(v, 40); }

    public static void insets(final View v, final int extraBottomDp) {
        final int l = v.getPaddingLeft(), t = v.getPaddingTop();
        final int r = v.getPaddingRight(), b = v.getPaddingBottom();
        // Folga fixa aplicada de imediato, antes de qualquer inset:
        // garante a barra visivel acima dos comandos do celular.
        v.setPadding(l, t, r, b + dp(v, 72 + extraBottomDp));
        v.setOnApplyWindowInsetsListener((view, insets) -> {
            int top, bottom, left, right, imeBottom = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars());
                android.graphics.Insets ime = insets.getInsets(
                    WindowInsets.Type.ime());
                top = bars.top; left = bars.left; right = bars.right;
                imeBottom = ime.bottom;
                bottom = Math.max(bars.bottom, ime.bottom);
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            // Minimo garantido mesmo com inset zero; folga extra cheia
            // sem teclado, folga menor acima do teclado aberto.
            int minimo = dp(view, 72);
            int folga = dp(view, imeBottom > 0 ? 16 : extraBottomDp);
            view.setPadding(l + left, t + top, r + right,
                b + Math.max(bottom, minimo) + folga);
            return insets;
        });
        v.requestApplyInsets();
        v.post(v::requestApplyInsets);
    }
}
