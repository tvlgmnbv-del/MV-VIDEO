package com.vialaxia.central;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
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
 * Tela principal da central — ligada SÓ ao Firebase, separada do
 * Via Láxia (não interfere no aplicativo dos usuários).
 *
 * - Login de admin (e-mail/senha do Firebase Auth): o Marco digita a
 *   senha no aparelho; nada de senha no código. Sem login, nenhuma
 *   conversa é lida (as regras só deixam quem tem supportAdmins/{uid}).
 * - "Suporte": support_chats em tempo real; tocar abre a conversa e
 *   responder grava como admin — aparece no Via Láxia do usuário.
 * - "Entradas e saídas": admin_events (quando as funções existirem).
 * - Setinha de atualização lendo config/centralUpdate.
 *
 * A central NUNCA fecha sozinha: toda chamada ao Firebase vai dentro
 * de try/catch e qualquer erro aparece na tela (statusView), em vez
 * de derrubar o aplicativo (era o abre-e-fecha da 1.0.1: faltavam os
 * registradores de componentes do Firebase no manifest da montagem
 * manual, e o getInstance() quebrava sem tratamento).
 */
public class MainActivity extends Activity {
    private ArrayAdapter<String> eventsAdapter;
    private ArrayAdapter<String> chatsAdapter;
    private final List<String> eventLines = new ArrayList<>();
    private final List<String> chatLines = new ArrayList<>();
    private final List<String> chatIds = new ArrayList<>();
    private ListenerRegistration eventsReg;
    private ListenerRegistration chatsReg;
    private TextView statusView;
    private ListView listView;
    private LinearLayout loginBox;
    private EditText emailInput;
    private EditText passwordInput;
    private Button loginBtn;
    private Button logoutBtn;
    private boolean showingSupport = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            buildUi();
        } catch (Throwable t) {
            showFatal(t);
            return;
        }
        try {
            start();
        } catch (Throwable t) {
            setStatus("Erro ao iniciar: " + msg(t) + "\nA central continua aberta — toque em Entrar para tentar de novo.");
        }
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0B1E3A"));
        root.setPadding(24, 24, 24, 24);

        TextView title = new TextView(this);
        title.setText("Central");
        title.setTextSize(26);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        final TextView updateArrow = new TextView(this);
        updateArrow.setText("⬇ Atualização");
        updateArrow.setTextSize(20);
        updateArrow.setTextColor(Color.parseColor("#1565C0"));
        updateArrow.setPadding(0, 8, 0, 8);
        updateArrow.setOnClickListener(v -> {
            try { checkCentralUpdate(updateArrow); }
            catch (Throwable t) { setStatus("Erro ao verificar atualização: " + msg(t)); }
        });
        root.addView(updateArrow);

        statusView = new TextView(this);
        statusView.setTextColor(Color.parseColor("#9FB6D8"));
        statusView.setTextSize(14);
        root.addView(statusView);

        // Login de admin.
        loginBox = new LinearLayout(this);
        loginBox.setOrientation(LinearLayout.VERTICAL);
        emailInput = new EditText(this);
        emailInput.setHint("E-mail do administrador");
        emailInput.setText("marcolopesvanescaviera2@gmail.com");
        emailInput.setTextColor(Color.WHITE);
        emailInput.setHintTextColor(Color.GRAY);
        emailInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        loginBox.addView(emailInput);
        passwordInput = new EditText(this);
        passwordInput.setHint("Senha");
        passwordInput.setTextColor(Color.WHITE);
        passwordInput.setHintTextColor(Color.GRAY);
        passwordInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        loginBox.addView(passwordInput);
        loginBtn = new Button(this);
        loginBtn.setText("Entrar");
        loginBtn.setOnClickListener(v -> doLogin());
        loginBox.addView(loginBtn);
        root.addView(loginBox);

        logoutBtn = new Button(this);
        logoutBtn.setText("Sair");
        logoutBtn.setVisibility(View.GONE);
        logoutBtn.setOnClickListener(v -> doLogout());
        root.addView(logoutBtn);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        Button supportBtn = new Button(this);
        supportBtn.setText("Suporte");
        Button eventsBtn = new Button(this);
        eventsBtn.setText("Entradas e saídas");
        Button settingsBtn = new Button(this);
        settingsBtn.setText("Configurações");
        tabs.addView(supportBtn);
        tabs.addView(eventsBtn);
        tabs.addView(settingsBtn);
        root.addView(tabs);

        listView = new ListView(this);
        listView.setBackgroundColor(Color.WHITE);
        root.addView(listView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        eventsAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, eventLines);
        chatsAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, chatLines);
        listView.setAdapter(chatsAdapter);

        eventsBtn.setOnClickListener(v -> {
            showingSupport = false;
            listView.setAdapter(eventsAdapter);
        });
        supportBtn.setOnClickListener(v -> {
            showingSupport = true;
            listView.setAdapter(chatsAdapter);
        });
        settingsBtn.setOnClickListener(v -> {
            try { startActivity(new Intent(this, SettingsActivity.class)); }
            catch (Throwable t) { setStatus("Erro ao abrir Configurações: " + msg(t)); }
        });

        listView.setOnItemClickListener((parent, view, position, id) -> {
            try {
                if (showingSupport && position < chatIds.size()) {
                    Intent i = new Intent(this, SupportChatActivity.class);
                    i.putExtra("chatId", chatIds.get(position));
                    startActivity(i);
                }
            } catch (Throwable t) {
                setStatus("Erro ao abrir a conversa: " + msg(t));
            }
        });

        setContentView(root);
    }

    private void start() {
        if (!CentralApp.isFirebaseReady()) {
            setStatus("Firebase não configurado nesta versão da central. "
                    + CentralApp.initError()
                    + "\nNenhum dado é mostrado sem o Firebase.");
            return;
        }
        String crash = CentralApp.lastCrash(this);
        FirebaseUser user = null;
        try { user = FirebaseAuth.getInstance().getCurrentUser(); }
        catch (Throwable t) { setStatus("Erro no login guardado: " + msg(t)); }
        if (user != null) {
            onLoggedIn(user);
        } else {
            setStatus("Ligado ao Firebase (mv-video-d3ed0). Entre com o e-mail e a senha "
                    + "do administrador para ver as mensagens de suporte."
                    + (crash.isEmpty() ? "" : "\nÚltimo erro registrado: " + crash));
        }
    }

    private void doLogin() {
        try {
            if (!CentralApp.isFirebaseReady()) {
                setStatus("Firebase não configurado — não dá para entrar.");
                return;
            }
            String email = emailInput.getText().toString().trim();
            String password = passwordInput.getText().toString();
            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Digite o e-mail e a senha.", Toast.LENGTH_LONG).show();
                return;
            }
            loginBtn.setEnabled(false);
            setStatus("Entrando...");
            FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password)
                    .addOnSuccessListener(r -> {
                        loginBtn.setEnabled(true);
                        passwordInput.setText("");
                        if (r.getUser() != null) onLoggedIn(r.getUser());
                    })
                    .addOnFailureListener(e -> {
                        loginBtn.setEnabled(true);
                        setStatus("Não consegui entrar: " + msg(e)
                                + "\nConfira o e-mail e a senha da conta dona do Firebase.");
                    });
        } catch (Throwable t) {
            loginBtn.setEnabled(true);
            setStatus("Erro ao entrar: " + msg(t));
        }
    }

    private void doLogout() {
        try {
            stopListening();
            FirebaseAuth.getInstance().signOut();
        } catch (Throwable t) {
            setStatus("Erro ao sair: " + msg(t));
        }
        chatLines.clear(); chatIds.clear(); eventLines.clear();
        chatsAdapter.notifyDataSetChanged();
        eventsAdapter.notifyDataSetChanged();
        loginBox.setVisibility(View.VISIBLE);
        logoutBtn.setVisibility(View.GONE);
        setStatus("Você saiu. Entre de novo para ver o suporte.");
    }

    private void onLoggedIn(FirebaseUser user) {
        loginBox.setVisibility(View.GONE);
        logoutBtn.setVisibility(View.VISIBLE);
        setStatus("Entrou como " + user.getEmail() + ".\nSeu código de administrador (UID): "
                + user.getUid() + "\nCarregando o suporte...");
        try {
            CentralMessagingService.ensureChannel(this);
            FirebaseMessaging.getInstance().subscribeToTopic(CentralApp.ADMIN_TOPIC);
            FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> {
                try {
                    Map<String, Object> d = new HashMap<>();
                    d.put("token", token);
                    d.put("topic", CentralApp.ADMIN_TOPIC);
                    d.put("updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp());
                    FirebaseFirestore.getInstance().collection("admin_devices")
                            .document(user.getUid()).set(d);
                } catch (Throwable ignored) { }
            });
        } catch (Throwable t) {
            // Notificação é acessório: nunca derruba a central.
        }
        checkAdminDoc(user);
        listen(user);
    }

    /** Confere supportAdmins/{uid}: sem esse documento as regras recusam a leitura. */
    private void checkAdminDoc(FirebaseUser user) {
        try {
            FirebaseFirestore.getInstance().collection("supportAdmins")
                    .document(user.getUid()).get()
                    .addOnSuccessListener(d -> {
                        if (d.exists()) {
                            setStatus("Entrou como " + user.getEmail()
                                    + ". Administrador confirmado — suporte em tempo real abaixo.");
                        } else {
                            setStatus("Entrou como " + user.getEmail()
                                    + ", mas ainda falta liberar este administrador no Firebase.\n"
                                    + "Crie o documento supportAdmins/" + user.getUid()
                                    + " no Firestore (qualquer campo, ex.: admin=true). "
                                    + "Sem ele, as mensagens não aparecem.");
                        }
                    })
                    .addOnFailureListener(e -> setStatus("Entrou como " + user.getEmail()
                            + ". Não consegui conferir a liberação de administrador: " + msg(e)));
        } catch (Throwable t) {
            setStatus("Erro ao conferir administrador: " + msg(t));
        }
    }

    private void listen(FirebaseUser user) {
        stopListening();
        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            chatsReg = db.collection("support_chats")
                    .orderBy("updatedAt", Query.Direction.DESCENDING).limit(100)
                    .addSnapshotListener((snap, err) -> {
                        try {
                            if (err != null) {
                                setStatus("O Firebase recusou ler o suporte: " + msg(err)
                                        + "\nSe for permissão, falta o documento supportAdmins/"
                                        + user.getUid() + " no Firestore.");
                                return;
                            }
                            if (snap == null) return;
                            chatLines.clear();
                            chatIds.clear();
                            for (DocumentSnapshot d : snap.getDocuments()) {
                                chatIds.add(d.getId());
                                chatLines.add(str(d, "userName") + " (" + str(d, "userEmail")
                                        + ") — " + str(d, "status") + "\n" + str(d, "lastMessage"));
                            }
                            if (chatLines.isEmpty()) {
                                chatLines.add("Nenhuma mensagem de suporte ainda.");
                            }
                            chatsAdapter.notifyDataSetChanged();
                        } catch (Throwable t) {
                            setStatus("Erro ao mostrar o suporte: " + msg(t));
                        }
                    });
            eventsReg = db.collection("admin_events")
                    .orderBy("createdAt", Query.Direction.DESCENDING).limit(200)
                    .addSnapshotListener((snap, err) -> {
                        try {
                            if (err != null || snap == null) return;
                            eventLines.clear();
                            for (DocumentSnapshot d : snap.getDocuments()) {
                                eventLines.add(formatEvent(d));
                            }
                            eventsAdapter.notifyDataSetChanged();
                        } catch (Throwable ignored) { }
                    });
        } catch (Throwable t) {
            setStatus("Erro ao ligar no Firebase: " + msg(t)
                    + "\nA central continua aberta; feche e abra de novo se persistir.");
        }
    }

    private void stopListening() {
        try { if (eventsReg != null) eventsReg.remove(); } catch (Throwable ignored) { }
        try { if (chatsReg != null) chatsReg.remove(); } catch (Throwable ignored) { }
        eventsReg = null;
        chatsReg = null;
    }

    /** Setinha de atualização da central: azul; verde se tiver nova; vermelha piscando se não. */
    private void checkCentralUpdate(TextView arrow) {
        if (!CentralApp.isFirebaseReady()) {
            Toast.makeText(this, "Firebase não configurado — não dá para verificar atualização.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        FirebaseFirestore.getInstance().document("config/centralUpdate").get()
                .addOnSuccessListener(d -> {
                    try {
                        long latest = BuildConfig.VERSION_CODE;
                        Object v = d.get("latestVersionCode");
                        if (v instanceof Number) latest = ((Number) v).longValue();
                        if (latest > BuildConfig.VERSION_CODE) {
                            arrow.setTextColor(Color.parseColor("#00C853"));
                            arrow.setText("⬇ Atualização disponível — baixando...");
                            String url = str(d, "downloadUrl");
                            if (!url.isEmpty()) {
                                startActivity(new Intent(Intent.ACTION_VIEW,
                                        android.net.Uri.parse(url)));
                            } else {
                                Toast.makeText(this, "Atualização sem link de download.",
                                        Toast.LENGTH_LONG).show();
                            }
                        } else {
                            arrow.setTextColor(Color.parseColor("#D32F2F"));
                            arrow.setText("⬇ Sem atualização");
                            android.os.Handler h = new android.os.Handler(getMainLooper());
                            h.postDelayed(() -> arrow.setVisibility(View.INVISIBLE), 300);
                            h.postDelayed(() -> arrow.setVisibility(View.VISIBLE), 600);
                            h.postDelayed(() -> arrow.setVisibility(View.INVISIBLE), 900);
                            h.postDelayed(() -> {
                                arrow.setVisibility(View.VISIBLE);
                                arrow.setTextColor(Color.parseColor("#1565C0"));
                                arrow.setText("⬇ Atualização");
                            }, 1200);
                        }
                    } catch (Throwable t) {
                        setStatus("Erro na atualização: " + msg(t));
                    }
                })
                .addOnFailureListener(e -> Toast.makeText(this,
                        "Não consegui verificar a atualização: " + msg(e), Toast.LENGTH_LONG).show());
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
        try {
            Object v = d.get(f);
            return v == null ? "" : String.valueOf(v);
        } catch (Throwable t) {
            return "";
        }
    }

    private void setStatus(String s) {
        try { if (statusView != null) statusView.setText(s); } catch (Throwable ignored) { }
    }

    private void showFatal(Throwable t) {
        try {
            TextView tv = new TextView(this);
            tv.setText("A central encontrou um erro, mas continua aberta.\n\n" + msg(t)
                    + "\n\nFeche e abra de novo. Se repetir, mande uma foto desta tela.");
            tv.setTextSize(16);
            tv.setPadding(32, 32, 32, 32);
            setContentView(tv);
        } catch (Throwable ignored) { }
    }

    static String msg(Throwable t) {
        if (t == null) return "erro desconhecido";
        String m = t.getMessage();
        return (m == null || m.isEmpty()) ? t.getClass().getSimpleName() : m;
    }

    @Override
    protected void onDestroy() {
        stopListening();
        super.onDestroy();
    }
}
