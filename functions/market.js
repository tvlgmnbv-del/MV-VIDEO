// Via Láxia 0.47.77 — Mercado, mochila e saque de diamantes.
// Tudo por transação no servidor, reaproveitando a carteira única
// diamondWallets/{uid} (balance/received). Coleções novas e aditivas:
// backpackItems e withdrawRequests. Saque nunca paga sozinho: o pedido
// reserva os diamantes recebidos e avisa o apoio (admin_messages) para
// o Marco validar antes de pagar. Se ele recusar, devolve o valor ao
// campo received da carteira pelo Apoio/console.
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const logger = require("firebase-functions/logger");

const db = getFirestore();
const FAST = { region: "southamerica-east1", memory: "1GiB", cpu: 2, concurrency: 80, maxInstances: 20, timeoutSeconds: 60 };
// Catálogo espelhado de GiftShop.java (nome -> emoji/preço em diamantes).
const GIFT_CATALOG = {
  "Rosa": {
    "emoji": "🌹",
    "price": 10
  },
  "Avião de Papel": {
    "emoji": "✈️",
    "price": 1
  },
  "Nota Musical": {
    "emoji": "🎵",
    "price": 1
  },
  "Panda": {
    "emoji": "🐼",
    "price": 1
  },
  "Mãozinhas": {
    "emoji": "👐",
    "price": 1
  },
  "Sorvete": {
    "emoji": "🍦",
    "price": 5
  },
  "Chinelos": {
    "emoji": "🩴",
    "price": 10
  },
  "Estrela": {
    "emoji": "⭐",
    "price": 10
  },
  "Trevo": {
    "emoji": "🍀",
    "price": 15
  },
  "Te Amo": {
    "emoji": "💖",
    "price": 20
  },
  "Pão de queijo": {
    "emoji": "🧀",
    "price": 49
  },
  "Viagem mundial": {
    "emoji": "🌍",
    "price": 50
  },
  "Saco de Ouro": {
    "emoji": "💰",
    "price": 50
  },
  "Coxinha": {
    "emoji": "🍗",
    "price": 69
  },
  "Feijoada": {
    "emoji": "🍲",
    "price": 79
  },
  "Açaí": {
    "emoji": "🫐",
    "price": 99
  },
  "Café": {
    "emoji": "☕",
    "price": 99
  },
  "Troféu": {
    "emoji": "🏆",
    "price": 99
  },
  "Gelado": {
    "emoji": "🍧",
    "price": 99
  },
  "Coroa": {
    "emoji": "👑",
    "price": 199
  },
  "Colar": {
    "emoji": "📿",
    "price": 399
  },
  "Bongô": {
    "emoji": "🪘",
    "price": 399
  },
  "Djembê": {
    "emoji": "🥁",
    "price": 399
  },
  "Coral": {
    "emoji": "🪸",
    "price": 399
  },
  "Pandas": {
    "emoji": "🐼",
    "price": 499
  },
  "Arara": {
    "emoji": "🦜",
    "price": 699
  },
  "Unicórnio": {
    "emoji": "🦄",
    "price": 2599
  },
  "Roda-gigante": {
    "emoji": "🎡",
    "price": 1999
  },
  "Case Comigo": {
    "emoji": "💍",
    "price": 1999
  },
  "Cupido": {
    "emoji": "💘",
    "price": 1999
  },
  "Leopardo": {
    "emoji": "🐆",
    "price": 1999
  },
  "Pérola": {
    "emoji": "🦪",
    "price": 1299
  },
  "Pistola de Diamantes Via Láxia": {
    "emoji": "🔫",
    "price": 999
  },
  "Baleia": {
    "emoji": "🐳",
    "price": 3999
  },
  "Baleia Azul": {
    "emoji": "🐋",
    "price": 7999
  },
  "Fênix": {
    "emoji": "🔥",
    "price": 2999
  },
  "Dragão": {
    "emoji": "🐉",
    "price": 2999
  },
  "Dragão Dourado": {
    "emoji": "🐲",
    "price": 11999
  },
  "Cruzeiro": {
    "emoji": "🚢",
    "price": 5999
  },
  "Castelo": {
    "emoji": "🏰",
    "price": 5999
  },
  "Leão": {
    "emoji": "🦁",
    "price": 5999
  },
  "Alce": {
    "emoji": "🫎",
    "price": 4999
  },
  "Ilha do Amor": {
    "emoji": "🏝️",
    "price": 9999
  },
  "Arara Vermelha": {
    "emoji": "🦜",
    "price": 999
  },
  "Buquê": {
    "emoji": "💐",
    "price": 10
  },
  "Chimarrão": {
    "emoji": "🧉",
    "price": 20
  },
  "Brinco": {
    "emoji": "✨",
    "price": 50
  },
  "Aliança": {
    "emoji": "💍",
    "price": 200
  },
  "Chocolate": {
    "emoji": "🍫",
    "price": 259
  },
  "Ferrari": {
    "emoji": "🏎️",
    "price": 1000
  },
  "Águia": {
    "emoji": "🦅",
    "price": 999
  },
  "Flecha do Cupido": {
    "emoji": "🏹",
    "price": 159
  },
  "Tigre Branco": {
    "emoji": "🐯",
    "price": 25999
  },
  "Concha": {
    "emoji": "🐚",
    "price": 1
  },
  "Dançarina": {
    "emoji": "💃",
    "price": 599
  },
  "Dançarino": {
    "emoji": "🕺",
    "price": 599
  },
  "Beijo": {
    "emoji": "💋",
    "price": 299
  },
  "Coquetel": {
    "emoji": "🍸",
    "price": 1
  },
  "Saúde": {
    "emoji": "🥂",
    "price": 1
  },
  "Unicórnio Rosa": {
    "emoji": "🦄",
    "price": 999
  },
  "Tchau-Tchau": {
    "emoji": "👋",
    "price": 499
  },
  "Xavecão": {
    "emoji": "😘",
    "price": 259
  },
  "Beba champanhe": {
    "emoji": "🍾",
    "price": 159
  },
  "Universo": {
    "emoji": "🌌",
    "price": 45999
  },
  "Vamos dançar": {
    "emoji": "💃",
    "price": 1999
  },
  "Concha Rosa": {
    "emoji": "🐚",
    "price": 5
  },
  "Pérola do Mar": {
    "emoji": "🦪",
    "price": 10
  },
  "Concha Estelar": {
    "emoji": "✨",
    "price": 50
  },
  "Palácio": {
    "emoji": "🏛️",
    "price": 200
  },
  "Limousine": {
    "emoji": "🚘",
    "price": 19999
  },
  "Óculos Estrela": {
    "emoji": "🕶️",
    "price": 99
  },
  "Passe o microfone": {
    "emoji": "🎤",
    "price": 359
  },
  "Chuva de Meteoros": {
    "emoji": "☄️",
    "price": 99
  },
  "Fonte dos Desejos": {
    "emoji": "⛲",
    "price": 200
  },
  "Chimarrão da Live": {
    "emoji": "🧉",
    "price": 1
  },
  "Rosa Vermelha": {
    "emoji": "🌹",
    "price": 70
  },
  "Flor": {
    "emoji": "🌸",
    "price": 1
  },
  "Coco": {
    "emoji": "🥥",
    "price": 29
  },
  "Beijinho": {
    "emoji": "💋",
    "price": 1
  },
  "Coração": {
    "emoji": "❤️",
    "price": 1
  },
  "Sino": {
    "emoji": "🔔",
    "price": 5
  },
  "Bandeira Nacional": {
    "emoji": "🇧🇷",
    "price": 20
  },
  "A Bíblia": {
    "emoji": "📖",
    "price": 1
  },
  "Bolo": {
    "emoji": "🎂",
    "price": 50
  },
  "Chuva de Diamantes": {
    "emoji": "💎",
    "price": 600
  },
  "Fogueira": {
    "emoji": "🔥",
    "price": 10
  },
  "Festival": {
    "emoji": "🎉",
    "price": 999
  },
  "Tucano": {
    "emoji": "🦜",
    "price": 199
  },
  "Carro Alegórico": {
    "emoji": "🎭",
    "price": 999
  },
  "Baú": {
    "emoji": "🧰",
    "price": 199
  },
  "Pote de Doces": {
    "emoji": "🍬",
    "price": 89
  },
  "Super Fã": {
    "emoji": "⭐",
    "price": 1
  },
  "Anime-Se": {
    "emoji": "🎈",
    "price": 9
  },
  "Fita": {
    "emoji": "🎀",
    "price": 99
  },
  "Carta de Amor": {
    "emoji": "💌",
    "price": 1999
  },
  "Aeronave": {
    "emoji": "✈️",
    "price": 5999
  },
  "Confissão": {
    "emoji": "🤫",
    "price": 199
  },
  "Cabina": {
    "emoji": "📸",
    "price": 199
  },
  "Jantar à Luz": {
    "emoji": "🕯️",
    "price": 699
  },
  // Presentes valiosos do Marco (10 diamantes = R$ 5,00).
  "Pepita de Ouro": { "emoji": "🪙", "price": 100 },
  "20 Prata": { "emoji": "🥈", "price": 20 },
  "35 Cobre": { "emoji": "🟠", "price": 34 },
  "1 kg de Chumbo": { "emoji": "⚫", "price": 60 },
  "2 Aço": { "emoji": "⚙️", "price": 1 },
  "Platina": { "emoji": "⚪", "price": 36 },
  "Níquel": { "emoji": "🪙", "price": 220 },
  "Água-marinha": { "emoji": "💠", "price": 30 },
  "Turmalina": { "emoji": "💗", "price": 100 },
  "Alexandrita": { "emoji": "💜", "price": 560 },
  "Diamante": { "emoji": "💎", "price": 700 }
};
const NICKEL_PRICE = 220; // níquel = R$ 110,00; compra tudo
const VIP_GIFTS = {
  "Alexandrita": { tier: "vip", boost: 0 },
  "Diamante": { tier: "vip_pro", boost: 2 },
};
const WITHDRAW_CENTS_PER_DIAMOND = 20; // Negociante: 10 diamantes = R$ 2,00 (R$ 0,20/diamante; 500 = R$ 100,00)

function cleanId(value) {
  return String(value || "").replace(/[^A-Za-z0-9_-]/g, "").slice(0, 120);
}
function requireAuth(request) {
  if (!request.auth) throw new HttpsError("unauthenticated", "Entre na sua conta.");
  return request.auth.uid;
}

// Proteção de menores (linha do Date): presente também é
// contato e não cruza a linha. Menor conhecido só troca
// presente com outro menor conhecido (ageProtection,
// mantido por functions/childSafety.js a partir da data de
// nascimento registrada): maior ou idade não confirmada do
// outro lado, recusa sem debitar. Quem foi marcado suspeito
// (childSafetyBlocked) só presenteia adulto confirmado.
async function assertGiftContactAllowed(fromUid, toUid) {
  const [fromAge, toAge, fromModeration] = await Promise.all([
    db.doc(`ageProtection/${fromUid}`).get().catch(() => null),
    db.doc(`ageProtection/${toUid}`).get().catch(() => null),
    db.doc(`moderation/${fromUid}`).get().catch(() => null),
  ]);
  const fromStatus = fromAge && fromAge.exists
    ? String(fromAge.data().status || "") : "";
  const toStatus = toAge && toAge.exists
    ? String(toAge.data().status || "") : "";
  const suspect = Boolean(fromModeration && fromModeration.exists
    && fromModeration.data().childSafetyBlocked === true);
  if ((fromStatus === "minor" && toStatus !== "minor")
      || (toStatus === "minor" && fromStatus !== "minor")
      || (suspect && toStatus !== "adult")) {
    throw new HttpsError("permission-denied",
      "Presente recusado pela proteção de menores. "
      + "Nada foi debitado nem enviado.");
  }
}

// Comprar presente no mercado: debita balance e guarda na mochila.
// requestId do aparelho torna a compra idempotente (toque duplo/timeout
// não cobra duas vezes).
exports.buyBackpackGift = onCall(FAST, async (request) => {
  const uid = requireAuth(request);
  const giftName = String(request.data?.giftName || "");
  const gift = GIFT_CATALOG[giftName];
  if (!gift) throw new HttpsError("invalid-argument", "Presente inválido.");
  const quantity = Math.max(1, Math.min(99, Number(request.data?.quantity || 1) | 0));
  const requestId = cleanId(request.data?.requestId) || String(Date.now());
  const paymentItemId = cleanId(request.data?.paymentItemId);
  const cost = gift.price * quantity;
  const itemRef = db.doc(`backpackItems/${uid}_${requestId}`);
  const walletRef = db.doc(`diamondWallets/${uid}`);
  const userRef = db.doc(`users/${uid}`);
  const paymentRef = paymentItemId ? db.doc(`backpackItems/${paymentItemId}`) : null;
  const result = await db.runTransaction(async (tx) => {
    const reads = [tx.get(itemRef), tx.get(walletRef), tx.get(userRef)];
    if (paymentRef) reads.push(tx.get(paymentRef));
    const [existing, walletSnap, userSnap, paymentSnap] = await Promise.all(reads);
    const balance = walletSnap.exists ? (walletSnap.data().balance || 0) : 0;
    const currentTier = userSnap.exists ? String(userSnap.data().vipTier || "") : "";
    if (existing.exists) {
      return { alreadyBought: true, balance, itemId: itemRef.id, vipTier: currentTier };
    }
    const now = FieldValue.serverTimestamp();
    let paidWithNickel = false;
    if (paymentRef) {
      // Níquel compra tudo: consome o item já pago na mesma
      // transação, sem debitar diamantes de novo. O item
      // comprado guarda preço de referência do níquel para
      // não criar diamante sacável acima do que foi pago.
      if (giftName === "Níquel" || !paymentSnap.exists
          || paymentSnap.data().ownerUid !== uid
          || paymentSnap.data().giftName !== "Níquel"
          || Number(paymentSnap.data().quantity || 0) < quantity) {
        throw new HttpsError("failed-precondition", "Níquel não encontrado na sua mochila.");
      }
      const remainingNickel = Number(paymentSnap.data().quantity || 0) - quantity;
      tx.set(paymentRef, {
        quantity: remainingNickel,
        status: remainingNickel > 0 ? "available" : "used",
        lastUsedAt: now, updatedAt: now,
      }, { merge: true });
      paidWithNickel = true;
    } else {
      if (balance < cost) throw new HttpsError("failed-precondition", "Diamantes insuficientes: compre mais pelo Pix (10 diamantes = R$ 5,00).");
      tx.set(walletRef, { uid, balance: balance - cost, updatedAt: now }, { merge: true });
    }
    tx.set(itemRef, {
      ownerUid: uid, giftName, giftEmoji: gift.emoji,
      price: paidWithNickel ? NICKEL_PRICE : gift.price,
      catalogPrice: gift.price, paidWithNickel,
      quantity, status: "available", source: "mercado",
      createdAt: now, updatedAt: now,
    });
    // Alexandrita = VIP; Diamante = VIP Pro com entrega maior.
    // Só o servidor grava; nunca rebaixa quem já é VIP Pro.
    let vipTier = currentTier;
    const vip = VIP_GIFTS[giftName];
    if (vip && currentTier !== "vip_pro") {
      vipTier = vip.tier;
      tx.set(userRef, {
        vipTier, vipSince: now, distributionBoost: vip.boost,
        updatedAt: now,
      }, { merge: true });
    }
    tx.set(db.collection(`diamondTransactions/${uid}/items`).doc(),
      { type: "backpack_purchase", giftName, quantity,
        amount: paidWithNickel ? 0 : cost, paidWithNickel,
        balanceAfter: paidWithNickel ? balance : balance - cost,
        createdAt: now });
    return {
      alreadyBought: false,
      balance: paidWithNickel ? balance : balance - cost,
      itemId: itemRef.id, vipTier, paidWithNickel,
    };
  });
  return { ok: true, ...result, cost: result.paidWithNickel ? 0 : cost };
});

// Enviar presente da mochila (amigo/colega ou dono da live): consome 1
// unidade já paga (sem cobrar de novo) e credita received de quem recebe.
// 0.47.79 (Marco): quem recebe pode vir pelo NÚMERO do usuário
// (toMemberNumber) — o servidor resolve para um usuário único e
// recusa sem enviar se o número não existir ou estiver repetido em
// mais de uma conta. O caminho antigo por toUid (dono da live)
// continua valendo.
exports.sendBackpackGift = onCall(FAST, async (request) => {
  const uid = requireAuth(request);
  const itemId = cleanId(request.data?.itemId);
  let toUid = String(request.data?.toUid || "");
  let toUsername = String(request.data?.toUsername || "").replace(/^@/, "").slice(0, 30);
  let toName = "";
  const toMemberNumber = Number(request.data?.toMemberNumber || 0) | 0;
  // Presente da mochila DENTRO da live: o aviso (balão) nasce no
  // servidor, na mesma transação que consome o item e credita o
  // dono — o celular não publica evento de presente por conta.
  const liveHostUid = String(request.data?.liveHostUid || "");
  const liveId = cleanId(request.data?.liveId);
  const requestId = cleanId(request.data?.requestId) || String(Date.now());
  if (!itemId) throw new HttpsError("invalid-argument", "Falta o presente ou quem recebe.");
  if (toMemberNumber > 0) {
    const found = await db.collection("users")
      .where("memberNumber", "==", toMemberNumber).limit(2).get();
    if (found.empty) {
      throw new HttpsError("failed-precondition",
        `Não achei usuário com o nº ${toMemberNumber}. Confira o número — nada foi enviado.`);
    }
    if (found.size > 1) {
      throw new HttpsError("failed-precondition",
        `Atenção: mais de uma conta com o nº ${toMemberNumber}. Nada foi enviado; confira no apoio.`);
    }
    const receiver = found.docs[0];
    toUid = receiver.id;
    const receiverData = receiver.data() || {};
    toUsername = String(receiverData.username || "").replace(/^@/, "").slice(0, 30);
    toName = String(receiverData.displayName || receiverData.name || "").slice(0, 80);
  }
  if (!toUid) throw new HttpsError("invalid-argument", "Falta o presente ou quem recebe.");
  if (toUid === uid) throw new HttpsError("invalid-argument", "Você não pode presentear a si mesmo.");
  if (liveHostUid && liveHostUid !== toUid) {
    throw new HttpsError("invalid-argument", "Presente da live só vai para o dono da live.");
  }
  await assertGiftContactAllowed(uid, toUid);
  const itemRef = db.doc(`backpackItems/${itemId}`);
  const eventRef = db.doc(`giftEvents/${itemId}_${requestId}`);
  const receiverRef = db.doc(`diamondWallets/${toUid}`);
  const senderRef = db.doc(`diamondWallets/${uid}`);
  const userRef = db.doc(`users/${uid}`);
  const liveRef = liveHostUid ? db.doc(`liveSessions/${liveHostUid}`) : null;
  const liveEventRef = liveHostUid
    ? db.doc(`liveSessions/${liveHostUid}/events/gift_bp_${itemId}_${requestId}`) : null;
  const result = await db.runTransaction(async (tx) => {
    const reads = [tx.get(itemRef), tx.get(eventRef), tx.get(receiverRef), tx.get(senderRef), tx.get(userRef)];
    if (liveRef) reads.push(tx.get(liveRef));
    const [itemSnap, eventSnap, receiverSnap, senderSnap, userSnap, liveSnap] =
      await Promise.all(reads);
    if (liveRef) checkLiveOpen(liveSnap, liveId);
    if (eventSnap.exists) return { alreadySent: true };
    if (!itemSnap.exists || itemSnap.data().ownerUid !== uid) {
      throw new HttpsError("not-found", "Presente não encontrado na sua mochila.");
    }
    const item = itemSnap.data();
    const quantity = Number(item.quantity || 0);
    if (quantity < 1 || item.status === "sent") {
      throw new HttpsError("failed-precondition", "Esse presente já foi enviado.");
    }
    const price = Number(item.price || 0);
    const now = FieldValue.serverTimestamp();
    const remaining = quantity - 1;
    tx.set(itemRef, {
      quantity: remaining, status: remaining > 0 ? "available" : "sent",
      lastSentToUid: toUid, lastSentAt: now, updatedAt: now,
    }, { merge: true });
    tx.set(receiverRef, {
      uid: toUid,
      balance: receiverSnap.exists ? (receiverSnap.data().balance || 0) : 0,
      received: (receiverSnap.exists ? (receiverSnap.data().received || 0) : 0) + price,
      updatedAt: now,
    }, { merge: true });
    const user = userSnap.exists ? userSnap.data() : {};
    tx.set(eventRef, {
      fromUid: uid, fromName: user.displayName || user.name || "",
      fromNumber: Number(user.memberNumber || 0), toUid, toUsername,
      toName, toMemberNumber: toMemberNumber > 0 ? toMemberNumber : 0,
      giftName: item.giftName || "", giftEmoji: item.giftEmoji || "",
      quantity: 1, cost: price, source: "mochila", createdAt: Date.now(),
    });
    tx.set(db.collection(`diamondTransactions/${uid}/items`).doc(),
      { type: "backpack_gift_sent", giftName: item.giftName || "", targetUid: toUid, amount: price, createdAt: now });
    tx.set(db.collection(`diamondTransactions/${toUid}/items`).doc(),
      { type: "gift_received", giftName: item.giftName || "", fromUid: uid, amount: price, createdAt: now });
    if (liveEventRef) {
      // Firebase grita para todo mundo na live: balão + animação.
      tx.set(liveEventRef, liveGiftEvent({
        uid, user, giftName: item.giftName || "",
        giftEmoji: item.giftEmoji || "", cost: price,
        quantity: 1, liveId, source: "mochila",
      }));
    }
    return { alreadySent: false, remaining, balance: senderSnap.exists ? (senderSnap.data().balance || 0) : 0 };
  });
  return { ok: true, ...result, toUid, toUsername, toName,
    toMemberNumber: toMemberNumber > 0 ? toMemberNumber : 0 };
});

// Live com duas estradas (Marco): o vídeo vai pelo motor
// (WebRTC); contador, chat e presente vão pelo Firebase. O
// presente é conferido AQUI no servidor: preço do catálogo,
// saldo de quem manda, débito, crédito do dono da live e o
// aviso para todos (events) na MESMA transação. O celular não
// inventa preço, não credita ninguém e não publica o balão.
function checkLiveOpen(liveSnap, liveId) {
  if (!liveSnap || !liveSnap.exists) {
    throw new HttpsError("failed-precondition", "Essa live não está no ar.");
  }
  const live = liveSnap.data() || {};
  if (live.active !== true
      || (live.status && live.status !== "ao_vivo"
          && live.status !== "pausada")) {
    throw new HttpsError("failed-precondition", "Essa live já encerrou.");
  }
  if (liveId && live.liveId && live.liveId !== liveId) {
    throw new HttpsError("failed-precondition", "Essa live já encerrou.");
  }
  return live;
}
function liveGiftEvent({ uid, user, giftName, giftEmoji, cost, quantity, liveId, source }) {
  return {
    uid,
    name: String(user.displayName || user.name || "Alguém").slice(0, 80),
    username: String(user.username || "").replace(/^@/, "").slice(0, 30),
    memberNumber: Number(user.memberNumber || 0),
    type: "gift", text: "", giftEmoji, giftName, cost, quantity,
    liveId: liveId || "", source, createdAt: Date.now(),
  };
}

// Mandar presente na live pagando com diamantes (ex.: Rosa).
// Idempotente por requestId: toque duplo/timeout não debita
// duas vezes nem repete o balão.
exports.sendLiveGift = onCall(FAST, async (request) => {
  const uid = requireAuth(request);
  const giftName = String(request.data?.giftName || "");
  const gift = GIFT_CATALOG[giftName];
  if (!gift) throw new HttpsError("invalid-argument", "Presente inválido.");
  const hostUid = String(request.data?.hostUid || "");
  const liveId = cleanId(request.data?.liveId);
  const quantity = Math.max(1, Math.min(99, Number(request.data?.quantity || 1) | 0));
  const requestId = cleanId(request.data?.requestId) || String(Date.now());
  if (!hostUid) throw new HttpsError("invalid-argument", "Falta o dono da live.");
  if (hostUid === uid) throw new HttpsError("invalid-argument", "Você não pode presentear a si mesmo.");
  await assertGiftContactAllowed(uid, hostUid);
  const cost = gift.price * quantity; // preço do servidor, nunca do celular
  const senderRef = db.doc(`diamondWallets/${uid}`);
  const hostWalletRef = db.doc(`diamondWallets/${hostUid}`);
  const liveRef = db.doc(`liveSessions/${hostUid}`);
  const userRef = db.doc(`users/${uid}`);
  const hostUserRef = db.doc(`users/${hostUid}`);
  const giftEventRef = db.doc(`giftEvents/live_${uid}_${requestId}`);
  const liveEventRef = db.doc(`liveSessions/${hostUid}/events/gift_${uid}_${requestId}`);
  const result = await db.runTransaction(async (tx) => {
    const [giftSnap, senderSnap, hostWalletSnap, liveSnap, userSnap, hostUserSnap] =
      await Promise.all([
        tx.get(giftEventRef), tx.get(senderRef), tx.get(hostWalletRef),
        tx.get(liveRef), tx.get(userRef), tx.get(hostUserRef),
      ]);
    const balance = senderSnap.exists ? (senderSnap.data().balance || 0) : 0;
    if (giftSnap.exists) return { alreadySent: true, balance };
    checkLiveOpen(liveSnap, liveId);
    if (balance < cost) {
      throw new HttpsError("failed-precondition",
        `Diamantes insuficientes: ${giftName} custa 💎 ${cost} e você tem 💎 ${balance}. Compre diamantes pelo Pix para presentear.`);
    }
    const user = userSnap.exists ? userSnap.data() : {};
    const hostUser = hostUserSnap.exists ? hostUserSnap.data() : {};
    const now = FieldValue.serverTimestamp();
    tx.set(senderRef, { uid, balance: balance - cost, updatedAt: now }, { merge: true });
    tx.set(hostWalletRef, {
      uid: hostUid,
      balance: hostWalletSnap.exists ? (hostWalletSnap.data().balance || 0) : 0,
      received: (hostWalletSnap.exists ? (hostWalletSnap.data().received || 0) : 0) + cost,
      updatedAt: now,
    }, { merge: true });
    tx.set(giftEventRef, {
      fromUid: uid, fromName: user.displayName || user.name || "",
      fromNumber: Number(user.memberNumber || 0), toUid: hostUid,
      toUsername: String(hostUser.username || "").replace(/^@/, "").slice(0, 30),
      giftName, giftEmoji: gift.emoji, quantity, cost,
      source: "live", liveId, createdAt: Date.now(),
    });
    tx.set(liveEventRef, liveGiftEvent({
      uid, user, giftName, giftEmoji: gift.emoji, cost, quantity,
      liveId, source: "live",
    }));
    tx.set(db.collection(`diamondTransactions/${uid}/items`).doc(),
      { type: "live_gift_sent", giftName, targetUid: hostUid, amount: cost, balanceAfter: balance - cost, createdAt: now });
    tx.set(db.collection(`diamondTransactions/${hostUid}/items`).doc(),
      { type: "gift_received", giftName, fromUid: uid, amount: cost, createdAt: now });
    return { alreadySent: false, balance: balance - cost };
  });
  logger.info("presente na live", { uid, hostUid, giftName, cost });
  return { ok: true, ...result, cost, giftName, giftEmoji: gift.emoji,
    eventId: liveEventRef.id };
});

// Pedir saque: reserva diamantes recebidos, cria withdrawRequests e
// notifica o apoio em admin_messages. Pagamento só depois da validação
// manual do Marco — esta função nunca paga.
exports.requestDiamondWithdraw = onCall(FAST, async (request) => {
  const uid = requireAuth(request);
  const diamonds = Number(request.data?.diamonds || 0) | 0;
  const pixKey = String(request.data?.pixKey || "").trim().slice(0, 140);
  const requestId = cleanId(request.data?.requestId) || String(Date.now());
  if (diamonds < 10) throw new HttpsError("invalid-argument", "Saque mínimo de 10 diamantes.");
  if (!pixKey) throw new HttpsError("invalid-argument", "Informe sua chave Pix para o saque.");
  const amountCents = diamonds * WITHDRAW_CENTS_PER_DIAMOND;
  const withdrawRef = db.doc(`withdrawRequests/${uid}_${requestId}`);
  const walletRef = db.doc(`diamondWallets/${uid}`);
  const userRef = db.doc(`users/${uid}`);
  const result = await db.runTransaction(async (tx) => {
    const [existing, walletSnap, userSnap] = await Promise.all([
      tx.get(withdrawRef), tx.get(walletRef), tx.get(userRef),
    ]);
    const received = walletSnap.exists ? (walletSnap.data().received || 0) : 0;
    if (existing.exists) return { alreadyRequested: true, received };
    if (received < diamonds) {
      throw new HttpsError("failed-precondition", "Diamantes recebidos insuficientes para esse saque.");
    }
    const user = userSnap.exists ? userSnap.data() : {};
    const now = FieldValue.serverTimestamp();
    tx.set(walletRef, { uid, received: received - diamonds, updatedAt: now }, { merge: true });
    tx.set(withdrawRef, {
      uid, username: user.username || "", userName: user.displayName || user.name || "",
      memberNumber: Number(user.memberNumber || 0), diamonds,
      amountCents, amountReais: amountCents / 100, pixKey,
      status: "aguardando_validacao", createdAt: now, updatedAt: now,
    });
    tx.set(db.doc(`admin_messages/withdraw_${uid}_${requestId}`), {
      text: `Pedido de saque do usuário nº ${Number(user.memberNumber || 0)} (${user.displayName || user.name || ""} @${user.username || ""}): ${diamonds} diamantes = R$ ${(amountCents / 100).toFixed(2).replace(".", ",")}. Chave Pix: ${pixKey}. Aguardando verificação do Marco para pagar em até um dia útil.`,
      from: "usuario", source: "saque-diamantes", status: "aguardando_validacao",
      senderUid: uid, senderName: user.displayName || user.name || "",
      userNumber: Number(user.memberNumber || 0),
      memberNumber: Number(user.memberNumber || 0),
      identification: user.identification || "", pixKey,
      withdrawRequestId: withdrawRef.id, diamonds, amountCents, createdAt: Date.now(),
    });
    tx.set(db.collection(`diamondTransactions/${uid}/items`).doc(),
      { type: "withdraw_requested", amount: diamonds, amountCents, createdAt: now });
    return { alreadyRequested: false, received: received - diamonds };
  });
  logger.info("pedido de saque registrado", { uid, diamonds, amountCents });
  return { ok: true, withdrawRequestId: withdrawRef.id, diamonds, amountCents, ...result };
});
