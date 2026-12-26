"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  MAX_FAILED_ATTEMPTS,
  LOCKOUT_DURATION_MS,
  normalizeEmailKey,
  computeGateStatus,
  applyFailureTransition
} = require("./loginRateLimiter");

test("normalizeEmailKey normalizes case and whitespace consistently", () => {
  const k1 = normalizeEmailKey("  Usuario@MedFamily.App ");
  const k2 = normalizeEmailKey("usuario@medfamily.app");
  assert.equal(k1.length, 32);
  assert.equal(k1, k2);
  assert.equal(normalizeEmailKey("invalid-email"), "");
});

test("loginRateLimiter enforces 5 consecutive failures then 3-minute lockout and auto-unlocks", () => {
  let rec = null;
  let now = 1700000000000;

  for (let i = 1; i <= MAX_FAILED_ATTEMPTS - 1; i++) {
    const step = applyFailureTransition(rec, now + i * 1000);
    rec = step.nextRecord;
    assert.equal(step.status.failedCount, i);
    assert.equal(step.status.locked, false);
    assert.equal(step.status.remainingAttempts, MAX_FAILED_ATTEMPTS - i);
  }

  // 5th consecutive wrong attempt locks for exactly 3 minutes
  const fifthAt = now + 5000;
  const lockedStep = applyFailureTransition(rec, fifthAt);
  assert.equal(lockedStep.status.failedCount, MAX_FAILED_ATTEMPTS);
  assert.equal(lockedStep.status.locked, true);
  assert.equal(lockedStep.status.remainingAttempts, 0);
  assert.equal(lockedStep.status.lockedUntilEpochMs, fifthAt + LOCKOUT_DURATION_MS);
  assert.equal(lockedStep.status.remainingSeconds, 180);

  // Midway through lockout (90s elapsed) -> still locked with 90s remaining
  const midStatus = computeGateStatus(lockedStep.nextRecord, fifthAt + 90_000);
  assert.equal(midStatus.locked, true);
  assert.equal(midStatus.remainingSeconds, 90);

  // Additional attempt while locked does NOT extend or reset lock
  const blockedRetry = applyFailureTransition(lockedStep.nextRecord, fifthAt + 95_000);
  assert.equal(blockedRetry.status.locked, true);
  assert.equal(blockedRetry.status.lockedUntilEpochMs, fifthAt + LOCKOUT_DURATION_MS);

  // At 3 minutes (180s), unlocks cleanly and resets attempt count
  const unlockedStatus = computeGateStatus(lockedStep.nextRecord, fifthAt + LOCKOUT_DURATION_MS);
  assert.equal(unlockedStatus.locked, false);
  assert.equal(unlockedStatus.failedCount, 0);
  assert.equal(unlockedStatus.remainingAttempts, MAX_FAILED_ATTEMPTS);

  // New failure after expiry starts fresh at attempt #1
  const postExpiry = applyFailureTransition(lockedStep.nextRecord, fifthAt + LOCKOUT_DURATION_MS + 1000);
  assert.equal(postExpiry.status.failedCount, 1);
  assert.equal(postExpiry.status.locked, false);
});
