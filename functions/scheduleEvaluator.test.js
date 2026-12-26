"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  evaluateChatSchedule,
  canDeliverScheduledMessage,
  pruneExpiredPresenceDoc
} = require("./scheduleEvaluator");

test("Cloud Function scheduleEvaluator mirrors open/close hours and manual overrides", () => {
  const daySchedules = {};
  for (let d = 1; d <= 7; d++) {
    daySchedules[String(d)] = { enabled: true, openMinute: 7 * 60, closeMinute: 22 * 60 };
  }

  // 2026-12-15 23:00 Santo Domingo (UTC-4) => 2026-12-16 03:00:00Z (CLOSED)
  const nightUtcMs = Date.UTC(2026, 11, 16, 3, 0, 0);
  // 2026-12-15 10:00 Santo Domingo (UTC-4) => 2026-12-15 14:00:00Z (OPEN)
  const dayUtcMs = Date.UTC(2026, 11, 15, 14, 0, 0);

  const cfg = {
    autoScheduleEnabled: true,
    autoSchedulePaused: false,
    scheduleTimeZone: "America/Santo_Domingo",
    closedWritePolicy: "ADMINS_ONLY",
    daySchedules
  };

  const closedEval = evaluateChatSchedule(cfg, nightUtcMs);
  assert.equal(closedEval.isOpen, false);
  assert.equal(closedEval.offsetMinutes, -240);
  assert.equal(canDeliverScheduledMessage(closedEval, true), true);
  assert.equal(canDeliverScheduledMessage(closedEval, false), false);

  const openEval = evaluateChatSchedule(cfg, dayUtcMs);
  assert.equal(openEval.isOpen, true);
  assert.equal(canDeliverScheduledMessage(openEval, false), true);

  const extraOpenCfg = {
    ...cfg,
    manualOverrideMode: "OPEN_EXTRA",
    manualOverrideUntilMillis: nightUtcMs + 60 * 60 * 1000,
    manualOverrideAtMillis: nightUtcMs
  };
  const extraEval = evaluateChatSchedule(extraOpenCfg, nightUtcMs + 10 * 60 * 1000);
  assert.equal(extraEval.isOpen, true);
  assert.equal(extraEval.overrideActive, true);
});

test("pruneExpiredPresenceDoc clears stale sessions and wipes hidden timestamps", () => {
  const now = 1700000000000;
  const expiredOnly = pruneExpiredPresenceDoc({
    visibilityMode: "ALL_FAMILIES",
    lastDisconnectedAtMillis: 0,
    sessions: {
      old1: { expiresAtMillis: now - 5000, lastHeartbeatMillis: now - 55000 },
      active1: { expiresAtMillis: now + 20000, lastHeartbeatMillis: now - 5000 }
    }
  }, now);
  assert.ok(expiredOnly);
  assert.deepEqual(Object.keys(expiredOnly.sessions), ["active1"]);

  const hiddenCleared = pruneExpiredPresenceDoc({
    visibilityMode: "HIDDEN",
    lastDisconnectedAtMillis: now - 1000,
    sessions: { s1: { expiresAtMillis: now + 10000 } }
  }, now);
  assert.deepEqual(hiddenCleared.sessions, {});
  assert.equal(hiddenCleared.lastDisconnectedAtMillis, 0);
});
