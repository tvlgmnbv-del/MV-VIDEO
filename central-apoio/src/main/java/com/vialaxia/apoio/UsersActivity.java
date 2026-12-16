package com.vialaxia.apoio;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tela do "+": todos os usuários do Via Láxia vídeos.
 * Quem mandou mensagem nova ganha um pontinho verde no nome/e-mail.
 * Tocando num usuário, abre a conversa dele.
 */
public class UsersActivity extends Activity {
    private TextView status;
    private LinearLayout listBox;
    private ListenerRegistration chatsReg, usersReg;
    private final Map<String, DocumentSnapshot> chats = new LinkedHashMap<>();
    private final Map<String, DocumentSnapshot> users = new LinkedHashMap<>();
    private String chatsError = "", usersError = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { buildUi(); listen(); }
        catch (Throwable t) {
            ApoioApp.saveError(this, t);
            TextView tv = new TextView(this);
            tv.setText("Apoio FIREBASE\n\nErro ao abrir os usuários: " + t.getMessage()
                + "\nVolte e toque no + de novo.");
            tv.setTextSize(18); tv.setPadding(48, 48, 48, 48);
            setContentView(tv);
        }
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(36, 48, 36, 36);
        root.setBackgroundColor(Color.rgb(24, 10, 38));
        TextView title = new TextView(this);
        title.setText("Usuários do Via Láxia");
        title.setTextSize(26); title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        status = new TextView(this);
        status.setText("Carregando do Firebase… Pontinho verde = mensagem nova. "
            + "Toque num usuário para conversar.");
        status.setTextSize(15); status.setTextColor(Color.rgb(200, 225, 255));
        status.setPadding(0, 12, 0, 20);
        root.addView(status);
        ScrollView scroll = new ScrollView(this);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listBox);
        root.addView(scroll, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private void listen() {
        FirebaseUser u = ApoioApp.firebaseReady
            ? FirebaseAuth.getInstance().getCurrentUser() : null;
        if (u == null) {
            status.setText("Você não está logado. Volte, entre com e-mail e senha, "
                + "depois toque no +.");
            return;
        }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        try {
            chatsReg = db.collection("support_chats")
                .orderBy("updatedAt", Query.Direction.DESCENDING).limit(100)
                .addSnapshotListener((snap, err) -> safe(() -> {
                    if (err != null) {
                        chatsError = "O Firebase recusou as conversas: " + err.getMessage()
                            + "\nProvavelmente falta o documento supportAdmins/" + u.getUid()
                            + " no Firebase.";
                        render(); return;
                    }
                    chatsError = "";
                    chats.clear();
                    if (snap != null)
                        for (DocumentSnapshot d : snap.getDocuments())
                            chats.put(d.getId(), d);
                    render();
                }));
        } catch (Throwable t) { chatsError = String.valueOf(t.getMessage()); render(); }
        try {
            usersReg = db.collection("users").limit(100)
                .addSnapshotListener((snap, err) -> safe(() -> {
                    if (err != null) {
                        usersError = "Lista geral de usuários não liberada pelas regras ("
                            + err.getMessage() + "). Quem já chamou no suporte aparece acima.";
                        render(); return;
                    }
                    usersError = "";
                    users.clear();
                    if (snap != null)
                        for (DocumentSnapshot d : snap.getDocuments())
                            users.put(d.getId(), d);
                    render();
                }));
        } catch (Throwable t) { usersError = String.valueOf(t.getMessage()); render(); }
    }

    private interface SafeRun { void run() throws Throwable; }
    private void safe(SafeRun r) {
        try { r.run(); } catch (Throwable t) {
            ApoioApp.saveError(this, t);
            try { status.setText("Erro: " + t.getMessage()); } catch (Throwable ignored) {}
        }
    }

    private static String s(DocumentSnapshot d, String... keys) {
        for (String k : keys) {
            Object v = d.get(k);
            if (v != null && !String.valueOf(v).isEmpty()
                    && !"null".equals(String.valueOf(v))) return String.valueOf(v);
        }
        return "";
    }

    private static long millis(Object v) {
        if (v instanceof Timestamp) return ((Timestamp) v).toDate().getTime();
        if (v instanceof Date) return ((Date) v).getTime();
        if (v instanceof Number) return ((Number) v).longValue();
        return 0L;
    }

    private void render() {
        listBox.removeAllViews();
        int green = 0;
        List<String> ids = new ArrayList<>(chats.keySet());
        for (String id : users.keySet()) if (!chats.containsKey(id)) ids.add(id);
        if (ids.isEmpty()) {
            listBox.addView(row(false, "Nenhum usuário ainda",
                "Quando alguém usar o Via Láxia e chamar no suporte, aparece aqui.", null));
        }
        for (String id : ids) {
            DocumentSnapshot chat = chats.get(id);
            DocumentSnapshot user = users.get(id);
            String name = chat != null ? s(chat, "userName", "name") : "";
            if (name.isEmpty() && user != null)
                name = s(user, "name", "displayName", "fullName", "username");
            if (name.isEmpty()) name = "Usuário do Via Láxia";
            String email = chat != null ? s(chat, "userEmail", "email") : "";
            if (email.isEmpty() && user != null) email = s(user, "email");
            String last = chat != null ? s(chat, "lastMessage") : "";
            long updated = chat != null ? millis(chat.get("updatedAt")) : 0L;
            boolean dot = chat != null && !last.isEmpty()
                && updated > ApoioApp.seenAt(this, id);
            if (dot) green++;
            final String fId = id, fName = name, fEmail = email;
            String sub = (email.isEmpty() ? "" : email + "\n")
                + (last.isEmpty() ? "Toque para conversar" : last);
            listBox.addView(row(dot, name, sub, v -> safe(() -> {
                Intent i = new Intent(this, ChatActivity.class);
                i.putExtra("chatId", fId);
                i.putExtra("userName", fName);
                i.putExtra("userEmail", fEmail);
                startActivity(i);
            })));
        }
        StringBuilder sb = new StringBuilder();
        sb.append(ids.size()).append(" usuário(s)");
        if (green > 0) sb.append(" • ").append(green)
            .append(" com mensagem nova (pontinho verde)");
        sb.append(". Toque num usuário para conversar.");
        if (!chatsError.isEmpty()) sb.append("\n\n").append(chatsError);
        if (!usersError.isEmpty()) sb.append("\n\n").append(usersError);
        status.setText(sb.toString());
    }

    private LinearLayout row(boolean dot, String name, String sub,
                             android.view.View.OnClickListener click) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(24, 24, 24, 24);
        r.setBackgroundColor(Color.rgb(58, 32, 86));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.setMargins(0, 8, 0, 8);
        r.setLayoutParams(p);
        TextView dotView = new TextView(this);
        dotView.setText("●");
        dotView.setTextSize(22);
        dotView.setTextColor(dot ? Color.rgb(40, 230, 90) : Color.TRANSPARENT);
        dotView.setPadding(0, 0, 20, 0);
        r.addView(dotView);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView n = new TextView(this);
        n.setText(name); n.setTextSize(19); n.setTextColor(Color.WHITE);
        n.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(n);
        TextView s2 = new TextView(this);
        s2.setText(sub); s2.setTextSize(15);
        s2.setTextColor(Color.rgb(200, 225, 255));
        texts.addView(s2);
        r.addView(texts, new LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (click != null) r.setOnClickListener(click);
        return r;
    }

    @Override protected void onResume() {
        super.onResume();
        try { render(); } catch (Throwable ignored) {}
    }

    @Override protected void onDestroy() {
        try { if (chatsReg != null) chatsReg.remove(); } catch (Throwable ignored) {}
        try { if (usersReg != null) usersReg.remove(); } catch (Throwable ignored) {}
        try { super.onDestroy(); } catch (Throwable ignored) {}
    }
}
