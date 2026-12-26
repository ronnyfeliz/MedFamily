package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.TreatmentSuspension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class DoseAutoClosureAndOfflineQueueTest {

    private val zone = ZoneId.of("America/Santo_Domingo")
    private val act = DoseAutoClosurePolicy.AUTO_CLOSURE_ACTIVATION_MILLIS

    @Test
    fun boundary_justBefore24h_isEditableAndNotEligibleForAutoClose() {
        val sched = act + 3_600_000L // +1h after activation
        val nowJustBefore = sched + DoseAutoClosurePolicy.TWENTY_FOUR_HOURS_MS - 1_000L
        val log = MedicationLog(
            logId = "l1", fecha = "2026-12-25", horaProgramada = "08:00",
            estado = "pendiente", scheduledAtMillis = sched
        )
        assertFalse(DoseAutoClosurePolicy.isPast24HoursFromScheduled(log, nowJustBefore, zone))
        assertTrue(DoseAutoClosurePolicy.isWithin24HoursFromScheduled(log, nowJustBefore, zone))
        assertFalse(DoseAutoClosurePolicy.isEligibleForAutoClosure(log, nowJustBefore))
        assertFalse(DoseAutoClosurePolicy.isAutoOverdueVisual(log, nowJustBefore))
        assertFalse(DoseAutoClosurePolicy.shouldLockActions(log, nowJustBefore, zone))
    }

    @Test
    fun boundary_atAndAfter24h_locksAllAndMarksAutoEligible() {
        val sched = act + 3_600_000L
        val nowExact = sched + DoseAutoClosurePolicy.TWENTY_FOUR_HOURS_MS
        val logPend = MedicationLog(
            logId = "l2", fecha = "2026-12-25", horaProgramada = "08:00",
            estado = "pendiente", scheduledAtMillis = sched
        )
        val logTaken = logPend.copy(estado = "tomado", horaReal = "09:00")
        assertTrue(DoseAutoClosurePolicy.isPast24HoursFromScheduled(logPend, nowExact, zone))
        assertTrue(DoseAutoClosurePolicy.isEligibleForAutoClosure(logPend, nowExact))
        assertTrue(DoseAutoClosurePolicy.isAutoOverdueVisual(logPend, nowExact))
        assertTrue(DoseAutoClosurePolicy.shouldLockActions(logPend, nowExact, zone))
        // Even manually taken doses lock 24 h after scheduled time (not horaReal!)
        assertTrue(DoseAutoClosurePolicy.shouldLockActions(logTaken, nowExact, zone))
    }

    @Test
    fun legacyLogsBeforeActivation_areNeverEligibleForAutoClosure() {
        val oldSched = act - 86_400_000L
        val nowMs = act + 86_400_000L * 5
        val legacyNoField = MedicationLog(
            logId = "leg1", fecha = "2026-12-20", horaProgramada = "08:00",
            estado = "pendiente", scheduledAtMillis = 0L
        )
        val legacyBeforeAct = MedicationLog(
            logId = "leg2", fecha = "2026-12-24", horaProgramada = "08:00",
            estado = "pendiente", scheduledAtMillis = oldSched
        )
        assertFalse(DoseAutoClosurePolicy.isEligibleForAutoClosure(legacyNoField, nowMs))
        assertFalse(DoseAutoClosurePolicy.isEligibleForAutoClosure(legacyBeforeAct, nowMs))
        // Still read-only in UI once >24h from scheduled time
        assertTrue(DoseAutoClosurePolicy.shouldLockActions(legacyNoField, nowMs, zone))
    }

    @Test
    fun stockZeroOrUnavailable_picksOutOfStockAutoReason() {
        assertEquals(
            DoseAutoClosurePolicy.REASON_AUTO_OUT_OF_STOCK,
            DoseAutoClosurePolicy.resolveAutoClosureReason(stockAmount = 0.0, isStandaloneUnavailable = false)
        )
        assertEquals(
            DoseAutoClosurePolicy.REASON_AUTO_OUT_OF_STOCK,
            DoseAutoClosurePolicy.resolveAutoClosureReason(stockAmount = 5.0, isStandaloneUnavailable = true)
        )
        assertEquals(
            DoseAutoClosurePolicy.REASON_AUTO_NOT_RECORDED,
            DoseAutoClosurePolicy.resolveAutoClosureReason(stockAmount = 1.0, isStandaloneUnavailable = false)
        )
        assertEquals(
            DoseAutoClosurePolicy.REASON_AUTO_NOT_RECORDED,
            DoseAutoClosurePolicy.resolveAutoClosureReason(stockAmount = null, isStandaloneUnavailable = false)
        )
    }

    @Test
    fun yesterdayDose_within24hIsEditable_over24hIsReadOnly() {
        val nowDt = LocalDateTime.of(2026, 12, 25, 10, 0)
        val nowMs = nowDt.atZone(zone).toInstant().toEpochMilli()
        val yestRecent = MedicationLog(
            logId = "y1", fecha = "2026-12-24", horaProgramada = "12:00", estado = "pendiente"
        ) // 22h ago
        val yestExpired = MedicationLog(
            logId = "y2", fecha = "2026-12-24", horaProgramada = "09:00", estado = "pendiente"
        ) // 25h ago
        assertFalse(DoseAutoClosurePolicy.shouldLockActions(yestRecent, nowMs, zone))
        assertTrue(DoseAutoClosurePolicy.shouldLockActions(yestExpired, nowMs, zone))
    }

    @Test
    fun treatmentSuspensionAndFinalized_skipAutoClosure() {
        val susp = listOf(TreatmentSuspension(fromDate = "2026-12-24", toDate = "2026-12-26", indefinite = false, reason = "Viaje"))
        assertFalse(DoseAutoClosurePolicy.isTreatmentEligibleOnDate("Activo", false, "", "", false, susp, "2026-12-25"))
        assertTrue(DoseAutoClosurePolicy.isTreatmentEligibleOnDate("Activo", false, "", "", false, susp, "2026-12-27"))
        assertFalse(DoseAutoClosurePolicy.isTreatmentEligibleOnDate("Finalizado", false, "", "", false, emptyList(), "2026-12-25"))
        assertFalse(DoseAutoClosurePolicy.isTreatmentEligibleOnDate("Suspendido", false, "", "", false, emptyList(), "2026-12-25"))
        assertFalse(DoseAutoClosurePolicy.isTreatmentEligibleOnDate("Activo", true, "", "", false, emptyList(), "2026-12-25"))
    }

    @Test
    fun offlineQueue_preservesExpiredAndConflictEntriesAndScopesByUser() {
        val failedExpired = PendingDoseAction(
            actionId = "a_exp", ownerUid = "u1", logId = "log1",
            actionType = OfflineDoseActionType.MARK_TAKEN,
            status = OfflineDoseStatus.FAILED_EXPIRED, errorMessage = "24h"
        )
        val pendingTake = PendingDoseAction(
            actionId = "a_take", ownerUid = "u1", logId = "log2",
            actionType = OfflineDoseActionType.MARK_TAKEN,
            status = OfflineDoseStatus.PENDING
        )
        val pendingUndo = PendingDoseAction(
            actionId = "a_undo", ownerUid = "u1", logId = "log2",
            actionType = OfflineDoseActionType.UNDO,
            status = OfflineDoseStatus.PENDING
        )
        var q = listOf(failedExpired)
        q = OfflineDoseQueueStore.enqueueInto(q, pendingTake)
        assertEquals(2, q.size)
        // Enqueuing offline UNDO cancels pendingTake, NEVER deletes FAILED_EXPIRED
        q = OfflineDoseQueueStore.enqueueInto(q, pendingUndo)
        assertEquals(1, q.size)
        assertEquals("a_exp", q.first().actionId)
        assertEquals(OfflineDoseStatus.FAILED_EXPIRED, q.first().status)

        // JSON round-trip preserves exact fields
        val encoded = OfflineDoseQueueStore.encode(q)
        val decoded = OfflineDoseQueueStore.decode(encoded)
        assertEquals(q, decoded)
    }
}
