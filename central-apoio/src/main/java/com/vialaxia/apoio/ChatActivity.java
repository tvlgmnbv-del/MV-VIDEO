package com.vialaxia.apoio;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Conversa individual de um usuário, teclado embaixo. */
public class ChatActivity extends Activity {
    private String chatId = "", userName = "Usuário";
    private long memberNumber = 0;
    private int reportCount = 0;
    private boolean banned = false;
    private Button bloquearBtn;
    private TextView messages, status;
    private EditText input;
    private ScrollView scroll;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean alive = true;
    private boolean loading = false;
    private boolean deleting = false;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // Sem o código de segurança nesta abertura, volta para a tela inicial.
        if (!ApoioApp.unlocked) { finish(); return; }
        try {
            chatId = getIntent().getStringExtra("chatId");
            if (chatId == null) chatId = "";
            String n = getIntent().getStringExtra("userName");
            if (n != null && !n.isEmpty()) userName = n;
            memberNumber = getIntent().getLongExtra("memberNumber", 0);
            reportCount = getIntent().getIntExtra("reportCount", 0);
            banned = getIntent().getBooleanExtra("banned", false);
            build();
            Ui.immersive(this);
            refresh();
        } catch (Throwable t) {
            ApoioApp.saveError(this, t);
            TextView tv = new TextView(this);
            tv.setText("Erro: " + t.getMessage());
            tv.setTextColor(Color.WHITE); tv.setPadding(48, 96, 48, 48);
            setContentView(tv);
        }
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.bg(root);
        root.setPadding(0, 36, 0, 24);
        setContentView(root);
        // Barra de escrita fixa logo acima do teclado (e acima dos
        // comandos do celular quando o teclado esta fechado).
        aplicarInsetsConversa(root);

        LinearLayout topo = new LinearLayout(this);
        topo.setOrientation(LinearLayout.HORIZONTAL);
        topo.setGravity(Gravity.CENTER_VERTICAL);
        TextView titulo = Ui.label(this, userName, 24, Color.WHITE);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        topo.addView(titulo, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // Lixeira: apaga esta conversa para não acumular.
        Button lixeira = new Button(this);
        lixeira.setText("🗑");
        lixeira.setTextSize(24);
        lixeira.setContentDescription("Apagar conversa");
        lixeira.setBackgroundColor(Color.TRANSPARENT);
        lixeira.setOnClickListener(v -> confirmarApagar());
        topo.addView(lixeira, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(topo, Ui.lp());
        status = Ui.label(this, "Conversa individual — só você e este usuário.",
            14, Color.rgb(255, 220, 120));
        root.addView(status, Ui.lp());
        // 3.5.1: número único + denúncias + bloqueio permanente só
        // com 2 denúncias de pessoas diferentes (regra do Marco).
        bloquearBtn = new Button(this);
        bloquearBtn.setTextSize(16);
        bloquearBtn.setTypeface(Typeface.DEFAULT_BOLD);
        bloquearBtn.setTextColor(Color.WHITE);
        bloquearBtn.setBackgroundColor(Color.rgb(183, 28, 28));
        bloquearBtn.setOnClickListener(v -> confirmarBloqueio());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.setMargins(24, 8, 24, 8);
        bloquearBtn.setLayoutParams(blp);
        root.addView(bloquearBtn);
        atualizarModeracao();
        conferirModeracao();
        // 3.5.0: atendimento remoto consentido (tela/câmera/voz/guia).
        Button remoto = new Button(this);
        remoto.setText("📹 Atendimento remoto (tela/câmera/voz)");
        remoto.setTextSize(16);
        remoto.setTextColor(Color.WHITE);
        remoto.setTypeface(Typeface.DEFAULT_BOLD);
        remoto.setBackgroundColor(Color.rgb(21, 101, 192));
        remoto.setOnClickListener(v -> {
            Intent intent = new Intent(this, RemoteActivity.class);
            intent.putExtra("chatId", chatId);
            intent.putExtra("userName", userName);
            startActivity(intent);
        });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.setMargins(24, 8, 24, 8);
        remoto.setLayoutParams(rp);
        root.addView(remoto);

        scroll = new ScrollView(this);
        messages = new TextView(this);
        messages.setTextColor(Color.WHITE);
        messages.setTextSize(17);
        messages.setPadding(40, 24, 40, 24);
        messages.setText("Carregando conversa…");
        scroll.addView(messages);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(scroll, sp);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        int dp8 = Math.round(8 * getResources().getDisplayMetrics().density);
        bottom.setPadding(dp8 * 2, dp8, dp8 * 2, dp8);
        GradientDrawable barraBg = new GradientDrawable();
        barraBg.setColor(Color.argb(235, 32, 20, 58));
        barraBg.setCornerRadius(dp8 * 3);
        barraBg.setStroke(2, Ui.DOURADO);
        bottom.setBackground(barraBg);
        input = new EditText(this);
        input.setHint("Escreva sua resposta…");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.LTGRAY);
        input.setTextSize(17);
        input.setBackgroundColor(Color.TRANSPARENT);
        input.setPadding(dp8 * 2, dp8 * 2, dp8, dp8 * 2);
        input.setSingleLine(false);
        input.setMaxLines(4);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) { send(); return true; }
            return false;
        });
        bottom.addView(input, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // Setinha de enviar no canto direito da barra, perto do
        // microfone do teclado.
        Button enviar = new Button(this);
        enviar.setText("➤");
        enviar.setTextSize(22);
        enviar.setTextColor(Color.WHITE);
        enviar.setTypeface(Typeface.DEFAULT_BOLD);
        enviar.setContentDescription("Enviar mensagem");
        GradientDrawable setaBg = new GradientDrawable();
        setaBg.setShape(GradientDrawable.OVAL);
        setaBg.setColor(Color.rgb(245, 124, 0));
        setaBg.setStroke(2, Ui.DOURADO);
        enviar.setBackground(setaBg);
        enviar.setPadding(0, 0, 0, 0);
        enviar.setOnClickListener(v -> send());
        int setaTam = Math.round(54 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(setaTam, setaTam);
        ep.setMargins(dp8, 0, 0, 0);
        bottom.addView(enviar, ep);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.setMargins(dp8, dp8, dp8, dp8);
        root.addView(bottom, bp);
        // Ao abrir a conversa: foco na barra e teclado abre sozinho.
        input.requestFocus();
        input.postDelayed(() -> {
            try {
                InputMethodManager imm = (InputMethodManager)
                    getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(input,
                    InputMethodManager.SHOW_IMPLICIT);
            } catch (Throwable ignored) {}
        }, 350);
    }

    /** Mantem a barra de escrita logo acima do teclado aberto; sem
     *  teclado, acima dos comandos do celular. */
    private void aplicarInsetsConversa(final View root) {
        final int baseTop = root.getPaddingTop();
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int top = 0, bottom = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars());
                android.graphics.Insets ime = insets.getInsets(
                    WindowInsets.Type.ime());
                top = bars.top;
                bottom = Math.max(bars.bottom, ime.bottom);
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            int folga = Math.round(6
                * view.getResources().getDisplayMetrics().density);
            view.setPadding(0, baseTop + top, 0, bottom + folga);
            if (scroll != null) scroll.post(() ->
                scroll.fullScroll(ScrollView.FOCUS_DOWN));
            return insets;
        });
        root.requestApplyInsets();
        root.post(root::requestApplyInsets);
    }

    @Override protected void onResume() {
        super.onResume();
        Notify.limparBolinha(this);
        Ui.immersive(this);
        if (ApoioApp.unlocked) refresh();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Ui.immersive(this);
    }

    private void confirmarApagar() {
        if (deleting || chatId.isEmpty()) return;
        new AlertDialog.Builder(this)
            .setTitle("Apagar conversa?")
            .setMessage("Apaga a conversa com " + userName
                + " e todas as mensagens dela, para não acumular. "
                + "Não dá para desfazer.")
            .setPositiveButton("Apagar", (d, w) -> apagar())
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private void apagar() {
        deleting = true;
        status.setText("Apagando conversa…");
        io.execute(() -> {
            String aviso;
            try {
                Rest.ensureAnonymous(this);
                Rest.deleteChat(this, chatId);
                aviso = "Conversa apagada.";
            } catch (Throwable t) {
                // Regras recusaram: oculta neste aparelho para não acumular.
                ApoioApp.hideChat(this, chatId);
                aviso = "Conversa removida deste aparelho.";
            }
            ApoioApp.hideChat(this, chatId);
            final String a = aviso;
            ui.post(() -> {
                Toast.makeText(this, a, Toast.LENGTH_LONG).show();
                alive = false;
                finish();
            });
        });
    }


    private void atualizarModeracao() {
        if (status != null) {
            StringBuilder sb = new StringBuilder(
                "Conversa individual — só você e este usuário.");
            if (memberNumber > 0) sb.append("\nNúmero do usuário: nº ")
                .append(memberNumber);
            sb.append("\nDenúncias contra este número: ")
                .append(reportCount);
            if (banned) sb.append("\n⛔ Conta bloqueada permanentemente.");
            status.setText(sb.toString());
        }
        if (bloquearBtn != null) {
            boolean pode = !banned && reportCount >= 2;
            bloquearBtn.setEnabled(pode);
            bloquearBtn.setAlpha(pode ? 1f : 0.45f);
            bloquearBtn.setText(banned
                ? "⛔ Conta já bloqueada permanentemente"
                : pode
                    ? "⛔ Bloquear permanentemente (nº " + memberNumber + ")"
                    : "Bloqueio permanente só com 2 denúncias ("
                        + reportCount + "/2)");
        }
    }

    private void conferirModeracao() {
        io.execute(() -> {
            try {
                Rest.ensureAnonymous(this);
                int count = Rest.reportCounts(this)
                    .getOrDefault(chatId, 0);
                boolean ban = Rest.isBanned(this, chatId);
                long numero = memberNumber;
                if (numero == 0) {
                    for (Rest.Doc u : Rest.users(this))
                        if (u.id.equals(chatId)) numero = u.memberNumber;
                }
                final long fn = numero;
                ui.post(() -> {
                    if (!alive) return;
                    reportCount = count; banned = ban; memberNumber = fn;
                    atualizarModeracao();
                });
            } catch (Throwable ignored) {}
        });
    }

    private void confirmarBloqueio() {
        if (reportCount < 2 || banned) return;
        new AlertDialog.Builder(this)
            .setTitle("Bloquear permanentemente?")
            .setMessage(userName + " (nº " + memberNumber + ") tem "
                + reportCount + " denúncias de pessoas diferentes. "
                + "Bloqueando, a conta não publica, não comenta, "
                + "não conversa e não manda suporte. "
                + "É permanente.")
            .setPositiveButton("Bloquear permanente", (d, w) -> {
                bloquearBtn.setEnabled(false);
                io.execute(() -> {
                    try {
                        Rest.ensureAnonymous(this);
                        int count = Rest.reportCounts(this)
                            .getOrDefault(chatId, 0);
                        if (count < 2) throw new Exception(
                            "Ainda não tem 2 denúncias (" + count + "/2).");
                        Rest.blockPermanently(this, chatId,
                            memberNumber, count);
                        ui.post(() -> {
                            if (!alive) return;
                            banned = true; reportCount = count;
                            atualizarModeracao();
                            Toast.makeText(this,
                                "Conta nº " + memberNumber
                                    + " bloqueada permanentemente.",
                                Toast.LENGTH_LONG).show();
                        });
                    } catch (Throwable t) {
                        ui.post(() -> {
                            if (!alive) return;
                            atualizarModeracao();
                            Toast.makeText(this, "Não bloqueou: "
                                + Rest.friendly(t),
                                Toast.LENGTH_LONG).show();
                        });
                    }
                });
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private void refresh() {
        if (loading || deleting) return;
        if (chatId.isEmpty()) { status.setText("Usuário sem código."); return; }
        loading = true;
        io.execute(() -> {
            boolean ok = false;
            try {
                Rest.ensureAnonymous(this);
                List<Rest.Msg> msgs = Rest.messages(this, chatId);
                ok = true;
                StringBuilder sb = new StringBuilder();
                long lastWhen = 0;
                for (Rest.Msg m : msgs) {
                    String name = "admin".equals(m.from) ? "Você (suporte)"
                        : (m.sender.isEmpty() ? userName : m.sender);
                    sb.append(name).append(":\n").append(m.text).append("\n\n");
                    if (m.when > lastWhen) lastWhen = m.when;
                }
                if (sb.length() == 0)
                    sb.append("Nenhuma mensagem ainda. Você pode mandar a primeira, "
                        + "por exemplo: “Surgiu uma atualização nova do Via Láxia!”");
                final String text = sb.toString();
                final long lw = lastWhen;
                ui.post(() -> {
                    if (!alive) return;
                    messages.setText(text);
                    ApoioApp.markSeen(this, chatId,
                        Math.max(lw, System.currentTimeMillis()));
                    scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
                });
            } catch (Throwable t) {
                ui.post(() -> { if (alive)
                    status.setText("Não carregou: " + Rest.friendly(t)); });
            }
            loading = false;
            // Conversa viva a cada 3s; falha de rede tenta em 1,5s.
            ui.postDelayed(() -> { if (alive && !deleting) refresh(); }, ok ? 3000 : 1500);
        });
    }

    private void send() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) { status.setText("Escreva a mensagem primeiro."); return; }
        status.setText("Enviando…");
        io.execute(() -> {
            try {
                Rest.ensureAnonymous(this);
                String warn = Rest.send(this, chatId, text);
                ui.post(() -> {
                    if (!alive) return;
                    input.setText("");
                    status.setText(warn.isEmpty()
                        ? "Resposta enviada! Já aparece no Via Láxia do usuário."
                        : warn);
                    refresh();
                });
            } catch (Throwable t) {
                ApoioApp.saveError(this, t);
                ui.post(() -> { if (alive) status.setText(
                    "Resposta NÃO enviada: " + Rest.friendly(t)); });
            }
        });
    }

    @Override protected void onDestroy() {
        alive = false;
        super.onDestroy();
    }
}
