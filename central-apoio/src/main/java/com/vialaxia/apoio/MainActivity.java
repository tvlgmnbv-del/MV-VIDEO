package com.vialaxia.apoio;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Apoio 2.0.0 — tela inicial: foto do Marco de fundo, login, botão +. */
public class MainActivity extends Activity {
    private TextView status, uidView;
    private EditText emailIn, passIn;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Set<String> notified = new HashSet<>();
    private boolean polling = false;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        try { build(); }
        catch (Throwable t) {
            ApoioApp.saveError(this, t);
            TextView tv = new TextView(this);
            tv.setText("Erro ao abrir: " + t.getMessage());
            tv.setTextColor(Color.WHITE); tv.setPadding(48, 96, 48, 48);
            setContentView(tv);
        }
    }

    private void build() {
        FrameLayout frame = new FrameLayout(this);
        try {
            ImageView foto = new ImageView(this);
            foto.setImageResource(R.drawable.fundo);
            foto.setScaleType(ImageView.ScaleType.CENTER_CROP);
            foto.setColorFilter(Color.argb(120, 10, 5, 25));
            frame.addView(foto, new FrameLayout.LayoutParams(-1, -1));
        } catch (Throwable ignored) { frame.setBackgroundColor(Ui.FUNDO); }

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(0, 56, 0, 56);
        scroll.addView(root);
        frame.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        setContentView(frame);

        TextView titulo = Ui.label(this, "Apoio", 44, Color.WHITE);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(titulo, Ui.lp());
        TextView sub = Ui.label(this, "F I R E B A S E", 20, Ui.DOURADO);
        sub.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(sub, Ui.lp());
        root.addView(Ui.label(this,
            "Central de apoio do Via Láxia vídeos", 16, Color.rgb(230, 220, 255)),
            Ui.lp());

        status = Ui.label(this, "", 16, Color.rgb(255, 230, 160));
        root.addView(status, Ui.lp());
        uidView = Ui.label(this, "", 14, Color.rgb(190, 230, 255));
        uidView.setTextIsSelectable(true);
        root.addView(uidView, Ui.lp());

        emailIn = field("Seu e-mail", false);
        emailIn.setText("marcolopesvanescaviera2@gmail.com");
        root.addView(emailIn, Ui.lp());
        passIn = field("Sua senha", true);
        root.addView(passIn, Ui.lp());

        Button entrar = Ui.button(this, "Entrar");
        entrar.setOnClickListener(v -> login());
        root.addView(entrar, Ui.lp());

        Button mais = Ui.button(this, "+");
        mais.setTextSize(54);
        mais.setOnClickListener(v -> {
            if (!Rest.loggedIn(this)) {
                status.setText("Entre primeiro com seu e-mail e senha, depois toque no +.");
                return;
            }
            startActivity(new Intent(this, UsersActivity.class));
        });
        LinearLayout.LayoutParams mp = Ui.lp();
        mp.width = 260; mp.height = 260; mp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(mais, mp);
        root.addView(Ui.label(this, "Usuários do Via Láxia", 15, Color.WHITE), Ui.lp());

        Button permitir = Ui.button(this, "Permitir notificações");
        permitir.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 33 && !Notify.temPermissao(this))
                requestPermissions(
                    new String[]{"android.permission.POST_NOTIFICATIONS"}, 5);
            else status.setText("Notificações já permitidas.");
        });
        root.addView(permitir, Ui.lp());

        Button testar = Ui.button(this, "Testar notificação");
        testar.setOnClickListener(v -> {
            if (!Notify.temPermissao(this)) {
                status.setText("Toque em Permitir notificações e aceite primeiro.");
                return;
            }
            Notify.mostrar(this, "Apoio Via Láxia",
                "Notificação de teste: está funcionando!");
            status.setText("Notificação enviada! Veja no topo da tela.");
        });
        root.addView(testar, Ui.lp());

        Button sair = Ui.button(this, "Sair");
        sair.setOnClickListener(v -> {
            Rest.logout(this);
            uidView.setText("");
            status.setText("Você saiu. Entre de novo para ver os usuários.");
        });
        root.addView(sair, Ui.lp());

        String last = ApoioApp.lastError(this);
        if (!last.isEmpty())
            status.setText("Erro anterior registrado: " + last);
        else if (Rest.loggedIn(this)) {
            uidView.setText("Seu código: " + Rest.uid(this));
            status.setText("Você já está dentro. Toque no + para ver os usuários.");
            checkAdminAndPoll();
        } else {
            status.setText("Entre com seu e-mail e senha para ver os usuários.");
        }
    }

    private EditText field(String hint, boolean password) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.LTGRAY);
        e.setBackgroundColor(Color.argb(180, 10, 6, 20));
        e.setPadding(28, 26, 28, 26);
        e.setSingleLine(true);
        if (password) e.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        else e.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        return e;
    }

    private void login() {
        String email = emailIn.getText().toString().trim();
        String pass = passIn.getText().toString();
        if (email.isEmpty() || pass.isEmpty()) {
            status.setText("Preencha e-mail e senha.");
            return;
        }
        status.setText("Entrando no Firebase…");
        io.execute(() -> {
            try {
                String uid = Rest.login(this, email, pass);
                boolean admin = Rest.isAdmin(this);
                ui.post(() -> {
                    passIn.setText("");
                    uidView.setText("Seu código: " + uid);
                    status.setText(admin
                        ? "Entrou e liberado! Toque no + para ver os usuários."
                        : "Entrou! Toque no +. Se a lista não abrir, falta a "
                          + "liberação supportAdmins/" + uid + " no Firebase.");
                    startPolling();
                });
            } catch (Throwable t) {
                ApoioApp.saveError(this, t);
                ui.post(() -> status.setText("Não entrou: " + Rest.friendly(t)));
            }
        });
    }

    private void checkAdminAndPoll() {
        io.execute(() -> {
            boolean admin = Rest.isAdmin(this);
            ui.post(() -> {
                if (!admin) status.setText("Você está dentro, mas falta a liberação "
                    + "supportAdmins/" + Rest.uid(this)
                    + " para ver os usuários. Toque no + para conferir.");
                startPolling();
            });
        });
    }

    /** Consulta leve: mensagem nova vira notificação com som. */
    private void startPolling() {
        if (polling) return;
        polling = true;
        pollOnce(true);
    }

    private void pollOnce(boolean first) {
        if (!Rest.loggedIn(this)) { polling = false; return; }
        io.execute(() -> {
            try {
                List<Rest.Doc> chats = Rest.chats(this);
                for (Rest.Doc d : chats) {
                    long seen = ApoioApp.seenAt(this, d.id);
                    String key = d.id + "@" + d.updated;
                    if (!first && d.updated > seen && !d.last.isEmpty()
                            && notified.add(key)) {
                        Notify.mostrar(this, "Apoio — " + d.name, d.last);
                    }
                    if (first) notified.add(key);
                }
            } catch (Throwable ignored) {}
            ui.postDelayed(() -> pollOnce(false), 20000);
        });
    }

    @Override protected void onDestroy() {
        polling = false;
        super.onDestroy();
    }
}
