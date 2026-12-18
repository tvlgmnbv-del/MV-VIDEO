// Proteção de menores (0.47.80): o servidor compara a
// maioridade/data de nascimento REGISTRADA dos dois lados e
// corta contato privado adulto↔menor. Nenhuma conversa
// privada é lida aqui: só metadados de idade, existência de
// conversa (participantes) e denúncia. A trava principal é
// a regra do Firestore (conversa/mensagem nem é criada); esta
// função mantém ageProtection/{uid}, bloqueia o par na hora
// quando o risco aparece depois e avisa o Marco no apoio
// (admin_messages) sem conteúdo de mensagem. A Chairon
// preserva automaticamente só metadados/denúncia quando há
// risco ofensivo envolvendo menor, para autoridade; nunca
// filma tela, copia conversa/mídia nem guarda CPF/senha.
const { onDocumentCreated, onDocumentWritten } =
  require("firebase-functions/v2/firestore");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { getFirestore, FieldValue } =
  require("firebase-admin/firestore");
const logger = require("firebase-functions/logger");

const db = getFirestore();
const FAST = {
  region: "southamerica-east1", memory: "1GiB", cpu: 2,
  concurrency: 80, maxInstances: 20, timeoutSeconds: 120,
};

// Idade pela data de nascimento registrada (DD/MM/AAAA ou
// DDMMAAAA), no fuso de São Paulo (UTC-3 fixo, sem horário
// de verão desde 2019). Data inválida/futura = sem sinal.
function ageFromBirthDate(value) {
  const raw = String(value || "").trim();
  let day = 0, month = 0, year = 0;
  const slash = raw.match(/^(\d{1,2})\/(\d{1,2})\/(\d{4})$/);
  const joined = raw.match(/^(\d{2})(\d{2})(\d{4})$/);
  if (slash) {
    day = Number(slash[1]); month = Number(slash[2]);
    year = Number(slash[3]);
  } else if (joined) {
    day = Number(joined[1]); month = Number(joined[2]);
    year = Number(joined[3]);
  } else {
    return null;
  }
  const birth = new Date(Date.UTC(year, month - 1, day));
  if (birth.getUTCFullYear() !== year
      || birth.getUTCMonth() !== month - 1
      || birth.getUTCDate() !== day) return null;
  const now = new Date(Date.now() - 3 * 60 * 60 * 1000);
  let age = now.getUTCFullYear() - year;
  if (now.getUTCMonth() < month - 1
      || (now.getUTCMonth() === month - 1
        && now.getUTCDate() < day)) age -= 1;
  return age >= 5 && age <= 120 ? age : null;
}

function validAge(value) {
  const age = Number(value);
  return Number.isInteger(age) && age >= 5 && age <= 120
    ? age : null;
}

// Sinal de menor SEMPRE vence sinal de maior: se uma fonte
// diz menor e outra diz adulto confirmado, vale menor
// (conflito registrado para revisão manual do Marco).
async function computeAgeStatus(uid) {
  const [account, accessPrivate, liveBlock] = await Promise.all([
    db.doc(`users/${uid}/private/account`).get().catch(() => null),
    db.doc(`access_board_private/${uid}`).get().catch(() => null),
    db.doc(`liveBlocks/${uid}`).get().catch(() => null),
  ]);
  const accountData = account && account.exists ? account.data() : {};
  const accessData = accessPrivate && accessPrivate.exists
    ? accessPrivate.data() : {};
  const birthAge = ageFromBirthDate(accountData.birthDate);
  const ages = [birthAge, validAge(accountData.age),
    validAge(accessData.age)].filter((a) => a !== null);
  const youngest = ages.length ? Math.min(...ages) : null;
  const adultSignal = accessData.adultConfirmed === true
    || ages.some((a) => a >= 18);
  const minorSignal = Boolean(liveBlock && liveBlock.exists)
    || ages.some((a) => a < 18);
  let status = "unknown";
  if (minorSignal) status = "minor";
  else if (adultSignal) status = "adult";
  return {
    status,
    ageYears: youngest,
    conflict: minorSignal && adultSignal,
    source: liveBlock && liveBlock.exists ? "live_block"
      : birthAge !== null ? "birth_date"
        : ages.length ? "registered_age"
          : accessData.adultConfirmed === true
            ? "adult_confirmed" : "none",
  };
}

async function isMarcoOrSupport(uid) {
  const [user, admin] = await Promise.all([
    db.doc(`users/${uid}`).get().catch(() => null),
    db.doc(`supportAdmins/${uid}`).get().catch(() => null),
  ]);
  const marco = Boolean(user && user.exists
    && Number(user.data().memberNumber || 0) === 1
    && String(user.data().identification || "") === "Marco01");
  return marco || Boolean(admin && admin.exists);
}

async function memberNumberOf(uid) {
  const snap = await db.doc(`users/${uid}`).get().catch(() => null);
  return snap && snap.exists
    ? Number(snap.data().memberNumber || 0) : 0;
}

// Bloqueia o par na hora: bloqueio dos dois lados (a regra
// blockedBetween passa a recusar mensagem/seguir), adulto
// marcado childSafetyBlocked (regra recusa contato privado
// dele com qualquer menor) e alerta ao Marco só com números
// e motivo — nunca conteúdo de conversa. Marco/apoio não
// recebem a marca na conta, mas o par também é cortado:
// contato com menor é pelo suporte, não por conversa privada.
async function blockAdultMinorPair(adultUid, minorUid, reason,
    banAdult) {
  if (!adultUid || !minorUid || adultUid === minorUid) return;
  const now = Date.now();
  const batch = db.batch();
  batch.set(db.doc(`users/${minorUid}/blocked/${adultUid}`), {
    ownerUid: minorUid, targetUid: adultUid,
    createdAt: FieldValue.serverTimestamp(),
    reason: "child_safety",
  }, { merge: true });
  batch.set(db.doc(`users/${adultUid}/blocked/${minorUid}`), {
    ownerUid: adultUid, targetUid: minorUid,
    createdAt: FieldValue.serverTimestamp(),
    reason: "child_safety",
  }, { merge: true });
  if (!(await isMarcoOrSupport(adultUid))) {
    const moderation = {
      childSafetyBlocked: true,
      childSafetyReason: reason,
      childSafetyAt: now,
      updatedAt: now,
    };
    if (banAdult) moderation.banned = true;
    batch.set(db.doc(`moderation/${adultUid}`), moderation,
      { merge: true });
  }
  batch.set(db.doc(`childSafetyAlerts/${adultUid}_${minorUid}`), {
    adultUid, minorUid, reason, status: "blocked",
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  }, { merge: true });
  await batch.commit();
  const [adultNumber, minorNumber] = await Promise.all([
    memberNumberOf(adultUid), memberNumberOf(minorUid),
  ]);
  await db.doc(
    `admin_messages/child_safety_${adultUid}_${minorUid}`).set({
    from: "sistema",
    source: "child-safety",
    status: "bloqueado",
    text: "🛡️ Proteção de menor: contato privado entre adulto "
      + `nº ${adultNumber || "?"} e menor nº `
      + `${minorNumber || "?"} foi bloqueado na hora `
      + `(${reason}). Mensagem do adulto não chega ao menor. `
      + "Nenhuma conversa foi lida; revise na área Sensível.",
    adultUid, minorUid,
    adultMemberNumber: adultNumber,
    minorMemberNumber: minorNumber,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  }, { merge: true }).catch((e) =>
    logger.warn("alerta child-safety falhou", e));
  logger.warn("par adulto-menor bloqueado",
    { adultUid, minorUid, reason, banAdult: Boolean(banAdult) });
}


function chaironSafeId(value) {
  return String(value || "").replace(/[^A-Za-z0-9_-]/g, "_")
    .slice(0, 180);
}

function chaironNormalize(value) {
  return String(value || "").normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "").toLowerCase();
}

// Classifica só o motivo/tipo da denúncia. O texto livre
// (details) não é copiado para a Chairon.
function chaironReasonCode(report) {
  const reason = chaironNormalize(report.reason);
  const targetType = String(report.targetType || "");
  if (/sexual|nudez|intim|seduz|alici|menor/.test(reason)) {
    return "sexual_minor_risk";
  }
  if (/assedio|ameaca|extor|ofens|xing|humilh/.test(reason)) {
    return "harassment_threat";
  }
  if (/improprio|inadequad/.test(reason)) {
    return "improper_content";
  }
  if (targetType === "message") return "message_report";
  return "";
}

async function chaironParty(uid, info) {
  return {
    uid: String(uid || ""),
    memberNumber: uid ? await memberNumberOf(uid) : 0,
    ageStatus: info ? info.status : "unknown",
    ageYears: info ? info.ageYears : null,
  };
}

// Chairon: preservação automática e trancada. Guarda só
// metadados mínimos e a referência da denúncia/conversa
// para a autoridade conferir a fonte no Firebase. Não lê
// nem copia texto, foto, vídeo, áudio ou tela; não guarda
// data de nascimento, CPF ou senha. Documento determinístico
// e create(): repetir o gatilho não duplica nem sobrescreve
// a preservação original.
async function preserveChairon(input) {
  const parties = [input.reporter, input.target,
    input.adult, input.minor].filter(Boolean);
  const memberNumbers = [...new Set(parties
    .map((party) => Number(party.memberNumber || 0))
    .filter((number) => number > 0))];
  const data = {
    source: "chairon",
    triggerType: input.triggerType,
    reasonCode: input.reasonCode || "",
    reportId: input.reportId || "",
    conversationId: input.conversationId || "",
    targetType: input.targetType || "",
    reporterUid: input.reporter ? input.reporter.uid : "",
    reporterMemberNumber: input.reporter
      ? input.reporter.memberNumber : 0,
    reporterAgeStatus: input.reporter
      ? input.reporter.ageStatus : "",
    reporterAgeYears: input.reporter
      ? input.reporter.ageYears : null,
    targetUid: input.target ? input.target.uid : "",
    targetMemberNumber: input.target
      ? input.target.memberNumber : 0,
    targetAgeStatus: input.target ? input.target.ageStatus : "",
    targetAgeYears: input.target ? input.target.ageYears : null,
    adultUid: input.adult ? input.adult.uid : "",
    adultMemberNumber: input.adult
      ? input.adult.memberNumber : 0,
    adultAgeStatus: input.adult ? input.adult.ageStatus : "",
    adultAgeYears: input.adult ? input.adult.ageYears : null,
    minorUid: input.minor ? input.minor.uid : "",
    minorMemberNumber: input.minor
      ? input.minor.memberNumber : 0,
    minorAgeStatus: input.minor ? input.minor.ageStatus : "",
    minorAgeYears: input.minor ? input.minor.ageYears : null,
    memberNumbers,
    status: "preserved_locked",
    legalHold: true,
    contentCopied: false,
    mediaCopied: false,
    screenRecording: false,
    createdAt: FieldValue.serverTimestamp(),
    preservedAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  };
  const id = chaironSafeId(input.id);
  if (!id) return;
  try {
    await db.doc(`chairon_preservations/${id}`).create(data);
    logger.warn("Chairon preservou metadados para autoridade",
      { id, triggerType: input.triggerType });
  } catch (error) {
    // Já preservado: mantém o registro original.
    if (!error || error.code !== 6) throw error;
  }
}

async function checkPair(firstUid, secondUid, reason, banAdult) {
  if (!firstUid || !secondUid || firstUid === secondUid) {
    return null;
  }
  const [first, second] = await Promise.all([
    computeAgeStatus(firstUid), computeAgeStatus(secondUid),
  ]);
  if (first.status === "adult" && second.status === "minor") {
    await blockAdultMinorPair(firstUid, secondUid, reason, banAdult);
    return { adultUid: firstUid, minorUid: secondUid,
      adultInfo: first, minorInfo: second };
  }
  if (first.status === "minor" && second.status === "adult") {
    await blockAdultMinorPair(secondUid, firstUid, reason, banAdult);
    return { adultUid: secondUid, minorUid: firstUid,
      adultInfo: second, minorInfo: first };
  }
  return null;
}

// Atualiza ageProtection/{uid} (só servidor escreve; Marco
// lê na área Sensível) e, se a idade ficou conhecida,
// confere as conversas existentes só pelos participantes:
// par adulto↔menor é cortado sem abrir mensagem nenhuma.
async function refreshAgeProtection(uid, scanConversations) {
  if (!uid) return;
  const info = await computeAgeStatus(uid);
  await db.doc(`ageProtection/${uid}`).set({
    uid,
    status: info.status,
    ageYears: info.ageYears,
    conflict: info.conflict,
    source: info.source,
    updatedAt: FieldValue.serverTimestamp(),
  }, { merge: true });
  if (!scanConversations || info.status === "unknown") return;
  const conversations = await db.collection("conversations")
    .where("participantUids", "array-contains", uid)
    .limit(100).get().catch(() => null);
  if (!conversations) return;
  for (const doc of conversations.docs) {
    const participants = doc.data().participantUids || [];
    const other = participants.find((p) => p && p !== uid);
    if (other) {
      await checkPair(uid, other,
        "idade_registrada_conversa_existente", false);
    }
  }
}

exports.onPrivateAccountAgeWritten = onDocumentWritten(
  { ...FAST, document: "users/{uid}/private/account" },
  (event) => refreshAgeProtection(event.params.uid, true));

exports.onAccessBoardPrivateAgeWritten = onDocumentWritten(
  { ...FAST, document: "access_board_private/{uid}" },
  (event) => refreshAgeProtection(event.params.uid, true));

exports.onLiveBlockAgeWritten = onDocumentWritten(
  { ...FAST, document: "liveBlocks/{uid}" },
  (event) => refreshAgeProtection(event.params.uid, true));

// Conversa nova adulto↔menor: a regra já recusa a criação;
// isto é a rede de segurança para idade que só apareceu
// depois ou regra ainda não publicada.
exports.onConversationChildSafety = onDocumentCreated(
  { ...FAST, document: "conversations/{conversationId}" },
  async (event) => {
    const participants = event.data.data().participantUids || [];
    if (participants.length === 2) {
      const pair = await checkPair(participants[0],
        participants[1], "conversa_adulto_menor", false);
      if (pair) {
        const [adult, minor] = await Promise.all([
          chaironParty(pair.adultUid, pair.adultInfo),
          chaironParty(pair.minorUid, pair.minorInfo),
        ]);
        await preserveChairon({
          id: `conversation_${event.params.conversationId}`,
          triggerType: "adult_minor_conversation",
          reasonCode: "adult_minor_contact",
          conversationId: event.params.conversationId,
          adult, minor,
        });
      }
    }
  });

// Denúncia envolvendo adulto e menor: bloqueia o par na
// hora; se o denunciado é o adulto e quem denunciou é o
// menor, a conta do adulto também é banida na hora para
// revisão manual (suspeito em contato com menor).
exports.onReportChildSafety = onDocumentCreated(
  { ...FAST, document: "reports/{reportId}" },
  async (event) => {
    const report = event.data.data();
    const reporterUid = String(report.reporterUid || "");
    const targetUid = String(report.targetOwnerUid || "");
    if (!reporterUid || !targetUid) return;
    const [reporter, target] = await Promise.all([
      computeAgeStatus(reporterUid), computeAgeStatus(targetUid),
    ]);
    // Chairon: denúncia ofensiva/sexual/assédio envolvendo
    // menor preserva metadados automaticamente, mesmo se a
    // outra idade ainda estiver desconhecida. Só referência
    // da denúncia e maioridade calculada; sem details/texto.
    const reasonCode = chaironReasonCode(report);
    if (reasonCode && (reporter.status === "minor"
        || target.status === "minor")) {
      const [reporterParty, targetParty] = await Promise.all([
        chaironParty(reporterUid, reporter),
        chaironParty(targetUid, target),
      ]);
      const adultParty = reporter.status === "adult"
        ? reporterParty : target.status === "adult"
          ? targetParty : null;
      const minorParty = reporter.status === "minor"
        ? reporterParty : targetParty;
      await preserveChairon({
        id: `report_${event.params.reportId}`,
        triggerType: "offensive_report_involving_minor",
        reasonCode,
        reportId: event.params.reportId,
        targetType: String(report.targetType || ""),
        reporter: reporterParty,
        target: targetParty,
        adult: adultParty,
        minor: minorParty,
      });
    }
    if (reporter.status === "minor" && target.status === "adult") {
      await blockAdultMinorPair(targetUid, reporterUid,
        "denuncia_de_menor_contra_adulto", true);
    } else if (reporter.status === "adult"
        && target.status === "minor") {
      await blockAdultMinorPair(reporterUid, targetUid,
        "denuncia_envolvendo_menor", false);
    }
  });

// Preenche ageProtection de quem já tinha idade registrada
// antes desta função existir (sem varrer conversa: a regra
// já barra mensagem nova e antiga pelo par).
exports.backfillAgeProtection = onSchedule(
  { ...FAST, schedule: "every 24 hours",
    timeZone: "America/Sao_Paulo" },
  async () => {
    const uids = new Set();
    const accounts = await db.collectionGroup("private")
      .limit(500).get().catch(() => null);
    if (accounts) {
      for (const doc of accounts.docs) {
        if (doc.id !== "account") continue;
        const uid = doc.ref.parent.parent
          ? doc.ref.parent.parent.id : "";
        if (uid) uids.add(uid);
      }
    }
    const accessPrivate = await db
      .collection("access_board_private").limit(500).get()
      .catch(() => null);
    if (accessPrivate) {
      for (const doc of accessPrivate.docs) uids.add(doc.id);
    }
    for (const uid of uids) {
      await refreshAgeProtection(uid, false);
    }
    logger.info("ageProtection atualizado", { total: uids.size });
  });
