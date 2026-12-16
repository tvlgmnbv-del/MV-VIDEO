package com.vialaxia.central;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Configurações da central.
 *
 * - Toque da notificação: abre o seletor de som do Android
 *   (ACTION_RINGTONE_PICKER). O som escolhido é guardado e usado em
 *   todas as notificações de usuário novo; o canal é recriado para o
 *   som valer no Android 8+.
 * - E-mail do administrador: só para mostrar na tela (o envio das
 *   notificações é pelo tópico central_admin, não por e-mail).
 */
public class SettingsActivity extends Activity {
    private static final int REQ_RINGTONE = 1;
    private TextView soundView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0B1E3A"));
        root.setPadding(24, 24, 24, 24);

        TextView title = new TextView(this);
        title.setText("Configurações");
        title.setTextSize(24);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        TextView soundLabel = new TextView(this);
        soundLabel.setText("Toque quando entrar um usuário novo:");
        soundLabel.setTextColor(Color.WHITE);
        root.addView(soundLabel);

        soundView = new TextView(this);
        soundView.setTextColor(Color.parseColor("#9FB6D8"));
        root.addView(soundView);
        refreshSoundLabel();

        Button pickBtn = new Button(this);
        pickBtn.setText("Escolher o toque");
        pickBtn.setOnClickListener(v -> {
            Intent i = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
            i.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION);
            i.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Toque da central");
            SharedPreferences prefs = CentralApp.prefs(this);
            String cur = prefs.getString(CentralApp.KEY_SOUND_URI, null);
            if (cur != null && !cur.isEmpty()) {
                i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(cur));
            }
            startActivityForResult(i, REQ_RINGTONE);
        });
        root.addView(pickBtn);

        TextView emailLabel = new TextView(this);
        emailLabel.setText("E-mail do administrador (só para mostrar):");
        emailLabel.setTextColor(Color.WHITE);
        root.addView(emailLabel);
        EditText emailInput = new EditText(this);
        emailInput.setHint("marcolopesvanescaviera2@gmail.com");
        emailInput.setTextColor(Color.WHITE);
        emailInput.setHintTextColor(Color.GRAY);
        emailInput.setText(CentralApp.prefs(this).getString(CentralApp.KEY_ADMIN_EMAIL, ""));
        root.addView(emailInput);

        Button saveBtn = new Button(this);
        saveBtn.setText("Salvar");
        saveBtn.setOnClickListener(v -> {
            CentralApp.prefs(this).edit()
                    .putString(CentralApp.KEY_ADMIN_EMAIL, emailInput.getText().toString().trim())
                    .apply();
            Toast.makeText(this, "Salvo.", Toast.LENGTH_SHORT).show();
            finish();
        });
        root.addView(saveBtn);

        TextView info = new TextView(this);
        info.setText("Firebase: " + (CentralApp.isFirebaseReady()
                ? "ligado (mv-video-d3ed0)."
                : "NÃO configurado. Falta a chave da central — ver FIREBASE_SETUP.md."));
        info.setTextColor(Color.parseColor("#9FB6D8"));
        root.addView(info);

        setContentView(root);
    }

    private void refreshSoundLabel() {
        String cur = CentralApp.prefs(this).getString(CentralApp.KEY_SOUND_URI, null);
        if (cur == null || cur.isEmpty()) {
            soundView.setText("Toque atual: som padrão do sistema.");
            return;
        }
        Uri uri = Uri.parse(cur);
        String name = RingtoneManager.getRingtone(this, uri) == null ? cur
                : String.valueOf(RingtoneManager.getRingtone(this, uri).getTitle(this));
        soundView.setText("Toque atual: " + name);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_RINGTONE && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            if (uri != null) {
                CentralApp.prefs(this).edit().putString(CentralApp.KEY_SOUND_URI, uri.toString()).apply();
                CentralMessagingService.recreateChannel(this);
                refreshSoundLabel();
                Toast.makeText(this, "Toque escolhido.", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
