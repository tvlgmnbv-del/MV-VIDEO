package com.mvvideo.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.ActionCodeSettings;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.OAuthProvider;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Conta real do Via Láxia: Firebase Auth (Google, link por e-mail e
 * e-mail/senha antigo) + perfil no Firestore.
 *
 * Estado do projeto MV VIDEO (confirmado em 2026-12-13):
 * - Authentication com e-mail/senha: ATIVO.
 * - Cloud Firestore criado em modo de produção.
 * - As regras fechadas (firestore.rules) ainda precisam ser publicadas no
 *   console; até lá o Firestore nega leitura/escrita e a sincronização
 *   retorna erro claro, sem fingir que salvou. O uso local continua normal.
 * - Firebase Storage exige plano Blaze; vídeos de usuários não sobem por ele
 *   nesta etapa (ver docs/VIDEO_STORAGE.md).
 *
 * A senha nunca é guardada no aparelho nem enviada para o Firestore; quem
 * cuida dela é o Firebase Auth.
 */
final class AccountSync {
    interface Callback {
        void onSuccess(String message);
        void onError(String message);
    }

    private AccountSync() {}

    static FirebaseUser currentUser() {
        try {
            return FirebaseAuth.getInstance().getCurrentUser();
        } catch (Exception ignored) {
            return null;
        }
    }

    static boolean isSignedIn() {
        return currentUser() != null;
    }

    static String currentUid() {
        FirebaseUser user = currentUser();
        return user == null ? "" : user.getUid();
    }

    static String currentEmail() {
        FirebaseUser user = currentUser();
        return user == null || user.getEmail() == null ? "" : user.getEmail();
    }

    /** Conta registrada de verdade: e-mail confirmado, não anônima. */
    static boolean hasRegisteredEmail() {
        FirebaseUser user = currentUser();
        return user != null && !user.isAnonymous()
                && user.getEmail() != null && !user.getEmail().trim().isEmpty();
    }

    static boolean isAnonymous() {
        FirebaseUser user = currentUser();
        return user != null && user.isAnonymous();
    }

    /**
     * Identidade segura por trás do aplicativo: ninguém precisa fazer
     * login para ver vídeos. Se ainda não houver conta, cria uma conta
     * anônima do Firebase para publicar/seguir/mensagem com identidade
     * própria, sem pedir e-mail/senha no início. Ela pode ser vinculada
     * depois a Google/e-mail sem trocar o uid. Se o provedor anônimo
     * ainda não estiver liberado no Firebase, o uso local continua.
     */
    static void ensureAnonymousIdentity(Callback callback) {
        if (isSignedIn()) {
            callback.onSuccess("Identidade do aparelho pronta.");
            return;
        }
        try {
            FirebaseAuth.getInstance().signInAnonymously()
                    .addOnSuccessListener(result -> callback.onSuccess(
                            "Identidade do aparelho pronta."))
                    .addOnFailureListener(e -> callback.onError(
                            "Identidade do servidor ainda não liberada; "
                                    + "o Via Láxia continua neste aparelho."));
        } catch (Exception e) {
            callback.onError("Identidade do servidor ainda não liberada; "
                    + "o Via Láxia continua neste aparelho.");
        }
    }

    static String currentDisplayName() {
        FirebaseUser user = currentUser();
        return user == null || user.getDisplayName() == null ? "" : user.getDisplayName();
    }

    /** Entrada com a conta Google pelo Firebase Auth, sem senha do Via Láxia. */
    static void signInWithGoogle(Activity activity, Callback callback) {
        try {
            OAuthProvider.Builder provider = OAuthProvider.newBuilder("google.com");
            provider.addCustomParameter("prompt", "select_account");
            FirebaseUser current = currentUser();
            if (current != null && current.isAnonymous()) {
                // Vincula o Google à conta atual: o uid NÃO muda, então
                // perfil, vídeos, comentários e curtidas continuam da
                // mesma pessoa ao desinstalar e entrar de novo.
                current.startActivityForLinkWithProvider(activity, provider.build())
                        .addOnSuccessListener(result -> callback.onSuccess(
                                "E-mail registrado nesta conta. Seus dados ficam "
                                        + "guardados no Firebase."))
                        .addOnFailureListener(e -> {
                            if (e instanceof FirebaseAuthUserCollisionException
                                    || String.valueOf(e.getMessage()).contains(
                                            "account-exists-with-different-credential")) {
                                signInWithGoogleFresh(activity, callback);
                            } else {
                                callback.onError(friendlyAuthError(e));
                            }
                        });
                return;
            }
            signInWithGoogleFresh(activity, callback);
        } catch (Exception e) {
            callback.onError(friendlyAuthError(e));
        }
    }

    // ANR (Marco): foto do perfil (decodificar, comprimir,
    // base64, restaurar arquivo) sempre em segundo plano.
    private static final java.util.concurrent.ExecutorService
            PHOTO_EXECUTOR =
            java.util.concurrent.Executors
                    .newSingleThreadExecutor(runnable -> {
                        Thread thread = new Thread(runnable,
                                "vialaxia-photo");
                        thread.setDaemon(true);
                        return thread;
                    });
    private static final android.os.Handler MAIN_HANDLER =
            new android.os.Handler(
                    android.os.Looper.getMainLooper());
    private static volatile String cachedPhotoUri;
    private static volatile String cachedPhotoData;
    private static volatile String photoComputingUri;

    private static void signInWithGoogleFresh(Activity activity, Callback callback) {
        OAuthProvider.Builder provider = OAuthProvider.newBuilder("google.com");
        provider.addCustomParameter("prompt", "select_account");
        FirebaseAuth.getInstance().startActivityForSignInWithProvider(activity, provider.build())
                .addOnSuccessListener(result -> callback.onSuccess(
                        "Login com Google feito. Bem-vindo ao Via Láxia!"))
                .addOnFailureListener(e -> callback.onError(friendlyAuthError(e)));
    }

    /** Link de entrada por e-mail: confirma que o e-mail é da pessoa, sem senha. */
    static void sendEmailSignInLink(Context context, String email, Callback callback) {
        if (email == null || email.trim().isEmpty()) {
            callback.onError("Escreva seu e-mail para receber o link de entrada.");
            return;
        }
        String cleanEmail = email.trim();
        ActionCodeSettings settings = ActionCodeSettings.newBuilder()
                .setUrl("https://mv-video-d3ed0.firebaseapp.com/vialaxia-login")
                .setHandleCodeInApp(true)
                .setAndroidPackageName("com.mvvideo.app", true, null)
                .build();
        FirebaseAuth.getInstance().sendSignInLinkToEmail(cleanEmail, settings)
                .addOnSuccessListener(unused -> {
                    VideoStore.prefs(context).edit()
                            .putString("pending_email_link_email", cleanEmail)
                            .apply();
                    callback.onSuccess("Enviamos o link de entrada para seu e-mail. "
                            + "Toque no link azul do e-mail. Se abrir o navegador, "
                            + "segure o link azul, copie, volte ao Via Láxia e toque "
                            + "em Colar link do e-mail e entrar. Confira também o spam.");
                })
                .addOnFailureListener(e -> callback.onError(friendlyAuthError(e)));
    }

    /**
     * Acha o link de entrada dentro do texto colado ou do endereço que
     * o navegador abriu. O e-mail do Firebase manda para
     * /__/auth/action?mode=signIn&oobCode=... e, quando o Android não
     * entrega direto ao aplicativo, a pessoa pode copiar esse link e
     * colar dentro do Via Láxia. Nunca pedimos esse link no chat.
     */
    static String extractEmailSignInLink(String raw) {
        if (raw == null) return "";
        String text = raw.trim();
        int start = text.indexOf("https://");
        if (start < 0) start = text.indexOf("http://");
        if (start > 0) text = text.substring(start);
        int end = text.length();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c) || c == '"' || c == '\'' || c == '<' || c == '>') {
                end = i;
                break;
            }
        }
        text = text.substring(0, end).trim();
        try {
            Uri uri = Uri.parse(text);
            for (String key : new String[]{"link", "continueUrl", "deep_link_id"}) {
                String nested = uri.getQueryParameter(key);
                if (nested != null && nested.contains("oobCode=")) {
                    return extractEmailSignInLink(nested);
                }
            }
        } catch (Exception ignored) {
        }
        return text;
    }

    static boolean isEmailSignInLink(String link) {
        try {
            String clean = extractEmailSignInLink(link);
            return !clean.isEmpty()
                    && FirebaseAuth.getInstance().isSignInWithEmailLink(clean);
        } catch (Exception ignored) {
            return false;
        }
    }

    static void completeEmailSignInLink(Context context, String link, Callback callback) {
        completeEmailSignInLink(context, link, "", callback);
    }

    static void completeEmailSignInLink(Context context, String link,
                                        String typedEmail, Callback callback) {
        String cleanLink = extractEmailSignInLink(link);
        if (!isEmailSignInLink(cleanLink)) {
            callback.onError("Esse link não é o link de entrada do Via Láxia. "
                    + "No e-mail, segure o link azul, copie, volte ao aplicativo "
                    + "e toque em Colar link do e-mail e entrar.");
            return;
        }
        SharedPreferences prefs = VideoStore.prefs(context);
        String email = prefs.getString("pending_email_link_email", "").trim();
        if (email.isEmpty() && typedEmail != null) email = typedEmail.trim();
        if (email.isEmpty()) email = prefs.getString("profile_email", "").trim();
        if (email.isEmpty() || !email.contains("@")) {
            callback.onError("Escreva o mesmo e-mail na barra acima e depois "
                    + "toque em Colar link do e-mail e entrar.");
            return;
        }
        final String linkEmail = email;
        FirebaseUser current = currentUser();
        if (current != null && current.isAnonymous()) {
            // Registra o e-mail NA conta atual (mesmo uid): nada do que a
            // pessoa já publicou/comentou/curtiu muda de dono.
            current.linkWithCredential(
                    EmailAuthProvider.getCredentialWithLink(linkEmail, cleanLink))
                    .addOnSuccessListener(result -> {
                        VideoStore.prefs(context).edit()
                                .remove("pending_email_link_email")
                                .putString("profile_email", linkEmail).apply();
                        callback.onSuccess("E-mail registrado nesta conta. "
                                + "Se desinstalar e entrar com este e-mail, "
                                + "seu perfil e seus dados voltam.");
                    })
                    .addOnFailureListener(e -> {
                        if (e instanceof FirebaseAuthUserCollisionException) {
                            // E-mail já tinha conta: entra nela (é a conta
                            // que volta ao reinstalar).
                            signInWithEmailLinkFresh(context, linkEmail, cleanLink, callback);
                        } else {
                            callback.onError(friendlyAuthError(e));
                        }
                    });
            return;
        }
        signInWithEmailLinkFresh(context, email, cleanLink, callback);
    }

    private static void signInWithEmailLinkFresh(Context context, String email,
                                                 String cleanLink, Callback callback) {
        FirebaseAuth.getInstance().signInWithEmailLink(email, cleanLink)
                .addOnSuccessListener(result -> {
                    VideoStore.prefs(context).edit()
                            .remove("pending_email_link_email")
                            .putString("profile_email", email).apply();
                    callback.onSuccess("Login pelo e-mail feito. Bem-vindo ao Via Láxia!");
                })
                .addOnFailureListener(e -> callback.onError(friendlyAuthError(e)));
    }

    static void signIn(String email, String password, Callback callback) {
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(result -> callback.onSuccess("Login feito. Bem-vindo ao Via Láxia!"))
                .addOnFailureListener(e -> callback.onError(friendlyAuthError(e)));
    }

    static void createAccount(String email, String password, Callback callback) {
        FirebaseUser current = currentUser();
        if (current != null && current.isAnonymous()) {
            // Registra e-mail/senha na conta atual, sem trocar o uid:
            // perfil, vídeos, fotos, comentários e curtidas continuam
            // ligados a esta mesma conta no Firebase.
            current.linkWithCredential(
                    EmailAuthProvider.getCredential(email.trim(), password))
                    .addOnSuccessListener(result -> callback.onSuccess(
                            "E-mail registrado nesta conta. Se desinstalar e "
                                    + "entrar com este e-mail, seus dados voltam."))
                    .addOnFailureListener(e -> {
                        if (e instanceof FirebaseAuthUserCollisionException) {
                            signIn(email, password, callback);
                        } else {
                            callback.onError(friendlyAuthError(e));
                        }
                    });
            return;
        }
        FirebaseAuth.getInstance().createUserWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(result -> callback.onSuccess("Conta criada e login feito. Bem-vindo ao Via Láxia!"))
                .addOnFailureListener(e -> callback.onError(friendlyAuthError(e)));
    }

    static void sendPasswordReset(String email, Callback callback) {
        if (email == null || email.trim().isEmpty()) {
            callback.onError("Escreva seu e-mail para receber o link de recuperar a senha.");
            return;
        }
        FirebaseAuth.getInstance().sendPasswordResetEmail(email.trim())
                .addOnSuccessListener(unused -> callback.onSuccess(
                        "Enviamos um link para recuperar a senha no seu e-mail. Confira também o spam."))
                .addOnFailureListener(e -> callback.onError(friendlyAuthError(e)));
    }

    /**
     * Senha de confirmação da conta, definida dentro do aplicativo depois
     * de entrar pelo link do e-mail/Google. Quem guarda é o Firebase Auth;
     * a senha nunca fica no aparelho nem no Firestore.
     */
    static void setAccountPassword(String password, Callback callback) {
        FirebaseUser user = currentUser();
        if (user == null) {
            callback.onError("Entre na conta primeiro para criar a senha de confirmação.");
            return;
        }
        if (password == null || password.length() < 6) {
            callback.onError("A senha de confirmação precisa de pelo menos 6 caracteres.");
            return;
        }
        boolean hasPassword = false;
        for (com.google.firebase.auth.UserInfo info : user.getProviderData()) {
            if (EmailAuthProvider.PROVIDER_ID.equals(info.getProviderId())) hasPassword = true;
        }
        if (hasPassword) {
            user.updatePassword(password)
                    .addOnSuccessListener(ignored -> callback.onSuccess(
                            "Senha de confirmação da conta atualizada."))
                    .addOnFailureListener(e -> callback.onError(friendlyAuthError(e)));
            return;
        }
        String email = currentEmail();
        if (email.isEmpty()) {
            callback.onError("Sua conta ainda não tem e-mail confirmado para criar a senha.");
            return;
        }
        user.linkWithCredential(EmailAuthProvider.getCredential(email, password))
                .addOnSuccessListener(result -> callback.onSuccess(
                        "Senha de confirmação criada. A conta agora é sua, com e-mail e senha."))
                .addOnFailureListener(e -> callback.onError(friendlyAuthError(e)));
    }


    /**
     * Apaga os dados reais desta conta no servidor, só o que as regras
     * deixam o dono apagar: perfil público, dados privados, reserva do @,
     * seguindo, bloqueios, salvos, vídeos próprios e comentários neles.
     * Mensagens enviadas e curtidas/seguidores espelhados de outras
     * pessoas não são apagáveis pelo dono nas regras atuais; o retorno
     * avisa isso sem fingir que sumiu tudo do servidor.
     */
    static void deleteAllAccountData(Context context, Callback callback) {
        FirebaseUser user = currentUser();
        if (user == null) {
            callback.onError("Entre na conta que você quer apagar primeiro.");
            return;
        }
        String uid = user.getUid();
        String username = ProfileStore.normalizeUsername(
                VideoStore.prefs(context).getString("profile_username", ""));
        List<Task<QuerySnapshot>> queries = new ArrayList<>();
        queries.add(FirebaseBackend.followingCollection(uid).get());
        queries.add(FirebaseBackend.blockedCollection(uid).get());
        queries.add(FirebaseBackend.savedVideosCollection(uid).get());
        queries.add(FirebaseBackend.videosCollection()
                .whereEqualTo("ownerUid", uid).get());
        Tasks.whenAllComplete(queries).addOnCompleteListener(ignored -> {
            List<Task<Void>> deletions = new ArrayList<>();
            List<String> videoIds = new ArrayList<>();
            for (Task<QuerySnapshot> query : queries) {
                if (!query.isSuccessful() || query.getResult() == null) continue;
                for (DocumentSnapshot doc : query.getResult().getDocuments()) {
                    deletions.add(doc.getReference().delete());
                    if (doc.getReference().getParent().getId().equals("videos")) {
                        videoIds.add(doc.getId());
                    }
                }
            }
            // Comentários nos meus vídeos: o dono pode apagar.
            List<Task<QuerySnapshot>> commentQueries = new ArrayList<>();
            for (String videoId : videoIds) {
                commentQueries.add(FirebaseBackend.commentsCollection(videoId).get());
            }
            Tasks.whenAllComplete(commentQueries).addOnCompleteListener(ignored2 -> {
                for (Task<QuerySnapshot> query : commentQueries) {
                    if (!query.isSuccessful() || query.getResult() == null) continue;
                    for (DocumentSnapshot doc : query.getResult().getDocuments()) {
                        deletions.add(doc.getReference().delete());
                    }
                }
                if (!username.isEmpty()) {
                    deletions.add(FirebaseBackend.usernameDocument(username).delete());
                }
                deletions.add(FirebaseBackend.privateAccountDocument(uid).delete());
                deletions.add(FirebaseBackend.userDocument(uid).delete());
                Tasks.whenAllComplete(deletions).addOnCompleteListener(done -> {
                    int failed = 0;
                    for (Task<Void> deletion : deletions) {
                        if (!deletion.isSuccessful()) failed++;
                    }
                    final int failedCount = failed;
                    user.delete()
                            .addOnSuccessListener(unused -> callback.onSuccess(
                                    "Conta e dados apagados. "
                                            + (failedCount > 0
                                                    ? "Alguns itens que as regras não deixam "
                                                            + "o dono apagar podem ter ficado "
                                                            + "no servidor."
                                                    : "Nada desta conta ficou no aplicativo.")))
                            .addOnFailureListener(e -> {
                                signOut();
                                callback.onError("Dados apagados e você saiu da conta. "
                                        + "Para apagar também o login, entre de novo "
                                        + "e repita em Configurações > Apagar todos "
                                        + "os dados da conta. (" + friendlyAuthError(e) + ")");
                            });
                });
            });
        });
    }

    static void signOut() {
        try {
            FirebaseAuth.getInstance().signOut();
        } catch (Exception ignored) {
        }
    }

    /**
     * Sincroniza perfil público + dados privados + reserva do @ numa única
     * transação, conforme firestore.rules. Se o @ já for de outra conta,
     * nada é gravado. Trocar de @ apaga a reserva antiga na mesma transação.
     */
    static void syncProfile(Context context, Callback callback) {
        syncProfileAttempt(context, callback, 0, 0, false);
    }

    // 0.47.11: sincronização em ETAPAS, sem transação gigante. Antes,
    // reserva do @ + perfil + contador + apagar reserva antiga iam numa
    // transação só: qualquer recusa (ex.: reserva antiga com o dono em
    // ownerUid, que as regras não deixavam apagar; contador com tipo
    // inesperado) derrubava TUDO e o perfil nunca sincronizava, em
    // todos os níveis de compatibilidade. Agora só o essencial pode
    // travar (reserva do @ e perfil público, nesta ordem); contador de
    // identificação, dados privados e apagar a reserva antiga são
    // melhor-esforço depois do perfil gravado. Recusa de permissão
    // tenta renovar o token da sessão uma vez (sessão velha/revogada
    // também volta PERMISSION_DENIED) e o erro final diz a etapa e o
    // código real, sem culpar "regras não publicadas" genericamente.
    private static void syncProfileAttempt(Context context, Callback callback,
                                           int attempt, int compatLevel,
                                           boolean tokenRefreshed) {
        FirebaseUser user = currentUser();
        if (user == null) {
            callback.onError("Perfil salvo neste aparelho; sincroniza quando a identidade do servidor estiver pronta.");
            return;
        }
        SharedPreferences prefs = VideoStore.prefs(context);
        String displayName = prefs.getString("profile_name", "Meu perfil").trim();
        if (displayName.isEmpty()) displayName = "Meu perfil";
        if (displayName.length() > 80) displayName = displayName.substring(0, 80);
        String rawUsername = prefs.getString("profile_username", "");
        String username = ProfileStore.normalizeUsername(rawUsername);
        if (ProfileStore.usernameError(username, null) != null) {
            String base = ProfileStore.usernameForOwner(displayName);
            if (base.length() < 3 || ProfileStore.usernameError(base, null) != null) {
                String emailPrefix = currentEmail().split("@")[0];
                base = ProfileStore.usernameForOwner(emailPrefix);
            }
            if (base.length() > 24) base = base.substring(0, 24).replaceAll("[._]+$", "");
            String suffix = user.getUid().replaceAll("[^a-zA-Z0-9]", "")
                    .toLowerCase(java.util.Locale.ROOT);
            if (suffix.length() > 4) suffix = suffix.substring(0, 4);
            username = base + "_" + suffix;
            if (username.length() > 30) username = username.substring(0, 30);
            username = username.replaceAll("[._]+$", "");
        }
        if (attempt > 0) {
            String suffix = user.getUid().replaceAll("[^a-zA-Z0-9]", "")
                    .toLowerCase(java.util.Locale.ROOT);
            if (suffix.length() > 4) suffix = suffix.substring(0, 4);
            String base = username.length() > 25 ? username.substring(0, 25) : username;
            base = base.replaceAll("[._]+$", "");
            username = (base + "_" + suffix + attempt);
            if (username.length() > 30) username = username.substring(0, 30);
            username = username.replaceAll("[._]+$", "");
        }
        final String syncUsername = username;
        final String syncDisplayName = displayName;
        String bio = prefs.getString("profile_bio", "").trim();
        if (bio.length() > 300) bio = bio.substring(0, 300);
        String instagram = prefs.getString("profile_instagram", "").trim().replace("@", "");
        if (!instagram.matches("[A-Za-z0-9._]*") || instagram.length() > 30) instagram = "";
        Map<String, Object> publicProfile = FirebaseBackend.userProfilePayload(
                user.getUid(), displayName, syncUsername, bio, "", instagram,
                prefs.getString("profile_twitter", "").trim().replace("@", ""),
                prefs.getString("profile_facebook", "").trim(),
                prefs.getString("profile_youtube", "").trim(),
                prefs.getString("profile_identification", "").trim(),
                prefs.getLong("profile_member_number", 0));
        if (compatLevel >= 1) {
            publicProfile.remove("searchName");
            publicProfile.remove("twitter");
            publicProfile.remove("facebook");
            publicProfile.remove("youtube");
            publicProfile.remove("identification");
            publicProfile.remove("identificationKey");
            publicProfile.remove("memberNumber");
        }
        if (compatLevel >= 2) {
            publicProfile.remove("instagram");
            publicProfile.remove("bio");
            publicProfile.remove("photoUrl");
        }
        String email = currentEmail();
        if (email.isEmpty()) email = prefs.getString("profile_email", "").trim();
        Map<String, Object> privateAccount = FirebaseBackend.privateAccountPayload(
                email,
                prefs.getString("profile_phone", "").trim(),
                prefs.getString("profile_gender", "").trim(),
                prefs.getString("profile_sign", "").trim(),
                prefs.getString("profile_nickname", "").trim(),
                prefs.getString("profile_age", "").trim());
        String birthDate = prefs.getString("profile_birth_date", "").trim();
        if (birthDate.length() > 20) birthDate = birthDate.substring(0, 20);
        privateAccount.put("birthDate", birthDate);
        String photoUri = prefs.getString("profile_photo", "");
        boolean localPhoto = photoUri != null
                && !photoUri.trim().isEmpty()
                && !photoUri.startsWith("https://");
        if (localPhoto && !photoUri.equals(cachedPhotoUri)) {
            // Primeira vez com esta foto: prepara atras e
            // retoma a sincronizacao ja com o resultado em
            // cache. Nunca decodifica/comprime na tela.
            if (!photoUri.equals(photoComputingUri)) {
                photoComputingUri = photoUri;
                android.content.Context appContext =
                        context.getApplicationContext();
                PHOTO_EXECUTOR.execute(() -> {
                    String data = profilePhotoData(
                            appContext, photoUri);
                    cachedPhotoData = data;
                    cachedPhotoUri = photoUri;
                    photoComputingUri = null;
                    MAIN_HANDLER.post(() -> syncProfileAttempt(
                            context, callback, attempt,
                            compatLevel, tokenRefreshed));
                });
            }
            return;
        }
        String photoData = localPhoto
                && cachedPhotoData != null ? cachedPhotoData : "";
        if (!photoData.isEmpty()) privateAccount.put("photoData", photoData);

        DocumentReference userDoc = FirebaseBackend.userDocument(user.getUid());
        DocumentReference privateDoc = FirebaseBackend.privateAccountDocument(user.getUid());
        DocumentReference usernameDoc = FirebaseBackend.usernameDocument(syncUsername);

        // Etapa 1 (essencial): reserva do @.
        usernameDoc.get()
                .addOnSuccessListener(existingUsername -> {
                    boolean needsWrite = true;
                    if (existingUsername.exists()) {
                        String ownerUid = textField(existingUsername, "uid");
                        String legacyOwnerUid = textField(existingUsername, "ownerUid");
                        if ((!ownerUid.isEmpty() && !user.getUid().equals(ownerUid))
                                || (!legacyOwnerUid.isEmpty()
                                    && !user.getUid().equals(legacyOwnerUid))) {
                            if (attempt < 3) {
                                syncProfileAttempt(context, callback, attempt + 1,
                                        compatLevel, tokenRefreshed);
                            } else {
                                prefs.edit().putString("profile_sync_uid", user.getUid())
                                        .putString("profile_sync_state", "pending").apply();
                                callback.onError("Perfil ainda não sincronizou: o @"
                                        + syncUsername + " já é de outra conta. "
                                        + "Escolha outro @ em Editar perfil.");
                            }
                            return;
                        }
                        needsWrite = ownerUid.isEmpty()
                                || !syncUsername.equals(
                                        existingUsername.getString("username"));
                    }
                    if (!needsWrite) {
                        writePublicProfile(context, callback, attempt, compatLevel,
                                tokenRefreshed, prefs, user, syncUsername,
                                syncDisplayName, publicProfile, privateAccount,
                                userDoc, privateDoc);
                        return;
                    }
                    usernameDoc.set(FirebaseBackend.usernamePayload(
                                    user.getUid(), syncUsername))
                            .addOnSuccessListener(done -> writePublicProfile(
                                    context, callback, attempt, compatLevel,
                                    tokenRefreshed, prefs, user, syncUsername,
                                    syncDisplayName, publicProfile, privateAccount,
                                    userDoc, privateDoc))
                            .addOnFailureListener(e -> handleSyncFailure(
                                    context, callback, attempt, compatLevel,
                                    tokenRefreshed, prefs, user,
                                    "a reserva do @" + syncUsername, e));
                })
                .addOnFailureListener(e -> handleSyncFailure(
                        context, callback, attempt, compatLevel, tokenRefreshed,
                        prefs, user, "a leitura da reserva do @" + syncUsername, e));
    }

    private static String textField(DocumentSnapshot doc, String field) {
        Object value = doc.get(field);
        return value == null ? "" : String.valueOf(value).trim();
    }

    // Etapa 2 (essencial): perfil público, preservando campos do servidor.
    private static void writePublicProfile(Context context, Callback callback,
                                           int attempt, int compatLevel,
                                           boolean tokenRefreshed,
                                           SharedPreferences prefs, FirebaseUser user,
                                           String syncUsername, String syncDisplayName,
                                           Map<String, Object> publicProfile,
                                           Map<String, Object> privateAccount,
                                           DocumentReference userDoc,
                                           DocumentReference privateDoc) {
        userDoc.get()
                .addOnSuccessListener(existingUser -> {
                    Map<String, Object> profile = new HashMap<>(publicProfile);
                    String oldUsername = "";
                    String existingIdentification = "";
                    long existingNumber = 0;
                    if (existingUser.exists()) {
                        copyIfPresent(existingUser, profile, "badge");
                        copyIfPresent(existingUser, profile, "verified");
                        copyIfPresent(existingUser, profile, "followerCount");
                        copyIfPresent(existingUser, profile, "followingCount");
                        copyIfPresent(existingUser, profile, "likeCount");
                        copyIfPresent(existingUser, profile, "createdAt");
                        copyIfPresent(existingUser, profile, "vipTier");
                        copyIfPresent(existingUser, profile, "vipSince");
                        copyIfPresent(existingUser, profile, "distributionBoost");
                        oldUsername = textField(existingUser, "username");
                        existingIdentification = textField(existingUser, "identification");
                        Long number = null;
                        try { number = existingUser.getLong("memberNumber"); }
                        catch (Exception ignored) { }
                        if (number != null) existingNumber = number;
                        // 0.47.35: quem já tem número mantém o mesmo
                        // em toda sincronização (nunca apaga nem troca).
                        if (existingNumber > 0) {
                            profile.put("memberNumber", existingNumber);
                            if (!existingIdentification.isEmpty()) {
                                String identification = existingIdentification.length() > 40
                                        ? existingIdentification.substring(0, 40)
                                        : existingIdentification;
                                profile.put("identification", identification);
                                profile.put("identificationKey",
                                        ProfileStore.identificationKey(identification));
                            }
                        }
                    } else {
                        profile.put("badge", "Novo criador");
                        profile.put("verified", false);
                        profile.put("followerCount", 0);
                        profile.put("followingCount", 0);
                        profile.put("likeCount", 0);
                        profile.put("createdAt", FieldValue.serverTimestamp());
                    }
                    final String previousUsername = oldUsername;
                    final String keptIdentification = existingIdentification;
                    final long keptNumber = existingNumber;
                    userDoc.set(profile)
                            .addOnSuccessListener(done -> {
                                // Melhor-esforço, nunca trava o perfil já gravado:
                                // apagar reserva antiga, contador/identificação
                                // e dados privados.
                                deleteOldReservation(user, previousUsername, syncUsername);
                                if (compatLevel == 0 && keptNumber <= 0) {
                                    assignIdentification(prefs, user, syncDisplayName, userDoc);
                                }
                                privateDoc.set(privateAccount)
                                        .addOnSuccessListener(ignored -> finishProfileSync(
                                                prefs, user, syncUsername,
                                                keptIdentification, keptNumber, callback))
                                        .addOnFailureListener(privateError -> {
                                            Map<String, Object> corePrivate = new HashMap<>();
                                            corePrivate.put("email", privateAccount.get("email"));
                                            corePrivate.put("phone", privateAccount.get("phone"));
                                            corePrivate.put("gender", privateAccount.get("gender"));
                                            corePrivate.put("sign", privateAccount.get("sign"));
                                            corePrivate.put("updatedAt",
                                                    FieldValue.serverTimestamp());
                                            privateDoc.set(corePrivate)
                                                    .addOnCompleteListener(ignored ->
                                                            finishProfileSync(prefs, user,
                                                                    syncUsername,
                                                                    keptIdentification,
                                                                    keptNumber, callback));
                                        });
                            })
                            .addOnFailureListener(e -> handleSyncFailure(
                                    context, callback, attempt, compatLevel,
                                    tokenRefreshed, prefs, user,
                                    "o perfil público", e));
                })
                .addOnFailureListener(e -> handleSyncFailure(
                        context, callback, attempt, compatLevel, tokenRefreshed,
                        prefs, user, "a leitura do perfil público", e));
    }

    private static void deleteOldReservation(FirebaseUser user, String oldUsername,
                                             String syncUsername) {
        if (oldUsername == null || oldUsername.isEmpty()
                || oldUsername.equals(syncUsername)) return;
        try {
            DocumentReference oldDoc = FirebaseBackend.usernameDocument(oldUsername);
            oldDoc.get().addOnSuccessListener(snap -> {
                if (snap.exists()
                        && (user.getUid().equals(textField(snap, "uid"))
                            || user.getUid().equals(textField(snap, "ownerUid")))) {
                    oldDoc.delete();
                }
            });
        } catch (Exception ignored) { }
    }

    // 0.47.35: número único sequencial de usuário (nº de entrada),
    // atribuído de forma atômica: contador + perfil na MESMA transação.
    // Quem já tem número mantém o seu para sempre; dois registros ao
    // mesmo tempo nunca pegam o mesmo número; se a rede falhar, nada é
    // gravado pela metade (a transação inteira volta atrás) e a próxima
    // sincronização tenta de novo sem duplicar.
    private static void assignIdentification(SharedPreferences prefs, FirebaseUser user,
                                             String displayName,
                                             DocumentReference userDoc) {
        try {
            DocumentReference counterDoc = FirebaseBackend.firestore()
                    .collection("config").document("userCounter");
            FirebaseBackend.firestore().runTransaction(transaction -> {
                DocumentSnapshot existing = transaction.get(userDoc);
                long kept = 0;
                if (existing.exists()) {
                    try {
                        Long n = existing.getLong("memberNumber");
                        if (n != null) kept = n;
                    } catch (Exception ignored) { }
                }
                if (kept > 0) return kept;
                DocumentSnapshot counter = transaction.get(counterDoc);
                long next = 1;
                if (counter.exists()) {
                    Long count = null;
                    try { count = counter.getLong("count"); }
                    catch (Exception ignored) { }
                    if (count != null) next = Math.max(1, count + 1);
                }
                Map<String, Object> counterData = new HashMap<>();
                counterData.put("count", next);
                counterData.put("updatedAt", FieldValue.serverTimestamp());
                transaction.set(counterDoc, counterData);
                String identification =
                        ProfileStore.identificationFor(displayName, next);
                if (identification.length() > 40) {
                    identification = identification.substring(0, 40);
                }
                Map<String, Object> update = new HashMap<>();
                update.put("identification", identification);
                update.put("identificationKey",
                        ProfileStore.identificationKey(identification));
                update.put("memberNumber", next);
                update.put("updatedAt", FieldValue.serverTimestamp());
                transaction.update(userDoc, update);
                return next;
            }).addOnSuccessListener(next -> {
                if (next == null || next <= 0) return;
                String identification =
                        ProfileStore.identificationFor(displayName, next);
                if (identification.length() > 40) {
                    identification = identification.substring(0, 40);
                }
                prefs.edit()
                        .putString("profile_identification", identification)
                        .putLong("profile_member_number", next).apply();
            });
        } catch (Exception ignored) { }
    }

    private static void handleSyncFailure(Context context, Callback callback,
                                          int attempt, int compatLevel,
                                          boolean tokenRefreshed,
                                          SharedPreferences prefs, FirebaseUser user,
                                          String stage, Exception e) {
        boolean denied = e instanceof FirebaseFirestoreException
                && (((FirebaseFirestoreException) e).getCode()
                        == FirebaseFirestoreException.Code.PERMISSION_DENIED
                    || ((FirebaseFirestoreException) e).getCode()
                        == FirebaseFirestoreException.Code.UNAUTHENTICATED);
        if (denied && !tokenRefreshed) {
            // Sessão velha/revogada também volta PERMISSION_DENIED:
            // renova o token uma vez e tenta a sincronização de novo.
            try {
                user.getIdToken(true)
                        .addOnSuccessListener(done -> syncProfileAttempt(
                                context, callback, attempt, compatLevel, true))
                        .addOnFailureListener(refreshError -> handleSyncFailure(
                                context, callback, attempt, compatLevel, true,
                                prefs, user, stage, e));
                return;
            } catch (Exception ignored) { }
        }
        if (denied && compatLevel < 2) {
            syncProfileAttempt(context, callback, attempt, compatLevel + 1,
                    tokenRefreshed);
            return;
        }
        prefs.edit().putString("profile_sync_uid", user.getUid())
                .putString("profile_sync_state", "pending").apply();
        callback.onError(friendlyFirestoreError(e, stage));
    }

    private static void finishProfileSync(SharedPreferences prefs, FirebaseUser user,
                                          String syncUsername, String identification,
                                          long memberNumber, Callback callback) {
        SharedPreferences.Editor editor = prefs.edit()
                .putString("profile_username", "@" + syncUsername)
                .putString("profile_owner_uid", user.getUid())
                .putString("profile_completed_uid", user.getUid())
                .putString("profile_sync_uid", user.getUid())
                .putString("profile_sync_state", "synced");
        if (identification != null && !identification.isEmpty()) {
            editor.putString("profile_identification", identification)
                    .putLong("profile_member_number", memberNumber);
        }
        cacheProfileForUid(editor, prefs, user.getUid());
        editor.apply();
        callback.onSuccess("Perfil sincronizado na sua conta Via Láxia (@"
                + syncUsername + ").");
    }

    /**
     * Baixa o perfil da conta para este aparelho. Se ainda não houver perfil
     * no servidor, tenta sincronizar o perfil local atual.
     */
    static void loadProfile(Context context, Callback callback) {
        FirebaseUser user = currentUser();
        if (user == null) {
            callback.onError("Entre na sua conta primeiro.");
            return;
        }
        FirebaseBackend.userDocument(user.getUid()).get()
                .addOnSuccessListener(snapshot -> {
                    if (!snapshot.exists()) {
                        syncProfile(context, callback);
                        return;
                    }
                    SharedPreferences prefs = VideoStore.prefs(context);
                    // Troca de conta no mesmo celular: nunca reaproveitar
                    // nome/@/bio da conta anterior. O perfil do servidor
                    // desta conta substitui tudo, inclusive campos vazios.
                    if (!user.getUid().equals(prefs.getString("profile_owner_uid", ""))) {
                        saveCurrentProfileCache(context);
                    }
                    SharedPreferences.Editor editor = prefs.edit();
                    editor.putString("profile_owner_uid", user.getUid());
                    editor.putString("profile_completed_uid", user.getUid());
                    editor.putString("profile_sync_uid", user.getUid());
                    String name = snapshot.getString("displayName");
                    editor.putString("profile_name", name == null ? "" : name);
                    String username = snapshot.getString("username");
                    editor.putString("profile_username",
                            username == null || username.isEmpty() ? "" : "@" + username);
                    String identification = snapshot.getString("identification");
                    editor.putString("profile_identification",
                            identification == null ? "" : identification);
                    Long memberNumber = snapshot.getLong("memberNumber");
                    editor.putLong("profile_member_number",
                            memberNumber == null ? 0 : memberNumber);
                    String bio = snapshot.getString("bio");
                    editor.putString("profile_bio", bio == null ? "" : bio);
                    String instagram = snapshot.getString("instagram");
                    editor.putString("profile_instagram", instagram == null ? "" : instagram);
                    String twitter = snapshot.getString("twitter");
                    editor.putString("profile_twitter", twitter == null ? "" : twitter);
                    String facebook = snapshot.getString("facebook");
                    editor.putString("profile_facebook", facebook == null ? "" : facebook);
                    String youtube = snapshot.getString("youtube");
                    editor.putString("profile_youtube", youtube == null ? "" : youtube);
                    // Foto: a da conta no servidor manda; cache local só
                    // enquanto a foto da conta não baixou.
                    String cachedPhoto = prefs.getString(
                            "profile_cache_" + user.getUid() + "_profile_photo", "");
                    String serverPhotoUrl = snapshot.getString("photoUrl");
                    editor.putString("profile_photo",
                            serverPhotoUrl != null && serverPhotoUrl.startsWith("https://")
                                    ? serverPhotoUrl : cachedPhoto);
                    Long followerCount = snapshot.getLong("followerCount");
                    if (followerCount != null) {
                        editor.putInt("profile_followers", (int) Math.max(0, Math.min(Integer.MAX_VALUE, followerCount)));
                    }
                    editor.putString("profile_sync_state", "synced");
                    // Cache depois de aplicar os valores novos (lê do editor via prefs abaixo).
                    editor.apply();
                    saveCurrentProfileCache(context);
                    FirebaseBackend.privateAccountDocument(user.getUid()).get()
                            .addOnSuccessListener(privateSnapshot -> {
                                if (privateSnapshot.exists()) {
                                    SharedPreferences.Editor privateEditor = prefs.edit();
                                    putIfPresent(privateSnapshot, privateEditor, "email", "profile_email");
                                    putIfPresent(privateSnapshot, privateEditor, "phone", "profile_phone");
                                    putIfPresent(privateSnapshot, privateEditor, "gender", "profile_gender");
                                    putIfPresent(privateSnapshot, privateEditor, "sign", "profile_sign");
                                    putIfPresent(privateSnapshot, privateEditor, "nickname", "profile_nickname");
                                    putIfPresent(privateSnapshot, privateEditor, "birthDate", "profile_birth_date");
                                    Long ageValue = privateSnapshot.getLong("age");
                                    if (ageValue != null) {
                                        privateEditor.putString("profile_age",
                                                String.valueOf(ageValue));
                                    }
                                    String photoData = privateSnapshot.getString("photoData");
                                    if (photoData == null
                                            || photoData.isEmpty()) {
                                        privateEditor.apply();
                                        callback.onSuccess("Perfil da sua conta carregado neste aparelho.");
                                        return;
                                    }
                                    // Restaurar arquivo atras; a
                                    // tela so recebe o caminho.
                                    android.content.Context appContext =
                                            context.getApplicationContext();
                                    PHOTO_EXECUTOR.execute(() -> {
                                        String restored =
                                                restoreProfilePhoto(
                                                        appContext,
                                                        user.getUid(),
                                                        photoData);
                                        MAIN_HANDLER.post(() -> {
                                            if (!restored.isEmpty()
                                                    && user.getUid().equals(
                                                            currentUid())) {
                                                privateEditor.putString(
                                                        "profile_photo",
                                                        restored);
                                            }
                                            privateEditor.apply();
                                            callback.onSuccess("Perfil da sua conta carregado neste aparelho.");
                                        });
                                    });
                                    return;
                                }
                                callback.onSuccess("Perfil da sua conta carregado neste aparelho.");
                            })
                            .addOnFailureListener(e -> callback.onSuccess(
                                    "Perfil público carregado. Dados privados não vieram agora: "
                                            + friendlyFirestoreError(e)));
                })
                .addOnFailureListener(e -> {
                    // Documento ainda não existe pode voltar como
                    // PERMISSION_DENIED nas regras antigas: tenta gravar
                    // o perfil público em vez de desistir.
                    syncProfile(context, callback);
                });
    }


    /** Foto do perfil pequena em base64 para o documento privado da conta. */
    private static String profilePhotoData(Context context, String photoUri) {
        if (photoUri == null || photoUri.trim().isEmpty()
                || photoUri.startsWith("https://")) return "";
        try {
            // 0.47.64 (ANR): mede e reduz antes de decodificar.
            // Foto de camera inteira na sincronizacao alocava
            // dezenas de MB e disparava GC com o video tocando.
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = context.getContentResolver()
                    .openInputStream(Uri.parse(photoUri))) {
                if (in == null) return "";
                BitmapFactory.decodeStream(in, null, bounds);
            }
            int sample = 1;
            while (bounds.outWidth / sample > 512
                    || bounds.outHeight / sample > 512) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            Bitmap bitmap;
            try (InputStream in = context.getContentResolver()
                    .openInputStream(Uri.parse(photoUri))) {
                if (in == null) return "";
                bitmap = BitmapFactory.decodeStream(in, null, options);
            }
            if (bitmap == null) return "";
            int max = 256;
            int w = bitmap.getWidth();
            int h = bitmap.getHeight();
            if (w > max || h > max) {
                float scale = Math.min((float) max / w, (float) max / h);
                bitmap = Bitmap.createScaledBitmap(bitmap,
                        Math.max(1, Math.round(w * scale)),
                        Math.max(1, Math.round(h * scale)), true);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, 72, out);
            byte[] bytes = out.toByteArray();
            if (bytes.length > 220_000) return "";
            return Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String restoreProfilePhoto(Context context, String uid,
                                              String photoData) {
        try {
            byte[] bytes = Base64.decode(photoData, Base64.DEFAULT);
            File file = new File(context.getFilesDir(),
                    "profile-photo-" + uid + ".jpg");
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(bytes);
            }
            return Uri.fromFile(file).toString();
        } catch (Exception ignored) {
            return "";
        }
    }

    private static final String[] PROFILE_KEYS = {
            "profile_name", "profile_username", "profile_bio", "profile_instagram",
            "profile_twitter", "profile_facebook", "profile_youtube", "profile_gender",
            "profile_sign", "profile_email", "profile_phone", "profile_photo",
            "profile_nickname", "profile_age", "profile_birth_date",
            "profile_identification"};

    /** Guarda o perfil local da conta dona atual, para trocar de conta sem misturar. */
    static void saveCurrentProfileCache(Context context) {
        SharedPreferences prefs = VideoStore.prefs(context);
        String owner = prefs.getString("profile_owner_uid", "");
        if (owner.isEmpty()) return;
        SharedPreferences.Editor editor = prefs.edit();
        cacheProfileForUid(editor, prefs, owner);
        editor.apply();
    }

    private static void cacheProfileForUid(SharedPreferences.Editor editor,
                                           SharedPreferences prefs, String uid) {
        for (String key : PROFILE_KEYS) {
            editor.putString("profile_cache_" + uid + "_" + key,
                    prefs.getString(key, ""));
        }
    }

    /**
     * Ao trocar de conta no mesmo celular, restaura o perfil guardado
     * daquela conta. Se ela nunca completou perfil aqui, limpa os campos
     * da conta anterior (senão o @ antigo tenta sincronizar na conta nova,
     * falha como "@ de outra conta" e a busca nunca acha a conta nova).
     * Retorna true se havia perfil guardado desta conta.
     */
    static boolean prepareLocalProfileForUid(Context context, String uid) {
        if (uid == null || uid.isEmpty()) return false;
        SharedPreferences prefs = VideoStore.prefs(context);
        if (uid.equals(prefs.getString("profile_owner_uid", ""))) return true;
        // Perfil criado sem login neste aparelho é adotado pela identidade
        // anônima criada por trás, sem apagar nome/@/foto/data.
        if (prefs.getString("profile_owner_uid", "").isEmpty()
                && !prefs.getString("profile_username", "").isEmpty()) {
            prefs.edit().putString("profile_owner_uid", uid)
                    .putString("profile_completed_uid", uid).apply();
            saveCurrentProfileCache(context);
            return true;
        }
        saveCurrentProfileCache(context);
        boolean hasCache = prefs.contains("profile_cache_" + uid + "_profile_username")
                && !prefs.getString("profile_cache_" + uid + "_profile_username", "").isEmpty();
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : PROFILE_KEYS) {
            editor.putString(key, hasCache
                    ? prefs.getString("profile_cache_" + uid + "_" + key, "") : "");
        }
        editor.putString("profile_owner_uid", uid);
        editor.putString("profile_sync_uid", uid);
        editor.putString("profile_sync_state", hasCache ? "pending" : "");
        if (!hasCache) editor.remove("profile_completed_uid");
        editor.apply();
        return hasCache;
    }

    interface FollowerCountCallback {
        void onResult(int followers, boolean fromServer);
    }

    /**
     * Lê a contagem real de seguidores do servidor quando há login.
     * Se não der para ler, devolve a última contagem conhecida neste aparelho,
     * sem inventar seguidores.
     */
    static void refreshFollowerCount(Context context, FollowerCountCallback callback) {
        int local = Math.max(0, VideoStore.prefs(context).getInt("profile_followers", 0));
        FirebaseUser user = currentUser();
        if (user == null) {
            callback.onResult(local, false);
            return;
        }
        FirebaseBackend.userDocument(user.getUid()).get()
                .addOnSuccessListener(snapshot -> {
                    Long count = snapshot.exists() ? snapshot.getLong("followerCount") : null;
                    if (count == null) {
                        callback.onResult(local, false);
                        return;
                    }
                    int followers = (int) Math.max(0, Math.min(Integer.MAX_VALUE, count));
                    VideoStore.prefs(context).edit().putInt("profile_followers", followers).apply();
                    callback.onResult(followers, true);
                })
                .addOnFailureListener(e -> callback.onResult(local, false));
    }

    private static void copyIfPresent(DocumentSnapshot snapshot, Map<String, Object> target, String field) {
        // Valor nulo/pendente (ex.: createdAt de gravação ainda não
        // confirmada) não vai de volta: as regras aceitam omitir campo
        // do servidor, mas recusam trocar o valor dele.
        if (snapshot.contains(field) && snapshot.get(field) != null) {
            target.put(field, snapshot.get(field));
        }
    }

    private static void putIfPresent(DocumentSnapshot snapshot, SharedPreferences.Editor editor,
                                     String field, String prefKey) {
        String value = snapshot.getString(field);
        if (value != null) editor.putString(prefKey, value);
    }

    private static final class UsernameTakenException extends RuntimeException {}

    static String friendlyAuthError(Exception e) {
        if (e instanceof FirebaseAuthUserCollisionException) {
            return "Esse e-mail já tem conta no Via Láxia. Entre pelo Google, pelo link no e-mail ou pela conta antiga com senha.";
        }
        if (e instanceof FirebaseAuthWeakPasswordException) {
            return "Senha fraca: use pelo menos 6 caracteres, misturando letras e números.";
        }
        if (e instanceof FirebaseAuthInvalidUserException) {
            return "Não achamos conta com esse e-mail. Confira o e-mail ou entre pelo Google/link no e-mail.";
        }
        if (e instanceof FirebaseAuthInvalidCredentialsException) {
            return "E-mail ou senha incorretos. Confira e tente de novo.";
        }
        if (e instanceof FirebaseNetworkException) {
            return "Sem internet agora. Conecte e tente de novo; o Via Láxia continua funcionando neste aparelho.";
        }
        String message = e == null ? "" : String.valueOf(e.getMessage());
        if (message.contains("CONFIGURATION_NOT_FOUND") || message.contains("OPERATION_NOT_ALLOWED")) {
            return "Esse jeito de entrar ainda precisa ser liberado no Firebase do Via Láxia: Google e link por e-mail em Authentication > Método de login.";
        }
        if (message.contains("TOO_MANY_ATTEMPTS") || message.contains("too-many-requests")) {
            return "Muitas tentativas seguidas. Espere um pouco e tente de novo.";
        }
        if (message.contains("account-exists-with-different-credential")) {
            return "Esse e-mail já entrou de outro jeito no Via Láxia. Use o mesmo jeito de antes ou a conta antiga com senha.";
        }
        if (message.contains("invalid-action-code") || message.contains("expired-action-code")) {
            return "Esse link de entrada venceu ou já foi usado. Peça um link novo no seu e-mail.";
        }
        return "Não deu para entrar agora. Confira o e-mail, a internet e tente de novo.";
    }

    static String friendlyFirestoreError(Exception e) {
        return friendlyFirestoreError(e, "o perfil");
    }

    // Motivo real, com a etapa que o Firebase recusou e o código dele.
    static String friendlyFirestoreError(Exception e, String stage) {
        if (e instanceof UsernameTakenException
                || (e != null && e.getCause() instanceof UsernameTakenException)) {
            return "Esse @ já é de outra conta. Escolha outro @ em Editar perfil.";
        }
        if (e instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code code = ((FirebaseFirestoreException) e).getCode();
            if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return "Perfil ainda não sincronizou: o Firebase recusou "
                        + stage + " (PERMISSION_DENIED). Seu perfil continua "
                        + "salvo neste aparelho e a sincronização tenta de novo.";
            }
            if (code == FirebaseFirestoreException.Code.UNAUTHENTICATED) {
                return "Perfil ainda não sincronizou: a sessão da conta venceu "
                        + "(UNAUTHENTICATED) ao gravar " + stage
                        + ". Feche e abra o aplicativo para entrar de novo.";
            }
            if (code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                return "Sem internet para sincronizar agora (" + stage
                        + "). Seu perfil fica salvo neste aparelho e sincroniza depois.";
            }
            if (code == FirebaseFirestoreException.Code.ALREADY_EXISTS) {
                return "Esse @ já é de outra conta. Escolha outro @ em Editar perfil.";
            }
            return "Perfil ainda não sincronizou: o Firebase recusou " + stage
                    + " (" + code + "). Seu perfil continua salvo neste aparelho.";
        }
        String message = e == null ? "" : String.valueOf(e.getMessage());
        if (message.contains("PERMISSION_DENIED")) {
            return "Perfil ainda não sincronizou: o Firebase recusou " + stage
                    + " (PERMISSION_DENIED). Seu perfil continua salvo neste aparelho.";
        }
        return "Não deu para sincronizar o perfil agora (" + stage
                + "). Ele continua salvo neste aparelho.";
    }
}
