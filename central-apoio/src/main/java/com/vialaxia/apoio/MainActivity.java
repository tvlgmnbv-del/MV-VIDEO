package com.vialaxia.apoio;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
public class MainActivity extends Activity {
    private TextView status;
    private static final String CANAL = "apoio";
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { montar(); } catch (Throwable e) { erro(e); }
    }
    private void montar() {
        criarCanal();
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setGravity(Gravity.CENTER_HORIZONTAL);
        raiz.setPadding(56, 90, 56, 56);
        raiz.setBackgroundColor(Color.rgb(10, 35, 90));
        TextView titulo = texto("Apoio", 42, Color.WHITE, true);
        TextView sub = texto("FIREBASE", 22, Color.rgb(255, 205, 60), true);
        TextView corpo = texto("Aplicativo de notificação de apoio do Via Láxia.\n\nSe você está vendo esta tela, o aplicativo abriu direitinho. Aperte o botão abaixo para testar a notificação com som.", 18, Color.WHITE, false);
        corpo.setPadding(0, 48, 0, 48);
        Button permitir = botao("Permitir notificações");
        permitir.setOnClickListener(v -> { try { pedirPermissao(); } catch (Throwable e) { erro(e); } });
        Button testar = botao("Testar notificação");
        testar.setOnClickListener(v -> { try { notificar(); } catch (Throwable e) { erro(e); } });
        status = texto("", 16, Color.rgb(180, 220, 255), false);
        status.setPadding(0, 40, 0, 0);
        raiz.addView(titulo); raiz.addView(sub); raiz.addView(corpo);
        raiz.addView(permitir); raiz.addView(testar); raiz.addView(status);
        setContentView(raiz);
        status.setText(temPermissao() ? "Notificações permitidas. Pode testar." : "Toque em Permitir notificações primeiro.");
    }
    private TextView texto(String t, int sp, int cor, boolean negrito) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextSize(sp); v.setTextColor(cor);
        v.setGravity(Gravity.CENTER);
        if (negrito) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    private Button botao(String t) {
        Button b = new Button(this);
        b.setText(t); b.setTextSize(19);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.setMargins(0, 14, 0, 14); b.setLayoutParams(p);
        return b;
    }
    private void criarCanal() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CANAL, "Apoio", NotificationManager.IMPORTANCE_HIGH);
            c.setDescription("Notificações de apoio do Via Láxia");
            c.enableVibration(true);
            getSystemService(NotificationManager.class).createNotificationChannel(c);
        }
    }
    private boolean temPermissao() {
        return Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") == 0;
    }
    private void pedirPermissao() {
        if (Build.VERSION.SDK_INT >= 33 && !temPermissao())
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        else if (status != null) status.setText("Notificações já permitidas. Pode testar.");
    }
    @Override public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        super.onRequestPermissionsResult(req, p, r);
        if (status != null) status.setText(temPermissao()
            ? "Permitido! Agora aperte Testar notificação."
            : "Não foi permitido. Toque em Permitir notificações e aceite.");
    }
    private void notificar() {
        if (!temPermissao()) { pedirPermissao(); return; }
        criarCanal();
        Intent i = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, i,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        Notification n = nb.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Apoio Via Láxia")
            .setContentText("Funcionou! A notificação de apoio chegou.")
            .setStyle(new Notification.BigTextStyle().bigText("Funcionou! A notificação de apoio chegou. Na próxima versão, as mensagens de suporte chegam aqui pelo Firebase."))
            .setContentIntent(pi).setAutoCancel(true)
            .setDefaults(Notification.DEFAULT_ALL).build();
        getSystemService(NotificationManager.class).notify(1, n);
        if (status != null) status.setText("Notificação enviada! Veja no topo da tela.");
    }
    private void erro(Throwable e) {
        try {
            TextView v = new TextView(this);
            v.setText("Deu um erro, mas o aplicativo não fechou:\n\n" + e);
            v.setTextSize(17); v.setPadding(48, 48, 48, 48);
            setContentView(v);
        } catch (Throwable ignored) {}
    }
}
