package com.vialaxia.central;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * Ajuda remota — o que é viável e o que NÃO é.
 *
 * O QUE FAZ (v1):
 * - Mostra o pedido de ajuda do usuário (support_sessions/{sessionId}),
 *   com o consentimento dele: o usuário pede ajuda no Via Láxia e
 *   confirma "Sim, pode ver a minha tela" na hora. Sem essa confirmação,
 *   a sessão fica em "aguardando" e a central NÃO vê nada.
 * - Quando o Via Láxia começa a compartilhar a tela (MediaProjection,
 *   a implementar no app principal — ver VIA_LAXIA_SUPPORT_WIRING.md),
 *   o endereço do fluxo fica em support_sessions/{id}.streamUrl e esta
 *   tela mostra o fluxo num WebView.
 * - O Marco digita as instruções e confirmações no chat da conversa
 *   (SupportChatActivity): o usuário lê e toca/confirma no celular
 *   dele. É assim que o cliente se sente mais à vontade: ele vê tudo
 *   o que o Marco pede e confirma ele mesmo.
 *
 * O QUE NÃO FAZ (limite real, por segurança e pelas regras do Android):
 * - NÃO entra na tela do usuário sem ele pedir e confirmar.
 * - NÃO digita diretamente no celular do usuário, NÃO toca nos botões
 *   do celular dele e NÃO controla o aparelho. Digitar/confirmar
 *   "por ele" sem o consentimento dele não é permitido.
 * - NÃO acessa fotos, mensagens, banco, senhas ou outros aplicativos:
 *   a permissão é só dentro do Via Láxia, só durante a sessão de
 *   ajuda, e o usuário pode parar a qualquer hora (o botão "Parar"
 *   no Via Láxia encerra o compartilhamento na hora).
 * - NÃO tem acesso total ao celular. A central vê a tela que o
 *   usuário escolheu compartilhar, dentro do Via Láxia, e nada mais.
 */
public class RemoteHelpActivity extends Activity {
    private String chatId;
    private TextView statusView;
    private WebView webView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        chatId = getIntent().getStringExtra("chatId");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0B1E3A"));
        root.setPadding(24, 24, 24, 24);

        TextView title = new TextView(this);
        title.setText("Ajuda remota");
        title.setTextSize(24);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        statusView = new TextView(this);
        statusView.setTextColor(Color.parseColor("#9FB6D8"));
        statusView.setText("Aguardando o usuário confirmar o compartilhamento de tela...");
        root.addView(statusView);

        webView = new WebView(this);
        webView.getSettings().setJavaScriptEnabled(true);
        root.addView(webView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        Button endBtn = new Button(this);
        endBtn.setText("Encerrar ajuda");
        endBtn.setOnClickListener(v -> {
            if (CentralApp.isFirebaseReady() && chatId != null) {
                Map<String, Object> m = new HashMap<>();
                m.put("status", "ended");
                m.put("endedAt", FieldValue.serverTimestamp());
                FirebaseFirestore.getInstance().collection("support_sessions")
                        .document(chatId).set(m);
            }
            Toast.makeText(this, "Ajuda encerrada.", Toast.LENGTH_SHORT).show();
            finish();
        });
        root.addView(endBtn);

        TextView limits = new TextView(this);
        limits.setText("Limite: a central só vê a tela quando o usuário confirma, só dentro do Via Láxia, e o usuário pode parar a qualquer hora. O Marco digita as instruções no chat e o usuário confirma no celular dele.");
        limits.setTextColor(Color.parseColor("#9FB6D8"));
        root.addView(limits);

        setContentView(root);
        if (!CentralApp.isFirebaseReady() || chatId == null) return;
        FirebaseFirestore.getInstance().collection("support_sessions").document(chatId)
                .addSnapshotListener((snap, err) -> {
                    if (err != null || snap == null || !snap.exists()) return;
                    String status = str(snap, "status");
                    String consent = str(snap, "consent");
                    String streamUrl = str(snap, "streamUrl");
                    if ("sharing".equals(status) && "yes".equals(consent) && !streamUrl.isEmpty()) {
                        statusView.setText("Compartilhando a tela do usuário (com consentimento).");
                        webView.setVisibility(View.VISIBLE);
                        webView.loadUrl(streamUrl);
                    } else if ("requested".equals(status)) {
                        statusView.setText("Usuário pediu ajuda. Aguardando ele confirmar o compartilhamento de tela no celular dele.");
                        webView.setVisibility(View.GONE);
                    } else {
                        statusView.setText("Sessão: " + status);
                        webView.setVisibility(View.GONE);
                    }
                });
    }

    private String str(DocumentSnapshot d, String f) {
        Object v = d.get(f);
        return v == null ? "" : String.valueOf(v);
    }
}
