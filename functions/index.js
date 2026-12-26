"use strict";

const { onSchedule } = require("firebase-functions/v2/scheduler");
const { onRequest } = require("firebase-functions/v2/https");
const admin = require("firebase-admin");
const {
  evaluateChatSchedule,
  canDeliverScheduledMessage,
  pruneExpiredPresenceDoc
} = require("./scheduleEvaluator");
const {
  normalizeEmailKey,
  computeGateStatus,
  applyFailureTransition
} = require("./loginRateLimiter");
const {
  isTrashDocExpired
} = require("./trashPurge");

admin.initializeApp();
const db = admin.firestore();

function formatTimeFromMillis(ms, timeZone) {
  try {
    return new Intl.DateTimeFormat("es-ES", {
      timeZone: timeZone || "America/Santo_Domingo",
      hour: "2-digit",
      minute: "2-digit"
    }).format(new Date(ms));
  } catch (_) {
    return "";
  }
}

async function deliverPendingScheduledMessages(familyId, familyName, evalRes, nowMillis) {
  const schedSnap = await db
    .collection("family_chats")
    .doc(familyId)
    .collection("scheduled_messages")
    .where("status", "==", "PENDIENTE")
    .get();

  if (schedSnap.empty) return 0;
  let deliveredCount = 0;

  for (const doc of schedSnap.docs) {
    const data = doc.data();
    if (!data || typeof data.scheduledAtMillis !== "number" || data.scheduledAtMillis > nowMillis) {
      continue;
    }

    const memberSnap = data.senderId
      ? await db.collection("families").doc(familyId).collection("members").doc(data.senderId).get()
      : null;
    const famSnap = await db.collection("families").doc(familyId).get();
    const famData = famSnap.exists ? famSnap.data() : {};
    const memberData = memberSnap && memberSnap.exists ? memberSnap.data() : {};
    const isSenderAdmin =
      (famData && (famData.createdBy === data.senderId || famData.ownerId === data.senderId)) ||
      (memberData && memberData.role === "admin" && !memberData.permissionsSuspended);

    if (!canDeliverScheduledMessage(evalRes, isSenderAdmin)) {
      if (!data.deferredByClosure) {
        await doc.ref.update({
          deferredByClosure: true,
          originalScheduledAtMillis: data.originalScheduledAtMillis || data.scheduledAtMillis
        });
      }
      continue;
    }

    const claimed = await db.runTransaction(async (tx) => {
      const fresh = await tx.get(doc.ref);
      const cur = fresh.data();
      if (!cur || cur.status !== "PENDIENTE") return false;
      tx.update(doc.ref, {
        status: "ENVIADO",
        executedAtMillis: nowMillis,
        executedDateTimeDisplay: new Date(nowMillis).toISOString()
      });
      return true;
    });

    if (!claimed) continue;

    const msgId = `sched_${doc.id}`;
    const preview = String(data.text || "").slice(0, 100);
    await db
      .collection("family_chats")
      .doc(familyId)
      .collection("messages")
      .doc(msgId)
      .set({
        messageId: msgId,
        familyId,
        senderId: data.senderId || "",
        senderName: data.senderName || "Administrador",
        senderRole: isSenderAdmin ? "admin" : "cuidador",
        type: "TEXT",
        text: data.text || "",
        createdAt: nowMillis,
        dateKey: evalRes.dateKey,
        deliveredTo: {},
        readBy: {},
        scheduledSourceId: doc.id
      });

    await db.collection("family_chats").doc(familyId).update({
      lastMessageText: preview,
      lastMessageAt: nowMillis,
      lastMessageSenderName: data.senderName || "Administrador",
      updatedAt: nowMillis
    });
    deliveredCount += 1;
  }

  return deliveredCount;
}

async function dispatchTransitionNotifications(familyId, familyName, isOpen, eventKey, nowMillis, timeZone) {
  const membersSnap = await db.collection("families").doc(familyId).collection("members").get();
  if (membersSnap.empty) return;

  const timeDisplay = formatTimeFromMillis(nowMillis, timeZone);
  const type = isOpen ? "chat_open" : "chat_close";
  const msg = isOpen
    ? `El chat familiar de ${familyName} se ha abierto automáticamente (${timeDisplay}).`
    : `El chat familiar de ${familyName} se ha cerrado según el horario establecido (${timeDisplay}).`;

  const batch = db.batch();
  let writeCount = 0;

  for (const mDoc of membersSnap.docs) {
    const uid = mDoc.id;
    const prefSnap = await db.collection("family_chats").doc(familyId).collection("user_prefs").doc(uid).get();
    const prefs = prefSnap.exists ? prefSnap.data() : {};
    const wantsNotify = isOpen
      ? prefs.notifyOnChatOpen !== false
      : prefs.notifyOnChatClose !== false;
    const isMuted = prefs.mutedIndefinite === true ||
      (typeof prefs.mutedUntilMillis === "number" && prefs.mutedUntilMillis > nowMillis);

    if (!wantsNotify || isMuted) continue;

    const notifId = `chat_sched_${familyId}_${eventKey}_${uid}`;
    const ref = db.collection("notifications").doc(notifId);
    batch.set(ref, {
      id: notifId,
      userId: uid,
      familyId,
      logId: "",
      type,
      targetRoute: `family_chat/${familyId}`,
      mensaje: msg,
      fecha: new Date(nowMillis).toISOString().slice(0, 10),
      hora: timeDisplay,
      leido: false,
      createdAt: nowMillis
    }, { merge: true });
    writeCount += 1;
  }

  if (writeCount > 0) {
    await batch.commit();
  }
}

/**
 * Evalua cada minuto la apertura/cierre programado de todas las familias de forma
 * independiente a si existe alguna sesion de la app abierta.
 */
exports.enforceFamilyChatSchedules = onSchedule(
  {
    schedule: "every 1 minutes",
    timeZone: "UTC",
    retryCount: 0
  },
  async () => {
    const nowMillis = Date.now();
    const chatsSnap = await db
      .collection("family_chats")
      .where("autoScheduleEnabled", "==", true)
      .get();

    if (chatsSnap.empty) return;

    for (const chatDoc of chatsSnap.docs) {
      const familyId = chatDoc.id;
      const cfg = chatDoc.data();
      const familySnap = await db.collection("families").doc(familyId).get();
      if (!familySnap.exists) continue;
      const familyData = familySnap.data() || {};
      if (familyData.deleted === true || familyData.chatActive === false) continue;

      const evalRes = evaluateChatSchedule(cfg, nowMillis);
      const familyName = cfg.familyName || familyData.name || "Familia";

      const transitionOccurred = await db.runTransaction(async (tx) => {
        const freshSnap = await tx.get(chatDoc.ref);
        if (!freshSnap.exists) return false;
        const fresh = freshSnap.data() || {};
        const freshEval = evaluateChatSchedule(fresh, nowMillis);
        const updates = {};
        let didStateTransition = false;

        if (freshEval.overrideExpired) {
          updates.manualOverrideMode = "NONE";
          updates.manualOverrideUntilMillis = null;
          updates.manualOverrideReason = "";
        }

        if (fresh.scheduleTimezoneOffsetMinutes !== freshEval.offsetMinutes) {
          updates.scheduleTimezoneOffsetMinutes = freshEval.offsetMinutes;
        }

        const prevOpen = fresh.effectiveChatOpen !== false;
        const sameEvent = fresh.lastTransitionEventKey === freshEval.eventKey && Boolean(freshEval.eventKey);

        if (prevOpen !== freshEval.isOpen && !sameEvent) {
          updates.effectiveChatOpen = freshEval.isOpen;
          updates.lastTransitionEventKey = freshEval.eventKey;
          updates.lastTransitionType = freshEval.transitionType;
          updates.lastTransitionAtMillis = nowMillis;
          updates.updatedAt = nowMillis;
          didStateTransition = true;
        } else if (fresh.effectiveChatOpen !== freshEval.isOpen) {
          updates.effectiveChatOpen = freshEval.isOpen;
        }

        if (Object.keys(updates).length > 0) {
          tx.update(chatDoc.ref, updates);
        }
        return didStateTransition;
      });

      if (transitionOccurred) {
        await db.collection("audit_logs").add({
          userId: "system_scheduler",
          userName: "Programador automático",
          familyId,
          action: evalRes.isOpen ? "chat_auto_open" : "chat_auto_close",
          entityType: "family_chat",
          entityId: familyId,
          entityName: familyName,
          details: evalRes.isOpen
            ? `Apertura automática del chat familiar (${evalRes.dateKey}).`
            : `Cierre automático del chat familiar (${evalRes.dateKey}).`,
          timestamp: nowMillis
        });

        await dispatchTransitionNotifications(
          familyId,
          familyName,
          evalRes.isOpen,
          evalRes.eventKey,
          nowMillis,
          cfg.scheduleTimeZone
        );
      }

      if (evalRes.isOpen || evalRes.closedWritePolicy === "ADMINS_ONLY") {
        await deliverPendingScheduledMessages(familyId, familyName, evalRes, nowMillis);
      }
    }
  }
);

/**
 * Purga sesiones de presencia vencidas en servidor para evitar conexiones fantasma
 * cuando un cliente pierde conexion abruptamente o cierra la app sin handshake.
 */
exports.cleanupExpiredPresenceSessions = onSchedule(
  {
    schedule: "every 1 minutes",
    timeZone: "UTC",
    retryCount: 0
  },
  async () => {
    const nowMillis = Date.now();
    const presenceSnap = await db.collectionGroup("presence").get();
    if (presenceSnap.empty) return;

    let batch = db.batch();
    let opCount = 0;

    for (const doc of presenceSnap.docs) {
      const patch = pruneExpiredPresenceDoc(doc.data(), nowMillis);
      if (!patch) continue;
      batch.update(doc.ref, patch);
      opCount += 1;
      if (opCount >= 400) {
        await batch.commit();
        batch = db.batch();
        opCount = 0;
      }
    }

    if (opCount > 0) {
      await batch.commit();
    }
  }
);

/**
 * Puerta de seguridad del inicio de sesion en backend (5 fallos consecutivos => bloqueo 3 minutos).
 * Solo un token valido autenticado del mismo correo puede reiniciar el contador via SUCCESS.
 */
exports.loginSecurityGate = onRequest(
  { cors: false },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).json({ error: "method_not_allowed" });
      return;
    }

    const body = req.body && typeof req.body === "object" ? req.body : {};
    const action = typeof body.action === "string" ? body.action.trim().toUpperCase() : "CHECK";
    const email = typeof body.email === "string" ? body.email.trim().toLowerCase() : "";
    const emailKey = normalizeEmailKey(email);

    if (!emailKey) {
      res.status(400).json({ error: "invalid_email" });
      return;
    }

    const ref = db.collection("login_attempts").doc(emailKey);
    const nowMs = Date.now();

    try {
      if (action === "CHECK") {
        const snap = await ref.get();
        const status = computeGateStatus(snap.exists ? snap.data() : null, nowMs);
        if (snap.exists && status.failedCount === 0 && !status.locked) {
          await ref.delete();
        }
        res.status(200).json(status);
        return;
      }

      if (action === "FAIL") {
        const status = await db.runTransaction(async (tx) => {
          const snap = await tx.get(ref);
          const { nextRecord, status: nextStatus } = applyFailureTransition(
            snap.exists ? snap.data() : null,
            nowMs
          );
          tx.set(ref, nextRecord);
          return nextStatus;
        });
        res.status(200).json(status);
        return;
      }

      if (action === "SUCCESS") {
        const authHeader = String(req.headers.authorization || "");
        const match = authHeader.match(/^Bearer\s+(.+)$/i);
        if (!match) {
          res.status(401).json({ error: "missing_bearer_token" });
          return;
        }
        const decoded = await admin.auth().verifyIdToken(match[1]);
        const tokenEmail = typeof decoded.email === "string" ? decoded.email.trim().toLowerCase() : "";
        if (!tokenEmail || tokenEmail !== email) {
          res.status(403).json({ error: "email_token_mismatch" });
          return;
        }
        await ref.delete();
        res.status(200).json(computeGateStatus(null, nowMs));
        return;
      }

      res.status(400).json({ error: "unsupported_action" });
    } catch (err) {
      res.status(500).json({ error: "internal_error" });
    }
  }
);

/**
 * Purga diaria automatica (retencion de 30 dias) para notas y grupos en Papelera.
 * Conserva integro el historial clinico inmutable de tratamientos y terapias.
 */
exports.purgeExpiredTrashDaily = onSchedule(
  { schedule: "every day 03:30", timeZone: "America/Santo_Domingo" },
  async () => {
    const nowMillis = Date.now();
    const notesSnap = await db.collection("notes").where("status", "==", "IN_TRASH").get();
    for (const noteDoc of notesSnap.docs) {
      const data = noteDoc.data();
      if (!isTrashDocExpired(data, nowMillis)) continue;
      const revSnap = await noteDoc.ref.collection("revisions").get();
      let batch = db.batch();
      let count = 0;
      for (const revDoc of revSnap.docs) {
        batch.delete(revDoc.ref);
        count++;
        if (count >= 400) {
          await batch.commit();
          batch = db.batch();
          count = 0;
        }
      }
      batch.delete(noteDoc.ref);
      await batch.commit();
    }

    const groupsSnap = await db.collection("note_groups").where("status", "==", "IN_TRASH").get();
    let gBatch = db.batch();
    let gCount = 0;
    for (const grpDoc of groupsSnap.docs) {
      const data = grpDoc.data();
      if (!isTrashDocExpired(data, nowMillis)) continue;
      gBatch.delete(grpDoc.ref);
      gCount++;
      if (gCount >= 400) {
        await gBatch.commit();
        gBatch = db.batch();
        gCount = 0;
      }
    }
    if (gCount > 0) {
      await gBatch.commit();
    }
  }
);
