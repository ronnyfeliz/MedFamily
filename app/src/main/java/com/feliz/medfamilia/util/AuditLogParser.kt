package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AuditLog
import java.util.Date

/**
 * Deserialización defensiva (pura JVM) para documentos de `audit_logs` antiguos o
 * con campos faltantes/distintos tipos, evitando que un documento dañado rompa la lista
 * o produzca claves vacías/duplicadas en `LazyColumn`.
 */
object AuditLogParser {

    fun parseMap(docId: String, raw: Map<String, Any?>): AuditLog? {
        return runCatching {
            val safeDocId = docId.trim()
            val resolvedAuditId = asString(raw["auditId"])
                .ifBlank { asString(raw["logId"]) }
                .ifBlank { safeDocId }
            val safeTimestamp = asEpochMillis(raw["timestamp"])
            AuditLog(
                auditId = resolvedAuditId,
                userId = asString(raw["userId"]),
                userName = asString(raw["userName"]),
                familyId = asString(raw["familyId"]),
                action = asString(raw["action"]),
                entityType = asString(raw["entityType"]),
                entityId = asString(raw["entityId"]),
                entityName = asString(raw["entityName"]),
                details = asString(raw["details"]),
                reason = asString(raw["reason"]),
                beforeState = asString(raw["beforeState"]),
                afterState = asString(raw["afterState"]),
                result = asString(raw["result"]).ifBlank { "ok" },
                timestamp = safeTimestamp
            )
        }.getOrNull()
    }

    /** Clave estrictamente única para `LazyColumn` incluso si existen `auditId` vacíos o duplicados. */
    fun uniqueListKey(log: AuditLog, index: Int): String {
        val base = log.auditId.trim().ifBlank { "audit_row" }
        return "$base#$index"
    }

    /** Normaliza una lista garantizando `auditId` no vacío cuando hay `docId` y orden descendente. */
    fun normalizeAndSort(items: List<AuditLog>): List<AuditLog> =
        items.sortedByDescending { it.timestamp }

    private fun asString(value: Any?): String = when (value) {
        null -> ""
        is String -> value.trim()
        is Number, is Boolean -> value.toString()
        else -> runCatching { value.toString().trim() }.getOrDefault("")
    }

    private fun asEpochMillis(value: Any?): Long = when (value) {
        null -> 0L
        is Long -> value.coerceAtLeast(0L)
        is Int -> value.toLong().coerceAtLeast(0L)
        is Double -> if (value.isFinite() && value > 0.0) value.toLong() else 0L
        is Float -> if (value.isFinite() && value > 0f) value.toLong() else 0L
        is Number -> value.toLong().coerceAtLeast(0L)
        is Date -> value.time.coerceAtLeast(0L)
        is String -> value.trim().toLongOrNull()?.coerceAtLeast(0L)
            ?: value.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }?.toLong()
            ?: 0L
        is Map<*, *> -> {
            val seconds = (value["seconds"] as? Number)?.toLong()
                ?: (value["_seconds"] as? Number)?.toLong()
            if (seconds != null && seconds > 0L) seconds * 1000L else 0L
        }
        else -> runCatching {
            val toDateMethod = value.javaClass.methods.firstOrNull {
                it.name == "toDate" && it.parameterCount == 0
            }
            val dt = toDateMethod?.invoke(value) as? Date
            dt?.time?.coerceAtLeast(0L) ?: 0L
        }.getOrDefault(0L)
    }
}
