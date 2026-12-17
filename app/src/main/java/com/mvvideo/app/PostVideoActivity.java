package com.mvvideo.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

public class PostVideoActivity extends Activity {
    private static final int REQ_GALLERY = 51;
    private static final int REQ_CAMERA = 52;
    private static final int REQ_CAMERA_PERMISSION = 53;
    private static final int REQ_MUSIC = 54;

    private ImageView preview;
    private TextView selectedText;
    private EditText titleInput;
    private EditText captionInput;
    private EditText categoryInput;
    private Button publishButton;
    private Uri selectedVideo;
    private Switch allowDownload;
    private Switch allowAudioDownload;
    private Switch allowVideoOnlyDownload;
    private Switch aiContent;
    private Switch aiInterference;
    private Switch violatesGuidelines;
    private Switch forbidShare;
    private Switch forbidComments;
    // Efeitos simples de prévia + música do aparelho.
    private String effectLight = "";
    private float previewZoom = 1f;
    private int backgroundIndex = 0;
    private boolean browsOn = false;
    private boolean lipsOn = false;
    private boolean maskOn = false;
    private String postMode = "";
    private int durationSeconds = 180;
    private Uri selectedMusic;
    private String selectedMusicName = "";
    private MediaPlayer musicPlayer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_post_video);
        preview = findViewById(R.id.preview_image);
        selectedText = findViewById(R.id.selected_video_text);
        titleInput = findViewById(R.id.video_title);
        captionInput = findViewById(R.id.video_caption);
        categoryInput = findViewById(R.id.video_category);
        allowDownload = findViewById(R.id.allow_download);
        allowAudioDownload = findViewById(R.id.allow_audio_download);
        allowVideoOnlyDownload = findViewById(R.id.allow_video_only_download);
        aiContent = findViewById(R.id.ai_content);
        aiInterference = findViewById(R.id.ai_interference);
        violatesGuidelines = findViewById(R.id.violates_guidelines);
        forbidShare = findViewById(R.id.forbid_share);
        forbidComments = findViewById(R.id.forbid_comments);

        Button gallery = findViewById(R.id.choose_gallery);
        Button camera = findViewById(R.id.open_camera);
        Button publish = findViewById(R.id.publish_video);
        publishButton = publish;

        postMode = getIntent().getStringExtra("mode");
        if (postMode == null) postMode = "";
        durationSeconds = getIntent().getIntExtra("durationSeconds", 180);
        if ("album".equals(postMode)) {
            selectedText.setText("Álbum: escolha um vídeo ou foto da galeria.");
        } else if ("long".equals(postMode)) {
            selectedText.setText("Vídeo longo: grave com a câmera, máximo 6 minutos.");
        } else if ("short".equals(postMode)) {
            selectedText.setText("Vídeo curto: grave com a câmera, máximo 60 segundos.");
        } else if ("montage".equals(postMode)) {
            selectedText.setText("Montagem: escolha/grave, use efeitos, colagem, "
                    + "fotos, batom, máscara e escreva nome/localização.");
            findViewById(R.id.montage_name).setVisibility(android.view.View.VISIBLE);
            findViewById(R.id.montage_location).setVisibility(android.view.View.VISIBLE);
        }
        String presetCategory = getIntent().getStringExtra("category");
        if (presetCategory != null && !presetCategory.isEmpty() && categoryInput != null) {
            categoryInput.setText(presetCategory);
            selectedText.setText("Publique sua música ou vídeo com foto. Título vazio usa seu nome.");
        }
        gallery.setOnClickListener(v -> chooseGallery());
        camera.setOnClickListener(v -> openCamera());
        setupEffects();
        publish.setOnClickListener(v -> verifyThenPublish());
        if ("album".equals(postMode) || "montage".equals(postMode)) {
            preview.post(this::chooseGallery);
        } else if ("long".equals(postMode) || "short".equals(postMode)) {
            preview.post(this::openCamera);
        }
    }


    // Efeitos simples e viáveis na prévia: luz clara/amarela/verde,
    // zoom/distância, fundo/moldura, sobrancelha e batom. Não é editor
    // profissional: o efeito escolhido fica registrado junto do vídeo
    // (legenda) e ainda não é gravado dentro do arquivo.
    private void setupEffects() {
        FrameLayout frame = findViewById(R.id.preview_frame);
        TextView brows = findViewById(R.id.effect_brows);
        TextView lips = findViewById(R.id.effect_lips);
        findViewById(R.id.fx_light_clear).setOnClickListener(v -> {
            effectLight = "luz clara";
            preview.setColorFilter(Color.argb(70, 255, 255, 255),
                    PorterDuff.Mode.SRC_ATOP);
            toastEffect();
        });
        findViewById(R.id.fx_light_yellow).setOnClickListener(v -> {
            effectLight = "luz amarela";
            preview.setColorFilter(Color.argb(90, 255, 213, 79),
                    PorterDuff.Mode.SRC_ATOP);
            toastEffect();
        });
        findViewById(R.id.fx_light_green).setOnClickListener(v -> {
            effectLight = "luz verde";
            preview.setColorFilter(Color.argb(90, 105, 240, 174),
                    PorterDuff.Mode.SRC_ATOP);
            toastEffect();
        });
        findViewById(R.id.fx_light_none).setOnClickListener(v -> {
            effectLight = "";
            preview.clearColorFilter();
            toastEffect();
        });
        findViewById(R.id.fx_zoom_in).setOnClickListener(v -> {
            previewZoom = Math.min(2.2f, previewZoom + 0.3f);
            preview.setScaleX(previewZoom);
            preview.setScaleY(previewZoom);
            toastEffect();
        });
        findViewById(R.id.fx_zoom_out).setOnClickListener(v -> {
            previewZoom = Math.max(0.7f, previewZoom - 0.3f);
            preview.setScaleX(previewZoom);
            preview.setScaleY(previewZoom);
            toastEffect();
        });
        int[] backgrounds = {Color.BLACK, Color.rgb(27, 94, 32),
                Color.rgb(74, 20, 140), Color.rgb(13, 71, 161),
                Color.rgb(62, 39, 35), Color.rgb(0, 105, 92)};
        String[] backgroundNames = {"fundo preto", "fundo verde",
                "fundo roxo", "fundo azul", "fundo marrom", "fundo verde-água"};
        findViewById(R.id.fx_bg).setOnClickListener(v -> {
            backgroundIndex = (backgroundIndex + 1) % backgrounds.length;
            if (frame != null) {
                frame.setBackgroundColor(backgrounds[backgroundIndex]);
                int pad = Math.round(14 * getResources().getDisplayMetrics().density);
                frame.setPadding(pad, pad, pad, pad);
            }
            Toast.makeText(this, "Fundo da prévia: "
                    + backgroundNames[backgroundIndex] + ".", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.fx_brows).setOnClickListener(v -> {
            browsOn = !browsOn;
            if (brows != null) brows.setVisibility(
                    browsOn ? android.view.View.VISIBLE : android.view.View.GONE);
            toastEffect();
        });
        findViewById(R.id.fx_lips).setOnClickListener(v -> {
            lipsOn = !lipsOn;
            if (lips != null) lips.setVisibility(
                    lipsOn ? android.view.View.VISIBLE : android.view.View.GONE);
            toastEffect();
        });
        TextView mask = findViewById(R.id.effect_mask);
        findViewById(R.id.fx_mask).setOnClickListener(v -> {
            maskOn = !maskOn;
            if (mask != null) mask.setVisibility(
                    maskOn ? android.view.View.VISIBLE : android.view.View.GONE);
            toastEffect();
        });
        findViewById(R.id.choose_music).setOnClickListener(v -> chooseMusic());
    }

    private void toastEffect() {
        Toast.makeText(this, "Efeito na prévia: " + effectSummary()
                + ". Fica registrado junto do vídeo.",
                Toast.LENGTH_SHORT).show();
    }

    private String effectSummary() {
        StringBuilder summary = new StringBuilder();
        if (!effectLight.isEmpty()) summary.append(effectLight);
        if (previewZoom != 1f) {
            if (summary.length() > 0) summary.append(", ");
            summary.append(previewZoom > 1f ? "zoom aproximado" : "zoom afastado");
        }
        if (backgroundIndex != 0) {
            if (summary.length() > 0) summary.append(", ");
            summary.append("fundo alterado");
        }
        if (browsOn) {
            if (summary.length() > 0) summary.append(", ");
            summary.append("sobrancelha");
        }
        if (lipsOn) {
            if (summary.length() > 0) summary.append(", ");
            summary.append("batom");
        }
        if (maskOn) {
            if (summary.length() > 0) summary.append(", ");
            summary.append("máscara");
        }
        if ("montage".equals(postMode)) {
            if (summary.length() > 0) summary.append(", ");
            summary.append("montagem/colagem");
        }
        return summary.length() == 0 ? "nenhum" : summary.toString();
    }

    // Música só do próprio dispositivo: toca na prévia e fica registrada
    // junto do vídeo. Direitos autorais são responsabilidade de quem
    // publica (só música própria ou com licença).
    private void chooseMusic() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQ_MUSIC);
    }

    private void playMusicPreview(Uri uri) {
        stopMusicPreview();
        try {
            musicPlayer = new MediaPlayer();
            musicPlayer.setDataSource(this, uri);
            musicPlayer.setLooping(true);
            musicPlayer.prepareAsync();
            musicPlayer.setOnPreparedListener(player -> player.start());
        } catch (Exception e) {
            Toast.makeText(this, "Não deu para tocar esta música do aparelho.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void stopMusicPreview() {
        if (musicPlayer != null) {
            try { musicPlayer.stop(); } catch (Exception ignored) {}
            try { musicPlayer.release(); } catch (Exception ignored) {}
            musicPlayer = null;
        }
    }

    @Override
    protected void onDestroy() {
        stopMusicPreview();
        super.onDestroy();
    }

    private void chooseGallery() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQ_GALLERY);
    }

    private void openCamera() {
        // Câmera e microfone só são pedidos agora, ao tocar em gravar — nunca ao abrir o aplicativo.
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, REQ_CAMERA_PERMISSION);
            return;
        }
        Intent intent = new Intent(MediaStore.ACTION_VIDEO_CAPTURE);
        intent.putExtra(MediaStore.EXTRA_DURATION_LIMIT, durationSeconds);
        if (intent.resolveActivity(getPackageManager()) == null) {
            Toast.makeText(this, "Não encontrei aplicativo de câmera neste celular.", Toast.LENGTH_LONG).show();
            return;
        }
        startActivityForResult(intent, REQ_CAMERA);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_CAMERA_PERMISSION
                && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (grantResults.length < 2 || grantResults[1] != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Microfone não liberado: o vídeo pode ficar sem som. Você pode liberar depois nas configurações.", Toast.LENGTH_LONG).show();
            }
            openCamera();
        } else if (requestCode == REQ_CAMERA_PERMISSION) {
            Toast.makeText(this, "Sem permissão da câmera, escolha um vídeo da galeria. O restante continua funcionando.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (requestCode == REQ_MUSIC) {
            selectedMusic = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(
                        selectedMusic, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
            selectedMusicName = musicName(selectedMusic);
            TextView musicText = findViewById(R.id.music_text);
            if (musicText != null) {
                musicText.setText("🎵 Música do aparelho: " + selectedMusicName
                        + " — tocando na prévia e registrada junto do vídeo. "
                        + "Direitos autorais são responsabilidade de quem publica.");
            }
            playMusicPreview(selectedMusic);
            return;
        }
        if (requestCode != REQ_GALLERY && requestCode != REQ_CAMERA) return;

        selectedVideo = data.getData();
        if (requestCode == REQ_GALLERY) {
            try {
                getContentResolver().takePersistableUriPermission(
                        selectedVideo, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
        }
        selectedText.setText("Vídeo escolhido. Título é opcional: vazio usa seu nome.");
        loadThumbnail(selectedVideo);
    }

    private String musicName(Uri uri) {
        try (android.database.Cursor cursor = getContentResolver().query(
                uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(
                        android.provider.OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String name = cursor.getString(index);
                    if (name != null && !name.trim().isEmpty()) return name.trim();
                }
            }
        } catch (Exception ignored) {}
        return "música do aparelho";
    }

    private void loadThumbnail(Uri uri) {
        new Thread(() -> {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(this, uri);
                Bitmap bitmap = retriever.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (bitmap != null) runOnUiThread(() -> preview.setImageBitmap(bitmap));
            } catch (Exception ignored) {
            } finally {
                try { retriever.release(); } catch (Exception ignored) {}
            }
        }).start();
    }

    private String normalizeCategory(String value) {
        String key = PublicProfileSearch.searchKey(value);
        if (key.contains("musica") || key.contains("forro") || key.contains("teclado")
                || key.contains("piseiro") || key.contains("arrocha")) return "Músicas";
        if (key.contains("triste")) return "Tristeza";
        if (key.contains("comedia") || key.contains("risada")) return "Comédia";
        if (key.contains("aprenda") || key.contains("ensina") || key.contains("fazer")) {
            return "Aprenda a fazer";
        }
        return "Alegria";
    }

    // 0.47.37: ao clicar na barrinha de publicar, o Via Láxia
    // tem até 5 segundos para verificar o vídeo (título,
    // descrição e nome do arquivo). Conteúdo ilícito
    // (pornô/nudez/parte íntima) é barrado antes de publicar e
    // a barrinha volta a ficar verde, sem nenhum anúncio.
    // Se estiver ok, publica normal.
    private boolean verifyingPublish = false;

    private void verifyThenPublish() {
        if (verifyingPublish) return;
        if (selectedVideo == null) {
            save(false);
            return;
        }
        verifyingPublish = true;
        final CharSequence originalText = publishButton == null
                ? "" : publishButton.getText();
        if (publishButton != null) {
            publishButton.setEnabled(false);
            publishButton.setText("Verificando o vídeo...");
        }
        final String title = titleInput == null ? ""
                : titleInput.getText().toString();
        final String caption = captionInput == null ? ""
                : captionInput.getText().toString();
        final Uri uri = selectedVideo;
        new Thread(() -> {
            long started = System.currentTimeMillis();
            String fileName = "";
            try (android.database.Cursor cursor = getContentResolver()
                    .query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(
                            android.provider.OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) fileName = cursor.getString(idx);
                }
            } catch (Exception ignored) { }
            if (fileName == null) fileName = uri.toString();
            boolean illicit = ModerationStore.containsProhibitedText(
                    title, caption, fileName);
            // Verificação rápida, sem passar de 5 segundos.
            long elapsed = System.currentTimeMillis() - started;
            if (elapsed < 700) {
                try { Thread.sleep(700 - elapsed); }
                catch (Exception ignored) { }
            }
            runOnUiThread(() -> {
                verifyingPublish = false;
                if (publishButton != null) {
                    publishButton.setEnabled(true);
                    publishButton.setText(originalText);
                }
                if (illicit) {
                    // Barrado em silêncio: barrinha verde de novo,
                    // nenhum anúncio na tela.
                    return;
                }
                save(false);
            });
        }).start();
    }

    private void save(boolean draft) {
        if (!draft && ModerationStore.isSuspended(this)) {
            Toast.makeText(this, ModerationStore.suspensionMessage(this), Toast.LENGTH_LONG).show();
            return;
        }
        if (!draft && ModerationStore.isBannedLocally(this)) {
            Toast.makeText(this, "Conta bloqueada por moderação: não pode publicar. "
                    + "Persistência em nudez/conteúdo sexual pode banir a conta.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!draft && violatesGuidelines != null && violatesGuidelines.isChecked()) {
            Toast.makeText(this, "Este vídeo viola as diretrizes e não pode "
                    + "ser publicado. Tire a marcação só se ele estiver "
                    + "dentro das regras.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (selectedVideo == null) {
            Toast.makeText(this, "Escolha ou grave um vídeo primeiro.", Toast.LENGTH_LONG).show();
            return;
        }
        String title = CleanText.clean(titleInput.getText().toString().trim());
        // Sem título, o título é o nome do dono: o vídeo abre e aparece certo.
        if (title.isEmpty() || "Vídeo sem título".equals(title)) {
            title = VideoStore.prefs(this).getString("profile_name", "Meu perfil");
            if (title.trim().isEmpty()) title = "Meu perfil";
        }
        String caption = CleanText.clean(captionInput.getText().toString().trim());
        // 0.47.31 (moderação): nudez, sem camisa ou sexualização
        // de menor não publica. Tema sexual com vestimenta
        // adequada, sem partes íntimas, pode publicar.
        if (!draft && ModerationStore.containsProhibitedText(
                title, caption)) {
            // Barrado em silêncio, sem anúncio (0.47.37).
            return;
        }
        String effects = effectSummary();
        if (!"nenhum".equals(effects)) {
            caption = (caption.isEmpty() ? "" : caption + "\n")
                    + "✨ Efeitos: " + effects + ".";
        }
        if ("montage".equals(postMode)) {
            EditText montageName = findViewById(R.id.montage_name);
            EditText montageLocation = findViewById(R.id.montage_location);
            String writtenName = montageName == null ? ""
                    : CleanText.clean(montageName.getText().toString().trim());
            String writtenLocation = montageLocation == null ? ""
                    : CleanText.clean(montageLocation.getText().toString().trim());
            if (!writtenName.isEmpty()) {
                caption = (caption.isEmpty() ? "" : caption + "\n")
                        + "✍️ " + writtenName;
            }
            if (!writtenLocation.isEmpty()) {
                caption = (caption.isEmpty() ? "" : caption + "\n")
                        + "📍 " + writtenLocation;
            }
        }
        if (!selectedMusicName.isEmpty()) {
            caption = (caption.isEmpty() ? "" : caption + "\n")
                    + "🎵 Música do aparelho: " + selectedMusicName + ".";
        }
        long now = System.currentTimeMillis();
        VideoStore.VideoItem item = new VideoStore.VideoItem(
                selectedVideo.toString(), title, caption, draft, now);
        item.ownerName = VideoStore.prefs(this).getString("profile_name", "Meu perfil");
        item.ownerPhotoUri = VideoStore.prefs(this).getString("profile_photo", "");
        item.own = true;
        item.status = draft ? "draft" : "pending_review";
        item.allowDownload = allowDownload.isChecked();
        item.allowAudioDownload = allowAudioDownload != null && allowAudioDownload.isChecked();
        item.allowVideoOnlyDownload = allowVideoOnlyDownload != null && allowVideoOnlyDownload.isChecked();
        item.aiContent = aiContent.isChecked();
        item.aiInterference = aiInterference != null && aiInterference.isChecked();
        item.violatesGuidelines = violatesGuidelines != null && violatesGuidelines.isChecked();
        item.forbidShare = forbidShare != null && forbidShare.isChecked();
        item.forbidComments = forbidComments != null && forbidComments.isChecked();
        String category = categoryInput == null ? "" : categoryInput.getText().toString().trim();
        item.category = normalizeCategory(category);
        item.ownerUsername = ProfileStore.normalizeUsername(
                VideoStore.prefs(this).getString("profile_username", ""));
        item.ownerId = AccountSync.isSignedIn() ? AccountSync.currentUid() : "me_local";
        item.accountUid = AccountSync.isSignedIn() ? AccountSync.currentUid() : "";
        item.syncState = "local";
        // Copia o arquivo para dentro do aplicativo: o endereço temporário
        // da galeria/câmera pode expirar e o vídeo "sumia" ao voltar depois.
        if (publishButton != null) publishButton.setEnabled(false);
        Toast.makeText(this, draft ? "Salvando rascunho..." : "Publicando...",
                Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String copied = copyVideoIntoApp(item.id, selectedVideo);
            if (!copied.isEmpty()) item.uri = copied;
            runOnUiThread(() -> saveCopied(item, draft));
        }).start();
    }

    private String copyVideoIntoApp(String videoId, Uri source) {
        try {
            File dir = new File(getFilesDir(), "videos");
            if (!dir.exists()) dir.mkdirs();
            File target = new File(dir, videoId + ".mp4");
            try (InputStream input = getContentResolver().openInputStream(source);
                 OutputStream output = new FileOutputStream(target)) {
                if (input == null) return "";
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
                output.flush();
            }
            return Uri.fromFile(target).toString();
        } catch (Exception ignored) {
            return "";
        }
    }

    private void saveCopied(VideoStore.VideoItem item, boolean draft) {
        VideoStore.add(this, item);
        if (draft) {
            Toast.makeText(this, "Rascunho salvo neste aparelho.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        // Registra metadados públicos no Firestore (dono, título, legenda,
        // categoria, baixar, IA, status de análise). O arquivo continua
        // neste aparelho até ligar o armazenamento gratuito sem cartão.
        Toast.makeText(this, "Registrando no servidor...", Toast.LENGTH_SHORT).show();
        RemoteVideos.registerPublished(this, item, new RemoteVideos.RegisterCallback() {
            @Override public void onRegistered(String message) {
                Toast.makeText(PostVideoActivity.this, message
                        + " Nudez ou conteúdo sexual continua proibido e pode ser "
                        + "retirado pela moderação, com suspensão de 7 dias.",
                        Toast.LENGTH_LONG).show();
                finish();
            }
            @Override public void onPending(String message) {
                Toast.makeText(PostVideoActivity.this, message, Toast.LENGTH_LONG).show();
                finish();
            }
        });
    }
}
