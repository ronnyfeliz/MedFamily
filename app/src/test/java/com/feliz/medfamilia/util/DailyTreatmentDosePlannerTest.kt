package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.DoseUnit
import com.feliz.medfamilia.data.model.DosingModality
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.NotificationConfig
import com.feliz.medfamilia.data.model.TreatmentMedication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class DailyTreatmentDosePlannerTest {

    private val today = LocalDate.of(2026, 12, 26) // Sábado
    private val med = TreatmentMedication(
        medicationId = "med1",
        treatmentId = "tr1",
        nombre = "Losartán",
        tipo = "tableta"
    )

    @Test
    fun `1_personal_administration_plan_generates_multiple_daily_logs`() {
        val plan = AdministrationPlan(
            planId = "p1",
            userId = "owner",
            familyId = "",
            treatmentId = "tr1",
            medicationId = "med1",
            version = 1,
            effectiveFromDate = "2026-12-01",
            modality = DosingModality.FIXED,
            unit = DoseUnit.TABLETS,
            defaultQuantity = 1.0,
            schedules = listOf("08:00", "20:00")
        )

        val generated = DailyTreatmentDosePlanner.planMissingDailyLogs(
            date = today,
            treatmentId = "tr1",
            familyId = "",
            uid = "owner",
            medications = listOf(med),
            existingLogs = emptyList(),
            schedulesByMed = emptyMap(),
            plansByMed = mapOf("med1" to listOf(plan)),
            scheduledAtMillisProvider = { _, h -> if (h == "08:00") 1000L else 2000L }
        )

        assertEquals(2, generated.size)
        assertEquals("med1_plan_0800_2026-12-26", generated[0].logId)
        assertEquals("plan_08:00", generated[0].scheduleId)
        assertEquals("pendiente", generated[0].estado)
        assertEquals("09:00", generated[0].ventanaFin)
        assertEquals(1000L, generated[0].scheduledAtMillis)
        assertEquals("med1_plan_2000_2026-12-26", generated[1].logId)
        assertEquals("plan_20:00", generated[1].scheduleId)
        assertEquals("21:00", generated[1].ventanaFin)
        assertEquals(2000L, generated[1].scheduledAtMillis)
    }

    @Test
    fun `2_family_plan_visible_to_authorized_member_while_other_personal_plan_isolated`() {
        val familyPlan = AdministrationPlan(
            planId = "pfam",
            userId = "creator",
            familyId = "fam1",
            treatmentId = "tr1",
            medicationId = "med1",
            effectiveFromDate = "2026-12-01",
            modality = DosingModality.FIXED,
            defaultQuantity = 1.0,
            schedules = listOf("09:00")
        )
        val foreignPersonalPlan = familyPlan.copy(
            planId = "pother",
            userId = "stranger",
            familyId = "",
            schedules = listOf("21:00")
        )

        val famGenerated = DailyTreatmentDosePlanner.planMissingDailyLogs(
            date = today,
            treatmentId = "tr1",
            familyId = "fam1",
            uid = "caregiver",
            medications = listOf(med),
            existingLogs = emptyList(),
            schedulesByMed = emptyMap(),
            plansByMed = mapOf("med1" to listOf(familyPlan, foreignPersonalPlan)),
            scheduledAtMillisProvider = { _, _ -> 3000L }
        )
        assertEquals(1, famGenerated.size)
        assertEquals("09:00", famGenerated[0].horaProgramada)
        assertEquals("fam1", famGenerated[0].familyId)

        val personalGenerated = DailyTreatmentDosePlanner.planMissingDailyLogs(
            date = today,
            treatmentId = "tr1",
            familyId = "",
            uid = "owner",
            medications = listOf(med),
            existingLogs = emptyList(),
            schedulesByMed = emptyMap(),
            plansByMed = mapOf("med1" to listOf(familyPlan, foreignPersonalPlan)),
            scheduledAtMillisProvider = { _, _ -> 3000L }
        )
        assertTrue(personalGenerated.isEmpty())
    }

    @Test
    fun `3_deduplicates_when_plan_and_schedule_overlap_preserving_existing_log`() {
        val existingMorning = MedicationLog(
            logId = "med1_sched1_2026-12-26",
            medicationId = "med1",
            scheduleId = "sched1",
            treatmentId = "tr1",
            familyId = "fam1",
            fecha = "2026-12-26",
            horaProgramada = "8:00", // sin cero inicial para probar normalización
            estado = "tomado"
        )
        val plan = AdministrationPlan(
            planId = "p1",
            userId = "creator",
            familyId = "fam1",
            treatmentId = "tr1",
            medicationId = "med1",
            effectiveFromDate = "2026-12-01",
            modality = DosingModality.FIXED,
            defaultQuantity = 1.0,
            schedules = listOf("08:00", "20:00")
        )
        val legacySched = MedicationSchedule(
            scheduleId = "sched1",
            medicationId = "med1",
            familyId = "fam1",
            horaProgramada = "08:00",
            diasSemana = listOf("diario")
        )

        val generated = DailyTreatmentDosePlanner.planMissingDailyLogs(
            date = today,
            treatmentId = "tr1",
            familyId = "fam1",
            uid = "creator",
            medications = listOf(med),
            existingLogs = listOf(existingMorning),
            schedulesByMed = mapOf("med1" to listOf(legacySched)),
            plansByMed = mapOf("med1" to listOf(plan)),
            scheduledAtMillisProvider = { _, _ -> 5000L }
        )

        // 08:00 ya existía (tomado): se conserva intacto; solo se crea 20:00.
        assertEquals(1, generated.size)
        assertEquals("20:00", generated[0].horaProgramada)
        assertEquals("med1_plan_2000_2026-12-26", generated[0].logId)
    }

    @Test
    fun `4_prn_and_needs_review_plans_do_not_invent_fixed_daily_logs`() {
        val prnPlan = AdministrationPlan(
            planId = "pprn",
            userId = "owner",
            familyId = "",
            treatmentId = "tr1",
            medicationId = "med1",
            effectiveFromDate = "2026-12-01",
            modality = DosingModality.PRN
        )
        val reviewPlan = prnPlan.copy(
            planId = "prev",
            modality = DosingModality.FIXED,
            defaultQuantity = 1.0,
            schedules = listOf("08:00"),
            needsReview = true
        )
        val legacySched = MedicationSchedule(
            scheduleId = "s1",
            medicationId = "med1",
            horaProgramada = "08:00",
            diasSemana = listOf("diario")
        )

        val fromPrn = DailyTreatmentDosePlanner.planMissingDailyLogs(
            today, "tr1", "", "owner", listOf(med), emptyList(),
            mapOf("med1" to listOf(legacySched)),
            mapOf("med1" to listOf(prnPlan))
        )
        val fromReview = DailyTreatmentDosePlanner.planMissingDailyLogs(
            today, "tr1", "", "owner", listOf(med), emptyList(),
            mapOf("med1" to listOf(legacySched)),
            mapOf("med1" to listOf(reviewPlan))
        )
        assertTrue(fromPrn.isEmpty())
        assertTrue(fromReview.isEmpty())
    }

    @Test
    fun `5_legacy_schedules_fallback_and_allow_adding_missing_slot_same_day`() {
        val sMorning = MedicationSchedule(
            scheduleId = "s1",
            medicationId = "med1",
            horaProgramada = "08:00",
            diasSemana = listOf("diario")
        )
        val sEvening = MedicationSchedule(
            scheduleId = "s2",
            medicationId = "med1",
            horaProgramada = "20:00",
            diasSemana = listOf("diario")
        )
        val existingMorning = MedicationLog(
            logId = "med1_s1_2026-12-26",
            medicationId = "med1",
            scheduleId = "s1",
            treatmentId = "tr1",
            fecha = "2026-12-26",
            horaProgramada = "08:00",
            estado = "pendiente"
        )

        val generated = DailyTreatmentDosePlanner.planMissingDailyLogs(
            date = today,
            treatmentId = "tr1",
            familyId = "",
            uid = "owner",
            medications = listOf(med),
            existingLogs = listOf(existingMorning),
            schedulesByMed = mapOf("med1" to listOf(sMorning, sEvening)),
            plansByMed = emptyMap(),
            scheduledAtMillisProvider = { _, _ -> 9000L }
        )

        assertEquals(1, generated.size)
        assertEquals("med1_s2_2026-12-26", generated[0].logId)
        assertEquals("20:00", generated[0].horaProgramada)
    }

    @Test
    fun `6_lead_time_default_and_weekend_preference_safety`() {
        assertEquals(15, NotificationConfig().minutosAntes)
        assertEquals(15, NotificationPreferencesSnapshot().minutesBefore)

        val t = LocalTime.of(0, 10)
        val lead30 = MedicationFormSpec.computeAlarmSlots(t, t, minutesBefore = 30).first { it.type == "ANTES" }
        assertEquals(-30L, lead30.offsetMinutes)
        assertEquals(
            java.time.LocalDateTime.of(2026, 12, 26, 23, 40),
            MedicationFormSpec.computeSlotTriggerDateTime(LocalDate.of(2026, 12, 27), t, lead30.offsetMinutes)
        )

        // Fin de semana desactivado: solo pausa informativos; nunca silencia alertas médicas ni tratamientos
        val noWeekendInfo = NotificationPreferencesSnapshot(weekendNotifEnabled = false)
        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(noWeekendInfo, "info", false, DayOfWeek.SATURDAY))
        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(noWeekendInfo, "generic", false, DayOfWeek.SUNDAY))
        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(noWeekendInfo, "report", false, DayOfWeek.SATURDAY))
        assertTrue(MedicationNotificationPolicy.shouldShowNotificationType(noWeekendInfo, "info", false, DayOfWeek.MONDAY))

        assertTrue(MedicationNotificationPolicy.shouldShowNotificationType(noWeekendInfo, "medication_reminder", false, DayOfWeek.SATURDAY))
        assertTrue(MedicationNotificationPolicy.shouldShowNotificationType(noWeekendInfo, "dose_pending", true, DayOfWeek.SUNDAY))
        assertTrue(MedicationNotificationPolicy.shouldShowNotificationType(noWeekendInfo, "dose_missed", true, DayOfWeek.SATURDAY))
        assertTrue(MedicationNotificationPolicy.shouldShowNotificationType(noWeekendInfo, "dose_taken", true, DayOfWeek.SUNDAY))
        assertTrue(MedicationNotificationPolicy.shouldShowNotificationType(noWeekendInfo, "dose_reversal", true, DayOfWeek.SATURDAY))
        assertTrue(MedicationNotificationPolicy.shouldShowNotificationType(noWeekendInfo, "treatment_update", true, DayOfWeek.SUNDAY))
        assertTrue(MedicationNotificationPolicy.shouldShowNotificationType(noWeekendInfo, "stock", true, DayOfWeek.SATURDAY))
    }
}
