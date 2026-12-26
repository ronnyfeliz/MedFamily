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
import java.time.LocalTime

class TreatmentComplianceCalculatorTest {

    private fun treatment(
        id: String = "t-1",
        familyId: String = "",
        start: String = "2026-12-10",
        end: String = "",
        estado: String = "Activo",
        archived: Boolean = false,
        deletedAt: Long? = null,
        finalizedAt: String = "",
        completedDate: String = "",
        completionRecorded: Boolean = false,
        completionTotalSessions: Int = 0,
        completionCompletedSessions: Int = 0,
        suspensions: List<TreatmentSuspension> = emptyList()
    ) = Treatment(
        treatmentId = id,
        familyId = familyId,
        nombre = "Tratamiento $id",
        patientName = "Juan Pérez",
        fechaInicio = start,
        fechaFin = end,
        estado = estado,
        archived = archived,
        deletedAt = deletedAt,
        finalizedAt = finalizedAt,
        completedDate = completedDate,
        completionRecorded = completionRecorded,
        completionTotalSessions = completionTotalSessions,
        completionCompletedSessions = completionCompletedSessions,
        suspensions = suspensions
    )

    private fun med(medId: String, treatId: String, archived: Boolean = false, deletedAt: Long? = null) =
        TreatmentMedication(
            medicationId = medId,
            treatmentId = treatId,
            nombre = "Med $medId",
            archived = archived,
            deletedAt = deletedAt
        )

    private fun schedule(
        schedId: String,
        medId: String,
        hora: String = "08:00",
        dias: List<String> = listOf("diario"),
        archived: Boolean = false
    ) = MedicationSchedule(
        scheduleId = schedId,
        medicationId = medId,
        horaProgramada = hora,
        diasSemana = dias,
        archived = archived
    )

    @Test
    fun `tratamiento programado sin ningun cumplimiento registrado retorna 0 por ciento evaluable`() {
        val t = treatment(start = "2026-12-14", end = "2026-12-18")
        val m = med("m1", "t-1")
        val s = schedule("s1", "m1", hora = "08:00")

        val result = TreatmentProgressCalculator.calculateCompliance(
            inputs = listOf(
                TreatmentComplianceInput(
                    treatment = t,
                    medications = listOf(m),
                    schedulesByMedication = mapOf("m1" to listOf(s))
                )
            ),
            today = LocalDate.parse("2026-12-16"),
            currentTime = LocalTime.of(10, 0)
        )

        assertEquals(TreatmentComplianceStatus.EVALUABLE, result.status)
        assertEquals(3, result.dueScheduledEvents) // 14, 15, 16 (08:00 <= 10:00)
        assertEquals(0, result.completedEvents)
        assertEquals(3, result.pendingDueEvents)
        assertEquals(0, result.percentage)
    }

    @Test
    fun `tratamiento con cumplimiento parcial calcula porcentaje exacto de eventos vencidos`() {
        val t = treatment(start = "2026-12-13", end = "2026-12-20")
        val m = med("m1", "t-1")
        val s = schedule("s1", "m1", hora = "08:00")
        val logs = listOf(
            MedicationLog("l1", "m1", "s1", "t-1", fecha = "2026-12-13", horaProgramada = "08:00", estado = "tomado"),
            MedicationLog("l2", "m1", "s1", "t-1", fecha = "2026-12-14", horaProgramada = "08:00", estado = "tomado"),
            MedicationLog("l3", "m1", "s1", "t-1", fecha = "2026-12-15", horaProgramada = "08:00", estado = "olvidado"),
            MedicationLog("l4", "m1", "s1", "t-1", fecha = "2026-12-16", horaProgramada = "08:00", estado = "tomado")
        )

        val result = TreatmentProgressCalculator.calculateCompliance(
            inputs = listOf(
                TreatmentComplianceInput(
                    treatment = t,
                    medications = listOf(m),
                    schedulesByMedication = mapOf("m1" to listOf(s)),
                    logs = logs
                )
            ),
            today = LocalDate.parse("2026-12-16"),
            currentTime = LocalTime.of(12, 0)
        )

        assertEquals(TreatmentComplianceStatus.EVALUABLE, result.status)
        assertEquals(4, result.dueScheduledEvents) // días 17..20 son futuros y NO cuentan
        assertEquals(3, result.completedEvents)
        assertEquals(1, result.omittedEvents)
        assertEquals(75, result.percentage)
    }

    @Test
    fun `todos los eventos vencidos completados da 100 por ciento sin penalizar por eventos futuros ni horas posteriores`() {
        val t = treatment(start = "2026-12-14", end = "2026-12-22")
        val m = med("m1", "t-1")
        val sAm = schedule("s1", "m1", hora = "08:00")
        val sPm = schedule("s2", "m1", hora = "20:00")
        val logs = listOf(
            MedicationLog("l1", "m1", "s1", "t-1", fecha = "2026-12-14", horaProgramada = "08:00", estado = "tomado"),
            MedicationLog("l2", "m1", "s2", "t-1", fecha = "2026-12-14", horaProgramada = "20:00", estado = "tomado"),
            MedicationLog("l3", "m1", "s1", "t-1", fecha = "2026-12-15", horaProgramada = "08:00", estado = "tomado"),
            MedicationLog("l4", "m1", "s2", "t-1", fecha = "2026-12-15", horaProgramada = "20:00", estado = "tomado"),
            MedicationLog("l5", "m1", "s1", "t-1", fecha = "2026-12-16", horaProgramada = "08:00", estado = "tomado"),
            // 20:00 de hoy aún no vence (currentTime = 12:00)
            MedicationLog("l6", "m1", "s2", "t-1", fecha = "2026-12-16", horaProgramada = "20:00", estado = "pendiente")
        )

        val result = TreatmentProgressCalculator.calculateCompliance(
            inputs = listOf(
                TreatmentComplianceInput(
                    treatment = t,
                    medications = listOf(m),
                    schedulesByMedication = mapOf("m1" to listOf(sAm, sPm)),
                    logs = logs
                )
            ),
            today = LocalDate.parse("2026-12-16"),
            currentTime = LocalTime.of(12, 0)
        )

        assertEquals(TreatmentComplianceStatus.EVALUABLE, result.status)
        assertEquals(5, result.dueScheduledEvents)
        assertEquals(5, result.completedEvents)
        assertEquals(0, result.pendingDueEvents)
        assertTrue(result.futureScheduledEvents >= 1)
        assertEquals(100, result.percentage)
    }

    @Test
    fun `tratamiento con fecha de inicio o unicas dosis futuras no muestra incumplimiento falso`() {
        val futureTreatment = treatment(id = "t-fut", start = "2026-12-18", end = "2026-12-25")
        val mFuture = med("mf", "t-fut")
        val sFuture = schedule("sf", "mf", hora = "09:00")

        val tonightOnlyTreatment = treatment(id = "t-tonight", start = "2026-12-16", end = "2026-12-16")
        val mTonight = med("mt", "t-tonight")
        val sTonight = schedule("st", "mt", hora = "21:00")

        val result = TreatmentProgressCalculator.calculateCompliance(
            inputs = listOf(
                TreatmentComplianceInput(
                    treatment = futureTreatment,
                    medications = listOf(mFuture),
                    schedulesByMedication = mapOf("mf" to listOf(sFuture))
                ),
                TreatmentComplianceInput(
                    treatment = tonightOnlyTreatment,
                    medications = listOf(mTonight),
                    schedulesByMedication = mapOf("mt" to listOf(sTonight)),
                    logs = listOf(
                        MedicationLog("lt", "mt", "st", "t-tonight", fecha = "2026-12-16", horaProgramada = "21:00", estado = "pendiente")
                    )
                )
            ),
            today = LocalDate.parse("2026-12-16"),
            currentTime = LocalTime.of(11, 30)
        )

        assertEquals(TreatmentComplianceStatus.NO_DUE_EVENTS_YET, result.status)
        assertEquals(0, result.dueScheduledEvents)
        assertTrue(result.futureScheduledEvents > 0)
        assertEquals(0, result.percentage)
    }

    @Test
    fun `varios tratamientos privados y familiares con distintas frecuencias calculan suma ponderada sin duplicar eventos`() {
        // Tratamiento 1 personal diario: 14, 15, 16 (3 vencidos, 2 tomados)
        val t1 = treatment(id = "t1", familyId = "", start = "2026-12-14", end = "2026-12-20")
        val m1 = med("m1", "t1")
        val s1 = schedule("s1", "m1", hora = "08:00", dias = listOf("diario"))
        // Mismo evento (2026-12-14 08:00) presente tanto en MedicationLog como en AdministrationLog -> NO se debe contar doble
        val logs1 = listOf(
            MedicationLog("l1", "m1", "s1", "t1", fecha = "2026-12-14", horaProgramada = "08:00", estado = "tomado"),
            MedicationLog("l2", "m1", "s1", "t1", fecha = "2026-12-15", horaProgramada = "08:00", estado = "tomado")
        )
        val adminLogs1 = listOf(
            AdministrationLog(
                logId = "al1",
                treatmentId = "t1",
                medicationId = "m1",
                scheduledDate = "2026-12-14",
                scheduledTime = "08:00",
                status = AdministrationStatus.TAKEN_AS_PRESCRIBED
            )
        )

        // Tratamiento 2 familiar lunes y miércoles (2026-12-14 lunes y 2026-12-16 miércoles): 2 vencidos, 1 completado
        val t2 = treatment(id = "t2", familyId = "fam-1", start = "2026-12-14", end = "")
        val m2 = med("m2", "t2")
        val s2 = schedule("s2", "m2", hora = "09:00", dias = listOf("lunes", "miércoles"))
        val logs2 = listOf(
            MedicationLog("l3", "m2", "s2", "t2", familyId = "fam-1", fecha = "2026-12-14", horaProgramada = "09:00", estado = "tomado")
        )

        val result = TreatmentProgressCalculator.calculateCompliance(
            inputs = listOf(
                TreatmentComplianceInput(t1, listOf(m1), mapOf("m1" to listOf(s1)), logs = logs1, adminLogs = adminLogs1),
                TreatmentComplianceInput(t2, listOf(m2), mapOf("m2" to listOf(s2)), logs = logs2)
            ),
            today = LocalDate.parse("2026-12-16"),
            currentTime = LocalTime.of(10, 0)
        )

        // Total vencidos = 3 + 2 = 5; Completados = 2 + 1 = 3 -> 3/5 = 60%
        assertEquals(TreatmentComplianceStatus.EVALUABLE, result.status)
        assertEquals(5, result.dueScheduledEvents)
        assertEquals(3, result.completedEvents)
        assertEquals(60, result.percentage)
        assertEquals(2, result.evaluableTreatmentsCount)
    }

    @Test
    fun `excluye tratamientos archivados o eliminados y medicamentos archivados`() {
        val archivedT = treatment(id = "t-arch", archived = true, start = "2026-12-10", end = "2026-12-16")
        val deletedT = treatment(id = "t-del", deletedAt = 123456L, start = "2026-12-10", end = "2026-12-16")
        val activeT = treatment(id = "t-act", start = "2026-12-15", end = "2026-12-16")
        val activeMed = med("m-ok", "t-act")
        val removedMed = med("m-rem", "t-act", archived = true, deletedAt = 999L)
        val sOk = schedule("s-ok", "m-ok", hora = "08:00")
        val sRemoved = schedule("s-rem", "m-rem", hora = "08:00")

        val result = TreatmentProgressCalculator.calculateCompliance(
            inputs = listOf(
                TreatmentComplianceInput(archivedT, listOf(med("ma", "t-arch")), mapOf("ma" to listOf(schedule("sa", "ma")))),
                TreatmentComplianceInput(deletedT, listOf(med("md", "t-del")), mapOf("md" to listOf(schedule("sd", "md")))),
                TreatmentComplianceInput(
                    treatment = activeT,
                    medications = listOf(activeMed, removedMed),
                    schedulesByMedication = mapOf("m-ok" to listOf(sOk), "m-rem" to listOf(sRemoved)),
                    logs = listOf(
                        MedicationLog("l1", "m-ok", "s-ok", "t-act", fecha = "2026-12-15", horaProgramada = "08:00", estado = "tomado"),
                        MedicationLog("l2", "m-ok", "s-ok", "t-act", fecha = "2026-12-16", horaProgramada = "08:00", estado = "tomado")
                    )
                )
            ),
            today = LocalDate.parse("2026-12-16"),
            currentTime = LocalTime.of(10, 0)
        )

        assertEquals(1, result.activeTreatmentsCount)
        assertEquals(2, result.dueScheduledEvents)
        assertEquals(2, result.completedEvents)
        assertEquals(100, result.percentage)
    }

    @Test
    fun `tratamientos finalizados y completados detienen su evaluacion en la fecha de cierre real`() {
        val finalized = treatment(
            id = "t-fin",
            start = "2026-12-10",
            end = "2026-12-20",
            estado = "Finalizado",
            finalizedAt = "2026-12-11"
        )
        val mFin = med("mf", "t-fin")
        val sFin = schedule("sf", "mf", hora = "08:00")
        val logsFin = listOf(
            MedicationLog("lf1", "mf", "sf", "t-fin", fecha = "2026-12-10", horaProgramada = "08:00", estado = "tomado"),
            MedicationLog("lf2", "mf", "sf", "t-fin", fecha = "2026-12-11", horaProgramada = "08:00", estado = "tomado")
        )

        val completed = treatment(
            id = "t-comp",
            start = "2026-12-10",
            end = "2026-12-11",
            estado = "Completado",
            completedDate = "2026-12-11",
            completionRecorded = true,
            completionTotalSessions = 2,
            completionCompletedSessions = 2
        )

        val result = TreatmentProgressCalculator.calculateCompliance(
            inputs = listOf(
                TreatmentComplianceInput(finalized, listOf(mFin), mapOf("mf" to listOf(sFin)), logs = logsFin),
                TreatmentComplianceInput(completed)
            ),
            today = LocalDate.parse("2026-12-16"),
            currentTime = LocalTime.of(10, 0)
        )

        // Finalizado aportó 2/2 (del 10 al 11 sin cobrar 12..16); Completado aportó 2/2 -> 4/4 = 100%
        assertEquals(TreatmentComplianceStatus.EVALUABLE, result.status)
        assertEquals(4, result.dueScheduledEvents)
        assertEquals(4, result.completedEvents)
        assertEquals(100, result.percentage)
    }

    @Test
    fun `tratamientos sin programacion y PRN se manejan sin division entre cero ni bajar porcentaje`() {
        val emptyTreatment = treatment(id = "t-empty", start = "2026-12-15")
        val prnTreatment = treatment(id = "t-prn", start = "2026-12-15").copy(tipoTratamiento = "Según necesidad (PRN)")
        val prnMed = med("mp", "t-prn")
        val prnPlan = AdministrationPlan(
            planId = "pp1",
            treatmentId = "t-prn",
            medicationId = "mp",
            effectiveFromDate = "2026-12-15",
            modality = DosingModality.PRN
        )

        val onlyUnscheduled = TreatmentProgressCalculator.calculateCompliance(
            inputs = listOf(
                TreatmentComplianceInput(emptyTreatment),
                TreatmentComplianceInput(
                    treatment = prnTreatment,
                    medications = listOf(prnMed),
                    plansByMedication = mapOf("mp" to listOf(prnPlan)),
                    logs = listOf(MedicationLog("lp", "mp", "", "t-prn", fecha = "2026-12-16", estado = "tomado"))
                )
            ),
            today = LocalDate.parse("2026-12-16"),
            currentTime = LocalTime.of(10, 0)
        )

        assertEquals(TreatmentComplianceStatus.NO_SCHEDULE_OR_PRN, onlyUnscheduled.status)
        assertEquals(0, onlyUnscheduled.dueScheduledEvents)
        assertEquals(0, onlyUnscheduled.percentage)
        assertEquals(1, onlyUnscheduled.prnAdministrationsCount)
        assertEquals(2, onlyUnscheduled.unscheduledOrPrnTreatmentsCount)
    }

    @Test
    fun `usuario sin tratamientos registrados retorna estado vacio NO_TREATMENTS`() {
        val result = TreatmentProgressCalculator.calculateCompliance(
            inputs = emptyList(),
            today = LocalDate.parse("2026-12-16"),
            currentTime = LocalTime.of(10, 0)
        )

        assertEquals(TreatmentComplianceStatus.NO_TREATMENTS, result.status)
        assertEquals(0, result.percentage)
        assertEquals(0, result.activeTreatmentsCount)
    }

    @Test
    fun `normaliza estados reales tomado, tomada, olvidado, no_tomado y fechas flexibles`() {
        assertTrue(TreatmentProgressCalculator.isCompletedEstado("tomado"))
        assertTrue(TreatmentProgressCalculator.isCompletedEstado("Tomada"))
        assertFalse(TreatmentProgressCalculator.isCompletedEstado("pendiente"))

        assertTrue(TreatmentProgressCalculator.isOmittedEstado("olvidado"))
        assertTrue(TreatmentProgressCalculator.isOmittedEstado("no_tomado"))
        assertTrue(TreatmentProgressCalculator.isOmittedEstado("omitida"))

        assertTrue(TreatmentProgressCalculator.isPendingEstado("pendiente"))
        assertFalse(TreatmentProgressCalculator.isPendingEstado("tomado"))

        // Plan calendario personalizado con formato mixto y límite 99% cuando falta 1 de 100+ o parcial
        val t = treatment(id = "t-cal", start = "14/12/2026")
        val m = med("mc", "t-cal")
        val plan = AdministrationPlan(
            planId = "p-cal",
            treatmentId = "t-cal",
            medicationId = "mc",
            effectiveFromDate = "2026-12-14",
            modality = DosingModality.CUSTOM_CALENDAR,
            customEntries = listOf(
                CustomCalendarEntry(entryId = "e1", date = "2026-12-14", time = "08:00", quantity = 1.0),
                CustomCalendarEntry(entryId = "e2", date = "2026-12-16", time = "09:00", quantity = 1.0),
                CustomCalendarEntry(entryId = "e3", date = "2026-12-20", time = "09:00", quantity = 1.0)
            )
        )
        val result = TreatmentProgressCalculator.calculateCompliance(
            inputs = listOf(
                TreatmentComplianceInput(
                    treatment = t,
                    medications = listOf(m),
                    plansByMedication = mapOf("mc" to listOf(plan)),
                    adminLogs = listOf(
                        AdministrationLog(
                            logId = "al1",
                            treatmentId = "t-cal",
                            medicationId = "mc",
                            scheduledDate = "2026-12-14",
                            scheduledTime = "08:00",
                            status = AdministrationStatus.TAKEN_DIFFERENT_DOSE
                        )
                    )
                )
            ),
            today = LocalDate.parse("2026-12-16"),
            currentTime = LocalTime.of(10, 0)
        )

        assertEquals(TreatmentComplianceStatus.EVALUABLE, result.status)
        assertEquals(2, result.dueScheduledEvents) // e1 y e2 vencidos; e3 es futuro
        assertEquals(1, result.completedEvents)
        assertEquals(50, result.percentage)
    }

    @Test
    fun `respeta periodos suspendidos y tope maximo 99 por ciento si falta al menos una toma`() {
        // Tratamiento de 200 días (100+100 días): 199 completadas y 1 vencida pendiente -> no debe redondear a 100%
        val start = LocalDate.parse("2026-06-01")
        val today = start.plusDays(199) // exactamente 200 días inclusive
        val tLong = treatment(id = "t-long", start = start.toString())
        val mLong = med("ml", "t-long")
        val sLong = schedule("sl", "ml", hora = "08:00")
        val logsLong = (0L..198L).map { offset ->
            val d = start.plusDays(offset).toString()
            MedicationLog("l-$offset", "ml", "sl", "t-long", fecha = d, horaProgramada = "08:00", estado = "tomado")
        }

        val partialHigh = TreatmentProgressCalculator.calculateCompliance(
            inputs = listOf(
                TreatmentComplianceInput(tLong, listOf(mLong), mapOf("ml" to listOf(sLong)), logs = logsLong)
            ),
            today = today,
            currentTime = LocalTime.of(10, 0)
        )
        assertEquals(200, partialHigh.dueScheduledEvents)
        assertEquals(199, partialHigh.completedEvents)
        assertEquals(99, partialHigh.percentage)

        // Tratamiento suspendido hoy: los días en suspensión no generan incumplimiento
        val suspendedT = treatment(
            id = "t-susp",
            start = "2026-12-14",
            estado = "Suspendido",
            suspensions = listOf(TreatmentSuspension(fromDate = "2026-12-15", indefinite = true))
        )
        val ms = med("ms", "t-susp")
        val ss = schedule("ss", "ms", hora = "08:00")
        val suspendedResult = TreatmentProgressCalculator.calculateCompliance(
            inputs = listOf(
                TreatmentComplianceInput(
                    suspendedT,
                    listOf(ms),
                    mapOf("ms" to listOf(ss)),
                    logs = listOf(
                        MedicationLog("ls1", "ms", "ss", "t-susp", fecha = "2026-12-14", horaProgramada = "08:00", estado = "tomado")
                    )
                )
            ),
            today = LocalDate.parse("2026-12-16"),
            currentTime = LocalTime.of(12, 0)
        )
        assertEquals(1, suspendedResult.dueScheduledEvents)
        assertEquals(1, suspendedResult.completedEvents)
        assertEquals(100, suspendedResult.percentage)
    }
}
