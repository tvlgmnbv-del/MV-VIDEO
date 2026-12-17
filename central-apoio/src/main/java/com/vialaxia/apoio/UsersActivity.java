package com.vialaxia.apoio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.text.InputType;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.view.ViewGroup;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lista de usuários do Via Láxia; pontinho verde = mensagem nova. */
public class UsersActivity extends Activity {
    private LinearLayout list;
    private TextView status;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean alive = true;
    private boolean loading = false;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // Sem o código de segurança nesta abertura, volta para a tela inicial.
        if (!ApoioApp.unlocked) { finish(); return; }
        try { build(); refresh(); }
        catch (Throwable t) {
            ApoioApp.saveError(this, t);
            TextView tv = new TextView(this);
            tv.setText("Erro: " + t.getMessage());
            tv.setTextColor(Color.WHITE); tv.setPadding(48, 96, 48, 48);
            setContentView(tv);
        }
    }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.bg(root);
        root.setPadding(0, 40, 0, 40);
        scroll.addView(root);
        Ui.insets(scroll);
        scroll.setBackgroundColor(Ui.FUNDO);
        setContentView(scroll);

        TextView titulo = Ui.label(this, "Usuários do Via Láxia", 26, Color.WHITE);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(titulo, Ui.lp());
        status = Ui.label(this,
            "Carregando do Firebase… Pontinho verde = mensagem nova.",
            15, Color.rgb(200, 225, 255));
        root.addView(status, Ui.lp());

        Button atualizar = Ui.button(this, "Atualizar agora");
        atualizar.setOnClickListener(v -> refresh());
        root.addView(atualizar, Ui.lp());

        // 3.5.1: localizar pelo número único informado na reclamação.
        EditText buscaNumero = new EditText(this);
        buscaNumero.setHint("Buscar pelo número do usuário (ex.: 3)");
        buscaNumero.setInputType(InputType.TYPE_CLASS_NUMBER);
        buscaNumero.setTextColor(Color.WHITE);
        buscaNumero.setHintTextColor(Color.LTGRAY);
        root.addView(buscaNumero, Ui.lp());
        Button buscar = Ui.button(this, "🔎 Localizar pelo número");
        buscar.setOnClickListener(v -> {
            String texto = buscaNumero.getText().toString().trim();
            if (texto.isEmpty()) return;
            status.setText("Procurando o nº " + texto + "…");
            io.execute(() -> {
                try {
                    Rest.ensureAnonymous(this);
                    long numero = Long.parseLong(texto);
                    Rest.Doc achado = Rest.findByMemberNumber(this, numero);
                    if (achado != null) {
                        achado.reportCount = Rest.reportCounts(this)
                            .getOrDefault(achado.id, 0);
                        achado.banned = Rest.isBanned(this, achado.id);
                    }
                    ui.post(() -> {
                        if (!alive) return;
                        if (achado == null) {
                            status.setText("Nenhum usuário com o nº "
                                + numero + " ainda.");
                            return;
                        }
                        Intent i = new Intent(this, ChatActivity.class);
                        i.putExtra("chatId", achado.id);
                        i.putExtra("userName", achado.name);
                        i.putExtra("memberNumber", achado.memberNumber);
                        i.putExtra("reportCount", achado.reportCount);
                        i.putExtra("banned", achado.banned);
                        startActivity(i);
                    });
                } catch (Throwable t) {
                    ui.post(() -> { if (alive) status.setText(
                        "Não deu para localizar: " + Rest.friendly(t)); });
                }
            });
        });
        root.addView(buscar, Ui.lp());

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);
    }

    @Override protected void onResume() {
        super.onResume();
        Notify.limparBolinha(this);
        if (ApoioApp.unlocked) refresh();
    }

    private void refresh() {
        if (loading) return;
        loading = true;
        io.execute(() -> {
            String chatsErr = "", usersErr = "";
            List<Rest.Doc> chats = null, users = null;
            java.util.Map<String, Integer> denuncias =
                new java.util.HashMap<>();
            try { Rest.ensureAnonymous(this); chats = Rest.chats(this); }
            catch (Throwable t) { chatsErr = Rest.friendly(t); }
            try { users = Rest.users(this); }
            catch (Throwable t) { usersErr = Rest.friendly(t); }
            denuncias = Rest.reportCounts(this);
            final List<Rest.Doc> fc = chats, fu = users;
            final java.util.Map<String, Integer> fd = denuncias;
            final String ce = chatsErr, ue = usersErr;
            loading = false;
            ui.post(() -> { if (alive) render(fc, fu, ce, ue, fd); });
            // Lista viva a cada 5s; se falhou a rede, tenta em 2s.
            long espera = (fc == null && fu == null) ? 2000 : 5000;
            ui.postDelayed(() -> { if (alive) refresh(); }, espera);
        });
    }

    private void render(List<Rest.Doc> chats, List<Rest.Doc> users,
                        String chatsErr, String usersErr,
                        java.util.Map<String, Integer> denuncias) {
        list.removeAllViews();
        Map<String, Rest.Doc> byId = new LinkedHashMap<>();
        if (chats != null) for (Rest.Doc d : chats) byId.put(d.id, d);
        if (users != null) for (Rest.Doc u : users) {
            Rest.Doc cur = byId.get(u.id);
            if (cur == null) byId.put(u.id, u);
            else {
                if (cur.email.isEmpty()) cur.email = u.email;
                if (cur.memberNumber == 0) cur.memberNumber = u.memberNumber;
                if (cur.username.isEmpty()) cur.username = u.username;
                if ("Usuário do Via Láxia".equals(cur.name)
                        && !"Usuário".equals(u.name)) cur.name = u.name;
            }
        }
        StringBuilder sb = new StringBuilder();
        if (!chatsErr.isEmpty())
            sb.append("Conversas não abriram: ").append(chatsErr).append("\n");
        if (!usersErr.isEmpty())
            sb.append("Lista geral de usuários: ").append(usersErr).append("\n");
        if (byId.isEmpty() && sb.length() == 0)
            sb.append("Nenhum usuário ainda. Quando alguém entrar no Via Láxia "
                + "ou chamar no suporte, aparece aqui.");
        if (sb.length() == 0)
            sb.append(byId.size()).append(" usuário(s). Toque num nome para "
                + "abrir a conversa individual dele.");
        status.setText(sb.toString().trim());

        for (Rest.Doc d : byId.values()) {
            long ocultada = ApoioApp.hiddenAt(this, d.id);
            if (ocultada > 0 && d.updated <= ocultada) continue;
            boolean novo = d.updated > ApoioApp.seenAt(this, d.id)
                && !d.last.isEmpty();
            d.reportCount = denuncias.getOrDefault(d.id, 0);
            StringBuilder label = new StringBuilder();
            if (novo) label.append("● ");
            label.append(d.name);
            if (d.memberNumber > 0)
                label.append("  ·  nº ").append(d.memberNumber);
            if (!d.username.isEmpty())
                label.append("\n@").append(d.username);
            if (d.reportCount > 0)
                label.append("\n🚩 ").append(d.reportCount)
                    .append(d.reportCount == 1
                        ? " denúncia" : " denúncias");
            if (!d.email.isEmpty()) label.append("\n").append(d.email);
            if (!d.last.isEmpty()) label.append("\n“").append(d.last).append("”");
            Button b = Ui.button(this, label.toString());
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            if (novo) b.setTextColor(Color.rgb(140, 255, 170));
            final Rest.Doc doc = d;
            b.setOnClickListener(v -> {
                ApoioApp.markSeen(this, doc.id,
                    Math.max(doc.updated, System.currentTimeMillis()));
                Intent i = new Intent(this, ChatActivity.class);
                i.putExtra("chatId", doc.id);
                i.putExtra("userName", doc.name);
                i.putExtra("memberNumber", doc.memberNumber);
                i.putExtra("reportCount", doc.reportCount);
                startActivity(i);
            });
            LinearLayout linha = new LinearLayout(this);
            linha.setOrientation(LinearLayout.HORIZONTAL);
            linha.setGravity(Gravity.CENTER_VERTICAL);
            linha.addView(b, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            // Lixeira por usuário: apaga a conversa para não acumular.
            Button lixeira = new Button(this);
            lixeira.setText("🗑");
            lixeira.setTextSize(22);
            lixeira.setContentDescription("Apagar conversa de " + doc.name);
            lixeira.setBackgroundColor(Color.TRANSPARENT);
            lixeira.setOnClickListener(v -> confirmarApagar(doc));
            linha.addView(lixeira, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
            list.addView(linha, Ui.lp());
        }
    }

    private void confirmarApagar(Rest.Doc doc) {
        new AlertDialog.Builder(this)
            .setTitle("Apagar conversa?")
            .setMessage("Apaga a conversa com " + doc.name
                + " e todas as mensagens dela, para não acumular. "
                + "Não dá para desfazer.")
            .setPositiveButton("Apagar", (d, w) -> apagar(doc))
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private void apagar(Rest.Doc doc) {
        status.setText("Apagando conversa de " + doc.name + "…");
        io.execute(() -> {
            String aviso;
            try {
                Rest.ensureAnonymous(this);
                Rest.deleteChat(this, doc.id);
                aviso = "Conversa apagada.";
            } catch (Throwable t) {
                ApoioApp.hideChat(this, doc.id);
                aviso = "Conversa removida deste aparelho.";
            }
            ApoioApp.hideChat(this, doc.id);
            final String a = aviso;
            ui.post(() -> {
                if (!alive) return;
                Toast.makeText(this, a, Toast.LENGTH_LONG).show();
                refresh();
            });
        });
    }

    @Override protected void onDestroy() {
        alive = false;
        super.onDestroy();
    }
}
