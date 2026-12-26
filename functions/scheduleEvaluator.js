"use strict";

const WEEKDAY_MAP = {
  Mon: 1,
  Tue: 2,
  Wed: 3,
  Thu: 4,
  Fri: 5,
  Sat: 6,
  Sun: 7
};

function getZonedDateParts(nowMillis, timeZone) {
  const safeZone = timeZone || "UTC";
  let fmt;
  try {
    fmt = new Intl.DateTimeFormat("en-US", {
      timeZone: safeZone,
      weekday: "short",
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
      hour: "2-digit",
      minute: "2-digit",
      hourCycle: "h23"
    });
  } catch (_) {
    fmt = new Intl.DateTimeFormat("en-US", {
      timeZone: "UTC",
      weekday: "short",
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
      hour: "2-digit",
      minute: "2-digit",
      hourCycle: "h23"
    });
  }

  const parts = {};
  for (const p of fmt.formatToParts(new Date(nowMillis))) {
    if (p.type !== "literal") parts[p.type] = p.value;
  }
  const hour = Number(parts.hour === "24" ? 0 : parts.hour);
  const minute = Number(parts.minute);
  const dow = WEEKDAY_MAP[parts.weekday] || 1;
  const dateKey = `${parts.year}-${parts.month}-${parts.day}`;
  const utcEquivalent = Date.UTC(
    Number(parts.year),
    Number(parts.month) - 1,
    Number(parts.day),
    hour,
    minute,
    0,
    0
  );
  const actualAligned = Math.floor(nowMillis / 60000) * 60000;
  const offsetMinutes = Math.round((utcEquivalent - actualAligned) / 60000);

  return {
    dow,
    localMinute: hour * 60 + minute,
    dateKey,
    offsetMinutes
  };
}

function getRule(daySchedules, dow) {
  const map = daySchedules && typeof daySchedules === "object" ? daySchedules : {};
  const raw = map[String(dow)];
  if (!raw || typeof raw !== "object") {
    return { enabled: true, openMinute: 420, closeMinute: 1320 };
  }
  return {
    enabled: raw.enabled !== false,
    openMinute: Number.isFinite(raw.openMinute) ? raw.openMinute : 420,
    closeMinute: Number.isFinite(raw.closeMinute) ? raw.closeMinute : 1320
  };
}

function isWindowOpen(dow, localMinute, daySchedules) {
  const prevDow = dow === 1 ? 7 : dow - 1;
  const today = getRule(daySchedules, dow);
  const yest = getRule(daySchedules, prevDow);

  let todayOpen = false;
  if (today.enabled) {
    if (today.openMinute < today.closeMinute) {
      todayOpen = localMinute >= today.openMinute && localMinute < today.closeMinute;
    } else if (today.openMinute > today.closeMinute) {
      todayOpen = localMinute >= today.openMinute;
    } else {
      todayOpen = true;
    }
  }

  const wrapOpen = yest.enabled && yest.openMinute > yest.closeMinute && localMinute < yest.closeMinute;
  return todayOpen || wrapOpen;
}

function evaluateChatSchedule(cfg, nowMillis = Date.now()) {
  const safeCfg = cfg || {};
  const parts = getZonedDateParts(nowMillis, safeCfg.scheduleTimeZone || "America/Santo_Domingo");
  const rawMode = safeCfg.manualOverrideMode || "NONE";
  const until = safeCfg.manualOverrideUntilMillis;
  const hasUntil = typeof until === "number" && until > 0;
  const overrideExpired = rawMode !== "NONE" && hasUntil && nowMillis >= until;
  const overrideActive = rawMode !== "NONE" && !overrideExpired;

  const autoActive = safeCfg.autoScheduleEnabled === true && safeCfg.autoSchedulePaused !== true;
  const scheduledOpen = autoActive
    ? isWindowOpen(parts.dow, parts.localMinute, safeCfg.daySchedules)
    : true;

  let isOpen;
  if (overrideActive) {
    isOpen = rawMode === "OPEN_EXTRA" || rawMode === "MANUAL_OPEN";
  } else {
    isOpen = scheduledOpen;
  }

  const transitionType = overrideActive
    ? rawMode
    : isOpen
      ? "AUTO_OPEN"
      : "AUTO_CLOSE";

  const prevDow = parts.dow === 1 ? 7 : parts.dow - 1;
  const rule = getRule(safeCfg.daySchedules, parts.dow);
  const yestRule = getRule(safeCfg.daySchedules, prevDow);
  const yestWrapOpen =
    yestRule.enabled &&
    yestRule.openMinute > yestRule.closeMinute &&
    parts.localMinute < yestRule.closeMinute;
  const boundaryMinute = isOpen
    ? (yestWrapOpen ? yestRule.openMinute : rule.openMinute)
    : (yestRule.enabled &&
        yestRule.openMinute > yestRule.closeMinute &&
        parts.localMinute >= yestRule.closeMinute &&
        (!rule.enabled || parts.localMinute < rule.openMinute)
        ? yestRule.closeMinute
        : rule.closeMinute);
  const eventKey = overrideActive
    ? `OVERRIDE_${rawMode}_${safeCfg.manualOverrideAtMillis || 0}`
    : autoActive
      ? `${isOpen ? "AUTO_OPEN" : "AUTO_CLOSE"}_${parts.dateKey}_${boundaryMinute}`
      : "";

  return {
    isOpen,
    overrideActive,
    overrideExpired,
    autoActive,
    closedWritePolicy: safeCfg.closedWritePolicy || "NO_ONE",
    offsetMinutes: parts.offsetMinutes,
    transitionType,
    eventKey,
    dateKey: parts.dateKey,
    localMinute: parts.localMinute
  };
}

function canDeliverScheduledMessage(evalResult, isSenderAdmin) {
  if (evalResult.isOpen) return true;
  return isSenderAdmin === true && evalResult.closedWritePolicy === "ADMINS_ONLY";
}

function pruneExpiredPresenceDoc(doc, nowMillis = Date.now()) {
  const safe = doc || {};
  const vis = safe.visibilityMode || "ALL_FAMILIES";
  if (vis === "HIDDEN") {
    const hasSessions = safe.sessions && Object.keys(safe.sessions).length > 0;
    const hasLastDisc = typeof safe.lastDisconnectedAtMillis === "number" && safe.lastDisconnectedAtMillis > 0;
    if (!hasSessions && !hasLastDisc) return null;
    return {
      sessions: {},
      lastDisconnectedAtMillis: 0,
      updatedAtMillis: nowMillis
    };
  }

  const sessions = safe.sessions && typeof safe.sessions === "object" ? safe.sessions : {};
  const activeSessions = {};
  let removedAny = false;
  let maxExpiredHeartbeat = safe.lastDisconnectedAtMillis || 0;

  for (const [sid, entry] of Object.entries(sessions)) {
    if (!entry || typeof entry.expiresAtMillis !== "number" || nowMillis > entry.expiresAtMillis) {
      removedAny = true;
      if (entry && typeof entry.lastHeartbeatMillis === "number" && entry.lastHeartbeatMillis > maxExpiredHeartbeat) {
        maxExpiredHeartbeat = entry.lastHeartbeatMillis;
      }
    } else {
      activeSessions[sid] = entry;
    }
  }

  if (!removedAny) return null;
  const result = {
    sessions: activeSessions,
    updatedAtMillis: nowMillis
  };
  if (Object.keys(activeSessions).length === 0 && maxExpiredHeartbeat > 0) {
    result.lastDisconnectedAtMillis = maxExpiredHeartbeat;
  }
  return result;
}

module.exports = {
  getZonedDateParts,
  isWindowOpen,
  evaluateChatSchedule,
  canDeliverScheduledMessage,
  pruneExpiredPresenceDoc
};
