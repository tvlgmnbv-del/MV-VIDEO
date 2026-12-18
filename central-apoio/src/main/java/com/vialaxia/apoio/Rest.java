package com.vialaxia.apoio;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Firebase por HTTPS direto: Auth REST + Firestore REST. Sem bibliotecas. */
public final class Rest {
    public static final class Doc {
        public String id = "", name = "", email = "", last = "", status = "";
        public String username = "";
        public long updated = 0;
        // 3.5.1: numero unico do usuario, denúncias contra ele e
        // bloqueio permanente (2 denúncias de pessoas diferentes).
        public long memberNumber = 0;
        public int reportCount = 0;
        public boolean banned = false;
        public JSONObject fields;
    }
    public static final class Msg {
        public String id = "", from = "", sender = "", text = "";
        public long when = 0;
    }

    private static String base() {
        return "https://firestore.googleapis.com/v1/projects/"
            + BuildConfig.FIREBASE_PROJECT_ID + "/databases/(default)/documents/";
    }

    public static String uid(Context c) {
        return ApoioApp.prefs(c).getString("uid", "");
    }
    public static boolean loggedIn(Context c) {
        return !uid(c).isEmpty()
            && !ApoioApp.prefs(c).getString("id_token", "").isEmpty();
    }
    public static void logout(Context c) {
        ApoioApp.prefs(c).edit().remove("uid").remove("id_token")
            .remove("refresh_token").apply();
    }

    /** Identidade anônima do aparelho (sem e-mail/senha do Google).
     *  Criada uma vez e guardada; devolve o UID para a liberação
     *  supportAdmins/{UID}. Se já existir, reaproveita a mesma. */
    public static synchronized String ensureAnonymous(Context c) throws Exception {
        if (loggedIn(c)) return uid(c);
        JSONObject body = new JSONObject();
        body.put("returnSecureToken", true);
        String url = "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key="
            + URLEncoder.encode(BuildConfig.FIREBASE_API_KEY, "UTF-8");
        JSONObject r = new JSONObject(http("POST", url, body.toString(), null,
            "application/json"));
        String uid = r.optString("localId", "");
        if (uid.isEmpty()) throw new Exception("O Firebase não devolveu o código do aparelho.");
        ApoioApp.prefs(c).edit()
            .putString("uid", uid)
            .putString("id_token", r.optString("idToken", ""))
            .putString("refresh_token", r.optString("refreshToken", ""))
            .putBoolean("anon", true)
            .apply();
        return uid;
    }

    private static void refresh(Context c) throws Exception {
        String rt = ApoioApp.prefs(c).getString("refresh_token", "");
        if (rt.isEmpty()) throw new Exception("Sessão vencida. Entre de novo.");
        String form = "grant_type=refresh_token&refresh_token="
            + URLEncoder.encode(rt, "UTF-8");
        String url = "https://securetoken.googleapis.com/v1/token?key="
            + URLEncoder.encode(BuildConfig.FIREBASE_API_KEY, "UTF-8");
        JSONObject r = new JSONObject(http("POST", url, form, null,
            "application/x-www-form-urlencoded"));
        ApoioApp.prefs(c).edit()
            .putString("id_token", r.optString("id_token", ""))
            .putString("refresh_token", r.optString("refresh_token", rt))
            .putString("uid", r.optString("user_id", uid(c)))
            .apply();
    }

    /** Chamada Firestore autenticada, com uma renovação de token se vencer. */
    private static String fs(Context c, String method, String path, String body)
            throws Exception {
        String token = ApoioApp.prefs(c).getString("id_token", "");
        try {
            return http(method, base() + path, body, token, "application/json");
        } catch (java.io.IOException e) {
            // Falha de rede numa leitura: tenta de novo rapidinho, sem travar.
            if (!"GET".equals(method)) throw e;
            try { Thread.sleep(600); } catch (InterruptedException ignored) {}
            return http(method, base() + path, body, token, "application/json");
        } catch (HttpError e) {
            if (e.code == 401) {
                refresh(c);
                token = ApoioApp.prefs(c).getString("id_token", "");
                return http(method, base() + path, body, token, "application/json");
            }
            throw e;
        }
    }

    public static boolean isAdmin(Context c) {
        try {
            fs(c, "GET", "supportAdmins/" + enc(uid(c)), null);
            return true;
        } catch (Throwable t) { return false; }
    }

    /** Compras aguardando validação do Marco (admin_messages). */
    public static List<Msg> pendingPurchases(Context c) throws Exception {
        ensureAnonymous(c);
        String json = fs(c, "GET", "admin_messages?pageSize=100", null);
        List<Msg> out = new ArrayList<>();
        JSONArray docs = new JSONObject(json).optJSONArray("documents");
        if (docs != null) for (int i = 0; i < docs.length(); i++) {
            JSONObject f = docs.getJSONObject(i).optJSONObject("fields");
            if (f == null) continue;
            if (!"compra-diamantes".equals(str(f, "source"))) continue;
            if (!"aguardando_validacao".equals(str(f, "status"))) continue;
            Msg m = new Msg();
            m.id = str(f, "orderId");
            m.text = str(f, "text");
            m.when = time(f, "createdAt");
            out.add(m);
        }
        out.sort((a, b) -> Long.compare(b.when, a.when));
        return out;
    }

    /** Comando do Marco: liberar (credita uma vez) ou recusar
     *  (não credita). O servidor confere supportAdmins. */
    public static void decideDiamondOrder(Context c, String orderId,
                                          boolean approve) throws Exception {
        ensureAnonymous(c);
        String token = ApoioApp.prefs(c).getString("id_token", "");
        String url = "https://southamerica-east1-"
            + BuildConfig.FIREBASE_PROJECT_ID
            + ".cloudfunctions.net/decideDiamondOrder";
        JSONObject data = new JSONObject();
        data.put("orderId", orderId); data.put("approve", approve);
        JSONObject body = new JSONObject(); body.put("data", data);
        try {
            http("POST", url, body.toString(), token, "application/json");
        } catch (HttpError e) {
            if (e.code != 401) throw e;
            refresh(c);
            token = ApoioApp.prefs(c).getString("id_token", "");
            http("POST", url, body.toString(), token, "application/json");
        }
    }

    public static List<Doc> chats(Context c) throws Exception {
        return parseDocs(fs(c, "GET", "support_chats?pageSize=100", null), true);
    }

    public static List<Doc> users(Context c) throws Exception {
        return parseDocs(fs(c, "GET", "users?pageSize=100", null), false);
    }

    public static List<Msg> messages(Context c, String chatId) throws Exception {
        String json = fs(c, "GET",
            "support_chats/" + enc(chatId) + "/messages?pageSize=200", null);
        List<Msg> out = new ArrayList<>();
        JSONArray docs = new JSONObject(json).optJSONArray("documents");
        if (docs != null) for (int i = 0; i < docs.length(); i++) {
            JSONObject f = docs.getJSONObject(i).optJSONObject("fields");
            if (f == null) continue;
            Msg m = new Msg();
            String dn = docs.getJSONObject(i).optString("name", "");
            m.id = dn.substring(dn.lastIndexOf('/') + 1);
            m.from = str(f, "from"); m.sender = str(f, "senderName");
            m.text = str(f, "text"); m.when = time(f, "createdAt");
            out.add(m);
        }
        out.sort((a, b) -> Long.compare(a.when, b.when));
        return out;
    }

    /** Lixeira: apaga as mensagens e a conversa no Firestore.
     *  Devolve quantas mensagens foram apagadas. Se as regras
     *  recusarem (403), quem chama oculta a conversa no aparelho. */
    public static int deleteChat(Context c, String chatId) throws Exception {
        int apagadas = 0;
        for (int rodada = 0; rodada < 10; rodada++) {
            List<Msg> msgs = messages(c, chatId);
            if (msgs.isEmpty()) break;
            for (Msg m : msgs) {
                if (m.id.isEmpty()) continue;
                fs(c, "DELETE", "support_chats/" + enc(chatId)
                    + "/messages/" + enc(m.id), null);
                apagadas++;
            }
        }
        fs(c, "DELETE", "support_chats/" + enc(chatId), null);
        return apagadas;
    }

    /** Envia resposta do admin. Devolve aviso (vazio = tudo certo). */
    public static String send(Context c, String chatId, String text) throws Exception {
        String now = isoNow();
        JSONObject fields = new JSONObject();
        fields.put("from", s("admin"));
        fields.put("senderName", s("Marco (suporte)"));
        fields.put("text", s(text));
        JSONObject ts = new JSONObject(); ts.put("timestampValue", now);
        fields.put("createdAt", ts);
        JSONObject body = new JSONObject(); body.put("fields", fields);
        fs(c, "POST", "support_chats/" + enc(chatId) + "/messages", body.toString());
        // Resumo da conversa (best-effort: a mensagem já foi).
        try {
            JSONObject uf = new JSONObject();
            uf.put("lastMessage", s(text));
            JSONObject uts = new JSONObject(); uts.put("timestampValue", now);
            uf.put("updatedAt", uts);
            uf.put("status", s("open"));
            JSONObject ub = new JSONObject(); ub.put("fields", uf);
            fs(c, "PATCH", "support_chats/" + enc(chatId)
                + "?updateMask.fieldPaths=lastMessage"
                + "&updateMask.fieldPaths=updatedAt"
                + "&updateMask.fieldPaths=status", ub.toString());
            return "";
        } catch (Throwable t) {
            return "Mensagem enviada, mas o resumo da conversa não atualizou: "
                + friendly(t);
        }
    }


    /** 3.5.0 — Atendimento remoto consentido: lê a sessão do usuário
     *  (support_sessions/{chatId}). Devolve os campos ou null. */
    public static JSONObject session(Context c, String chatId) {
        try {
            String json = fs(c, "GET", "support_sessions/" + enc(chatId), null);
            return new JSONObject(json).optJSONObject("fields");
        } catch (Throwable t) { return null; }
    }

    /** Grava só os campos indicados da sessão (voz do Marco, guia
     *  "toque aqui", sugestão de nome/@/e-mail, encerrar). */
    public static void patchSession(Context c, String chatId,
            JSONObject fields, String[] masks) throws Exception {
        JSONObject body = new JSONObject();
        body.put("fields", fields);
        StringBuilder path = new StringBuilder(
            "support_sessions/" + enc(chatId) + "?");
        for (int i = 0; i < masks.length; i++) {
            if (i > 0) path.append("&");
            path.append("updateMask.fieldPaths=").append(masks[i]);
        }
        fs(c, "PATCH", path.toString(), body.toString());
    }

    public static JSONObject strField(String v) throws Exception {
        return s(v);
    }
    public static JSONObject intField(long v) throws Exception {
        JSONObject o = new JSONObject();
        o.put("integerValue", String.valueOf(v));
        return o;
    }
    public static JSONObject doubleField(double v) throws Exception {
        JSONObject o = new JSONObject();
        o.put("doubleValue", v);
        return o;
    }


    /** Denúncias registradas (admin lê): contagem por denunciado.
     *  Documento determinístico denunciado_denunciante garante que a
     *  mesma pessoa não conta duas vezes. */
    public static java.util.Map<String, Integer> reportCounts(Context c) {
        java.util.Map<String, Integer> out = new java.util.HashMap<>();
        try {
            String json = fs(c, "GET", "reports?pageSize=300", null);
            JSONArray docs = new JSONObject(json).optJSONArray("documents");
            if (docs != null) for (int i = 0; i < docs.length(); i++) {
                JSONObject f = docs.getJSONObject(i).optJSONObject("fields");
                if (f == null) continue;
                String target = str(f, "targetOwnerUid");
                if (!target.isEmpty())
                    out.put(target, out.getOrDefault(target, 0) + 1);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    /** Conta já bloqueada permanentemente? */
    public static boolean isBanned(Context c, String uid) {
        try {
            String json = fs(c, "GET", "moderation/" + enc(uid), null);
            JSONObject f = new JSONObject(json).optJSONObject("fields");
            JSONObject b = f == null ? null : f.optJSONObject("banned");
            return b != null && b.optBoolean("booleanValue", false);
        } catch (Throwable t) { return false; }
    }

    /** Bloqueio permanente (só chamar com 2+ denúncias distintas):
     *  grava moderation/{uid} banned=true; as regras passam a recusar
     *  publicar, comentar, conversar e mandar suporte dessa conta. */
    public static void blockPermanently(Context c, String uid,
            long memberNumber, int reportCount) throws Exception {
        JSONObject fields = new JSONObject();
        JSONObject banned = new JSONObject();
        banned.put("booleanValue", true);
        fields.put("banned", banned);
        fields.put("memberNumber", intField(memberNumber));
        fields.put("reportCount", intField(reportCount));
        fields.put("suspensionReason",
            s("Bloqueio permanente: " + reportCount
                + " denúncias contra o nº " + memberNumber));
        JSONObject ts = new JSONObject(); ts.put("timestampValue", isoNow());
        fields.put("updatedAt", ts);
        JSONObject body = new JSONObject(); body.put("fields", fields);
        fs(c, "PATCH", "moderation/" + enc(uid)
            + "?updateMask.fieldPaths=banned"
            + "&updateMask.fieldPaths=memberNumber"
            + "&updateMask.fieldPaths=reportCount"
            + "&updateMask.fieldPaths=suspensionReason"
            + "&updateMask.fieldPaths=updatedAt", body.toString());
    }

    /** Localiza a conta pelo número único (ex.: reclamação informou
     *  "é o nº 3"): consulta users por memberNumber. */
    public static Doc findByMemberNumber(Context c, long number)
            throws Exception {
        JSONObject query = new JSONObject();
        JSONObject structured = new JSONObject();
        JSONArray from = new JSONArray();
        JSONObject col = new JSONObject(); col.put("collectionId", "users");
        from.put(col); structured.put("from", from);
        JSONObject where = new JSONObject();
        JSONObject filter = new JSONObject();
        JSONObject field = new JSONObject();
        field.put("fieldPath", "memberNumber");
        filter.put("field", field);
        filter.put("op", "EQUAL");
        filter.put("value", intField(number));
        where.put("fieldFilter", filter);
        structured.put("where", where);
        structured.put("limit", 1);
        query.put("structuredQuery", structured);
        String json = fs(c, "POST", ":runQuery", query.toString());
        JSONArray rows = new JSONArray(json);
        for (int i = 0; i < rows.length(); i++) {
            JSONObject doc = rows.getJSONObject(i).optJSONObject("document");
            if (doc == null) continue;
            JSONObject wrap = new JSONObject();
            JSONArray docs = new JSONArray(); docs.put(doc);
            wrap.put("documents", docs);
            List<Doc> parsed = parseDocs(wrap.toString(), false);
            if (!parsed.isEmpty()) return parsed.get(0);
        }
        return null;
    }

    private static List<Doc> parseDocs(String json, boolean chat) throws Exception {
        List<Doc> out = new ArrayList<>();
        JSONArray docs = new JSONObject(json).optJSONArray("documents");
        if (docs != null) for (int i = 0; i < docs.length(); i++) {
            JSONObject d = docs.getJSONObject(i);
            JSONObject f = d.optJSONObject("fields");
            Doc doc = new Doc();
            String name = d.optString("name", "");
            doc.id = name.substring(name.lastIndexOf('/') + 1);
            doc.fields = f;
            if (f != null) {
                doc.name = first(f, "userName", "fullName", "displayName", "name", "username");
                doc.email = first(f, "userEmail", "email");
                doc.last = str(f, "lastMessage");
                doc.status = str(f, "status");
                doc.username = str(f, "username");
                doc.memberNumber = time(f, "memberNumber");
                doc.updated = time(f, "updatedAt");
                if (doc.updated == 0) doc.updated = time(f, "createdAt");
            }
            if (doc.name.isEmpty())
                doc.name = chat ? "Usuário do Via Láxia" : "Usuário";
            out.add(doc);
        }
        out.sort((a, b) -> Long.compare(b.updated, a.updated));
        return out;
    }

    private static JSONObject s(String v) throws Exception {
        JSONObject o = new JSONObject(); o.put("stringValue", v); return o;
    }
    private static String first(JSONObject f, String... keys) {
        for (String k : keys) { String v = str(f, k); if (!v.isEmpty()) return v; }
        return "";
    }
    static String str(JSONObject f, String k) {
        try {
            JSONObject v = f.optJSONObject(k);
            return v == null ? "" : v.optString("stringValue", "");
        } catch (Throwable t) { return ""; }
    }
    static long time(JSONObject f, String k) {
        try {
            JSONObject v = f.optJSONObject(k);
            if (v == null) return 0;
            String ts = v.optString("timestampValue", "");
            if (!ts.isEmpty()) return parseIso(ts);
            String iv = v.optString("integerValue", "");
            if (!iv.isEmpty()) return Long.parseLong(iv);
            return (long) v.optDouble("doubleValue", 0);
        } catch (Throwable t) { return 0; }
    }
    static long parseIso(String ts) {
        String[] pats = {"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'"};
        for (String p : pats) try {
            SimpleDateFormat df = new SimpleDateFormat(p, Locale.US);
            df.setTimeZone(TimeZone.getTimeZone("UTC"));
            return df.parse(ts.replaceAll("\\.(\\d{3})\\d+Z$", ".$1Z")).getTime();
        } catch (Throwable ignored) {}
        return 0;
    }
    static String isoNow() {
        SimpleDateFormat df = new SimpleDateFormat(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        df.setTimeZone(TimeZone.getTimeZone("UTC"));
        return df.format(new Date());
    }
    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
    }

    /** Setinha de atualização: lê config/apoioUpdate.
     *  Devolve {latestVersionCode, latestVersionName, downloadUrl} ou null. */
    public static String[] updateInfo(Context c) {
        try {
            String token = ApoioApp.prefs(c).getString("id_token", "");
            String json = http("GET", base() + "config/apoioUpdate", null,
                token, "application/json");
            JSONObject f = new JSONObject(json).optJSONObject("fields");
            if (f == null) return null;
            String code = "";
            JSONObject cv = f.optJSONObject("latestVersionCode");
            if (cv != null) code = cv.optString("integerValue",
                cv.optString("stringValue", ""));
            return new String[]{code, str(f, "latestVersionName"),
                str(f, "downloadUrl")};
        } catch (Throwable t) { return null; }
    }

    /** Link de convite uso único: gerar novo invalida o anterior
     *  no servidor. Só admin do Apoio consegue gerar. */
    public static String generateInviteLink(Context c) throws Exception {
        ensureAnonymous(c);
        String token = ApoioApp.prefs(c).getString("id_token", "");
        String url = "https://southamerica-east1-"
            + BuildConfig.FIREBASE_PROJECT_ID
            + ".cloudfunctions.net/inviteLink";
        try {
            String json = http("POST", url,
                "{\"action\":\"generate\"}", token, "application/json");
            return new JSONObject(json).optString("link", "");
        } catch (HttpError e) {
            if (e.code == 401) {
                refresh(c);
                token = ApoioApp.prefs(c).getString("id_token", "");
                String json = http("POST", url,
                    "{\"action\":\"generate\"}", token, "application/json");
                return new JSONObject(json).optString("link", "");
            }
            throw e;
        }
    }

    public static String friendly(Throwable t) {
        String m = t == null ? "" : String.valueOf(t.getMessage());
        if (t instanceof HttpError) {
            int code = ((HttpError) t).code;
            if (code == 403) return "O Firebase recusou (403). Falta a liberação "
                + "supportAdmins do seu código, ou as regras não permitem.";
            if (code == 400 && m.contains("OPERATION_NOT_ALLOWED"))
                return "A entrada anônima está desligada no Firebase.";
            if (code == 400 && m.contains("TOO_MANY_ATTEMPTS"))
                return "Muitas tentativas. Espere um pouco e tente de novo.";
            return "Firebase respondeu " + code + ": " + m;
        }
        if (m.contains("Unable to resolve host") || m.contains("timeout"))
            return "Sem internet no momento. Confira a conexão e tente de novo.";
        return m.isEmpty() ? String.valueOf(t) : m;
    }

    static final class HttpError extends Exception {
        final int code;
        HttpError(int code, String msg) { super(msg); this.code = code; }
    }

    private static String http(String method, String url, String body,
                               String token, String contentType) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setRequestMethod(method);
        con.setConnectTimeout(8000); con.setReadTimeout(10000);
        if (token != null && !token.isEmpty())
            con.setRequestProperty("Authorization", "Bearer " + token);
        if (body != null) {
            con.setDoOutput(true);
            if (contentType != null)
                con.setRequestProperty("Content-Type", contentType);
            try (OutputStream os = con.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = con.getResponseCode();
        InputStream in = code >= 200 && code < 300
            ? con.getInputStream() : con.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) try (BufferedReader br = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line; while ((line = br.readLine()) != null) sb.append(line);
        }
        con.disconnect();
        if (code < 200 || code >= 300) {
            String msg = sb.toString();
            try {
                JSONObject e = new JSONObject(msg).optJSONObject("error");
                if (e != null) msg = e.optString("message", msg)
                    + " (" + e.optString("status", "") + ")";
            } catch (Throwable ignored) {}
            if (msg.length() > 300) msg = msg.substring(0, 300);
            throw new HttpError(code, msg);
        }
        return sb.toString();
    }
}
