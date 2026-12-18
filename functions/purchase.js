// Compra de diamantes: ViaLáxia -> Firebase -> apoio -> Marco valida
// -> comando volta ao Firebase -> libera ou recusa. Nada libera sozinho
// aqui: só a decisão do admin do apoio credita (fora a regra futura do
// comprovante que bate com o pedido, que não mora neste arquivo).
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const logger = require("firebase-functions/logger");

const db = getFirestore();
const FAST = { region: "southamerica-east1", memory: "1GiB", cpu: 2, concurrency: 80, maxInstances: 20, timeoutSeconds: 60 };
const money = (v) => Number(v || 0).toFixed(2).replace(".", ",");

// Pedido criado na ViaLáxia aciona o apoio imediatamente:
// admin_messages (determinístico, sem duplicar) + FCM central_admin.
exports.onDiamondOrderCreated = onDocumentCreated(
  { ...FAST, document: "diamondOrders/{orderId}" },
  async (event) => {
    const o = event.data.data() || {};
    const orderId = event.params.orderId;
    const uid = String(o.uid || "");
    let user = {};
    if (uid) {
      const snap = await db.doc(`users/${uid}`).get().catch(() => null);
      if (snap && snap.exists) user = snap.data() || {};
    }
    const number = Number(o.memberNumber || user.memberNumber || 0);
    const username = String(o.username || user.username || "").replace(/^@/, "");
    const name = String(o.userName || user.displayName || user.name || "");
    const diamonds = Number(o.diamonds || 0);
    const amount = Number(o.amountReais || 0);
    const text = `Compra de diamantes do usuário nº ${number} (${name} @${username}): `
      + `${diamonds} diamantes = R$ ${money(amount)}. Pedido ${orderId}. `
      + "Aguardando validação do Marco: liberar só se o Pix caiu; "
      + "sem pagamento, recusar.";
    await db.doc(`admin_messages/purchase_${orderId}`).set({
      text, from: "usuario", source: "compra-diamantes",
      status: "aguardando_validacao", senderUid: uid, senderName: name,
      userNumber: number, memberNumber: number,
      identification: o.identification || user.identification || "",
      username, orderId, diamonds, amountReais: amount,
      createdAt: Date.now(),
    }, { merge: true });
    await getMessaging().send({
      topic: "central_admin",
      notification: { title: "Compra de diamantes 💎", body: text },
      data: { type: "diamond_purchase", orderId, uid },
      android: { priority: "high", notification: { sound: "default", channelId: "central_events" } },
    }).catch((e) => logger.warn("push compra falhou", e));
  }
);

// Comando do Marco pelo apoio OU pela área Acesso de Marco Lopes
// dentro da ViaLáxia (segunda segurança se o apoio der problema):
// approve credita uma vez só (transação, idempotente pelo status
// do pedido); reject não credita nada. Ambos gravam o retorno no
// pedido (a ViaLáxia ouve e avisa na hora) e no admin_messages.
exports.decideDiamondOrder = onCall(FAST, async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Entre na sua conta.");
  const [user, admin] = await Promise.all([
    db.doc(`users/${request.auth.uid}`).get().catch(() => null),
    db.doc(`supportAdmins/${request.auth.uid}`).get().catch(() => null),
  ]);
  const marco = Boolean(user && user.exists
    && Number(user.data().memberNumber || 0) === 1
    && String(user.data().identification || "") === "Marco01");
  if (!marco && !(admin && admin.exists)) {
    throw new HttpsError("permission-denied",
      "Só o Marco Lopes ou o apoio decide compra.");
  }
  const orderId = String(request.data?.orderId || "").trim();
  const approve = request.data?.approve === true;
  if (!orderId) throw new HttpsError("invalid-argument", "Falta o pedido.");
  const orderRef = db.doc(`diamondOrders/${orderId}`);
  const result = await db.runTransaction(async (tx) => {
    const snap = await tx.get(orderRef);
    if (!snap.exists) throw new HttpsError("not-found", "Pedido não encontrado.");
    const o = snap.data() || {};
    if (o.status === "concluido" || o.status === "recusado") {
      return { alreadyDecided: true, status: o.status };
    }
    const uid = String(o.uid || "");
    const diamonds = Number(o.diamonds || 0);
    const now = FieldValue.serverTimestamp();
    if (approve) {
      if (!uid || diamonds <= 0) throw new HttpsError("failed-precondition", "Pedido sem usuário ou diamantes.");
      const walletRef = db.doc(`diamondWallets/${uid}`);
      const wallet = await tx.get(walletRef);
      const balance = (wallet.exists ? Number(wallet.data().balance || 0) : 0) + diamonds;
      tx.set(walletRef, { uid, balance, updatedAt: now }, { merge: true });
      tx.set(db.collection(`diamondTransactions/${uid}/items`).doc(), {
        type: "purchase_pix", orderId, amount: diamonds,
        balanceAfter: balance, createdAt: now,
      });
      tx.set(orderRef, { status: "concluido", analysisStatus: "liberado",
        decidedBy: request.auth.uid, decidedAt: now }, { merge: true });
      tx.set(db.doc(`admin_messages/purchase_${orderId}`),
        { status: "liberado", decidedAt: Date.now() }, { merge: true });
      return { alreadyDecided: false, status: "concluido", balance };
    }
    tx.set(orderRef, { status: "recusado", analysisStatus: "recusado",
      decisionReason: "pagamento_nao_confirmado",
      decidedBy: request.auth.uid, decidedAt: now }, { merge: true });
    tx.set(db.doc(`admin_messages/purchase_${orderId}`),
      { status: "recusado", decidedAt: Date.now() }, { merge: true });
    return { alreadyDecided: false, status: "recusado" };
  });
  logger.info("compra decidida", { orderId, approve, ...result });
  return { ok: true, orderId, ...result };
});
