package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportFrequency
import com.feliz.medfamilia.data.model.ReportPeriodModality
import com.feliz.medfamilia.data.model.ReportScheduleConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class AutoTreatmentReportPolicyTest {

    @Test
    fun `lastSevenDays covers exact rolling 7 calendar days inclusive today`() {
        val wednesday = LocalDate.of(2026, 12, 16)
        val range = ReportPeriodCalculator.lastSevenDays(wednesday)

        assertEquals(ReportPeriodModality.WEEKLY, range.modality)
        assertEquals("2026-12-10", range.startDate)
        assertEquals("2026-12-16", range.endDate)
        assertTrue(range.displayLabel.contains("Últimos 7 días"))
    }

    @Test
    fun `resolvePeriodForExecution uses rolling 7 days only when configured`() {
        val wed = LocalDate.of(2026, 12, 16)
        val managedWeekly = ReportScheduleEvaluator.defaultManagedSchedule(
            userId = "user-1",
            frequency = ReportFrequency.WEEKLY,
            timeZoneId = "America/Santo_Domingo",
            enabled = true
        )
        val customWeekly = ReportScheduleConfig(
            scheduleId = "custom-1",
            frequency = ReportFrequency.WEEKLY.name,
            reportType = ReportPeriodModality.WEEKLY.name,
            useRollingPeriod = false
        )

        val managedRange = ReportScheduleEvaluator.resolvePeriodForExecution(managedWeekly, wed)
        val customRange = ReportScheduleEvaluator.resolvePeriodForExecution(customWeekly, wed)

        assertEquals("2026-12-10", managedRange.startDate)
        assertEquals("2026-12-16", managedRange.endDate)
        assertEquals("2026-12-14", customRange.startDate)
        assertEquals("2026-12-20", customRange.endDate)
    }

    @Test
    fun `toggling one managed frequency never affects the others or custom schedules`() {
        val uid = "uid-abc"
        val daily = ReportScheduleEvaluator.defaultManagedSchedule(uid, ReportFrequency.DAILY, enabled = true)
        val weekly = ReportScheduleEvaluator.defaultManagedSchedule(uid, ReportFrequency.WEEKLY, enabled = true)
        val monthly = ReportScheduleEvaluator.defaultManagedSchedule(uid, ReportFrequency.MONTHLY, enabled = true)
        val yearly = ReportScheduleEvaluator.defaultManagedSchedule(uid, ReportFrequency.YEARLY, enabled = true)
        val custom = ReportScheduleConfig(
            scheduleId = "custom-x",
            userId = uid,
            name = "Custom PDF",
            frequency = ReportFrequency.MONTHLY.name,
            enabled = true
        )

        assertTrue(ReportFrequency.MONTHLY in ReportScheduleEvaluator.MANAGED_TREATMENT_FREQUENCIES)
        val updatedWeekly = ReportScheduleEvaluator.updateManagedSchedule(
            schedules = listOf(daily, weekly, monthly, yearly, custom),
            userId = uid,
            frequency = ReportFrequency.WEEKLY,
            enabled = false
        )
        val resultingList = listOf(daily, updatedWeekly, monthly, yearly, custom)

        assertTrue(ReportScheduleEvaluator.findManagedSchedule(resultingList, uid, ReportFrequency.DAILY)!!.enabled)
        assertFalse(ReportScheduleEvaluator.findManagedSchedule(resultingList, uid, ReportFrequency.WEEKLY)!!.enabled)
        assertTrue(ReportScheduleEvaluator.findManagedSchedule(resultingList, uid, ReportFrequency.MONTHLY)!!.enabled)
        assertTrue(ReportScheduleEvaluator.findManagedSchedule(resultingList, uid, ReportFrequency.YEARLY)!!.enabled)
        assertTrue(resultingList.first { it.scheduleId == "custom-x" }.enabled)
        assertEquals("", updatedWeekly.familyId)
        assertEquals(ReportDataModule.TREATMENTS.name, updatedWeekly.module)
    }

    @Test
    fun `monthly schedules isolate single month previous vs specific month and respect dayOfMonth`() {
        val uid = "uid-m"
        val managedMonthly = ReportScheduleEvaluator.defaultManagedSchedule(uid, ReportFrequency.MONTHLY, enabled = true, executionTime = "09:00")
        val dec1Morning = ZonedDateTime.of(LocalDateTime.of(2026, 12, 1, 9, 30), ZoneId.systemDefault())
        assertTrue(ReportScheduleEvaluator.isDue(managedMonthly, dec1Morning))
        val prevRange = ReportScheduleEvaluator.resolvePeriodForExecution(managedMonthly, dec1Morning)
        assertEquals("2026-11-01", prevRange.startDate)
        assertEquals("2026-11-30", prevRange.endDate)
        assertEquals("M-2026-11", ReportScheduleEvaluator.executionWindowKey(managedMonthly, dec1Morning.toLocalDate()))

        val alreadyRan = managedMonthly.copy(lastRunPeriodKey = "M-2026-11")
        assertFalse(ReportScheduleEvaluator.isDue(alreadyRan, dec1Morning))

        val day15Schedule = ReportScheduleConfig(
            scheduleId = "custom-m15",
            userId = uid,
            frequency = ReportFrequency.MONTHLY.name,
            reportType = "MONTHLY",
            executionTime = "09:00",
            monthlyDayOfMonth = 15,
            reportPreviousMonth = false,
            enabled = true
        )
        val dec10 = ZonedDateTime.of(LocalDateTime.of(2026, 12, 10, 10, 0), ZoneId.systemDefault())
        val dec15 = ZonedDateTime.of(LocalDateTime.of(2026, 12, 15, 10, 0), ZoneId.systemDefault())
        assertFalse(ReportScheduleEvaluator.isDue(day15Schedule, dec10))
        assertTrue(ReportScheduleEvaluator.isDue(day15Schedule, dec15))

        val fixedMonth = day15Schedule.copy(selectedYear = 2024, selectedMonth = 2)
        val feb2024 = ReportScheduleEvaluator.resolvePeriodForExecution(fixedMonth, dec15)
        assertEquals("2024-02-01", feb2024.startDate)
        assertEquals("2024-02-29", feb2024.endDate) // leap year!
        assertEquals("M-2024-02", ReportScheduleEvaluator.executionWindowKey(fixedMonth, dec15.toLocalDate()))
    }

    @Test
    fun `shouldRunPeriodicWorker turns false only when all schedules are disabled`() {
        val d = ReportScheduleEvaluator.defaultManagedSchedule("u1", ReportFrequency.DAILY, enabled = false)
        val w = ReportScheduleEvaluator.defaultManagedSchedule("u1", ReportFrequency.WEEKLY, enabled = false)
        val y = ReportScheduleEvaluator.defaultManagedSchedule("u1", ReportFrequency.YEARLY, enabled = false)

        assertFalse(ReportScheduleEvaluator.shouldRunPeriodicWorker(emptyList()))
        assertFalse(ReportScheduleEvaluator.shouldRunPeriodicWorker(listOf(d, w, y)))
        assertTrue(ReportScheduleEvaluator.shouldRunPeriodicWorker(listOf(d, w.copy(enabled = true), y)))
    }

    @Test
    fun `isDue respects schedule timeZoneId across different global zones`() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val santoDomingo = ZoneId.of("America/Santo_Domingo")
        // 2026-12-16 08:30 in Santo Domingo is 2026-12-16 21:30 in Tokyo.
        val instantInSD = ZonedDateTime.of(LocalDateTime.of(2026, 12, 16, 8, 30), santoDomingo)

        val sdDaily = ReportScheduleEvaluator.defaultManagedSchedule(
            userId = "u1",
            frequency = ReportFrequency.DAILY,
            timeZoneId = santoDomingo.id,
            enabled = true,
            executionTime = "21:00"
        )
        val tokyoDaily = sdDaily.copy(timeZoneId = tokyo.id)

        assertFalse(ReportScheduleEvaluator.isDue(sdDaily, instantInSD))
        assertTrue(ReportScheduleEvaluator.isDue(tokyoDaily, instantInSD))
    }

    @Test
    fun `deterministic history entry id prevents duplicates within same period`() {
        val sid = ReportScheduleEvaluator.managedScheduleId("user@example.com", ReportFrequency.DAILY)
        val id1 = ReportScheduleEvaluator.buildDeterministicHistoryEntryId(sid, "D-2026-12-16")
        val id2 = ReportScheduleEvaluator.buildDeterministicHistoryEntryId(sid, "D-2026-12-16")
        val idNextDay = ReportScheduleEvaluator.buildDeterministicHistoryEntryId(sid, "D-2026-12-17")

        assertEquals(id1, id2)
        assertNotEquals(id1, idNextDay)
        assertTrue(id1.matches(Regex("^[A-Za-z0-9_-]+$")))
    }

    @Test
    fun `privacy safe notification never leaks medical or identifying details`() {
        val schedule = ReportScheduleEvaluator.defaultManagedSchedule(
            userId = "uid-99",
            frequency = ReportFrequency.WEEKLY,
            enabled = true
        ).copy(
            treatmentName = "Quimioterapia Ana",
            name = "Paciente Juan Pérez"
        )
        val (title, body) = ReportScheduleEvaluator.buildPrivacySafeNotificationContent(schedule, isError = false)
        val combined = "$title $body".lowercase()

        assertTrue(combined.contains("semanal"))
        assertFalse(combined.contains("quimioterapia"))
        assertFalse(combined.contains("juan"))
        assertFalse(Regex("\\bana\\b").containsMatchIn(combined))
        assertFalse(combined.contains("%"))
    }

    @Test
    fun `incidents summary reports clean text with and without incidents`() {
        assertEquals(
            "Sin incidencias relevantes",
            ReportScheduleEvaluator.formatIncidentsSummary(0, 0, 0, 0)
        )
        assertEquals(
            "2 omitidas · 1 fuera de horario · 3 reversiones",
            ReportScheduleEvaluator.formatIncidentsSummary(2, 1, 3, 0)
        )
    }
}
