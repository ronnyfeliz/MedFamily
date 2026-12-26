package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.TreatmentMedication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MedicationFormSpecTest {

    @Test
    fun `presentations adapt default units and routes without mixing forms`() {
        assertEquals("unidad", MedicationFormSpec.profileFor("tableta").defaultDoseUnit)
        assertEquals("cápsula", MedicationFormSpec.profileFor("capsula").defaultDoseUnit)
        assertEquals("gotas", MedicationFormSpec.profileFor("gotas").defaultDoseUnit)
        assertEquals("ml", MedicationFormSpec.profileFor("jarabe").defaultDoseUnit)
        assertEquals("aplicación", MedicationFormSpec.profileFor("crema").defaultDoseUnit)
        assertEquals("aplicación", MedicationFormSpec.profileFor("pomada").defaultDoseUnit)
        assertEquals("inhalación", MedicationFormSpec.profileFor("inhalador").defaultDoseUnit)
        assertEquals("inhalación", MedicationFormSpec.profileFor("aerosol").defaultDoseUnit)
        assertEquals("pulverización", MedicationFormSpec.profileFor("spray").defaultDoseUnit)
        assertEquals("ml", MedicationFormSpec.profileFor("inyeccion").defaultDoseUnit)
        assertTrue(MedicationFormSpec.profileFor("inyeccion").doseUnitOptions.contains("UI"))
        assertTrue(MedicationFormSpec.profileFor("crema").supportsFreeInstructionAmount)
    }

    @Test
    fun `decimal parsing and formatting preserve exact prescribed fractions`() {
        assertEquals(0.5, MedicationFormSpec.parseDecimal("0.5")!!, 1e-9)
        assertEquals(2.5, MedicationFormSpec.parseDecimal("2,5")!!, 1e-9)
        assertEquals(1.25, MedicationFormSpec.parseDecimal(" 1.25 ")!!, 1e-9)
        assertNull(MedicationFormSpec.parseDecimal("   "))

        assertEquals("2", MedicationFormSpec.formatQuantity(2.0))
        assertEquals("0.5", MedicationFormSpec.formatQuantity(0.5))
        assertEquals("1.25", MedicationFormSpec.formatQuantity(1.25))
        assertEquals("10 ml", MedicationFormSpec.formatStockWithUnit(10.0, "ml", "jarabe"))
        assertEquals("1 tableta", MedicationFormSpec.formatStockWithUnit(1.0, "tableta", "tableta"))
        assertEquals("5 tabletas", MedicationFormSpec.formatStockWithUnit(5.0, "tableta", "tableta"))
    }

    @Test
    fun `all 12 predefined frequencies plus one-time exist and infer legacy strings`() {
        val labels = AdministrationFrequencyType.entries.map { it.label }.toSet()
        listOf(
            "Una vez al día", "Dos veces al día", "Tres veces al día", "Cuatro veces al día",
            "Cada 4 horas", "Cada 6 horas", "Cada 8 horas", "Cada 12 horas", "Cada 24 horas",
            "Días alternos", "Según necesidad", "Personalizada", "Puntual / sin frecuencia periódica"
        ).forEach { expected ->
            assertTrue("Falta frecuencia: $expected", expected in labels)
        }

        assertEquals(AdministrationFrequencyType.EVERY_8_HOURS, AdministrationFrequencyType.inferFromLegacyText("cada 8h"))
        assertEquals(AdministrationFrequencyType.AS_NEEDED, AdministrationFrequencyType.inferFromLegacyText("según necesidad para dolor"))
        assertEquals(AdministrationFrequencyType.ALTERNATE_DAYS, AdministrationFrequencyType.inferFromLegacyText("días alternos"))
        assertEquals(AdministrationFrequencyType.ONCE_DAILY, AdministrationFrequencyType.inferFromLegacyText("diario"))
    }

    @Test
    fun `custom and prn frequency summaries and clock times behave accurately`() {
        val customSummary = MedicationFormSpec.buildFrequencySummary(
            type = AdministrationFrequencyType.CUSTOM,
            intervalHours = 10,
            selectedDays = setOf("lunes", "miercoles", "viernes")
        )
        assertEquals("Cada 10 h · Lun, Mié, Vie", customSummary)

        val prnSummary = MedicationFormSpec.buildFrequencySummary(
            type = AdministrationFrequencyType.AS_NEEDED,
            prnReason = "fiebre",
            prnRestrictions = "máximo según indicación"
        )
        assertTrue(prnSummary.contains("Según necesidad"))
        assertTrue(prnSummary.contains("fiebre"))

        assertEquals(listOf("08:00", "16:00", "00:00"), MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.EVERY_8_HOURS, "08:00"))
        assertTrue(MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.AS_NEEDED, "08:00").isEmpty())
    }

    @Test
    fun `shouldRemindOnDate skips prn and one-time and enforces alternate days`() {
        val prn = MedicationSchedule(esSegunNecesidad = true, diasSemana = listOf("segun_necesidad"))
        val oneTime = MedicationSchedule(esPuntual = true, diasSemana = listOf("puntual"))
        val alt = MedicationSchedule(
            intervaloDias = 2,
            fechaInicioFrecuencia = "2026-12-10",
            diasSemana = listOf("cada_2_dias")
        )
        val monWed = MedicationSchedule(diasSemana = listOf("lunes", "miercoles"))

        assertFalse(MedicationFormSpec.shouldRemindOnDate(prn, LocalDate.of(2026, 12, 10)))
        assertFalse(MedicationFormSpec.shouldRemindOnDate(oneTime, LocalDate.of(2026, 12, 10)))
        assertTrue(MedicationFormSpec.shouldRemindOnDate(alt, LocalDate.of(2026, 12, 10)))
        assertFalse(MedicationFormSpec.shouldRemindOnDate(alt, LocalDate.of(2026, 12, 11)))
        assertTrue(MedicationFormSpec.shouldRemindOnDate(alt, LocalDate.of(2026, 12, 12)))
        assertTrue(MedicationFormSpec.shouldRemindOnDate(monWed, LocalDate.of(2026, 12, 14))) // Monday
        assertFalse(MedicationFormSpec.shouldRemindOnDate(monWed, LocalDate.of(2026, 12, 15))) // Tuesday
    }

    @Test
    fun `legacy medications remain compatible with default structured fields`() {
        val med = Medication(medicationId = "m1", nombre = "Ibuprofeno", tipo = "tableta", stockCantidad = 12.5)
        val tm = TreatmentMedication(medicationId = "tm1", nombre = "Jarabe", tipo = "jarabe", dosis = 5.0, stockActual = 100.0)
        assertEquals("", med.concentracion)
        assertEquals("", med.frecuenciaTipo)
        assertEquals(12.5, med.stockCantidad, 1e-9)
        assertEquals("", tm.dosisUnidad)
        assertFalse(tm.sinFrecuenciaPeriodica)
    }

    @Test
    fun `shouldRemindOnDate handles legacy alternate days and accented weekday names`() {
        val legacyAlt = MedicationSchedule(
            frecuenciaTipo = "ALTERNATE_DAYS",
            intervaloDias = 0,
            fechaInicioFrecuencia = "2026-12-10",
            diasSemana = listOf("cada_2_dias")
        )
        assertTrue(MedicationFormSpec.shouldRemindOnDate(legacyAlt, LocalDate.of(2026, 12, 10)))
        assertFalse(MedicationFormSpec.shouldRemindOnDate(legacyAlt, LocalDate.of(2026, 12, 11)))
        assertTrue(MedicationFormSpec.shouldRemindOnDate(legacyAlt, LocalDate.of(2026, 12, 12)))

        val wedSatUnaccented = MedicationSchedule(diasSemana = listOf("miercoles", "sabado"))
        val wedSatAccented = MedicationSchedule(diasSemana = listOf("miércoles", "sábado"))
        assertTrue(MedicationFormSpec.shouldRemindOnDate(wedSatUnaccented, LocalDate.of(2026, 12, 16))) // Wed
        assertTrue(MedicationFormSpec.shouldRemindOnDate(wedSatUnaccented, LocalDate.of(2026, 12, 19))) // Sat
        assertTrue(MedicationFormSpec.shouldRemindOnDate(wedSatAccented, LocalDate.of(2026, 12, 16)))
        assertFalse(MedicationFormSpec.shouldRemindOnDate(wedSatUnaccented, LocalDate.of(2026, 12, 17))) // Thu

        assertTrue(DateTimeUtils.isTodayScheduled(listOf("diario")))
        assertFalse(DateTimeUtils.isTodayScheduled(listOf("segun_necesidad")))
        assertFalse(DateTimeUtils.isTodayScheduled(listOf("puntual")))
    }

    @Test
    fun `formatter separates concentration dose route and inventory unit for structured meds`() {
        val standalone = Medication(
            medicationId = "s1",
            nombre = "Amoxicilina",
            tipo = "jarabe",
            concentracion = "250 mg/5 ml",
            viaAdministracion = "Oral",
            dosisPorToma = 2.5,
            dosisUnidad = "ml",
            cantidadPorToma = 2.5,
            dispenseUnit = "ml",
            stockCantidad = 100.0,
            inventoryUnit = "ml",
            frecuencia = "Cada 8 horas",
            motivoUso = "",
            instruccionesEspeciales = "Agitar antes de usar"
        )
        val infoStandalone = MedicationDetailFormatter.fromStandaloneMedication(
            medicationId = standalone.medicationId,
            medication = standalone,
            schedules = listOf(MedicationSchedule(diasSemana = listOf("cada_2_dias"), horaProgramada = "08:00"))
        )
        assertEquals("250 mg/5 ml", infoStandalone.concentracion)
        assertEquals("Oral", infoStandalone.viaAdministracion)
        assertEquals("2.5 ml por toma", infoStandalone.dosisYCantidad)
        assertEquals("Cada 8 horas", infoStandalone.frecuencia)
        assertTrue(infoStandalone.indicaciones.contains("Agitar antes de usar"))
        assertTrue(infoStandalone.detallesAdicionales.any { it.first == "Inventario disponible" && it.second.startsWith("100 ml") })
        assertTrue(infoStandalone.horariosProgramados.any { it.contains("Días alternos") })

        val tm = TreatmentMedication(
            medicationId = "t1",
            nombre = "Insulina",
            tipo = "inyeccion",
            concentracion = "100 UI/ml",
            viaAdministracion = "Subcutánea",
            dosis = 10.0,
            dosisUnidad = "UI",
            cantidadPorToma = 0.1,
            dispenseUnit = "ml",
            stockActual = 10.0,
            inventoryUnit = "ml",
            frecuencia = "Según necesidad (hiperglucemia)"
        )
        val infoTm = MedicationDetailFormatter.fromTreatmentMedication(
            medicationId = tm.medicationId,
            treatment = null,
            medication = tm,
            schedules = listOf(MedicationSchedule(esSegunNecesidad = true, diasSemana = listOf("segun_necesidad")))
        )
        assertEquals("100 UI/ml", infoTm.concentracion)
        assertEquals("Subcutánea", infoTm.viaAdministracion)
        assertTrue(infoTm.dosisYCantidad.contains("10 UI por toma"))
        assertTrue(infoTm.dosisYCantidad.contains("Consume 0.1 ml"))
        assertTrue(infoTm.detallesAdicionales.any { it.first == "Inventario disponible" && it.second.startsWith("10 ml") })
        assertTrue(infoTm.horariosProgramados.any { it.startsWith("Según necesidad") })
        assertEquals("Bajo demanda (según necesidad)", infoTm.proximaAdministracion)
    }

    @Test
    fun `suggestClockTimes matches all frequency tables and midnight edge cases`() {
        // Tabla obligatoria del usuario
        assertEquals(
            listOf("08:00"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.ONCE_DAILY, "08:00")
        )
        assertEquals(
            listOf("08:00", "20:00"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.TWICE_DAILY, "08:00")
        )
        assertEquals(
            listOf("06:00", "14:00", "22:00"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.THREE_TIMES_DAILY, "06:00")
        )
        assertEquals(
            listOf("06:00", "12:00", "18:00", "00:00"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.FOUR_TIMES_DAILY, "06:00")
        )

        // Otras frecuencias predefinidas
        assertEquals(
            listOf("06:00", "10:00", "14:00", "18:00", "22:00", "02:00"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.EVERY_4_HOURS, "06:00")
        )
        assertEquals(
            listOf("06:00", "12:00", "18:00", "00:00"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.EVERY_6_HOURS, "06:00")
        )
        assertEquals(
            listOf("08:00", "16:00", "00:00"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.EVERY_8_HOURS, "08:00")
        )
        assertEquals(
            listOf("08:00", "20:00"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.EVERY_12_HOURS, "08:00")
        )
        assertEquals(
            listOf("23:59"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.EVERY_24_HOURS, "23:59")
        )
        assertEquals(
            listOf("07:30"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.ALTERNATE_DAYS, "7:30")
        )
        assertEquals(
            listOf("23:59", "11:59"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.TWICE_DAILY, "23:59")
        )
        assertEquals(
            listOf("08:00", "18:00"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.CUSTOM, "08:00", customIntervalHours = 10)
        )
        assertEquals(
            listOf("08:00"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.CUSTOM, "08:00", customIntervalHours = 0)
        )
        assertEquals(
            listOf("09:00"),
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.ONE_TIME, "09:00")
        )
        assertTrue(
            MedicationFormSpec.suggestClockTimes(AdministrationFrequencyType.AS_NEEDED, "08:00").isEmpty()
        )
    }

    @Test
    fun `defaultWindowEnd prevents start equaling end and crosses midnight cleanly`() {
        assertEquals("09:00", MedicationFormSpec.defaultWindowEnd("08:00", AdministrationFrequencyType.ONCE_DAILY))
        assertEquals("01:00", MedicationFormSpec.defaultWindowEnd("00:00", AdministrationFrequencyType.FOUR_TIMES_DAILY))
        assertEquals("00:59", MedicationFormSpec.defaultWindowEnd("23:59", AdministrationFrequencyType.ONCE_DAILY))
        assertEquals("08:45", MedicationFormSpec.defaultWindowEnd("08:00", AdministrationFrequencyType.CUSTOM, customIntervalHours = 1))

        val today = LocalDate.of(2026, 12, 23)
        // Con la ventana corregida 08:00–09:00, las 08:30 está dentro de horario
        assertFalse(DateTimeUtils.isOutsideScheduleWindow("2026-12-23", "08:30", "08:00", "08:00", "09:00", today))
        assertTrue(DateTimeUtils.isOutsideScheduleWindow("2026-12-23", "09:01", "08:00", "08:00", "09:00", today))
        // Regresión documentada: cuando inicio == fin (08:00–08:00), 08:01 se marcaba fuera de horario
        assertTrue(DateTimeUtils.isOutsideScheduleWindow("2026-12-23", "08:01", "08:00", "08:00", "08:00", today))
        // Cruce de medianoche 23:30–00:30
        assertFalse(DateTimeUtils.isOutsideScheduleWindow("2026-12-23", "23:50", "23:30", "23:30", "00:30", today))
        assertFalse(DateTimeUtils.isOutsideScheduleWindow("2026-12-23", "00:15", "23:30", "23:30", "00:30", today))
        assertTrue(DateTimeUtils.isOutsideScheduleWindow("2026-12-23", "00:35", "23:30", "23:30", "00:30", today))
    }

    @Test
    fun `formatTimeForDisplay handles 12h and 24h midnight and noon edges`() {
        assertEquals("12:00 AM", DateTimeUtils.formatTimeForDisplay("00:00", use24Hour = false))
        assertEquals("00:00", DateTimeUtils.formatTimeForDisplay("00:00", use24Hour = true))
        assertEquals("12:00 PM", DateTimeUtils.formatTimeForDisplay("12:00", use24Hour = false))
        assertEquals("12:00", DateTimeUtils.formatTimeForDisplay("12:00", use24Hour = true))
        assertEquals("2:00 PM", DateTimeUtils.formatTimeForDisplay("14:00", use24Hour = false))
        assertEquals("10:00 PM", DateTimeUtils.formatTimeForDisplay("22:00", use24Hour = false))
        assertEquals("11:59 PM", DateTimeUtils.formatTimeForDisplay("23:59", use24Hour = false))
        assertEquals("23:59", DateTimeUtils.formatTimeForDisplay("23:59", use24Hour = true))
    }

    @Test
    fun `overwrite confirmation and duplicate conflict detection protect manual edits`() {
        // Fila por defecto intacta no requiere confirmación
        assertFalse(
            MedicationFormSpec.shouldConfirmReplaceSchedules(
                scheduleCount = 1,
                hasPersistedSchedules = false,
                firstHora = "08:00",
                firstVentanaFin = "09:00",
                firstDosis = "1",
                globalDosis = "1",
                firstEsDiario = true,
                firstSelectedDays = emptySet()
            )
        )
        // Varias filas, persistidos o cambios manuales sí requieren confirmación
        assertTrue(
            MedicationFormSpec.shouldConfirmReplaceSchedules(
                scheduleCount = 2,
                hasPersistedSchedules = false,
                firstHora = "08:00",
                firstVentanaFin = "09:00",
                firstDosis = "1",
                globalDosis = "1",
                firstEsDiario = true,
                firstSelectedDays = emptySet()
            )
        )
        assertTrue(
            MedicationFormSpec.shouldConfirmReplaceSchedules(
                scheduleCount = 1,
                hasPersistedSchedules = true,
                firstHora = "08:00",
                firstVentanaFin = "09:00",
                firstDosis = "1",
                globalDosis = "1",
                firstEsDiario = true,
                firstSelectedDays = emptySet()
            )
        )
        assertTrue(
            MedicationFormSpec.shouldConfirmReplaceSchedules(
                scheduleCount = 1,
                hasPersistedSchedules = false,
                firstHora = "07:30",
                firstVentanaFin = "08:30",
                firstDosis = "1",
                globalDosis = "1",
                firstEsDiario = true,
                firstSelectedDays = emptySet()
            )
        )

        // Detección de duplicados solo en días solapados
        val dupDaily = MedicationFormSpec.findConflictingScheduleHour(
            listOf(
                MedicationFormSpec.ScheduleConflictInput("08:00", true, emptySet()),
                MedicationFormSpec.ScheduleConflictInput("8:00", false, setOf("lunes"))
            )
        )
        assertEquals("08:00", dupDaily)

        val noDupDisjointDays = MedicationFormSpec.findConflictingScheduleHour(
            listOf(
                MedicationFormSpec.ScheduleConflictInput("08:00", false, setOf("lunes", "miercoles")),
                MedicationFormSpec.ScheduleConflictInput("08:00", false, setOf("martes", "jueves"))
            )
        )
        assertNull(noDupDisjointDays)
    }

    @Test
    fun `computeAlarmSlots schedules exactly four distinct window-based alerts and skips duplicates`() {
        val standard = MedicationFormSpec.computeAlarmSlots(
            java.time.LocalTime.of(8, 0),
            java.time.LocalTime.of(9, 0)
        )
        assertEquals(listOf("ANTES", "HORA", "PRE_CLOSE", "POST_CLOSE"), standard.map { it.type })
        assertEquals(
            listOf("07:45", "08:00", "08:45", "09:15"),
            standard.map { MedicationFormSpec.formatHhMm(it.time) }
        )

        val midnight = MedicationFormSpec.computeAlarmSlots(
            java.time.LocalTime.of(23, 59),
            java.time.LocalTime.of(0, 59)
        )
        assertEquals(listOf("ANTES", "HORA", "PRE_CLOSE", "POST_CLOSE"), midnight.map { it.type })
        assertEquals(
            listOf("23:44", "23:59", "00:44", "01:14"),
            midnight.map { MedicationFormSpec.formatHhMm(it.time) }
        )

        // Cuando fin == hora (ventana 0 min), omite PRE_CLOSE y conserva POST_CLOSE (+15 min)
        val zeroSpan = MedicationFormSpec.computeAlarmSlots(
            java.time.LocalTime.of(8, 0),
            java.time.LocalTime.of(8, 0)
        )
        assertEquals(listOf("ANTES", "HORA", "POST_CLOSE"), zeroSpan.map { it.type })
        assertEquals(
            listOf("07:45", "08:00", "08:15"),
            zeroSpan.map { MedicationFormSpec.formatHhMm(it.time) }
        )

        // Ventana corta de 20 min: PRE_CLOSE cae en 08:05 (no colisiona con HORA)
        val shortSpan = MedicationFormSpec.computeAlarmSlots(
            java.time.LocalTime.of(8, 0),
            java.time.LocalTime.of(8, 20)
        )
        assertEquals(listOf("ANTES", "HORA", "PRE_CLOSE", "POST_CLOSE"), shortSpan.map { it.type })
        assertEquals(
            listOf("07:45", "08:00", "08:05", "08:35"),
            shortSpan.map { MedicationFormSpec.formatHhMm(it.time) }
        )

        // Ventana de 15 min: omite PRE_CLOSE para no duplicar HORA (08:00)
        val exact15 = MedicationFormSpec.computeAlarmSlots(
            java.time.LocalTime.of(8, 0),
            java.time.LocalTime.of(8, 15)
        )
        assertEquals(listOf("ANTES", "HORA", "POST_CLOSE"), exact15.map { it.type })
        assertEquals(
            listOf("07:45", "08:00", "08:30"),
            exact15.map { MedicationFormSpec.formatHhMm(it.time) }
        )
    }
}
