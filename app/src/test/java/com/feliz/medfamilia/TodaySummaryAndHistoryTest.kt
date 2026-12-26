package com.feliz.medfamilia

import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.TreatmentComplianceInput
import com.feliz.medfamilia.util.TreatmentComplianceStatus
import com.feliz.medfamilia.util.TreatmentProgressCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TodaySummaryAndHistoryTest {

    @Test
    fun calculateTodayComplianceExcludesHistoricalUnloggedDays() {
        val today = LocalDate.of(2026, 12, 23)
        val treatment = Treatment(
            treatmentId = "t1",
            nombre = "Tratamiento Largo",
            fechaInicio = "2024-01-01", // casi 3 años atrás
            estado = "Activo"
        )
        val med = TreatmentMedication(
            medicationId = "m1",
            treatmentId = "t1",
            nombre = "Vitamina D"
        )
        val schedule = MedicationSchedule(
            scheduleId = "s1",
            medicationId = "m1",
            horaProgramada = "08:00",
            diasSemana = listOf("diario")
        )
        val schedule2 = MedicationSchedule(
            scheduleId = "s2",
            medicationId = "m1",
            horaProgramada = "20:00",
            diasSemana = listOf("diario")
        )
        val todayTaken = MedicationLog(
            logId = "l1",
            treatmentId = "t1",
            medicationId = "m1",
            fecha = today.toString(),
            horaProgramada = "08:00",
            horaReal = "08:15",
            estado = "tomado"
        )

        val input = TreatmentComplianceInput(
            treatment = treatment,
            medications = listOf(med),
            schedulesByMedication = mapOf("m1" to listOf(schedule, schedule2)),
            logs = listOf(todayTaken)
        )

        val historical = TreatmentProgressCalculator.calculateCompliance(
            inputs = listOf(input),
            today = today,
            currentTime = LocalTime.of(14, 0)
        )
        val todayOnly = TreatmentProgressCalculator.calculateTodayCompliance(
            inputs = listOf(input),
            today = today,
            currentTime = LocalTime.of(14, 0)
        )

        // El cálculo histórico sí acumula más de 1000 días; hoy solo cuenta las 2 tomas de hoy.
        assertTrue(historical.dueScheduledEvents > 500)
        assertEquals(TreatmentComplianceStatus.EVALUABLE, todayOnly.status)
        assertEquals(1, todayOnly.completedEvents)
        assertEquals(1, todayOnly.dueScheduledEvents) // solo la de 08:00 ha vencido a las 14:00
        assertEquals(0, todayOnly.pendingDueEvents)
        assertEquals(1, todayOnly.futureScheduledEvents) // 20:00 es futura hoy
        assertEquals(100, todayOnly.percentage)
    }

    @Test
    fun formatShortDateDisplayOmitsCurrentYearAndShowsMonth() {
        val today = LocalDate.of(2026, 12, 23)
        assertEquals("9 dic", DateTimeUtils.formatShortDateDisplay("2026-12-09", today))
        assertEquals("9 dic 2025", DateTimeUtils.formatShortDateDisplay("2025-12-09", today))
    }
}
