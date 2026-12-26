package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.model.NotificationConfig
import com.feliz.medfamilia.data.model.Treatment
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

data class NotificationPreferencesSnapshot(
    val masterEnabled: Boolean = true,
    val medRemindersEnabled: Boolean = true,
    val upcomingDosesEnabled: Boolean = true,
    val pendingDosesEnabled: Boolean = true,
    val missedDosesEnabled: Boolean = true,
    val treatmentRemindersEnabled: Boolean = true,
    val stockAlertsEnabled: Boolean = true,
    val familyEnabled: Boolean = true,
    val infoEnabled: Boolean = true,
    val minutesBefore: Int = NotificationConfig().minutosAntes,
    val weekendNotifEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStart: String = "22:00",
    val quietHoursEnd: String = "07:00",
    val reminderFrequency: String = "weekly",
    val vibrationEnabled: Boolean = true
)

data class ScheduledAlarmEntry(
    val occurrenceKey: String,
    val treatmentId: String,
    val medicationId: String,
    val scheduleKey: String,
    val date: String,
    val timeHhMm: String,
    val slotTypes: Set<String>
) {
    fun encode(): String {
        val safeSlots = slotTypes.filter { it.isNotBlank() }.sorted().joinToString(",")
        return listOf(
            sanitizeField(occurrenceKey),
            sanitizeField(treatmentId),
            sanitizeField(medicationId),
            sanitizeField(scheduleKey),
            sanitizeField(date),
            sanitizeField(timeHhMm),
            safeSlots
        ).joinToString(FIELD_SEP)
    }

    companion object {
        private const val FIELD_SEP = "\u001F"

        private fun sanitizeField(raw: String): String =
            raw.replace(FIELD_SEP, " ").replace("\n", " ").trim()

        fun decode(raw: String): ScheduledAlarmEntry? {
            val parts = raw.split(FIELD_SEP)
            if (parts.size < 7) return null
            val key = parts[0].trim()
            val medId = parts[2].trim()
            if (key.isBlank() || medId.isBlank()) return null
            val slots = parts[6].split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
            if (slots.isEmpty()) return null
            return ScheduledAlarmEntry(
                occurrenceKey = key,
                treatmentId = parts[1].trim(),
                medicationId = medId,
                scheduleKey = parts[3].trim(),
                date = parts[4].trim(),
                timeHhMm = parts[5].trim(),
                slotTypes = slots
            )
        }
    }
}

/**
 * Políticas puras (sin dependencias de Android) para recordatorios locales,
 * preferencias individuales, identificadores únicos por toma y notificaciones
 * familiares en tiempo real.
 */
object MedicationNotificationPolicy {

    const val DEFAULT_MAX_REALTIME_AGE_MS = 10 * 60 * 1000L

    private val resolvedDoseStates = setOf(
        "tomado",
        "olvidado",
        "no_tomado",
        "omitido"
    )

    private val realtimeFamilyEventTypes = setOf(
        "dose_taken",
        "dose_missed",
        "dose_reversal",
        "treatment_update",
        "treatment",
        "treatment_completed",
        "stock",
        "medication_reminder",
        "dose_pending"
    )

    private val informativeOnlyTypes = setOf(
        "generic",
        "info",
        "system",
        "report"
    )

    private val nonCriticalQuietTypes = setOf(
        "generic",
        "info",
        "system",
        "report",
        "shopping",
        "family"
    )

    fun currentPreferencesSnapshot(): NotificationPreferencesSnapshot = NotificationPreferencesSnapshot(
        masterEnabled = SettingsManager.areNotificationsEnabled(),
        medRemindersEnabled = SettingsManager.isNotifMedRemindersEnabled(),
        upcomingDosesEnabled = SettingsManager.isNotifUpcomingDosesEnabled(),
        pendingDosesEnabled = SettingsManager.isNotifPendingDosesEnabled(),
        missedDosesEnabled = SettingsManager.isNotifMissedDosesEnabled(),
        treatmentRemindersEnabled = SettingsManager.isNotifTreatmentRemindersEnabled(),
        stockAlertsEnabled = SettingsManager.isNotifStockAlertsEnabled(),
        familyEnabled = SettingsManager.isNotifFamilyEnabled(),
        infoEnabled = SettingsManager.isNotifInfoEnabled(),
        minutesBefore = SettingsManager.getNotifMinutesBefore(),
        weekendNotifEnabled = SettingsManager.isWeekendNotifEnabled(),
        quietHoursEnabled = SettingsManager.isQuietHoursEnabled(),
        quietHoursStart = SettingsManager.getQuietHoursStart(),
        quietHoursEnd = SettingsManager.getQuietHoursEnd(),
        reminderFrequency = SettingsManager.getReminderFrequency(),
        vibrationEnabled = SettingsManager.isVibrationEnabled()
    )

    /**
     * Evalúa si una hora local cae dentro del horario silencioso configurado,
     * soportando ventanas diurnas (ej. 13:00-15:00) y ventanas que cruzan la
     * medianoche (ej. 22:00-07:00). Si inicio == fin, la ventana se considera vacía.
     */
    fun isWithinQuietHours(
        nowTime: LocalTime,
        enabled: Boolean,
        startHhMm: String,
        endHhMm: String
    ): Boolean {
        if (!enabled) return false
        val start = DateTimeUtils.parseHourMinuteOrNull(startHhMm.trim()) ?: return false
        val end = DateTimeUtils.parseHourMinuteOrNull(endHhMm.trim()) ?: return false
        if (start == end) return false
        return if (start.isBefore(end)) {
            !nowTime.isBefore(start) && nowTime.isBefore(end)
        } else {
            !nowTime.isBefore(start) || nowTime.isBefore(end)
        }
    }

    /**
     * Diferencia entre avisos no críticos (silenciables durante horario silencioso sin
     * eliminarlos) y alertas médicas críticas (dosis, tratamientos, omisiones, reversiones,
     * terapias, citas y stock crítico), que nunca se silencian ni se omiten.
     */
    fun isCriticalMedicalNotification(rawType: String): Boolean {
        val type = rawType.trim().lowercase(Locale.ROOT)
        if (type in nonCriticalQuietTypes || type.startsWith("chat_")) return false
        return true
    }

    fun shouldSilenceForQuietHours(
        prefs: NotificationPreferencesSnapshot,
        rawType: String,
        nowTime: LocalTime = LocalTime.now()
    ): Boolean {
        if (isCriticalMedicalNotification(rawType)) return false
        return isWithinQuietHours(
            nowTime = nowTime,
            enabled = prefs.quietHoursEnabled,
            startHhMm = prefs.quietHoursStart,
            endHhMm = prefs.quietHoursEnd
        )
    }

    /** Intervalo en días para la preferencia existente `reminder_frequency`. `null` = desactivado. */
    fun intervalDaysForReminderFrequency(rawFrequency: String): Long? = when (rawFrequency.trim().lowercase(Locale.ROOT)) {
        "daily" -> 1L
        "3_days" -> 3L
        "5_days" -> 5L
        "weekly" -> 7L
        "2_weeks" -> 14L
        "off" -> null
        else -> 7L
    }

    /**
     * Evalúa si debe programarse un origen de recordatorios:
     * - Medicamento suelto (isTreatment = false): requiere master + medReminders.
     * - Medicamento dentro de tratamiento (isTreatment = true): requiere master + treatmentReminders + medReminders.
     * Así, desactivar cualquiera de las dos categorías detiene sus avisos sin bypass con `||`.
     */
    fun shouldScheduleMedicationSource(
        prefs: NotificationPreferencesSnapshot,
        isTreatment: Boolean
    ): Boolean {
        if (!prefs.masterEnabled) return false
        return if (isTreatment) {
            prefs.treatmentRemindersEnabled && prefs.medRemindersEnabled
        } else {
            prefs.medRemindersEnabled
        }
    }

    /**
     * Evalúa si un disparador concreto de alarma (ANTES / HORA / PRE_CLOSE / POST_CLOSE)
     * debe programarse o mostrarse según las preferencias individuales.
     * Los slots heredados (`REC1..3`, `FINAL`) quedan desactivados tras la migración a 4 avisos.
     */
    fun shouldAllowAlarmSlot(
        prefs: NotificationPreferencesSnapshot,
        slotType: String,
        isTreatment: Boolean
    ): Boolean {
        if (!shouldScheduleMedicationSource(prefs, isTreatment)) return false
        return when (slotType.trim().uppercase(Locale.ROOT)) {
            "ANTES" -> prefs.upcomingDosesEnabled
            "HORA" -> true
            "PRE_CLOSE", "POST_CLOSE" -> prefs.pendingDosesEnabled
            "REC1", "REC2", "REC3", "FINAL" -> false
            else -> true
        }
    }

    /**
     * Evalúa si un tipo de notificación de evento debe mostrarse respetando
     * exclusivamente la preferencia que le corresponde (y `familyEnabled` cuando es
     * un evento compartido proveniente de otro integrante).
     */
    fun shouldShowNotificationType(
        prefs: NotificationPreferencesSnapshot,
        rawType: String,
        isFamilyEvent: Boolean,
        dayOfWeek: DayOfWeek = LocalDate.now().dayOfWeek
    ): Boolean {
        if (!prefs.masterEnabled) return false
        val type = rawType.trim().lowercase(Locale.ROOT)
        if (isFamilyEvent && !prefs.familyEnabled) return false
        val isWeekend = dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY
        // Seguridad médica: `weekendNotifEnabled` solo pausa avisos informativos no críticos,
        // nunca dosis, tratamientos, omisiones, reversiones, terapias ni stock.
        if (isWeekend && !prefs.weekendNotifEnabled && type in informativeOnlyTypes) {
            return false
        }
        return when (type) {
            "medication_reminder" -> prefs.medRemindersEnabled
            "dose_pending" -> prefs.pendingDosesEnabled
            "dose_missed" -> prefs.missedDosesEnabled
            "dose_taken", "dose_reversal" -> prefs.medRemindersEnabled
            "treatment", "treatment_update", "treatment_completed", "appointment" -> prefs.treatmentRemindersEnabled
            "stock", "shopping" -> prefs.stockAlertsEnabled
            "family" -> prefs.familyEnabled
            "generic", "info", "system", "report" -> prefs.infoEnabled
            else -> when {
                type.startsWith("therapy_") -> prefs.treatmentRemindersEnabled
                type.startsWith("chat_") -> prefs.familyEnabled
                else -> prefs.infoEnabled
            }
        }
    }

    fun isTreatmentActiveOnDate(treatment: Treatment, date: LocalDate): Boolean {
        if (!RecordVisibility.isActive(treatment) || !treatment.estado.equals("Activo", ignoreCase = true)) {
            return false
        }
        val start = treatment.fechaInicio.trim().takeIf { it.isNotBlank() }?.let {
            TreatmentTimeCalculator.parseDate(it)
        }
        if (start != null && date.isBefore(start)) return false
        val end = treatment.fechaFin.trim().takeIf { it.isNotBlank() }?.let {
            TreatmentTimeCalculator.parseDate(it)
        }
        if (end != null && date.isAfter(end)) return false
        val suspended = treatment.suspensions.any { period ->
            val from = TreatmentTimeCalculator.parseDate(period.fromDate) ?: return@any false
            val to = if (period.indefinite || period.toDate.isBlank()) null
            else TreatmentTimeCalculator.parseDate(period.toDate)
            !date.isBefore(from) && (to == null || !date.isAfter(to))
        }
        return !suspended
    }

    fun buildOccurrenceKey(
        medicationId: String,
        treatmentId: String,
        scheduleKey: String,
        date: String,
        timeHhMm: String
    ): String {
        val cleanTreat = treatmentId.trim().ifBlank { "standalone" }
        val cleanMed = medicationId.trim()
        val cleanSched = scheduleKey.trim().ifBlank { timeHhMm.trim() }
        val cleanDate = date.trim()
        val cleanTime = timeHhMm.trim()
        return "$cleanTreat|$cleanMed|$cleanSched|$cleanDate|$cleanTime"
    }

    fun buildAlarmRequestCode(occurrenceKey: String, slotType: String): Int =
        "alm_${occurrenceKey}_${slotType.trim().uppercase(Locale.ROOT)}".hashCode()

    fun buildNotificationId(occurrenceKey: String, slotType: String): Int =
        "notif_${occurrenceKey}_${slotType.trim().uppercase(Locale.ROOT)}".hashCode()

    fun notificationTypeForSlot(slotType: String): String = when (slotType.trim().uppercase(Locale.ROOT)) {
        "PRE_CLOSE", "POST_CLOSE", "REC1", "REC2", "REC3", "FINAL" -> "dose_pending"
        else -> "medication_reminder"
    }

    fun buildDeterministicLogId(medicationId: String, scheduleId: String, date: String): String {
        if (medicationId.isBlank() || scheduleId.isBlank() || date.isBlank()) return ""
        return "${medicationId}_${scheduleId}_$date"
    }

    /**
     * Decide si una entrada de alarma programada corresponde exactamente a la dosis
     * registrada/omitida, evitando cancelar otras horas o fechas del mismo medicamento.
     */
    fun matchesDoseForCancellation(
        entry: ScheduledAlarmEntry,
        medicationId: String,
        treatmentId: String,
        date: String,
        scheduleId: String = "",
        horaProgramada: String = ""
    ): Boolean {
        if (entry.medicationId != medicationId.trim()) return false
        val targetTreat = treatmentId.trim()
        if (entry.treatmentId != targetTreat) return false
        val targetDate = date.trim()
        if (targetDate.isNotBlank() && entry.date != targetDate) return false
        val targetSched = scheduleId.trim()
        val targetTime = normalizeHhMm(horaProgramada)
        val entryTime = normalizeHhMm(entry.timeHhMm)
        if (targetSched.isNotBlank() && entry.scheduleKey == targetSched) return true
        if (targetTime.isNotBlank() && entry.scheduleKey == "plan_$targetTime") return true
        if (targetTime.isNotBlank() && entryTime == targetTime) return true
        return targetSched.isBlank() && targetTime.isBlank()
    }

    fun normalizeHhMm(raw: String): String {
        val parsed = DateTimeUtils.parseHourMinuteOrNull(raw.trim()) ?: return raw.trim()
        return "${parsed.hour.toString().padStart(2, '0')}:${parsed.minute.toString().padStart(2, '0')}"
    }

    fun isDoseAlreadyResolved(rawEstado: String?): Boolean {
        if (rawEstado.isNullOrBlank()) return false
        return rawEstado.trim().lowercase(Locale.ROOT) in resolvedDoseStates
    }

    /**
     * Determina si un documento de `notifications` recién observado en tiempo real
     * debe mostrarse como notificación local en el dispositivo de un integrante familiar.
     */
    fun shouldDisplayRealtimeFamilyEvent(
        notification: AppNotification,
        currentUid: String,
        authorizedFamilyIds: Set<String>,
        isInitialBaselineLoad: Boolean,
        seenIds: Set<String>,
        locallyHandledIds: Set<String>,
        prefs: NotificationPreferencesSnapshot,
        nowMillis: Long,
        maxAgeMillis: Long = DEFAULT_MAX_REALTIME_AGE_MS
    ): Boolean {
        if (isInitialBaselineLoad) return false
        if (currentUid.isBlank()) return false
        if (notification.id.isBlank()) return false
        if (notification.id in seenIds || notification.id in locallyHandledIds) return false
        if (notification.leido) return false
        if (notification.familyId.isBlank() || notification.familyId !in authorizedFamilyIds) return false
        if (notification.userId.isNotBlank() && notification.userId != currentUid) return false
        val normalizedType = notification.type.trim().lowercase(Locale.ROOT)
        if (normalizedType !in realtimeFamilyEventTypes) return false
        if (notification.createdAt > 0L && (nowMillis - notification.createdAt) > maxAgeMillis) return false
        return shouldShowNotificationType(prefs, normalizedType, isFamilyEvent = true)
    }

    fun channelIdForType(
        rawType: String,
        prefs: NotificationPreferencesSnapshot? = null,
        nowTime: LocalTime = LocalTime.now()
    ): String {
        if (prefs != null && shouldSilenceForQuietHours(prefs, rawType, nowTime)) {
            return NotificationHelper.CHANNEL_INFO_QUIET_ID
        }
        val baseChannel = when (rawType.trim().lowercase(Locale.ROOT)) {
            "dose_taken" -> NotificationHelper.CHANNEL_TAKEN_ID
            "dose_missed" -> NotificationHelper.CHANNEL_NOT_TAKEN_ID
            "stock", "shopping" -> NotificationHelper.CHANNEL_STOCK_ID
            else -> NotificationHelper.CHANNEL_ID
        }
        return if (prefs != null) {
            NotificationHelper.resolveChannelId(baseChannel, prefs.vibrationEnabled)
        } else {
            baseChannel
        }
    }
}
