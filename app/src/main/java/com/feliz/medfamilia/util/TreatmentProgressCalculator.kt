package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AdministrationLog
import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.AdministrationStatus
import com.feliz.medfamilia.data.model.DosingModality
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.model.TreatmentStatus
import com.feliz.medfamilia.data.model.TreatmentSuspension
import com.feliz.medfamilia.domain.dosing.DoseScheduleResolver
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class TreatmentProgress(
    val treatmentId: String = "",
    val totalSessions: Int = 0,
    val completedSessions: Int = 0,
    val omittedSessions: Int = 0,
    val pendingSessions: Int = 0,
    val percentage: Int = 0,
    val isBoundedPlan: Boolean = false,
    val isPrnOnly: Boolean = false,
    val hasReached100Percent: Boolean = false,
    val isAlreadyCompleted: Boolean = false,
    val expectedEndDate: String = "",
    val durationText: String = "",
    val todayTotalSessions: Int = 0,
    val todayCompletedSessions: Int = 0,
    val todayOmittedSessions: Int = 0,
    val todayPendingSessions: Int = 0,
    val todayPercentage: Int = 0,
    val isTodaySuspended: Boolean = false
)

data class TreatmentComplianceInput(
    val treatment: Treatment,
    val medications: List<TreatmentMedication> = emptyList(),
    val schedulesByMedication: Map<String, List<MedicationSchedule>> = emptyMap(),
    val plansByMedication: Map<String, List<AdministrationPlan>> = emptyMap(),
    val logs: List<MedicationLog> = emptyList(),
    val adminLogs: List<AdministrationLog> = emptyList()
)

enum class TreatmentComplianceStatus {
    NO_TREATMENTS,
    NO_SCHEDULE_OR_PRN,
    NO_DUE_EVENTS_YET,
    EVALUABLE
}

data class TreatmentComplianceSummary(
    val status: TreatmentComplianceStatus = TreatmentComplianceStatus.NO_TREATMENTS,
    val percentage: Int = 0,
    val completedEvents: Int = 0,
    val dueScheduledEvents: Int = 0,
    val pendingDueEvents: Int = 0,
    val omittedEvents: Int = 0,
    val futureScheduledEvents: Int = 0,
    val evaluableTreatmentsCount: Int = 0,
    val unscheduledOrPrnTreatmentsCount: Int = 0,
    val activeTreatmentsCount: Int = 0,
    val prnAdministrationsCount: Int = 0
)

object TreatmentProgressCalculator {

    private enum class SlotStatus { PENDING, COMPLETED, OMITTED }

    private data class TodayStats(
        val total: Int = 0,
        val completed: Int = 0,
        val omitted: Int = 0,
        val pending: Int = 0,
        val percentage: Int = 0,
        val suspended: Boolean = false
    )

    private const val MAX_DIRECT_ITERATION_DAYS = 730L

    fun calculate(
        treatment: Treatment,
        medications: List<TreatmentMedication> = emptyList(),
        schedulesByMedication: Map<String, List<MedicationSchedule>> = emptyMap(),
        plansByMedication: Map<String, List<AdministrationPlan>> = emptyMap(),
        logs: List<MedicationLog> = emptyList(),
        adminLogs: List<AdministrationLog> = emptyList(),
        today: LocalDate = LocalDate.now()
    ): TreatmentProgress {
        val activeMeds = medications.filter { RecordVisibility.isActive(it) }
        val activeAdminLogs = adminLogs.filter { it.supersededByLogId == null }
        val todayIso = today.toString()

        if (treatment.estado.equals("Completado", ignoreCase = true) &&
            treatment.completionRecorded &&
            treatment.completionTotalSessions > 0
        ) {
            val endDateStr = treatment.completedDate.ifBlank { treatment.fechaFin }
            val endDate = TreatmentTimeCalculator.parseDate(endDateStr) ?: today
            val duration = treatment.completionDurationText.ifBlank {
                formatInclusiveDuration(treatment, endDate)
            }
            val completedDateParsed = TreatmentTimeCalculator.parseDate(endDateStr)
            val todayStats = if (completedDateParsed != null && !today.isAfter(completedDateParsed)) {
                calculateSingleDayStats(
                    today = today,
                    treatment = treatment,
                    activeMeds = activeMeds,
                    schedulesByMedication = schedulesByMedication,
                    plansByMedication = plansByMedication,
                    logs = logs.filter { it.fecha == todayIso },
                    activeAdminLogs = activeAdminLogs.filter { it.scheduledDate == todayIso }
                )
            } else {
                val todayLogsOnly = logs.filter { it.fecha == todayIso }
                val todayAdminLogsOnly = activeAdminLogs.filter { it.scheduledDate == todayIso }
                if (todayLogsOnly.isNotEmpty() || todayAdminLogsOnly.isNotEmpty()) {
                    calculateSingleDayStats(
                        today = today,
                        treatment = treatment,
                        activeMeds = activeMeds,
                        schedulesByMedication = schedulesByMedication,
                        plansByMedication = plansByMedication,
                        logs = todayLogsOnly,
                        activeAdminLogs = todayAdminLogsOnly
                    )
                } else {
                    TodayStats()
                }
            }
            return TreatmentProgress(
                treatmentId = treatment.treatmentId,
                totalSessions = treatment.completionTotalSessions,
                completedSessions = treatment.completionCompletedSessions,
                omittedSessions = 0,
                pendingSessions = 0,
                percentage = 100,
                isBoundedPlan = true,
                isPrnOnly = false,
                hasReached100Percent = false,
                isAlreadyCompleted = true,
                expectedEndDate = endDateStr,
                durationText = duration,
                todayTotalSessions = todayStats.total,
                todayCompletedSessions = todayStats.completed,
                todayOmittedSessions = todayStats.omitted,
                todayPendingSessions = todayStats.pending,
                todayPercentage = todayStats.percentage,
                isTodaySuspended = todayStats.suspended
            )
        }

        val isPrnTreatment = detectPrnOnly(treatment, activeMeds, schedulesByMedication, plansByMedication)
        if (isPrnTreatment) {
            val prnCompleted = countPrnAdministrations(logs, activeAdminLogs)
            val prnToday = countPrnAdministrations(
                logs.filter { it.fecha == todayIso },
                activeAdminLogs.filter { it.scheduledDate == todayIso }
            )
            return TreatmentProgress(
                treatmentId = treatment.treatmentId,
                totalSessions = prnCompleted,
                completedSessions = prnCompleted,
                omittedSessions = 0,
                pendingSessions = 0,
                percentage = 0,
                isBoundedPlan = false,
                isPrnOnly = true,
                hasReached100Percent = false,
                isAlreadyCompleted = treatment.estado.equals("Completado", ignoreCase = true),
                expectedEndDate = treatment.fechaFin,
                durationText = formatInclusiveDuration(treatment, today),
                todayTotalSessions = prnToday,
                todayCompletedSessions = prnToday,
                todayOmittedSessions = 0,
                todayPendingSessions = 0,
                todayPercentage = if (prnToday > 0) 100 else 0,
                isTodaySuspended = isDateSuspended(today, treatment.suspensions)
            )
        }

        val startDate = resolveStartDate(treatment, logs, activeAdminLogs, plansByMedication, today)
        val explicitEndDate = TreatmentTimeCalculator.parseDate(treatment.fechaFin)
        val finitePlanEnd = resolveFinitePlanEndDate(activeMeds, plansByMedication, schedulesByMedication)

        val isBoundedPlan = explicitEndDate != null || finitePlanEnd != null
        val rawEndDate = explicitEndDate ?: finitePlanEnd ?: maxDateOfLogsOrToday(logs, activeAdminLogs, today)
        val rangeEnd = if (rawEndDate.isBefore(startDate)) startDate else rawEndDate

        val slotStates = LinkedHashMap<String, SlotStatus>()
        val timeToSlotKey = HashMap<String, String>()
        val todayKeys = HashSet<String>()

        val totalDaysSpan = ChronoUnit.DAYS.between(startDate, rangeEnd)
        val directEndDate = if (totalDaysSpan > MAX_DIRECT_ITERATION_DAYS) {
            maxOf(today, startDate.plusDays(30)).let { if (it.isAfter(rangeEnd)) rangeEnd else it }
        } else {
            rangeEnd
        }

        var d = startDate
        while (!d.isAfter(directEndDate)) {
            if (!isDateSuspended(d, treatment.suspensions)) {
                collectDaySlots(
                    date = d,
                    activeMeds = activeMeds,
                    schedulesByMedication = schedulesByMedication,
                    plansByMedication = plansByMedication,
                    slotStates = slotStates,
                    timeToSlotKey = timeToSlotKey,
                    trackKeys = if (d == today) todayKeys else null
                )
            }
            d = d.plusDays(1)
        }

        var extraFutureScheduled = 0
        if (directEndDate.isBefore(rangeEnd)) {
            extraFutureScheduled = countFutureScheduledSlotsFast(
                fromExclusive = directEndDate,
                toInclusive = rangeEnd,
                suspensions = treatment.suspensions,
                medications = activeMeds,
                schedulesByMedication = schedulesByMedication,
                plansByMedication = plansByMedication
            )
        }

        foldLogsIntoSlots(
            logs = logs,
            activeAdminLogs = activeAdminLogs,
            slotStates = slotStates,
            timeToSlotKey = timeToSlotKey,
            todayIso = todayIso,
            todayKeys = todayKeys
        )

        val completed = slotStates.values.count { it == SlotStatus.COMPLETED }
        val omitted = slotStates.values.count { it == SlotStatus.OMITTED }
        val pendingDirect = slotStates.values.count { it == SlotStatus.PENDING }
        val pending = pendingDirect + extraFutureScheduled
        val total = completed + omitted + pending

        val percentage = computePercentage(completed, total)
        val todayStats = buildTodayStats(today, treatment, slotStates, todayKeys)

        val reached100 = treatment.estado.equals("Activo", ignoreCase = true) &&
            isBoundedPlan &&
            total > 0 &&
            completed == total &&
            pending == 0 &&
            omitted == 0

        val durationEnd = if (reached100) today else rangeEnd

        return TreatmentProgress(
            treatmentId = treatment.treatmentId,
            totalSessions = total,
            completedSessions = completed,
            omittedSessions = omitted,
            pendingSessions = pending,
            percentage = percentage,
            isBoundedPlan = isBoundedPlan,
            isPrnOnly = false,
            hasReached100Percent = reached100,
            isAlreadyCompleted = treatment.estado.equals("Completado", ignoreCase = true),
            expectedEndDate = if (isBoundedPlan) rangeEnd.toString() else "",
            durationText = formatInclusiveDuration(treatment, durationEnd),
            todayTotalSessions = todayStats.total,
            todayCompletedSessions = todayStats.completed,
            todayOmittedSessions = todayStats.omitted,
            todayPendingSessions = todayStats.pending,
            todayPercentage = todayStats.percentage,
            isTodaySuspended = todayStats.suspended
        )
    }

    private fun computePercentage(completed: Int, total: Int): Int {
        if (total <= 0) return 0
        val pct = ((completed.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        return if (completed < total && pct == 100) 99 else pct
    }

    private fun calculateSingleDayStats(
        today: LocalDate,
        treatment: Treatment,
        activeMeds: List<TreatmentMedication>,
        schedulesByMedication: Map<String, List<MedicationSchedule>>,
        plansByMedication: Map<String, List<AdministrationPlan>>,
        logs: List<MedicationLog>,
        activeAdminLogs: List<AdministrationLog>
    ): TodayStats {
        if (isDateSuspended(today, treatment.suspensions)) {
            return TodayStats(suspended = true)
        }
        val slotStates = LinkedHashMap<String, SlotStatus>()
        val timeToSlotKey = HashMap<String, String>()
        val todayKeys = HashSet<String>()
        collectDaySlots(
            date = today,
            activeMeds = activeMeds,
            schedulesByMedication = schedulesByMedication,
            plansByMedication = plansByMedication,
            slotStates = slotStates,
            timeToSlotKey = timeToSlotKey,
            trackKeys = todayKeys
        )
        foldLogsIntoSlots(
            logs = logs,
            activeAdminLogs = activeAdminLogs,
            slotStates = slotStates,
            timeToSlotKey = timeToSlotKey,
            todayIso = today.toString(),
            todayKeys = todayKeys
        )
        return buildTodayStats(today, treatment, slotStates, todayKeys)
    }

    private fun collectDaySlots(
        date: LocalDate,
        activeMeds: List<TreatmentMedication>,
        schedulesByMedication: Map<String, List<MedicationSchedule>>,
        plansByMedication: Map<String, List<AdministrationPlan>>,
        slotStates: MutableMap<String, SlotStatus>,
        timeToSlotKey: MutableMap<String, String>,
        trackKeys: MutableSet<String>?
    ) {
        val dateIso = date.toString()
        for (med in activeMeds) {
            val medPlans = plansByMedication[med.medicationId].orEmpty()
            val effectivePlan = DoseScheduleResolver.selectEffectivePlan(medPlans, date)
            if (effectivePlan != null) {
                if (effectivePlan.modality != DosingModality.PRN) {
                    val resolvedSlots = DoseScheduleResolver.resolveForDate(
                        TreatmentStatus.ACTIVE,
                        medPlans,
                        date
                    )
                    for (slot in resolvedSlots) {
                        val normTime = normalizeTime(slot.time)
                        val timeKey = buildTimeKey(med.medicationId, normTime, dateIso)
                        slotStates.putIfAbsent(timeKey, SlotStatus.PENDING)
                        timeToSlotKey[timeKey] = timeKey
                        trackKeys?.add(timeKey)
                    }
                }
            } else {
                val medSchedules = schedulesByMedication[med.medicationId].orEmpty()
                    .filter { RecordVisibility.isActive(it) }
                for (sched in medSchedules) {
                    if (!matchesDayOfWeek(date.dayOfWeek, sched.diasSemana)) continue
                    val schedKey = buildScheduleKey(med.medicationId, sched.scheduleId, dateIso)
                    val timeKey = buildTimeKey(med.medicationId, normalizeTime(sched.horaProgramada), dateIso)
                    slotStates.putIfAbsent(schedKey, SlotStatus.PENDING)
                    timeToSlotKey.putIfAbsent(timeKey, schedKey)
                    trackKeys?.add(schedKey)
                }
            }
        }
    }

    private fun foldLogsIntoSlots(
        logs: List<MedicationLog>,
        activeAdminLogs: List<AdministrationLog>,
        slotStates: MutableMap<String, SlotStatus>,
        timeToSlotKey: MutableMap<String, String>,
        todayIso: String,
        todayKeys: MutableSet<String>
    ) {
        for (log in logs) {
            val status = mapLegacyLogStatus(log.estado)
            val normTime = normalizeTime(log.horaProgramada)
            val schedKey = if (log.scheduleId.isNotBlank()) {
                buildScheduleKey(log.medicationId, log.scheduleId, log.fecha)
            } else ""
            val timeKey = if (normTime.isNotBlank()) {
                buildTimeKey(log.medicationId, normTime, log.fecha)
            } else ""

            val matchedKey = when {
                schedKey.isNotBlank() && slotStates.containsKey(schedKey) -> schedKey
                timeKey.isNotBlank() && timeToSlotKey.containsKey(timeKey) -> timeToSlotKey.getValue(timeKey)
                schedKey.isNotBlank() -> schedKey
                log.logId.isNotBlank() -> "L|${log.logId}"
                else -> "L|${log.medicationId}|$normTime|${log.fecha}"
            }

            val existing = slotStates[matchedKey]
            slotStates[matchedKey] = mergeStatus(existing, status)
            if (timeKey.isNotBlank()) {
                timeToSlotKey.putIfAbsent(timeKey, matchedKey)
            }
            if (log.fecha == todayIso) {
                todayKeys.add(matchedKey)
            }
        }

        for (adminLog in activeAdminLogs) {
            if (adminLog.prnReason.isNotBlank()) continue
            val status = mapAdminStatus(adminLog.status)
            val normTime = normalizeTime(adminLog.scheduledTime)
            val timeKey = buildTimeKey(adminLog.medicationId, normTime, adminLog.scheduledDate)
            val matchedKey = timeToSlotKey[timeKey]
                ?: if (normTime.isNotBlank() && adminLog.scheduledDate.isNotBlank()) timeKey else "A|${adminLog.logId}"
            val existing = slotStates[matchedKey]
            slotStates[matchedKey] = mergeStatus(existing, status)
            if (adminLog.scheduledDate == todayIso) {
                todayKeys.add(matchedKey)
            }
        }
    }

    private fun buildTodayStats(
        today: LocalDate,
        treatment: Treatment,
        slotStates: Map<String, SlotStatus>,
        todayKeys: Set<String>
    ): TodayStats {
        if (isDateSuspended(today, treatment.suspensions)) {
            return TodayStats(suspended = true)
        }
        if (todayKeys.isEmpty()) {
            return TodayStats()
        }
        val completed = todayKeys.count { slotStates[it] == SlotStatus.COMPLETED }
        val omitted = todayKeys.count { slotStates[it] == SlotStatus.OMITTED }
        val pending = todayKeys.count { slotStates[it] == SlotStatus.PENDING }
        val total = completed + omitted + pending
        return TodayStats(
            total = total,
            completed = completed,
            omitted = omitted,
            pending = pending,
            percentage = computePercentage(completed, total),
            suspended = false
        )
    }

    fun formatInclusiveDuration(treatment: Treatment, endDate: LocalDate = LocalDate.now()): String {
        val start = TreatmentTimeCalculator.parseDate(treatment.fechaInicio) ?: return ""
        val effectiveEnd = if (endDate.isBefore(start)) start else endDate
        val effectiveDays = TreatmentTimeCalculator.effectiveDays(start, effectiveEnd, treatment.suspensions)
        val inclusiveDays = (effectiveDays + 1L).coerceAtLeast(1L)
        return if (inclusiveDays == 1L) "1 día"
        else TreatmentTimeCalculator.formatTotalDays(inclusiveDays)
    }

    fun matchesDayOfWeek(dayOfWeek: DayOfWeek, diasSemana: List<String>): Boolean {
        if (diasSemana.isEmpty()) return false
        val normalized = diasSemana.map { normalizeText(it) }
        if ("diario" in normalized) return true
        val dayName = when (dayOfWeek) {
            DayOfWeek.MONDAY -> "lunes"
            DayOfWeek.TUESDAY -> "martes"
            DayOfWeek.WEDNESDAY -> "miercoles"
            DayOfWeek.THURSDAY -> "jueves"
            DayOfWeek.FRIDAY -> "viernes"
            DayOfWeek.SATURDAY -> "sabado"
            DayOfWeek.SUNDAY -> "domingo"
        }
        return dayName in normalized
    }

    private fun detectPrnOnly(
        treatment: Treatment,
        activeMeds: List<TreatmentMedication>,
        schedulesByMedication: Map<String, List<MedicationSchedule>>,
        plansByMedication: Map<String, List<AdministrationPlan>>
    ): Boolean {
        if (activeMeds.isEmpty()) {
            return treatment.tipoTratamiento.contains("PRN", ignoreCase = true)
        }
        val anyRegularSchedule = activeMeds.any { med ->
            val medPlans = plansByMedication[med.medicationId].orEmpty()
            if (medPlans.isNotEmpty()) {
                medPlans.any { it.modality != DosingModality.PRN }
            } else {
                schedulesByMedication[med.medicationId].orEmpty().any { RecordVisibility.isActive(it) }
            }
        }
        if (anyRegularSchedule) return false
        return treatment.tipoTratamiento.contains("PRN", ignoreCase = true) ||
            activeMeds.all { med -> plansByMedication[med.medicationId].orEmpty().all { it.modality == DosingModality.PRN } }
    }

    private fun countPrnAdministrations(
        logs: List<MedicationLog>,
        activeAdminLogs: List<AdministrationLog>
    ): Int {
        val legacyCount = logs.count { it.estado.equals("tomado", ignoreCase = true) }
        val adminCount = activeAdminLogs.count {
            it.status == AdministrationStatus.TAKEN_AS_PRESCRIBED ||
                it.status == AdministrationStatus.TAKEN_DIFFERENT_DOSE
        }
        return maxOf(legacyCount, adminCount)
    }

    private fun resolveStartDate(
        treatment: Treatment,
        logs: List<MedicationLog>,
        adminLogs: List<AdministrationLog>,
        plansByMedication: Map<String, List<AdministrationPlan>>,
        today: LocalDate
    ): LocalDate {
        TreatmentTimeCalculator.parseDate(treatment.fechaInicio)?.let { return it }
        val logDates = logs.mapNotNull { TreatmentTimeCalculator.parseDate(it.fecha) } +
            adminLogs.mapNotNull { TreatmentTimeCalculator.parseDate(it.scheduledDate) } +
            plansByMedication.values.flatten().mapNotNull { TreatmentTimeCalculator.parseDate(it.effectiveFromDate) }
        return logDates.minOrNull() ?: today
    }

    private fun resolveFinitePlanEndDate(
        activeMeds: List<TreatmentMedication>,
        plansByMedication: Map<String, List<AdministrationPlan>>,
        schedulesByMedication: Map<String, List<MedicationSchedule>>
    ): LocalDate? {
        if (activeMeds.isEmpty()) return null
        val medEndDates = mutableListOf<LocalDate>()
        for (med in activeMeds) {
            val plans = plansByMedication[med.medicationId].orEmpty()
            if (plans.isEmpty()) {
                if (schedulesByMedication[med.medicationId].orEmpty().any { RecordVisibility.isActive(it) }) {
                    return null
                }
                continue
            }
            val medEnd = when {
                plans.all { it.modality == DosingModality.PRN } -> null
                plans.all { it.modality == DosingModality.CUSTOM_CALENDAR } ->
                    plans.flatMap { it.customEntries }.mapNotNull { TreatmentTimeCalculator.parseDate(it.date) }.maxOrNull()
                plans.all { it.modality == DosingModality.PROGRESSIVE || it.modality == DosingModality.PHASED } -> {
                    val allPhasesBounded = plans.all { p -> p.phases.isNotEmpty() && p.phases.all { !it.endDate.isNullOrBlank() } }
                    if (allPhasesBounded) {
                        plans.flatMap { it.phases }.mapNotNull { TreatmentTimeCalculator.parseDate(it.endDate) }.maxOrNull()
                    } else null
                }
                else -> plans.mapNotNull { TreatmentTimeCalculator.parseDate(it.effectiveUntilDate) }.maxOrNull()
            }
            if (medEnd == null && !plans.all { it.modality == DosingModality.PRN }) {
                return null
            }
            if (medEnd != null) medEndDates += medEnd
        }
        return medEndDates.maxOrNull()
    }

    private fun maxDateOfLogsOrToday(
        logs: List<MedicationLog>,
        adminLogs: List<AdministrationLog>,
        today: LocalDate
    ): LocalDate {
        val dates = logs.mapNotNull { TreatmentTimeCalculator.parseDate(it.fecha) } +
            adminLogs.mapNotNull { TreatmentTimeCalculator.parseDate(it.scheduledDate) } +
            listOf(today)
        return dates.maxOrNull() ?: today
    }

    private fun countFutureScheduledSlotsFast(
        fromExclusive: LocalDate,
        toInclusive: LocalDate,
        suspensions: List<TreatmentSuspension>,
        medications: List<TreatmentMedication>,
        schedulesByMedication: Map<String, List<MedicationSchedule>>,
        plansByMedication: Map<String, List<AdministrationPlan>>
    ): Int {
        val start = fromExclusive.plusDays(1)
        if (start.isAfter(toInclusive)) return 0
        val days = ChronoUnit.DAYS.between(start, toInclusive) + 1L
        val suspendedDays = TreatmentTimeCalculator.effectiveDays(start, toInclusive.plusDays(1), suspensions)
        val activeDays = suspendedDays.coerceAtLeast(0L)
        if (activeDays == 0L) return 0

        var slotsPerWeek = 0.0
        for (med in medications) {
            if (plansByMedication[med.medicationId].orEmpty().isNotEmpty()) continue
            val medSchedules = schedulesByMedication[med.medicationId].orEmpty()
                .filter { RecordVisibility.isActive(it) }
            for (sched in medSchedules) {
                val perWeek = if (sched.diasSemana.any { normalizeText(it) == "diario" }) {
                    7.0
                } else {
                    DayOfWeek.entries.count { matchesDayOfWeek(it, sched.diasSemana) }.toDouble()
                }
                slotsPerWeek += perWeek
            }
        }
        val weeksFactor = activeDays.toDouble() / 7.0
        val estimated = kotlin.math.round(slotsPerWeek * weeksFactor).toInt()
        return if (days > 0 && slotsPerWeek > 0.0 && estimated == 0) 1 else estimated
    }

    private fun isDateSuspended(date: LocalDate, suspensions: List<TreatmentSuspension>): Boolean {
        for (period in suspensions) {
            val from = TreatmentTimeCalculator.parseDate(period.fromDate) ?: continue
            val to = if (period.indefinite || period.toDate.isBlank()) null
            else TreatmentTimeCalculator.parseDate(period.toDate)
            if (!date.isBefore(from) && (to == null || !date.isAfter(to))) {
                return true
            }
        }
        return false
    }

    fun isCompletedEstado(estado: String?): Boolean =
        estado.orEmpty().trim().lowercase() in setOf("tomado", "tomada")

    fun isOmittedEstado(estado: String?): Boolean =
        estado.orEmpty().trim().lowercase() in setOf(
            "olvidado", "no_tomado", "no tomado", "no_tomada", "no tomada", "omitida", "omitido"
        )

    fun isPendingEstado(estado: String?): Boolean {
        val norm = estado.orEmpty().trim().lowercase()
        return norm.isNotBlank() && !isCompletedEstado(norm) && !isOmittedEstado(norm)
    }

    /**
     * Calcula el cumplimiento real agregado de tratamientos hasta el momento actual:
     * porcentaje = (eventos completados / eventos programados y vencidos) * 100.
     * - Excluye tratamientos archivados o eliminados, medicamentos archivados y horarios archivados.
     * - No cuenta eventos futuros (fechas posteriores o tomas de hoy cuya hora aún no llega y siguen pendientes)
     *   como incumplimientos.
     * - Respeta fechas de inicio, finalización, completado, suspensiones y frecuencias.
     * - Deduplica eventos combinando medication_log y administration_logs vigentes.
     */
    fun calculateCompliance(
        inputs: List<TreatmentComplianceInput>,
        today: LocalDate = LocalDate.now(),
        currentTime: LocalTime = LocalTime.now()
    ): TreatmentComplianceSummary {
        val eligibleInputs = inputs
            .distinctBy { it.treatment.treatmentId }
            .filter { input ->
                val tr = input.treatment
                RecordVisibility.isActive(tr) && !tr.estado.equals("Archivado", ignoreCase = true)
            }

        if (eligibleInputs.isEmpty()) {
            return TreatmentComplianceSummary(status = TreatmentComplianceStatus.NO_TREATMENTS)
        }

        var totalCompleted = 0
        var totalDue = 0
        var totalPendingDue = 0
        var totalOmitted = 0
        var totalFutureScheduled = 0
        var evaluableTreatments = 0
        var unscheduledOrPrnTreatments = 0
        var totalPrnAdmins = 0

        for (input in eligibleInputs) {
            val outcome = evaluateSingleTreatmentDueCompliance(input, today, currentTime)
            totalCompleted += outcome.completed
            totalDue += outcome.dueTotal
            totalPendingDue += outcome.pendingDue
            totalOmitted += outcome.omitted
            totalFutureScheduled += outcome.futureScheduled
            totalPrnAdmins += outcome.prnAdministrations
            if (outcome.hasScheduleOrDueData) {
                evaluableTreatments++
            } else {
                unscheduledOrPrnTreatments++
            }
        }

        val status = when {
            totalDue > 0 -> TreatmentComplianceStatus.EVALUABLE
            totalFutureScheduled > 0 -> TreatmentComplianceStatus.NO_DUE_EVENTS_YET
            else -> TreatmentComplianceStatus.NO_SCHEDULE_OR_PRN
        }

        val percentage = if (totalDue > 0) computePercentage(totalCompleted, totalDue) else 0

        return TreatmentComplianceSummary(
            status = status,
            percentage = percentage,
            completedEvents = totalCompleted,
            dueScheduledEvents = totalDue,
            pendingDueEvents = totalPendingDue,
            omittedEvents = totalOmitted,
            futureScheduledEvents = totalFutureScheduled,
            evaluableTreatmentsCount = evaluableTreatments,
            unscheduledOrPrnTreatmentsCount = unscheduledOrPrnTreatments,
            activeTreatmentsCount = eligibleInputs.size,
            prnAdministrationsCount = totalPrnAdmins
        )
    }

    /**
     * Calcula el resumen y cumplimiento estrictamente para el día de HOY (sin acumular
     * eventos históricos pendientes/vencidos de días anteriores).
     */
    fun calculateTodayCompliance(
        inputs: List<TreatmentComplianceInput>,
        today: LocalDate = LocalDate.now(),
        currentTime: LocalTime = LocalTime.now()
    ): TreatmentComplianceSummary {
        val eligibleInputs = inputs
            .distinctBy { it.treatment.treatmentId }
            .filter { input ->
                val tr = input.treatment
                RecordVisibility.isActive(tr) && !tr.estado.equals("Archivado", ignoreCase = true)
            }

        if (eligibleInputs.isEmpty()) {
            return TreatmentComplianceSummary(status = TreatmentComplianceStatus.NO_TREATMENTS)
        }

        val todayIso = today.toString()
        var totalCompleted = 0
        var totalPendingDue = 0
        var totalOmitted = 0
        var totalFutureToday = 0
        var evaluableTreatments = 0
        var unscheduledOrPrnTreatments = 0
        var totalPrnAdminsToday = 0

        for (input in eligibleInputs) {
            val treatment = input.treatment
            val activeMeds = input.medications.filter { RecordVisibility.isActive(it) }
            val archivedMedIds = input.medications.filter { !RecordVisibility.isActive(it) }.map { it.medicationId }.toSet()
            val activeAdminLogs = input.adminLogs.filter { it.supersededByLogId == null }
            val suspensions = effectiveSuspensions(treatment)

            val isPrnOnly = detectPrnOnly(treatment, activeMeds, input.schedulesByMedication, input.plansByMedication)
            if (isPrnOnly) {
                val todayLogs = input.logs.filter { it.fecha == todayIso }
                val todayAdminLogs = activeAdminLogs.filter { it.scheduledDate == todayIso }
                totalPrnAdminsToday += countPrnAdministrations(todayLogs, todayAdminLogs)
                unscheduledOrPrnTreatments++
                continue
            }

            val startDate = resolveStartDate(treatment, input.logs, activeAdminLogs, input.plansByMedication, today)
            val explicitEndDate = TreatmentTimeCalculator.parseDate(treatment.fechaFin)
            val finitePlanEnd = resolveFinitePlanEndDate(activeMeds, input.plansByMedication, input.schedulesByMedication)
            val finalizedEndDate = when {
                treatment.estado.equals("Completado", ignoreCase = true) ->
                    TreatmentTimeCalculator.parseDate(treatment.completedDate)
                        ?: TreatmentTimeCalculator.parseDate(treatment.finalizedAt)
                        ?: explicitEndDate
                treatment.estado.equals("Finalizado", ignoreCase = true) ->
                    TreatmentTimeCalculator.parseDate(treatment.finalizedAt)
                        ?: explicitEndDate
                else -> explicitEndDate ?: finitePlanEnd
            }
            val inDateRange = !today.isBefore(startDate) && (finalizedEndDate == null || !today.isAfter(finalizedEndDate))
            val suspendedToday = isDateSuspended(today, suspensions) ||
                (treatment.estado.equals("Suspendido", ignoreCase = true) && suspensions.isEmpty())

            val slotStates = LinkedHashMap<String, SlotStatus>()
            val timeToSlotKey = HashMap<String, String>()
            val slotTimesByKey = HashMap<String, String>()
            val todaySlotKeys = HashSet<String>()

            if (inDateRange && !suspendedToday) {
                collectDaySlotsForCompliance(
                    date = today,
                    activeMeds = activeMeds,
                    schedulesByMedication = input.schedulesByMedication,
                    plansByMedication = input.plansByMedication,
                    slotStates = slotStates,
                    timeToSlotKey = timeToSlotKey,
                    slotTimesByKey = slotTimesByKey,
                    todayKeys = todaySlotKeys
                )
            }

            val todayOnlyLogs = input.logs.filter { it.fecha == todayIso }
            val todayOnlyAdminLogs = activeAdminLogs.filter { it.scheduledDate == todayIso }
            if (todayOnlyLogs.isNotEmpty() || todayOnlyAdminLogs.isNotEmpty()) {
                foldLogsIntoDueSlots(
                    logs = todayOnlyLogs,
                    activeAdminLogs = todayOnlyAdminLogs,
                    archivedMedIds = archivedMedIds,
                    slotStates = slotStates,
                    timeToSlotKey = timeToSlotKey,
                    today = today,
                    maxEvaluatedDate = today
                )
            }

            var hasAnyToday = false
            for ((key, status) in slotStates) {
                hasAnyToday = true
                val slotTime = slotTimesByKey[key]?.let { parseTimeOrNull(it) }
                val isNotDueYetToday = slotTime != null && slotTime.isAfter(currentTime)
                when {
                    status == SlotStatus.COMPLETED -> totalCompleted++
                    status == SlotStatus.OMITTED -> totalOmitted++
                    isNotDueYetToday -> totalFutureToday++
                    else -> totalPendingDue++
                }
            }
            if (hasAnyToday) evaluableTreatments++ else unscheduledOrPrnTreatments++
        }

        val totalDue = totalCompleted + totalOmitted + totalPendingDue
        val status = when {
            totalDue > 0 -> TreatmentComplianceStatus.EVALUABLE
            totalFutureToday > 0 -> TreatmentComplianceStatus.NO_DUE_EVENTS_YET
            else -> TreatmentComplianceStatus.NO_SCHEDULE_OR_PRN
        }
        val percentage = if (totalDue > 0) computePercentage(totalCompleted, totalDue) else 0

        return TreatmentComplianceSummary(
            status = status,
            percentage = percentage,
            completedEvents = totalCompleted,
            dueScheduledEvents = totalDue,
            pendingDueEvents = totalPendingDue,
            omittedEvents = totalOmitted,
            futureScheduledEvents = totalFutureToday,
            evaluableTreatmentsCount = evaluableTreatments,
            unscheduledOrPrnTreatmentsCount = unscheduledOrPrnTreatments,
            activeTreatmentsCount = eligibleInputs.size,
            prnAdministrationsCount = totalPrnAdminsToday
        )
    }

    private data class SingleDueOutcome(
        val completed: Int = 0,
        val omitted: Int = 0,
        val pendingDue: Int = 0,
        val futureScheduled: Int = 0,
        val prnAdministrations: Int = 0,
        val hasScheduleOrDueData: Boolean = false
    ) {
        val dueTotal: Int get() = completed + omitted + pendingDue
    }

    private fun evaluateSingleTreatmentDueCompliance(
        input: TreatmentComplianceInput,
        today: LocalDate,
        currentTime: LocalTime
    ): SingleDueOutcome {
        val treatment = input.treatment
        val activeMeds = input.medications.filter { RecordVisibility.isActive(it) }
        val archivedMedIds = input.medications.filter { !RecordVisibility.isActive(it) }.map { it.medicationId }.toSet()
        val activeAdminLogs = input.adminLogs.filter { it.supersededByLogId == null }
        val suspensions = effectiveSuspensions(treatment)
        val todayIso = today.toString()

        val isPrnOnly = detectPrnOnly(treatment, activeMeds, input.schedulesByMedication, input.plansByMedication)
        if (isPrnOnly) {
            val prnCount = countPrnAdministrations(input.logs, activeAdminLogs)
            return SingleDueOutcome(
                prnAdministrations = prnCount,
                hasScheduleOrDueData = false
            )
        }

        val hasRegularConfig = activeMeds.any { med ->
            val medPlans = input.plansByMedication[med.medicationId].orEmpty()
            val medSchedules = input.schedulesByMedication[med.medicationId].orEmpty().filter { RecordVisibility.isActive(it) }
            medPlans.any { it.modality != DosingModality.PRN } || medSchedules.isNotEmpty()
        }

        val isCompletedWithSnapshot = treatment.estado.equals("Completado", ignoreCase = true) &&
            treatment.completionRecorded &&
            treatment.completionTotalSessions > 0

        if (!hasRegularConfig && input.logs.isEmpty() && activeAdminLogs.isEmpty()) {
            return if (isCompletedWithSnapshot) {
                SingleDueOutcome(
                    completed = treatment.completionCompletedSessions.coerceAtLeast(0),
                    omitted = 0,
                    pendingDue = (treatment.completionTotalSessions - treatment.completionCompletedSessions).coerceAtLeast(0),
                    hasScheduleOrDueData = true
                )
            } else {
                SingleDueOutcome(hasScheduleOrDueData = false)
            }
        }

        val startDate = resolveStartDate(treatment, input.logs, activeAdminLogs, input.plansByMedication, today)
        val explicitEndDate = TreatmentTimeCalculator.parseDate(treatment.fechaFin)
        val finitePlanEnd = resolveFinitePlanEndDate(activeMeds, input.plansByMedication, input.schedulesByMedication)
        val finalizedEndDate = when {
            treatment.estado.equals("Completado", ignoreCase = true) ->
                TreatmentTimeCalculator.parseDate(treatment.completedDate)
                    ?: TreatmentTimeCalculator.parseDate(treatment.finalizedAt)
                    ?: explicitEndDate
            treatment.estado.equals("Finalizado", ignoreCase = true) ->
                TreatmentTimeCalculator.parseDate(treatment.finalizedAt)
                    ?: explicitEndDate
                    ?: today
            else -> explicitEndDate ?: finitePlanEnd
        }

        val dueRangeEnd = if (finalizedEndDate != null && finalizedEndDate.isBefore(today)) finalizedEndDate else today

        // Si el tratamiento aún no inicia (fechaInicio > today), no hay eventos vencidos; contar futuros programados.
        if (startDate.isAfter(dueRangeEnd)) {
            val upcomingHorizonEnd = finalizedEndDate?.let { minOf(it, startDate.plusDays(30)) } ?: startDate.plusDays(30)
            val upcomingSlots = countUpcomingWindowSlots(
                fromInclusive = startDate,
                toInclusive = upcomingHorizonEnd,
                suspensions = suspensions,
                medications = activeMeds,
                schedulesByMedication = input.schedulesByMedication,
                plansByMedication = input.plansByMedication
            )
            // Aun si tuviera administraciones anticipadas ya registradas, respetarlas en el numerador.
            val earlySlotStates = LinkedHashMap<String, SlotStatus>()
            foldLogsIntoDueSlots(
                logs = input.logs,
                activeAdminLogs = activeAdminLogs,
                archivedMedIds = archivedMedIds,
                slotStates = earlySlotStates,
                timeToSlotKey = HashMap(),
                today = today,
                maxEvaluatedDate = today
            )
            val earlyCompleted = earlySlotStates.values.count { it == SlotStatus.COMPLETED }
            val earlyOmitted = earlySlotStates.values.count { it == SlotStatus.OMITTED }
            return SingleDueOutcome(
                completed = earlyCompleted,
                omitted = earlyOmitted,
                pendingDue = 0,
                futureScheduled = maxOf(upcomingSlots, if (hasRegularConfig) 1 else 0),
                hasScheduleOrDueData = hasRegularConfig || earlyCompleted > 0 || earlyOmitted > 0
            )
        }

        val slotStates = LinkedHashMap<String, SlotStatus>()
        val timeToSlotKey = HashMap<String, String>()
        val slotTimesByKey = HashMap<String, String>()
        val todaySlotKeys = HashSet<String>()

        val spanDays = ChronoUnit.DAYS.between(startDate, dueRangeEnd)
        val directStartDate = if (spanDays > 1095L) dueRangeEnd.minusDays(1095L) else startDate

        var preWindowEstimatedPending = 0
        if (directStartDate.isAfter(startDate)) {
            preWindowEstimatedPending = countFutureScheduledSlotsFast(
                fromExclusive = startDate.minusDays(1),
                toInclusive = directStartDate.minusDays(1),
                suspensions = suspensions,
                medications = activeMeds,
                schedulesByMedication = input.schedulesByMedication,
                plansByMedication = input.plansByMedication
            )
        }

        var d = directStartDate
        while (!d.isAfter(dueRangeEnd)) {
            val suspendedDay = isDateSuspended(d, suspensions) ||
                (d == today && treatment.estado.equals("Suspendido", ignoreCase = true) && suspensions.isEmpty())
            if (!suspendedDay) {
                collectDaySlotsForCompliance(
                    date = d,
                    activeMeds = activeMeds,
                    schedulesByMedication = input.schedulesByMedication,
                    plansByMedication = input.plansByMedication,
                    slotStates = slotStates,
                    timeToSlotKey = timeToSlotKey,
                    slotTimesByKey = slotTimesByKey,
                    todayKeys = if (d == today) todaySlotKeys else null
                )
            }
            d = d.plusDays(1)
        }

        foldLogsIntoDueSlots(
            logs = input.logs,
            activeAdminLogs = activeAdminLogs,
            archivedMedIds = archivedMedIds,
            slotStates = slotStates,
            timeToSlotKey = timeToSlotKey,
            today = today,
            maxEvaluatedDate = dueRangeEnd
        )

        var completed = 0
        var omitted = 0
        var pendingDue = 0
        var futureTodayPending = 0

        for ((key, status) in slotStates) {
            val isTodaySlot = key in todaySlotKeys || key.endsWith("|$todayIso")
            val slotTime = slotTimesByKey[key]?.let { parseTimeOrNull(it) }
            val isNotDueYetToday = isTodaySlot && slotTime != null && slotTime.isAfter(currentTime)
            when {
                status == SlotStatus.COMPLETED -> completed++
                status == SlotStatus.OMITTED -> omitted++
                isNotDueYetToday -> futureTodayPending++
                else -> pendingDue++
            }
        }
        pendingDue += preWindowEstimatedPending

        // Si ya está marcado como Completado 100% oficialmente y no hubo omisiones registradas en logs,
        // no penalizar por desfase si la colección de logs no trajo historial previo.
        if (isCompletedWithSnapshot && (completed + omitted + pendingDue == 0)) {
            completed = treatment.completionCompletedSessions.coerceAtLeast(0)
            pendingDue = (treatment.completionTotalSessions - completed).coerceAtLeast(0)
        }

        // Estimar eventos futuros más allá de hoy (solo para informar estado NO_DUE_EVENTS_YET si dueTotal == 0).
        var futureBeyondToday = 0
        val horizonAfterDue = dueRangeEnd.plusDays(1)
        if (finalizedEndDate == null || !finalizedEndDate.isBefore(horizonAfterDue)) {
            val windowEnd = finalizedEndDate?.let { minOf(it, dueRangeEnd.plusDays(14)) } ?: dueRangeEnd.plusDays(14)
            futureBeyondToday = countUpcomingWindowSlots(
                fromInclusive = horizonAfterDue,
                toInclusive = windowEnd,
                suspensions = suspensions,
                medications = activeMeds,
                schedulesByMedication = input.schedulesByMedication,
                plansByMedication = input.plansByMedication
            )
        }

        val totalFuture = futureTodayPending + futureBeyondToday
        return SingleDueOutcome(
            completed = completed,
            omitted = omitted,
            pendingDue = pendingDue,
            futureScheduled = totalFuture,
            hasScheduleOrDueData = hasRegularConfig || (completed + omitted + pendingDue > 0) || totalFuture > 0
        )
    }

    private fun effectiveSuspensions(treatment: Treatment): List<TreatmentSuspension> {
        val list = treatment.suspensions.toMutableList()
        if (treatment.estado.equals("Suspendido", ignoreCase = true) && treatment.suspendedFrom.isNotBlank()) {
            list += TreatmentSuspension(
                fromDate = treatment.suspendedFrom,
                toDate = treatment.suspendedUntil,
                indefinite = treatment.suspendedIndefinite,
                reason = treatment.suspendReason
            )
        }
        return list
    }

    private fun collectDaySlotsForCompliance(
        date: LocalDate,
        activeMeds: List<TreatmentMedication>,
        schedulesByMedication: Map<String, List<MedicationSchedule>>,
        plansByMedication: Map<String, List<AdministrationPlan>>,
        slotStates: MutableMap<String, SlotStatus>,
        timeToSlotKey: MutableMap<String, String>,
        slotTimesByKey: MutableMap<String, String>,
        todayKeys: MutableSet<String>?
    ) {
        val dateIso = date.toString()
        for (med in activeMeds) {
            val medPlans = plansByMedication[med.medicationId].orEmpty()
            val effectivePlan = DoseScheduleResolver.selectEffectivePlan(medPlans, date)
            if (effectivePlan != null) {
                if (effectivePlan.modality != DosingModality.PRN) {
                    val resolvedSlots = DoseScheduleResolver.resolveForDate(
                        TreatmentStatus.ACTIVE,
                        medPlans,
                        date
                    )
                    for (slot in resolvedSlots) {
                        val normTime = normalizeTime(slot.time)
                        val timeKey = buildTimeKey(med.medicationId, normTime, dateIso)
                        slotStates.putIfAbsent(timeKey, SlotStatus.PENDING)
                        timeToSlotKey[timeKey] = timeKey
                        slotTimesByKey.putIfAbsent(timeKey, normTime)
                        todayKeys?.add(timeKey)
                    }
                }
            } else {
                val medSchedules = schedulesByMedication[med.medicationId].orEmpty()
                    .filter { RecordVisibility.isActive(it) }
                for (sched in medSchedules) {
                    if (!matchesDayOfWeek(date.dayOfWeek, sched.diasSemana)) continue
                    val normTime = normalizeTime(sched.horaProgramada)
                    val schedKey = buildScheduleKey(med.medicationId, sched.scheduleId, dateIso)
                    val timeKey = buildTimeKey(med.medicationId, normTime, dateIso)
                    slotStates.putIfAbsent(schedKey, SlotStatus.PENDING)
                    timeToSlotKey.putIfAbsent(timeKey, schedKey)
                    slotTimesByKey.putIfAbsent(schedKey, normTime)
                    todayKeys?.add(schedKey)
                }
            }
        }
    }

    private fun foldLogsIntoDueSlots(
        logs: List<MedicationLog>,
        activeAdminLogs: List<AdministrationLog>,
        archivedMedIds: Set<String>,
        slotStates: MutableMap<String, SlotStatus>,
        timeToSlotKey: MutableMap<String, String>,
        today: LocalDate,
        maxEvaluatedDate: LocalDate
    ) {
        for (log in logs) {
            val status = mapLegacyLogStatus(log.estado)
            val parsedDate = TreatmentTimeCalculator.parseDate(log.fecha)
            if (parsedDate != null) {
                if (parsedDate.isAfter(today)) continue
                if (status == SlotStatus.PENDING && parsedDate.isAfter(maxEvaluatedDate)) continue
            }
            val isoDate = parsedDate?.toString() ?: log.fecha.trim()
            val normTime = normalizeTime(log.horaProgramada)
            val schedKey = if (log.scheduleId.isNotBlank()) buildScheduleKey(log.medicationId, log.scheduleId, isoDate) else ""
            val timeKey = if (normTime.isNotBlank()) buildTimeKey(log.medicationId, normTime, isoDate) else ""

            val existingMatchKey = when {
                schedKey.isNotBlank() && slotStates.containsKey(schedKey) -> schedKey
                timeKey.isNotBlank() && timeToSlotKey.containsKey(timeKey) -> timeToSlotKey.getValue(timeKey)
                else -> null
            }

            if (existingMatchKey == null && log.medicationId in archivedMedIds && status == SlotStatus.PENDING) {
                continue
            }

            val matchedKey = existingMatchKey ?: when {
                schedKey.isNotBlank() -> schedKey
                log.logId.isNotBlank() -> "L|${log.logId}"
                else -> "L|${log.medicationId}|$normTime|$isoDate"
            }
            slotStates[matchedKey] = mergeStatus(slotStates[matchedKey], status)
            if (timeKey.isNotBlank()) {
                timeToSlotKey.putIfAbsent(timeKey, matchedKey)
            }
        }

        for (adminLog in activeAdminLogs) {
            if (adminLog.prnReason.isNotBlank()) continue
            val status = mapAdminStatus(adminLog.status)
            val parsedDate = TreatmentTimeCalculator.parseDate(adminLog.scheduledDate)
            if (parsedDate != null) {
                if (parsedDate.isAfter(today)) continue
                if (status == SlotStatus.PENDING && parsedDate.isAfter(maxEvaluatedDate)) continue
            }
            val isoDate = parsedDate?.toString() ?: adminLog.scheduledDate.trim()
            val normTime = normalizeTime(adminLog.scheduledTime)
            val timeKey = buildTimeKey(adminLog.medicationId, normTime, isoDate)
            val existingMatchKey = timeToSlotKey[timeKey]
            if (existingMatchKey == null && adminLog.medicationId in archivedMedIds && status == SlotStatus.PENDING) {
                continue
            }
            val matchedKey = existingMatchKey
                ?: if (normTime.isNotBlank() && isoDate.isNotBlank()) timeKey else "A|${adminLog.logId}"
            slotStates[matchedKey] = mergeStatus(slotStates[matchedKey], status)
        }
    }

    private fun countUpcomingWindowSlots(
        fromInclusive: LocalDate,
        toInclusive: LocalDate,
        suspensions: List<TreatmentSuspension>,
        medications: List<TreatmentMedication>,
        schedulesByMedication: Map<String, List<MedicationSchedule>>,
        plansByMedication: Map<String, List<AdministrationPlan>>
    ): Int {
        if (toInclusive.isBefore(fromInclusive)) return 0
        val tempSlots = LinkedHashMap<String, SlotStatus>()
        val tempTimeMap = HashMap<String, String>()
        var d = fromInclusive
        while (!d.isAfter(toInclusive)) {
            if (!isDateSuspended(d, suspensions)) {
                collectDaySlots(
                    date = d,
                    activeMeds = medications,
                    schedulesByMedication = schedulesByMedication,
                    plansByMedication = plansByMedication,
                    slotStates = tempSlots,
                    timeToSlotKey = tempTimeMap,
                    trackKeys = null
                )
            }
            d = d.plusDays(1)
        }
        return tempSlots.size
    }

    private fun parseTimeOrNull(raw: String): LocalTime? {
        val cleaned = raw.trim()
            .replace("a. m.", "AM", ignoreCase = true)
            .replace("p. m.", "PM", ignoreCase = true)
            .replace("a.m.", "AM", ignoreCase = true)
            .replace("p.m.", "PM", ignoreCase = true)
        if (cleaned.isBlank()) return null
        val patterns = listOf("HH:mm", "H:mm", "hh:mm a", "h:mm a")
        for (p in patterns) {
            runCatching {
                return LocalTime.parse(cleaned.uppercase(), DateTimeFormatter.ofPattern(p, java.util.Locale.ENGLISH))
            }
        }
        return null
    }

    private fun mapLegacyLogStatus(estado: String): SlotStatus = when (estado.trim().lowercase()) {
        "tomado", "tomada" -> SlotStatus.COMPLETED
        "olvidado", "no_tomado", "no tomado", "no_tomada", "no tomada", "omitida", "omitido" -> SlotStatus.OMITTED
        else -> SlotStatus.PENDING
    }

    private fun mapAdminStatus(status: AdministrationStatus): SlotStatus = when (status) {
        AdministrationStatus.TAKEN_AS_PRESCRIBED, AdministrationStatus.TAKEN_DIFFERENT_DOSE -> SlotStatus.COMPLETED
        AdministrationStatus.NOT_TAKEN, AdministrationStatus.CANCELLED -> SlotStatus.OMITTED
        AdministrationStatus.PENDING -> SlotStatus.PENDING
    }

    private fun mergeStatus(current: SlotStatus?, incoming: SlotStatus): SlotStatus = when {
        current == null -> incoming
        current == SlotStatus.COMPLETED || incoming == SlotStatus.COMPLETED -> SlotStatus.COMPLETED
        current == SlotStatus.OMITTED || incoming == SlotStatus.OMITTED -> SlotStatus.OMITTED
        else -> SlotStatus.PENDING
    }

    private fun buildScheduleKey(medId: String, scheduleId: String, dateIso: String): String =
        "S|$medId|$scheduleId|$dateIso"

    private fun buildTimeKey(medId: String, normalizedTime: String, dateIso: String): String =
        "T|$medId|$normalizedTime|$dateIso"

    private fun normalizeTime(time: String): String {
        val parsed = parseTimeOrNull(time)
        return parsed?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: time.trim()
    }

    private fun normalizeText(input: String): String {
        val decomposed = Normalizer.normalize(input.trim().lowercase(), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }
}
