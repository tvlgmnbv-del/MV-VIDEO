package com.vialaxia.apoio;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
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

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);
    }

    @Override protected void onResume() {
        super.onResume();
        if (ApoioApp.unlocked) refresh();
    }

    private void refresh() {
        if (loading) return;
        if (!Rest.loggedIn(this)) {
            status.setText("Você não está logado. Volte, entre com e-mail e senha, "
                + "depois toque no +.");
            return;
        }
        loading = true;
        io.execute(() -> {
            String chatsErr = "", usersErr = "";
            List<Rest.Doc> chats = null, users = null;
            try { chats = Rest.chats(this); }
            catch (Throwable t) { chatsErr = Rest.friendly(t); }
            try { users = Rest.users(this); }
            catch (Throwable t) { usersErr = Rest.friendly(t); }
            final List<Rest.Doc> fc = chats, fu = users;
            final String ce = chatsErr, ue = usersErr;
            loading = false;
            ui.post(() -> { if (alive) render(fc, fu, ce, ue); });
            // Lista viva a cada 5s; se falhou a rede, tenta em 2s.
            long espera = (fc == null && fu == null) ? 2000 : 5000;
            ui.postDelayed(() -> { if (alive) refresh(); }, espera);
        });
    }

    private void render(List<Rest.Doc> chats, List<Rest.Doc> users,
                        String chatsErr, String usersErr) {
        list.removeAllViews();
        Map<String, Rest.Doc> byId = new LinkedHashMap<>();
        if (chats != null) for (Rest.Doc d : chats) byId.put(d.id, d);
        if (users != null) for (Rest.Doc u : users) {
            Rest.Doc cur = byId.get(u.id);
            if (cur == null) byId.put(u.id, u);
            else {
                if (cur.email.isEmpty()) cur.email = u.email;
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
            boolean novo = d.updated > ApoioApp.seenAt(this, d.id)
                && !d.last.isEmpty();
            StringBuilder label = new StringBuilder();
            if (novo) label.append("● ");
            label.append(d.name);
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
                startActivity(i);
            });
            list.addView(b, Ui.lp());
        }
    }

    @Override protected void onDestroy() {
        alive = false;
        super.onDestroy();
    }
}
