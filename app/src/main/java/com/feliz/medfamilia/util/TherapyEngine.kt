package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AppointmentStatus
import com.feliz.medfamilia.data.model.MedicalAppointment
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyCostMode
import com.feliz.medfamilia.data.model.TherapyLocationType
import com.feliz.medfamilia.data.model.TherapyPayment
import com.feliz.medfamilia.data.model.TherapyPaymentStatus
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.TherapySessionStatus
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.data.model.TherapyWeeklySlot
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil

data class TherapyProgressSummary(
    val plannedTotal: Int,
    val completedCount: Int,
    val pendingCount: Int,
    val notCompletedCount: Int,
    val cancelledCount: Int,
    val progressPercent: Double,
    val progressPercentLabel: String,
    val nextSession: TherapySession?,
    val daysRemaining: Int?,
    val hasReached100Percent: Boolean
)

data class TherapyFinancialSummary(
    val costMode: TherapyCostMode,
    val currency: String,
    val scheduledTotalCost: Double,
    val realizedSessionsCost: Double,
    val totalPaid: Double,
    val pendingTotalCost: Double,
    val realizedUnpaidCost: Double,
    val realizedSessionsCount: Int,
    val paidSessionsCount: Int,
    val realizedUnpaidSessionsCount: Int,
    val paymentStatus: TherapyPaymentStatus
)

data class IntegratedCalendarEvent(
    val id: String,
    val isoDate: String,
    val startTime: String,
    val endTime: String,
    val title: String,
    val subtitle: String,
    val isTherapy: Boolean,
    val therapyId: String = "",
    val sessionId: String = "",
    val statusLabel: String = "",
    val therapistOrDoctor: String = "",
    val location: String = ""
)

object TherapyEngine {

    private val isoDateFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val hhmmFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun parseCostMode(raw: String): TherapyCostMode =
        TherapyCostMode.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: TherapyCostMode.PER_SESSION_FIXED

    fun parseSessionStatus(raw: String): TherapySessionStatus =
        TherapySessionStatus.entries.firstOrNull {
            it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
        } ?: TherapySessionStatus.PENDING

    fun parseTherapyStatus(raw: String): TherapyStatus =
        TherapyStatus.entries.firstOrNull {
            it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
        } ?: TherapyStatus.ACTIVE

    fun parseLocationType(raw: String): TherapyLocationType =
        TherapyLocationType.entries.firstOrNull {
            it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
        } ?: TherapyLocationType.SPECIALIZED_CENTER

    fun locationSummary(therapy: Therapy): String {
        val typeLabel = if (therapy.locationType == TherapyLocationType.OTHER.name && therapy.locationTypeCustom.isNotBlank()) {
            therapy.locationTypeCustom
        } else {
            parseLocationType(therapy.locationType).label
        }
        return listOf(typeLabel, therapy.centerName, therapy.exactAddress)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" · ")
    }

    fun calculateEndTime(startTime: String, durationMinutes: Int): String {
        val start = DateTimeUtils.parseHourMinuteOrNull(startTime) ?: LocalTime.of(9, 0)
        return start.plusMinutes(durationMinutes.coerceAtLeast(5).toLong()).format(hhmmFormatter)
    }

    fun calculateSessionCost(therapy: Therapy): Double {
        return when (parseCostMode(therapy.costMode)) {
            TherapyCostMode.FREE -> 0.0
            TherapyCostMode.PER_SESSION_FIXED -> therapy.costPerSession.coerceAtLeast(0.0)
            TherapyCostMode.PER_ACTIVITY -> {
                if (therapy.activitiesCostList.isNotEmpty() && therapy.chargeByIndividualActivity) {
                    therapy.activitiesCostList.sumOf { it.cost.coerceAtLeast(0.0) }
                } else if (therapy.costPerSession > 0.0) {
                    therapy.costPerSession
                } else {
                    therapy.activitiesCostList.sumOf { it.cost.coerceAtLeast(0.0) }
                }
            }
        }
    }

    fun calculateEstimatedTotalCost(therapy: Therapy, activeSessionCount: Int = therapy.totalSessionsPlanned): Double {
        val perSession = calculateSessionCost(therapy)
        if (perSession <= 0.0) return 0.0
        val count = if (therapy.unlimitedSessions) activeSessionCount.coerceAtLeast(0) else therapy.totalSessionsPlanned.coerceAtLeast(0)
        return perSession * count
    }

    fun calculateProgramDurationWeeks(totalSessions: Int, weeklyFrequency: Int): Int {
        if (totalSessions <= 0) return 0
        val freq = weeklyFrequency.coerceAtLeast(1)
        return ceil(totalSessions.toDouble() / freq.toDouble()).toInt()
    }

    fun dayNumberLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "Lunes"
        2 -> "Martes"
        3 -> "Miércoles"
        4 -> "Jueves"
        5 -> "Viernes"
        6 -> "Sábado"
        7 -> "Domingo"
        else -> "Día $dayOfWeek"
    }

    fun dayNumberShort(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "Lun"
        2 -> "Mar"
        3 -> "Mié"
        4 -> "Jue"
        5 -> "Vie"
        6 -> "Sáb"
        7 -> "Dom"
        else -> "$dayOfWeek"
    }

    /**
     * Genera sesiones individuales sin duplicar horarios ya registrados ni sobrescribir sesiones
     * personalizadas manualmente o completadas/revertidas.
     */
    fun generateSessions(
        therapy: Therapy,
        existingSessions: List<TherapySession> = emptyList(),
        horizonWeeksForUnlimited: Int = 12,
        fromDateOverride: LocalDate? = null
    ): List<TherapySession> {
        val parsedStart = runCatching { LocalDate.parse(therapy.startDate.trim(), isoDateFormatter) }.getOrNull()
            ?: LocalDate.now()
        val startDate = if (fromDateOverride != null && fromDateOverride.isAfter(parsedStart)) fromDateOverride else parsedStart

        val slotsByDay: Map<Int, List<TherapyWeeklySlot>> = if (therapy.weeklySlots.isNotEmpty()) {
            therapy.weeklySlots.groupBy { it.dayOfWeek.coerceIn(1, 7) }
        } else {
            val activeDays = therapy.daysOfWeek.ifEmpty { listOf(startDate.dayOfWeek.value) }.distinct().sorted()
            activeDays.associateWith { d ->
                listOf(
                    TherapyWeeklySlot(
                        dayOfWeek = d,
                        startTime = "09:00",
                        endTime = calculateEndTime("09:00", therapy.sessionDurationMinutes),
                        durationMinutes = therapy.sessionDurationMinutes
                    )
                )
            }
        }
        if (slotsByDay.isEmpty()) return emptyList()

        val activeExisting = existingSessions.filter { parseSessionStatus(it.status) != TherapySessionStatus.CANCELLED }
        val existingSlotKeys = existingSessions.map { "${it.scheduledDate}|${it.startTime}" }.toMutableSet()
        val perSessionCost = calculateSessionCost(therapy)
        val loc = locationSummary(therapy)

        val parsedEstimatedEnd = runCatching {
            therapy.estimatedEndDate.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it.trim(), isoDateFormatter) }
        }.getOrNull()

        val targetLimit: Int = if (therapy.unlimitedSessions || therapy.totalSessionsPlanned <= 0) {
            val approxWeeks = horizonWeeksForUnlimited.coerceIn(4, 52)
            val perWeek = slotsByDay.values.sumOf { it.size }.coerceAtLeast(1)
            activeExisting.size + (approxWeeks * perWeek)
        } else {
            therapy.totalSessionsPlanned
        }

        val maxEndDate = when {
            therapy.unlimitedSessions -> startDate.plusWeeks(horizonWeeksForUnlimited.coerceIn(4, 52).toLong())
            parsedEstimatedEnd != null && !parsedEstimatedEnd.isBefore(startDate) -> parsedEstimatedEnd.plusYears(2)
            else -> startDate.plusYears(10)
        }

        val newSessions = mutableListOf<TherapySession>()
        var nextSessionNumber = (existingSessions.maxOfOrNull { it.sessionNumber } ?: 0) + 1
        var totalGeneratedPlusExisting = activeExisting.size
        var cursorDate = startDate

        while (!cursorDate.isAfter(maxEndDate) && totalGeneratedPlusExisting < targetLimit) {
            val daySlots = slotsByDay[cursorDate.dayOfWeek.value].orEmpty().sortedBy { it.startTime }
            for (slot in daySlots) {
                if (totalGeneratedPlusExisting >= targetLimit) break
                val normStart = DateTimeUtils.normalizeHourMinute(slot.startTime) ?: "09:00"
                val key = "${cursorDate}|$normStart"
                if (key in existingSlotKeys) continue
                existingSlotKeys.add(key)

                val duration = slot.durationMinutes.takeIf { it > 0 } ?: therapy.sessionDurationMinutes.coerceAtLeast(10)
                val endT = DateTimeUtils.normalizeHourMinute(slot.endTime) ?: calculateEndTime(normStart, duration)
                newSessions += TherapySession(
                    sessionId = UUID.randomUUID().toString(),
                    therapyId = therapy.therapyId,
                    familyId = therapy.familyId,
                    userId = therapy.userId.ifBlank { therapy.ownerId.ifBlank { therapy.createdBy } },
                    patientId = therapy.patientId,
                    patientName = therapy.patientName,
                    therapyName = therapy.nombre,
                    therapyType = therapy.therapyType,
                    sessionNumber = nextSessionNumber++,
                    scheduledDate = cursorDate.toString(),
                    startTime = normStart,
                    endTime = endT,
                    plannedDurationMinutes = duration,
                    therapistName = therapy.therapistName,
                    locationSummary = loc,
                    status = TherapySessionStatus.PENDING.name,
                    sessionCost = perSessionCost,
                    amountPaid = 0.0,
                    paymentStatus = if (parseCostMode(therapy.costMode) == TherapyCostMode.FREE) {
                        TherapyPaymentStatus.FREE.name
                    } else {
                        TherapyPaymentStatus.PENDING.name
                    }
                )
                totalGeneratedPlusExisting++
            }
            cursorDate = cursorDate.plusDays(1)
        }

        return newSessions
    }

    fun calculateProgress(
        therapy: Therapy,
        sessions: List<TherapySession>,
        today: LocalDate = LocalDate.now()
    ): TherapyProgressSummary {
        var completed = 0
        var pending = 0
        var notCompleted = 0
        var cancelled = 0

        sessions.forEach { s ->
            when (parseSessionStatus(s.status)) {
                TherapySessionStatus.COMPLETED -> completed++
                TherapySessionStatus.PENDING, TherapySessionStatus.RESCHEDULED -> pending++
                TherapySessionStatus.NOT_COMPLETED -> notCompleted++
                TherapySessionStatus.CANCELLED -> cancelled++
            }
        }

        // Las sesiones canceladas nunca cuentan como realizadas
        val nonCancelledCount = sessions.size - cancelled
        val plannedTotal = when {
            !therapy.unlimitedSessions && therapy.totalSessionsPlanned > 0 ->
                maxOf(therapy.totalSessionsPlanned, nonCancelledCount)
            else -> nonCancelledCount
        }
        val effectivePending = if (!therapy.unlimitedSessions && therapy.totalSessionsPlanned > 0) {
            (plannedTotal - completed - notCompleted).coerceAtLeast(pending)
        } else {
            pending
        }

        val percent = if (plannedTotal > 0) {
            ((completed.toDouble() / plannedTotal.toDouble()) * 100.0).coerceIn(0.0, 100.0)
        } else 0.0

        val percentLabel = if (percent % 1.0 == 0.0) {
            "${percent.toInt()}%"
        } else {
            String.format(Locale.US, "%.1f%%", percent)
        }

        val todayIso = today.toString()
        val nextSession = sessions
            .filter {
                val st = parseSessionStatus(it.status)
                (st == TherapySessionStatus.PENDING || st == TherapySessionStatus.RESCHEDULED) &&
                    it.scheduledDate >= todayIso
            }
            .minWithOrNull(compareBy({ it.scheduledDate }, { it.startTime }))
            ?: sessions
                .filter {
                    val st = parseSessionStatus(it.status)
                    st == TherapySessionStatus.PENDING || st == TherapySessionStatus.RESCHEDULED
                }
                .minWithOrNull(compareBy({ it.scheduledDate }, { it.startTime }))

        val endDateParsed = runCatching {
            therapy.estimatedEndDate.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it.trim(), isoDateFormatter) }
        }.getOrNull()
        val daysRemaining = endDateParsed?.let { ChronoUnit.DAYS.between(today, it).toInt().coerceAtLeast(0) }

        val reached100 = !therapy.unlimitedSessions &&
            therapy.totalSessionsPlanned > 0 &&
            completed >= therapy.totalSessionsPlanned

        return TherapyProgressSummary(
            plannedTotal = plannedTotal,
            completedCount = completed,
            pendingCount = effectivePending,
            notCompletedCount = notCompleted,
            cancelledCount = cancelled,
            progressPercent = percent,
            progressPercentLabel = percentLabel,
            nextSession = nextSession,
            daysRemaining = daysRemaining,
            hasReached100Percent = reached100
        )
    }

    fun calculateFinancials(
        therapy: Therapy,
        sessions: List<TherapySession>,
        payments: List<TherapyPayment>,
        today: LocalDate = LocalDate.now()
    ): TherapyFinancialSummary {
        val costMode = parseCostMode(therapy.costMode)
        val currency = therapy.currency.ifBlank { "RD$" }
        if (costMode == TherapyCostMode.FREE) {
            val realizedCount = sessions.count { parseSessionStatus(it.status) == TherapySessionStatus.COMPLETED }
            return TherapyFinancialSummary(
                costMode = costMode,
                currency = currency,
                scheduledTotalCost = 0.0,
                realizedSessionsCost = 0.0,
                totalPaid = 0.0,
                pendingTotalCost = 0.0,
                realizedUnpaidCost = 0.0,
                realizedSessionsCount = realizedCount,
                paidSessionsCount = 0,
                realizedUnpaidSessionsCount = 0,
                paymentStatus = TherapyPaymentStatus.FREE
            )
        }

        val defaultPerSession = calculateSessionCost(therapy)
        val billableSessions = sessions
            .filter { parseSessionStatus(it.status) != TherapySessionStatus.CANCELLED }
            .sortedWith(compareBy({ it.scheduledDate }, { it.startTime }, { it.sessionNumber }))

        val sessionsSum = billableSessions.sumOf { s -> if (s.sessionCost > 0.0) s.sessionCost else defaultPerSession }
        val plannedEst = calculateEstimatedTotalCost(therapy, billableSessions.size)
        val scheduledTotal = maxOf(sessionsSum, plannedEst)

        val totalPaid = payments.sumOf { it.amountPaid.coerceAtLeast(0.0) }
        val pendingTotal = (scheduledTotal - totalPaid).coerceAtLeast(0.0)

        val realizedSessions = billableSessions.filter { parseSessionStatus(it.status) == TherapySessionStatus.COMPLETED }
        val realizedCost = realizedSessions.sumOf { s -> if (s.sessionCost > 0.0) s.sessionCost else defaultPerSession }

        // Cuántas sesiones quedan cubiertas por los pagos registrados (diferenciando realizadas vs pagadas)
        var remainingPool = totalPaid
        var paidSessionsCount = 0
        val paidSessionIds = mutableSetOf<String>()

        // 1. Asignar pagos vinculados explícitamente a un sessionId primero
        val linkedBySession = payments.filter { it.sessionId.isNotBlank() }.groupBy { it.sessionId }
        val sessionPaidMap = mutableMapOf<String, Double>()
        billableSessions.forEach { s ->
            val direct = linkedBySession[s.sessionId].orEmpty().sumOf { it.amountPaid.coerceAtLeast(0.0) }
            if (direct > 0.0) {
                val sc = if (s.sessionCost > 0.0) s.sessionCost else defaultPerSession
                sessionPaidMap[s.sessionId] = direct
                remainingPool = (remainingPool - minOf(direct, sc)).coerceAtLeast(0.0)
            }
        }
        // 2. Asignar abonos generales FIFO por orden cronológico de sesión
        billableSessions.forEach { s ->
            val sc = if (s.sessionCost > 0.0) s.sessionCost else defaultPerSession
            val already = sessionPaidMap[s.sessionId] ?: 0.0
            val needed = (sc - already).coerceAtLeast(0.0)
            if (needed > 0.009 && remainingPool > 0.009) {
                val applied = minOf(needed, remainingPool)
                sessionPaidMap[s.sessionId] = already + applied
                remainingPool -= applied
            }
            if (sc > 0.0 && (sessionPaidMap[s.sessionId] ?: 0.0) >= sc - 0.01) {
                paidSessionsCount++
                paidSessionIds.add(s.sessionId)
            }
        }

        val realizedUnpaidSessions = realizedSessions.filter { it.sessionId !in paidSessionIds }
        val realizedUnpaidCost = (realizedCost - totalPaid).coerceAtLeast(0.0)

        val todayIso = today.toString()
        val hasOverdue = billableSessions.any { s ->
            val sc = if (s.sessionCost > 0.0) s.sessionCost else defaultPerSession
            val paidForS = sessionPaidMap[s.sessionId] ?: 0.0
            val due = s.dueDate.ifBlank { s.scheduledDate }
            val pastDue = due.isNotBlank() && due < todayIso
            val unpaid = sc > 0.0 && paidForS < sc - 0.01
            val isRealizedPast = parseSessionStatus(s.status) == TherapySessionStatus.COMPLETED && pastDue
            val explicitOverdueDate = s.dueDate.isNotBlank() && s.dueDate < todayIso
            unpaid && (isRealizedPast || explicitOverdueDate)
        }

        val status = when {
            scheduledTotal <= 0.0 -> TherapyPaymentStatus.FREE
            pendingTotal <= 0.01 -> TherapyPaymentStatus.PAID
            hasOverdue -> TherapyPaymentStatus.OVERDUE
            totalPaid > 0.01 -> TherapyPaymentStatus.PARTIAL
            else -> TherapyPaymentStatus.PENDING
        }

        return TherapyFinancialSummary(
            costMode = costMode,
            currency = currency,
            scheduledTotalCost = scheduledTotal,
            realizedSessionsCost = realizedCost,
            totalPaid = totalPaid,
            pendingTotalCost = pendingTotal,
            realizedUnpaidCost = realizedUnpaidCost,
            realizedSessionsCount = realizedSessions.size,
            paidSessionsCount = paidSessionsCount,
            realizedUnpaidSessionsCount = realizedUnpaidSessions.size,
            paymentStatus = status
        )
    }

    fun buildIntegratedCalendarEvents(
        sessions: List<TherapySession>,
        appointments: List<MedicalAppointment>,
        therapiesById: Map<String, Therapy> = emptyMap(),
        patientsById: Map<String, String> = emptyMap()
    ): List<IntegratedCalendarEvent> {
        val list = mutableListOf<IntegratedCalendarEvent>()
        sessions.forEach { s ->
            val tr = therapiesById[s.therapyId]
            val name = s.therapyName.ifBlank { tr?.nombre ?: "Terapia" }
            val pat = s.patientName.ifBlank { tr?.patientName ?: patientsById[s.patientId].orEmpty() }
            list += IntegratedCalendarEvent(
                id = "th_${s.sessionId}",
                isoDate = s.scheduledDate,
                startTime = s.startTime,
                endTime = s.endTime,
                title = "Sesión #${s.sessionNumber} · $name",
                subtitle = listOf(s.therapyType.ifBlank { tr?.therapyType.orEmpty() }, pat)
                    .filter { it.isNotBlank() }.joinToString(" · "),
                isTherapy = true,
                therapyId = s.therapyId,
                sessionId = s.sessionId,
                statusLabel = parseSessionStatus(s.status).label,
                therapistOrDoctor = s.therapistName.ifBlank { tr?.therapistName.orEmpty() },
                location = s.locationSummary.ifBlank { tr?.let { locationSummary(it) }.orEmpty() }
            )
        }
        appointments.forEach { a ->
            val pat = patientsById[a.patientId]?.takeIf { it.isNotBlank() } ?: a.patientNameManual
            list += IntegratedCalendarEvent(
                id = "ap_${a.appointmentId}",
                isoDate = a.appointmentDate,
                startTime = a.startTime,
                endTime = a.endTime,
                title = a.title.ifBlank { "Cita médica" },
                subtitle = listOf("Cita médica", a.specialty, pat)
                    .filter { it.isNotBlank() }.joinToString(" · "),
                isTherapy = false,
                statusLabel = a.status.label,
                therapistOrDoctor = a.doctorName,
                location = a.location
            )
        }
        return list.filter { it.isoDate.isNotBlank() }
            .sortedWith(compareBy({ it.isoDate }, { it.startTime }, { it.title }))
    }

    fun buildMonthGrid(yearMonth: YearMonth): List<LocalDate?> {
        val firstDay = yearMonth.atDay(1)
        val leadingBlanks = (firstDay.dayOfWeek.value - 1).coerceIn(0, 6) // Lunes = 0 blanks
        val totalDays = yearMonth.lengthOfMonth()
        return buildList {
            repeat(leadingBlanks) { add(null) }
            for (d in 1..totalDays) add(yearMonth.atDay(d))
            while (size % 7 != 0) add(null)
        }
    }

    fun formatMoney(currency: String, amount: Double): String {
        val formatted = if (amount % 1.0 == 0.0) {
            String.format(Locale.US, "%,d", amount.toLong())
        } else {
            String.format(Locale.US, "%,.2f", amount)
        }
        return "$currency$formatted"
    }
}
