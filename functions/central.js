// Central do Via Láxia — Cloud Functions de notificação
//
// O que faz: quando um usuário entra, sai ou manda mensagem no suporte,
// grava um evento em admin_events e manda uma notificação (FCM) para o
// tópico "central_admin" — que é o celular do Marco, onde está a central.
//
// COMO LIGAR (passo do dono, no Firebase):
// 1) Copiar este arquivo para functions/central.js (já está aqui).
// 2) No fim de functions/index.js, acrescentar uma linha:
//      Object.assign(exports, require("./central"));
// 3) Fazer deploy: firebase deploy --only functions
//    (na conta dona marcolopesvanescaviera2@gmail.com).
//
// NADA de vídeos passa por aqui: só nome, e-mail, tipo do evento e hora.
// A central lê admin_events e support_chats; o app Via Láxia lê as
// respostas em support_chats/{chatId}/messages.

const { onDocumentCreated, onDocumentDeleted } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const logger = require("firebase-functions/logger");

// Já inicializado por functions/index.js quando este arquivo é
// carregado por require("./central"); sem o try o deploy cai com
// "The default Firebase app already exists" (duplicate-app).
try { initializeApp(); } catch (e) { /* app já inicializado */ }
const db = getFirestore();
const REGION = "southamerica-east1";
const FAST = { region: REGION, memory: "1GiB", cpu: 2, concurrency: 80, maxInstances: 20, timeoutSeconds: 60 };
const ADMIN_TOPIC = "central_admin";

async function notifyAdmin(title, body, data) {
  await db.collection("admin_events").add({
    type: data.type || "info",
    uid: data.uid || "",
    userName: data.userName || "",
    userEmail: data.userEmail || "",
    createdAt: FieldValue.serverTimestamp(),
  });
  await getMessaging().send({
    topic: ADMIN_TOPIC,
    notification: { title, body },
    data: { title, body, type: data.type || "info" },
    android: { priority: "high", notification: { sound: "default", channelId: "central_events" } },
  });
  logger.info("notificação da central enviada", { title });
}

// Usuário novo no Firestore (users/{uid} criado pelo app ao vincular a conta).
exports.onCentralUserEntered = onDocumentCreated({ ...FAST, document: "users/{uid}" }, async (event) => {
  const u = event.data.data();
  const name = u.displayName || u.username || "Usuário novo";
  const email = u.email || "";
  await notifyAdmin("Novo usuário entrou", name + (email ? " (" + email + ")" : ""), {
    type: "entered", uid: event.params.uid, userName: name, userEmail: email,
  });
});

// Usuário saiu / conta apagada.
exports.onCentralUserLeft = onDocumentDeleted({ ...FAST, document: "users/{uid}" }, async (event) => {
  const u = event.data.data() || {};
  const name = u.displayName || u.username || "Usuário";
  const email = u.email || "";
  await notifyAdmin("Usuário saiu", name + (email ? " (" + email + ")" : ""), {
    type: "left", uid: event.params.uid, userName: name, userEmail: email,
  });
});

// Vídeo postado por um usuário: o Marco recebe na hora, em tempo real,
// todas as informações na central (notificação imediata). O vídeo em si
// NÃO vai para a central — só título, quem postou, categoria e hora.
exports.onCentralVideoPosted = onDocumentCreated({ ...FAST, document: "videos/{videoId}" }, async (event) => {
  const v = event.data.data();
  const title = v.title || "Vídeo novo";
  const owner = v.ownerName || v.ownerUsername || "Usuário";
  await notifyAdmin("Vídeo novo postado", owner + ": " + title + (v.category ? " (" + v.category + ")" : ""), {
    type: "video_posted", uid: v.ownerUid || "", userName: owner, userEmail: "",
  });
});

// Mensagem nova no suporte (do usuário): avisa o Marco na central.
exports.onCentralSupportMessage = onDocumentCreated(
  { ...FAST, document: "support_chats/{chatId}/messages/{msgId}" },
  async (event) => {
    const m = event.data.data();
    if (m.from === "admin") return; // resposta do Marco não gera notificação para ele
    const chat = await db.doc(`support_chats/${event.params.chatId}`).get();
    const c = chat.exists ? chat.data() : {};
    await notifyAdmin("Suporte: mensagem nova", (c.userName || "Usuário") + ": " + (m.text || ""), {
      type: "support", uid: c.uid || "", userName: c.userName || "", userEmail: c.userEmail || "",
    });
  }
);
