package com.vialaxia.apoio;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Conversa individual de um usuário, teclado embaixo. */
public class ChatActivity extends Activity {
    private String chatId = "", userName = "Usuário";
    private TextView messages, status;
    private EditText input;
    private ScrollView scroll;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean alive = true;
    private boolean loading = false;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // Sem o código de segurança nesta abertura, volta para a tela inicial.
        if (!ApoioApp.unlocked) { finish(); return; }
        try {
            chatId = getIntent().getStringExtra("chatId");
            if (chatId == null) chatId = "";
            String n = getIntent().getStringExtra("userName");
            if (n != null && !n.isEmpty()) userName = n;
            build();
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

        TextView titulo = Ui.label(this, userName, 24, Color.WHITE);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(titulo, Ui.lp());
        status = Ui.label(this, "Conversa individual — só você e este usuário.",
            14, Color.rgb(255, 220, 120));
        root.addView(status, Ui.lp());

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
        bottom.setPadding(24, 8, 24, 8);
        input = new EditText(this);
        input.setHint("Escreva sua resposta…");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.LTGRAY);
        input.setBackgroundColor(Color.argb(200, 30, 20, 55));
        input.setPadding(28, 26, 28, 26);
        bottom.addView(input, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button enviar = Ui.button(this, "Enviar");
        enviar.setOnClickListener(v -> send());
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.setMargins(16, 0, 0, 0);
        bottom.addView(enviar, ep);
        root.addView(bottom);
    }

    @Override protected void onResume() {
        super.onResume();
        if (ApoioApp.unlocked) refresh();
    }

    private void refresh() {
        if (loading) return;
        if (chatId.isEmpty()) { status.setText("Usuário sem código."); return; }
        loading = true;
        io.execute(() -> {
            boolean ok = false;
            try {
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
            ui.postDelayed(() -> { if (alive) refresh(); }, ok ? 3000 : 1500);
        });
    }

    private void send() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) { status.setText("Escreva a mensagem primeiro."); return; }
        if (!Rest.loggedIn(this)) {
            status.setText("Você não está logado. Volte e entre de novo.");
            return;
        }
        status.setText("Enviando…");
        io.execute(() -> {
            try {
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
