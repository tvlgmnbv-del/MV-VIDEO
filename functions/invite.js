// Via Láxia 0.47.78 — Link de convite só do Apoio, uso único.
// Gerar um novo substitui o resumo guardado e invalida o anterior;
// usar (baixar/abrir) consome. Só o hash fica no Firestore.
const { onRequest } = require("firebase-functions/v2/https");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getAuth } = require("firebase-admin/auth");
const crypto = require("crypto");

const db = getFirestore();
const FAST = { region: "southamerica-east1", memory: "1GiB", cpu: 2, concurrency: 80, maxInstances: 20, timeoutSeconds: 60, cors: true };
const ref = () => db.doc("config/inviteLink");
const hash = (token) => crypto.createHash("sha256").update(String(token || "")).digest("hex");
const same = (a, b) => a && b && a.length === b.length
  && crypto.timingSafeEqual(Buffer.from(a), Buffer.from(b));

exports.inviteLink = onRequest(FAST, async (req, res) => {
  if (req.method !== "POST") return res.status(405).json({ ok: false });
  const action = String(req.body?.action || "");
  try {
    if (action === "generate") {
      const bearer = String(req.headers.authorization || "").replace(/^Bearer\s+/i, "");
      if (!bearer) return res.status(401).json({ ok: false, error: "unauthenticated" });
      const decoded = await getAuth().verifyIdToken(bearer);
      const admin = await db.doc(`supportAdmins/${decoded.uid}`).get();
      if (!admin.exists) return res.status(403).json({ ok: false, error: "not-admin" });
      const token = crypto.randomBytes(24).toString("base64url");
      await ref().set({
        tokenHash: hash(token), used: false,
        createdAt: FieldValue.serverTimestamp(), createdBy: decoded.uid,
      });
      return res.json({ ok: true,
        link: `https://tvlgmnbv-del.github.io/MV-VIDEO/?convite=${token}` });
    }
    if (action === "validate" || action === "consume") {
      const tokenHash = hash(req.body?.token);
      const result = await db.runTransaction(async (tx) => {
        const snap = await tx.get(ref());
        const data = snap.exists ? snap.data() : {};
        const valid = same(data.tokenHash, tokenHash) && data.used !== true;
        if (valid && action === "consume") {
          tx.set(ref(), { used: true, usedAt: FieldValue.serverTimestamp() },
            { merge: true });
        }
        return valid;
      });
      return res.json({ ok: true, valid: result });
    }
    return res.status(400).json({ ok: false, error: "bad-action" });
  } catch (e) {
    return res.status(500).json({ ok: false, error: "server" });
  }
});
