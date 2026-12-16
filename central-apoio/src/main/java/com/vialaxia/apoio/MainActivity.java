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

/** Apoio 2.1.0 — tela inicial: foto do Marco de fundo, login, botão +.
 *  Código de segurança: criado após o login e pedido a cada abertura. */
public class MainActivity extends Activity {
    private TextView status, uidView;
    private EditText emailIn, passIn;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Set<String> notified = new HashSet<>();
    private boolean polling = false;
    private boolean pollBusy = false;
    private final Runnable pollRunnable = () -> pollOnce(false);
    private boolean resumed = false;
    private Button seta;
    private String updateUrl = "", updateName = "";
    private boolean temAtualizacao = false, checouAtualizacao = false;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        try { route(); }
        catch (Throwable t) {
            ApoioApp.saveError(this, t);
            TextView tv = new TextView(this);
            tv.setText("Erro ao abrir: " + t.getMessage());
            tv.setTextColor(Color.WHITE); tv.setPadding(48, 96, 48, 48);
            setContentView(tv);
        }
    }

    /** Decide a primeira tela: código de segurança antes de tudo. */
    private void route() {
        if (Rest.loggedIn(this) && !ApoioApp.unlocked) {
            if (Pin.existe(this)) { buildUnlock(); return; }
            buildCreatePin(false); return;
        }
        build();
    }

    /** Moldura comum das telas de código: foto de fundo + título. */
    private LinearLayout pinRoot(String titulo, String texto) {
        FrameLayout frame = new FrameLayout(this);
        try {
            ImageView foto = new ImageView(this);
            foto.setImageResource(R.drawable.fundo);
            foto.setScaleType(ImageView.ScaleType.CENTER_CROP);
            foto.setColorFilter(Color.argb(150, 10, 5, 25));
            frame.addView(foto, new FrameLayout.LayoutParams(-1, -1));
        } catch (Throwable ignored) { frame.setBackgroundColor(Ui.FUNDO); }
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(0, 72, 0, 56);
        scroll.addView(root);
        frame.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        setContentView(frame);
        TextView t = Ui.label(this, titulo, 34, Color.WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(t, Ui.lp());
        root.addView(Ui.label(this, texto, 17, Color.rgb(230, 220, 255)), Ui.lp());
        status = Ui.label(this, "", 16, Color.rgb(255, 230, 160));
        root.addView(status, Ui.lp());
        return root;
    }

    private EditText pinField(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.LTGRAY);
        e.setBackgroundColor(Color.argb(190, 10, 6, 20));
        e.setPadding(28, 26, 28, 26);
        e.setSingleLine(true);
        e.setGravity(Gravity.CENTER);
        e.setTextSize(24);
        e.setInputType(InputType.TYPE_CLASS_NUMBER
            | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        return e;
    }

    /** Primeira entrada: criar o código (4 a 6 números) e confirmar. */
    private void buildCreatePin(boolean aposLogin) {
        LinearLayout root = pinRoot("Código de segurança",
            aposLogin
                ? "Crie seu código de segurança: de 4 a 6 números, "
                  + "só você sabe. Toda vez que abrir o Apoio, "
                  + "ele vai pedir esse código."
                : "Você já está dentro. Crie seu código de segurança: "
                  + "de 4 a 6 números, só você sabe. Toda vez que "
                  + "abrir o Apoio, ele vai pedir esse código.");
        EditText novo = pinField("Novo código (4 a 6 números)");
        root.addView(novo, Ui.lp());
        EditText conf = pinField("Repita o código");
        root.addView(conf, Ui.lp());
        Button criar = Ui.button(this, "Criar código e entrar");
        criar.setOnClickListener(v -> {
            try {
                String a = novo.getText().toString().trim();
                String b = conf.getText().toString().trim();
                if (!Pin.formatoValido(a)) {
                    status.setText("O código precisa ter de 4 a 6 números.");
                    return;
                }
                if (!a.equals(b)) {
                    status.setText("Os dois códigos não são iguais. Confira e tente de novo.");
                    return;
                }
                Pin.definir(this, a);
                ApoioApp.unlocked = true;
                build();
                status.setText("Código criado! Da próxima vez que abrir o Apoio, "
                    + "ele pede esse código. Toque no + para ver os usuários.");
            } catch (Throwable t) {
                ApoioApp.saveError(this, t);
                status.setText("Não deu para criar o código: " + t.getMessage());
            }
        });
        root.addView(criar, Ui.lp());
    }

    /** Toda abertura já logado: pedir o código antes dos usuários. */
    private void buildUnlock() {
        LinearLayout root = pinRoot("Código de segurança",
            "Digite seu código para entrar no Apoio.");
        EditText campo = pinField("Seu código");
        root.addView(campo, Ui.lp());
        Button entrar = Ui.button(this, "Entrar");
        entrar.setOnClickListener(v -> {
            try {
                long espera = Pin.esperaSegundos(this);
                if (espera > 0) {
                    status.setText("Muitas tentativas erradas. Espere "
                        + espera + " segundos e tente de novo.");
                    return;
                }
                String pin = campo.getText().toString().trim();
                if (Pin.conferir(this, pin)) {
                    ApoioApp.unlocked = true;
                    build();
                } else {
                    campo.setText("");
                    long nova = Pin.esperaSegundos(this);
                    status.setText(nova > 0
                        ? "Código errado. Espere " + nova
                          + " segundos e tente de novo."
                        : "Código errado. Confira e tente de novo.");
                }
            } catch (Throwable t) {
                ApoioApp.saveError(this, t);
                status.setText("Erro ao conferir o código: " + t.getMessage());
            }
        });
        root.addView(entrar, Ui.lp());
        root.addView(Ui.label(this,
            "Esqueceu o código? Toque em Sair e entre de novo com seu "
            + "e-mail e senha: aí você cria um código novo.",
            15, Color.rgb(230, 220, 255)), Ui.lp());
        Button sair = Ui.button(this, "Sair");
        sair.setOnClickListener(v -> {
            try {
                Rest.logout(this);
                Pin.apagar(this);
                ApoioApp.unlocked = false;
                build();
                status.setText("Você saiu. Entre com e-mail e senha "
                    + "para criar um código novo.");
            } catch (Throwable t) {
                ApoioApp.saveError(this, t);
                status.setText("Erro ao sair: " + t.getMessage());
            }
        });
        root.addView(sair, Ui.lp());
    }

    /** Trocar o código, pedindo o atual. */
    private void buildChangePin() {
        LinearLayout root = pinRoot("Trocar código",
            "Digite o código atual e o novo código (4 a 6 números).");
        EditText atual = pinField("Código atual");
        root.addView(atual, Ui.lp());
        EditText novo = pinField("Novo código (4 a 6 números)");
        root.addView(novo, Ui.lp());
        EditText conf = pinField("Repita o novo código");
        root.addView(conf, Ui.lp());
        Button trocar = Ui.button(this, "Trocar código");
        trocar.setOnClickListener(v -> {
            try {
                long espera = Pin.esperaSegundos(this);
                if (espera > 0) {
                    status.setText("Muitas tentativas erradas. Espere "
                        + espera + " segundos e tente de novo.");
                    return;
                }
                if (!Pin.conferir(this, atual.getText().toString().trim())) {
                    atual.setText("");
                    status.setText("Código atual errado. Confira e tente de novo.");
                    return;
                }
                String a = novo.getText().toString().trim();
                String b = conf.getText().toString().trim();
                if (!Pin.formatoValido(a)) {
                    status.setText("O novo código precisa ter de 4 a 6 números.");
                    return;
                }
                if (!a.equals(b)) {
                    status.setText("Os dois códigos novos não são iguais.");
                    return;
                }
                Pin.definir(this, a);
                ApoioApp.unlocked = true;
                build();
                status.setText("Código trocado! Na próxima abertura, "
                    + "use o código novo.");
            } catch (Throwable t) {
                ApoioApp.saveError(this, t);
                status.setText("Não deu para trocar o código: " + t.getMessage());
            }
        });
        root.addView(trocar, Ui.lp());
        Button voltar = Ui.button(this, "Voltar");
        voltar.setOnClickListener(v -> build());
        root.addView(voltar, Ui.lp());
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

        // Setinha de atualização: azul normal, verde se houver versão nova.
        seta = new Button(this);
        seta.setText("\u2191");
        seta.setTextSize(40);
        seta.setTypeface(Typeface.DEFAULT_BOLD);
        seta.setTextColor(Color.rgb(80, 170, 255));
        seta.setBackgroundColor(Color.argb(170, 10, 6, 20));
        seta.setOnClickListener(v -> tocarSeta());
        LinearLayout.LayoutParams sp = Ui.lp();
        sp.width = 150; sp.height = 150; sp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(seta, sp);
        root.addView(Ui.label(this, "Atualização", 14, Color.WHITE), Ui.lp());
        checarAtualizacao(false);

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
            if (!ApoioApp.unlocked) { route(); return; }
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

        Button trocar = Ui.button(this, "Trocar código de segurança");
        trocar.setOnClickListener(v -> {
            if (!Rest.loggedIn(this) || !ApoioApp.unlocked) {
                status.setText("Entre primeiro para trocar o código.");
                return;
            }
            if (Pin.existe(this)) buildChangePin();
            else buildCreatePin(false);
        });
        root.addView(trocar, Ui.lp());

        Button sair = Ui.button(this, "Sair");
        sair.setOnClickListener(v -> {
            Rest.logout(this);
            Pin.apagar(this);
            ApoioApp.unlocked = false;
            uidView.setText("");
            status.setText("Você saiu. Entre de novo com e-mail e senha "
                + "e crie seu código de segurança.");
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
                    // Entrou com e-mail e senha: cria (ou recria, se
                    // esqueceu) o código de segurança antes dos usuários.
                    ApoioApp.unlocked = false;
                    buildCreatePin(true);
                    if (!admin) status.setText("Entrou! Crie seu código. "
                        + "Se a lista não abrir depois, falta a liberação "
                        + "supportAdmins/" + uid + " no Firebase.");
                });
            } catch (Throwable t) {
                ApoioApp.saveError(this, t);
                ui.post(() -> status.setText("Não entrou: " + Rest.friendly(t)));
            }
        });
    }

    /** Lê config/apoioUpdate: versão maior = setinha verde. */
    private void checarAtualizacao(boolean aoTocar) {
        io.execute(() -> {
            String[] info = Rest.updateInfo(this);
            ui.post(() -> {
                checouAtualizacao = true;
                temAtualizacao = false;
                if (info != null) {
                    try {
                        int code = Integer.parseInt(info[0].trim());
                        if (code > BuildConfig.VERSION_CODE
                                && !info[2].isEmpty()) {
                            temAtualizacao = true;
                            updateName = info[1];
                            updateUrl = info[2];
                        }
                    } catch (Throwable ignored) {}
                }
                if (seta != null) seta.setTextColor(temAtualizacao
                    ? Color.rgb(60, 230, 110) : Color.rgb(80, 170, 255));
                if (temAtualizacao && status != null)
                    status.setText("Tem atualização nova do Apoio"
                        + (updateName.isEmpty() ? "" : " (" + updateName + ")")
                        + "! Toque na setinha verde para baixar e instalar.");
                else if (aoTocar) piscarSeta();
            });
        });
    }

    private void tocarSeta() {
        try {
            if (temAtualizacao && !updateUrl.isEmpty()) {
                status.setText("Baixando a atualização nova… "
                    + "Quando baixar, toque no arquivo para instalar por cima.");
                startActivity(new Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse(updateUrl)));
            } else if (!checouAtualizacao) {
                status.setText("Conferindo atualização…");
                checarAtualizacao(true);
            } else {
                // Confere de novo na hora; sem novidade, pisca vermelho 2x.
                checarAtualizacao(true);
            }
        } catch (Throwable t) {
            ApoioApp.saveError(this, t);
            if (status != null) status.setText(
                "Não deu para abrir o download: " + t.getMessage());
        }
    }

    /** Sem atualização: vermelho pisca duas vezes e volta azul. */
    private void piscarSeta() {
        if (seta == null) return;
        if (status != null)
            status.setText("Você já está na versão mais nova do Apoio.");
        final int azul = Color.rgb(80, 170, 255);
        final int vermelho = Color.rgb(255, 60, 60);
        seta.setTextColor(vermelho);
        ui.postDelayed(() -> { if (seta != null) seta.setTextColor(azul); }, 300);
        ui.postDelayed(() -> { if (seta != null) seta.setTextColor(vermelho); }, 600);
        ui.postDelayed(() -> { if (seta != null) seta.setTextColor(azul); }, 900);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        // Voltou para a tela: mensagens e atualização conferidas na hora.
        if (Rest.loggedIn(this) && ApoioApp.unlocked) {
            startPolling();
            pollOnce(false);
        }
        if (seta != null) checarAtualizacao(false);
    }

    @Override protected void onPause() {
        resumed = false;
        super.onPause();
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
        if (!Rest.loggedIn(this) || !ApoioApp.unlocked) { polling = false; return; }
        if (pollBusy) return;
        pollBusy = true;
        ui.removeCallbacks(pollRunnable);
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
            } catch (Throwable ignored) {
                pollBusy = false;
                ui.removeCallbacks(pollRunnable);
                ui.postDelayed(pollRunnable, 3000);
                return;
            }
            pollBusy = false;
            ui.removeCallbacks(pollRunnable);
            ui.postDelayed(pollRunnable, resumed ? 6000 : 15000);
        });
    }

    @Override protected void onDestroy() {
        polling = false;
        super.onDestroy();
    }
}
