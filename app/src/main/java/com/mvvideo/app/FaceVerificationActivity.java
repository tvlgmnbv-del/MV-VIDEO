package com.mvvideo.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.FaceDetector;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.storage.StorageMetadata;

import java.io.ByteArrayOutputStream;
import java.util.Collections;

/**
 * Verificação facial logo depois do login/cadastro com e-mail e senha.
 *
 * Consentimento primeiro: a câmera só liga depois de a pessoa tocar em
 * "Permitir" e liberar a permissão do Android. A prévia fica visível para
 * ela o tempo todo, com botão para cancelar. Nada de câmera escondida.
 *
 * Ao confirmar, a presença do rosto é conferida neste aparelho e a foto
 * recortada é enviada somente para a área privada do dono no Firebase
 * Storage (users/{uid}/private/face/verification.jpg): nunca pública,
 * nunca no perfil, sem cópia guardada no aparelho/APK e sem base64 no
 * Firestore. O status privado vai para users/{uid}/private/faceVerification.
 * A comparação de contas duplicadas é só do servidor/serviço facial e ainda
 * NÃO está ativa. Se o Storage/regras ainda não estiverem ligados no
 * Firebase, a tela avisa que o envio ficou pendente, sem fingir que a foto
 * já foi enviada ou comparada.
 */
public class FaceVerificationActivity extends Activity {
    private static final int REQ_FACE_CAMERA = 71;

    private LinearLayout content;
    private TextureView preview;
    private TextView status;
    private Button confirmButton;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private HandlerThread thread;
    private Handler handler;
    private boolean consentGiven;
    private long consentAt;
    private byte[] pendingFaceJpeg;
    private boolean uploading;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(43, 26, 18));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(24), dp(20), dp(24));
        scroll.addView(content);
        setContentView(scroll);
        showConsent();
    }

    private void showConsent() {
        consentGiven = false;
        content.removeAllViews();
        content.addView(title("Verificação facial"));
        content.addView(body("Para confirmar que você é uma pessoa de verdade e ajudar a evitar "
                + "a mesma pessoa criar várias contas com outros e-mails, o Via Láxia pede uma "
                + "verificação do rosto logo depois do cadastro."));
        content.addView(body("Como funciona:\n"
                + "• A câmera só liga se você tocar em Permitir.\n"
                + "• Você vê sua imagem na tela o tempo todo. Nada escondido.\n"
                + "• Ao confirmar o rosto, a foto é enviada para a área privada da sua "
                + "conta no Firebase, só para evitar a mesma pessoa criar várias contas "
                + "com outros e-mails.\n"
                + "• Essa foto nunca aparece no perfil, nunca é pública e não fica "
                + "guardada neste aparelho.\n"
                + "• A comparação de contas duplicadas é só do servidor facial e ainda "
                + "não está ativa; se o armazenamento privado ainda não estiver ligado "
                + "no Firebase, a tela avisa que o envio ficou pendente."));
        content.addView(body("Sem concluir a verificação, não dá para terminar o cadastro, "
                + "publicar vídeo nem fazer live. Você pode ler os Termos antes de decidir."));

        Button allow = bigButton("Permitir e ligar a câmera", true);
        allow.setOnClickListener(v -> {
            consentGiven = true;
            consentAt = System.currentTimeMillis();
            VideoStore.prefs(this).edit()
                    .putLong("face_consent_at", consentAt)
                    .apply();
            if (checkSelfPermission(Manifest.permission.CAMERA)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_FACE_CAMERA);
            } else {
                showCamera();
            }
        });
        content.addView(allow);

        Button deny = bigButton("Não permitir", false);
        deny.setOnClickListener(v -> showDenied());
        content.addView(deny);
        content.addView(termsButton());
        content.addView(signOutButton());
    }

    private void showDenied() {
        closeCamera();
        content.removeAllViews();
        content.addView(title("Verificação não concluída"));
        content.addView(body("Sem a verificação facial, o cadastro não termina: não dá para "
                + "publicar vídeo nem fazer live no Via Láxia. Isso ajuda a confirmar que cada "
                + "conta é de uma pessoa de verdade e evita contas duplicadas."));
        content.addView(body("Você pode ler os Termos com calma e voltar quando quiser. "
                + "A câmera continua desligada."));
        Button retry = bigButton("Permitir agora", true);
        retry.setOnClickListener(v -> showConsent());
        content.addView(retry);
        content.addView(termsButton());
        content.addView(signOutButton());
    }

    private void showCamera() {
        content.removeAllViews();
        content.addView(title("Olhe para a câmera"));
        content.addView(body("Deixe o rosto bem visível, com boa luz, e toque em "
                + "\"Confirmar meu rosto\". Você está vendo sua imagem agora; ao "
                + "confirmar, a foto vai só para a área privada da sua conta no "
                + "Firebase e não fica guardada neste aparelho."));
        preview = new TextureView(this);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(340));
        previewParams.setMargins(0, dp(14), 0, 0);
        preview.setLayoutParams(previewParams);
        content.addView(preview);
        status = body("Preparando a câmera da frente...");
        content.addView(status);
        confirmButton = bigButton("Confirmar meu rosto", true);
        confirmButton.setEnabled(false);
        confirmButton.setOnClickListener(v -> confirmFace());
        content.addView(confirmButton);
        Button cancel = bigButton("Cancelar (desligar a câmera)", false);
        cancel.setOnClickListener(v -> showDenied());
        content.addView(cancel);
        content.addView(termsButton());

        if (preview.isAvailable()) {
            openCamera();
        } else {
            preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
                    openCamera();
                }
                @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {}
                @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) { return true; }
                @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
            });
        }
    }

    private void openCamera() {
        if (!consentGiven) return;
        try {
            thread = new HandlerThread("via-like-face");
            thread.start();
            handler = new Handler(thread.getLooper());
            CameraManager manager = (CameraManager) getSystemService(CAMERA_SERVICE);
            String cameraId = chooseFrontCamera(manager);
            if (cameraId == null) {
                status.setText("Não encontrei câmera neste celular. Sem câmera, a verificação "
                        + "não conclui e publicar/live continuam bloqueados.");
                return;
            }
            manager.openCamera(cameraId, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice device) {
                    camera = device;
                    startPreview();
                }
                @Override public void onDisconnected(CameraDevice device) {
                    device.close();
                    camera = null;
                }
                @Override public void onError(CameraDevice device, int error) {
                    device.close();
                    camera = null;
                    runOnUiThread(() -> {
                        if (status != null) status.setText(
                                "Não consegui abrir a câmera. Toque em Cancelar e tente de novo.");
                    });
                }
            }, handler);
        } catch (Exception e) {
            if (status != null) status.setText(
                    "Não consegui abrir a câmera. Toque em Cancelar e tente de novo.");
        }
    }

    private String chooseFrontCamera(CameraManager manager) throws CameraAccessException {
        String fallback = null;
        for (String id : manager.getCameraIdList()) {
            if (fallback == null) fallback = id;
            Integer facing = manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING);
            if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) return id;
        }
        return fallback;
    }

    private void startPreview() {
        try {
            SurfaceTexture texture = preview.getSurfaceTexture();
            if (texture == null || camera == null) return;
            texture.setDefaultBufferSize(1280, 960);
            Surface surface = new Surface(texture);
            CaptureRequest.Builder builder =
                    camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            builder.addTarget(surface);
            camera.createCaptureSession(Collections.singletonList(surface),
                    new CameraCaptureSession.StateCallback() {
                        @Override public void onConfigured(CameraCaptureSession captureSession) {
                            session = captureSession;
                            try {
                                builder.set(CaptureRequest.CONTROL_AF_MODE,
                                        CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                session.setRepeatingRequest(builder.build(), null, handler);
                                runOnUiThread(() -> {
                                    if (status != null) status.setText(
                                            "Câmera ligada e visível para você. "
                                                    + "Centralize o rosto e confirme.");
                                    if (confirmButton != null) confirmButton.setEnabled(true);
                                });
                            } catch (Exception ignored) {
                            }
                        }
                        @Override public void onConfigureFailed(CameraCaptureSession captureSession) {
                            runOnUiThread(() -> {
                                if (status != null) status.setText(
                                        "Não consegui mostrar a câmera. Toque em Cancelar e tente de novo.");
                            });
                        }
                    }, handler);
        } catch (Exception ignored) {
        }
    }

    private void confirmFace() {
        if (uploading) return;
        Bitmap frame = null;
        Bitmap scaled = null;
        Bitmap rgb565 = null;
        Bitmap cropped = null;
        try {
            frame = preview.getBitmap();
            if (frame == null) {
                status.setText("Ainda não vi imagem da câmera. Espere um instante e tente de novo.");
                return;
            }
            int targetWidth = 320;
            int targetHeight = Math.max(2,
                    Math.round(targetWidth * frame.getHeight() / (float) frame.getWidth()));
            scaled = Bitmap.createScaledBitmap(frame, targetWidth, targetHeight, true);
            rgb565 = scaled.copy(Bitmap.Config.RGB_565, false);
            FaceDetector detector = new FaceDetector(rgb565.getWidth(), rgb565.getHeight(), 1);
            FaceDetector.Face[] faces = new FaceDetector.Face[1];
            int found = detector.findFaces(rgb565, faces);
            if (found >= 1 && faces[0] != null && faces[0].confidence() >= 0.3f) {
                cropped = cropAroundFace(frame, scaled, faces[0]);
                pendingFaceJpeg = toJpeg(cropped);
                if (pendingFaceJpeg == null || pendingFaceJpeg.length == 0) {
                    status.setText("Não consegui preparar a foto. Tente confirmar de novo.");
                    return;
                }
                uploadFacePhoto();
            } else {
                status.setText("Não consegui ver um rosto com clareza. Chegue mais perto, "
                        + "olhe direto para a câmera, melhore a luz e toque em confirmar de novo.");
            }
        } catch (Exception e) {
            status.setText("Não consegui conferir agora. Tente de novo com o rosto bem visível.");
        } finally {
            // Nenhuma cópia da foto fica guardada no aparelho: só os bytes em
            // memória, até enviar ou a pessoa sair desta tela.
            if (cropped != null) cropped.recycle();
            if (rgb565 != null) rgb565.recycle();
            if (scaled != null && scaled != rgb565) scaled.recycle();
            if (frame != null && frame != scaled) frame.recycle();
        }
    }

    /** Recorta em volta do rosto para enviar só o necessário, sem o fundo todo. */
    private Bitmap cropAroundFace(Bitmap frame, Bitmap scaled, FaceDetector.Face face) {
        PointF midpoint = new PointF();
        face.getMidPoint(midpoint);
        float scaleX = frame.getWidth() / (float) scaled.getWidth();
        float scaleY = frame.getHeight() / (float) scaled.getHeight();
        float centerX = midpoint.x * scaleX;
        float centerY = midpoint.y * scaleY;
        float size = Math.max(face.eyesDistance() * scaleX * 4.5f,
                Math.min(frame.getWidth(), frame.getHeight()) * 0.45f);
        size = Math.min(size, Math.min(frame.getWidth(), frame.getHeight()));
        int left = Math.round(centerX - size / 2f);
        int top = Math.round(centerY - size / 2f);
        Rect rect = new Rect(left, top, left + Math.round(size), top + Math.round(size));
        rect.left = Math.max(0, Math.min(rect.left, frame.getWidth() - 1));
        rect.top = Math.max(0, Math.min(rect.top, frame.getHeight() - 1));
        rect.right = Math.max(rect.left + 1, Math.min(rect.right, frame.getWidth()));
        rect.bottom = Math.max(rect.top + 1, Math.min(rect.bottom, frame.getHeight()));
        Bitmap crop = Bitmap.createBitmap(frame, rect.left, rect.top,
                rect.width(), rect.height());
        int maxSide = 512;
        if (crop.getWidth() > maxSide || crop.getHeight() > maxSide) {
            float ratio = maxSide / (float) Math.max(crop.getWidth(), crop.getHeight());
            Bitmap resized = Bitmap.createScaledBitmap(crop,
                    Math.max(1, Math.round(crop.getWidth() * ratio)),
                    Math.max(1, Math.round(crop.getHeight() * ratio)), true);
            if (resized != crop) crop.recycle();
            return resized;
        }
        return crop;
    }

    private byte[] toJpeg(Bitmap bitmap) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)) return null;
        return out.toByteArray();
    }

    /**
     * Envia a foto somente para a área privada do dono no Firebase Storage.
     * Se o Storage/regras ainda não estiverem ativos, avisa na tela e deixa
     * tentar de novo, sem fingir que enviou.
     */
    private void uploadFacePhoto() {
        String uid = AccountSync.currentUid();
        if (uid == null || uid.isEmpty() || pendingFaceJpeg == null) {
            showUploadPending();
            return;
        }
        uploading = true;
        if (confirmButton != null) confirmButton.setEnabled(false);
        if (status != null) status.setText(
                "Rosto confirmado. Enviando a foto para a área privada da sua conta...");
        long consent = consentAt > 0 ? consentAt
                : VideoStore.prefs(this).getLong("face_consent_at", System.currentTimeMillis());
        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType("image/jpeg")
                .setCustomMetadata("purpose", "face_verification")
                .setCustomMetadata("consentAt", String.valueOf(consent))
                .build();
        FirebaseBackend.facePhotoReference(uid)
                .putBytes(pendingFaceJpeg, metadata)
                .addOnSuccessListener(task -> {
                    uploading = false;
                    writeFaceStatus(uid, consent, true);
                    finishVerified(true);
                })
                .addOnFailureListener(e -> {
                    uploading = false;
                    writeFaceStatus(uid, consent, false);
                    showUploadPending();
                });
    }

    /** Status privado no Firestore, sem foto nem base64. */
    private void writeFaceStatus(String uid, long consent, boolean photoUploaded) {
        try {
            FirebaseBackend.faceVerificationDocument(uid).set(
                    FirebaseBackend.faceVerificationPayload(uid, consent, photoUploaded,
                            photoUploaded ? System.currentTimeMillis() : 0L));
        } catch (Exception ignored) {
        }
    }

    private void showUploadPending() {
        closeCamera();
        content.removeAllViews();
        content.addView(title("Foto ainda não enviada"));
        content.addView(body("Seu rosto foi confirmado, mas a foto ainda não foi enviada "
                + "para a área privada da sua conta no Firebase. Isso acontece enquanto o "
                + "armazenamento privado e as regras de segurança não forem ligados no "
                + "Firebase do Via Láxia."));
        content.addView(body("A foto não ficou guardada neste aparelho e a comparação de "
                + "contas duplicadas ainda não está ativa. Você pode tentar enviar de novo "
                + "agora ou continuar por enquanto; quando o Firebase estiver ligado, a "
                + "verificação será pedida de novo para enviar a foto."));
        Button retry = bigButton("Tentar enviar de novo", true);
        retry.setOnClickListener(v -> {
            if (pendingFaceJpeg != null) {
                content.removeAllViews();
                content.addView(title("Enviando foto privada"));
                status = body("Tentando enviar para a área privada da sua conta...");
                content.addView(status);
                confirmButton = null;
                uploadFacePhoto();
            } else {
                showConsent();
            }
        });
        content.addView(retry);
        Button continueButton = bigButton("Continuar por enquanto", false);
        continueButton.setOnClickListener(v -> finishVerified(false));
        content.addView(continueButton);
        content.addView(termsButton());
        content.addView(signOutButton());
    }

    private void finishVerified(boolean photoUploaded) {
        long now = System.currentTimeMillis();
        VideoStore.prefs(this).edit()
                .putString("face_verified_uid", AccountSync.currentUid())
                .putBoolean("face_verified_" + AccountSync.currentUid(), true)
                .putString("face_photo_upload_status_" + AccountSync.currentUid(),
                        photoUploaded ? "uploaded" : "pending")
                .putLong("face_verified_at", now)
                .putString("face_verification_status", photoUploaded
                        ? "photo_uploaded_pending_duplicate_check"
                        : "photo_upload_pending_firebase_activation")
                .putString("face_photo_upload_status", photoUploaded ? "uploaded" : "pending")
                .apply();
        pendingFaceJpeg = null;
        closeCamera();
        Toast.makeText(this, photoUploaded
                        ? "Foto enviada para a área privada da sua conta. Obrigado! "
                                + "A comparação de contas duplicadas liga junto com o servidor facial."
                        : "Rosto confirmado. A foto ficou pendente de envio até o Firebase "
                                + "estar ligado.",
                Toast.LENGTH_LONG).show();
        setResult(RESULT_OK);
        finish();
    }

    private Button termsButton() {
        Button terms = bigButton("Ler os Termos e a Política", false);
        terms.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Termos e Política do Via Láxia")
                .setMessage(ModerationStore.TERMS_TEXT)
                .setPositiveButton("Fechar", null)
                .show());
        return terms;
    }

    private Button signOutButton() {
        Button signOut = bigButton("Sair da conta", false);
        signOut.setOnClickListener(v -> {
            pendingFaceJpeg = null;
            closeCamera();
            AccountSync.signOut();
            setResult(RESULT_CANCELED);
            finish();
        });
        return signOut;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_FACE_CAMERA) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted && consentGiven) {
                showCamera();
            } else {
                consentGiven = false;
                showDenied();
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (uploading) return;
        // Voltar não pula a verificação: mostra a explicação, com Termos livres.
        if (pendingFaceJpeg != null) {
            showUploadPending();
        } else {
            showDenied();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        closeCamera();
    }

    private void closeCamera() {
        try {
            if (session != null) session.close();
        } catch (Exception ignored) {
        }
        session = null;
        try {
            if (camera != null) camera.close();
        } catch (Exception ignored) {
        }
        camera = null;
        if (thread != null) {
            thread.quitSafely();
            thread = null;
        }
        handler = null;
    }

    private TextView title(String value) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(Color.rgb(245, 233, 220));
        view.setTextSize(26);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setGravity(Gravity.CENTER);
        view.setPadding(0, dp(6), 0, dp(10));
        return view;
    }

    private TextView body(String value) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(Color.rgb(216, 195, 176));
        view.setTextSize(16);
        view.setLineSpacing(0, 1.15f);
        view.setPadding(0, dp(8), 0, dp(8));
        return view;
    }

    private Button bigButton(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(17);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(primary ? Color.rgb(23, 56, 74) : Color.rgb(245, 233, 220));
        button.setBackgroundResource(primary
                ? R.drawable.bg_button_light_blue : R.drawable.bg_button_soft_outline);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(58));
        params.setMargins(0, dp(12), 0, 0);
        button.setLayoutParams(params);
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
