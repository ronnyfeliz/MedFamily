"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  TRASH_RETENTION_MILLIS,
  isTrashDocExpired,
  selectExpiredDocIds
} = require("./trashPurge");

test("active notes and groups are never flagged as expired even with old timestamps", () => {
  const now = 5_000_000_000_000;
  assert.equal(
    isTrashDocExpired({ status: "ACTIVE", deletedAt: 1000, trashExpiresAt: 2000 }, now),
    false
  );
  assert.equal(
    isTrashDocExpired({ status: "IN_TRASH" }, now),
    false
  );
});

test("notes in trash expire after exact 30-day retention window", () => {
  const deletedAt = 1_700_000_000_000;
  const justBefore = deletedAt + TRASH_RETENTION_MILLIS - 1;
  const exactExpiry = deletedAt + TRASH_RETENTION_MILLIS;

  assert.equal(isTrashDocExpired({ status: "IN_TRASH", deletedAt }, justBefore), false);
  assert.equal(isTrashDocExpired({ status: "IN_TRASH", deletedAt }, exactExpiry), true);

  const ids = selectExpiredDocIds(
    [
      { id: "n_fresh", data: { status: "IN_TRASH", deletedAt, trashExpiresAt: exactExpiry } },
      { id: "n_old", data: { status: "IN_TRASH", deletedAt: deletedAt - 10_000 } },
      { id: "n_active", data: { status: "ACTIVE", deletedAt: 100 } }
    ],
    justBefore
  );
  assert.deepEqual(ids, ["n_old"]);
});
