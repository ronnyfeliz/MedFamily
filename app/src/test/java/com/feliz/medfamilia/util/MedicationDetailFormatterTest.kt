package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.CustomCalendarEntry
import com.feliz.medfamilia.data.model.DosePhase
import com.feliz.medfamilia.data.model.DoseUnit
import com.feliz.medfamilia.data.model.DosingModality
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.PrnConfig
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MedicationDetailFormatterTest {

    @Test
    fun `fromTreatmentMedication includes schedule window, dose, duration and extras`() {
        val treatment = Treatment(
            treatmentId = "treat-1",
            nombre = "Parkinson",
            description = "Control matutino y de mediodía",
            notas = "Tomar después del almuerzo",
            patientName = "Juan Pérez",
            responsibleProfessional = "Dra. Gómez",
            fechaInicio = "2026-12-01",
            fechaFin = "2026-12-15",
            estado = "Activo"
        )
        val med = TreatmentMedication(
            medicationId = "35b6d1f4",
            treatmentId = "treat-1",
            nombre = "Vitamina B12",
            tipo = "pastilla",
            dosis = 500.0,
            frecuencia = "Diario",
            cantidadPorToma = 1.5,
            stockActual = 24.0,
            stockMinimo = 5.0
        )
        val schedules = listOf(
            MedicationSchedule(
                scheduleId = "sched-1",
                medicationId = "35b6d1f4",
                horaProgramada = "12:00",
                ventanaInicio = "12:00",
                ventanaFin = "14:00",
                dosis = 1.5,
                diasSemana = listOf("diario")
            ),
            MedicationSchedule(
                scheduleId = "sched-archived",
                medicationId = "35b6d1f4",
                horaProgramada = "22:00",
                archived = true
            )
        )
        val log = MedicationLog(
            logId = "log-1",
            medicationId = "35b6d1f4",
            fecha = "2026-12-12",
            horaProgramada = "12:00",
            ventanaFin = "14:00",
            horaReal = "12:15",
            estado = "tomado"
        )

        val info = MedicationDetailFormatter.fromTreatmentMedication(
            medicationId = "35b6d1f4",
            treatment = treatment,
            medication = med,
            schedules = schedules,
            log = log
        )

        assertEquals("Vitamina B12", info.medicationName)
        assertEquals("pastilla", info.medicationTipo)
        assertTrue(info.dosisYCantidad.contains("1.5"))
        assertTrue(info.dosisYCantidad.contains("500"))
        assertEquals(1, info.horariosProgramados.size)
        assertEquals("12:00 PM – 2:00 PM", info.horariosProgramados.first())
        assertEquals("Diario", info.frecuencia)
        assertNotNull(info.duracionTratamiento)
        assertTrue(info.duracionTratamiento!!.contains("1 dic 2026"))
        assertTrue(info.duracionTratamiento!!.contains("15 dic 2026"))
        assertTrue(info.indicaciones.contains("Control matutino y de mediodía"))
        assertTrue(info.indicaciones.contains("Notas: Tomar después del almuerzo"))
        val extraMap = info.detallesAdicionales.toMap()
        assertEquals("Juan Pérez", extraMap["Paciente"])
        assertEquals("Dra. Gómez", extraMap["Profesional responsable"])
        assertTrue(extraMap["Inventario disponible"]!!.contains("24 unidades"))
    }

    @Test
    fun `fromTreatmentMedication formats progressive phased plan details`() {
        val treatment = Treatment(treatmentId = "t2", nombre = "Terapia escalonada")
        val med = TreatmentMedication(medicationId = "m2", nombre = "Prednisona", tipo = "pastilla")
        val plan = AdministrationPlan(
            planId = "p1",
            medicationId = "m2",
            version = 2,
            modality = DosingModality.PROGRESSIVE,
            unit = DoseUnit.TABLETS,
            phases = listOf(
                DosePhase(
                    phaseId = "ph1",
                    name = "Semana 1",
                    startDate = "2026-12-01",
                    endDate = "2026-12-07",
                    quantity = 3.0,
                    unit = DoseUnit.TABLETS,
                    schedules = listOf("08:00")
                ),
                DosePhase(
                    phaseId = "ph2",
                    name = "Semana 2",
                    startDate = "2026-12-08",
                    endDate = "2026-12-14",
                    quantity = 2.0,
                    unit = DoseUnit.TABLETS,
                    schedules = listOf("08:00", "20:00")
                )
            )
        )

        val info = MedicationDetailFormatter.fromTreatmentMedication(
            medicationId = "m2",
            treatment = treatment,
            medication = med,
            plans = listOf(plan)
        )

        assertTrue(info.dosisYCantidad.contains("Semana 1: 3 pastillas"))
        assertTrue(info.dosisYCantidad.contains("Semana 2: 2 pastillas"))
        assertEquals(2, info.horariosProgramados.size)
        assertTrue(info.horariosProgramados[0].contains("8:00 AM"))
        assertTrue(info.horariosProgramados[1].contains("8:00 AM, 8:00 PM"))
        assertEquals("Dosis progresiva", info.frecuencia)
        assertNull(info.duracionTratamiento)
    }

    @Test
    fun `fromTreatmentMedication formats PRN indication and limits without fixed schedules`() {
        val treatment = Treatment(treatmentId = "t3", nombre = "Manejo del dolor", estado = "Activo")
        val med = TreatmentMedication(medicationId = "m3", nombre = "Ibuprofeno", tipo = "capsula")
        val plan = AdministrationPlan(
            planId = "p-prn",
            medicationId = "m3",
            modality = DosingModality.PRN,
            unit = DoseUnit.CAPSULES,
            defaultQuantity = 1.0,
            prnConfig = PrnConfig(
                minIntervalMinutes = 360,
                maxDailyQuantity = 3.0,
                indication = "Tomar solo si hay dolor o fiebre"
            )
        )

        val info = MedicationDetailFormatter.fromTreatmentMedication(
            medicationId = "m3",
            treatment = treatment,
            medication = med,
            plans = listOf(plan)
        )

        assertEquals("Según necesidad (PRN)", info.frecuencia)
        assertEquals(listOf("Bajo demanda (solo cuando sea necesario)"), info.horariosProgramados)
        assertTrue(info.indicaciones.any { it.contains("Tomar solo si hay dolor o fiebre") })
        assertTrue(info.indicaciones.any { it.contains("6 h") })
        assertTrue(info.indicaciones.any { it.contains("3") })
    }

    @Test
    fun `fromTreatmentMedication formats custom calendar entries and isolates per medication`() {
        val treatment = Treatment(treatmentId = "t4", nombre = "Esquema especial")
        val medA = TreatmentMedication(medicationId = "med-a", nombre = "Medicamento A", tipo = "ml")
        val planA = AdministrationPlan(
            planId = "p-custom",
            medicationId = "med-a",
            modality = DosingModality.CUSTOM_CALENDAR,
            unit = DoseUnit.ML,
            customEntries = listOf(
                CustomCalendarEntry(
                    entryId = "e1",
                    date = "2026-12-10",
                    time = "09:00",
                    quantity = 5.0,
                    unit = DoseUnit.ML,
                    notes = "Con abundante agua"
                ),
                CustomCalendarEntry(
                    entryId = "e2",
                    date = "2026-12-12",
                    time = "18:30",
                    quantity = 2.5,
                    unit = DoseUnit.ML
                )
            )
        )

        val infoA = MedicationDetailFormatter.fromTreatmentMedication(
            medicationId = "med-a",
            treatment = treatment,
            medication = medA,
            plans = listOf(planA)
        )
        val infoB = MedicationDetailFormatter.fromTreatmentMedication(
            medicationId = "med-b",
            treatment = treatment,
            medication = TreatmentMedication(medicationId = "med-b", nombre = "Medicamento B", tipo = "gota", cantidadPorToma = 4.0),
            schedules = emptyList(),
            plans = emptyList()
        )

        assertTrue(infoA.dosisYCantidad.contains("2.5 a 5"))
        assertEquals(2, infoA.horariosProgramados.size)
        assertTrue(infoA.indicaciones.contains("Con abundante agua"))
        assertEquals("Medicamento B", infoB.medicationName)
        assertFalse(infoB.indicaciones.contains("Con abundante agua"))
        assertTrue(infoB.horariosProgramados.isEmpty())
    }

    @Test
    fun `fromStandaloneMedication omits treatment duration and formats schedules cleanly`() {
        val med = Medication(
            medicationId = "home-1",
            nombre = "Loratadina",
            tipo = "pastilla",
            stockCantidad = 10.0,
            stockMinimo = 3.0
        )
        val schedules = listOf(
            MedicationSchedule(
                scheduleId = "s1",
                medicationId = "home-1",
                horaProgramada = "08:00",
                dosis = 1.0,
                diasSemana = listOf("lunes", "miércoles", "viernes")
            )
        )

        val info = MedicationDetailFormatter.fromStandaloneMedication(
            medicationId = "home-1",
            medication = med,
            schedules = schedules,
            patientName = "Ana"
        )

        assertEquals("Loratadina", info.medicationName)
        assertNull(info.duracionTratamiento)
        assertEquals(listOf("8:00 AM (Lunes, Miércoles, Viernes)"), info.horariosProgramados)
        assertEquals("Lunes, Miércoles, Viernes", info.frecuencia)
        assertEquals("Ana", info.detallesAdicionales.toMap()["Paciente"])
    }

    @Test
    fun `fromTreatmentMedication calculates effective time discounting suspensions and exposes history with reversions`() {
        val treatment = Treatment(
            treatmentId = "tr-susp",
            nombre = "Rehabilitación",
            patientName = "Carlos",
            fechaInicio = "2026-01-01",
            fechaFin = "2026-01-31",
            estado = "Suspendido",
            suspensions = listOf(
                com.feliz.medfamilia.data.model.TreatmentSuspension(
                    fromDate = "2026-01-10",
                    toDate = "2026-01-15",
                    indefinite = false,
                    reason = "Viaje médico"
                )
            )
        )
        val med = TreatmentMedication(
            medicationId = "med-arch",
            treatmentId = "tr-susp",
            nombre = "Enalapril",
            tipo = "pastilla",
            dosis = 10.0,
            archived = true
        )
        val histLogs = listOf(
            MedicationLog(
                logId = "l1",
                treatmentId = "tr-susp",
                medicationId = "med-arch",
                fecha = "2026-01-05",
                horaProgramada = "08:00",
                horaReal = "08:05",
                estado = "tomado",
                userId = "uid_abc12345678901234567"
            ),
            MedicationLog(
                logId = "l2",
                treatmentId = "tr-susp",
                medicationId = "med-arch",
                fecha = "2026-01-06",
                horaProgramada = "08:00",
                estado = "olvidado",
                razon = "No disponible",
                userId = "uid_abc12345678901234567"
            )
        )
        val revMovements = listOf(
            com.feliz.medfamilia.data.model.StockMovement(
                movementId = "mv1",
                treatmentId = "tr-susp",
                medicationId = "med-arch",
                fecha = "2026-01-06",
                hora = "09:10",
                accion = "reversion",
                estadoAnterior = "tomado",
                estadoNuevo = "pendiente",
                observaciones = "Error al marcar",
                userId = "uid_abc12345678901234567"
            )
        )
        val info = MedicationDetailFormatter.fromTreatmentMedication(
            medicationId = "med-arch",
            treatment = treatment,
            medication = med,
            historyLogs = histLogs,
            stockMovements = revMovements,
            userNames = mapOf("uid_abc12345678901234567" to "Ronny Feliz"),
            canViewHistory = true,
            today = java.time.LocalDate.of(2026, 1, 21)
        )
        assertTrue(info.isArchivedOrDeleted)
        assertEquals("Archivado", info.statusBadge)
        assertEquals("5 días", info.treatmentSummary?.tiempoSuspension)
        assertEquals("2 semanas y 1 día", info.treatmentSummary?.tiempoEfectivo)
        assertEquals(3, info.administrationHistory.size)
        assertTrue(info.administrationHistory.any { it.isReversion && it.estadoAnterior == "tomado" && it.estadoNuevo == "pendiente" })
        assertTrue(info.administrationHistory.all { !it.responsable.contains("uid_abc") })
        assertTrue(info.administrationHistory.any { it.responsable == "Ronny Feliz" })
    }

    @Test
    fun `fromTreatmentMedication hides history when user lacks permission`() {
        val treatment = Treatment(treatmentId = "t-perm", nombre = "Control", estado = "Activo")
        val med = TreatmentMedication(medicationId = "m-perm", nombre = "Losartán", tipo = "pastilla")
        val log = MedicationLog(logId = "l-secret", medicationId = "m-perm", fecha = "2026-05-01", estado = "tomado")
        val info = MedicationDetailFormatter.fromTreatmentMedication(
            medicationId = "m-perm",
            treatment = treatment,
            medication = med,
            historyLogs = listOf(log),
            canViewHistory = false
        )
        assertTrue(info.isHistoryRestricted)
        assertTrue(info.administrationHistory.isEmpty())
    }
}
