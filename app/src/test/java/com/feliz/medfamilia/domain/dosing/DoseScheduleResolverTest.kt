package com.feliz.medfamilia.domain.dosing

import com.feliz.medfamilia.data.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class DoseScheduleResolverTest {

    @Test
    fun `fixed modality resolves fractional decimal doses and units`() {
        val plan = AdministrationPlan(
            planId = "p1",
            effectiveFromDate = "2026-12-01",
            modality = DosingModality.FIXED,
            unit = DoseUnit.ML,
            defaultQuantity = 2.5,
            schedules = listOf("08:00", "20:00")
        )
        val slots = DoseScheduleResolver.resolveForDate(
            TreatmentStatus.ACTIVE,
            listOf(plan),
            LocalDate.of(2026, 12, 9)
        )
        assertEquals(2, slots.size)
        assertEquals(2.5, slots[0].prescribedQuantity, 0.001)
        assertEquals(DoseUnit.ML, slots[0].unit)
        assertEquals("08:00", slots[0].time)
        assertEquals("20:00", slots[1].time)
    }

    @Test
    fun `progressive tapering modality resolves week-specific doses`() {
        val plan = AdministrationPlan(
            planId = "p_prog",
            effectiveFromDate = "2026-12-01",
            modality = DosingModality.PROGRESSIVE,
            phases = listOf(
                DosePhase("ph1", "Semana 1", "2026-12-01", "2026-12-07", 3.0, DoseUnit.TABLETS, schedules = listOf("09:00")),
                DosePhase("ph2", "Semana 2", "2026-12-08", "2026-12-14", 2.0, DoseUnit.TABLETS, schedules = listOf("09:00")),
                DosePhase("ph3", "Semana 3", "2026-12-15", "2026-12-21", 1.0, DoseUnit.TABLETS, schedules = listOf("09:00"))
            )
        )
        val w1 = DoseScheduleResolver.resolveForDate(TreatmentStatus.ACTIVE, listOf(plan), LocalDate.of(2026, 12, 3))
        val w2 = DoseScheduleResolver.resolveForDate(TreatmentStatus.ACTIVE, listOf(plan), LocalDate.of(2026, 12, 9))
        val w3 = DoseScheduleResolver.resolveForDate(TreatmentStatus.ACTIVE, listOf(plan), LocalDate.of(2026, 12, 16))

        assertEquals(3.0, w1.single().prescribedQuantity, 0.001)
        assertEquals(2.0, w2.single().prescribedQuantity, 0.001)
        assertEquals(1.0, w3.single().prescribedQuantity, 0.001)
    }

    @Test
    fun `intermittent modality only schedules configured days of week`() {
        val plan = AdministrationPlan(
            planId = "p_int",
            effectiveFromDate = "2026-12-01",
            modality = DosingModality.INTERMITTENT,
            unit = DoseUnit.CAPSULES,
            defaultQuantity = 1.0,
            daysOfWeek = listOf(1, 3, 5), // Mon, Wed, Fri
            schedules = listOf("10:00")
        )
        val wednesday = LocalDate.of(2026, 12, 9) // Wednesday
        val thursday = LocalDate.of(2026, 12, 10) // Thursday

        assertEquals(1, DoseScheduleResolver.resolveForDate(TreatmentStatus.ACTIVE, listOf(plan), wednesday).size)
        assertTrue(DoseScheduleResolver.resolveForDate(TreatmentStatus.ACTIVE, listOf(plan), thursday).isEmpty())
    }

    @Test
    fun `custom calendar supports multiple administrations on same date`() {
        val plan = AdministrationPlan(
            planId = "p_cal",
            effectiveFromDate = "2026-12-01",
            modality = DosingModality.CUSTOM_CALENDAR,
            customEntries = listOf(
                CustomCalendarEntry("e1", "2026-12-09", "08:00", 2.0, DoseUnit.TABLETS, notes = "Con desayuno"),
                CustomCalendarEntry("e2", "2026-12-09", "20:00", 1.0, DoseUnit.TABLETS, notes = "Con cena"),
                CustomCalendarEntry("e3", "2026-12-10", "08:00", 0.5, DoseUnit.TABLETS)
            )
        )
        val dec9 = DoseScheduleResolver.resolveForDate(TreatmentStatus.ACTIVE, listOf(plan), LocalDate.of(2026, 12, 9))
        assertEquals(2, dec9.size)
        assertEquals(2.0, dec9[0].prescribedQuantity, 0.001)
        assertEquals(1.0, dec9[1].prescribedQuantity, 0.001)
    }

    @Test
    fun `prn modality returns no mandatory scheduled slots`() {
        val plan = AdministrationPlan(
            planId = "p_prn",
            effectiveFromDate = "2026-12-01",
            modality = DosingModality.PRN,
            prnConfig = PrnConfig(minIntervalMinutes = 360, maxDailyQuantity = 4.0, indication = "Dolor")
        )
        val slots = DoseScheduleResolver.resolveForDate(TreatmentStatus.ACTIVE, listOf(plan), LocalDate.of(2026, 12, 9))
        assertTrue(slots.isEmpty())
    }

    @Test
    fun `paused or cancelled treatment stops future slots without deleting plan`() {
        val plan = AdministrationPlan(
            planId = "p_pause",
            effectiveFromDate = "2026-12-01",
            modality = DosingModality.FIXED,
            defaultQuantity = 1.0,
            schedules = listOf("08:00")
        )
        assertTrue(DoseScheduleResolver.resolveForDate(TreatmentStatus.PAUSED, listOf(plan), LocalDate.of(2026, 12, 9)).isEmpty())
        assertTrue(DoseScheduleResolver.resolveForDate(TreatmentStatus.CANCELLED, listOf(plan), LocalDate.of(2026, 12, 9)).isEmpty())
    }

    @Test
    fun `plan versioning closes previous version without overlap and preserves history`() {
        val v1 = AdministrationPlan(
            planId = "p_ver",
            version = 1,
            effectiveFromDate = "2026-12-01",
            modality = DosingModality.FIXED,
            defaultQuantity = 2.0,
            schedules = listOf("08:00")
        )
        val (closedV1, v2) = PlanVersionManager.createNewVersion(
            previousPlan = v1,
            newEffectiveFromDate = LocalDate.of(2026, 12, 10),
            changeReason = "Ajuste médico",
            updatedByUid = "uid1"
        ) { it.copy(defaultQuantity = 1.0) }

        assertEquals("2026-12-09", closedV1.effectiveUntilDate)
        assertEquals(2, v2.version)

        val beforeChange = DoseScheduleResolver.resolveForDate(TreatmentStatus.ACTIVE, listOf(closedV1, v2), LocalDate.of(2026, 12, 9))
        val afterChange = DoseScheduleResolver.resolveForDate(TreatmentStatus.ACTIVE, listOf(closedV1, v2), LocalDate.of(2026, 12, 10))

        assertEquals(2.0, beforeChange.single().prescribedQuantity, 0.001)
        assertEquals(1.0, afterChange.single().prescribedQuantity, 0.001)
    }

    @Test
    fun `legacy medication adapter parses valid dose and flags unparseable dose without inventing`() {
        val validMed = Medication(medicationId = "m1", tipo = "jarabe")
        val validPlan = LegacyMedicationAdapter.toAdministrationPlan(validMed, rawDose = "5 ml", schedules = listOf("08:00"), effectiveFromDate = "2026-12-01")
        assertFalse(validPlan.needsReview)
        assertEquals(5.0, validPlan.defaultQuantity!!, 0.001)
        assertEquals(DoseUnit.ML, validPlan.unit)

        val invalidMed = Medication(medicationId = "m2", tipo = "pastilla")
        val reviewPlan = LegacyMedicationAdapter.toAdministrationPlan(invalidMed, rawDose = "según indicación", schedules = listOf("08:00"), effectiveFromDate = "2026-12-01")
        assertTrue(reviewPlan.needsReview)
        assertNull(reviewPlan.defaultQuantity)
    }
}
