package com.mvvideo.app;

/**
 * Porta de entrada para guardar vídeos de usuários fora do Firebase Storage.
 *
 * O Firebase Storage do projeto MV VIDEO exige o plano Blaze (faturamento),
 * que o dono não ativou. O caminho gratuito escolhido está documentado em
 * docs/VIDEO_STORAGE.md: armazenamento de objetos com plano gratuito sem
 * cartão (ex.: Supabase Storage ou Backblaze B2) + função de servidor que
 * valida o login do Firebase e entrega uma URL de upload assinada, de uso
 * único e curta duração, para o caminho videos/{uid}/{videoId}/...
 *
 * Regras inegociáveis:
 * - Nenhum segredo (chave de serviço, token mestre) dentro do APK.
 * - Upload só com conta logada e só para a própria pasta.
 * - Limite de tamanho/tipo conferido no servidor e no bucket.
 * - Vídeo entra como pending_review; só aparece para outras pessoas depois
 *   da moderação aprovar.
 * - Plano gratuito tem limite (não é ilimitado): ao encher, novos uploads
 *   param com aviso claro, sem cobrança escondida.
 *
 * Enquanto o endpoint de URL assinada não for configurado pelo dono,
 * isConfigured() retorna false e o aplicativo mantém os vídeos neste
 * aparelho, sem fingir envio.
 */
final class VideoStorageGateway {
    /** Endpoint HTTPS da função que entrega URL de upload assinada. Vazio = desligado. */
    static final String SIGNED_UPLOAD_ENDPOINT = "";

    /** Limite inicial por vídeo no plano gratuito (conferir também no bucket). */
    static final long MAX_VIDEO_BYTES = 50L * 1024L * 1024L;

    private VideoStorageGateway() {}

    static boolean isConfigured() {
        return SIGNED_UPLOAD_ENDPOINT.startsWith("https://");
    }

    static String statusText() {
        if (isConfigured()) {
            return "Armazenamento de vídeos ligado por URL assinada (sem segredo no aplicativo).";
        }
        return "Vídeos de usuários ainda ficam neste aparelho: o Firebase Storage pede plano "
                + "Blaze e o armazenamento gratuito com URL assinada ainda não foi configurado "
                + "(ver docs/VIDEO_STORAGE.md no código).";
    }

    /** Caminho padrão do arquivo, igual ao usado nas regras do Firestore. */
    static String storagePath(String uid, String videoId, String fileName) {
        String safeName = fileName == null ? "video.mp4"
                : fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        if (!safeName.toLowerCase(java.util.Locale.ROOT).endsWith(".mp4")) safeName += ".mp4";
        return "videos/" + uid + "/" + videoId + "/" + safeName;
    }

    static String validateUpload(long sizeBytes, String mimeType) {
        if (!isConfigured()) return statusText();
        if (sizeBytes <= 0) return "Não consegui ler o tamanho do vídeo.";
        if (sizeBytes > MAX_VIDEO_BYTES) {
            return "Vídeo grande demais para o plano gratuito (máximo 50 MB). Grave mais curto ou com qualidade menor.";
        }
        if (mimeType != null && !mimeType.startsWith("video/")) {
            return "Só dá para publicar arquivo de vídeo.";
        }
        return null;
    }
}
