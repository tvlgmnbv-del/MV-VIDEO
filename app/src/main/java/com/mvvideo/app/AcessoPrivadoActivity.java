package com.mvvideo.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

// 0.47.76 Acesso Privado: espaco fechado 18+. Entrada por codigo
// direto (so o hash vai ao Firebase, comparado nas regras com
// config/accessBoard) ou por plano Pix (R$50 permanente /
// R$15 por 25 minutos, liberado pelo Apoio apos o comprovante).
// Dentro: pessoas, perfil com telefone/video/bate-papo, aba
// publica de posts, chat privado com aceite e denuncia.
// A tela de chamada (AcessoPrivadoCallActivity) e de outra frente:
// aqui so abrimos a activity com os extras combinados e ouvimos
// chamada recebida enquanto a pessoa esta dentro do Acesso Privado.
public class AcessoPrivadoActivity extends Activity {

    private static final int REQ_PHOTO = 471;
    private static final String PIX_TEXT =
            "Caro cliente, assim que efetuar o pagamento envie o "
            + "comprovante lá no apoio ao cliente. A sua entrada será "
            + "liberada daqui a quinze minutos, que é o tempo para "
            + "verificar tudo.";

    private LinearLayout root;
    private String uid = "";
    private int screenGen = 0;
    private boolean adultConfirmed = false;
    private String myName = "";
    private long myNumber = 0L;
    private ListenerRegistration callListener;
    private ListenerRegistration globalSharpnessListener;
    private ListenerRegistration chatListener;
    private final Set<String> handledCalls = new HashSet<>();

    private interface PhotoCallback { void onPhoto(String base64); }
    private PhotoCallback photoCallback;
    private int photoMaxChars = 140_000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(10, 10, 18));
        scroll.setFillViewport(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(14), dp(12), dp(28));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        // Nitidez global (Marco): aplica a guardada e detecta
        // mudança do Firebase na hora nesta tela também.
        GlobalSharpness.apply(GlobalSharpness.current(this),
                scroll);
        globalSharpnessListener = GlobalSharpness.listen(this,
                (percent, exists, pendingWrites) ->
                        GlobalSharpness.apply(percent, scroll));
        uid = AccountSync.currentUid() == null ? "" : AccountSync.currentUid();
        SharedPreferences prefs = VideoStore.prefs(this);
        myName = prefs.getString("profile_name", "");
        if (myName == null) myName = "";
        myNumber = prefs.getLong("profile_member_number", 0L);
        if (uid.isEmpty() || !AccountSync.isSignedIn()) {
            header("Acesso Privado", null);
            addText("Entre na sua conta do Via Láxia primeiro e depois "
                    + "toque de novo no quadrinho vermelho Acesso Privado.",
                    "#FFD54F", 16);
            Button back = button("Voltar", true);
            back.setOnClickListener(v -> finish());
            root.addView(back);
            return;
        }
        checkMember();
    }

    @Override
    protected void onDestroy() {
        if (globalSharpnessListener != null) {
            globalSharpnessListener.remove();
        }
        globalSharpnessListener = null;
        if (callListener != null) callListener.remove();
        if (chatListener != null) chatListener.remove();
        super.onDestroy();
    }

    private FirebaseFirestore db() { return FirebaseBackend.firestore(); }

    // ---------- entrada / membro ----------

    private void checkMember() {
        final int gen = newScreen();
        header("Acesso Privado", null);
        addText("Conferindo seu acesso…", "#FFFFFF", 16);
        db().collection("access_board_members").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (gen != screenGen) return;
                    if (isValidMember(doc)) {
                        adultConfirmed = true;
                        checkProfile();
                    } else if (doc.exists()
                            && "liberado".equals(doc.getString("status"))) {
                        showEntry("Seu tempo de 25 minutos acabou. "
                                + "Escolha um plano para entrar de novo.");
                    } else {
                        showEntry(null);
                    }
                })
                .addOnFailureListener(e -> {
                    if (gen != screenGen) return;
                    showEntry("Não consegui conferir agora. Confira a "
                            + "internet e tente de novo.");
                });
    }

    private boolean isValidMember(DocumentSnapshot doc) {
        if (doc == null || !doc.exists()) return false;
        if (!"liberado".equals(doc.getString("status"))) return false;
        Long expires = doc.getLong("expiresAtMillis");
        long exp = expires == null ? 0L : expires;
        return exp == 0L || exp > System.currentTimeMillis();
    }

    private void showEntry(String notice) {
        newScreen();
        header("Acesso Privado", null);
        addText("Espaço fechado, só para maiores de 18 anos.",
                "#D8D8E8", 16);
        if (notice != null && !notice.isEmpty())
            addText(notice, "#FFD54F", 16);
        if (!adultConfirmed) {
            addSection("Confirme sua idade");
            addText("Digite sua data de nascimento. Ela não fica "
                    + "guardada: só conferimos se você tem 18 anos "
                    + "ou mais.", "#BDBDD0", 14);
            EditText birth = input("Data de nascimento DD/MM/AAAA", "");
            birth.setInputType(InputType.TYPE_CLASS_DATETIME
                    | InputType.TYPE_DATETIME_VARIATION_DATE);
            root.addView(birth);
            Button confirm = button("Confirmar idade", true);
            confirm.setOnClickListener(v -> {
                int age = ageFromBirth(birth.getText().toString());
                if (age < 0) {
                    toast("Digite a data assim: DD/MM/AAAA.");
                    return;
                }
                if (age < 18) {
                    toast("O Acesso Privado é só para maiores de 18 anos.");
                    return;
                }
                adultConfirmed = true;
                showEntry(null);
            });
            root.addView(confirm);
            return;
        }
        addSection("Entrar com código");
        EditText code = input("Código de acesso", "");
        code.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        root.addView(code);
        Button enter = button("Entrar com o código", true);
        enter.setOnClickListener(v -> {
            String value = code.getText().toString().trim();
            if (value.isEmpty()) { toast("Digite o código."); return; }
            enter.setEnabled(false);
            tryCode(value, enter);
        });
        root.addView(enter);

        addSection("Ou escolha um plano");
        Button permanent = button("R$ 50 — acesso permanente", true);
        permanent.setOnClickListener(v -> startPlan("permanente", 50));
        root.addView(permanent);
        Button minutes = button("R$ 15 — 25 minutos de acesso", false);
        minutes.setOnClickListener(v -> startPlan("25min", 15));
        root.addView(minutes);
        addText("Pagando por Pix, envie o comprovante no apoio ao "
                + "cliente. A entrada é liberada depois da conferência.",
                "#BDBDD0", 14);
        Button recheck = button("Já paguei — conferir minha entrada", false);
        recheck.setOnClickListener(v -> checkMember());
        root.addView(recheck);
    }

    private void tryCode(String value, Button enter) {
        final int gen = screenGen;
        db().collection("access_board_attempts").document(uid).get()
                .addOnSuccessListener(attempts -> {
                    if (gen != screenGen) return;
                    Long locked = attempts.exists()
                            ? attempts.getLong("lockedUntilMillis") : null;
                    long lockedUntil = locked == null ? 0L : locked;
                    long now = System.currentTimeMillis();
                    if (lockedUntil > now) {
                        enter.setEnabled(true);
                        long mins = Math.max(1,
                                (lockedUntil - now + 59_999) / 60_000);
                        toast("Muitas tentativas erradas. Tente de novo "
                                + "em " + mins + " minuto(s).");
                        return;
                    }
                    Long count = attempts.exists()
                            ? attempts.getLong("count") : null;
                    long errors = count == null ? 0L : count;
                    createMemberByCode(value, errors, enter, gen);
                })
                .addOnFailureListener(e -> {
                    if (gen != screenGen) return;
                    enter.setEnabled(true);
                    toast("Não consegui conferir agora. Tente de novo.");
                });
    }

    private void createMemberByCode(String value, long errors,
                                    Button enter, int gen) {
        // Se ja existe membro (vencido/revogado), as regras so
        // permitem criar: o codigo nao reabre, o plano reabre.
        db().collection("access_board_members").document(uid).get()
                .addOnSuccessListener(existing -> {
                    if (gen != screenGen) return;
                    if (existing.exists()) {
                        enter.setEnabled(true);
                        if (isValidMember(existing)) checkProfile();
                        else toast("Seu acesso anterior acabou. "
                                + "Escolha um plano para entrar de novo.");
                        return;
                    }
                    Map<String, Object> member = new HashMap<>();
                    member.put("uid", uid);
                    member.put("status", "liberado");
                    member.put("plan", "codigo");
                    member.put("source", "codigo");
                    member.put("expiresAtMillis", 0L);
                    member.put("userNumber", myNumber);
                    member.put("codeHash", sha256(
                            value.toLowerCase(Locale.ROOT).trim()));
                    member.put("createdAt", FieldValue.serverTimestamp());
                    member.put("updatedAt", FieldValue.serverTimestamp());
                    db().collection("access_board_members").document(uid)
                            .set(member)
                            .addOnSuccessListener(x -> {
                                saveAttempts(0L, 0L);
                                if (gen == screenGen) checkProfile();
                            })
                            .addOnFailureListener(e -> {
                                long next = errors + 1;
                                if (next >= 5) {
                                    saveAttempts(0L,
                                            System.currentTimeMillis()
                                                    + 10 * 60_000L);
                                    toast("Código errado. Tentativas "
                                            + "travadas por 10 minutos.");
                                } else {
                                    saveAttempts(next, 0L);
                                    toast("Código errado. Confira e "
                                            + "tente de novo.");
                                }
                                if (gen == screenGen)
                                    enter.setEnabled(true);
                            });
                })
                .addOnFailureListener(e -> {
                    if (gen != screenGen) return;
                    enter.setEnabled(true);
                    toast("Não consegui conferir agora. Tente de novo.");
                });
    }

    private void saveAttempts(long count, long lockedUntilMillis) {
        Map<String, Object> data = new HashMap<>();
        data.put("uid", uid);
        data.put("count", count);
        data.put("lastAtMillis", System.currentTimeMillis());
        data.put("lockedUntilMillis", lockedUntilMillis);
        data.put("updatedAt", FieldValue.serverTimestamp());
        db().collection("access_board_attempts").document(uid)
                .set(data, SetOptions.merge());
    }

    // ---------- planos Pix ----------

    private void startPlan(String plan, int amountReais) {
        final int gen = newScreen();
        header("Acesso Privado", () -> showEntry(null));
        addText("Preparando o pagamento Pix…", "#FFFFFF", 16);
        PixDiamonds.loadConfig(new PixDiamonds.ConfigCallback() {
            @Override public void onConfig(String pixKey, String name,
                                           String city) {
                if (gen != screenGen) return;
                createPayment(plan, amountReais, pixKey, name, city, gen);
            }
            @Override public void onError(String message) {
                if (gen != screenGen) return;
                showEntry("Não consegui abrir o Pix agora. "
                        + "Confira a internet e tente de novo.");
            }
        });
    }

    private void createPayment(String plan, int amountReais, String pixKey,
                               String name, String city, int gen) {
        DocumentReference ref =
                db().collection("access_board_payments").document();
        Map<String, Object> payment = new HashMap<>();
        payment.put("uid", uid);
        payment.put("userName", myName);
        payment.put("userNumber", myNumber);
        payment.put("plan", plan);
        payment.put("amountReais", amountReais);
        payment.put("status", "aguardando");
        payment.put("expiresAtMillis", 0L);
        payment.put("createdAt", FieldValue.serverTimestamp());
        payment.put("updatedAt", FieldValue.serverTimestamp());
        ref.set(payment)
                .addOnSuccessListener(x -> {
                    if (gen != screenGen) return;
                    showPix(plan, amountReais, pixKey, name, city,
                            ref.getId());
                })
                .addOnFailureListener(e -> {
                    if (gen != screenGen) return;
                    showEntry("Não consegui registrar o pedido agora. "
                            + "Tente de novo.");
                });
    }

    private void showPix(String plan, int amountReais, String pixKey,
                         String name, String city, String paymentId) {
        final int gen = newScreen();
        header("Pagamento Pix", () -> showEntry(null));
        String payload;
        try {
            payload = PixDiamonds.payload(pixKey, name, city,
                    amountReais, paymentId);
        } catch (Throwable e) {
            addText("Não consegui montar o código Pix. Tente de novo.",
                    "#FFD54F", 16);
            return;
        }
        addText("Acesso Privado — "
                + ("permanente".equals(plan) ? "permanente" : "25 minutos")
                + " — R$ " + amountReais, "#FFFFFF", 20);
        ImageView qr = new ImageView(this);
        qr.setBackgroundColor(Color.WHITE);
        qr.setContentDescription("QR Code Pix");
        LinearLayout.LayoutParams qp =
                new LinearLayout.LayoutParams(dp(280), dp(280));
        qp.gravity = Gravity.CENTER_HORIZONTAL;
        qp.setMargins(0, dp(14), 0, dp(8));
        qr.setLayoutParams(qp);
        root.addView(qr);
        new Thread(() -> {
            Bitmap bitmap = PixDiamonds.qrBitmap(payload, dp(280));
            runOnUiThread(() -> {
                if (gen == screenGen && bitmap != null)
                    qr.setImageBitmap(bitmap);
            });
        }).start();
        addText(PIX_TEXT, "#FFFFFF", 16);
        addSection("Pix copia e cola");
        TextView codeView = text(payload, "#8BC34A", 14, false);
        codeView.setTextIsSelectable(true);
        root.addView(codeView);
        Button copy = button("Copiar código Pix", true);
        copy.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(
                        ClipData.newPlainText("Pix", payload));
                toast("Código Pix copiado. Cole no seu banco e pague.");
            }
        });
        root.addView(copy);
        Button recheck = button("Já paguei — conferir minha entrada", false);
        recheck.setOnClickListener(v -> checkMember());
        root.addView(recheck);
    }

    // ---------- cadastro ----------

    private void checkProfile() {
        final int gen = newScreen();
        header("Acesso Privado", null);
        addText("Abrindo…", "#FFFFFF", 16);
        db().collection("access_board_profiles").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (gen != screenGen) return;
                    if (doc.exists()) {
                        String profileName = safe(doc.getString("name"));
                        if (!profileName.isEmpty()) myName = profileName;
                        showPeople();
                    }
                    else showCadastro();
                })
                .addOnFailureListener(e -> {
                    if (gen != screenGen) return;
                    showEntry("Não consegui abrir agora. Tente de novo.");
                });
    }

    private void showCadastro() {
        newScreen();
        header("Acesso Privado", null);
        addText("Complete seu cadastro para entrar. Nome, foto, idade "
                + "e sobre você aparecem para as pessoas de dentro. "
                + "CPF e WhatsApp ficam guardados só para a "
                + "administração.", "#D8D8E8", 15);
        EditText fullName = input("Nome completo", myName);
        EditText cpf = input("CPF (só números)", "");
        cpf.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText whats = input("WhatsApp com DDD", "");
        whats.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText age = input("Sua idade", "");
        age.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText about = input("Sobre você", "");
        about.setSingleLine(false);
        root.addView(fullName); root.addView(cpf); root.addView(whats);
        root.addView(age); root.addView(about);
        ImageView preview = new ImageView(this);
        preview.setBackgroundColor(Color.rgb(35, 35, 50));
        LinearLayout.LayoutParams pp =
                new LinearLayout.LayoutParams(dp(140), dp(140));
        pp.gravity = Gravity.CENTER_HORIZONTAL;
        pp.setMargins(0, dp(14), 0, dp(4));
        preview.setLayoutParams(pp);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(preview);
        final String[] photo = {""};
        Button pick = button("Escolher foto da galeria", false);
        pick.setOnClickListener(v -> pickPhoto(140_000, base64 -> {
            photo[0] = base64;
            Bitmap bitmap = decodePhoto(base64);
            if (bitmap != null) preview.setImageBitmap(bitmap);
        }));
        root.addView(pick);
        Button save = button("Salvar cadastro e entrar", true);
        save.setOnClickListener(v -> {
            String name = fullName.getText().toString().trim();
            String cpfDigits = onlyDigits(cpf.getText().toString());
            String whatsapp = whats.getText().toString().trim();
            int ageValue = parseInt(age.getText().toString());
            if (name.length() < 3) { toast("Digite seu nome completo."); return; }
            if (!cpfValid(cpfDigits)) { toast("CPF inválido. Confira os números."); return; }
            if (onlyDigits(whatsapp).length() < 10) { toast("Digite o WhatsApp com DDD."); return; }
            if (ageValue < 18 || ageValue > 120) { toast("Digite sua idade (18 ou mais)."); return; }
            if (photo[0].isEmpty()) { toast("Escolha uma foto da galeria."); return; }
            save.setEnabled(false);
            Map<String, Object> priv = new HashMap<>();
            priv.put("uid", uid);
            priv.put("fullName", name);
            priv.put("cpfMasked", "***.***.***-"
                    + cpfDigits.substring(9));
            priv.put("cpfHash", sha256(cpfDigits + uid));
            priv.put("whatsapp", whatsapp);
            priv.put("age", ageValue);
            priv.put("adultConfirmed", true);
            priv.put("updatedAt", FieldValue.serverTimestamp());
            Map<String, Object> profile = new HashMap<>();
            profile.put("uid", uid);
            profile.put("name", name);
            profile.put("age", ageValue);
            profile.put("about", about.getText().toString().trim());
            profile.put("photoBase64", photo[0]);
            profile.put("userNumber", myNumber);
            profile.put("updatedAt", FieldValue.serverTimestamp());
            db().batch()
                    .set(db().collection("access_board_private")
                            .document(uid), priv)
                    .set(db().collection("access_board_profiles")
                            .document(uid), profile)
                    .commit()
                    .addOnSuccessListener(x -> {
                        myName = name;
                        showPeople();
                    })
                    .addOnFailureListener(e -> {
                        save.setEnabled(true);
                        toast("Não consegui salvar agora. "
                                + "Confira a internet e tente de novo.");
                    });
        });
        root.addView(save);
    }

    // ---------- dentro: pessoas / perfil ----------

    private void startCallListener() {
        if (callListener != null) return;
        callListener = db().collection("access_board_calls")
                .whereEqualTo("calleeUid", uid)
                .whereEqualTo("status", "chamando")
                .addSnapshotListener((snap, error) -> {
                    if (snap == null) return;
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        if (!handledCalls.add(doc.getId())) continue;
                        Boolean video = doc.getBoolean("video");
                        Intent intent = new Intent(this,
                                AcessoPrivadoCallActivity.class);
                        intent.putExtra("callId", doc.getId());
                        intent.putExtra("video",
                                video != null && video);
                        String caller = doc.getString("callerName");
                        intent.putExtra("callerName",
                                caller == null ? "" : caller);
                        startActivity(intent);
                    }
                });
    }

    private void tabs(String active) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, dp(6));
        String[][] items = {{"people", "Pessoas"},
                {"posts", "Publicações"}, {"chats", "Conversas"}};
        for (String[] item : items) {
            Button tab = new Button(this);
            tab.setText(item[1]);
            tab.setAllCaps(false);
            tab.setTextSize(15);
            tab.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            boolean on = item[0].equals(active);
            tab.setTextColor(on ? Color.WHITE : Color.rgb(200, 200, 220));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(on ? Color.rgb(211, 0, 0)
                    : Color.rgb(35, 35, 50));
            bg.setCornerRadius(dp(10));
            tab.setBackground(bg);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, dp(48), 1f);
            params.setMargins(dp(3), 0, dp(3), 0);
            tab.setLayoutParams(params);
            tab.setOnClickListener(v -> {
                if ("people".equals(item[0])) showPeople();
                else if ("posts".equals(item[0])) showPosts();
                else showChats();
            });
            row.addView(tab);
        }
        root.addView(row);
    }

    // Espaco ampliado (0.47.78): perfis e publicacoes carregam em
    // paginas (botao "carregar mais"), sem teto de 100 pessoas /
    // 50 publicacoes, e a tela monta em lotes para nao travar.
    private void showPeople() {
        startCallListener();
        final int gen = newScreen();
        header("Acesso Privado", null);
        tabs("people");
        EditText search = input("Buscar por nome ou número", "");
        root.addView(search);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);
        list.addView(text("Carregando pessoas…", "#D8D8E8", 15, false));
        Button more = button("Carregar mais pessoas", false);
        more.setVisibility(View.GONE);
        root.addView(more);
        final List<DocumentSnapshot> people = new ArrayList<>();
        final DocumentSnapshot[] last = {null};
        final Runnable[] loadPage = new Runnable[1];
        loadPage[0] = () -> {
            more.setEnabled(false);
            com.google.firebase.firestore.Query query = db()
                    .collection("access_board_profiles")
                    .orderBy(com.google.firebase.firestore
                            .FieldPath.documentId())
                    .limit(100);
            if (last[0] != null) query = query.startAfter(last[0]);
            query.get()
                    .addOnSuccessListener(snap -> {
                        if (gen != screenGen) return;
                        List<DocumentSnapshot> docs = snap.getDocuments();
                        if (!docs.isEmpty())
                            last[0] = docs.get(docs.size() - 1);
                        people.addAll(docs);
                        renderPeople(list, people,
                                search.getText().toString(), gen);
                        more.setVisibility(docs.size() >= 100
                                ? View.VISIBLE : View.GONE);
                        more.setEnabled(true);
                    })
                    .addOnFailureListener(e -> {
                        if (gen != screenGen) return;
                        more.setEnabled(true);
                        if (people.isEmpty()) {
                            list.removeAllViews();
                            list.addView(text(
                                    "Não consegui carregar agora.",
                                    "#FFD54F", 15, false));
                        } else {
                            toast("Não consegui carregar mais agora.");
                        }
                    });
        };
        more.setOnClickListener(v -> loadPage[0].run());
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(
                    CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(
                    CharSequence s, int a, int b, int c) {
                renderPeople(list, people, s.toString(), gen);
            }
            @Override public void afterTextChanged(
                    android.text.Editable s) { }
        });
        loadPage[0].run();
    }

    private void renderPeople(LinearLayout list,
                              List<DocumentSnapshot> people,
                              String query, int gen) {
        list.removeAllViews();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<DocumentSnapshot> filtered = new ArrayList<>();
        for (DocumentSnapshot doc : people) {
            String name = safe(doc.getString("name"));
            Long number = doc.getLong("userNumber");
            String numberText = number == null ? "" : String.valueOf(number);
            if (!q.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(q)
                    && !numberText.contains(q)) continue;
            filtered.add(doc);
        }
        if (filtered.isEmpty()) {
            list.addView(text("Nenhuma pessoa encontrada.",
                    "#D8D8E8", 15, false));
            return;
        }
        // Lotes de 20 cartoes por quadro: muito mais perfis sem ANR.
        final int[] index = {0};
        final Runnable[] batch = new Runnable[1];
        batch[0] = () -> {
            if (gen != screenGen) return;
            int end = Math.min(filtered.size(), index[0] + 20);
            for (; index[0] < end; index[0]++) {
                DocumentSnapshot doc = filtered.get(index[0]);
                String name = safe(doc.getString("name"));
                Long number = doc.getLong("userNumber");
                String numberText =
                        number == null ? "" : String.valueOf(number);
                LinearLayout card = card();
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                ImageView photo = thumb(doc.getString("photoBase64"), 64);
                row.addView(photo);
                LinearLayout info = new LinearLayout(this);
                info.setOrientation(LinearLayout.VERTICAL);
                info.setPadding(dp(12), 0, 0, 0);
                info.addView(text(name, "#111118", 18, true));
                Long age = doc.getLong("age");
                info.addView(text("nº " + numberText
                        + (age == null ? "" : " · " + age + " anos"),
                        "#444455", 14, false));
                row.addView(info);
                card.addView(row);
                card.setOnClickListener(v -> showProfile(doc));
                list.addView(card);
            }
            if (index[0] < filtered.size())
                list.postDelayed(batch[0], 16);
        };
        batch[0].run();
    }

    private void showProfile(DocumentSnapshot profile) {
        final int gen = newScreen();
        String otherUid = safe(profile.getString("uid"));
        if (otherUid.isEmpty()) otherUid = profile.getId();
        final String targetUid = otherUid;
        String name = safe(profile.getString("name"));
        Long number = profile.getLong("userNumber");
        final long targetNumber = number == null ? 0L : number;
        boolean mine = uid.equals(targetUid);
        header("Perfil", this::showPeople);
        if (!mine) {
            Button report = button("▲ Denúncia", true);
            report.setOnClickListener(v ->
                    askReport(targetUid, targetNumber, name));
            root.addView(report);
            LinearLayout icons = new LinearLayout(this);
            icons.setOrientation(LinearLayout.HORIZONTAL);
            icons.setGravity(Gravity.CENTER);
            icons.setPadding(0, dp(12), 0, dp(4));
            icons.addView(iconButton("📞", "Ligar", () ->
                    openCall(targetUid, name, false)));
            icons.addView(iconButton("🎥", "Vídeo", () ->
                    openCall(targetUid, name, true)));
            icons.addView(iconButton("💬", "Bate-papo", () ->
                    openChat(targetUid, name, targetNumber)));
            root.addView(icons);
        }
        ImageView photo = thumb(profile.getString("photoBase64"), 180);
        LinearLayout.LayoutParams pp =
                new LinearLayout.LayoutParams(dp(180), dp(180));
        pp.gravity = Gravity.CENTER_HORIZONTAL;
        pp.setMargins(0, dp(12), 0, dp(8));
        photo.setLayoutParams(pp);
        root.addView(photo);
        Long age = profile.getLong("age");
        TextView nameView = text(name, "#FFFFFF", 24, true);
        nameView.setGravity(Gravity.CENTER);
        root.addView(nameView);
        TextView detail = text("nº " + targetNumber
                + (age == null ? "" : " · " + age + " anos"),
                "#BDBDD0", 15, false);
        detail.setGravity(Gravity.CENTER);
        root.addView(detail);
        String about = safe(profile.getString("about"));
        if (!about.isEmpty()) {
            TextView aboutView = text(about, "#E8E8F2", 16, false);
            aboutView.setGravity(Gravity.CENTER);
            aboutView.setPadding(dp(8), dp(10), dp(8), 0);
            root.addView(aboutView);
        }
        addSection(mine ? "Minhas publicações" : "Fotos e vídeos");
        LinearLayout posts = new LinearLayout(this);
        posts.setOrientation(LinearLayout.VERTICAL);
        root.addView(posts);
        posts.addView(text("Carregando…", "#D8D8E8", 15, false));
        db().collection("access_board_posts")
                .whereEqualTo("uid", targetUid).limit(100).get()
                .addOnSuccessListener(snap -> {
                    if (gen != screenGen) return;
                    List<DocumentSnapshot> docs =
                            new ArrayList<>(snap.getDocuments());
                    sortByCreatedDesc(docs);
                    renderPosts(posts, docs, () -> showProfile(profile), false, gen);
                })
                .addOnFailureListener(e -> {
                    if (gen != screenGen) return;
                    posts.removeAllViews();
                    posts.addView(text("Não consegui carregar agora.",
                            "#FFD54F", 15, false));
                });
    }

    private void openCall(String calleeUid, String calleeName,
                          boolean video) {
        Intent intent = new Intent(this, AcessoPrivadoCallActivity.class);
        intent.putExtra("calleeUid", calleeUid);
        intent.putExtra("calleeName", calleeName);
        intent.putExtra("video", video);
        startActivity(intent);
    }

    private void askReport(String reportedUid, long reportedNumber,
                           String name) {
        EditText reason = new EditText(this);
        reason.setHint("Motivo da denúncia");
        new AlertDialog.Builder(this)
                .setTitle("Denunciar " + name)
                .setView(reason)
                .setPositiveButton("Enviar denúncia", (dialog, which) -> {
                    String text = reason.getText().toString().trim();
                    if (text.isEmpty()) {
                        toast("Escreva o motivo da denúncia.");
                        return;
                    }
                    Map<String, Object> report = new HashMap<>();
                    report.put("reporterUid", uid);
                    report.put("reportedUid", reportedUid);
                    report.put("reportedNumber", reportedNumber);
                    report.put("reason", text);
                    report.put("status", "aberta");
                    report.put("createdAt",
                            FieldValue.serverTimestamp());
                    db().collection("access_board_reports").add(report)
                            .addOnSuccessListener(x -> toast(
                                    "Denúncia enviada. Obrigado."))
                            .addOnFailureListener(e -> toast(
                                    "Não consegui enviar agora."));
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ---------- aba publica ----------

    private void showPosts() {
        startCallListener();
        final int gen = newScreen();
        header("Acesso Privado", null);
        tabs("posts");
        EditText body = input("Escreva para todo mundo de dentro", "");
        body.setSingleLine(false);
        EditText videoUrl = input("Link de vídeo (se for postar vídeo)", "");
        root.addView(body);
        root.addView(videoUrl);
        final String[] photo = {""};
        ImageView preview = new ImageView(this);
        preview.setVisibility(View.GONE);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams pp =
                new LinearLayout.LayoutParams(dp(160), dp(160));
        pp.gravity = Gravity.CENTER_HORIZONTAL;
        pp.setMargins(0, dp(10), 0, 0);
        preview.setLayoutParams(pp);
        root.addView(preview);
        Button pick = button("Adicionar foto", false);
        pick.setOnClickListener(v -> pickPhoto(400_000, base64 -> {
            photo[0] = base64;
            Bitmap bitmap = decodePhoto(base64);
            if (bitmap != null) {
                preview.setImageBitmap(bitmap);
                preview.setVisibility(View.VISIBLE);
            }
        }));
        root.addView(pick);
        Button post = button("Publicar", true);
        post.setOnClickListener(v -> {
            String text = body.getText().toString().trim();
            String url = videoUrl.getText().toString().trim();
            if (text.isEmpty() && url.isEmpty() && photo[0].isEmpty()) {
                toast("Escreva algo, adicione uma foto ou um link.");
                return;
            }
            if (text.length() > 2000) {
                toast("Texto muito longo (máximo 2000 letras).");
                return;
            }
            post.setEnabled(false);
            Map<String, Object> data = new HashMap<>();
            data.put("uid", uid);
            data.put("userName", myName);
            data.put("userNumber", myNumber);
            data.put("text", text);
            data.put("photoBase64", photo[0]);
            data.put("videoUrl", url);
            data.put("status", "publicado");
            data.put("createdAt", FieldValue.serverTimestamp());
            db().collection("access_board_posts").add(data)
                    .addOnSuccessListener(x -> showPosts())
                    .addOnFailureListener(e -> {
                        post.setEnabled(true);
                        toast("Não consegui publicar agora.");
                    });
        });
        root.addView(post);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);
        list.addView(text("Carregando publicações…", "#D8D8E8", 15, false));
        Button more = button("Carregar mais publicações", false);
        more.setVisibility(View.GONE);
        root.addView(more);
        final DocumentSnapshot[] last = {null};
        final boolean[] firstPage = {true};
        final Runnable[] loadPage = new Runnable[1];
        loadPage[0] = () -> {
            more.setEnabled(false);
            com.google.firebase.firestore.Query query = db()
                    .collection("access_board_posts")
                    .orderBy("createdAt",
                            com.google.firebase.firestore.Query
                                    .Direction.DESCENDING)
                    .limit(50);
            if (last[0] != null) query = query.startAfter(last[0]);
            query.get()
                    .addOnSuccessListener(snap -> {
                        if (gen != screenGen) return;
                        List<DocumentSnapshot> docs =
                                new ArrayList<>(snap.getDocuments());
                        if (!docs.isEmpty())
                            last[0] = docs.get(docs.size() - 1);
                        renderPosts(list, docs, this::showPosts,
                                !firstPage[0], gen);
                        firstPage[0] = false;
                        more.setVisibility(docs.size() >= 50
                                ? View.VISIBLE : View.GONE);
                        more.setEnabled(true);
                    })
                    .addOnFailureListener(e -> {
                        if (gen != screenGen) return;
                        more.setEnabled(true);
                        if (firstPage[0]) {
                            list.removeAllViews();
                            list.addView(text(
                                    "Não consegui carregar agora.",
                                    "#FFD54F", 15, false));
                        } else {
                            toast("Não consegui carregar mais agora.");
                        }
                    });
        };
        more.setOnClickListener(v -> loadPage[0].run());
        loadPage[0].run();
    }

    private void renderPosts(LinearLayout list,
                             List<DocumentSnapshot> docs, Runnable refresh,
                             boolean append, int gen) {
        if (!append) list.removeAllViews();
        if (docs.isEmpty() && !append) {
            list.addView(text("Nenhuma publicação ainda.",
                    "#D8D8E8", 15, false));
            return;
        }
        // Lotes de 10 cartoes por quadro: mais publicacoes sem ANR.
        final int[] index = {0};
        final Runnable[] batch = new Runnable[1];
        batch[0] = () -> {
            if (gen != screenGen) return;
            int end = Math.min(docs.size(), index[0] + 10);
            for (; index[0] < end; index[0]++) {
                DocumentSnapshot doc = docs.get(index[0]);
            LinearLayout card = card();
            Long number = doc.getLong("userNumber");
            card.addView(text(safe(doc.getString("userName"))
                    + "  ·  nº " + (number == null ? 0 : number),
                    "#111118", 16, true));
            String body = safe(doc.getString("text"));
            if (!body.isEmpty())
                card.addView(text(body, "#222233", 16, false));
            String photo64 = safe(doc.getString("photoBase64"));
            if (!photo64.isEmpty()) {
                ImageView image = thumb(photo64, 320);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(320));
                ip.setMargins(0, dp(10), 0, 0);
                image.setLayoutParams(ip);
                card.addView(image);
            }
            String url = safe(doc.getString("videoUrl"));
            if (!url.isEmpty()) {
                TextView link = text("▶ Vídeo\n" + url,
                        "#00695C", 15, true);
                link.setPadding(0, dp(8), 0, 0);
                link.setOnClickListener(v -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW,
                                Uri.parse(url)));
                    } catch (Exception e) {
                        toast("Link inválido.");
                    }
                });
                card.addView(link);
            }
            if (uid.equals(doc.getString("uid"))) {
                Button delete = button("Apagar minha publicação", false);
                delete.setOnClickListener(v -> doc.getReference().delete()
                        .addOnSuccessListener(x -> refresh.run())
                        .addOnFailureListener(e ->
                                toast("Não consegui apagar agora.")));
                card.addView(delete);
            }
                list.addView(card);
            }
            if (index[0] < docs.size())
                list.postDelayed(batch[0], 16);
        };
        batch[0].run();
    }

    // ---------- chat privado ----------

    private String chatId(String otherUid) {
        return uid.compareTo(otherUid) < 0
                ? uid + "_" + otherUid : otherUid + "_" + uid;
    }

    private void showChats() {
        startCallListener();
        final int gen = newScreen();
        header("Acesso Privado", null);
        tabs("chats");
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);
        list.addView(text("Carregando conversas…", "#D8D8E8", 15, false));
        db().collection("access_board_chats")
                .whereArrayContains("participants", uid).limit(100).get()
                .addOnSuccessListener(snap -> {
                    if (gen != screenGen) return;
                    list.removeAllViews();
                    if (snap.isEmpty()) {
                        list.addView(text("Nenhuma conversa ainda. "
                                + "Abra o perfil de uma pessoa e toque "
                                + "no bate-papo.", "#D8D8E8", 15, false));
                        return;
                    }
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        String other = otherParticipant(doc);
                        String status = safe(doc.getString("status"));
                        String requester =
                                safe(doc.getString("requesterUid"));
                        LinearLayout card = card();
                        TextView title = text("Conversa", "#111118", 17, true);
                        card.addView(title);
                        String label = "pedido".equals(status)
                                ? (uid.equals(requester)
                                        ? "Pedido enviado — aguardando aceite"
                                        : "Pedido de conversa — toque para ver")
                                : "bloqueado".equals(status)
                                        ? "Conversa bloqueada"
                                        : safe(doc.getString("lastText"));
                        card.addView(text(label, "#444455", 14, false));
                        card.setOnClickListener(v ->
                                openChat(other, "", 0L));
                        list.addView(card);
                        db().collection("access_board_profiles")
                                .document(other).get()
                                .addOnSuccessListener(profile -> {
                                    if (gen != screenGen) return;
                                    String name =
                                            safe(profile.getString("name"));
                                    if (!name.isEmpty()) title.setText(name);
                                });
                    }
                })
                .addOnFailureListener(e -> {
                    if (gen != screenGen) return;
                    list.removeAllViews();
                    list.addView(text("Não consegui carregar agora.",
                            "#FFD54F", 15, false));
                });
    }

    @SuppressWarnings("unchecked")
    private String otherParticipant(DocumentSnapshot chat) {
        Object raw = chat.get("participants");
        if (raw instanceof List) {
            for (Object item : (List<Object>) raw) {
                String value = String.valueOf(item);
                if (!uid.equals(value)) return value;
            }
        }
        return "";
    }

    private void openChat(String otherUid, String otherName,
                          long otherNumber) {
        final int gen = newScreen();
        header(otherName.isEmpty() ? "Bate-papo" : otherName,
                this::showChats);
        LinearLayout area = new LinearLayout(this);
        area.setOrientation(LinearLayout.VERTICAL);
        root.addView(area);
        area.addView(text("Abrindo conversa…", "#D8D8E8", 15, false));
        String id = chatId(otherUid);
        db().collection("access_board_chats").document(id).get()
                .addOnSuccessListener(doc -> {
                    if (gen != screenGen) return;
                    renderChat(area, id, otherUid, otherName,
                            otherNumber, doc, gen);
                })
                .addOnFailureListener(e -> {
                    if (gen != screenGen) return;
                    area.removeAllViews();
                    area.addView(text("Não consegui abrir agora.",
                            "#FFD54F", 15, false));
                });
    }

    private void renderChat(LinearLayout area, String id, String otherUid,
                            String otherName, long otherNumber,
                            DocumentSnapshot chat, int gen) {
        area.removeAllViews();
        boolean exists = chat.exists();
        String status = exists ? safe(chat.getString("status")) : "";
        String requester = exists ? safe(chat.getString("requesterUid")) : "";
        String blockedBy = exists ? safe(chat.getString("blockedBy")) : "";
        LinearLayout messages = new LinearLayout(this);
        messages.setOrientation(LinearLayout.VERTICAL);
        area.addView(messages);
        if (exists) listenMessages(messages, id, gen);

        if (!exists) {
            area.addView(text("A primeira mensagem é um pedido de "
                    + "conversa. A pessoa precisa aceitar para vocês "
                    + "continuarem conversando.", "#D8D8E8", 15, false));
            addComposer(area, "Escreva o pedido de conversa", text ->
                    createChatAndSend(id, otherUid, text, otherName,
                            otherNumber), false);
            return;
        }
        if ("pedido".equals(status) && uid.equals(requester)) {
            area.addView(text("Pedido enviado. Aguardando a pessoa "
                    + "aceitar para continuar a conversa.",
                    "#FFD54F", 15, false));
            addBlockReport(area, id, otherUid, otherNumber, otherName);
            return;
        }
        if ("pedido".equals(status)) {
            area.addView(text("Esta pessoa pediu para conversar com "
                    + "você.", "#FFFFFF", 16, true));
            Button accept = button("Aceitar conversa", true);
            accept.setOnClickListener(v -> updateChat(id,
                    "aceito", "", () ->
                            openChat(otherUid, otherName, otherNumber)));
            area.addView(accept);
            addBlockReport(area, id, otherUid, otherNumber, otherName);
            return;
        }
        if ("bloqueado".equals(status)) {
            if (uid.equals(blockedBy)) {
                area.addView(text("Você bloqueou esta conversa.",
                        "#FFD54F", 15, false));
                Button unblock = button("Desbloquear", true);
                unblock.setOnClickListener(v -> updateChat(id,
                        "aceito", "", () ->
                                openChat(otherUid, otherName, otherNumber)));
                area.addView(unblock);
            } else {
                area.addView(text("Esta conversa foi bloqueada.",
                        "#FFD54F", 15, false));
            }
            return;
        }
        // aceito
        addComposer(area, "Escreva sua mensagem", text ->
                sendMessage(id, text, ""), true);
        addBlockReport(area, id, otherUid, otherNumber, otherName);
    }

    private void addBlockReport(LinearLayout area, String id,
                                String otherUid, long otherNumber,
                                String otherName) {
        Button block = button("Bloquear", false);
        block.setOnClickListener(v -> updateChat(id, "bloqueado", uid,
                () -> openChat(otherUid, otherName, otherNumber)));
        area.addView(block);
        Button report = button("▲ Denúncia", false);
        report.setOnClickListener(v ->
                askReport(otherUid, otherNumber, otherName));
        area.addView(report);
    }

    private void updateChat(String id, String status, String blockedBy,
                            Runnable done) {
        Map<String, Object> data = new HashMap<>();
        data.put("status", status);
        data.put("blockedBy", blockedBy);
        data.put("updatedAt", FieldValue.serverTimestamp());
        db().collection("access_board_chats").document(id)
                .update(data)
                .addOnSuccessListener(x -> done.run())
                .addOnFailureListener(e ->
                        toast("Não consegui fazer isso agora."));
    }

    private interface TextSender { void send(String text); }

    private void addComposer(LinearLayout area, String hint,
                             TextSender sender, boolean allowPhoto) {
        EditText input = input(hint, "");
        input.setSingleLine(false);
        area.addView(input);
        Button send = button("Enviar", true);
        send.setOnClickListener(v -> {
            String text = input.getText().toString().trim();
            if (text.isEmpty()) { toast("Escreva uma mensagem."); return; }
            if (text.length() > 2000) {
                toast("Mensagem muito longa (máximo 2000 letras).");
                return;
            }
            input.setText("");
            sender.send(text);
        });
        area.addView(send);
        if (allowPhoto) {
            Button photo = button("Enviar foto", false);
            photo.setOnClickListener(v -> pickPhoto(400_000, base64 -> {
                // photo vai na mensagem; o id do chat vem do sender
                // de texto nao serve aqui, entao guardamos no campo
                pendingChatPhoto = base64;
                sender.send("");
            }));
            area.addView(photo);
        }
    }

    private String pendingChatPhoto = "";

    private void createChatAndSend(String id, String otherUid, String text,
                                   String otherName, long otherNumber) {
        Map<String, Object> chat = new HashMap<>();
        List<String> participants = new ArrayList<>();
        participants.add(uid);
        participants.add(otherUid);
        Collections.sort(participants);
        chat.put("participants", participants);
        chat.put("requesterUid", uid);
        chat.put("status", "pedido");
        chat.put("blockedBy", "");
        chat.put("lastText", text);
        chat.put("createdAt", FieldValue.serverTimestamp());
        chat.put("updatedAt", FieldValue.serverTimestamp());
        db().collection("access_board_chats").document(id).set(chat)
                .addOnSuccessListener(x -> {
                    Map<String, Object> message = new HashMap<>();
                    message.put("fromUid", uid);
                    message.put("text", text);
                    message.put("photoBase64", "");
                    message.put("createdAt",
                            FieldValue.serverTimestamp());
                    db().collection("access_board_chats").document(id)
                            .collection("messages").add(message)
                            .addOnSuccessListener(y ->
                                    openChat(otherUid, otherName,
                                            otherNumber))
                            .addOnFailureListener(e -> toast(
                                    "Pedido criado, mas a mensagem "
                                            + "não foi. Tente de novo."));
                })
                .addOnFailureListener(e ->
                        toast("Não consegui enviar o pedido agora."));
    }

    private void sendMessage(String id, String text, String photo64) {
        String photo = photo64;
        if (text.isEmpty() && !pendingChatPhoto.isEmpty()) {
            photo = pendingChatPhoto;
            pendingChatPhoto = "";
        }
        if (text.isEmpty() && photo.isEmpty()) return;
        Map<String, Object> message = new HashMap<>();
        message.put("fromUid", uid);
        message.put("text", text);
        message.put("photoBase64", photo);
        message.put("createdAt", FieldValue.serverTimestamp());
        db().collection("access_board_chats").document(id)
                .collection("messages").add(message)
                .addOnFailureListener(e ->
                        toast("Mensagem não enviada. Tente de novo."));
        Map<String, Object> chat = new HashMap<>();
        chat.put("lastText", text.isEmpty() ? "📷 Foto" : text);
        chat.put("updatedAt", FieldValue.serverTimestamp());
        db().collection("access_board_chats").document(id)
                .update(chat);
    }

    private void listenMessages(LinearLayout messages, String id, int gen) {
        if (chatListener != null) chatListener.remove();
        chatListener = db().collection("access_board_chats").document(id)
                .collection("messages")
                .orderBy("createdAt",
                        com.google.firebase.firestore.Query.Direction.ASCENDING)
                .limit(100)
                .addSnapshotListener((snap, error) -> {
                    if (snap == null || gen != screenGen) return;
                    messages.removeAllViews();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        boolean mine = uid.equals(doc.getString("fromUid"));
                        LinearLayout card = card();
                        String body = safe(doc.getString("text"));
                        if (!body.isEmpty())
                            card.addView(text((mine ? "Você: " : "")
                                    + body, "#111118", 16, false));
                        String photo64 = safe(doc.getString("photoBase64"));
                        if (!photo64.isEmpty()) {
                            ImageView image = thumb(photo64, 220);
                            LinearLayout.LayoutParams ip =
                                    new LinearLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            dp(220));
                            ip.setMargins(0, dp(8), 0, 0);
                            image.setLayoutParams(ip);
                            card.addView(image);
                        }
                        messages.addView(card);
                    }
                });
    }

    // ---------- foto ----------

    private void pickPhoto(int maxChars, PhotoCallback callback) {
        photoMaxChars = maxChars;
        photoCallback = callback;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(intent, REQ_PHOTO);
        } catch (Exception e) {
            toast("Não consegui abrir a galeria.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode,
                                    Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PHOTO || resultCode != RESULT_OK
                || data == null || data.getData() == null
                || photoCallback == null) return;
        final Uri uri = data.getData();
        final PhotoCallback callback = photoCallback;
        final int maxChars = photoMaxChars;
        photoCallback = null;
        toast("Preparando a foto…");
        new Thread(() -> {
            String base64 = encodePhoto(uri, maxChars);
            runOnUiThread(() -> {
                if (base64 == null || base64.isEmpty()) {
                    toast("Foto grande demais. Escolha outra.");
                    return;
                }
                callback.onPhoto(base64);
            });
        }).start();
    }

    private String encodePhoto(Uri uri, int maxChars) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            Bitmap photo = BitmapFactory.decodeStream(in);
            if (photo == null) return null;
            int[] sides = {960, 720, 540, 400, 300};
            int[] qualities = {80, 65, 50, 40, 30};
            for (int maxSide : sides) {
                Bitmap scaled = photo;
                int w = photo.getWidth();
                int h = photo.getHeight();
                if (Math.max(w, h) > maxSide) {
                    float scale = (float) maxSide / Math.max(w, h);
                    scaled = Bitmap.createScaledBitmap(photo,
                            Math.max(2, Math.round(w * scale)),
                            Math.max(2, Math.round(h * scale)), true);
                }
                for (int quality : qualities) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    scaled.compress(Bitmap.CompressFormat.JPEG,
                            quality, out);
                    String encoded = android.util.Base64.encodeToString(
                            out.toByteArray(),
                            android.util.Base64.NO_WRAP);
                    if (encoded.length() <= maxChars) return encoded;
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    private Bitmap decodePhoto(String base64) {
        try {
            if (base64 == null || base64.isEmpty()) return null;
            byte[] bytes = android.util.Base64.decode(base64,
                    android.util.Base64.DEFAULT);
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (Exception e) {
            return null;
        }
    }

    private ImageView thumb(String base64, int sizeDp) {
        ImageView image = new ImageView(this);
        image.setBackgroundColor(Color.rgb(220, 220, 232));
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setLayoutParams(new LinearLayout.LayoutParams(
                dp(sizeDp), dp(sizeDp)));
        Bitmap bitmap = decodePhoto(base64);
        if (bitmap != null) image.setImageBitmap(bitmap);
        return image;
    }

    // ---------- utilidades ----------

    private int newScreen() {
        screenGen++;
        if (chatListener != null) {
            chatListener.remove();
            chatListener = null;
        }
        root.removeAllViews();
        return screenGen;
    }

    private void header(String title, Runnable back) {
        if (back != null) {
            Button backButton = button("← Voltar", false);
            backButton.setOnClickListener(v -> back.run());
            root.addView(backButton);
        }
        TextView view = text(title, "#FFFFFF", 28, true);
        view.setPadding(0, dp(14), 0, dp(6));
        root.addView(view);
    }

    private void addSection(String title) {
        TextView view = text(title, "#FFFFFF", 21, true);
        view.setPadding(0, dp(22), 0, dp(6));
        root.addView(view);
    }

    private void addText(String value, String color, int size) {
        TextView view = text(value, color, size, false);
        view.setPadding(0, dp(6), 0, 0);
        root.addView(view);
    }

    private TextView text(String value, String color, int size,
                          boolean bold) {
        TextView view = new TextView(this);
        view.setText(value == null ? "" : value);
        view.setTextColor(Color.parseColor(color));
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setLineSpacing(0, 1.12f);
        return view;
    }

    private EditText input(String hint, String value) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setText(value == null ? "" : value);
        input.setSingleLine(true);
        input.setTextColor(Color.rgb(17, 17, 24));
        input.setHintTextColor(Color.rgb(119, 119, 119));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(10));
        input.setBackground(bg);
        input.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(10), 0, 0);
        input.setLayoutParams(params);
        return input;
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(17);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(primary ? Color.WHITE
                : Color.rgb(20, 20, 35));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(primary ? Color.rgb(211, 0, 0)
                : Color.rgb(230, 230, 242));
        bg.setCornerRadius(dp(12));
        button.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        params.setMargins(0, dp(12), 0, 0);
        button.setLayoutParams(params);
        return button;
    }

    private LinearLayout iconButton(String icon, String label,
                                    Runnable action) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(14), dp(6), dp(14), dp(6));
        TextView iconView = text(icon, "#FFFFFF", 30, false);
        iconView.setGravity(Gravity.CENTER);
        box.addView(iconView);
        TextView labelView = text(label, "#D8D8E8", 13, true);
        labelView.setGravity(Gravity.CENTER);
        box.addView(labelView);
        box.setOnClickListener(v -> action.run());
        return box;
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(14));
        card.setBackground(bg);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(12), 0, 0);
        card.setLayoutParams(params);
        return card;
    }

    private void sortByCreatedDesc(List<DocumentSnapshot> docs) {
        Collections.sort(docs, (a, b) -> Long.compare(
                createdMillis(b), createdMillis(a)));
    }

    private long createdMillis(DocumentSnapshot doc) {
        try {
            com.google.firebase.Timestamp ts =
                    doc.getTimestamp("createdAt");
            return ts == null ? 0L : ts.toDate().getTime();
        } catch (Exception e) {
            return 0L;
        }
    }

    private int ageFromBirth(String value) {
        try {
            String[] parts = value.trim().split("/");
            if (parts.length != 3) return -1;
            int day = Integer.parseInt(parts[0].trim());
            int month = Integer.parseInt(parts[1].trim());
            int year = Integer.parseInt(parts[2].trim());
            if (year < 1900 || month < 1 || month > 12
                    || day < 1 || day > 31) return -1;
            Calendar birth = Calendar.getInstance();
            birth.setLenient(false);
            birth.set(year, month - 1, day, 0, 0, 0);
            birth.getTime(); // valida a data
            Calendar now = Calendar.getInstance();
            int age = now.get(Calendar.YEAR) - year;
            if (now.get(Calendar.MONTH) < month - 1
                    || (now.get(Calendar.MONTH) == month - 1
                            && now.get(Calendar.DAY_OF_MONTH) < day))
                age--;
            return age;
        } catch (Exception e) {
            return -1;
        }
    }

    private boolean cpfValid(String cpf) {
        if (cpf == null || cpf.length() != 11) return false;
        boolean allSame = true;
        for (int i = 1; i < 11; i++)
            if (cpf.charAt(i) != cpf.charAt(0)) allSame = false;
        if (allSame) return false;
        for (int check = 9; check <= 10; check++) {
            int sum = 0;
            for (int i = 0; i < check; i++)
                sum += (cpf.charAt(i) - '0') * (check + 1 - i);
            int digit = (sum * 10) % 11;
            if (digit == 10) digit = 0;
            if (digit != cpf.charAt(check) - '0') return false;
        }
        return true;
    }

    private String onlyDigits(String value) {
        return value == null ? "" : value.replaceAll("[^0-9]", "");
    }

    private int parseInt(String value) {
        try {
            return Integer.parseInt(onlyDigits(value));
        } catch (Exception e) {
            return -1;
        }
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest)
                hex.append(String.format(Locale.ROOT, "%02x", b));
            return hex.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private String safe(String value) { return value == null ? "" : value; }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private int dp(int value) {
        return Math.round(value
                * getResources().getDisplayMetrics().density);
    }
}
