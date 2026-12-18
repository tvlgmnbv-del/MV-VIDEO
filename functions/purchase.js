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

// Regras do Marco (18/12/2026): ID único por pedido; só credita
// depois da confirmação dele; salva quem comprou, quanto pagou,
// data e se foi liberado; nunca libera só porque o usuário disse
// que pagou (copiedAt não prova nada); não cai duas vezes; e o
// servidor NÃO confia só no celular — pacote e preço são
// conferidos aqui, na tabela oficial (2 diamantes = R$ 1,00).
const PACK_DIAMONDS = [2, 10, 20, 30, 40, 50, 100, 150, 200, 500];
const expectedReais = (diamonds) => diamonds / 2;
function validateOrder(o) {
  const uid = String(o.uid || "");
  const diamonds = Number(o.diamonds || 0);
  const amount = Number(o.amountReais || 0);
  if (!uid) return "pedido sem usuário";
  if (!PACK_DIAMONDS.includes(diamonds)) return "pacote fora da tabela oficial";
  if (amount !== expectedReais(diamonds)) return "preço não bate com a tabela oficial";
  if (o.amountCents !== undefined && Number(o.amountCents) !== amount * 100) {
    return "valor em centavos não bate";
  }
  if (o.liberado === true) return "pedido já nasceu liberado";
  return "";
}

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
    // Quem comprou vem do cadastro no servidor, não do que o
    // celular afirmou no pedido.
    const number = Number(user.memberNumber || 0);
    const username = String(user.username || "").replace(/^@/, "");
    const name = String(user.displayName || user.name || "");
    const diamonds = Number(o.diamonds || 0);
    const amount = Number(o.amountReais || 0);
    const invalid = validateOrder(o) || (uid && !user.memberNumber && !username
      ? "comprador não encontrado no cadastro" : "");
    if (invalid) {
      // Pedido fora da tabela nunca aguarda liberação: fica
      // registrado como inválido, sem creditar nada.
      await db.doc(`diamondOrders/${orderId}`).set({
        orderId, status: "invalido", analysisStatus: "recusado",
        liberado: false, invalidReason: invalid,
        serverCheckedAt: FieldValue.serverTimestamp(),
      }, { merge: true });
      await db.doc(`admin_messages/purchase_${orderId}`).set({
        text: `Compra inválida recusada pelo servidor (${invalid}). `
          + `Pedido ${orderId}, usuário ${uid}, ${diamonds} diamantes = `
          + `R$ ${money(amount)}. Nada foi creditado.`,
        from: "sistema", source: "compra-diamantes", status: "invalido",
        senderUid: uid, orderId, diamonds, amountReais: amount,
        createdAt: Date.now(),
      }, { merge: true });
      logger.warn("compra inválida", { orderId, invalid });
      return;
    }
    // Registro oficial do pedido: quem, quanto, data do servidor
    // e liberado=false até o Marco confirmar.
    await db.doc(`diamondOrders/${orderId}`).set({
      orderId, buyerUid: uid, buyerNumber: number, buyerName: name,
      buyerUsername: username,
      buyerIdentification: user.identification || "",
      amountCents: amount * 100, liberado: false,
      serverValidated: true,
      serverReceivedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    const text = `Compra de diamantes do usuário nº ${number} (${name} @${username}): `
      + `${diamonds} diamantes = R$ ${money(amount)}. Pedido ${orderId}. `
      + "Aguardando validação do Marco: liberar só se o Pix caiu; "
      + "sem pagamento, recusar.";
    await db.doc(`admin_messages/purchase_${orderId}`).set({
      text, from: "usuario", source: "compra-diamantes",
      status: "aguardando_validacao", senderUid: uid, senderName: name,
      userNumber: number, memberNumber: number,
      identification: user.identification || "",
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
  if (typeof request.data?.approve !== "boolean") {
    throw new HttpsError("invalid-argument",
      "Decisão precisa ser liberar ou recusar, explicitamente.");
  }
  const approve = request.data.approve;
  if (!orderId) throw new HttpsError("invalid-argument", "Falta o pedido.");
  const orderRef = db.doc(`diamondOrders/${orderId}`);
  const result = await db.runTransaction(async (tx) => {
    const snap = await tx.get(orderRef);
    if (!snap.exists) throw new HttpsError("not-found", "Pedido não encontrado.");
    const o = snap.data() || {};
    if (o.status === "concluido" || o.status === "recusado") {
      return { alreadyDecided: true, status: o.status };
    }
    if (o.status !== "aguardando") {
      throw new HttpsError("failed-precondition",
        "Pedido não está aguardando validação.");
    }
    // Conferência de novo no servidor, na hora de creditar:
    // pacote/preço da tabela oficial, nunca o que o celular
    // mandou. copiedAt (copiou o Pix) não prova pagamento e
    // não entra nesta decisão: quem confirma é o Marco.
    const invalid = validateOrder(o);
    if (invalid) {
      throw new HttpsError("failed-precondition",
        `Pedido inválido: ${invalid}. Nada foi creditado.`);
    }
    const uid = String(o.uid || "");
    const diamonds = Number(o.diamonds || 0);
    const amount = Number(o.amountReais || 0);
    const now = FieldValue.serverTimestamp();
    if (approve) {
      if (!uid || diamonds <= 0) throw new HttpsError("failed-precondition", "Pedido sem usuário ou diamantes.");
      const buyer = await tx.get(db.doc(`users/${uid}`));
      if (!buyer.exists) {
        throw new HttpsError("failed-precondition",
          "Comprador não encontrado no cadastro.");
      }
      // Registro determinístico: mesmo pedido nunca gera dois
      // créditos, mesmo com toque duplo ou decisão repetida.
      const txRef = db.doc(`diamondTransactions/${uid}/items/purchase_${orderId}`);
      const prior = await tx.get(txRef);
      if (prior.exists) return { alreadyDecided: true, status: "concluido" };
      const walletRef = db.doc(`diamondWallets/${uid}`);
      const wallet = await tx.get(walletRef);
      const balance = (wallet.exists ? Number(wallet.data().balance || 0) : 0) + diamonds;
      tx.set(walletRef, { uid, balance, updatedAt: now }, { merge: true });
      tx.set(txRef, {
        type: "purchase_pix", orderId, amount: diamonds,
        amountReais: amount, amountCents: amount * 100,
        buyerUid: uid,
        buyerNumber: Number(buyer.data().memberNumber || 0),
        buyerName: String(buyer.data().displayName || buyer.data().name || ""),
        buyerUsername: String(buyer.data().username || "").replace(/^@/, ""),
        liberado: true, decidedBy: request.auth.uid,
        balanceAfter: balance, createdAt: now,
      });
      tx.set(orderRef, { status: "concluido", analysisStatus: "liberado",
        liberado: true, creditedDiamonds: diamonds,
        amountCents: amount * 100, balanceAfter: balance,
        decidedBy: request.auth.uid, decidedAt: now,
        releasedAt: now }, { merge: true });
      tx.set(db.doc(`admin_messages/purchase_${orderId}`),
        { status: "liberado", decidedAt: Date.now() }, { merge: true });
      return { alreadyDecided: false, status: "concluido", balance };
    }
    tx.set(orderRef, { status: "recusado", analysisStatus: "recusado",
      liberado: false, decisionReason: "pagamento_nao_confirmado",
      decidedBy: request.auth.uid, decidedAt: now }, { merge: true });
    tx.set(db.doc(`admin_messages/purchase_${orderId}`),
      { status: "recusado", decidedAt: Date.now() }, { merge: true });
    return { alreadyDecided: false, status: "recusado" };
  });
  logger.info("compra decidida", { orderId, approve, ...result });
  return { ok: true, orderId, ...result };
});
