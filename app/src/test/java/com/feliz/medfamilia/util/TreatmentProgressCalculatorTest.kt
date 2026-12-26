package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AdministrationLog
import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.AdministrationStatus
import com.feliz.medfamilia.data.model.CustomCalendarEntry
import com.feliz.medfamilia.data.model.DosingModality
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.model.TreatmentSuspension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TreatmentProgressCalculatorTest {

    private fun baseTreatment(
        start: String = "2026-12-10",
        end: String = "2026-12-13",
        estado: String = "Activo"
    ) = Treatment(
        treatmentId = "t-1",
        nombre = "Antibiótico",
        patientName = "Juan Pérez",
        fechaInicio = start,
        fechaFin = end,
        estado = estado
    )

    private fun dailyMed(medId: String = "m-1") = TreatmentMedication(
        medicationId = medId,
        treatmentId = "t-1",
        nombre = "Amoxicilina"
    )

    private fun dailySchedule(schedId: String = "s-1", medId: String = "m-1", hora: String = "08:00") =
        MedicationSchedule(
            scheduleId = schedId,
            medicationId = medId,
            horaProgramada = hora,
            diasSemana = listOf("diario")
        )

    @Test
    fun `calcula 75 por ciento cuando hay 3 de 4 sesiones completadas y 1 pendiente`() {
        val t = baseTreatment(start = "2026-12-10", end = "2026-12-13")
        val med = dailyMed()
        val sched = dailySchedule()
        val logs = listOf("2026-12-10", "2026-12-11", "2026-12-12").map { date ->
            MedicationLog(
                logId = "m-1_s-1_$date",
                medicationId = "m-1",
                scheduleId = "s-1",
                treatmentId = "t-1",
                fecha = date,
                horaProgramada = "08:00",
                estado = "tomado"
            )
        }

        val progress = TreatmentProgressCalculator.calculate(
            treatment = t,
            medications = listOf(med),
            schedulesByMedication = mapOf("m-1" to listOf(sched)),
            logs = logs,
            today = LocalDate.parse("2026-12-13")
        )

        assertEquals(4, progress.totalSessions)
        assertEquals(3, progress.completedSessions)
        assertEquals(1, progress.pendingSessions)
        assertEquals(75, progress.percentage)
        assertFalse(progress.hasReached100Percent)
    }

    @Test
    fun `detecta 100 por ciento y elegibilidad de completado cuando todas las sesiones fueron tomadas`() {
        val t = baseTreatment(start = "2026-12-10", end = "2026-12-13")
        val med = dailyMed()
        val sched = dailySchedule()
        val logs = listOf("2026-12-10", "2026-12-11", "2026-12-12", "2026-12-13").map { date ->
            MedicationLog(
                logId = "m-1_s-1_$date",
                medicationId = "m-1",
                scheduleId = "s-1",
                treatmentId = "t-1",
                fecha = date,
                horaProgramada = "08:00",
                estado = "tomado"
            )
        }

        val progress = TreatmentProgressCalculator.calculate(
            treatment = t,
            medications = listOf(med),
            schedulesByMedication = mapOf("m-1" to listOf(sched)),
            logs = logs,
            today = LocalDate.parse("2026-12-13")
        )

        assertEquals(4, progress.totalSessions)
        assertEquals(4, progress.completedSessions)
        assertEquals(0, progress.pendingSessions)
        assertEquals(100, progress.percentage)
        assertTrue(progress.hasReached100Percent)
        assertEquals("4 días", progress.durationText)
    }

    @Test
    fun `no completa al 100 por ciento si una sesion fue omitida aunque no haya pendientes`() {
        val t = baseTreatment(start = "2026-12-10", end = "2026-12-11")
        val med = dailyMed()
        val sched = dailySchedule()
        val logs = listOf(
            MedicationLog(
                logId = "m-1_s-1_2026-12-10",
                medicationId = "m-1",
                scheduleId = "s-1",
                treatmentId = "t-1",
                fecha = "2026-12-10",
                horaProgramada = "08:00",
                estado = "tomado"
            ),
            MedicationLog(
                logId = "m-1_s-1_2026-12-11",
                medicationId = "m-1",
                scheduleId = "s-1",
                treatmentId = "t-1",
                fecha = "2026-12-11",
                horaProgramada = "08:00",
                estado = "olvidado"
            )
        )

        val progress = TreatmentProgressCalculator.calculate(
            treatment = t,
            medications = listOf(med),
            schedulesByMedication = mapOf("m-1" to listOf(sched)),
            logs = logs,
            today = LocalDate.parse("2026-12-11")
        )

        assertEquals(2, progress.totalSessions)
        assertEquals(1, progress.completedSessions)
        assertEquals(1, progress.omittedSessions)
        assertEquals(0, progress.pendingSessions)
        assertEquals(50, progress.percentage)
        assertFalse(progress.hasReached100Percent)
    }

    @Test
    fun `tratamiento continuo sin fechaFin no se marca completado automaticamente`() {
        val t = baseTreatment(start = "2026-12-14", end = "")
        val med = dailyMed()
        val sched = dailySchedule()
        val logs = listOf(
            MedicationLog(
                logId = "m-1_s-1_2026-12-14",
                medicationId = "m-1",
                scheduleId = "s-1",
                treatmentId = "t-1",
                fecha = "2026-12-14",
                horaProgramada = "08:00",
                estado = "tomado"
            )
        )

        val progress = TreatmentProgressCalculator.calculate(
            treatment = t,
            medications = listOf(med),
            schedulesByMedication = mapOf("m-1" to listOf(sched)),
            logs = logs,
            today = LocalDate.parse("2026-12-14")
        )

        assertFalse(progress.isBoundedPlan)
        assertEquals(100, progress.percentage)
        assertFalse(progress.hasReached100Percent)
    }

    @Test
    fun `excluye dias suspendidos y normaliza acentos en dias de semana`() {
        // 2026-12-07 es lunes, 09 miercoles, 11 viernes
        val t = baseTreatment(start = "2026-12-07", end = "2026-12-11").copy(
            suspensions = listOf(TreatmentSuspension(fromDate = "2026-12-09", toDate = "2026-12-09"))
        )
        val med = dailyMed()
        val sched = MedicationSchedule(
            scheduleId = "s-1",
            medicationId = "m-1",
            horaProgramada = "8:00",
            diasSemana = listOf("lunes", "miércoles", "viernes")
        )
        val logs = listOf("2026-12-07", "2026-12-11").map { date ->
            MedicationLog(
                logId = "m-1_s-1_$date",
                medicationId = "m-1",
                scheduleId = "s-1",
                treatmentId = "t-1",
                fecha = date,
                horaProgramada = "08:00",
                estado = "tomado"
            )
        }

        val progress = TreatmentProgressCalculator.calculate(
            treatment = t,
            medications = listOf(med),
            schedulesByMedication = mapOf("m-1" to listOf(sched)),
            logs = logs,
            today = LocalDate.parse("2026-12-11")
        )

        assertEquals(2, progress.totalSessions)
        assertEquals(2, progress.completedSessions)
        assertEquals(100, progress.percentage)
        assertTrue(progress.hasReached100Percent)
    }

    @Test
    fun `plan calendario personalizado calcula sesiones finitas reales`() {
        val t = baseTreatment(start = "2026-12-10", end = "")
        val med = dailyMed()
        val plan = AdministrationPlan(
            planId = "p-1",
            treatmentId = "t-1",
            medicationId = "m-1",
            effectiveFromDate = "2026-12-10",
            modality = DosingModality.CUSTOM_CALENDAR,
            customEntries = listOf(
                CustomCalendarEntry(entryId = "e1", date = "2026-12-10", time = "08:00", quantity = 1.0),
                CustomCalendarEntry(entryId = "e2", date = "2026-12-12", time = "20:00", quantity = 1.0)
            )
        )
        val adminLogs = listOf(
            AdministrationLog(
                logId = "al-1",
                treatmentId = "t-1",
                medicationId = "m-1",
                scheduledDate = "2026-12-10",
                scheduledTime = "08:00",
                status = AdministrationStatus.TAKEN_AS_PRESCRIBED
            )
        )

        val progress = TreatmentProgressCalculator.calculate(
            treatment = t,
            medications = listOf(med),
            plansByMedication = mapOf("m-1" to listOf(plan)),
            adminLogs = adminLogs,
            today = LocalDate.parse("2026-12-12")
        )

        assertTrue(progress.isBoundedPlan)
        assertEquals(2, progress.totalSessions)
        assertEquals(1, progress.completedSessions)
        assertEquals(1, progress.pendingSessions)
        assertEquals(50, progress.percentage)
        assertFalse(progress.hasReached100Percent)
    }

    @Test
    fun `tratamiento ya completado no vuelve a disparar evento de completado`() {
        val t = baseTreatment().copy(
            estado = "Completado",
            completionRecorded = true,
            completionTotalSessions = 4,
            completionCompletedSessions = 4,
            completionPercentage = 100,
            completedDate = "2026-12-13",
            completedTime = "20:05:12"
        )

        val progress = TreatmentProgressCalculator.calculate(treatment = t)

        assertTrue(progress.isAlreadyCompleted)
        assertEquals(100, progress.percentage)
        assertEquals(4, progress.totalSessions)
        assertEquals(4, progress.completedSessions)
        assertEquals(0, progress.pendingSessions)
        assertFalse(progress.hasReached100Percent)
    }

    @Test
    fun `tratamiento sin sesiones programadas retorna 0 por ciento y no completa`() {
        val t = baseTreatment(start = "2026-12-14", end = "2026-12-14")
        val progress = TreatmentProgressCalculator.calculate(treatment = t)

        assertEquals(0, progress.totalSessions)
        assertEquals(0, progress.percentage)
        assertFalse(progress.hasReached100Percent)
    }

    @Test
    fun `progreso del dia de hoy se calcula independiente del progreso global del tratamiento`() {
        // Tratamiento de 4 dias con 2 dosis diarias = 8 sesiones totales
        val t = baseTreatment(start = "2026-12-10", end = "2026-12-13")
        val med = dailyMed()
        val sMorning = dailySchedule(schedId = "s-am", hora = "08:00")
        val sNight = dailySchedule(schedId = "s-pm", hora = "20:00")
        val logs = listOf(
            // Dia 1 (2026-12-10): ambas tomadas
            MedicationLog("l1", "m-1", "s-am", "t-1", fecha = "2026-12-10", horaProgramada = "08:00", estado = "tomado"),
            MedicationLog("l2", "m-1", "s-pm", "t-1", fecha = "2026-12-10", horaProgramada = "20:00", estado = "tomado"),
            // Hoy (2026-12-11): 1 de 2 tomadas
            MedicationLog("l3", "m-1", "s-am", "t-1", fecha = "2026-12-11", horaProgramada = "08:00", estado = "tomado"),
            MedicationLog("l4", "m-1", "s-pm", "t-1", fecha = "2026-12-11", horaProgramada = "20:00", estado = "pendiente")
        )

        val partialToday = TreatmentProgressCalculator.calculate(
            treatment = t,
            medications = listOf(med),
            schedulesByMedication = mapOf("m-1" to listOf(sMorning, sNight)),
            logs = logs,
            today = LocalDate.parse("2026-12-11")
        )

        // Global: 3 de 8 = 37%
        assertEquals(8, partialToday.totalSessions)
        assertEquals(3, partialToday.completedSessions)
        assertEquals(37, partialToday.percentage)
        // Hoy: 1 de 2 = 50% (totalmente independiente del 37% global)
        assertEquals(2, partialToday.todayTotalSessions)
        assertEquals(1, partialToday.todayCompletedSessions)
        assertEquals(1, partialToday.todayPendingSessions)
        assertEquals(50, partialToday.todayPercentage)

        // Al completar la segunda toma de hoy -> hoy alcanza 100%, global pasa a 4/8 = 50%
        val completedTodayLogs = logs.map {
            if (it.logId == "l4") it.copy(estado = "tomado") else it
        }
        val fullToday = TreatmentProgressCalculator.calculate(
            treatment = t,
            medications = listOf(med),
            schedulesByMedication = mapOf("m-1" to listOf(sMorning, sNight)),
            logs = completedTodayLogs,
            today = LocalDate.parse("2026-12-11")
        )
        assertEquals(50, fullToday.percentage)
        assertEquals(2, fullToday.todayTotalSessions)
        assertEquals(2, fullToday.todayCompletedSessions)
        assertEquals(0, fullToday.todayPendingSessions)
        assertEquals(100, fullToday.todayPercentage)
    }

    @Test
    fun `progreso de hoy marca suspendido cuando la jornada actual esta pausada`() {
        val t = baseTreatment(start = "2026-12-10", end = "2026-12-15").copy(
            suspensions = listOf(TreatmentSuspension(fromDate = "2026-12-12", toDate = "2026-12-12"))
        )
        val med = dailyMed()
        val sMorning = dailySchedule(schedId = "s-am", hora = "08:00")

        val progress = TreatmentProgressCalculator.calculate(
            treatment = t,
            medications = listOf(med),
            schedulesByMedication = mapOf("m-1" to listOf(sMorning)),
            today = LocalDate.parse("2026-12-12")
        )

        assertTrue(progress.isTodaySuspended)
        assertEquals(0, progress.todayTotalSessions)
        assertEquals(0, progress.todayPercentage)
    }

    @Test
    fun `tratamiento completado el dia de hoy conserva 100 por ciento en progreso total y del dia`() {
        val t = baseTreatment(start = "2026-12-10", end = "2026-12-13").copy(
            estado = "Completado",
            completionRecorded = true,
            completionTotalSessions = 4,
            completionCompletedSessions = 4,
            completionPercentage = 100,
            completedDate = "2026-12-13"
        )
        val med = dailyMed()
        val sched = dailySchedule()
        val logs = listOf(
            MedicationLog("l1", "m-1", "s-1", "t-1", fecha = "2026-12-13", horaProgramada = "08:00", estado = "tomado")
        )

        val progressToday = TreatmentProgressCalculator.calculate(
            treatment = t,
            medications = listOf(med),
            schedulesByMedication = mapOf("m-1" to listOf(sched)),
            logs = logs,
            today = LocalDate.parse("2026-12-13")
        )
        assertEquals(100, progressToday.percentage)
        assertEquals(1, progressToday.todayTotalSessions)
        assertEquals(1, progressToday.todayCompletedSessions)
        assertEquals(100, progressToday.todayPercentage)

        val progressLater = TreatmentProgressCalculator.calculate(
            treatment = t,
            medications = listOf(med),
            schedulesByMedication = mapOf("m-1" to listOf(sched)),
            logs = logs,
            today = LocalDate.parse("2026-12-14")
        )
        assertEquals(100, progressLater.percentage)
        assertEquals(0, progressLater.todayTotalSessions)
        assertEquals(0, progressLater.todayPercentage)
    }
}
