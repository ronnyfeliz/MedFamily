package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ReportDateRange
import com.feliz.medfamilia.data.model.ReportPeriodModality
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields

object ReportPeriodCalculator {

    private val isoFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val timeDisplayFormatter = DateTimeFormatter.ofPattern("HH:mm")

    private val spanishMonths = arrayOf(
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    )

    fun monthName(month: Int): String =
        if (month in 1..12) spanishMonths[month - 1] else month.toString()

    fun nowSnapshot(now: LocalDateTime = LocalDateTime.now()): ReportDateRange {
        val iso = now.toLocalDate().format(isoFormatter)
        val hhmm = now.toLocalTime().format(timeDisplayFormatter)
        return ReportDateRange(
            startDate = iso,
            endDate = iso,
            modality = ReportPeriodModality.NOW,
            displayLabel = "Ahora · Estado al ${DateTimeUtils.formatDateDisplay(iso)} ($hhmm)",
            periodKey = "NOW-$iso"
        )
    }

    fun fullHistoryUnboundedRange(now: LocalDateTime = LocalDateTime.now()): ReportDateRange {
        val endIso = now.toLocalDate().format(isoFormatter)
        val hhmm = now.toLocalTime().format(timeDisplayFormatter)
        return ReportDateRange(
            startDate = "",
            endDate = endIso,
            modality = ReportPeriodModality.FULL_HISTORY,
            displayLabel = "Histórico completo · Desde el primer registro hasta hoy (${DateTimeUtils.formatDateDisplay(endIso)} $hhmm)",
            periodKey = "FULL-$endIso"
        )
    }

    fun resolveFullHistoryRange(
        earliestIsoDate: String?,
        now: LocalDateTime = LocalDateTime.now()
    ): ReportDateRange {
        val endIso = now.toLocalDate().format(isoFormatter)
        val hhmm = now.toLocalTime().format(timeDisplayFormatter)
        val parsedEarliest = parseIsoDate(earliestIsoDate)
        val effectiveStart = if (parsedEarliest != null && !parsedEarliest.isAfter(now.toLocalDate())) {
            parsedEarliest.format(isoFormatter)
        } else {
            endIso
        }
        val duration = formatInclusiveSpan(effectiveStart, endIso)
        return ReportDateRange(
            startDate = effectiveStart,
            endDate = endIso,
            modality = ReportPeriodModality.FULL_HISTORY,
            displayLabel = "Histórico completo · ${DateTimeUtils.formatDateDisplay(effectiveStart)} hasta ${DateTimeUtils.formatDateDisplay(endIso)} ($hhmm) · $duration",
            periodKey = "FULL-$effectiveStart-$endIso"
        )
    }

    fun formatInclusiveSpan(startIso: String, endIso: String): String {
        val start = parseIsoDate(startIso) ?: return ""
        val end = parseIsoDate(endIso) ?: return ""
        if (start.isAfter(end)) return ""
        val totalDays = ChronoUnit.DAYS.between(start, end) + 1L
        val period = Period.between(start, end.plusDays(1))
        val parts = mutableListOf<String>()
        if (period.years > 0) parts += "${period.years} ${if (period.years == 1) "año" else "años"}"
        if (period.months > 0) parts += "${period.months} ${if (period.months == 1) "mes" else "meses"}"
        if (period.days > 0 || parts.isEmpty()) parts += "${period.days} ${if (period.days == 1) "día" else "días"}"
        return "${parts.joinToString(", ")} · $totalDays días calendario"
    }

    fun dailyForDate(date: LocalDate): ReportDateRange {
        val iso = date.format(isoFormatter)
        return ReportDateRange(
            startDate = iso,
            endDate = iso,
            modality = ReportPeriodModality.DAILY,
            displayLabel = "Diario · ${DateTimeUtils.formatDateDisplay(iso)}",
            periodKey = "D-$iso"
        )
    }

    fun dailyToday(today: LocalDate = LocalDate.now()): ReportDateRange = dailyForDate(today)

    fun dailyYesterday(today: LocalDate = LocalDate.now()): ReportDateRange =
        dailyForDate(today.minusDays(1))

    fun dailyDaysAgo(daysAgo: Int, today: LocalDate = LocalDate.now()): ReportDateRange =
        dailyForDate(today.minusDays(daysAgo.coerceAtLeast(0).toLong()))

    /** Resumen de los últimos 7 días calendario (inclusive hoy). */
    fun lastSevenDays(today: LocalDate = LocalDate.now()): ReportDateRange {
        val start = today.minusDays(6)
        val startIso = start.format(isoFormatter)
        val endIso = today.format(isoFormatter)
        return ReportDateRange(
            startDate = startIso,
            endDate = endIso,
            modality = ReportPeriodModality.WEEKLY,
            displayLabel = "Últimos 7 días (${DateTimeUtils.formatDateDisplay(startIso)} - ${DateTimeUtils.formatDateDisplay(endIso)})",
            periodKey = "W7-$endIso"
        )
    }

    fun weeklyForDate(date: LocalDate): ReportDateRange {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        val weekFields = WeekFields.ISO
        val weekYear = monday.get(weekFields.weekBasedYear())
        val weekNum = monday.get(weekFields.weekOfWeekBasedYear())
        val startIso = monday.format(isoFormatter)
        val endIso = sunday.format(isoFormatter)
        return ReportDateRange(
            startDate = startIso,
            endDate = endIso,
            modality = ReportPeriodModality.WEEKLY,
            displayLabel = "Semana $weekNum · $weekYear (${DateTimeUtils.formatDateDisplay(startIso)} - ${DateTimeUtils.formatDateDisplay(endIso)})",
            periodKey = "W-$weekYear-W${weekNum.toString().padStart(2, '0')}"
        )
    }

    fun weeklyForIsoWeek(year: Int, weekNumber: Int): ReportDateRange {
        val weekFields = WeekFields.ISO
        val maxWeeks = isoWeeksInYear(year)
        val clampedWeek = weekNumber.coerceIn(1, maxWeeks)
        // Jan 4 is always in ISO week 1 of the week-based year.
        val jan4 = LocalDate.of(year, 1, 4)
        val monday = jan4
            .with(weekFields.weekOfWeekBasedYear(), clampedWeek.toLong())
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        val startIso = monday.format(isoFormatter)
        val endIso = sunday.format(isoFormatter)
        return ReportDateRange(
            startDate = startIso,
            endDate = endIso,
            modality = ReportPeriodModality.WEEKLY,
            displayLabel = "Semana $clampedWeek · $year (${DateTimeUtils.formatDateDisplay(startIso)} - ${DateTimeUtils.formatDateDisplay(endIso)})",
            periodKey = "W-$year-W${clampedWeek.toString().padStart(2, '0')}"
        )
    }

    fun isoWeeksInYear(year: Int): Int {
        val dec28 = LocalDate.of(year, 12, 28)
        return dec28.get(WeekFields.ISO.weekOfWeekBasedYear())
    }

    fun currentIsoWeekYear(date: LocalDate = LocalDate.now()): Pair<Int, Int> {
        val wf = WeekFields.ISO
        return date.get(wf.weekBasedYear()) to date.get(wf.weekOfWeekBasedYear())
    }

    fun monthlyFor(year: Int, month: Int): ReportDateRange {
        val safeMonth = month.coerceIn(1, 12)
        val safeYear = year.coerceIn(1970, 2100)
        val start = LocalDate.of(safeYear, safeMonth, 1)
        val end = start.withDayOfMonth(start.lengthOfMonth())
        val startIso = start.format(isoFormatter)
        val endIso = end.format(isoFormatter)
        return ReportDateRange(
            startDate = startIso,
            endDate = endIso,
            modality = ReportPeriodModality.MONTHLY,
            displayLabel = "${monthName(safeMonth)} $safeYear (${DateTimeUtils.formatDateDisplay(startIso)} - ${DateTimeUtils.formatDateDisplay(endIso)})",
            periodKey = "M-$safeYear-${safeMonth.toString().padStart(2, '0')}"
        )
    }

    fun monthlyMonthsAgo(monthsAgo: Int, today: LocalDate = LocalDate.now()): ReportDateRange {
        val target = today.minusMonths(monthsAgo.coerceAtLeast(0).toLong())
        return monthlyFor(target.year, target.monthValue)
    }

    fun yearlyFor(year: Int): ReportDateRange {
        val safeYear = year.coerceIn(1970, 2100)
        val startIso = LocalDate.of(safeYear, 1, 1).format(isoFormatter)
        val endIso = LocalDate.of(safeYear, 12, 31).format(isoFormatter)
        return ReportDateRange(
            startDate = startIso,
            endDate = endIso,
            modality = ReportPeriodModality.YEARLY,
            displayLabel = "Año $safeYear (01 ene $safeYear - 31 dic $safeYear)",
            periodKey = "Y-$safeYear"
        )
    }

    fun yearlyYearsAgo(yearsAgo: Int, today: LocalDate = LocalDate.now()): ReportDateRange =
        yearlyFor(today.year - yearsAgo.coerceAtLeast(0))

    fun customRange(fromIso: String, toIso: String): Result<ReportDateRange> {
        val from = parseIsoDate(fromIso)
            ?: return Result.failure(IllegalArgumentException("La fecha inicial (DESDE) no es válida. Usa formato AAAA-MM-DD."))
        val to = parseIsoDate(toIso)
            ?: return Result.failure(IllegalArgumentException("La fecha final (HASTA) no es válida. Usa formato AAAA-MM-DD."))
        if (from.isAfter(to)) {
            return Result.failure(IllegalArgumentException("La fecha inicial (DESDE) no puede ser posterior a la fecha final (HASTA)."))
        }
        val startStr = from.format(isoFormatter)
        val endStr = to.format(isoFormatter)
        return Result.success(
            ReportDateRange(
                startDate = startStr,
                endDate = endStr,
                modality = ReportPeriodModality.CUSTOM,
                displayLabel = "Personalizado · ${DateTimeUtils.formatDateDisplay(startStr)} - ${DateTimeUtils.formatDateDisplay(endStr)}",
                periodKey = "C-$startStr-$endStr"
            )
        )
    }

    fun parseIsoDate(raw: String?): LocalDate? = try {
        if (raw.isNullOrBlank()) null else LocalDate.parse(raw.trim(), isoFormatter)
    } catch (_: Exception) {
        null
    }
}
