package com.vialaxia.apoio;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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
    private boolean setaOcupada = false;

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

    /** Primeira tela: FIREBASE + senha de acesso criada pelo Marco.
     *  Sem e-mail e sem senha do Google. */
    private void route() {
        if (!ApoioApp.unlocked
                && ApoioApp.prefs(this).getBoolean("acesso_ok", false))
            ApoioApp.unlocked = true;
        if (!ApoioApp.unlocked) { buildCodigoFirebase(); return; }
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
        Ui.insets(scroll);
        frame.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        setContentView(frame);
        TextView app = Ui.label(this, "Apoio", 44, Color.WHITE);
        app.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(app, Ui.lp());
        TextView fb = Ui.label(this, "F I R E B A S E", 20, Ui.DOURADO);
        fb.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(fb, Ui.lp());
        TextView t = Ui.label(this, titulo, 30, Color.WHITE);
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
        e.setTextSize(22);
        e.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }

    /** Acesso pelo código do FIREBASE (gerado e entregue ao Marco).
     *  Sem e-mail, sem senha do Google, sem criar senha. */
    private void buildCodigoFirebase() {
        LinearLayout root = pinRoot("Código de acesso",
            "Coloque o código do FIREBASE que você recebeu "
            + "para entrar no Apoio e responder os usuários "
            + "do Via Láxia.");
        EditText campo = pinField("Coloque o código do FIREBASE");
        campo.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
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
                if (Pin.conferirCodigoFirebase(this,
                        campo.getText().toString())) {
                    ApoioApp.prefs(this).edit()
                        .putBoolean("acesso_ok", true).apply();
                    ApoioApp.unlocked = true;
                    build();
                    status.setText("Código certo! Você está dentro. "
                        + "Toque no + para ver os usuários.");
                } else {
                    campo.setText("");
                    long nova = Pin.esperaSegundos(this);
                    status.setText(nova > 0
                        ? "Código errado. Espere " + nova
                          + " segundos e tente de novo."
                        : "Código errado. Confira o código do "
                          + "FIREBASE e tente de novo.");
                }
            } catch (Throwable t) {
                ApoioApp.saveError(this, t);
                status.setText("Erro ao conferir o código: " + t.getMessage());
            }
        });
        root.addView(entrar, Ui.lp());
        root.addView(Ui.label(this,
            "O código certo fica guardado neste aparelho, para não "
            + "pedir toda vez. O botão Bloquear pede o código de novo.",
            15, Color.rgb(230, 220, 255)), Ui.lp());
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
        Ui.insets(scroll);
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

        Button mais = Ui.button(this, "+");
        mais.setTextSize(54);
        mais.setOnClickListener(v -> {
            if (!ApoioApp.unlocked) { route(); return; }
            startActivity(new Intent(this, UsersActivity.class));
        });
        LinearLayout.LayoutParams mp = Ui.lp();
        mp.width = 260; mp.height = 260; mp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(mais, mp);
        root.addView(Ui.label(this, "Usuários do Via Láxia", 15, Color.WHITE), Ui.lp());

        // Link de convite uso único, só aqui no Apoio: gerar um novo
        // invalida o anterior; usar consome e pede outro.
        TextView inviteView = Ui.label(this, "", 14, Color.rgb(190, 255, 220));
        inviteView.setTextIsSelectable(true);
        Button gerarConvite = Ui.button(this, "Gerar link de convite");
        gerarConvite.setOnClickListener(v -> {
            if (!ApoioApp.unlocked) { route(); return; }
            status.setText("Gerando link novo... o anterior deixa de servir.");
            io.execute(() -> {
                try {
                    String link = Rest.generateInviteLink(this);
                    ui.post(() -> {
                        inviteView.setText(link);
                        status.setText(link.isEmpty()
                            ? "Não consegui gerar o link agora."
                            : "Link novo pronto: uso único. "
                                + "O anterior não serve mais.");
                    });
                } catch (Throwable t) {
                    ui.post(() -> status.setText(
                        "Não consegui gerar o link: " + Rest.friendly(t)));
                }
            });
        });
        root.addView(gerarConvite, Ui.lp());
        root.addView(inviteView, Ui.lp());
        Button copiarConvite = Ui.button(this, "Copiar link de convite");
        copiarConvite.setOnClickListener(v -> {
            String link = String.valueOf(inviteView.getText()).trim();
            if (link.isEmpty()) {
                status.setText("Gere um link de convite primeiro.");
                return;
            }
            ClipboardManager cm = (ClipboardManager)
                getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(
                ClipData.newPlainText("Convite Via Láxia", link));
            status.setText("Link copiado. Ele é de uso único.");
        });
        root.addView(copiarConvite, Ui.lp());
        Button compartilharConvite = Ui.button(this,
            "Compartilhar link de convite");
        compartilharConvite.setOnClickListener(v -> {
            String link = String.valueOf(inviteView.getText()).trim();
            if (link.isEmpty()) {
                status.setText("Gere um link de convite primeiro.");
                return;
            }
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_SUBJECT, "Via Láxia");
            intent.putExtra(Intent.EXTRA_TEXT,
                "Vem para o Via Láxia! Toque no link, baixe e instale "
                + "o aplicativo e abra para montar seu perfil: " + link);
            try { startActivity(Intent.createChooser(intent,
                "Compartilhar link de convite")); }
            catch (Exception e) {
                status.setText("Não encontrei aplicativo para compartilhar.");
            }
        });
        root.addView(compartilharConvite, Ui.lp());

        // Compras de diamantes aguardando validação: liberar só se
        // o Pix caiu; sem pagamento, recusar (não credita nada).
        LinearLayout compras = new LinearLayout(this);
        compras.setOrientation(LinearLayout.VERTICAL);
        compras.setGravity(Gravity.CENTER_HORIZONTAL);
        Button verCompras = Ui.button(this, "Compras aguardando validação");
        verCompras.setOnClickListener(v -> {
            if (!ApoioApp.unlocked) { route(); return; }
            status.setText("Buscando compras aguardando...");
            io.execute(() -> {
                try {
                    java.util.List<Rest.Msg> pendentes =
                        Rest.pendingPurchases(this);
                    ui.post(() -> {
                        compras.removeAllViews();
                        if (pendentes.isEmpty()) {
                            status.setText("Nenhuma compra aguardando validação.");
                            return;
                        }
                        status.setText(pendentes.size()
                            + " compra(s) aguardando sua validação.");
                        for (Rest.Msg m : pendentes) {
                            compras.addView(Ui.label(this, m.text, 15,
                                Color.rgb(255, 240, 200)), Ui.lp());
                            Button liberar = Ui.button(this,
                                "Liberar diamantes (Pix caiu)");
                            liberar.setOnClickListener(x ->
                                decidirCompra(m.id, true, verCompras));
                            compras.addView(liberar, Ui.lp());
                            Button recusar = Ui.button(this,
                                "Recusar (sem pagamento)");
                            recusar.setOnClickListener(x ->
                                decidirCompra(m.id, false, verCompras));
                            compras.addView(recusar, Ui.lp());
                        }
                    });
                } catch (Throwable t) {
                    ui.post(() -> status.setText(
                        "Não consegui buscar compras: " + Rest.friendly(t)));
                }
            });
        });
        root.addView(verCompras, Ui.lp());
        root.addView(compras, Ui.lp());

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

        Button sair = Ui.button(this, "Bloquear");
        sair.setOnClickListener(v -> {
            ApoioApp.unlocked = false;
            ApoioApp.prefs(this).edit().remove("acesso_ok").apply();
            route();
        });
        root.addView(sair, Ui.lp());

        String last = ApoioApp.lastError(this);
        if (!last.isEmpty())
            status.setText("Erro anterior registrado: " + last);
        else
            status.setText("Você está dentro. Toque no + para ver os usuários.");
        if (Rest.loggedIn(this))
            uidView.setText("Seu código: " + Rest.uid(this));
        prepararIdentidade();
    }

    private void decidirCompra(String orderId, boolean approve,
                               Button recarregar) {
        status.setText(approve ? "Liberando diamantes..."
            : "Recusando compra sem pagamento...");
        io.execute(() -> {
            try {
                Rest.decideDiamondOrder(this, orderId, approve);
                ui.post(() -> {
                    status.setText(approve
                        ? "Diamantes liberados na conta do comprador."
                        : "Compra recusada. Nada foi creditado.");
                    recarregar.performClick();
                });
            } catch (Throwable t) {
                ui.post(() -> status.setText(
                    "Não consegui decidir: " + Rest.friendly(t)));
            }
        });
    }

    /** Identidade anônima do aparelho no Firebase (por trás, sem
     *  e-mail): mostra o código e avisa se falta a liberação. */
    private void prepararIdentidade() {
        io.execute(() -> {
            try {
                String uid = Rest.ensureAnonymous(this);
                boolean admin = Rest.isAdmin(this);
                ui.post(() -> {
                    if (uidView != null)
                        uidView.setText("Seu código: " + uid);
                    if (!admin && status != null)
                        status.setText("Falta liberar este aparelho no Firebase: "
                            + "mande o código acima (Seu código) para "
                            + "liberarem supportAdmins/" + uid
                            + ". Depois toque no +.");
                    startPolling();
                });
            } catch (Throwable t) {
                ApoioApp.saveError(this, t);
                ui.post(() -> { if (status != null) status.setText(
                    "Não ligou ao Firebase: " + Rest.friendly(t)); });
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
                if (aoTocar) {
                    // Toque na setinha: com atualização, verde pisca umas
                    // três vezes e já baixa; sem atualização, só pisca
                    // vermelho e não dá sinal nenhum.
                    if (temAtualizacao && !updateUrl.isEmpty())
                        piscarVerdeEBaixar();
                    else piscarVermelho();
                } else if (temAtualizacao && status != null) {
                    status.setText("Tem atualização nova do Apoio"
                        + (updateName.isEmpty() ? "" : " (" + updateName + ")")
                        + "! Toque na setinha verde para baixar e instalar.");
                }
            });
        });
    }

    /** Toque na setinha: confere config/apoioUpdate na hora. */
    private void tocarSeta() {
        if (setaOcupada) return;
        setaOcupada = true;
        checarAtualizacao(true);
    }

    /** Com atualização: seta verde pisca umas três vezes e já baixa. */
    private void piscarVerdeEBaixar() {
        if (seta == null) { setaOcupada = false; return; }
        final int verde = Color.rgb(60, 230, 110);
        final int apagado = Color.rgb(20, 80, 45);
        seta.setTextColor(verde);
        ui.postDelayed(() -> { if (seta != null) seta.setTextColor(apagado); }, 300);
        ui.postDelayed(() -> { if (seta != null) seta.setTextColor(verde); }, 600);
        ui.postDelayed(() -> { if (seta != null) seta.setTextColor(apagado); }, 900);
        ui.postDelayed(() -> { if (seta != null) seta.setTextColor(verde); }, 1200);
        ui.postDelayed(() -> { if (seta != null) seta.setTextColor(apagado); }, 1500);
        ui.postDelayed(() -> {
            if (seta != null) seta.setTextColor(verde);
            setaOcupada = false;
            try {
                if (status != null) status.setText(
                    "Baixando a atualização nova… "
                    + "Quando baixar, toque no arquivo para instalar por cima.");
                startActivity(new Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse(updateUrl)));
            } catch (Throwable t) {
                ApoioApp.saveError(this, t);
                if (status != null) status.setText(
                    "Não deu para abrir o download: " + t.getMessage());
            }
        }, 1800);
    }

    /** Sem atualização: pisca vermelho umas três vezes, volta azul e
     *  não dá sinal nenhum (não baixa nada, sem texto). */
    private void piscarVermelho() {
        if (seta == null) { setaOcupada = false; return; }
        final int azul = Color.rgb(80, 170, 255);
        final int vermelho = Color.rgb(255, 60, 60);
        seta.setTextColor(vermelho);
        ui.postDelayed(() -> { if (seta != null) seta.setTextColor(azul); }, 300);
        ui.postDelayed(() -> { if (seta != null) seta.setTextColor(vermelho); }, 600);
        ui.postDelayed(() -> { if (seta != null) seta.setTextColor(azul); }, 900);
        ui.postDelayed(() -> { if (seta != null) seta.setTextColor(vermelho); }, 1200);
        ui.postDelayed(() -> {
            if (seta != null) seta.setTextColor(azul);
            setaOcupada = false;
        }, 1500);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        Notify.limparBolinha(this); // abriu: some a bolinha do icone
        // Voltou para a tela: mensagens e atualização conferidas na hora.
        if (ApoioApp.unlocked) {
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
        if (!ApoioApp.unlocked) { polling = false; return; }
        if (pollBusy) return;
        pollBusy = true;
        ui.removeCallbacks(pollRunnable);
        io.execute(() -> {
            try {
                Rest.ensureAnonymous(this);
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
