package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentSuspension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Escenarios obligatorios del ciclo de vida y del contador de tratamiento.
 */
class TreatmentLifecycleSafetyTest {

    private fun activeTreatment() = Treatment(
        treatmentId = "t-1",
        familyId = "fam-1",
        userId = "",
        createdBy = "dueno",
        ownerId = "dueno",
        nombre = "Tratamiento",
        fechaInicio = "2026-01-01",
        estado = "Activo"
    )

    // 11. La finalización bloquea ediciones y nuevas administraciones.
    @Test
    fun `finalizacion bloquea edicion y administraciones pero conserva historial`() {
        val finalized = activeTreatment().copy(
            estado = "Finalizado",
            fechaFin = "2026-03-01",
            finalizedAt = "2026-03-01",
            finalizedBy = "dueno",
            finalizationReason = "Objetivo cumplido"
        )

        assertTrue(TreatmentPolicies.isFinalized(finalized))
        assertFalse(TreatmentPolicies.canEdit(finalized))
        assertFalse(TreatmentPolicies.canRegisterAdministrations(finalized))
        assertTrue(TreatmentPolicies.canManage(finalized, "dueno"))
        assertFalse(TreatmentPolicies.canManage(finalized, "otro"))
        assertEquals("Objetivo cumplido", finalized.finalizationReason)
    }

    // 12. La suspensión temporal detiene administraciones y no borra las previas.
    @Test
    fun `suspension temporal bloquea administraciones y conserva las anteriores`() {
        val suspensions = listOf(
            TreatmentSuspension(fromDate = "2026-02-01", toDate = "2026-02-15", reason = "Viaje")
        )
        val suspended = activeTreatment().copy(
            estado = "Suspendido",
            suspendedFrom = "2026-02-01",
            suspendedUntil = "2026-02-15",
            suspendedIndefinite = false,
            suspensions = suspensions
        )

        assertTrue(TreatmentPolicies.isSuspended(suspended))
        assertFalse(TreatmentPolicies.canRegisterAdministrations(suspended))
        assertFalse(TreatmentPolicies.canEdit(suspended))
        assertEquals(1, suspended.suspensions.size)
    }

    // 13. La suspensión indefinida no se reanuda automáticamente.
    @Test
    fun `suspension indefinida no se reanuda automaticamente`() {
        val suspended = activeTreatment().copy(
            estado = "Suspendido",
            suspendedFrom = "2026-02-01",
            suspendedIndefinite = true,
            suspensions = listOf(
                TreatmentSuspension(fromDate = "2026-02-01", indefinite = true)
            )
        )

        assertTrue(TreatmentPolicies.isSuspended(suspended))
        assertFalse(TreatmentPolicies.isActive(suspended))
        assertEquals("Suspendido", suspended.estado)

        val effective = TreatmentTimeCalculator.effectiveDays(
            LocalDate.parse("2026-01-01"),
            LocalDate.parse("2026-03-01"),
            suspended.suspensions
        )
        // La suspensión abierta cubre hasta hoy (fin efectivo usado en el cálculo).
        assertEquals(31L, effective)
    }

    // 14. La reactivación vuelve a activo y conserva el periodo suspendido.
    @Test
    fun `reactivacion vuelve a activo y conserva historial de suspension`() {
        val history = listOf(
            TreatmentSuspension(fromDate = "2026-02-01", toDate = "2026-02-15", reason = "Viaje")
        )
        val reactivated = activeTreatment().copy(
            estado = "Activo",
            suspensions = history
        )

        assertTrue(TreatmentPolicies.isActive(reactivated))
        assertTrue(TreatmentPolicies.canRegisterAdministrations(reactivated))
        assertEquals(1, reactivated.suspensions.size)
    }

    // 15. El contador usa calendario real y se detiene al finalizar.
    @Test
    fun `contador de tiempo se detiene en la fecha de finalizacion`() {
        val treatment = activeTreatment().copy(
            estado = "Finalizado",
            fechaFin = "2026-03-11"
        )
        val today = LocalDate.parse("2026-12-31")

        assertEquals(
            "2 meses y 10 días",
            TreatmentTimeCalculator.calendarText(treatment, today)
        )
    }

    // 16. El tiempo efectivo excluye los periodos de suspensión.
    @Test
    fun `tiempo efectivo excluye periodos de suspension`() {
        val treatment = activeTreatment().copy(
            estado = "Suspendido",
            fechaFin = "2026-01-31",
            suspensions = listOf(
                TreatmentSuspension(fromDate = "2026-01-10", toDate = "2026-01-20")
            )
        )
        val today = LocalDate.parse("2026-01-31")

        assertEquals("4 semanas y 2 días", TreatmentTimeCalculator.calendarText(treatment, today))
        assertEquals("2 semanas y 6 días", TreatmentTimeCalculator.effectiveText(treatment, today))
    }

    // 17. Un tratamiento activo cuenta hasta hoy, no hasta su fin previsto.
    @Test
    fun `contador de tratamiento activo avanza hasta hoy`() {
        val treatment = activeTreatment().copy(
            estado = "Activo",
            fechaFin = "2099-12-31"
        )
        val today = LocalDate.parse("2026-03-01")

        assertEquals("2 meses", TreatmentTimeCalculator.calendarText(treatment, today))
    }

    // 18. El archivo detiene el contador sin borrar el historial.
    @Test
    fun `contador se detiene en la fecha de archivo`() {
        val archivedAt = java.time.Instant.parse("2026-03-01T12:00:00Z").toEpochMilli()
        val archiveDate = java.time.Instant.ofEpochMilli(archivedAt)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
        val treatment = activeTreatment().copy(
            estado = "Archivado",
            archived = true,
            archivedFromEstado = "Activo",
            deletedAt = archivedAt
        )
        val today = LocalDate.parse("2026-12-31")

        assertEquals(
            TreatmentTimeCalculator.calendarText(
                treatment.copy(
                    estado = "Activo",
                    archived = false,
                    archivedFromEstado = "",
                    deletedAt = 0L
                ),
                archiveDate
            ),
            TreatmentTimeCalculator.calendarText(treatment, today)
        )
    }

    // 19. Desvincular un tratamiento finalizado conserva estado, cierre e historial.
    @Test
    fun `desvinculacion de tratamiento finalizado conserva estado e historial`() {
        val finalized = activeTreatment().copy(
            estado = "Finalizado",
            fechaFin = "2026-03-11",
            finalizedAt = "2026-03-11",
            finalizedBy = "dueno",
            finalizationReason = "Objetivo cumplido",
            suspensions = listOf(
                TreatmentSuspension(fromDate = "2026-02-01", toDate = "2026-02-15")
            )
        )

        val detached = TreatmentPolicies.privatize(finalized)

        assertEquals("", detached.familyId)
        assertTrue(TreatmentPolicies.isFinalized(detached))
        assertEquals("2026-03-11", detached.fechaFin)
        assertEquals("Objetivo cumplido", detached.finalizationReason)
        assertEquals("dueno", detached.ownerId)
        assertEquals(1, detached.suspensions.size)
    }

    @Test
    fun `estado Completado detiene el reloj en completedDate y bloquea administraciones`() {
        val completed = activeTreatment().copy(
            estado = "Completado",
            fechaInicio = "2026-12-01",
            fechaFin = "2026-12-10",
            completedDate = "2026-12-10",
            completedTime = "20:00:00",
            completionTotalSessions = 10,
            completionCompletedSessions = 10,
            completionPercentage = 100,
            completionRecorded = true
        )
        val today = LocalDate.parse("2026-12-31")

        assertTrue(TreatmentPolicies.isFinalized(completed))
        assertTrue(TreatmentPolicies.isCompleted(completed))
        assertFalse(TreatmentPolicies.isActive(completed))
        assertFalse(TreatmentPolicies.canEdit(completed))
        assertFalse(TreatmentPolicies.canRegisterAdministrations(completed))
        assertEquals("1 semana y 2 días", TreatmentTimeCalculator.calendarText(completed, today))
    }
}
