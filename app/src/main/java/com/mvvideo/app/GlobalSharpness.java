package com.mvvideo.app;

import android.content.Context;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.view.View;

import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

// 0.47.80 (Marco): nitidez global da ViaLáxia.
//
// A tela privada Acesso de Marco Lopes grava o ajuste em
// config/appSharpness no Firebase. Todos os aplicativos
// escutam esse documento em tempo real, guardam o valor no
// aparelho (para abrir já ajustado, mesmo sem internet) e
// aplicam na hora, sem precisar fechar e abrir.
//
// Quem pode gravar é só o Marco nº 1: isso é conferido nas
// regras do Firestore (isDeveloperMarco), não só aqui no
// celular. A leitura é pública para todo aplicativo detectar
// a mudança, logado ou não.
public final class GlobalSharpness {
    public static final String PREF_KEY =
            "developer_sharpness_percent";
    public static final String COLLECTION = "config";
    public static final String DOCUMENT = "appSharpness";
    public static final String FIELD = "sharpnessPercent";
    public static final int MIN_PERCENT = -50;
    public static final int MAX_PERCENT = 50;
    public static final int STEP_PERCENT = 10;

    public interface Listener {
        // exists=false: ainda não há documento no Firebase;
        // percent é o valor guardado neste aparelho.
        // pendingWrites=true: eco local de uma gravação que
        // ainda está a caminho do servidor.
        void onSharpness(int percent, boolean exists,
                boolean pendingWrites);
    }

    private GlobalSharpness() {
    }

    public static int normalize(int percent) {
        int clamped = Math.max(MIN_PERCENT,
                Math.min(MAX_PERCENT, percent));
        return Math.round(clamped / (float) STEP_PERCENT)
                * STEP_PERCENT;
    }

    public static int current(Context context) {
        try {
            return normalize(VideoStore.prefs(context)
                    .getInt(PREF_KEY, 0));
        } catch (Exception ignored) {
            return 0;
        }
    }

    public static void saveLocal(Context context, int percent) {
        try {
            VideoStore.prefs(context).edit()
                    .putInt(PREF_KEY, normalize(percent))
                    .apply();
        } catch (Exception ignored) {
        }
    }

    // Mesmo efeito seguro de antes: contraste/cor por matriz
    // em camada de hardware, sem filtro pesado por quadro e
    // sem mexer no arquivo do vídeo. A resolução preferida
    // dos próximos players também acompanha o valor guardado.
    public static void apply(int percent, View... views) {
        int sharpness = normalize(percent);
        try {
            if (sharpness == 0) {
                for (View view : views) {
                    if (view != null) {
                        view.setLayerType(
                                View.LAYER_TYPE_NONE, null);
                    }
                }
                return;
            }
            float contrast = 1f + sharpness / 250f;
            float translate = (-0.5f * contrast + 0.5f) * 255f;
            ColorMatrix matrix = new ColorMatrix();
            matrix.setSaturation(1f + sharpness / 200f);
            ColorMatrix contrastMatrix = new ColorMatrix(
                    new float[]{
                            contrast, 0, 0, 0, translate,
                            0, contrast, 0, 0, translate,
                            0, 0, contrast, 0, translate,
                            0, 0, 0, 1, 0});
            matrix.postConcat(contrastMatrix);
            Paint paint = new Paint();
            paint.setColorFilter(
                    new ColorMatrixColorFilter(matrix));
            for (View view : views) {
                if (view != null) {
                    view.setLayerType(
                            View.LAYER_TYPE_HARDWARE, paint);
                }
            }
        } catch (Throwable ignored) {
            // Se o aparelho recusar a camada, o app segue normal.
        }
    }

    // Ouvinte em tempo real de um documento só: leve, sem
    // ficar perguntando. Cada mudança do Marco chega aqui e
    // já fica guardada no aparelho antes de avisar a tela.
    public static ListenerRegistration listen(Context context,
            Listener listener) {
        Context appContext = context.getApplicationContext();
        try {
            return FirebaseFirestore.getInstance()
                    .collection(COLLECTION).document(DOCUMENT)
                    .addSnapshotListener((doc, error) -> {
                        if (error != null || doc == null) return;
                        boolean pending = doc.getMetadata() != null
                                && doc.getMetadata()
                                        .hasPendingWrites();
                        if (!doc.exists()) {
                            listener.onSharpness(
                                    current(appContext),
                                    false, pending);
                            return;
                        }
                        Long value = doc.getLong(FIELD);
                        if (value == null) return;
                        int percent = normalize(
                                value.intValue());
                        saveLocal(appContext, percent);
                        listener.onSharpness(
                                percent, true, pending);
                    });
        } catch (Exception ignored) {
            return null;
        }
    }

    // Gravação do Marco: manda na mesma hora. Sem internet, o
    // Firestore guarda a gravação e entrega quando voltar;
    // os outros aplicativos detectam assim que ela chegar.
    public static void publish(int percent, String uid,
            Runnable onSuccess,
            Consumer<Exception> onFailure) {
        Map<String, Object> data = new HashMap<>();
        data.put(FIELD, normalize(percent));
        data.put("updatedBy", uid == null ? "" : uid);
        data.put("updatedAt", FieldValue.serverTimestamp());
        try {
            FirebaseFirestore.getInstance()
                    .collection(COLLECTION).document(DOCUMENT)
                    .set(data)
                    .addOnSuccessListener(ignored -> {
                        if (onSuccess != null) onSuccess.run();
                    })
                    .addOnFailureListener(error -> {
                        if (onFailure != null) {
                            onFailure.accept(error);
                        }
                    });
        } catch (Exception error) {
            if (onFailure != null) onFailure.accept(error);
        }
    }
}
