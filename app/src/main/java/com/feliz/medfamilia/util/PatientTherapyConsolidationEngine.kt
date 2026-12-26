package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyCostMode
import com.feliz.medfamilia.data.model.TherapyPayment
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.TherapySessionStatus
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.data.model.TherapyWeeklySlot
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

enum class AgendaTimeBucket(val label: String) {
    ALL("Todos los horarios"),
    MORNING("Mañana (00:00–11:59)"),
    AFTERNOON("Tarde (12:00–17:59)"),
    EVENING("Noche (18:00–23:59)")
}

data class TherapyTimeConflict(
    val conflictKey: String,
    val patientKey: String,
    val patientName: String,
    val dateIso: String,
    val dayOfWeekLabel: String,
    val overlapStartTime: String,
    val overlapEndTime: String,
    val overlapMinutes: Int,
    val sessionAId: String,
    val sessionBId: String,
    val therapyAId: String,
    val therapyAName: String,
    val therapistAName: String,
    val timeRangeA: String,
    val therapyBId: String,
    val therapyBName: String,
    val therapistBName: String,
    val timeRangeB: String,
    val isProjected: Boolean = false
)

data class PatientTherapyAgendaFilter(
    val patientId: String = "",
    val patientNameFallback: String = "",
    val therapyId: String = "",
    val therapistName: String = "",
    val dayOfWeek: Int? = null, // 1..7 (Lunes..Domingo)
    val dateIso: String = "",   // yyyy-MM-dd
    val timeBucket: AgendaTimeBucket = AgendaTimeBucket.ALL,
    val hourQuery: String = "", // Ej: "08:00" o "10"
    val sessionStatus: String = "" // "" | PENDING | COMPLETED | NOT_COMPLETED | CANCELLED | RESCHEDULED
) {
    val hasActiveFilters: Boolean
        get() = therapyId.isNotBlank() ||
            therapistName.isNotBlank() ||
            dayOfWeek != null ||
            dateIso.isNotBlank() ||
            timeBucket != AgendaTimeBucket.ALL ||
            hourQuery.isNotBlank() ||
            sessionStatus.isNotBlank()
}

data class PatientTherapyAgendaRow(
    val session: TherapySession,
    val therapy: Therapy?,
    val therapyName: String,
    val therapyType: String,
    val patientKey: String,
    val patientName: String,
    val therapistName: String,
    val dayOfWeek: Int,
    val dayOfWeekLabel: String,
    val scheduledDate: String,
    val dateDisplay: String,
    val startTime: String,
    val endTime: String,
    val timeRangeLabel: String,
    val status: TherapySessionStatus,
    val conflictingWithNames: List<String> = emptyList(),
    val hasConflict: Boolean = false
)

data class CurrencyFinancialTotal(
    val currency: String,
    val totalInvestment: Double,
    val totalPaid: Double,
    val totalPending: Double
)

data class PatientTherapyCardSummary(
    val therapy: Therapy,
    val therapyName: String,
    val professionalDisplay: String,
    val status: TherapyStatus,
    val statusLabel: String,
    val nextSessionLabel: String,
    val completedCount: Int,
    val pendingCount: Int,
    val notCompletedCount: Int,
    val plannedTotal: Int,
    val progressPercent: Double,
    val progressLabel: String,
    val totalCost: Double,
    val totalPaid: Double,
    val pendingBalance: Double,
    val currency: String,
    val canViewCosts: Boolean,
    val scheduleSummary: String
)

data class PatientConsolidatedTherapyStats(
    val patientKey: String,
    val patientName: String,
    val totalTherapiesCount: Int,
    val activeTherapiesCount: Int,
    val pausedTherapiesCount: Int,
    val finishedTherapiesCount: Int,
    val cancelledTherapiesCount: Int,
    val archivedTherapiesCount: Int,
    val totalScheduledSessions: Int,
    val totalCompletedSessions: Int,
    val totalNotCompletedSessions: Int,
    val totalPendingSessions: Int,
    val totalCancelledSessions: Int,
    val overallCompliancePercent: Double,
    val overallComplianceLabel: String,
    val currencyTotals: List<CurrencyFinancialTotal>,
    val primaryCurrency: String,
    val totalInvestment: Double,
    val totalPaid: Double,
    val totalPending: Double,
    val canViewAnyCosts: Boolean,
    val conflictCount: Int,
    val conflicts: List<TherapyTimeConflict>
)

data class PatientPanelBundle(
    val stats: PatientConsolidatedTherapyStats,
    val cards: List<PatientTherapyCardSummary>,
    val conflicts: List<TherapyTimeConflict>
)

object PatientTherapyConsolidationEngine {

    fun allTherapistNames(therapy: Therapy): List<String> =
        (listOf(therapy.therapistName) + therapy.additionalTherapists)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }

    fun allTherapistsDisplay(therapy: Therapy): String =
        allTherapistNames(therapy).joinToString(", ")

    fun formatScheduleSummary(therapy: Therapy): String {
        val slots = if (therapy.weeklySlots.isNotEmpty()) {
            therapy.weeklySlots.sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }))
                .map { "${TherapyEngine.dayNumberShort(it.dayOfWeek)} ${it.startTime}-${it.endTime}" }
        } else {
            therapy.daysOfWeek.sorted().map { TherapyEngine.dayNumberShort(it) }
        }
        return slots.distinct().joinToString(" · ")
    }

    fun normalizePatientKey(patientId: String, patientName: String): String {
        val pid = patientId.trim()
        if (pid.isNotBlank()) return "id:$pid"
        val normName = ListOrganizationEngine.normalizeText(patientName)
        return if (normName.isNotBlank()) "name:$normName" else ""
    }

    fun matchesPatient(
        itemPatientId: String,
        itemPatientName: String,
        targetPatientId: String,
        targetPatientName: String
    ): Boolean {
        val pid = targetPatientId.trim()
        val pNameNorm = ListOrganizationEngine.normalizeText(targetPatientName)
        if (pid.isBlank() && pNameNorm.isBlank()) return true
        if (pid.isNotBlank() && itemPatientId.trim() == pid) return true
        if (pNameNorm.isNotBlank() && itemPatientId.isBlank() && ListOrganizationEngine.normalizeText(itemPatientName) == pNameNorm) return true
        if (pid.isBlank() && pNameNorm.isNotBlank() && ListOrganizationEngine.normalizeText(itemPatientName) == pNameNorm) return true
        return false
    }

    private fun parseMinutesOfDay(hhmm: String, fallbackMinutes: Int): Int {
        val parsed = DateTimeUtils.parseHourMinuteOrNull(hhmm)
            ?: return fallbackMinutes.coerceIn(0, 24 * 60 - 1)
        return parsed.hour * 60 + parsed.minute
    }

    private fun formatMinutesOfDay(minutes: Int): String {
        val clamped = minutes.coerceIn(0, 24 * 60)
        val h = clamped / 60
        val m = clamped % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    private fun intervalForSession(s: TherapySession): Pair<Int, Int> {
        val startMin = parseMinutesOfDay(s.startTime, 9 * 60)
        val parsedEnd = DateTimeUtils.parseHourMinuteOrNull(s.endTime)?.let { it.hour * 60 + it.minute }
        val duration = (s.actualDurationMinutes ?: s.plannedDurationMinutes).coerceAtLeast(15)
        val endMin = when {
            parsedEnd != null && parsedEnd > startMin -> parsedEnd
            else -> (startMin + duration).coerceAtMost(24 * 60)
        }
        return startMin to endMin
    }

    private fun dayOfWeekNumber(isoDate: String): Int {
        val parsed = runCatching { LocalDate.parse(isoDate.trim()) }.getOrNull() ?: return 0
        return parsed.dayOfWeek.value
    }

    fun detectSessionConflicts(
        sessions: List<TherapySession>,
        therapiesById: Map<String, Therapy>
    ): List<TherapyTimeConflict> {
        val validSessions = sessions
            .distinctBy { it.sessionId }
            .filter { s ->
                if (s.scheduledDate.isBlank()) return@filter false
                val st = TherapyEngine.parseSessionStatus(s.status)
                if (st == TherapySessionStatus.CANCELLED) return@filter false
                val th = therapiesById[s.therapyId]
                if (th != null) {
                    if (th.archived || th.deletedAt != null) return@filter false
                    val thStatus = TherapyEngine.parseTherapyStatus(th.status)
                    if (thStatus == TherapyStatus.CANCELLED) return@filter false
                }
                true
            }

        val grouped = validSessions.groupBy { s ->
            val th = therapiesById[s.therapyId]
            val pId = s.patientId.ifBlank { th?.patientId.orEmpty() }
            val pName = s.patientName.ifBlank { th?.patientName.orEmpty() }
            normalizePatientKey(pId, pName) to s.scheduledDate.trim()
        }

        val conflicts = mutableListOf<TherapyTimeConflict>()
        val seenPairs = mutableSetOf<String>()

        for ((groupKey, daySessions) in grouped) {
            val (patientKey, dateIso) = groupKey
            if (patientKey.isBlank() || daySessions.size < 2) continue

            val sorted = daySessions.sortedWith(compareBy({ it.startTime }, { it.therapyName }, { it.sessionId }))
            val dow = dayOfWeekNumber(dateIso)
            val dowLabel = if (dow in 1..7) TherapyEngine.dayNumberLabel(dow) else dateIso

            for (i in 0 until sorted.size - 1) {
                val a = sorted[i]
                val (sA, eA) = intervalForSession(a)
                val thA = therapiesById[a.therapyId]
                val nameA = a.therapyName.ifBlank { thA?.nombre ?: "Terapia" }
                val profA = a.therapistName.ifBlank { thA?.let { allTherapistsDisplay(it) }.orEmpty() }
                val patName = a.patientName.ifBlank { thA?.patientName.orEmpty() }

                for (j in i + 1 until sorted.size) {
                    val b = sorted[j]
                    val (sB, eB) = intervalForSession(b)
                    val overlapStart = maxOf(sA, sB)
                    val overlapEnd = minOf(eA, eB)
                    if (overlapStart < overlapEnd) {
                        val pairIds = listOf(a.sessionId, b.sessionId).sorted().joinToString("|")
                        val cKey = "$patientKey@$dateIso@$pairIds"
                        if (!seenPairs.add(cKey)) continue

                        val thB = therapiesById[b.therapyId]
                        val nameB = b.therapyName.ifBlank { thB?.nombre ?: "Terapia" }
                        val profB = b.therapistName.ifBlank { thB?.let { allTherapistsDisplay(it) }.orEmpty() }

                        conflicts += TherapyTimeConflict(
                            conflictKey = cKey,
                            patientKey = patientKey,
                            patientName = patName,
                            dateIso = dateIso,
                            dayOfWeekLabel = dowLabel,
                            overlapStartTime = formatMinutesOfDay(overlapStart),
                            overlapEndTime = formatMinutesOfDay(overlapEnd),
                            overlapMinutes = overlapEnd - overlapStart,
                            sessionAId = a.sessionId,
                            sessionBId = b.sessionId,
                            therapyAId = a.therapyId,
                            therapyAName = nameA,
                            therapistAName = profA,
                            timeRangeA = "${formatMinutesOfDay(sA)}-${formatMinutesOfDay(eA)}",
                            therapyBId = b.therapyId,
                            therapyBName = nameB,
                            therapistBName = profB,
                            timeRangeB = "${formatMinutesOfDay(sB)}-${formatMinutesOfDay(eB)}",
                            isProjected = false
                        )
                    }
                }
            }
        }

        return conflicts.sortedWith(compareBy({ it.dateIso }, { it.overlapStartTime }, { it.therapyAName }))
    }

    fun detectProposedScheduleConflicts(
        patientId: String,
        patientName: String,
        candidateTherapyId: String,
        candidateTherapyName: String,
        proposedSlots: List<TherapyWeeklySlot>,
        existingTherapies: List<Therapy>,
        existingSessions: List<TherapySession>
    ): List<TherapyTimeConflict> {
        val targetKey = normalizePatientKey(patientId, patientName)
        if (targetKey.isBlank() || proposedSlots.isEmpty()) return emptyList()

        val therapiesById = existingTherapies.associateBy { it.therapyId }
        val siblingTherapies = existingTherapies
            .distinctBy { it.therapyId }
            .filter { th ->
                th.therapyId != candidateTherapyId &&
                    !th.archived &&
                    th.deletedAt == null &&
                    TherapyEngine.parseTherapyStatus(th.status) !in setOf(TherapyStatus.CANCELLED, TherapyStatus.FINISHED) &&
                    matchesPatient(th.patientId, th.patientName, patientId, patientName)
            }

        val conflicts = mutableListOf<TherapyTimeConflict>()
        val seenKeys = mutableSetOf<String>()
        val candLabel = candidateTherapyName.ifBlank { "Nueva terapia" }

        for (slot in proposedSlots) {
            val sStart = parseMinutesOfDay(slot.startTime, 9 * 60)
            val sEnd = DateTimeUtils.parseHourMinuteOrNull(slot.endTime)?.let { it.hour * 60 + it.minute }
                ?.takeIf { it > sStart }
                ?: (sStart + slot.durationMinutes.coerceAtLeast(15)).coerceAtMost(24 * 60)
            val dowLabel = TherapyEngine.dayNumberLabel(slot.dayOfWeek)

            // 1. Check against weekly templates of sibling active/paused therapies
            for (sib in siblingTherapies) {
                val sibSlots = sib.weeklySlots.ifEmpty {
                    sib.daysOfWeek.map { d ->
                        TherapyWeeklySlot(
                            dayOfWeek = d,
                            startTime = "09:00",
                            endTime = TherapyEngine.calculateEndTime("09:00", sib.sessionDurationMinutes),
                            durationMinutes = sib.sessionDurationMinutes
                        )
                    }
                }
                for (sibSlot in sibSlots) {
                    if (sibSlot.dayOfWeek != slot.dayOfWeek) continue
                    val bStart = parseMinutesOfDay(sibSlot.startTime, 9 * 60)
                    val bEnd = DateTimeUtils.parseHourMinuteOrNull(sibSlot.endTime)?.let { it.hour * 60 + it.minute }
                        ?.takeIf { it > bStart }
                        ?: (bStart + sibSlot.durationMinutes.coerceAtLeast(15)).coerceAtMost(24 * 60)

                    val overlapStart = maxOf(sStart, bStart)
                    val overlapEnd = minOf(sEnd, bEnd)
                    if (overlapStart < overlapEnd) {
                        val key = "slot_${slot.dayOfWeek}_${sib.therapyId}_${overlapStart}_${overlapEnd}"
                        if (seenKeys.add(key)) {
                            conflicts += TherapyTimeConflict(
                                conflictKey = key,
                                patientKey = targetKey,
                                patientName = patientName.ifBlank { sib.patientName },
                                dateIso = "",
                                dayOfWeekLabel = dowLabel,
                                overlapStartTime = formatMinutesOfDay(overlapStart),
                                overlapEndTime = formatMinutesOfDay(overlapEnd),
                                overlapMinutes = overlapEnd - overlapStart,
                                sessionAId = "",
                                sessionBId = "",
                                therapyAId = candidateTherapyId,
                                therapyAName = candLabel,
                                therapistAName = "",
                                timeRangeA = "${formatMinutesOfDay(sStart)}-${formatMinutesOfDay(sEnd)}",
                                therapyBId = sib.therapyId,
                                therapyBName = sib.nombre,
                                therapistBName = allTherapistsDisplay(sib),
                                timeRangeB = "${formatMinutesOfDay(bStart)}-${formatMinutesOfDay(bEnd)}",
                                isProjected = true
                            )
                        }
                    }
                }
            }

            // 2. Check against individually rescheduled future pending sessions of sibling therapies
            for (sess in existingSessions) {
                if (sess.therapyId == candidateTherapyId) continue
                val st = TherapyEngine.parseSessionStatus(sess.status)
                if (st != TherapySessionStatus.PENDING && st != TherapySessionStatus.RESCHEDULED) continue
                val th = therapiesById[sess.therapyId]
                if (th != null && (th.archived || th.deletedAt != null || TherapyEngine.parseTherapyStatus(th.status) == TherapyStatus.CANCELLED)) continue
                val patId = sess.patientId.ifBlank { th?.patientId.orEmpty() }
                val patNm = sess.patientName.ifBlank { th?.patientName.orEmpty() }
                if (!matchesPatient(patId, patNm, patientId, patientName)) continue
                if (dayOfWeekNumber(sess.scheduledDate) != slot.dayOfWeek) continue

                val (bStart, bEnd) = intervalForSession(sess)
                val overlapStart = maxOf(sStart, bStart)
                val overlapEnd = minOf(sEnd, bEnd)
                if (overlapStart < overlapEnd) {
                    val sibName = sess.therapyName.ifBlank { th?.nombre ?: "Otra terapia" }
                    val key = "slot_${slot.dayOfWeek}_${sess.therapyId}_${overlapStart}_${overlapEnd}"
                    val altKey = "sess_${sess.sessionId}_${overlapStart}_${overlapEnd}"
                    if (key !in seenKeys && seenKeys.add(altKey)) {
                        conflicts += TherapyTimeConflict(
                            conflictKey = altKey,
                            patientKey = targetKey,
                            patientName = patientName.ifBlank { patNm },
                            dateIso = sess.scheduledDate,
                            dayOfWeekLabel = dowLabel,
                            overlapStartTime = formatMinutesOfDay(overlapStart),
                            overlapEndTime = formatMinutesOfDay(overlapEnd),
                            overlapMinutes = overlapEnd - overlapStart,
                            sessionAId = "",
                            sessionBId = sess.sessionId,
                            therapyAId = candidateTherapyId,
                            therapyAName = candLabel,
                            therapistAName = "",
                            timeRangeA = "${formatMinutesOfDay(sStart)}-${formatMinutesOfDay(sEnd)}",
                            therapyBId = sess.therapyId,
                            therapyBName = sibName,
                            therapistBName = sess.therapistName.ifBlank { th?.let { allTherapistsDisplay(it) }.orEmpty() },
                            timeRangeB = "${formatMinutesOfDay(bStart)}-${formatMinutesOfDay(bEnd)}",
                            isProjected = true
                        )
                    }
                }
            }
        }

        return conflicts
    }

    fun buildPatientAgendaRows(
        sessions: List<TherapySession>,
        therapies: List<Therapy>,
        filter: PatientTherapyAgendaFilter
    ): Pair<List<PatientTherapyAgendaRow>, List<TherapyTimeConflict>> {
        val therapiesById = therapies.distinctBy { it.therapyId }.associateBy { it.therapyId }
        val patientScopedSessions = sessions
            .distinctBy { it.sessionId }
            .filter { s ->
                val th = therapiesById[s.therapyId]
                if (th != null && th.deletedAt != null) return@filter false
                val sPatId = s.patientId.ifBlank { th?.patientId.orEmpty() }
                val sPatName = s.patientName.ifBlank { th?.patientName.orEmpty() }
                matchesPatient(sPatId, sPatName, filter.patientId, filter.patientNameFallback)
            }

        val allConflicts = detectSessionConflicts(patientScopedSessions, therapiesById)
        val conflictsBySessionId = mutableMapOf<String, MutableList<String>>()
        allConflicts.forEach { c ->
            conflictsBySessionId.getOrPut(c.sessionAId) { mutableListOf() }.add("${c.therapyBName} (${c.timeRangeB})")
            conflictsBySessionId.getOrPut(c.sessionBId) { mutableListOf() }.add("${c.therapyAName} (${c.timeRangeA})")
        }

        val normProfFilter = ListOrganizationEngine.normalizeText(filter.therapistName)
        val normHourFilter = filter.hourQuery.trim()

        val rows = patientScopedSessions
            .asSequence()
            .filter { s ->
                val th = therapiesById[s.therapyId]
                val dow = dayOfWeekNumber(s.scheduledDate)
                val status = TherapyEngine.parseSessionStatus(s.status)

                if (filter.therapyId.isNotBlank() && s.therapyId != filter.therapyId) return@filter false

                if (normProfFilter.isNotBlank()) {
                    val profCandidates = buildList {
                        if (s.therapistName.isNotBlank()) add(s.therapistName)
                        if (th != null) addAll(allTherapistNames(th))
                    }.map { ListOrganizationEngine.normalizeText(it) }
                    if (profCandidates.none { it == normProfFilter || it.contains(normProfFilter) }) return@filter false
                }

                if (filter.dayOfWeek != null && dow != filter.dayOfWeek) return@filter false
                if (filter.dateIso.isNotBlank() && s.scheduledDate != filter.dateIso) return@filter false

                val startMin = parseMinutesOfDay(s.startTime, 9 * 60)
                when (filter.timeBucket) {
                    AgendaTimeBucket.ALL -> Unit
                    AgendaTimeBucket.MORNING -> if (startMin >= 12 * 60) return@filter false
                    AgendaTimeBucket.AFTERNOON -> if (startMin < 12 * 60 || startMin >= 18 * 60) return@filter false
                    AgendaTimeBucket.EVENING -> if (startMin < 18 * 60) return@filter false
                }

                if (normHourFilter.isNotBlank()) {
                    val rangeStr = "${s.startTime}-${s.endTime}"
                    if (!rangeStr.contains(normHourFilter, ignoreCase = true)) return@filter false
                }

                if (filter.sessionStatus.isNotBlank() && !status.name.equals(filter.sessionStatus, ignoreCase = true)) {
                    return@filter false
                }
                true
            }
            .map { s ->
                val th = therapiesById[s.therapyId]
                val dow = dayOfWeekNumber(s.scheduledDate)
                val dowLbl = if (dow in 1..7) TherapyEngine.dayNumberLabel(dow) else s.scheduledDate
                val tName = s.therapyName.ifBlank { th?.nombre ?: "Terapia" }
                val tType = s.therapyType.ifBlank { th?.therapyType.orEmpty() }
                val pId = s.patientId.ifBlank { th?.patientId.orEmpty() }
                val pName = s.patientName.ifBlank { th?.patientName.orEmpty() }
                val prof = s.therapistName.ifBlank { th?.let { allTherapistsDisplay(it) }.orEmpty() }
                val endT = s.endTime.ifBlank {
                    TherapyEngine.calculateEndTime(s.startTime.ifBlank { "09:00" }, s.plannedDurationMinutes)
                }
                val startT = s.startTime.ifBlank { "09:00" }
                val clashList = conflictsBySessionId[s.sessionId].orEmpty().distinct()
                PatientTherapyAgendaRow(
                    session = s,
                    therapy = th,
                    therapyName = tName,
                    therapyType = tType,
                    patientKey = normalizePatientKey(pId, pName),
                    patientName = pName,
                    therapistName = prof,
                    dayOfWeek = dow,
                    dayOfWeekLabel = dowLbl,
                    scheduledDate = s.scheduledDate,
                    dateDisplay = if (s.scheduledDate.isNotBlank()) DateTimeUtils.formatDateDisplay(s.scheduledDate) else "",
                    startTime = startT,
                    endTime = endT,
                    timeRangeLabel = "$startT - $endT",
                    status = TherapyEngine.parseSessionStatus(s.status),
                    conflictingWithNames = clashList,
                    hasConflict = clashList.isNotEmpty()
                )
            }
            .sortedWith(compareBy({ it.scheduledDate.ifBlank { "9999-12-31" } }, { it.startTime }, { it.therapyName }, { it.session.sessionNumber }))
            .toList()

        val visibleSessionIds = rows.map { it.session.sessionId }.toSet()
        val relevantConflicts = allConflicts.filter {
            it.sessionAId in visibleSessionIds || it.sessionBId in visibleSessionIds
        }

        return rows to relevantConflicts
    }

    fun buildPatientPanelAndStats(
        patientId: String,
        patientName: String,
        therapies: List<Therapy>,
        sessionsByTherapy: Map<String, List<TherapySession>>,
        paymentsByTherapy: Map<String, List<TherapyPayment>>,
        canViewCostFor: (Therapy) -> Boolean = { true },
        today: LocalDate = LocalDate.now()
    ): PatientPanelBundle {
        val patTherapies = therapies
            .distinctBy { it.therapyId }
            .filter { th ->
                th.deletedAt == null && matchesPatient(th.patientId, th.patientName, patientId, patientName)
            }

        val activeTherapiesList = patTherapies.filter { !it.archived }
        val archivedCount = patTherapies.count { it.archived }

        var activeCount = 0
        var pausedCount = 0
        var finishedCount = 0
        var cancelledCount = 0

        var totalScheduled = 0
        var totalCompleted = 0
        var totalNotCompleted = 0
        var totalPending = 0
        var totalCancelledSessions = 0

        var canViewAnyCosts = false
        val byCurrency = linkedMapOf<String, Triple<Double, Double, Double>>() // inv, paid, pend

        val validSessionsAll = mutableListOf<TherapySession>()
        val cards = mutableListOf<PatientTherapyCardSummary>()

        activeTherapiesList
            .sortedWith(compareBy<Therapy>({
                when (TherapyEngine.parseTherapyStatus(it.status)) {
                    TherapyStatus.ACTIVE -> 0
                    TherapyStatus.PAUSED -> 1
                    TherapyStatus.FINISHED -> 2
                    TherapyStatus.CANCELLED -> 3
                }
            }, { ListOrganizationEngine.normalizeText(it.nombre) }))
            .forEach { th ->
                val thStatus = TherapyEngine.parseTherapyStatus(th.status)
                when (thStatus) {
                    TherapyStatus.ACTIVE -> activeCount++
                    TherapyStatus.PAUSED -> pausedCount++
                    TherapyStatus.FINISHED -> finishedCount++
                    TherapyStatus.CANCELLED -> cancelledCount++
                }

                val thSessions = sessionsByTherapy[th.therapyId].orEmpty().distinctBy { it.sessionId }
                val thPayments = paymentsByTherapy[th.therapyId].orEmpty().distinctBy { it.paymentId }
                val progress = TherapyEngine.calculateProgress(th, thSessions, today)
                val financials = TherapyEngine.calculateFinancials(th, thSessions, thPayments, today)
                val canCosts = canViewCostFor(th)

                // Estadísticas consolidadas: considerar únicamente terapias válidas no canceladas para adherencia y finanzas
                if (thStatus != TherapyStatus.CANCELLED) {
                    validSessionsAll += thSessions
                    totalScheduled += progress.plannedTotal
                    totalCompleted += progress.completedCount
                    totalNotCompleted += progress.notCompletedCount
                    totalPending += progress.pendingCount
                    totalCancelledSessions += progress.cancelledCount

                    if (canCosts) {
                        canViewAnyCosts = true
                        if (financials.costMode != TherapyCostMode.FREE) {
                            val cur = financials.currency.ifBlank { "RD$" }
                            val prev = byCurrency[cur] ?: Triple(0.0, 0.0, 0.0)
                            byCurrency[cur] = Triple(
                                prev.first + financials.scheduledTotalCost,
                                prev.second + financials.totalPaid,
                                prev.third + financials.pendingTotalCost
                            )
                        }
                    }
                }

                val nextLbl = progress.nextSession?.let { ns ->
                    "${DateTimeUtils.formatDateDisplay(ns.scheduledDate)} · ${ns.startTime}"
                } ?: "Sin sesiones próximas"

                cards += PatientTherapyCardSummary(
                    therapy = th,
                    therapyName = th.nombre,
                    professionalDisplay = allTherapistsDisplay(th).ifBlank { "Sin asignar" },
                    status = thStatus,
                    statusLabel = thStatus.label,
                    nextSessionLabel = nextLbl,
                    completedCount = progress.completedCount,
                    pendingCount = progress.pendingCount,
                    notCompletedCount = progress.notCompletedCount,
                    plannedTotal = progress.plannedTotal,
                    progressPercent = progress.progressPercent,
                    progressLabel = progress.progressPercentLabel,
                    totalCost = financials.scheduledTotalCost,
                    totalPaid = financials.totalPaid,
                    pendingBalance = financials.pendingTotalCost,
                    currency = financials.currency.ifBlank { "RD$" },
                    canViewCosts = canCosts,
                    scheduleSummary = formatScheduleSummary(th)
                )
            }

        val overallPct = if (totalScheduled > 0) {
            ((totalCompleted.toDouble() / totalScheduled.toDouble()) * 100.0).coerceIn(0.0, 100.0)
        } else 0.0

        val overallPctLabel = if (overallPct % 1.0 == 0.0) {
            "${overallPct.toInt()}%"
        } else {
            String.format(Locale.US, "%.1f%%", overallPct)
        }

        val currencyTotals = byCurrency.entries.map { (cur, triple) ->
            CurrencyFinancialTotal(
                currency = cur,
                totalInvestment = triple.first,
                totalPaid = triple.second,
                totalPending = triple.third
            )
        }
        val primary = currencyTotals.firstOrNull()

        val therapiesById = activeTherapiesList.associateBy { it.therapyId }
        val conflicts = detectSessionConflicts(validSessionsAll, therapiesById)

        val stats = PatientConsolidatedTherapyStats(
            patientKey = normalizePatientKey(patientId, patientName),
            patientName = patientName.ifBlank { patTherapies.firstOrNull()?.patientName.orEmpty() },
            totalTherapiesCount = activeTherapiesList.size,
            activeTherapiesCount = activeCount,
            pausedTherapiesCount = pausedCount,
            finishedTherapiesCount = finishedCount,
            cancelledTherapiesCount = cancelledCount,
            archivedTherapiesCount = archivedCount,
            totalScheduledSessions = totalScheduled,
            totalCompletedSessions = totalCompleted,
            totalNotCompletedSessions = totalNotCompleted,
            totalPendingSessions = totalPending,
            totalCancelledSessions = totalCancelledSessions,
            overallCompliancePercent = overallPct,
            overallComplianceLabel = overallPctLabel,
            currencyTotals = currencyTotals,
            primaryCurrency = primary?.currency ?: "RD$",
            totalInvestment = primary?.totalInvestment ?: 0.0,
            totalPaid = primary?.totalPaid ?: 0.0,
            totalPending = primary?.totalPending ?: 0.0,
            canViewAnyCosts = canViewAnyCosts,
            conflictCount = conflicts.size,
            conflicts = conflicts
        )

        return PatientPanelBundle(
            stats = stats,
            cards = cards,
            conflicts = conflicts
        )
    }
}
