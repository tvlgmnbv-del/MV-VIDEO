// Acesso de Marco Lopes: notificação para os usuários.
// Só o desenvolvedor (usuário nº 1, identificação Marco01) ou
// admin do apoio (supportAdmins/{uid}) envia — conferido aqui
// no servidor, nunca só na tela. Reaproveita o mecanismo que já
// existe: notifications/{uid}/items + FCM (tokens do aparelho;
// para todos, o tópico via-laxia-videos já assinado no registro
// do aparelho). Nada aqui credita, bloqueia ou apaga dados.
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const logger = require("firebase-functions/logger");

const db = getFirestore();
const FAST = { region: "southamerica-east1", memory: "1GiB", cpu: 2, concurrency: 80, maxInstances: 20, timeoutSeconds: 300 };
const TYPE = "developer_notice";

async function assertDeveloper(uid) {
  const [user, admin] = await Promise.all([
    db.doc(`users/${uid}`).get().catch(() => null),
    db.doc(`supportAdmins/${uid}`).get().catch(() => null),
  ]);
  const marco = Boolean(user && user.exists
    && Number(user.data().memberNumber || 0) === 1
    && String(user.data().identification || "") === "Marco01");
  if (!marco && !(admin && admin.exists)) {
    throw new HttpsError("permission-denied",
      "Só o desenvolvedor Marco Lopes ou o apoio envia notificação.");
  }
}

function noticeDoc(title, body, sentBy) {
  return {
    title, body, type: TYPE, read: false, sentBy,
    createdAt: FieldValue.serverTimestamp(),
  };
}

async function pushToUser(uid, title, body) {
  const t = await db.doc(`fcmTokens/${uid}`).get().catch(() => null);
  const tokens = t && t.exists ? (t.data().tokens || []) : [];
  if (!tokens.length) return 0;
  const res = await getMessaging().sendEachForMulticast({
    tokens,
    notification: { title, body },
    data: { type: TYPE },
    android: { priority: "high" },
  }).catch((e) => {
    logger.warn("push desenvolvedor falhou", e);
    return null;
  });
  return res ? res.successCount : 0;
}

exports.sendDeveloperNotification = onCall(FAST, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Entre na sua conta.");
  }
  await assertDeveloper(request.auth.uid);
  const title = String(request.data?.title || "Via Láxia")
    .trim().slice(0, 80) || "Via Láxia";
  const body = String(request.data?.body || "").trim();
  if (!body) {
    throw new HttpsError("invalid-argument",
      "Escreva a mensagem da notificação.");
  }
  if (body.length > 500) {
    throw new HttpsError("invalid-argument",
      "Mensagem muito longa: no máximo 500 letras.");
  }
  const targetUid = String(request.data?.targetUid || "").trim();
  const all = request.data?.all === true;
  if (!all && !targetUid) {
    throw new HttpsError("invalid-argument",
      "Escolha um usuário ou envie para todos.");
  }

  if (!all) {
    const target = await db.doc(`users/${targetUid}`).get();
    if (!target.exists) {
      throw new HttpsError("not-found", "Usuário não encontrado.");
    }
    await db.collection(`notifications/${targetUid}/items`)
      .add(noticeDoc(title, body, request.auth.uid));
    const pushed = await pushToUser(targetUid, title, body);
    logger.info("notificação do desenvolvedor", {
      targetUid, pushed, by: request.auth.uid,
    });
    return { ok: true, sent: 1, pushed };
  }

  // Todos os usuários vinculados, online ou não, em páginas:
  // grava o aviso na caixa de cada um em lotes e manda um push
  // só pelo tópico que os aparelhos já assinam.
  let sent = 0;
  let last = null;
  for (;;) {
    let query = db.collection("users")
      .orderBy("memberNumber").limit(400);
    if (last) query = query.startAfter(last);
    const snap = await query.get();
    if (snap.empty) break;
    const batch = db.batch();
    for (const doc of snap.docs) {
      batch.set(
        db.collection(`notifications/${doc.id}/items`).doc(),
        noticeDoc(title, body, request.auth.uid));
    }
    await batch.commit();
    sent += snap.size;
    last = snap.docs[snap.docs.length - 1];
    if (snap.size < 400) break;
  }
  await getMessaging().send({
    topic: "via-laxia-videos",
    notification: { title, body },
    data: { type: TYPE },
    android: {
      priority: "high",
      notification: { channelId: "via_laxia_videos", sound: "default" },
    },
  }).catch((e) => logger.warn("push para todos falhou", e));
  logger.info("notificação do desenvolvedor para todos", {
    sent, by: request.auth.uid,
  });
  return { ok: true, sent };
});
