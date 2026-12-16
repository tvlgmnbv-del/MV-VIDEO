package com.vialaxia.central;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Caixa de suporte: uma conversa com um usuário do Via Láxia.
 *
 * As mensagens chegam aqui porque o usuário mandou mensagem no botão
 * "Suporte ao cliente" do Via Láxia (ver
 * VIA_LAXIA_SUPPORT_WIRING.md). Cada mensagem do usuário fica em
 * support_chats/{chatId}/messages, com nome e e-mail de quem mandou.
 * O Marco responde por aqui; a resposta volta para o Via Láxia, que
 * lê a mesma coleção. É para não ficar mandando mensagem para o Muse
 * 24 horas: o atendimento é direto Marco <-> usuário, pela central.
 */
public class SupportChatActivity extends Activity {
    private String chatId;
    private String userName = "";
    private String userEmail = "";
    private String userPhone = "";
    private String userFacebook = "";
    private String userInstagram = "";
    private ArrayAdapter<String> adapter;
    private final List<String> lines = new ArrayList<>();
    private ListenerRegistration reg;
    private TextView header;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        chatId = getIntent().getStringExtra("chatId");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0B1E3A"));
        root.setPadding(24, 24, 24, 24);

        header = new TextView(this);
        header.setTextColor(Color.WHITE);
        header.setTextSize(18);
        root.addView(header);

        ListView list = new ListView(this);
        list.setBackgroundColor(Color.WHITE);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, lines);
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        EditText input = new EditText(this);
        input.setHint("Responder ao usuário...");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY);
        row.addView(input, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button send = new Button(this);
        send.setText("Enviar");
        row.addView(send);
        root.addView(row);

        Button helpBtn = new Button(this);
        helpBtn.setText("Ajuda remota (ver tela do usuário)");
        helpBtn.setOnClickListener(v -> {
            Intent i = new Intent(this, RemoteHelpActivity.class);
            i.putExtra("chatId", chatId);
            startActivity(i);
        });
        root.addView(helpBtn);

        // Conectores: falar com o usuário por outro aplicativo.
        // Cada botão abre o app correspondente (ou o link da conversa).
        // Microfone e tela só com a permissão do usuário na hora, nunca
        // automático sem permissão — estes botões só abrem a conversa.
        TextView connectorsLabel = new TextView(this);
        connectorsLabel.setText("Falar com o usuário por outro aplicativo:");
        connectorsLabel.setTextColor(Color.WHITE);
        root.addView(connectorsLabel);
        LinearLayout connectors = new LinearLayout(this);
        connectors.setOrientation(LinearLayout.HORIZONTAL);
        Button waBtn = new Button(this);
        waBtn.setText("WhatsApp");
        waBtn.setOnClickListener(v -> ContactConnectors.openWhatsApp(
                this, userPhone, "Olá, aqui é o suporte do Via Láxia."));
        Button fbBtn = new Button(this);
        fbBtn.setText("Facebook");
        fbBtn.setOnClickListener(v -> ContactConnectors.openFacebook(
                this, userFacebook, userName));
        Button igBtn = new Button(this);
        igBtn.setText("Instagram");
        igBtn.setOnClickListener(v -> ContactConnectors.openInstagram(
                this, userInstagram, userName));
        Button tgBtn = new Button(this);
        tgBtn.setText("Telegram");
        tgBtn.setOnClickListener(v -> ContactConnectors.openTelegram(this, ""));
        connectors.addView(waBtn);
        connectors.addView(fbBtn);
        connectors.addView(igBtn);
        connectors.addView(tgBtn);
        root.addView(connectors);

        send.setOnClickListener(v -> {
            try {
                String text = input.getText().toString().trim();
                if (text.isEmpty()) return;
                if (!CentralApp.isFirebaseReady() || chatId == null) {
                    Toast.makeText(this, "Firebase não configurado — resposta não enviada.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                Map<String, Object> m = new HashMap<>();
                m.put("from", "admin");
                m.put("senderName", "Marco (suporte)");
                m.put("text", text);
                m.put("createdAt", FieldValue.serverTimestamp());
                FirebaseFirestore db = FirebaseFirestore.getInstance();
                com.google.firebase.firestore.DocumentReference chatRef =
                        db.collection("support_chats").document(chatId);
                com.google.firebase.firestore.WriteBatch batch = db.batch();
                batch.set(chatRef.collection("messages").document(), m);
                Map<String, Object> upd = new HashMap<>();
                upd.put("lastMessage", text);
                upd.put("updatedAt", FieldValue.serverTimestamp());
                upd.put("status", "open");
                batch.update(chatRef, upd);
                send.setEnabled(false);
                batch.commit()
                        .addOnSuccessListener(r -> {
                            send.setEnabled(true);
                            input.setText("");
                        })
                        .addOnFailureListener(e -> {
                            send.setEnabled(true);
                            header.setText("Resposta NÃO enviada: " + e.getMessage()
                                    + "\nSe for permissão, falta supportAdmins/{seu UID} no Firebase.");
                            Toast.makeText(this, "Resposta não enviada: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        });
            } catch (Throwable t) {
                send.setEnabled(true);
                Toast.makeText(this, "Erro ao responder: " + t.getMessage(),
                        Toast.LENGTH_LONG).show();
            }
        });

        setContentView(root);
        if (!CentralApp.isFirebaseReady()) {
            header.setText("Firebase não configurado.");
            return;
        }
        FirebaseFirestore db;
        try {
            db = FirebaseFirestore.getInstance();
        } catch (Throwable t) {
            header.setText("Erro ao ligar no Firebase: " + t.getMessage());
            return;
        }
        db.collection("support_chats").document(chatId).get()
                .addOnSuccessListener(d -> {
                    userName = str(d, "userName");
                    userEmail = str(d, "userEmail");
                    userPhone = str(d, "userPhone");
                    userFacebook = str(d, "userFacebook");
                    userInstagram = str(d, "userInstagram");
                    header.setText(userName + " — " + userEmail);
                });
        reg = db.collection("support_chats").document(chatId)
                .collection("messages").orderBy("createdAt", Query.Direction.ASCENDING)
                .addSnapshotListener((snap, err) -> {
                    if (err != null) {
                        header.setText("O Firebase recusou ler esta conversa: "
                                + err.getMessage());
                        return;
                    }
                    if (snap == null) return;
                    lines.clear();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        lines.add(("admin".equals(str(d, "from")) ? "Você: " : str(d, "senderName") + ": ")
                                + str(d, "text"));
                    }
                    adapter.notifyDataSetChanged();
                });
    }

    private String str(DocumentSnapshot d, String f) {
        Object v = d.get(f);
        return v == null ? "" : String.valueOf(v);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (reg != null) reg.remove();
    }
}
