package com.mvvideo.app;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.QuerySnapshot;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Busca de pessoas reais no Via Láxia.
 *
 * Só lê o perfil PÚBLICO sincronizado no Firestore (users/{uid}):
 * nome, @, bio, foto pública, redes sociais públicas e contadores.
 * Nunca lê e-mail, telefone nem foto facial — esses dados ficam em
 * users/{uid}/private/... e as regras fechadas não deixam outra conta ler.
 *
 * Se as regras do Firestore ainda não foram publicadas no console, ou se a
 * outra conta ainda não sincronizou o perfil público, a busca avisa isso
 * com clareza em vez de fingir que achou a pessoa.
 */
final class PublicProfileSearch {
    static final class PublicProfile {
        String uid = "";
        String displayName = "";
        String username = "";
        String identification = "";
        long memberNumber;
        String bio = "";
        String photoUrl = "";
        String instagram = "";
        String twitter = "";
        String facebook = "";
        String youtube = "";
        String badge = "Novo criador";
        boolean verified;
        long followerCount;
        long followingCount;
        long likeCount;
        boolean online;
        long lastSeenAt;
    }

    interface Callback {
        void onResult(List<PublicProfile> profiles);
        void onError(String message);
    }

    private static final Pattern PROFILE_LINK = Pattern.compile(
            "(?i)via(?:laxia|like)://(?:perfil|profile)/@?([a-z0-9][a-z0-9._]{1,28}[a-z0-9])");
    private static final Pattern AT_USERNAME = Pattern.compile(
            "@([a-zA-Z0-9][a-zA-Z0-9._]{1,28}[a-zA-Z0-9])");

    private PublicProfileSearch() {}

    /** Link que o aplicativo reconhece ao tocar ou colar. */
    static String profileLink(String username) {
        String normalized = ProfileStore.normalizeUsername(username);
        return normalized.isEmpty() ? "" : "vialaxia://perfil/@" + normalized;
    }

    /** Extrai o @ de um link vialike://, de um texto com @ ou do @ sozinho. */
    static String extractUsername(String text) {
        if (text == null) return "";
        Matcher link = PROFILE_LINK.matcher(text.trim());
        if (link.find()) return ProfileStore.normalizeUsername(link.group(1));
        Matcher at = AT_USERNAME.matcher(text.trim());
        if (at.find()) return ProfileStore.normalizeUsername(at.group(1));
        String normalized = ProfileStore.normalizeUsername(text);
        return ProfileStore.usernameError(normalized, null) == null ? normalized : "";
    }

    /** Nome de busca sem acento/caixa, para achar "Marcos" digitando "marcos". */
    static String searchKey(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ");
    }

    /**
     * Procura perfis públicos sincronizados por @ exato, começo do @ e
     * começo do nome. Query vazia lista perfis públicos recentes.
     */
    static void search(String rawQuery, Callback callback) {
        if (!AccountSync.isSignedIn()) {
            callback.onError("Entre na sua conta para procurar pessoas reais no Via Láxia.");
            return;
        }
        String query = rawQuery == null ? "" : rawQuery.trim();
        String username = extractUsername(query);
        String key = searchKey(query.replace("@", ""));
        FirebaseFirestore db = FirebaseBackend.firestore();
        List<Task<?>> tasks = new ArrayList<>();
        Map<String, PublicProfile> found = new LinkedHashMap<>();

        if (query.isEmpty()) {
            tasks.add(db.collection(FirebaseBackend.COLLECTION_USERS)
                    .orderBy("updatedAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(20).get());
        } else {
            String identificationKey = ProfileStore.identificationKey(query);
            if (!identificationKey.isEmpty()) {
                tasks.add(db.collection(FirebaseBackend.COLLECTION_USERS)
                        .whereEqualTo("identificationKey", identificationKey)
                        .limit(5).get());
                tasks.add(db.collection(FirebaseBackend.COLLECTION_USERS)
                        .whereGreaterThanOrEqualTo("identificationKey", identificationKey)
                        .whereLessThan("identificationKey", identificationKey + "\uf8ff")
                        .limit(20).get());
            }
            if (!username.isEmpty()) {
                // @ exato: reserva usernames/{username} -> uid -> perfil público.
                tasks.add(FirebaseBackend.usernameDocument(username).get()
                        .continueWithTask(task -> {
                            DocumentSnapshot reservation = task.getResult();
                            if (reservation == null || !reservation.exists()) {
                                return Tasks.forResult(null);
                            }
                            Object owner = reservation.get("uid");
                            if (owner == null || String.valueOf(owner).isEmpty()) {
                                return Tasks.forResult(null);
                            }
                            return FirebaseBackend.userDocument(String.valueOf(owner)).get();
                        }));
                tasks.add(db.collection(FirebaseBackend.COLLECTION_USERS)
                        .whereGreaterThanOrEqualTo("username", username)
                        .whereLessThan("username", username + "\uf8ff")
                        .limit(20).get());
            }
            // Reserva forte: lista perfis públicos e filtra aqui. Cobre
            // perfil sincronizado antes do searchName, nome com caixa/
            // acento diferente e @ digitado sem o @. Regra: list só
            // para conta logada, só perfil público mínimo.
            tasks.add(db.collection(FirebaseBackend.COLLECTION_USERS).limit(200).get());
            if (!key.isEmpty()) {
                tasks.add(db.collection(FirebaseBackend.COLLECTION_USERS)
                        .whereGreaterThanOrEqualTo("searchName", key)
                        .whereLessThan("searchName", key + "\uf8ff")
                        .limit(20).get());
                // Perfis sincronizados antes do campo searchName existir:
                // tenta também pelo nome como foi escrito.
                String displayPrefix = query.replace("@", "").trim();
                if (!displayPrefix.isEmpty()) {
                    tasks.add(db.collection(FirebaseBackend.COLLECTION_USERS)
                            .whereGreaterThanOrEqualTo("displayName", displayPrefix)
                            .whereLessThan("displayName", displayPrefix + "\uf8ff")
                            .limit(20).get());
                }
            }
        }
        if (tasks.isEmpty()) {
            callback.onResult(new ArrayList<>());
            return;
        }
        Tasks.whenAllComplete(tasks).addOnCompleteListener(completed -> {
            Exception firstError = null;
            for (Task<?> task : tasks) {
                if (!task.isSuccessful()) {
                    if (firstError == null) firstError = task.getException();
                    continue;
                }
                Object result = task.getResult();
                if (result instanceof DocumentSnapshot) {
                    addProfile(found, (DocumentSnapshot) result);
                } else if (result instanceof QuerySnapshot) {
                    for (DocumentSnapshot doc : ((QuerySnapshot) result).getDocuments()) {
                        if (matchesQuery(doc, username, key)) addProfile(found, doc);
                    }
                }
            }
            List<PublicProfile> profiles = new ArrayList<>(found.values());
            // @ exato primeiro, depois nome mais parecido com a busca.
            profiles.sort((a, b) -> {
                String wantedIdentification =
                        ProfileStore.identificationKey(key);
                int aExact = a.username.equals(username)
                        || (!wantedIdentification.isEmpty()
                        && wantedIdentification.equals(ProfileStore
                                .identificationKey(a.identification))) ? 0 : 1;
                int bExact = b.username.equals(username)
                        || (!wantedIdentification.isEmpty()
                        && wantedIdentification.equals(ProfileStore
                                .identificationKey(b.identification))) ? 0 : 1;
                if (aExact != bExact) return aExact - bExact;
                return a.displayName.compareToIgnoreCase(b.displayName);
            });
            if (!profiles.isEmpty() || firstError == null) {
                callback.onResult(profiles);
            } else {
                callback.onError(friendlySearchError(firstError));
            }
        });
    }

    /** Abre um perfil pelo @ do link compartilhado. */
    static void findByUsername(String rawUsername, Callback callback) {
        String username = extractUsername(rawUsername);
        if (username.isEmpty()) {
            callback.onError("Esse link não tem um @ válido do Via Láxia.");
            return;
        }
        search("@" + username, callback);
    }

    /** Perfil público real pelo uid (lista de conversas). */
    static void findByUid(String uid, Callback callback) {
        if (uid == null || uid.isEmpty()) {
            callback.onError("Perfil não encontrado.");
            return;
        }
        FirebaseBackend.userDocument(uid).get()
                .addOnSuccessListener(doc -> {
                    Map<String, PublicProfile> found = new LinkedHashMap<>();
                    addProfile(found, doc);
                    callback.onResult(new ArrayList<>(found.values()));
                })
                .addOnFailureListener(error ->
                        callback.onError(friendlySearchError(error)));
    }

    private static boolean matchesQuery(DocumentSnapshot doc, String username, String key) {
        if (username.isEmpty() && key.isEmpty()) return true;
        String docUsername = ProfileStore.normalizeUsername(text(doc, "username"));
        if (!username.isEmpty() && (docUsername.equals(username)
                || docUsername.startsWith(username))) return true;
        if (key.isEmpty()) return false;
        String identificationKey = ProfileStore.identificationKey(key);
        String docIdentification = ProfileStore.identificationKey(
                text(doc, "identificationKey").isEmpty()
                        ? text(doc, "identification")
                        : text(doc, "identificationKey"));
        if (!identificationKey.isEmpty()
                && docIdentification.startsWith(identificationKey)) return true;
        String nameKey = searchKey(text(doc, "displayName"));
        String storedKey = searchKey(text(doc, "searchName"));
        String userKey = searchKey(docUsername.replace("_", " ").replace(".", " "));
        return nameKey.contains(key) || storedKey.contains(key)
                || docUsername.contains(key.replace(" ", "_"))
                || userKey.contains(key);
    }

    private static void addProfile(Map<String, PublicProfile> found, DocumentSnapshot doc) {
        if (doc == null || !doc.exists()) return;
        PublicProfile profile = new PublicProfile();
        profile.uid = text(doc, "uid");
        if (profile.uid.isEmpty()) profile.uid = doc.getId();
        profile.displayName = text(doc, "displayName");
        profile.username = ProfileStore.normalizeUsername(text(doc, "username"));
        profile.identification = text(doc, "identification");
        profile.memberNumber = number(doc, "memberNumber");
        if (profile.displayName.isEmpty() || profile.username.isEmpty()) return;
        profile.bio = text(doc, "bio");
        String photoUrl = text(doc, "photoUrl");
        // Só foto pública https; nada de arquivo local nem foto facial.
        profile.photoUrl = photoUrl.startsWith("https://") ? photoUrl : "";
        profile.instagram = text(doc, "instagram");
        profile.twitter = text(doc, "twitter");
        profile.facebook = text(doc, "facebook");
        profile.youtube = text(doc, "youtube");
        String badge = text(doc, "badge");
        profile.badge = badge.isEmpty() ? "Novo criador" : badge;
        Boolean verified = doc.getBoolean("verified");
        profile.verified = verified != null && verified;
        profile.followerCount = number(doc, "followerCount");
        profile.followingCount = number(doc, "followingCount");
        profile.likeCount = number(doc, "likeCount");
        Boolean online = doc.getBoolean("online");
        profile.online = online != null && online;
        profile.lastSeenAt = number(doc, "lastSeenAt");
        found.put(profile.uid, profile);
    }

    private static String text(DocumentSnapshot doc, String field) {
        String value = doc.getString(field);
        return value == null ? "" : value.trim();
    }

    private static long number(DocumentSnapshot doc, String field) {
        Long value = doc.getLong(field);
        return value == null ? 0 : Math.max(0, value);
    }

    static String friendlySearchError(Exception e) {
        if (e instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code code = ((FirebaseFirestoreException) e).getCode();
            if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return "A busca de pessoas reais ainda não está ativa: as regras de segurança "
                        + "do Firestore ainda precisam ser publicadas no Firebase e cada conta "
                        + "precisa sincronizar o perfil público. Por enquanto só aparecem os "
                        + "exemplos deste aparelho.";
            }
            if (code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                return "Sem internet para procurar pessoas agora. Confira a conexão e tente de novo.";
            }
            if (code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                return "A busca de pessoas reais ainda está sendo ligada no servidor. "
                        + "Tente procurar pelo @ exato.";
            }
        }
        String message = e == null ? "" : String.valueOf(e.getMessage());
        if (message.contains("PERMISSION_DENIED")) {
            return "A busca de pessoas reais ainda não está ativa: as regras de segurança "
                    + "do Firestore ainda precisam ser publicadas no Firebase e cada conta "
                    + "precisa sincronizar o perfil público. Por enquanto só aparecem os "
                    + "exemplos deste aparelho.";
        }
        return "Não deu para procurar pessoas reais agora. Tente de novo com internet.";
    }
}
