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

    /** Margens do sistema: sobe o conteudo acima dos comandos do
     *  celular (barra de navegacao) e abaixo da barra de status,
     *  em qualquer aparelho. Com o teclado aberto, sobe acima dele. */
    public static void insets(final View v) {
        final int l = v.getPaddingLeft(), t = v.getPaddingTop();
        final int r = v.getPaddingRight(), b = v.getPaddingBottom();
        v.setOnApplyWindowInsetsListener((view, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars());
                android.graphics.Insets ime = insets.getInsets(
                    WindowInsets.Type.ime());
                top = bars.top; left = bars.left; right = bars.right;
                bottom = Math.max(bars.bottom, ime.bottom);
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            view.setPadding(l + left, t + top, r + right, b + bottom);
            return insets;
        });
        v.requestApplyInsets();
    }
}
