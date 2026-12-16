package com.vialaxia.central;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.messaging.FirebaseMessaging;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tela principal da central: duas listas, sem vídeos.
 *
 * - "Entradas e saídas": coleção admin_events (tipo entered/left/linked),
 *   com nome, e-mail e hora. Criada pelas Cloud Functions em
 *   functions/central.js quando um usuário entra/sai/vincula a conta.
 * - "Suporte": coleção support_chats — cada conversa é um usuário do
 *   Via Láxia que mandou mensagem no botão "Suporte ao cliente".
 *   Tocar numa conversa abre SupportChatActivity, onde o Marco responde.
 *
 * Se o Firebase não estiver configurado, a tela mostra o que falta
 * configurar, em vez de inventar dados.
 */
public class MainActivity extends Activity {
    private ArrayAdapter<String> eventsAdapter;
    private ArrayAdapter<String> chatsAdapter;
    private final List<String> eventLines = new ArrayList<>();
    private final List<String> chatLines = new ArrayList<>();
    private final List<String> chatIds = new ArrayList<>();
    private final List<String> eventIds = new ArrayList<>();
    private ListenerRegistration eventsReg;
    private ListenerRegistration chatsReg;
    private TextView statusView;
    private ListView listView;
    private boolean showingSupport = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0B1E3A"));
        root.setPadding(24, 24, 24, 24);

        TextView title = new TextView(this);
        title.setText("Central");
        title.setTextSize(26);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        // Setinha de atualização — só ela, simples como o Marco pediu:
        // azul normal; clicou: se tiver atualização fica VERDE e já
        // atualiza logo (abre o download do APK novo); se não tiver,
        // fica VERMELHA, dá dois piscados e volta a ficar AZUL.
        // A versão nova é lida do Firestore, documento
        // config/centralUpdate (latestVersionCode / latestVersionName /
        // downloadUrl), igual à setinha do Via Láxia.
        final TextView updateArrow = new TextView(this);
        updateArrow.setText("⬇ Atualização");
        updateArrow.setTextSize(20);
        updateArrow.setTextColor(Color.parseColor("#1565C0"));
        updateArrow.setPadding(0, 8, 0, 8);
        updateArrow.setOnClickListener(v -> checkCentralUpdate(updateArrow));
        root.addView(updateArrow);

        statusView = new TextView(this);
        statusView.setTextColor(Color.parseColor("#9FB6D8"));
        statusView.setTextSize(14);
        root.addView(statusView);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        Button eventsBtn = new Button(this);
        eventsBtn.setText("Entradas e saídas");
        Button supportBtn = new Button(this);
        supportBtn.setText("Suporte");
        Button settingsBtn = new Button(this);
        settingsBtn.setText("Configurações");
        tabs.addView(eventsBtn);
        tabs.addView(supportBtn);
        tabs.addView(settingsBtn);
        root.addView(tabs);

        listView = new ListView(this);
        listView.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(listView, lp);

        eventsAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, eventLines);
        chatsAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, chatLines);
        listView.setAdapter(eventsAdapter);

        eventsBtn.setOnClickListener(v -> {
            showingSupport = false;
            listView.setAdapter(eventsAdapter);
        });
        supportBtn.setOnClickListener(v -> {
            showingSupport = true;
            listView.setAdapter(chatsAdapter);
        });
        settingsBtn.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (showingSupport && position < chatIds.size()) {
                Intent i = new Intent(this, SupportChatActivity.class);
                i.putExtra("chatId", chatIds.get(position));
                startActivity(i);
            }
        });

        setContentView(root);
        if (!CentralApp.isFirebaseReady()) {
            statusView.setText("Firebase não configurado. Vá em Configurações e veja o que falta: chave da central (ver FIREBASE_SETUP.md). Nenhum dado é mostrado sem o Firebase.");
            return;
        }
        statusView.setText("Ligado ao Firebase (mv-video-d3ed0). Só informações de usuários — nenhum vídeo passa por aqui.");
        CentralMessagingService.ensureChannel(this);
        FirebaseMessaging.getInstance().subscribeToTopic(CentralApp.ADMIN_TOPIC);
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> {
            Map<String, Object> d = new HashMap<>();
            d.put("token", token);
            d.put("topic", CentralApp.ADMIN_TOPIC);
            d.put("updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp());
            FirebaseFirestore.getInstance().collection("admin_devices").document("marco").set(d);
        });
        listen();
    }

    private void listen() {        FirebaseFirestore db = FirebaseFirestore.getInstance();
        eventsReg = db.collection("admin_events")
                .orderBy("createdAt", Query.Direction.DESCENDING).limit(200)
                .addSnapshotListener((snap, err) -> {
                    if (err != null || snap == null) return;
                    eventLines.clear();
                    eventIds.clear();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        eventIds.add(d.getId());
                        eventLines.add(formatEvent(d));
                    }
                    eventsAdapter.notifyDataSetChanged();
                });
        chatsReg = db.collection("support_chats")
                .orderBy("updatedAt", Query.Direction.DESCENDING).limit(100)
                .addSnapshotListener((snap, err) -> {
                    if (err != null || snap == null) return;
                    chatLines.clear();
                    chatIds.clear();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        chatIds.add(d.getId());
                        String name = str(d, "userName");
                        String last = str(d, "lastMessage");
                        String status = str(d, "status");
                        chatLines.add(name + " (" + str(d, "userEmail") + ") — " + status + "\n" + last);
                    }
                    chatsAdapter.notifyDataSetChanged();
                });
    }

    /** Setinha de atualização da central (ver o comentário no onCreate). */
    private void checkCentralUpdate(TextView arrow) {
        if (!CentralApp.isFirebaseReady()) {
            Toast.makeText(this, "Firebase não configurado — não dá para verificar atualização.", Toast.LENGTH_LONG).show();
            return;
        }
        FirebaseFirestore.getInstance().document("config/centralUpdate").get()
                .addOnSuccessListener(d -> {
                    long latest = 1;
                    Object v = d.get("latestVersionCode");
                    if (v instanceof Number) latest = ((Number) v).longValue();
                    if (latest > 1) {
                        // Tem atualização: VERDE e já atualiza logo.
                        arrow.setTextColor(Color.parseColor("#00C853"));
                        arrow.setText("⬇ Atualização disponível — baixando...");
                        String url = str(d, "downloadUrl");
                        if (url.isEmpty()) {
                            url = "https://github.com/tvlgmnbv-del/MV-VIDEO/releases/download/central-latest/central.apk";
                        }
                        try {
                            startActivity(new android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(url)));
                        } catch (Exception e) {
                            Toast.makeText(this, "Não consegui abrir o download.", Toast.LENGTH_LONG).show();
                        }
                    } else {
                        // Não tem atualização: VERMELHA, dois piscados, volta AZUL.
                        arrow.setTextColor(Color.parseColor("#D32F2F"));
                        arrow.setText("⬇ Sem atualização");
                        android.os.Handler h = new android.os.Handler(getMainLooper());
                        h.postDelayed(() -> arrow.setVisibility(android.view.View.INVISIBLE), 300);
                        h.postDelayed(() -> arrow.setVisibility(android.view.View.VISIBLE), 600);
                        h.postDelayed(() -> arrow.setVisibility(android.view.View.INVISIBLE), 900);
                        h.postDelayed(() -> {
                            arrow.setVisibility(android.view.View.VISIBLE);
                            arrow.setTextColor(Color.parseColor("#1565C0"));
                            arrow.setText("⬇ Atualização");
                        }, 1200);
                    }
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Não consegui verificar a atualização.", Toast.LENGTH_LONG).show());
    }

    private String formatEvent(DocumentSnapshot d) {
        String type = str(d, "type");
        String label = "entered".equals(type) ? "ENTROU"
                : "left".equals(type) ? "SAIU"
                : "linked".equals(type) ? "VINCULOU A CONTA"
                : "support".equals(type) ? "PEDIU SUPORTE" : type;
        String when = "";
        Object ts = d.get("createdAt");
        if (ts instanceof com.google.firebase.Timestamp) {
            when = new SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR"))
                    .format(new Date(((com.google.firebase.Timestamp) ts).toDate().getTime()));
        }
        return label + " — " + str(d, "userName") + " (" + str(d, "userEmail") + ") " + when;
    }

    private String str(DocumentSnapshot d, String f) {
        Object v = d.get(f);
        return v == null ? "" : String.valueOf(v);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (eventsReg != null) eventsReg.remove();
        if (chatsReg != null) chatsReg.remove();
    }
}
