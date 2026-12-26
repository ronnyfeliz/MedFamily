package com.feliz.medfamilia.util

import android.content.Context
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class OfflineDoseActionType {
    MARK_TAKEN,
    MARK_NOT_TAKEN,
    UNDO
}

enum class OfflineDoseStatus {
    PENDING,
    FAILED_EXPIRED,
    CONFLICT,
    FAILED
}

data class PendingDoseAction(
    val actionId: String,
    val ownerUid: String,
    val logId: String,
    val treatmentId: String = "",
    val medicationId: String = "",
    val familyId: String = "",
    val medicationName: String = "",
    val fecha: String = "",
    val horaProgramada: String = "",
    val scheduledAtMillis: Long = 0L,
    val actionType: OfflineDoseActionType,
    val horaReal: String = "",
    val fueraDeHorario: Boolean = false,
    val razon: String = "",
    val doseAmount: Double = 0.0,
    val isTreatmentMedication: Boolean = false,
    val recordedAtMillis: Long = System.currentTimeMillis(),
    val status: OfflineDoseStatus = OfflineDoseStatus.PENDING,
    val errorMessage: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Cola persistente offline de acciones de dosis, estrictamente ligada al `ownerUid`.
 * Las acciones en estado FAILED_EXPIRED, CONFLICT o FAILED nunca se borran en silencio:
 * permanecen visibles hasta que el usuario las reintente o las descarte explícitamente.
 */
object OfflineDoseQueueStore {

    private const val PREFS_NAME = "medfamily_offline_dose_queue"
    private fun keyForUser(uid: String) = "queue_${uid.trim()}"

    fun enqueueInto(existing: List<PendingDoseAction>, action: PendingDoseAction): List<PendingDoseAction> {
        val cleaned = existing.toMutableList()
        // Conserva siempre entradas FAILED_EXPIRED / CONFLICT / FAILED previas para no perder historial.
        // Solo sustituye un PENDING anterior del mismo usuario y log.
        if (action.actionType == OfflineDoseActionType.UNDO) {
            val prevPendingTake = cleaned.firstOrNull {
                it.ownerUid == action.ownerUid &&
                    it.logId == action.logId &&
                    it.status == OfflineDoseStatus.PENDING &&
                    it.actionType == OfflineDoseActionType.MARK_TAKEN
            }
            if (prevPendingTake != null) {
                cleaned.remove(prevPendingTake)
                return cleaned
            }
        }
        cleaned.removeAll {
            it.ownerUid == action.ownerUid &&
                it.logId == action.logId &&
                it.status == OfflineDoseStatus.PENDING
        }
        cleaned.add(action)
        return cleaned
    }

    fun updateStatusIn(
        existing: List<PendingDoseAction>,
        ownerUid: String,
        actionId: String,
        newStatus: OfflineDoseStatus,
        errorMessage: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<PendingDoseAction> = existing.map { item ->
        if (item.ownerUid == ownerUid && item.actionId == actionId) {
            item.copy(status = newStatus, errorMessage = errorMessage, updatedAtMillis = nowMillis)
        } else item
    }

    fun removeByIdIn(
        existing: List<PendingDoseAction>,
        ownerUid: String,
        actionId: String
    ): List<PendingDoseAction> = existing.filterNot { it.ownerUid == ownerUid && it.actionId == actionId }

    private fun enc(v: String): String = URLEncoder.encode(v, StandardCharsets.UTF_8.name())
    private fun dec(v: String): String = URLDecoder.decode(v, StandardCharsets.UTF_8.name())

    fun encode(items: List<PendingDoseAction>): String = items.joinToString("\n") { it ->
        listOf(
            "actionId" to it.actionId,
            "ownerUid" to it.ownerUid,
            "logId" to it.logId,
            "treatmentId" to it.treatmentId,
            "medicationId" to it.medicationId,
            "familyId" to it.familyId,
            "medicationName" to it.medicationName,
            "fecha" to it.fecha,
            "horaProgramada" to it.horaProgramada,
            "scheduledAtMillis" to it.scheduledAtMillis.toString(),
            "actionType" to it.actionType.name,
            "horaReal" to it.horaReal,
            "fueraDeHorario" to it.fueraDeHorario.toString(),
            "razon" to it.razon,
            "doseAmount" to it.doseAmount.toString(),
            "isTreatmentMedication" to it.isTreatmentMedication.toString(),
            "recordedAtMillis" to it.recordedAtMillis.toString(),
            "status" to it.status.name,
            "errorMessage" to it.errorMessage,
            "updatedAtMillis" to it.updatedAtMillis.toString()
        ).joinToString("&") { (k, v) -> "$k=${enc(v)}" }
    }

    fun decode(raw: String?): List<PendingDoseAction> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split("\n").mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            runCatching {
                val map = line.split("&").mapNotNull { pair ->
                    val idx = pair.indexOf('=')
                    if (idx <= 0) null else pair.substring(0, idx) to dec(pair.substring(idx + 1))
                }.toMap()
                val type = OfflineDoseActionType.valueOf(map["actionType"] ?: return@runCatching null)
                val status = runCatching { OfflineDoseStatus.valueOf(map["status"].orEmpty()) }
                    .getOrDefault(OfflineDoseStatus.PENDING)
                PendingDoseAction(
                    actionId = map["actionId"].orEmpty(),
                    ownerUid = map["ownerUid"].orEmpty(),
                    logId = map["logId"].orEmpty(),
                    treatmentId = map["treatmentId"].orEmpty(),
                    medicationId = map["medicationId"].orEmpty(),
                    familyId = map["familyId"].orEmpty(),
                    medicationName = map["medicationName"].orEmpty(),
                    fecha = map["fecha"].orEmpty(),
                    horaProgramada = map["horaProgramada"].orEmpty(),
                    scheduledAtMillis = map["scheduledAtMillis"]?.toLongOrNull() ?: 0L,
                    actionType = type,
                    horaReal = map["horaReal"].orEmpty(),
                    fueraDeHorario = map["fueraDeHorario"]?.toBooleanStrictOrNull() ?: false,
                    razon = map["razon"].orEmpty(),
                    doseAmount = map["doseAmount"]?.toDoubleOrNull() ?: 0.0,
                    isTreatmentMedication = map["isTreatmentMedication"]?.toBooleanStrictOrNull() ?: false,
                    recordedAtMillis = map["recordedAtMillis"]?.toLongOrNull() ?: 0L,
                    status = status,
                    errorMessage = map["errorMessage"].orEmpty(),
                    updatedAtMillis = map["updatedAtMillis"]?.toLongOrNull() ?: 0L
                )
            }.getOrNull()
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun listForUser(context: Context, ownerUid: String): List<PendingDoseAction> {
        if (ownerUid.isBlank()) return emptyList()
        return decode(prefs(context).getString(keyForUser(ownerUid), null))
            .filter { it.ownerUid == ownerUid }
            .sortedBy { it.recordedAtMillis }
    }

    @Synchronized
    private fun saveForUser(context: Context, ownerUid: String, items: List<PendingDoseAction>) {
        if (ownerUid.isBlank()) return
        prefs(context).edit().putString(keyForUser(ownerUid), encode(items)).apply()
    }

    @Synchronized
    fun enqueue(context: Context, action: PendingDoseAction): List<PendingDoseAction> {
        if (action.ownerUid.isBlank()) return emptyList()
        val updated = enqueueInto(listForUser(context, action.ownerUid), action)
        saveForUser(context, action.ownerUid, updated)
        return updated
    }

    @Synchronized
    fun markStatus(
        context: Context,
        ownerUid: String,
        actionId: String,
        status: OfflineDoseStatus,
        errorMessage: String
    ): List<PendingDoseAction> {
        val updated = updateStatusIn(listForUser(context, ownerUid), ownerUid, actionId, status, errorMessage)
        saveForUser(context, ownerUid, updated)
        return updated
    }

    @Synchronized
    fun removeSynced(context: Context, ownerUid: String, actionId: String): List<PendingDoseAction> {
        val updated = removeByIdIn(listForUser(context, ownerUid), ownerUid, actionId)
        saveForUser(context, ownerUid, updated)
        return updated
    }

    @Synchronized
    fun dismiss(context: Context, ownerUid: String, actionId: String): List<PendingDoseAction> =
        removeSynced(context, ownerUid, actionId)
}
