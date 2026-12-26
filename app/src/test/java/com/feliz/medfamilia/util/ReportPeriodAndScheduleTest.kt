package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ReportFrequency
import com.feliz.medfamilia.data.model.ReportPeriodModality
import com.feliz.medfamilia.data.model.ReportScheduleConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ReportPeriodAndScheduleTest {

    @Test
    fun `reporte diario actual, ayer y hace dias exactos`() {
        val today = LocalDate.of(2026, 12, 14)
        val rToday = ReportPeriodCalculator.dailyToday(today)
        val rYest = ReportPeriodCalculator.dailyYesterday(today)
        val rAgo = ReportPeriodCalculator.dailyDaysAgo(5, today)

        assertEquals("2026-12-14", rToday.startDate)
        assertEquals("2026-12-14", rToday.endDate)
        assertEquals("2026-12-13", rYest.startDate)
        assertEquals("2026-12-09", rAgo.startDate)
    }

    @Test
    fun `semanas consecutivas no se solapan ni omiten dias`() {
        val w50 = ReportPeriodCalculator.weeklyForIsoWeek(2026, 50)
        val w51 = ReportPeriodCalculator.weeklyForIsoWeek(2026, 51)

        val endW50 = LocalDate.parse(w50.endDate)
        val startW51 = LocalDate.parse(w51.startDate)
        assertEquals(endW50.plusDays(1), startW51)
        assertEquals(ReportPeriodModality.WEEKLY, w50.modality)
        assertEquals(6L, java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(w50.startDate), endW50))
    }

    @Test
    fun `mensual y anual cubren el rango completo del calendario`() {
        val febLeap = ReportPeriodCalculator.monthlyFor(2024, 2)
        val febCommon = ReportPeriodCalculator.monthlyFor(2026, 2)
        val year2025 = ReportPeriodCalculator.yearlyFor(2025)

        assertEquals("2024-02-01", febLeap.startDate)
        assertEquals("2024-02-29", febLeap.endDate)
        assertEquals("2026-02-01", febCommon.startDate)
        assertEquals("2026-02-28", febCommon.endDate)
        assertEquals("2025-01-01", year2025.startDate)
        assertEquals("2025-12-31", year2025.endDate)
    }

    @Test
    fun `intervalo personalizado rechaza fecha inicial posterior a final`() {
        val invalid = ReportPeriodCalculator.customRange("2026-12-20", "2026-12-10")
        val valid = ReportPeriodCalculator.customRange("2026-12-10", "2026-12-20")
        val sameDay = ReportPeriodCalculator.customRange("2026-12-14", "2026-12-14")

        assertTrue(invalid.isFailure)
        assertTrue(valid.isSuccess)
        assertTrue(sameDay.isSuccess)
        assertEquals("2026-12-10", valid.getOrThrow().startDate)
        assertEquals("2026-12-20", valid.getOrThrow().endDate)
    }

    @Test
    fun `evaluador de programaciones respeta hora y evita duplicados`() {
        val zone = ZoneId.of("America/Santo_Domingo")
        val nowMorningEarly = ZonedDateTime.of(LocalDateTime.of(2026, 12, 14, 7, 30), zone)
        val nowAfter = ZonedDateTime.of(LocalDateTime.of(2026, 12, 14, 8, 5), zone)

        val daily = ReportScheduleConfig(
            scheduleId = "s1",
            frequency = ReportFrequency.DAILY.name,
            executionTime = "08:00",
            enabled = true
        )

        assertFalse(ReportScheduleEvaluator.isDue(daily, nowMorningEarly))
        assertTrue(ReportScheduleEvaluator.isDue(daily, nowAfter))

        val alreadyRanToday = daily.copy(
            lastRunDate = "2026-12-14",
            lastRunPeriodKey = ReportScheduleEvaluator.executionWindowKey(ReportFrequency.DAILY, LocalDate.of(2026, 12, 14))
        )
        assertFalse(ReportScheduleEvaluator.isDue(alreadyRanToday, nowAfter))
        assertFalse(ReportScheduleEvaluator.isDue(daily.copy(enabled = false), nowAfter))
    }

    @Test
    fun `evaluador semanal mensual y anual evita ejecuciones repetidas dentro del mismo periodo`() {
        val zone = ZoneId.of("America/Santo_Domingo")
        val mon = ZonedDateTime.of(LocalDateTime.of(2026, 12, 14, 9, 0), zone)
        val wedSameWeek = ZonedDateTime.of(LocalDateTime.of(2026, 12, 16, 9, 0), zone)
        val nextMon = ZonedDateTime.of(LocalDateTime.of(2026, 12, 21, 9, 0), zone)

        val keyWeek = ReportScheduleEvaluator.executionWindowKey(ReportFrequency.WEEKLY, mon.toLocalDate())
        val weekly = ReportScheduleConfig(
            scheduleId = "w1",
            frequency = ReportFrequency.WEEKLY.name,
            executionTime = "08:00",
            lastRunPeriodKey = keyWeek,
            enabled = true
        )
        assertFalse(ReportScheduleEvaluator.isDue(weekly, wedSameWeek))
        assertTrue(ReportScheduleEvaluator.isDue(weekly, nextMon))

        val keyMonth = ReportScheduleEvaluator.executionWindowKey(ReportFrequency.MONTHLY, mon.toLocalDate())
        val monthly = weekly.copy(frequency = ReportFrequency.MONTHLY.name, lastRunPeriodKey = keyMonth)
        assertFalse(ReportScheduleEvaluator.isDue(monthly, nextMon))
        assertTrue(ReportScheduleEvaluator.isDue(monthly, ZonedDateTime.of(LocalDateTime.of(2027, 1, 1, 9, 0), zone)))

        val keyYear = ReportScheduleEvaluator.executionWindowKey(ReportFrequency.YEARLY, mon.toLocalDate())
        val yearly = weekly.copy(frequency = ReportFrequency.YEARLY.name, lastRunPeriodKey = keyYear)
        assertFalse(ReportScheduleEvaluator.isDue(yearly, wedSameWeek))
        assertTrue(ReportScheduleEvaluator.isDue(yearly, ZonedDateTime.of(LocalDateTime.of(2027, 1, 1, 9, 0), zone)))
    }

    @Test
    fun `modalidad ahora y historico completo resuelven rangos sin limite artificial`() {
        val now = LocalDateTime.of(2026, 12, 15, 14, 25)
        val snap = ReportPeriodCalculator.nowSnapshot(now)
        assertEquals(ReportPeriodModality.NOW, snap.modality)
        assertEquals("2026-12-15", snap.startDate)
        assertEquals("2026-12-15", snap.endDate)

        val full3Years = ReportPeriodCalculator.resolveFullHistoryRange("2023-12-15", now)
        assertEquals(ReportPeriodModality.FULL_HISTORY, full3Years.modality)
        assertEquals("2023-12-15", full3Years.startDate)
        assertEquals("2026-12-15", full3Years.endDate)
        assertTrue(full3Years.displayLabel.contains("3 años"))

        val full10Years = ReportPeriodCalculator.resolveFullHistoryRange("2016-01-10", now)
        assertEquals("2016-01-10", full10Years.startDate)
        assertTrue(full10Years.displayLabel.contains("10 años"))
    }
}
