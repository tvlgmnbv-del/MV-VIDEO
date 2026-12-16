package com.vialaxia.apoio;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import java.util.HashMap;
import java.util.Map;

/**
 * Apoio do Marco: tela inicial simples, login, e o botão "+" grande.
 * Tocando no +, aparecem todos os usuários do Via Láxia vídeos.
 */
public class MainActivity extends Activity {
    private TextView status, uidView;
    private EditText emailIn, passIn;
    private Button loginBtn;
    private ListenerRegistration chatsReg;
    private final Map<String, String> seenLast = new HashMap<>();
    private boolean firstChats = true;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { buildUi(); } catch (Throwable t) { fatal(t); return; }
        try {
            Notify.criarCanal(this);
            if (Build.VERSION.SDK_INT >= 33 && !Notify.temPermissao(this))
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
            String last = ApoioApp.lastError(this);
            if (!last.isEmpty()) status.setText("Erro anterior registrado: " + last);
            refreshAuth();
        } catch (Throwable t) { showErr("Erro ao iniciar", t); }
    }

    private void fatal(Throwable t) {
        ApoioApp.saveError(this, t);
        TextView tv = new TextView(this);
        tv.setText("Apoio\nFIREBASE\n\nErro ao abrir a tela: " + t.getMessage()
            + "\nO aplicativo não fechou sozinho. Feche e abra de novo.");
        tv.setTextSize(18); tv.setPadding(48, 48, 48, 48);
        setContentView(tv);
    }

    private TextView label(String s, float size, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s); tv.setTextSize(size); tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }
    private Button btn(String s) {
        Button bt = new Button(this); bt.setText(s); bt.setTextSize(18); return bt;
    }
    private LinearLayout.LayoutParams lp() {
        return new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(48, 64, 48, 48);
        try { root.setBackgroundResource(R.drawable.fundo); } catch (Throwable ignored) { root.setBackgroundColor(Color.rgb(24, 10, 38)); }
        scroll.addView(root);

        TextView titulo = label("Apoio", 44, Color.WHITE, true);
        titulo.setGravity(Gravity.CENTER);
        root.addView(titulo, lp());
        TextView fb = label("FIREBASE", 24, Color.rgb(120, 210, 255), true);
        fb.setGravity(Gravity.CENTER);
        fb.setShadowLayer(6, 0, 0, Color.rgb(255, 200, 40));
        root.addView(fb, lp());

        status = label(ApoioApp.firebaseReady
            ? "Ligado ao Firebase. Entre com seu e-mail e senha, depois toque no + para ver os usuários do Via Láxia."
            : "Firebase não ligou: " + ApoioApp.firebaseError,
            16, Color.rgb(200, 225, 255), false);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 32, 0, 16);
        root.addView(status, lp());
        uidView = label("", 13, Color.rgb(255, 220, 120), false);
        uidView.setGravity(Gravity.CENTER);
        root.addView(uidView, lp());

        emailIn = new EditText(this);
        emailIn.setText("marcolopesvanescaviera2@gmail.com");
        emailIn.setHint("Seu e-mail");
        emailIn.setTextColor(Color.WHITE); emailIn.setHintTextColor(Color.LTGRAY); emailIn.setBackgroundColor(Color.argb(170, 10, 6, 20));
        root.addView(emailIn, lp());
        passIn = new EditText(this);
        passIn.setHint("Sua senha (só você digita, aqui no aparelho)");
        passIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passIn.setTextColor(Color.WHITE); passIn.setHintTextColor(Color.LTGRAY); passIn.setBackgroundColor(Color.argb(170, 10, 6, 20));
        root.addView(passIn, lp());
        loginBtn = btn("Entrar");
        loginBtn.setOnClickListener(v -> safe("Erro no login", this::toggleLogin));
        root.addView(loginBtn, lp());

        // O botão "+" (cruzinha) grande do desenho do Marco.
        Button plus = new Button(this);
        plus.setText("+");
        plus.setTextSize(64);
        plus.setTextColor(Color.WHITE);
        plus.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.rgb(122, 82, 190));
        circle.setStroke(6, Color.rgb(255, 205, 60));
        plus.setBackground(circle);
        int size = (int) (150 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(size, size);
        pp.setMargins(0, 48, 0, 12);
        pp.gravity = Gravity.CENTER_HORIZONTAL;
        plus.setLayoutParams(pp);
        plus.setOnClickListener(v -> safe("Erro ao abrir usuários", this::openUsers));
        root.addView(plus);
        TextView plusLabel = label("Toque no + para ver todos os usuários do Via Láxia",
            16, Color.WHITE, true);
        plusLabel.setGravity(Gravity.CENTER);
        root.addView(plusLabel, lp());

        Button permitir = btn("Permitir notificações");
        permitir.setOnClickListener(v -> safe("Erro", () -> {
            if (Build.VERSION.SDK_INT >= 33 && !Notify.temPermissao(this))
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
            else status.setText("Notificações já permitidas.");
        }));
        LinearLayout.LayoutParams p1 = lp(); p1.setMargins(0, 40, 0, 8);
        root.addView(permitir, p1);
        Button testar = btn("Testar notificação");
        testar.setOnClickListener(v -> safe("Erro", () -> {
            if (!Notify.temPermissao(this)) {
                status.setText("Toque em Permitir notificações e aceite primeiro.");
                return;
            }
            Notify.mostrar(this, "Apoio Via Láxia",
                "Funcionou! A notificação de apoio chegou com som.");
            status.setText("Notificação enviada! Veja no topo da tela.");
        }));
        root.addView(testar, lp());
        setContentView(scroll);
    }

    private interface SafeRun { void run() throws Throwable; }
    private void safe(String where, SafeRun r) {
        try { r.run(); } catch (Throwable t) { showErr(where, t); }
    }
    private void showErr(String where, Throwable t) {
        ApoioApp.saveError(this, t);
        try { status.setText(where + ": " + t.getMessage()); } catch (Throwable ignored) {}
        try { Toast.makeText(this, where + ": " + t.getMessage(), Toast.LENGTH_LONG).show(); }
        catch (Throwable ignored) {}
    }

    private void openUsers() {
        FirebaseUser u = ApoioApp.firebaseReady
            ? FirebaseAuth.getInstance().getCurrentUser() : null;
        if (u == null) {
            status.setText("Entre primeiro com seu e-mail e senha, depois toque no +.");
            Toast.makeText(this, "Entre primeiro, depois toque no +.",
                Toast.LENGTH_LONG).show();
            return;
        }
        startActivity(new Intent(this, UsersActivity.class));
    }

    private void toggleLogin() {
        if (!ApoioApp.firebaseReady) {
            status.setText("Firebase não ligou: " + ApoioApp.firebaseError);
            return;
        }
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u != null) {
            FirebaseAuth.getInstance().signOut();
            stopListener(); refreshAuth();
            status.setText("Você saiu. Entre de novo para ver os usuários.");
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
                status.setText("Entrou! Toque no + para ver os usuários do Via Láxia.");
                refreshAuth();
            }))
            .addOnFailureListener(e -> safe("Erro no login", () -> {
                loginBtn.setEnabled(true);
                status.setText("Não entrou: " + e.getMessage()
                    + "\nConfira e-mail e senha da conta dona do Firebase.");
            }));
    }

    private void refreshAuth() {
        try {
            FirebaseUser u = ApoioApp.firebaseReady
                ? FirebaseAuth.getInstance().getCurrentUser() : null;
            if (u == null) {
                loginBtn.setText("Entrar");
                uidView.setText("");
                return;
            }
            loginBtn.setText("Sair (" + u.getEmail() + ")");
            uidView.setText("Seu código (UID): " + u.getUid());
            checkAdmin(u);
            startNotifyListener();
        } catch (Throwable t) { showErr("Erro", t); }
    }

    private void checkAdmin(FirebaseUser u) {
        try {
            FirebaseFirestore.getInstance().collection("supportAdmins")
                .document(u.getUid()).get()
                .addOnSuccessListener(d -> safe("Erro ao conferir liberação", () -> {
                    if (!d.exists())
                        status.setText("Falta a liberação: crie no Firebase o documento supportAdmins/"
                            + u.getUid() + " — sem ele as regras recusam a lista de usuários. "
                            + "Me mande esse código que eu libero para você.");
                    else status.setText("Liberado! Toque no + para ver os usuários. "
                        + "Mensagem nova acende o pontinho verde e toca a notificação.");
                }))
                .addOnFailureListener(e -> safe("Erro ao conferir liberação", () ->
                    status.setText("Não deu para conferir a liberação: " + e.getMessage())));
        } catch (Throwable t) { showErr("Erro ao conferir liberação", t); }
    }

    /** Ouvinte de notificações: mensagem nova = notificação com som. */
    private void startNotifyListener() {
        stopListener();
        firstChats = true; seenLast.clear();
        try {
            chatsReg = FirebaseFirestore.getInstance().collection("support_chats")
                .orderBy("updatedAt", Query.Direction.DESCENDING).limit(50)
                .addSnapshotListener((snap, err) -> safe("Erro ao ouvir mensagens", () -> {
                    if (err != null || snap == null) return;
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        String last = str(d, "lastMessage");
                        String name = str(d, "userName");
                        if (name.isEmpty()) name = "Usuário do Via Láxia";
                        String prev = seenLast.put(d.getId(), last);
                        if (!firstChats && prev != null && !prev.equals(last)
                                && !last.isEmpty())
                            Notify.mostrar(this, "Apoio — " + name, last);
                    }
                    firstChats = false;
                }));
        } catch (Throwable t) { showErr("Erro ao ouvir mensagens", t); }
    }

    private static String str(DocumentSnapshot d, String k) {
        Object v = d.get(k);
        return v == null ? "" : String.valueOf(v);
    }

    private void stopListener() {
        try { if (chatsReg != null) chatsReg.remove(); } catch (Throwable ignored) {}
        chatsReg = null;
    }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        super.onRequestPermissionsResult(req, p, r);
        try {
            status.setText(Notify.temPermissao(this)
                ? "Notificações permitidas."
                : "Notificações não permitidas. Toque em Permitir notificações e aceite.");
        } catch (Throwable ignored) {}
    }

    @Override protected void onDestroy() {
        stopListener();
        try { super.onDestroy(); } catch (Throwable ignored) {}
    }
}
