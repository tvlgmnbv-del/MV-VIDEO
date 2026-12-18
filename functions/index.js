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
const { getMessaging } = require("firebase-admin/messaging");
const logger = require("firebase-functions/logger");
const crypto = require("crypto");
const { GoogleAuth } = require("google-auth-library");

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
async function likeDelta(videoId, delta) {
  await counter(`videos/${videoId}`, "likeCount", delta);
  const snap = await db.doc(`videos/${videoId}`).get().catch(() => null);
  const ownerUid = snap && snap.exists ? snap.data().ownerUid : "";
  if (ownerUid) { await counter(`users/${ownerUid}`, "likeCount", delta); await evaluateLive(ownerUid); }
}
exports.onLikeCreated = onDocumentCreated({ ...FAST, document: "videos/{videoId}/likes/{uid}" }, (e) => likeDelta(e.params.videoId, 1));
exports.onLikeDeleted = onDocumentDeleted({ ...FAST, document: "videos/{videoId}/likes/{uid}" }, (e) => likeDelta(e.params.videoId, -1));
exports.onCommentCreated = onDocumentCreated({ ...FAST, document: "videos/{videoId}/comments/{commentId}" }, (e) => counter(`videos/${e.params.videoId}`, "commentCount", 1));
exports.onCommentDeleted = onDocumentDeleted({ ...FAST, document: "videos/{videoId}/comments/{commentId}" }, (e) => counter(`videos/${e.params.videoId}`, "commentCount", -1));
exports.onFollowCreated = onDocumentCreated({ ...FAST, document: "users/{uid}/following/{targetUid}" }, async (e) => {
  await Promise.all([counter(`users/${e.params.uid}`, "followingCount", 1), counter(`users/${e.params.targetUid}`, "followerCount", 1)]);
  await evaluateLive(e.params.targetUid);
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

// 7) Live automática: 140 seguidores + 1000 curtidas + nenhuma denúncia
//    libera a live sozinho e manda aviso para o usuário.
async function notify(uid, title, body, type) {
  await db.collection(`notifications/${uid}/items`).add({ title, body, type, read: false, createdAt: FieldValue.serverTimestamp() });
  const t = await db.doc(`fcmTokens/${uid}`).get().catch(() => null);
  const tokensList = t && t.exists ? (t.data().tokens || []) : [];
  if (tokensList.length) await getMessaging().sendEachForMulticast({ tokens: tokensList, notification: { title, body }, data: { type }, android: { priority: "high" } }).catch(() => {});
}
async function evaluateLive(uid) {
  if (!uid) return;
  const [userSnap, liveSnap, reports] = await Promise.all([
    db.doc(`users/${uid}`).get(), db.doc(`liveAccess/${uid}`).get(),
    db.collection("reports").where("targetOwnerUid", "==", uid).limit(1).get(),
  ]);
  if (!userSnap.exists) return;
  const u = userSnap.data(), already = liveSnap.exists && liveSnap.data().enabled === true;
  const eligible = (u.followerCount || 0) >= 140 && (u.likeCount || 0) >= 1000 && reports.empty;
  if (eligible && !already) {
    await db.doc(`liveAccess/${uid}`).set({ uid, enabled: true, status: "released", followerCount: u.followerCount || 0, likeCount: u.likeCount || 0, reportCount: 0, releasedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    await notify(uid, "Sua live foi liberada! 🎉", "Você alcançou 140 seguidores, 1000 curtidas e nenhuma denúncia. Agora você já pode fazer live no Via Láxia.", "live_released");
    logger.info("live liberada", { uid });
  } else if (!eligible && already && !reports.empty) {
    await db.doc(`liveAccess/${uid}`).set({ enabled: false, status: "pending_review", updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    await notify(uid, "Live em revisão", "Recebemos uma denúncia e sua live ficou em revisão até a equipe conferir.", "live_review");
  }
}
exports.onUserUpdatedLive = onDocumentUpdated({ ...FAST, document: "users/{uid}" }, (e) => evaluateLive(e.params.uid));
exports.checkLiveEligibility = onCall(FAST, async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Entre na sua conta.");
  await evaluateLive(request.auth.uid);
  const snap = await db.doc(`liveAccess/${request.auth.uid}`).get();
  return snap.exists ? snap.data() : { enabled: false, status: "not_released" };
});

// 8) Denúncia nova entra na fila de moderação organizada (nada é apagado)
//    e a live do denunciado fica em revisão.
exports.onReportCreated = onDocumentCreated({ ...FAST, document: "reports/{reportId}" }, async (event) => {
  const r = event.data.data();
  await db.doc(`moderationQueue/${event.params.reportId}`).set({ ...r, queuedAt: FieldValue.serverTimestamp() }, { merge: true });
  if (r.targetOwnerUid) await evaluateLive(r.targetOwnerUid);
});

// 9) Aviso automático tipo Mercado Livre: alguém publicou vídeo, todos os
//    celulares com Via Láxia recebem aviso falando quem publicou (FCM).
const VIDEO_TOPIC = "via-laxia-videos";
exports.registerDeviceToken = onCall(FAST, async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Entre na sua conta.");
  const token = String(request.data?.token || "");
  if (!token) throw new HttpsError("invalid-argument", "Falta o token do aparelho.");
  await db.doc(`fcmTokens/${request.auth.uid}`).set({ uid: request.auth.uid, tokens: FieldValue.arrayUnion(token), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
  await getMessaging().subscribeToTopic([token], VIDEO_TOPIC).catch((e) => logger.warn("subscribe falhou", e));
  return { ok: true, topic: VIDEO_TOPIC };
});
async function pushNewVideo(id, v) {
  const idxRef = db.doc(`videoIndex/${id}`), idx = await idxRef.get();
  if (idx.exists && idx.data().notifiedAt) return; // um aviso só por vídeo
  const who = v.ownerName || v.ownerUsername || "Alguém";
  await getMessaging().send({
    topic: VIDEO_TOPIC,
    notification: { title: "Via Láxia 📲", body: `${who} publicou um vídeo novo: ${v.title || "assista agora"}` },
    data: { type: "new_video", videoId: id, ownerUid: v.ownerUid || "" },
    android: { priority: "high", notification: { channelId: "via_laxia_videos", sound: "default" } },
  }).catch((e) => logger.warn("push falhou", e));
  await idxRef.set({ notifiedAt: FieldValue.serverTimestamp() }, { merge: true });
}
exports.onVideoNotify = onDocumentCreated({ ...WARM, document: "videos/{videoId}" }, async (event) => {
  const v = event.data.data();
  if (v.visibility === "public") await pushNewVideo(event.params.videoId, v);
});
exports.onVideoApprovedNotify = onDocumentUpdated({ ...FAST, document: "videos/{videoId}" }, async (event) => {
  const before = event.data.before.data(), after = event.data.after.data();
  if (before.status !== "approved" && after.status === "approved" && after.visibility === "public") await pushNewVideo(event.params.videoId, after);
});


// 11) Diamantes 0.47.6 — compra pelo Google Play, crédito SÓ no servidor.
//    O aplicativo nunca soma saldo: ele manda productId + purchaseToken e
//    esta função confirma a compra na Google Play Developer API
//    (androidpublisher) antes de creditar. Sem a API ligada no Play Console
//    (projeto mv-video-d3ed0 + conta de serviço do Firebase com acesso), a
//    compra fica "pending" e NADA é creditado — nunca se credita no escuro.
//    Saque/pagamento aos criadores NÃO está aqui: é a próxima etapa
//    (provedor de pagamento + dados de quem saca: nome, CPF, data de
//    nascimento, Pix/conta). Coleções:
//      diamondWallets/{uid}               { balance, received }
//      diamondTransactions/{uid}/items    histórico de compras/presentes
//      diamondPurchases/{sha256(token)}   comprovante (idempotente)
const DIAMOND_PACKS = {
  diamonds_100: 100, diamonds_500: 500, diamonds_1000: 1000,
  diamonds_5000: 5000, diamonds_10000: 10000,
};
const DIAMOND_GIFT_COSTS = [10, 20, 50, 200, 1000];

exports.verifyDiamondPurchase = onCall(FAST, async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Entre na sua conta para comprar diamantes.");
  const productId = String(request.data?.productId || "");
  const purchaseToken = String(request.data?.purchaseToken || "");
  const amount = DIAMOND_PACKS[productId];
  if (!amount) throw new HttpsError("invalid-argument", "Pacote de diamantes inválido.");
  if (!purchaseToken) throw new HttpsError("invalid-argument", "Falta o comprovante da compra.");
  const uid = request.auth.uid;
  const purchaseId = crypto.createHash("sha256").update(purchaseToken).digest("hex");
  const purchaseRef = db.doc(`diamondPurchases/${purchaseId}`);
  const existing = await purchaseRef.get();
  if (existing.exists && existing.data().status === "credited") {
    const wallet = await db.doc(`diamondWallets/${uid}`).get();
    return { status: "credited", amount, balance: wallet.exists ? (wallet.data().balance || 0) : 0, alreadyCredited: true };
  }
  await purchaseRef.set({
    uid, productId, amount, status: "pending",
    createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp(),
  }, { merge: true });
  // Confirmação no Google Play Developer API (conta de serviço do Firebase).
  let verified = false;
  let playError = "";
  try {
    const auth = new GoogleAuth({ scopes: ["https://www.googleapis.com/auth/androidpublisher"] });
    const client = await auth.getClient();
    const res = await client.request({
      url: `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/com.mvvideo.app/purchases/products/${productId}/tokens/${encodeURIComponent(purchaseToken)}`,
    });
    const data = res.data || {};
    if (data.purchaseState === 0) verified = true;
    else playError = "Compra não confirmada pelo Google Play (purchaseState=" + data.purchaseState + ").";
  } catch (e) {
    playError = "Google Play Developer API indisponível: " + String((e && e.message) || "erro desconhecido").slice(0, 200)
      + " Ative a API no Play Console e libere a conta de serviço do Firebase.";
    logger.warn("verificação de diamantes pendente", { uid, productId, error: playError });
  }
  if (!verified) {
    await purchaseRef.set({ status: "pending", lastError: playError, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    return {
      status: "pending", amount,
      message: "Compra recebida e guardada. Falta a confirmação do Google Play — o saldo entra assim que a API do Play estiver ligada. Não foi cobrado nada duas vezes.",
    };
  }
  const credited = await db.runTransaction(async (tx) => {
    const snap = await tx.get(purchaseRef);
    if (snap.exists && snap.data().status === "credited") return false;
    const walletRef = db.doc(`diamondWallets/${uid}`);
    const walletSnap = await tx.get(walletRef);
    const balance = (walletSnap.exists ? (walletSnap.data().balance || 0) : 0) + amount;
    tx.set(walletRef, { uid, balance, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    tx.set(purchaseRef, { status: "credited", creditedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    tx.set(db.collection(`diamondTransactions/${uid}/items`).doc(),
      { type: "purchase", productId, amount, balanceAfter: balance, createdAt: FieldValue.serverTimestamp() });
    return true;
  });
  const wallet = await db.doc(`diamondWallets/${uid}`).get();
  return { status: "credited", amount, balance: wallet.exists ? (wallet.data().balance || 0) : 0, alreadyCredited: !credited };
});

// Presente com diamantes: tira do saldo de quem envia e soma no recebido
// de quem recebe, tudo numa transação do servidor.
exports.sendDiamondGift = onCall(FAST, async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Entre na sua conta para presentear.");
  const targetUsername = String(request.data?.targetUsername || "").replace(/^@/, "").trim().toLowerCase();
  const cost = Number(request.data?.cost || 0);
  const giftName = String(request.data?.giftName || "presente").slice(0, 80);
  if (!targetUsername) throw new HttpsError("invalid-argument", "Falta o @ de quem vai receber.");
  if (!DIAMOND_GIFT_COSTS.includes(cost)) throw new HttpsError("invalid-argument", "Valor do presente inválido.");
  const nameSnap = await db.doc(`usernames/${targetUsername}`).get();
  if (!nameSnap.exists) throw new HttpsError("not-found", "Não achei esse @ no Via Láxia.");
  const targetUid = nameSnap.data().uid;
  if (!targetUid) throw new HttpsError("not-found", "Não achei esse @ no Via Láxia.");
  if (targetUid === request.auth.uid) throw new HttpsError("invalid-argument", "Você não pode presentear a si mesmo.");
  const newBalance = await db.runTransaction(async (tx) => {
    const senderRef = db.doc(`diamondWallets/${request.auth.uid}`);
    const senderSnap = await tx.get(senderRef);
    const balance = senderSnap.exists ? (senderSnap.data().balance || 0) : 0;
    if (balance < cost) throw new HttpsError("failed-precondition", "Saldo de diamantes insuficiente.");
    tx.set(senderRef, { uid: request.auth.uid, balance: balance - cost, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    tx.set(db.doc(`diamondWallets/${targetUid}`),
      { uid: targetUid, received: FieldValue.increment(cost), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    tx.set(db.collection(`diamondTransactions/${request.auth.uid}/items`).doc(),
      { type: "gift_sent", giftName, targetUid, amount: cost, balanceAfter: balance - cost, createdAt: FieldValue.serverTimestamp() });
    tx.set(db.collection(`diamondTransactions/${targetUid}/items`).doc(),
      { type: "gift_received", giftName, fromUid: request.auth.uid, amount: cost, createdAt: FieldValue.serverTimestamp() });
    return balance - cost;
  });
  return { ok: true, newBalance };
});

// Saldo e histórico da carteira (só a própria conta).
exports.getDiamondWallet = onCall(FAST, async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Entre na sua conta para ver seus diamantes.");
  const uid = request.auth.uid;
  const snap = await db.doc(`diamondWallets/${uid}`).get();
  const txSnap = await db.collection(`diamondTransactions/${uid}/items`).orderBy("createdAt", "desc").limit(20).get();
  return {
    balance: snap.exists ? (snap.data().balance || 0) : 0,
    received: snap.exists ? (snap.data().received || 0) : 0,
    transactions: txSnap.docs.map((d) => {
      const data = d.data();
      return { id: d.id, type: data.type || "", amount: data.amount || 0, giftName: data.giftName || "", productId: data.productId || "" };
    }),
  };
});


// 10) Saúde da máquina: responde rápido se está tudo ligado.
exports.health = onRequest({ ...WARM, cors: true }, async (req, res) => {
  await db.doc("config/appUpdate").get();
  res.json({ ok: true, app: "Via Láxia", functions: "potencia-integral", time: new Date().toISOString() });
});

// Central do Marco (0.47.6): as funções de notificação da central
// (usuário entrou/saiu, mensagem de suporte) moram em functions/central.js.
Object.assign(exports, require("./central"));
// 0.47.77: mercado, mochila e saque (functions/market.js).
Object.assign(exports, require("./market"));
// 0.47.78: link de convite uso único, só pelo Apoio.
Object.assign(exports, require("./invite"));
// Compra: pedido aciona apoio na hora; decisão do Marco libera/recusa.
Object.assign(exports, require("./purchase"));
// Acesso de Marco Lopes: notificação para os usuários (só Marco/apoio).
Object.assign(exports, require("./developer"));
// Proteção de menores: maioridade registrada, bloqueio adulto↔menor.
Object.assign(exports, require("./childSafety"));
