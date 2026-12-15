// Via Láxia — Cloud Functions (potência integral)
// Organiza vídeo publicado na hora, mantém contadores, caminho de download,
// guarda e-mail/dados da conta em índice privado e feed rápido.
// NUNCA apaga vídeos, usuários ou dados. Coleções novas são só de apoio.
const { onDocumentCreated, onDocumentUpdated, onDocumentWritten, onDocumentDeleted } = require("firebase-functions/v2/firestore");
const { onCall, onRequest, HttpsError } = require("firebase-functions/v2/https");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { beforeUserCreated } = require("firebase-functions/v2/identity");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const logger = require("firebase-functions/logger");

initializeApp();
const db = getFirestore();
const REGION = "southamerica-east1"; // São Paulo: perto dos usuários, resposta rápida
const FAST = { region: REGION, memory: "1GiB", cpu: 2, concurrency: 80, maxInstances: 20, timeoutSeconds: 60 };
const WARM = { ...FAST, minInstances: 1 }; // já ligado, sem espera na primeira publicação

const norm = (s) => String(s || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase().trim();
const tokens = (...parts) => [...new Set(parts.flatMap((p) => norm(p).split(/[^a-z0-9]+/)).filter((w) => w.length >= 2))].slice(0, 60);

// 1) Vídeo publicado: organiza em alta velocidade (índice de busca/feed separado,
//    sem mexer nos campos do documento do vídeo que o aplicativo usa).
exports.onVideoPublished = onDocumentCreated({ ...WARM, document: "videos/{videoId}" }, async (event) => {
  const v = event.data.data(), id = event.params.videoId;
  await db.doc(`videoIndex/${id}`).set({
    videoId: id, ownerUid: v.ownerUid || "", ownerUsername: v.ownerUsername || "",
    title: v.title || "", category: v.category || "", visibility: v.visibility || "public",
    status: v.status || "pending_review", allowDownload: v.allowDownload === true,
    storagePath: v.storagePath || "", playbackUrl: v.playbackUrl || "",
    searchTokens: tokens(v.title, v.caption, v.category, v.ownerName, v.ownerUsername),
    likeCount: 0, commentCount: 0, viewCount: 0, downloadCount: 0,
    createdAt: v.createdAt || FieldValue.serverTimestamp(), indexedAt: FieldValue.serverTimestamp(),
  }, { merge: true });
  await db.doc("stats/platform").set({ totalVideos: FieldValue.increment(1), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
  logger.info("video indexado", { id });
});

// 2) Vídeo aprovado/editado: índice acompanha na hora (sensibilidade).
exports.onVideoUpdated = onDocumentUpdated({ ...FAST, document: "videos/{videoId}" }, async (event) => {
  const v = event.data.after.data(), id = event.params.videoId;
  await db.doc(`videoIndex/${id}`).set({
    title: v.title || "", category: v.category || "", visibility: v.visibility || "public",
    status: v.status || "", allowDownload: v.allowDownload === true,
    storagePath: v.storagePath || "", playbackUrl: v.playbackUrl || "",
    searchTokens: tokens(v.title, v.caption, v.category, v.ownerName, v.ownerUsername),
    likeCount: v.likeCount || 0, commentCount: v.commentCount || 0, viewCount: v.viewCount || 0,
    indexedAt: FieldValue.serverTimestamp(),
  }, { merge: true });
});

// 3) Contadores vivos: curtida/comentário/seguir atualizam o número na hora.
const counter = (path, field, delta) => db.doc(path).set({ [field]: FieldValue.increment(delta) }, { merge: true }).catch(() => {});
exports.onLikeCreated = onDocumentCreated({ ...FAST, document: "videos/{videoId}/likes/{uid}" }, (e) => counter(`videos/${e.params.videoId}`, "likeCount", 1));
exports.onLikeDeleted = onDocumentDeleted({ ...FAST, document: "videos/{videoId}/likes/{uid}" }, (e) => counter(`videos/${e.params.videoId}`, "likeCount", -1));
exports.onCommentCreated = onDocumentCreated({ ...FAST, document: "videos/{videoId}/comments/{commentId}" }, (e) => counter(`videos/${e.params.videoId}`, "commentCount", 1));
exports.onCommentDeleted = onDocumentDeleted({ ...FAST, document: "videos/{videoId}/comments/{commentId}" }, (e) => counter(`videos/${e.params.videoId}`, "commentCount", -1));
exports.onFollowCreated = onDocumentCreated({ ...FAST, document: "users/{uid}/following/{targetUid}" }, async (e) => {
  await Promise.all([counter(`users/${e.params.uid}`, "followingCount", 1), counter(`users/${e.params.targetUid}`, "followerCount", 1)]);
});
exports.onFollowDeleted = onDocumentDeleted({ ...FAST, document: "users/{uid}/following/{targetUid}" }, async (e) => {
  await Promise.all([counter(`users/${e.params.uid}`, "followingCount", -1), counter(`users/${e.params.targetUid}`, "followerCount", -1)]);
});

// 4) Guardar e-mail e dados da conta: espelho privado (só servidor lê; regras
//    atuais já negam leitura dessas coleções novas pelo aplicativo).
exports.onAccountSaved = onDocumentWritten({ ...FAST, document: "users/{uid}/private/account" }, async (event) => {
  const d = event.data.after.exists ? event.data.after.data() : {};
  await db.doc(`accountIndex/${event.params.uid}`).set({
    uid: event.params.uid, email: norm(d.email), phone: d.phone || "",
    birthDate: d.birthDate || "", nickname: d.nickname || "",
    hasPhoto: Boolean(d.photoData), updatedAt: FieldValue.serverTimestamp(),
  }, { merge: true });
});
exports.onAuthUserCreated = beforeUserCreated({ region: REGION }, async (event) => {
  const u = event.data;
  await db.doc(`accountIndex/${u.uid}`).set({
    uid: u.uid, email: norm(u.email), createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp(),
  }, { merge: true });
});

// 5) Caminho do download: confere permissão do dono e entrega o caminho certo,
//    registrando o download para organizar o que os usuários mais baixam.
exports.getDownloadPath = onCall(WARM, async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Entre na sua conta para baixar.");
  const videoId = String(request.data?.videoId || "");
  if (!videoId) throw new HttpsError("invalid-argument", "Falta o vídeo.");
  const snap = await db.doc(`videos/${videoId}`).get();
  if (!snap.exists) throw new HttpsError("not-found", "Vídeo não encontrado.");
  const v = snap.data();
  const isOwner = v.ownerUid === request.auth.uid;
  if (!isOwner && (v.visibility !== "public" || v.status !== "approved")) throw new HttpsError("permission-denied", "Este vídeo não está público.");
  if (!isOwner && v.allowDownload !== true) throw new HttpsError("permission-denied", "O dono não liberou o download deste vídeo.");
  await Promise.all([
    db.collection("downloadEvents").add({ videoId, uid: request.auth.uid, createdAt: FieldValue.serverTimestamp() }),
    db.doc(`videoIndex/${videoId}`).set({ downloadCount: FieldValue.increment(1) }, { merge: true }),
  ]);
  return { videoId, storagePath: v.storagePath || "", playbackUrl: v.playbackUrl || "", title: v.title || "" };
});

// 6) Feed rápido: a cada 15 min monta a lista dos vídeos públicos aprovados
//    mais fortes, para o aplicativo abrir já com o caminho pronto.
exports.refreshFeedCache = onSchedule({ ...FAST, schedule: "every 15 minutes", timeZone: "America/Sao_Paulo" }, async () => {
  const snap = await db.collection("videoIndex").where("visibility", "==", "public").where("status", "==", "approved").limit(200).get();
  const items = snap.docs.map((d) => d.data())
    .sort((a, b) => ((b.likeCount || 0) * 3 + (b.commentCount || 0) * 2 + (b.viewCount || 0)) - ((a.likeCount || 0) * 3 + (a.commentCount || 0) * 2 + (a.viewCount || 0)))
    .slice(0, 100).map((v) => ({ videoId: v.videoId, ownerUid: v.ownerUid, title: v.title }));
  await db.doc("feedCache/top").set({ items, updatedAt: FieldValue.serverTimestamp() });
});

// 7) Denúncia nova entra na fila de moderação organizada (nada é apagado).
exports.onReportCreated = onDocumentCreated({ ...FAST, document: "reports/{reportId}" }, async (event) => {
  await db.doc(`moderationQueue/${event.params.reportId}`).set({ ...event.data.data(), queuedAt: FieldValue.serverTimestamp() }, { merge: true });
});

// 8) Saúde da máquina: responde rápido se está tudo ligado.
exports.health = onRequest({ ...WARM, cors: true }, async (req, res) => {
  await db.doc("config/appUpdate").get();
  res.json({ ok: true, app: "Via Láxia", functions: "potencia-integral", time: new Date().toISOString() });
});
