package com.vialaxia.central;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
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

/** Conversa de suporte: lê e responde pelo Firebase, aparece no Via Láxia. */
public class ChatActivity extends Activity {
    private String chatId, userName;
    private TextView header, messages;
    private EditText input;
    private Button send;
    private ListenerRegistration reg;
    private ScrollView scroll;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { buildUi(); } catch (Throwable t) {
            CentralApp.saveError(this, t);
            TextView tv = new TextView(this);
            tv.setText("Central FIREBASE\n\nErro ao abrir a conversa: " + t.getMessage()
                + "\nVolte e tente de novo.");
            tv.setTextSize(18); tv.setPadding(40, 40, 40, 40);
            setContentView(tv);
        }
    }

    private void buildUi() {
        chatId = getIntent().getStringExtra("chatId");
        userName = getIntent().getStringExtra("userName");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(36, 36, 36, 36);
        root.setBackgroundColor(Color.rgb(8, 32, 92));
        header = new TextView(this);
        header.setText("Suporte — " + (userName == null ? "usuário" : userName));
        header.setTextSize(20); header.setTextColor(Color.WHITE);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(header);
        scroll = new ScrollView(this);
        messages = new TextView(this);
        messages.setTextSize(16); messages.setTextColor(Color.WHITE);
        scroll.addView(messages);
        root.addView(scroll, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        input = new EditText(this);
        input.setHint("Responder para o usuário…");
        input.setTextColor(Color.WHITE); input.setHintTextColor(Color.LTGRAY);
        bar.addView(input, new LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        send = new Button(this); send.setText("Enviar ➤");
        send.setOnClickListener(v -> reply());
        bar.addView(send);
        root.addView(bar);
        setContentView(root);
        listen();
    }

    private void listen() {
        if (!CentralApp.firebaseReady || chatId == null) {
            messages.setText("Firebase não configurado.");
            return;
        }
        try {
            reg = FirebaseFirestore.getInstance()
                .collection("support_chats").document(chatId)
                .collection("messages").orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(200)
                .addSnapshotListener((snap, err) -> { try {
                    if (err != null) {
                        messages.setText("O Firebase recusou a leitura: " + err.getMessage()
                            + "\nSe for permissão, falta supportAdmins/{seu UID}.");
                        return;
                    }
                    if (snap == null) return;
                    StringBuilder sb = new StringBuilder();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        String from = String.valueOf(d.get("from"));
                        String name = "admin".equals(from) ? "Você (suporte)"
                            : str(d, "senderName");
                        if (name.isEmpty() || "null".equals(name)) name = "Usuário";
                        sb.append(name).append(":\n").append(str(d, "text")).append("\n\n");
                    }
                    messages.setText(sb.length() == 0 ? "Nenhuma mensagem ainda." : sb.toString());
                    scroll.post(() -> { try { scroll.fullScroll(ScrollView.FOCUS_DOWN); }
                        catch (Throwable ignored) {} });
                    } catch (Throwable t) {
                        CentralApp.saveError(this, t);
                        try { messages.setText("Erro na conversa: " + t.getMessage()); }
                        catch (Throwable ignored) {}
                    }
                });
        } catch (Throwable t) {
            messages.setText("Erro ao abrir a conversa: " + t.getMessage());
        }
    }

    private static String str(DocumentSnapshot d, String k) {
        Object v = d.get(k);
        return v == null ? "" : String.valueOf(v);
    }

    private void reply() {
        String text = input.getText().toString().trim();
        if (text.isEmpty() || chatId == null) return;
        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            Map<String, Object> m = new HashMap<>();
            m.put("from", "admin");
            m.put("senderName", "Marco (suporte)");
            m.put("text", text);
            m.put("createdAt", FieldValue.serverTimestamp());
            Map<String, Object> upd = new HashMap<>();
            upd.put("lastMessage", text);
            upd.put("updatedAt", FieldValue.serverTimestamp());
            upd.put("status", "open");
            WriteBatch batch = db.batch();
            batch.set(db.collection("support_chats").document(chatId)
                .collection("messages").document(), m);
            batch.update(db.collection("support_chats").document(chatId), upd);
            send.setEnabled(false);
            batch.commit()
                .addOnSuccessListener(r -> { send.setEnabled(true); input.setText(""); })
                .addOnFailureListener(e -> {
                    send.setEnabled(true);
                    Toast.makeText(this, "Resposta NÃO enviada: " + e.getMessage()
                        + "\nSe for permissão, falta supportAdmins/{seu UID} no Firebase.",
                        Toast.LENGTH_LONG).show();
                });
        } catch (Throwable t) {
            send.setEnabled(true);
            Toast.makeText(this, "Erro ao responder: " + t.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onDestroy() {
        try { if (reg != null) reg.remove(); } catch (Throwable ignored) {}
        try { super.onDestroy(); } catch (Throwable ignored) {}
    }
}
