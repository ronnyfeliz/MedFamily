package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.TreatmentSuspension
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Políticas puras para el cierre automático de dosis vencidas (24 h desde la hora programada).
 * Solo aplica a registros creados desde [AUTO_CLOSURE_ACTIVATION_MILLIS]; nunca altera dosis antiguas.
 */
object DoseAutoClosurePolicy {

    const val TWENTY_FOUR_HOURS_MS = 86_400_000L

    /** Instante de activación (2026-12-25T05:16:20.059Z). Dosis previas quedan excluidas del cierre automático. */
    const val AUTO_CLOSURE_ACTIVATION_MILLIS = 1798175780059L

    const val MISSED_SOURCE_AUTO_24H = "AUTO_24H"
    const val MISSED_SOURCE_MANUAL = "MANUAL"

    const val REASON_AUTO_NOT_RECORDED = "Automático: no se registró en 24 h"
    const val REASON_AUTO_OUT_OF_STOCK = "Automático: medicamento agotado"
    const val AUTO_CLOSED_BY_CLIENT = "auto_24h_client"

    private val isoDateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val timeFormatter = DateTimeFormatter.ofPattern("H:mm")

    fun computeScheduledAtMillis(
        fecha: String,
        horaProgramada: String,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val cleanDate = fecha.trim()
        val cleanTime = horaProgramada.trim()
        if (cleanDate.isBlank() || cleanTime.isBlank()) return null
        return runCatching {
            val d = LocalDate.parse(cleanDate, isoDateFormatter)
            val t = java.time.LocalTime.parse(cleanTime, timeFormatter)
            LocalDateTime.of(d, t).atZone(zoneId).toInstant().toEpochMilli()
        }.getOrNull()
    }

    fun effectiveScheduledAtMillis(
        log: MedicationLog,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? = log.scheduledAtMillis.takeIf { it > 0L }
        ?: computeScheduledAtMillis(log.fecha, log.horaProgramada, zoneId)

    /**
     * Límite estricto medido SIEMPRE desde la hora programada (nunca desde horaReal).
     * Exactamente en el límite (+24 h) ya se considera vencida.
     */
    fun isPast24HoursFromScheduled(
        fecha: String,
        horaProgramada: String,
        scheduledAtMillis: Long = 0L,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val sched = scheduledAtMillis.takeIf { it > 0L }
            ?: computeScheduledAtMillis(fecha, horaProgramada, zoneId)
            ?: return false
        return nowMillis >= sched + TWENTY_FOUR_HOURS_MS
    }

    fun isPast24HoursFromScheduled(
        log: MedicationLog,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean = isPast24HoursFromScheduled(
        fecha = log.fecha,
        horaProgramada = log.horaProgramada,
        scheduledAtMillis = log.scheduledAtMillis,
        nowMillis = nowMillis,
        zoneId = zoneId
    )

    fun isWithin24HoursFromScheduled(
        log: MedicationLog,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val sched = effectiveScheduledAtMillis(log, zoneId) ?: return false
        return nowMillis < sched + TWENTY_FOUR_HOURS_MS
    }

    /**
     * Solo dosis nuevas (`scheduledAtMillis >= AUTO_CLOSURE_ACTIVATION_MILLIS`) en estado pendiente
     * que ya alcanzaron 24 h desde su hora programada.
     */
    fun isEligibleForAutoClosure(
        log: MedicationLog,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!log.estado.equals("pendiente", ignoreCase = true)) return false
        if (log.scheduledAtMillis < AUTO_CLOSURE_ACTIVATION_MILLIS) return false
        return nowMillis >= log.scheduledAtMillis + TWENTY_FOUR_HOURS_MS
    }

    /**
     * Si nadie cerró aún la dosis en Firestore, debe mostrarse visualmente como vencida/omitida automática.
     */
    fun isAutoOverdueVisual(
        log: MedicationLog,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = isEligibleForAutoClosure(log, nowMillis)

    fun isAutoMissed(log: MedicationLog): Boolean =
        log.missedSource == MISSED_SOURCE_AUTO_24H ||
            log.razon == REASON_AUTO_NOT_RECORDED ||
            log.razon == REASON_AUTO_OUT_OF_STOCK

    fun resolveAutoClosureReason(
        stockAmount: Double?,
        isStandaloneUnavailable: Boolean = false
    ): String {
        val outOfStock = isStandaloneUnavailable || (stockAmount != null && stockAmount <= 0.0)
        return if (outOfStock) REASON_AUTO_OUT_OF_STOCK else REASON_AUTO_NOT_RECORDED
    }

    fun isTreatmentEligibleOnDate(
        estado: String,
        archived: Boolean,
        suspendedFrom: String,
        suspendedUntil: String,
        suspendedIndefinite: Boolean,
        suspensions: List<TreatmentSuspension>,
        fecha: String
    ): Boolean {
        if (archived) return false
        val st = estado.trim()
        if (st.equals("Finalizado", true) ||
            st.equals("Completado", true) ||
            st.equals("Cancelado", true) ||
            st.equals("Archivado", true) ||
            st.equals("Suspendido", true) ||
            st.equals("Pausado", true)
        ) return false
        if (fecha.isNotBlank()) {
            if (suspendedIndefinite && suspendedFrom.isNotBlank() && fecha >= suspendedFrom) return false
            if (suspendedFrom.isNotBlank() && suspendedUntil.isNotBlank() && fecha in suspendedFrom..suspendedUntil) return false
            for (s in suspensions) {
                if (s.indefinite && s.fromDate.isNotBlank() && fecha >= s.fromDate) return false
                if (s.fromDate.isNotBlank() && s.toDate.isNotBlank() && fecha in s.fromDate..s.toDate) return false
            }
        }
        return true
    }

    /**
     * Regla de bloqueo de UI: pasadas 24 h desde la hora programada ninguna dosis
     * (pendiente, tomada, manual o automática) puede marcarse, editarse ni deshacerse.
     */
    fun shouldLockActions(
        log: MedicationLog,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean = isPast24HoursFromScheduled(log, nowMillis, zoneId)
}
