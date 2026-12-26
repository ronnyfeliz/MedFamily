"use strict";

const crypto = require("node:crypto");

const MAX_FAILED_ATTEMPTS = 5;
const LOCKOUT_DURATION_MS = 3 * 60 * 1000;

function normalizeEmailKey(email) {
  const clean = typeof email === "string" ? email.trim().toLowerCase() : "";
  if (!clean || !clean.includes("@")) return "";
  return crypto.createHash("sha256").update(clean, "utf8").digest("hex").slice(0, 32);
}

function computeGateStatus(record, nowMs = Date.now()) {
  if (!record || typeof record !== "object") {
    return {
      locked: false,
      failedCount: 0,
      remainingAttempts: MAX_FAILED_ATTEMPTS,
      lockedUntilEpochMs: 0,
      remainingSeconds: 0,
    };
  }
  const lockedUntil = Number(record.lockedUntilEpochMs || 0);
  if (lockedUntil > 0 && nowMs >= lockedUntil) {
    return {
      locked: false,
      failedCount: 0,
      remainingAttempts: MAX_FAILED_ATTEMPTS,
      lockedUntilEpochMs: 0,
      remainingSeconds: 0,
    };
  }
  const failedCount = Math.min(Math.max(Number(record.failedCount || 0), 0), MAX_FAILED_ATTEMPTS);
  const locked = lockedUntil > nowMs || failedCount >= MAX_FAILED_ATTEMPTS;
  const remainingMs = lockedUntil > nowMs ? lockedUntil - nowMs : 0;
  const remainingSeconds = remainingMs > 0 ? Math.ceil(remainingMs / 1000) : 0;
  return {
    locked,
    failedCount,
    remainingAttempts: Math.max(0, MAX_FAILED_ATTEMPTS - failedCount),
    lockedUntilEpochMs: lockedUntil,
    remainingSeconds,
  };
}

function applyFailureTransition(record, nowMs = Date.now()) {
  const current = computeGateStatus(record, nowMs);
  if (current.locked) {
    return {
      nextRecord: {
        failedCount: current.failedCount,
        lockedUntilEpochMs: current.lockedUntilEpochMs,
        updatedAtEpochMs: nowMs,
      },
      status: current,
    };
  }
  const nextCount = Math.min(current.failedCount + 1, MAX_FAILED_ATTEMPTS);
  const shouldLock = nextCount >= MAX_FAILED_ATTEMPTS;
  const lockedUntilEpochMs = shouldLock ? nowMs + LOCKOUT_DURATION_MS : 0;
  const nextRecord = {
    failedCount: nextCount,
    lockedUntilEpochMs,
    updatedAtEpochMs: nowMs,
  };
  return {
    nextRecord,
    status: computeGateStatus(nextRecord, nowMs),
  };
}

module.exports = {
  MAX_FAILED_ATTEMPTS,
  LOCKOUT_DURATION_MS,
  normalizeEmailKey,
  computeGateStatus,
  applyFailureTransition,
};
