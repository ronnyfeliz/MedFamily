"use strict";

const TRASH_RETENTION_DAYS = 30;
const TRASH_RETENTION_MILLIS = TRASH_RETENTION_DAYS * 24 * 60 * 60 * 1000;

/**
 * Determina si un elemento en papelera (nota o grupo) excedio los 30 dias de retencion.
 * Nunca marca elementos activos (status != 'IN_TRASH') para purga.
 */
function isTrashDocExpired(data, nowMillis) {
  if (!data || data.status !== "IN_TRASH") {
    return false;
  }
  const hasExplicitExp = typeof data.trashExpiresAt === "number" && Number.isFinite(data.trashExpiresAt) && data.trashExpiresAt > 0;
  const hasDeletedAt = typeof data.deletedAt === "number" && Number.isFinite(data.deletedAt) && data.deletedAt > 0;
  if (!hasExplicitExp && !hasDeletedAt) {
    return false;
  }
  const expiresAt = hasExplicitExp ? data.trashExpiresAt : data.deletedAt + TRASH_RETENTION_MILLIS;
  return nowMillis >= expiresAt;
}

function selectExpiredDocIds(docs, nowMillis) {
  if (!Array.isArray(docs)) return [];
  return docs
    .filter((item) => item && item.id && isTrashDocExpired(item.data, nowMillis))
    .map((item) => item.id);
}

module.exports = {
  TRASH_RETENTION_DAYS,
  TRASH_RETENTION_MILLIS,
  isTrashDocExpired,
  selectExpiredDocIds
};
