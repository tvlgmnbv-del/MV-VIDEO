package com.vialaxia.central;

import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.NotificationCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.HashMap;
import java.util.Map;

/**
 * Central nova do Marco — ligada só ao Firebase, sem interferir no Via Láxia.
 * Suporte, entradas e usuários chegam do Firebase em tempo real.
 */
public class MainActivity extends Activity {
    private TextView status, uidView, listTitle;
    private LinearLayout listBox;
    private EditText emailIn, passIn;
    private Button loginBtn, arrowBtn;
    private ListenerRegistration chatsReg, eventsReg, usersReg;
    private final Map<String, String> seenLast = new HashMap<>();
    private boolean firstChats = true;
    private String tab = "suporte";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { buildUi(); } catch (Throwable t) { fatal(t); return; }
        try {
            if (Build.VERSION.SDK_INT >= 33)
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
            String last = CentralApp.lastError(this);
            if (!last.isEmpty()) status.setText("Erro anterior registrado: " + last);
            checkUpdate();
            refreshAuth();
        } catch (Throwable t) { showErr("Erro ao iniciar", t); }
    }

    private void fatal(Throwable t) {
        TextView tv = new TextView(this);
        tv.setText("Central\nFIREBASE\n\nErro ao abrir a tela: " + t.getMessage()
            + "\nFeche e abra de novo. Se continuar, avise o suporte.");
        tv.setTextSize(18); tv.setPadding(40, 40, 40, 40);
        setContentView(tv);
    }

    private TextView label(String s, float size, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s); tv.setTextSize(size); tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }
    private Button btn(String s) {
        Button bt = new Button(this); bt.setText(s); return bt;
    }
    private LinearLayout.LayoutParams lp() {
        return new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(36, 36, 36, 36);
        root.setBackgroundColor(Color.rgb(8, 32, 92));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(label("Central", 34, Color.WHITE, true));
        // FIREBASE em azul brilhante meio dourado
        TextView fb = label("FIREBASE", 22, Color.rgb(120, 210, 255), true);
        fb.setShadowLayer(6, 0, 0, Color.rgb(255, 200, 40));
        titles.addView(fb);
        head.addView(titles, new LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        arrowBtn = btn("⬆");
        arrowBtn.setTextSize(22);
        arrowBtn.setTextColor(Color.WHITE);
        arrowBtn.setBackgroundColor(Color.rgb(30, 90, 200));
        arrowBtn.setOnClickListener(v -> checkUpdate());
        head.addView(arrowBtn);
        root.addView(head, lp());

        status = label(CentralApp.firebaseReady
            ? "Ligada ao Firebase (mv-video-d3ed0). Entre para ver suporte, entradas e usuários."
            : "Firebase não ligou: " + CentralApp.firebaseError, 15, Color.rgb(200, 225, 255), false);
        root.addView(status, lp());
        uidView = label("", 13, Color.rgb(255, 220, 120), false);
        root.addView(uidView, lp());

        emailIn = new EditText(this);
        emailIn.setText("marcolopesvanescaviera2@gmail.com");
        emailIn.setHint("Seu e-mail");
        emailIn.setTextColor(Color.WHITE); emailIn.setHintTextColor(Color.LTGRAY);
        root.addView(emailIn, lp());
        passIn = new EditText(this);
        passIn.setHint("Sua senha (só você digita, aqui no aparelho)");
        passIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passIn.setTextColor(Color.WHITE); passIn.setHintTextColor(Color.LTGRAY);
        root.addView(passIn, lp());
        loginBtn = btn("Entrar");
        loginBtn.setOnClickListener(v -> toggleLogin());
        root.addView(loginBtn, lp());

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        Button t1 = btn("SUPORTE"), t2 = btn("ENTRADAS"), t3 = btn("USUÁRIOS");
        t1.setOnClickListener(v -> safe("Erro", () -> { tab = "suporte"; refreshAuth(); }));
        t2.setOnClickListener(v -> safe("Erro", () -> { tab = "entradas"; refreshAuth(); }));
        t3.setOnClickListener(v -> safe("Erro", () -> { tab = "usuarios"; refreshAuth(); }));
        tabs.addView(t1); tabs.addView(t2); tabs.addView(t3);
        root.addView(tabs, lp());

        listTitle = label("", 17, Color.WHITE, true);
        root.addView(listTitle, lp());
        ScrollView scroll = new ScrollView(this);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listBox);
        root.addView(scroll, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private void showErr(String where, Throwable t) {
        CentralApp.saveError(this, t);
        try { status.setText(where + ": " + t.getMessage()); } catch (Throwable ignored) {}
        try { Toast.makeText(this, where + ": " + t.getMessage(), Toast.LENGTH_LONG).show(); }
        catch (Throwable ignored) {}
    }

    private interface SafeRun { void run() throws Throwable; }
    private void safe(String where, SafeRun r) {
        try { r.run(); } catch (Throwable t) { showErr(where, t); }
    }

    private void startCentralService() {
        safe("Erro ao ligar o serviço de notificações", () -> {
            Intent i = new Intent(this, CentralService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        });
    }
    private void stopCentralService() {
        safe("Erro ao desligar o serviço", () ->
            stopService(new Intent(this, CentralService.class)));
    }

    /** Base FCM: token registrado no Firestore para quando Functions/Blaze entrarem. */
    private void registerFcm(FirebaseUser u) {
        safe("Erro no FCM", () -> {
            FirebaseMessaging.getInstance().subscribeToTopic("central_admin");
            FirebaseMessaging.getInstance().getToken()
                .addOnSuccessListener(token -> safe("Erro ao guardar token FCM", () -> {
                    getSharedPreferences("central", MODE_PRIVATE).edit()
                        .putString("fcm_token", token).apply();
                    Map<String, Object> dev = new HashMap<>();
                    dev.put("fcmToken", token);
                    dev.put("platform", "android-central");
                    dev.put("email", u.getEmail());
                    dev.put("updatedAt", FieldValue.serverTimestamp());
                    db().collection("admin_devices").document(u.getUid())
                        .set(dev, SetOptions.merge())
                        .addOnFailureListener(e -> safe("Token FCM", () ->
                            status.setText(status.getText()
                                + "\nToken de notificação guardado no aparelho; "
                                + "o Firebase ainda não liberou registrar ("
                                + e.getMessage() + ").")));
                }))
                .addOnFailureListener(e -> CentralApp.saveError(this, e));
        });
    }

    private FirebaseFirestore db() { return FirebaseFirestore.getInstance(); }

    private void toggleLogin() {
        try {
            FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
            if (u != null) {
                FirebaseAuth.getInstance().signOut();
                stopListeners(); stopCentralService(); refreshAuth();
                status.setText("Você saiu. Entre de novo para ver as mensagens.");
                return;
            }
            String email = emailIn.getText().toString().trim();
            String pass = passIn.getText().toString();
            if (email.isEmpty() || pass.isEmpty()) {
                Toast.makeText(this, "Preencha e-mail e senha.", Toast.LENGTH_LONG).show();
                return;
            }
            loginBtn.setEnabled(false);
            status.setText("Entrando no Firebase…");
            FirebaseAuth.getInstance().signInWithEmailAndPassword(email, pass)
                .addOnSuccessListener(r -> safe("Erro depois de entrar", () -> {
                    loginBtn.setEnabled(true); passIn.setText("");
                    status.setText("Entrou! Carregando do Firebase…");
                    refreshAuth();
                }))
                .addOnFailureListener(e -> safe("Erro no login", () -> {
                    loginBtn.setEnabled(true);
                    status.setText("Não entrou: " + e.getMessage()
                        + "\nConfira e-mail e senha da conta dona do Firebase.");
                }));
        } catch (Throwable t) { showErr("Erro no login", t); }
    }

    private void stopListeners() {
        try { if (chatsReg != null) chatsReg.remove(); } catch (Throwable ignored) {}
        try { if (eventsReg != null) eventsReg.remove(); } catch (Throwable ignored) {}
        try { if (usersReg != null) usersReg.remove(); } catch (Throwable ignored) {}
        chatsReg = null; eventsReg = null; usersReg = null;
    }

    private void refreshAuth() {
        try {
            FirebaseUser u = CentralApp.firebaseReady
                ? FirebaseAuth.getInstance().getCurrentUser() : null;
            if (u == null) {
                loginBtn.setText("Entrar");
                uidView.setText("");
                listTitle.setText("Entre para ver o que chega do Via Láxia pelo Firebase.");
                listBox.removeAllViews();
                return;
            }
            loginBtn.setText("Sair (" + u.getEmail() + ")");
            uidView.setText("Seu código (UID): " + u.getUid());
            checkAdmin(u);
            startListeners();
            startCentralService();
            registerFcm(u);
        } catch (Throwable t) { showErr("Erro", t); }
    }

    private void checkAdmin(FirebaseUser u) {
        try {
            db().collection("supportAdmins").document(u.getUid()).get()
                .addOnSuccessListener(d -> safe("Erro ao conferir liberação", () -> {
                    if (!d.exists())
                        status.setText("Falta a liberação: crie no Firebase o documento supportAdmins/"
                            + u.getUid() + " — sem ele as regras recusam a leitura do suporte.");
                    else status.setText("Liberado! Suporte, entradas e usuários chegam do Firebase em tempo real.");
                }))
                .addOnFailureListener(e -> safe("Erro ao conferir liberação", () -> status.setText("Não deu para conferir a liberação: " + e.getMessage())));
        } catch (Throwable t) { showErr("Erro ao conferir liberação", t); }
    }

    private void startListeners() {
        stopListeners();
        firstChats = true; seenLast.clear();
        if ("suporte".equals(tab)) listenChats();
        else if ("entradas".equals(tab)) listenEvents();
        else listenUsers();
    }

    private TextView row(String text, View.OnClickListener click) {
        TextView tv = label(text, 16, Color.WHITE, false);
        tv.setPadding(20, 24, 20, 24);
        tv.setBackgroundColor(Color.rgb(16, 54, 130));
        LinearLayout.LayoutParams p = lp(); p.setMargins(0, 8, 0, 8);
        tv.setLayoutParams(p);
        if (click != null) tv.setOnClickListener(click);
        return tv;
    }

    private static String s(DocumentSnapshot d, String... keys) {
        for (String k : keys) {
            Object v = d.get(k);
            if (v != null && !String.valueOf(v).isEmpty()) return String.valueOf(v);
        }
        return "";
    }

    private void listenChats() {
        listTitle.setText("SUPORTE — mensagens dos usuários (tempo real)");
        try {
            chatsReg = db().collection("support_chats")
                .orderBy("updatedAt", Query.Direction.DESCENDING).limit(50)
                .addSnapshotListener((snap, err) -> safe("Erro no suporte em tempo real", () -> {
                    if (err != null) { chatsError(err); return; }
                    if (snap == null) return;
                    listBox.removeAllViews();
                    if (snap.isEmpty())
                        listBox.addView(row("Nenhuma mensagem de suporte ainda.", null));
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        String rawName = s(d, "userName", "name", "senderName");
                        final String name = rawName.isEmpty() ? "Usuário" : rawName;
                        String last = s(d, "lastMessage");
                        String email = s(d, "userEmail", "email");
                        String id = d.getId();
                        listBox.addView(row(name + (email.isEmpty() ? "" : "  •  " + email)
                            + "\n" + (last.isEmpty() ? "(abrir conversa)" : last),
                            v -> openChat(id, name)));
                        String prev = seenLast.put(id, last);
                        if (!firstChats && prev != null && !prev.equals(last) && !last.isEmpty())
                            notifyNew("Suporte Via Láxia — " + name, last);
                    }
                    firstChats = false;
                }));
        } catch (Throwable t) { showErr("Erro ao ouvir o suporte", t); }
    }

    private void chatsError(Exception err) {
        listBox.removeAllViews();
        FirebaseUser u = null;
        try { u = FirebaseAuth.getInstance().getCurrentUser(); } catch (Throwable ignored) {}
        listBox.addView(row("O Firebase recusou a leitura do suporte: " + err.getMessage()
            + (u != null ? "\n\nProvavelmente falta o documento supportAdmins/" + u.getUid()
            + " no Firebase. Crie esse documento e abra a central de novo." : ""), null));
    }

    private void listenEvents() {
        listTitle.setText("ENTRADAS E INFORMAÇÕES — quem entrou, saiu e postou");
        try {
            eventsReg = db().collection("admin_events")
                .orderBy("createdAt", Query.Direction.DESCENDING).limit(50)
                .addSnapshotListener((snap, err) -> safe("Erro nas entradas em tempo real", () -> {
                    if (err != null) {
                        listBox.removeAllViews();
                        listBox.addView(row("Sem entradas para mostrar: " + err.getMessage()
                            + "\n\nAs entradas automáticas dependem das funções do Firebase"
                            + " (plano Blaze, adiado). O suporte já funciona sem elas.", null));
                        return;
                    }
                    if (snap == null) return;
                    listBox.removeAllViews();
                    if (snap.isEmpty())
                        listBox.addView(row("Nenhuma entrada registrada ainda.\n"
                            + "Entradas automáticas dependem das funções do Firebase (Blaze, adiado).", null));
                    for (DocumentSnapshot d : snap.getDocuments())
                        listBox.addView(row(s(d, "title", "type", "event") + "\n"
                            + s(d, "message", "userName", "name", "email"), null));
                }));
        } catch (Throwable t) { showErr("Erro ao ouvir entradas", t); }
    }

    private void listenUsers() {
        listTitle.setText("USUÁRIOS do Via Láxia");
        try {
            usersReg = db().collection("users").limit(50)
                .addSnapshotListener((snap, err) -> safe("Erro nos usuários em tempo real", () -> {
                    if (err != null) {
                        listBox.removeAllViews();
                        listBox.addView(row("O Firebase recusou a lista de usuários: "
                            + err.getMessage()
                            + "\n\nAs regras atuais podem não liberar essa leitura para a central.", null));
                        return;
                    }
                    if (snap == null) return;
                    listBox.removeAllViews();
                    if (snap.isEmpty())
                        listBox.addView(row("Nenhum usuário encontrado nessa lista.", null));
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        String name = s(d, "name", "displayName", "fullName", "username");
                        String email = s(d, "email");
                        listBox.addView(row((name.isEmpty() ? "Usuário" : name)
                            + (email.isEmpty() ? "" : "\n" + email), null));
                    }
                }));
        } catch (Throwable t) { showErr("Erro ao ouvir usuários", t); }
    }

    private void openChat(String id, String name) {
        try {
            Intent i = new Intent(this, ChatActivity.class);
            i.putExtra("chatId", id); i.putExtra("userName", name);
            startActivity(i);
        } catch (Throwable t) { showErr("Erro ao abrir conversa", t); }
    }

    private void notifyNew(String title, String text) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(new NotificationChannel(
                    "suporte", "Suporte Via Láxia", NotificationManager.IMPORTANCE_HIGH));
            Intent i = new Intent(this, MainActivity.class);
            PendingIntent pi = PendingIntent.getActivity(this, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            nm.notify((int) (System.currentTimeMillis() % 100000),
                new NotificationCompat.Builder(this, "suporte")
                    .setSmallIcon(android.R.drawable.ic_dialog_email)
                    .setContentTitle(title).setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
                    .setAutoCancel(true).setContentIntent(pi).build());
            Toast.makeText(this, title + ": " + text, Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {}
    }

    /** Setinha: verde se há versão nova, vermelha pisca 2x e volta azul se não há. */
    private void checkUpdate() {
        try {
            if (!CentralApp.firebaseReady) return;
            db().document("config/centralUpdate").get()
                .addOnSuccessListener(d -> {
                    try {
                        Long code = d.getLong("latestVersionCode");
                        String name = d.getString("latestVersionName");
                        String url = d.getString("downloadUrl");
                        if (code != null && code > BuildConfig.VERSION_CODE
                                && url != null && !url.isEmpty()) {
                            arrowBtn.setBackgroundColor(Color.rgb(20, 160, 60));
                            status.setText("Tem central nova: " + name + ". Toque na setinha verde para baixar.");
                            arrowBtn.setOnClickListener(v -> {
                                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
                                catch (Throwable t) { showErr("Erro ao abrir o download", t); }
                            });
                        } else {
                            arrowBtn.setOnClickListener(v -> checkUpdate());
                            blinkRed();
                            status.setText("Central atualizada (versão " + BuildConfig.VERSION_NAME + ").");
                        }
                    } catch (Throwable t) { showErr("Erro na atualização", t); }
                })
                .addOnFailureListener(e -> safe("Erro na atualização", () -> status.setText(
                    "Não deu para conferir atualização: " + e.getMessage())));
        } catch (Throwable t) { showErr("Erro na atualização", t); }
    }

    private void blinkRed() {
        Handler h = new Handler(getMainLooper());
        for (int i = 0; i < 2; i++) {
            h.postDelayed(() -> arrowBtn.setBackgroundColor(Color.rgb(200, 30, 30)), i * 600L);
            h.postDelayed(() -> arrowBtn.setBackgroundColor(Color.rgb(30, 90, 200)), i * 600L + 300);
        }
    }

    @Override protected void onDestroy() { stopListeners(); try { super.onDestroy(); } catch (Throwable ignored) {} }
}
