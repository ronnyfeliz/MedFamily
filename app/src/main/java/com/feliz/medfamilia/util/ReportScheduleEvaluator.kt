package com.feliz.medfamilia.util

import android.content.Context
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportDateRange
import com.feliz.medfamilia.data.model.ReportFrequency
import com.feliz.medfamilia.data.model.ReportPeriodModality
import com.feliz.medfamilia.data.model.ReportScheduleConfig
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields

object ReportScheduleEvaluator {

    const val MANAGED_PREFIX = "auto_treatments_"

    val MANAGED_TREATMENT_FREQUENCIES: List<ReportFrequency> = listOf(
        ReportFrequency.DAILY,
        ReportFrequency.WEEKLY,
        ReportFrequency.MONTHLY,
        ReportFrequency.YEARLY
    )

    private val timeFormatter = DateTimeFormatter.ofPattern("H:mm")

    fun parseExecutionTime(raw: String): LocalTime? = try {
        LocalTime.parse(raw.trim(), timeFormatter)
    } catch (_: Exception) {
        null
    }

    fun parseFrequency(raw: String): ReportFrequency =
        ReportFrequency.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: ReportFrequency.WEEKLY

    fun safeZoneId(timeZoneId: String?): ZoneId {
        val clean = timeZoneId?.trim().orEmpty()
        if (clean.isBlank()) return ZoneId.systemDefault()
        return runCatching { ZoneId.of(clean) }.getOrElse { ZoneId.systemDefault() }
    }

    fun nowForSchedule(
        schedule: ReportScheduleConfig,
        referenceNow: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault())
    ): ZonedDateTime {
        if (schedule.timeZoneId.isBlank()) return referenceNow
        val targetZone = safeZoneId(schedule.timeZoneId)
        return referenceNow.withZoneSameInstant(targetZone)
    }

    fun managedScheduleId(userId: String, frequency: ReportFrequency): String {
        val safeUid = sanitizeIdToken(userId)
        if (safeUid.isBlank()) return ""
        return "$MANAGED_PREFIX${frequency.name.lowercase()}_$safeUid"
    }

    fun isManagedAutoTreatmentSchedule(schedule: ReportScheduleConfig): Boolean =
        schedule.isSystemManagedAutoReport || schedule.scheduleId.startsWith(MANAGED_PREFIX)

    fun defaultExecutionTimeFor(frequency: ReportFrequency): String = when (frequency) {
        ReportFrequency.DAILY -> "21:00"
        ReportFrequency.WEEKLY -> "09:00"
        ReportFrequency.MONTHLY -> "09:00"
        ReportFrequency.YEARLY -> "09:00"
    }

    fun defaultManagedSchedule(
        userId: String,
        frequency: ReportFrequency,
        timeZoneId: String = ZoneId.systemDefault().id,
        enabled: Boolean = false,
        executionTime: String? = null,
        exportFormat: String = "PDF"
    ): ReportScheduleConfig {
        val resolvedTime = executionTime?.takeIf { parseExecutionTime(it) != null }
            ?: defaultExecutionTimeFor(frequency)
        val modality = when (frequency) {
            ReportFrequency.DAILY -> ReportPeriodModality.DAILY
            ReportFrequency.WEEKLY -> ReportPeriodModality.WEEKLY
            ReportFrequency.MONTHLY -> ReportPeriodModality.MONTHLY
            ReportFrequency.YEARLY -> ReportPeriodModality.YEARLY
        }
        val title = when (frequency) {
            ReportFrequency.DAILY -> "Reporte diario de tratamientos"
            ReportFrequency.WEEKLY -> "Reporte semanal de tratamientos"
            ReportFrequency.MONTHLY -> "Reporte mensual de tratamientos"
            ReportFrequency.YEARLY -> "Reporte anual de tratamientos"
        }
        return ReportScheduleConfig(
            scheduleId = managedScheduleId(userId, frequency),
            userId = userId,
            familyId = "",
            name = title,
            frequency = frequency.name,
            executionTime = resolvedTime,
            reportType = modality.name,
            module = ReportDataModule.TREATMENTS.name,
            exportFormat = exportFormat.ifBlank { "PDF" },
            recipients = listOfNotNull(userId.takeIf { it.isNotBlank() }),
            enabled = enabled,
            timeZoneId = safeZoneId(timeZoneId).id,
            isSystemManagedAutoReport = true,
            useRollingPeriod = frequency == ReportFrequency.WEEKLY,
            monthlyDayOfMonth = 1,
            reportPreviousMonth = frequency == ReportFrequency.MONTHLY
        )
    }

    fun findManagedSchedule(
        schedules: List<ReportScheduleConfig>,
        userId: String,
        frequency: ReportFrequency
    ): ReportScheduleConfig? {
        val expectedId = managedScheduleId(userId, frequency)
        return schedules.firstOrNull { it.scheduleId == expectedId && expectedId.isNotBlank() }
            ?: schedules.firstOrNull {
                isManagedAutoTreatmentSchedule(it) && parseFrequency(it.frequency) == frequency
            }
    }

    fun updateManagedSchedule(
        schedules: List<ReportScheduleConfig>,
        userId: String,
        frequency: ReportFrequency,
        enabled: Boolean? = null,
        executionTime: String? = null,
        exportFormat: String? = null,
        timeZoneId: String = ZoneId.systemDefault().id,
        nowMillis: Long = System.currentTimeMillis()
    ): ReportScheduleConfig {
        val existing = findManagedSchedule(schedules, userId, frequency)
            ?: defaultManagedSchedule(userId = userId, frequency = frequency, timeZoneId = timeZoneId)
        val validTime = executionTime?.takeIf { parseExecutionTime(it) != null } ?: existing.executionTime
        val resolvedFormat = exportFormat?.takeIf { it.isNotBlank() } ?: existing.exportFormat.ifBlank { "PDF" }
        val resolvedZone = safeZoneId(timeZoneId.ifBlank { existing.timeZoneId }).id
        return existing.copy(
            scheduleId = managedScheduleId(userId, frequency).ifBlank { existing.scheduleId },
            userId = userId,
            familyId = "",
            frequency = frequency.name,
            reportType = when (frequency) {
                ReportFrequency.DAILY -> ReportPeriodModality.DAILY.name
                ReportFrequency.WEEKLY -> ReportPeriodModality.WEEKLY.name
                ReportFrequency.MONTHLY -> ReportPeriodModality.MONTHLY.name
                ReportFrequency.YEARLY -> ReportPeriodModality.YEARLY.name
            },
            module = ReportDataModule.TREATMENTS.name,
            executionTime = validTime,
            exportFormat = resolvedFormat,
            enabled = enabled ?: existing.enabled,
            timeZoneId = resolvedZone,
            isSystemManagedAutoReport = true,
            useRollingPeriod = frequency == ReportFrequency.WEEKLY,
            monthlyDayOfMonth = if (frequency == ReportFrequency.MONTHLY) existing.monthlyDayOfMonth.coerceIn(1, 31) else existing.monthlyDayOfMonth,
            reportPreviousMonth = if (frequency == ReportFrequency.MONTHLY) true else existing.reportPreviousMonth,
            updatedAt = nowMillis
        )
    }

    fun executionWindowKey(frequency: ReportFrequency, date: LocalDate): String = when (frequency) {
        ReportFrequency.DAILY -> "D-$date"
        ReportFrequency.WEEKLY -> {
            val wf = WeekFields.ISO
            val weekYear = date.get(wf.weekBasedYear())
            val weekNum = date.get(wf.weekOfWeekBasedYear())
            "W-$weekYear-W${weekNum.toString().padStart(2, '0')}"
        }
        ReportFrequency.MONTHLY -> "M-${date.year}-${date.monthValue.toString().padStart(2, '0')}"
        ReportFrequency.YEARLY -> "Y-${date.year}"
    }

    fun executionWindowKey(schedule: ReportScheduleConfig, date: LocalDate): String {
        val frequency = parseFrequency(schedule.frequency)
        if (frequency == ReportFrequency.MONTHLY) {
            if (schedule.selectedYear >= 2000 && schedule.selectedMonth in 1..12) {
                return "M-${schedule.selectedYear}-${schedule.selectedMonth.toString().padStart(2, '0')}"
            }
            if (schedule.reportPreviousMonth) {
                return executionWindowKey(ReportFrequency.MONTHLY, date.minusMonths(1))
            }
        }
        return executionWindowKey(frequency, date)
    }

    fun buildDeterministicHistoryEntryId(scheduleId: String, periodKey: String): String {
        val safeSchedule = sanitizeIdToken(scheduleId).take(60)
        val safePeriod = sanitizeIdToken(periodKey).take(32)
        return "auto_${safeSchedule}_$safePeriod"
    }

    fun shouldRunPeriodicWorker(schedules: List<ReportScheduleConfig>): Boolean =
        schedules.any { it.enabled }

    /**
     * Contenido neutral y libre de información médica sensible para notificaciones del sistema
     * y pantalla de bloqueo.
     */
    fun buildPrivacySafeNotificationContent(
        schedule: ReportScheduleConfig,
        isError: Boolean = false
    ): Pair<String, String> {
        if (isError) {
            return "No se pudo generar un reporte automático" to
                "Revisa tu configuración en el Centro de Reportes de MedFamily."
        }
        val title = when (parseFrequency(schedule.frequency)) {
            ReportFrequency.DAILY -> "Tu reporte diario está disponible"
            ReportFrequency.WEEKLY -> "Tu reporte semanal está disponible"
            ReportFrequency.MONTHLY -> "Tu reporte mensual está disponible"
            ReportFrequency.YEARLY -> "Tu reporte anual está disponible"
        }
        val body = "Ya puedes consultarlo de forma segura en el Centro de Reportes de MedFamily."
        return title to body
    }

    fun buildPrivacySafeNotificationContent(
        context: Context,
        schedule: ReportScheduleConfig,
        isError: Boolean = false
    ): Pair<String, String> {
        val ctx = AppLocaleManager.localizedContext(context)
        if (isError) {
            return ctx.getString(R.string.rep_sched_notif_err_title) to
                ctx.getString(R.string.rep_sched_notif_err_body)
        }
        val title = when (parseFrequency(schedule.frequency)) {
            ReportFrequency.DAILY -> ctx.getString(R.string.rep_sched_notif_daily_title)
            ReportFrequency.WEEKLY -> ctx.getString(R.string.rep_sched_notif_weekly_title)
            ReportFrequency.MONTHLY -> ctx.getString(R.string.rep_sched_notif_monthly_title)
            ReportFrequency.YEARLY -> ctx.getString(R.string.rep_sched_notif_yearly_title)
        }
        return title to ctx.getString(R.string.vm_rep_os_ready_body)
    }

    fun isDue(
        schedule: ReportScheduleConfig,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault())
    ): Boolean {
        if (!schedule.enabled) return false
        val scheduledTime = parseExecutionTime(schedule.executionTime) ?: return false
        val localNow: LocalDateTime = nowForSchedule(schedule, now).toLocalDateTime()
        if (localNow.toLocalTime().isBefore(scheduledTime)) return false

        val frequency = parseFrequency(schedule.frequency)
        val localDate = localNow.toLocalDate()
        if (frequency == ReportFrequency.MONTHLY) {
            val hasFixedMonth = schedule.selectedYear >= 2000 && schedule.selectedMonth in 1..12
            if (!hasFixedMonth) {
                val targetDay = schedule.monthlyDayOfMonth.coerceIn(1, localDate.lengthOfMonth())
                if (localDate.dayOfMonth < targetDay) return false
            }
        }
        val currentKey = executionWindowKey(schedule, localDate)
        if (schedule.lastRunPeriodKey == currentKey) return false
        if (frequency == ReportFrequency.DAILY && schedule.lastRunDate == localDate.toString()) {
            return false
        }
        return true
    }

    fun resolvePeriodForExecution(
        schedule: ReportScheduleConfig,
        now: ZonedDateTime
    ): ReportDateRange {
        val localNow = nowForSchedule(schedule, now)
        return resolvePeriodForExecution(schedule, localNow.toLocalDate())
    }

    fun resolvePeriodForExecution(
        schedule: ReportScheduleConfig,
        today: LocalDate = LocalDate.now(ZoneId.systemDefault())
    ): ReportDateRange {
        val modality = ReportPeriodModality.entries.firstOrNull {
            it.name.equals(schedule.reportType, ignoreCase = true)
        } ?: when (parseFrequency(schedule.frequency)) {
            ReportFrequency.DAILY -> ReportPeriodModality.DAILY
            ReportFrequency.WEEKLY -> ReportPeriodModality.WEEKLY
            ReportFrequency.MONTHLY -> ReportPeriodModality.MONTHLY
            ReportFrequency.YEARLY -> ReportPeriodModality.YEARLY
        }
        return when (modality) {
            ReportPeriodModality.NOW -> {
                val zone = safeZoneId(schedule.timeZoneId)
                ReportPeriodCalculator.nowSnapshot(today.atTime(LocalTime.now(zone)))
            }
            ReportPeriodModality.DAILY -> ReportPeriodCalculator.dailyToday(today)
            ReportPeriodModality.WEEKLY -> if (schedule.useRollingPeriod) {
                ReportPeriodCalculator.lastSevenDays(today)
            } else {
                ReportPeriodCalculator.weeklyForDate(today)
            }
            ReportPeriodModality.MONTHLY -> when {
                schedule.selectedYear >= 2000 && schedule.selectedMonth in 1..12 ->
                    ReportPeriodCalculator.monthlyFor(schedule.selectedYear, schedule.selectedMonth)
                schedule.reportPreviousMonth ->
                    ReportPeriodCalculator.monthlyMonthsAgo(1, today)
                else ->
                    ReportPeriodCalculator.monthlyFor(today.year, today.monthValue)
            }
            ReportPeriodModality.YEARLY -> ReportPeriodCalculator.yearlyFor(today.year)
            ReportPeriodModality.CUSTOM -> ReportPeriodCalculator.weeklyForDate(today)
            ReportPeriodModality.FULL_HISTORY -> {
                val zone = safeZoneId(schedule.timeZoneId)
                ReportPeriodCalculator.fullHistoryUnboundedRange(today.atTime(LocalTime.now(zone)))
            }
        }
    }

    fun formatIncidentsSummary(
        missedDoses: Int,
        outOfScheduleDoses: Int,
        reversionsCount: Int,
        modificationsCount: Int
    ): String {
        val parts = mutableListOf<String>()
        if (missedDoses > 0) parts += "$missedDoses omitidas"
        if (outOfScheduleDoses > 0) parts += "$outOfScheduleDoses fuera de horario"
        if (reversionsCount > 0) parts += "$reversionsCount reversiones"
        if (modificationsCount > 0) parts += "$modificationsCount modificaciones"
        return if (parts.isEmpty()) "Sin incidencias relevantes" else parts.joinToString(" · ")
    }

    private fun sanitizeIdToken(raw: String): String =
        raw.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")
}
