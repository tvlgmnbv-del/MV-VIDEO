package com.vialaxia.apoio;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.Map;

/**
 * Conversa com um usuário do Via Láxia: histórico em tempo real e,
 * embaixo, o campo com teclado para o Marco responder.
 */
public class ChatActivity extends Activity {
    private String chatId, userName, userEmail;
    private TextView messages, status;
    private EditText input;
    private Button send;
    private ListenerRegistration reg;
    private ScrollView scroll;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { buildUi(); }
        catch (Throwable t) {
            ApoioApp.saveError(this, t);
            TextView tv = new TextView(this);
            tv.setText("Apoio FIREBASE\n\nErro ao abrir a conversa: " + t.getMessage()
                + "\nVolte e toque no usuário de novo.");
            tv.setTextSize(18); tv.setPadding(48, 48, 48, 48);
            setContentView(tv);
        }
    }

    private void buildUi() {
        chatId = getIntent().getStringExtra("chatId");
        userName = getIntent().getStringExtra("userName");
        userEmail = getIntent().getStringExtra("userEmail");
        if (chatId != null) ApoioApp.markSeen(this, chatId);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(36, 48, 36, 36);
        root.setBackgroundColor(Color.rgb(24, 10, 38));
        TextView header = new TextView(this);
        header.setText(userName == null || userName.isEmpty()
            ? "Usuário do Via Láxia" : userName);
        header.setTextSize(24); header.setTextColor(Color.WHITE);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(header);
        if (userEmail != null && !userEmail.isEmpty()) {
            TextView em = new TextView(this);
            em.setText(userEmail);
            em.setTextSize(15); em.setTextColor(Color.rgb(200, 225, 255));
            root.addView(em);
        }
        status = new TextView(this);
        status.setTextSize(14); status.setTextColor(Color.rgb(255, 220, 120));
        root.addView(status);

        scroll = new ScrollView(this);
        messages = new TextView(this);
        messages.setTextSize(17); messages.setTextColor(Color.WHITE);
        messages.setPadding(8, 24, 8, 24);
        scroll.addView(messages);
        root.addView(scroll, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // Embaixo: campo de texto (teclado) + botão enviar.
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        input = new EditText(this);
        input.setHint("Responder para o usuário…");
        input.setTextSize(18);
        input.setTextColor(Color.WHITE); input.setHintTextColor(Color.LTGRAY);
        bar.addView(input, new LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        send = new Button(this);
        send.setText("Enviar ➤");
        send.setTextSize(18);
        send.setOnClickListener(v -> safe(this::reply));
        bar.addView(send);
        root.addView(bar);
        setContentView(root);
        listen();
    }

    private interface SafeRun { void run() throws Throwable; }
    private void safe(SafeRun r) {
        try { r.run(); } catch (Throwable t) {
            ApoioApp.saveError(this, t);
            try { status.setText("Erro: " + t.getMessage()); } catch (Throwable ignored) {}
            try { Toast.makeText(this, "Erro: " + t.getMessage(),
                Toast.LENGTH_LONG).show(); } catch (Throwable ignored) {}
        }
    }

    private void listen() {
        if (!ApoioApp.firebaseReady || chatId == null) {
            messages.setText("Firebase não configurado.");
            return;
        }
        try {
            reg = FirebaseFirestore.getInstance()
                .collection("support_chats").document(chatId)
                .collection("messages").orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(200)
                .addSnapshotListener((snap, err) -> safe(() -> {
                    if (err != null) {
                        messages.setText("O Firebase recusou a leitura: " + err.getMessage()
                            + "\nSe for permissão, falta supportAdmins/{seu UID} no Firebase.");
                        return;
                    }
                    if (snap == null) return;
                    ApoioApp.markSeen(this, chatId);
                    StringBuilder sb = new StringBuilder();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        String from = str(d, "from");
                        String name = "admin".equals(from) ? "Você (suporte)"
                            : str(d, "senderName");
                        if (name.isEmpty()) name = "Usuário";
                        sb.append(name).append(":\n").append(str(d, "text"))
                            .append("\n\n");
                    }
                    messages.setText(sb.length() == 0
                        ? "Nenhuma mensagem ainda. Escreva embaixo e toque em Enviar."
                        : sb.toString());
                    scroll.post(() -> { try { scroll.fullScroll(ScrollView.FOCUS_DOWN); }
                        catch (Throwable ignored) {} });
                }));
        } catch (Throwable t) {
            messages.setText("Erro ao abrir a conversa: " + t.getMessage());
        }
    }

    private static String str(DocumentSnapshot d, String k) {
        Object v = d.get(k);
        return v == null ? "" : String.valueOf(v);
    }

    private void reply() {
        final String text = input.getText().toString().trim();
        if (text.isEmpty() || chatId == null) return;
        if (!ApoioApp.firebaseReady) {
            status.setText("Firebase não ligou: " + ApoioApp.firebaseError);
            return;
        }
        send.setEnabled(false);
        status.setText("Enviando…");
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        // Se a conversa já existe, atualiza também o resumo (lastMessage).
        // Se ainda não existe (usuário nunca chamou), grava só a mensagem,
        // porque as regras não deixam o admin criar a conversa pelo usuário.
        db.collection("support_chats").document(chatId).get()
            .addOnSuccessListener(doc -> safe(() -> sendNow(db, text, doc.exists())))
            .addOnFailureListener(e -> safe(() -> sendNow(db, text, false)));
    }

    private void sendNow(FirebaseFirestore db, String text, boolean chatExists) {
        Map<String, Object> m = new HashMap<>();
        m.put("from", "admin");
        m.put("senderName", "Marco (suporte)");
        m.put("text", text);
        m.put("createdAt", FieldValue.serverTimestamp());
        WriteBatch batch = db.batch();
        batch.set(db.collection("support_chats").document(chatId)
            .collection("messages").document(), m);
        if (chatExists) {
            Map<String, Object> upd = new HashMap<>();
            upd.put("lastMessage", text);
            upd.put("updatedAt", FieldValue.serverTimestamp());
            upd.put("status", "open");
            batch.update(db.collection("support_chats").document(chatId), upd);
        }
        batch.commit()
            .addOnSuccessListener(r -> safe(() -> {
                send.setEnabled(true);
                input.setText("");
                ApoioApp.markSeen(this, chatId);
                status.setText("Resposta enviada! Já aparece no Via Láxia do usuário.");
            }))
            .addOnFailureListener(e -> safe(() -> {
                send.setEnabled(true);
                status.setText("Resposta NÃO enviada: " + e.getMessage()
                    + "\nSe for permissão, falta supportAdmins/{seu UID} no Firebase. "
                    + "Seu texto continua no campo, é só tentar de novo.");
                Toast.makeText(this, "Não enviou: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
            }));
    }

    @Override protected void onPause() {
        if (chatId != null) ApoioApp.markSeen(this, chatId);
        try { super.onPause(); } catch (Throwable ignored) {}
    }

    @Override protected void onDestroy() {
        try { if (reg != null) reg.remove(); } catch (Throwable ignored) {}
        try { super.onDestroy(); } catch (Throwable ignored) {}
    }
}
