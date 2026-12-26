package com.feliz.medfamilia.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object SettingsManager {

    private const val PREFS_NAME = "medfamilia_prefs"
    private const val KEY_NOTIFICATIONS = "notifications_enabled"
    private const val KEY_SOUNDS = "sounds_enabled"
    private const val KEY_SOUND_NOTIFICATIONS = "sound_notifications_enabled"
    private const val KEY_SOUND_ALARMS = "sound_alarms_enabled"
    private const val KEY_CLICKS = "clicks_enabled"
    private const val KEY_SOUND_CONFIRMATION = "sound_confirmation_enabled"
    private const val KEY_SOUND_REMINDERS = "sound_reminders_enabled"
    private const val KEY_DARK_MODE = "dark_mode"
    private const val KEY_THEME_MODE = "theme_mode" // system | light | dark
    private const val KEY_TIME_FORMAT = "time_format" // system | 12h | 24h
    private const val KEY_POPUP_MODE = "popup_mode"
    private const val KEY_LANGUAGE = "language"
    private const val KEY_REPORT_WEEKLY = "report_weekly"
    private const val KEY_REPORT_MONTHLY = "report_monthly"

    // Categorías individuales de notificaciones
    private const val KEY_NOTIF_MED_REMINDERS = "notif_med_reminders"
    private const val KEY_NOTIF_UPCOMING_DOSES = "notif_upcoming_doses"
    private const val KEY_NOTIF_PENDING_DOSES = "notif_pending_doses"
    private const val KEY_NOTIF_MISSED_DOSES = "notif_missed_doses"
    private const val KEY_NOTIF_TREATMENT_REMINDERS = "notif_treatment_reminders"
    private const val KEY_NOTIF_STOCK_ALERTS = "notif_stock_alerts"
    private const val KEY_NOTIF_FAMILY = "notif_family"
    private const val KEY_NOTIF_INFO = "notif_info"
    private const val KEY_NOTIF_MINUTES_BEFORE = "notif_minutes_before"

    // Frecuencia de recordatorios informativos y preferencias adicionales
    private const val KEY_REMINDER_FREQUENCY = "reminder_frequency"
    private const val KEY_VIBRATION_ENABLED = "vibration_enabled"
    private const val KEY_QUIET_HOURS_ENABLED = "quiet_hours_enabled"
    private const val KEY_QUIET_HOURS_START = "quiet_hours_start"
    private const val KEY_QUIET_HOURS_END = "quiet_hours_end"
    private const val KEY_DOSE_FOLLOWUP_MODE = "dose_followup_mode"
    private const val KEY_WEEKEND_NOTIF_ENABLED = "weekend_notif_enabled"
    private const val KEY_PENDING_FAMILY_INVITE = "pending_family_invite"
    private const val KEY_TREATMENTS_VIEW_MODE = "treatments_view_mode"
    private const val KEY_TREATMENTS_SORT = "treatments_sort_option"
    private const val KEY_THERAPIES_VIEW_MODE = "therapies_view_mode"
    private const val KEY_THERAPIES_SORT = "therapies_sort_option"
    private const val KEY_PRESENCE_VISIBILITY = "presence_visibility_mode"
    private const val KEY_PRESENCE_AWAY_MINUTES = "presence_away_minutes"
    private const val KEY_PRESENCE_DEVICE_SESSION_ID = "presence_device_session_id"

    private lateinit var prefs: SharedPreferences
    private val _themeModeFlow = MutableStateFlow("light")
    val themeModeFlow: StateFlow<String> = _themeModeFlow.asStateFlow()
    private val _languageFlow = MutableStateFlow(AppLocaleManager.DEFAULT_LANGUAGE)
    val languageFlow: StateFlow<String> = _languageFlow.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _themeModeFlow.value = getThemeMode()
        _languageFlow.value = AppLocaleManager.normalizeLanguageCode(
            prefs.getString(KEY_LANGUAGE, AppLocaleManager.DEFAULT_LANGUAGE)
        )
        Log.d("SettingsManager", "SettingsManager initialized")
    }

    fun peekLanguage(context: Context): String {
        val raw = if (::prefs.isInitialized) {
            prefs.getString(KEY_LANGUAGE, AppLocaleManager.DEFAULT_LANGUAGE)
        } else {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LANGUAGE, AppLocaleManager.DEFAULT_LANGUAGE)
        }
        return AppLocaleManager.normalizeLanguageCode(raw)
    }

    fun getLanguageSafe(): String = _languageFlow.value

    fun setPendingFamilyInvite(invitePayload: String) {
        prefs.edit().putString(KEY_PENDING_FAMILY_INVITE, invitePayload.trim()).apply()
    }

    fun getPendingFamilyInvite(): String =
        prefs.getString(KEY_PENDING_FAMILY_INVITE, "").orEmpty()

    fun consumePendingFamilyInvite(): String {
        val value = getPendingFamilyInvite()
        if (value.isNotBlank()) {
            prefs.edit().remove(KEY_PENDING_FAMILY_INVITE).apply()
        }
        return value
    }

    fun areNotificationsEnabled(): Boolean {
        return prefs.getBoolean(KEY_NOTIFICATIONS, true)
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        Log.d("SettingsManager", "Notifications enabled: $enabled")
        prefs.edit().putBoolean(KEY_NOTIFICATIONS, enabled).apply()
    }

    fun areSoundsEnabled(): Boolean {
        return prefs.getBoolean(KEY_SOUNDS, true)
    }

    fun setSoundsEnabled(enabled: Boolean) {
        Log.d("SettingsManager", "Sounds enabled: $enabled")
        prefs.edit().putBoolean(KEY_SOUNDS, enabled).apply()
    }

    fun areClicksEnabled(): Boolean {
        return prefs.getBoolean(KEY_CLICKS, true)
    }

    fun setClicksEnabled(enabled: Boolean) {
        Log.d("SettingsManager", "Clicks enabled: $enabled")
        prefs.edit().putBoolean(KEY_CLICKS, enabled).apply()
    }

    fun areNotificationSoundsEnabled(): Boolean {
        return prefs.getBoolean(KEY_SOUND_NOTIFICATIONS, true)
    }

    fun setNotificationSoundsEnabled(enabled: Boolean) {
        Log.d("SettingsManager", "Notification sounds enabled: $enabled")
        prefs.edit().putBoolean(KEY_SOUND_NOTIFICATIONS, enabled).apply()
    }

    fun areAlarmSoundsEnabled(): Boolean {
        return prefs.getBoolean(KEY_SOUND_ALARMS, true)
    }

    fun setAlarmSoundsEnabled(enabled: Boolean) {
        Log.d("SettingsManager", "Alarm sounds enabled: $enabled")
        prefs.edit().putBoolean(KEY_SOUND_ALARMS, enabled).apply()
    }

    fun areConfirmationSoundsEnabled(): Boolean {
        return prefs.getBoolean(KEY_SOUND_CONFIRMATION, true)
    }

    fun setConfirmationSoundsEnabled(enabled: Boolean) {
        Log.d("SettingsManager", "Confirmation sounds enabled: $enabled")
        prefs.edit().putBoolean(KEY_SOUND_CONFIRMATION, enabled).apply()
    }

    fun areReminderSoundsEnabled(): Boolean {
        return prefs.getBoolean(KEY_SOUND_REMINDERS, true)
    }

    fun setReminderSoundsEnabled(enabled: Boolean) {
        Log.d("SettingsManager", "Reminder sounds enabled: $enabled")
        prefs.edit().putBoolean(KEY_SOUND_REMINDERS, enabled).apply()
    }

    enum class SoundCategory {
        NOTIFICATIONS,
        ALARMS,
        INTERACTION,
        CONFIRMATION,
        REMINDERS
    }

    fun canPlaySound(category: SoundCategory): Boolean {
        if (!areSoundsEnabled()) return false
        return when (category) {
            SoundCategory.NOTIFICATIONS -> areNotificationSoundsEnabled()
            SoundCategory.ALARMS -> areAlarmSoundsEnabled()
            SoundCategory.INTERACTION -> areClicksEnabled()
            SoundCategory.CONFIRMATION -> areConfirmationSoundsEnabled()
            SoundCategory.REMINDERS -> areReminderSoundsEnabled()
        }
    }

    fun getThemeMode(): String {
        if (!::prefs.isInitialized) return _themeModeFlow.value
        val stored = prefs.getString(KEY_THEME_MODE, null)
        if (stored != null) return stored
        // backward compat
        return if (prefs.getBoolean(KEY_DARK_MODE, false)) "dark" else "light"
    }

    fun setThemeMode(mode: String) {
        val safe = if (mode in setOf("system", "light", "dark")) mode else "system"
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_THEME_MODE, safe).putBoolean(KEY_DARK_MODE, safe == "dark").apply()
        }
        _themeModeFlow.value = safe
    }

    /**
     * Resuelve si la app está en modo oscuro fuera de Compose.
     * Dentro de @Composable usar siempre MedTheme.isDark (reactivo a themeModeFlow y al tema del sistema).
     */
    fun isDarkMode(context: Context? = null): Boolean {
        return when (getThemeMode()) {
            "dark" -> true
            "light" -> false
            else -> {
                val nightMode = context?.resources?.configuration?.uiMode
                    ?.and(android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                nightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    fun getTimeFormatMode(): String =
        if (::prefs.isInitialized) prefs.getString(KEY_TIME_FORMAT, "12h") ?: "12h" else "12h"

    fun setTimeFormatMode(mode: String) {
        val safe = if (mode in setOf("system", "12h", "24h")) mode else "12h"
        if (::prefs.isInitialized) prefs.edit().putString(KEY_TIME_FORMAT, safe).apply()
    }

    fun is24HourClock(context: Context? = null): Boolean {
        return when (getTimeFormatMode()) {
            "24h" -> true
            "12h" -> false
            else -> context?.let { android.text.format.DateFormat.is24HourFormat(it) } ?: false
        }
    }

    fun setDarkMode(enabled: Boolean) {
        setThemeMode(if (enabled) "dark" else "light")
    }

    fun getPopupMode(): String {
        return prefs.getString(KEY_POPUP_MODE, "both") ?: "both"
    }

    fun setPopupMode(mode: String) {
        Log.d("SettingsManager", "Popup mode: $mode")
        prefs.edit().putString(KEY_POPUP_MODE, mode).apply()
    }

    fun getLanguage(): String {
        if (!::prefs.isInitialized) return _languageFlow.value
        return AppLocaleManager.normalizeLanguageCode(
            prefs.getString(KEY_LANGUAGE, AppLocaleManager.DEFAULT_LANGUAGE)
        )
    }

    fun setLanguage(lang: String, commit: Boolean = false) {
        val safe = AppLocaleManager.normalizeLanguageCode(lang)
        if (::prefs.isInitialized) {
            Log.d("SettingsManager", "Language: $safe")
            val editor = prefs.edit().putString(KEY_LANGUAGE, safe)
            if (commit) editor.commit() else editor.apply()
        }
        _languageFlow.value = safe
    }

    fun isReportWeeklyEnabled(): Boolean {
        return prefs.getBoolean(KEY_REPORT_WEEKLY, false)
    }

    fun setReportWeeklyEnabled(enabled: Boolean) {
        Log.d("SettingsManager", "Report weekly: $enabled")
        prefs.edit().putBoolean(KEY_REPORT_WEEKLY, enabled).apply()
    }

    fun isReportMonthlyEnabled(): Boolean {
        return prefs.getBoolean(KEY_REPORT_MONTHLY, false)
    }

    fun setReportMonthlyEnabled(enabled: Boolean) {
        Log.d("SettingsManager", "Report monthly: $enabled")
        prefs.edit().putBoolean(KEY_REPORT_MONTHLY, enabled).apply()
    }

    // --- Categorías individuales de notificaciones ---
    fun isNotifMedRemindersEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_MED_REMINDERS, true)
    fun setNotifMedRemindersEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_MED_REMINDERS, enabled).apply()

    fun isNotifUpcomingDosesEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_UPCOMING_DOSES, true)
    fun setNotifUpcomingDosesEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_UPCOMING_DOSES, enabled).apply()

    fun isNotifPendingDosesEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_PENDING_DOSES, true)
    fun setNotifPendingDosesEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_PENDING_DOSES, enabled).apply()

    fun isNotifMissedDosesEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_MISSED_DOSES, true)
    fun setNotifMissedDosesEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_MISSED_DOSES, enabled).apply()

    fun isNotifTreatmentRemindersEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_TREATMENT_REMINDERS, true)
    fun setNotifTreatmentRemindersEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_TREATMENT_REMINDERS, enabled).apply()

    fun isNotifStockAlertsEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_STOCK_ALERTS, true)
    fun setNotifStockAlertsEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_STOCK_ALERTS, enabled).apply()

    fun isNotifFamilyEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_FAMILY, true)
    fun setNotifFamilyEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_FAMILY, enabled).apply()

    fun isNotifInfoEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_INFO, true)
    fun setNotifInfoEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_INFO, enabled).apply()

    // Reutiliza NotificationConfig.minutosAntes (15 min predeterminado si no existe preferencia previa).
    fun getNotifMinutesBefore(): Int {
        val defaultMinutes = com.feliz.medfamilia.data.model.NotificationConfig().minutosAntes
        if (!::prefs.isInitialized) return defaultMinutes
        return prefs.getInt(KEY_NOTIF_MINUTES_BEFORE, defaultMinutes).coerceIn(0, 1440)
    }

    fun setNotifMinutesBefore(minutes: Int) {
        if (!::prefs.isInitialized) return
        prefs.edit().putInt(KEY_NOTIF_MINUTES_BEFORE, minutes.coerceIn(0, 1440)).apply()
    }

    fun getNotificationConfig(medicationId: String = ""): com.feliz.medfamilia.data.model.NotificationConfig {
        return com.feliz.medfamilia.data.model.NotificationConfig(
            medicationId = medicationId,
            minutosAntes = getNotifMinutesBefore(),
            repetirCadaMin = 0,
            maxRepeticiones = 0
        )
    }

    // --- Frecuencia de recordatorios informativos y preferencias adicionales ---
    fun getReminderFrequency(): String = prefs.getString(KEY_REMINDER_FREQUENCY, "weekly") ?: "weekly"
    fun setReminderFrequency(freq: String) = prefs.edit().putString(KEY_REMINDER_FREQUENCY, freq).apply()

    fun isVibrationEnabled(): Boolean =
        if (::prefs.isInitialized) prefs.getBoolean(KEY_VIBRATION_ENABLED, true) else true

    fun setVibrationEnabled(enabled: Boolean) {
        if (!::prefs.isInitialized) return
        prefs.edit().putBoolean(KEY_VIBRATION_ENABLED, enabled).apply()
    }

    fun isQuietHoursEnabled(): Boolean = prefs.getBoolean(KEY_QUIET_HOURS_ENABLED, false)
    fun setQuietHoursEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_QUIET_HOURS_ENABLED, enabled).apply()

    fun getQuietHoursStart(): String =
        if (::prefs.isInitialized) prefs.getString(KEY_QUIET_HOURS_START, "22:00") ?: "22:00" else "22:00"

    fun setQuietHoursStart(hhMm: String) {
        if (!::prefs.isInitialized) return
        prefs.edit().putString(KEY_QUIET_HOURS_START, MedicationNotificationPolicy.normalizeHhMm(hhMm)).apply()
    }

    fun getQuietHoursEnd(): String =
        if (::prefs.isInitialized) prefs.getString(KEY_QUIET_HOURS_END, "07:00") ?: "07:00" else "07:00"

    fun setQuietHoursEnd(hhMm: String) {
        if (!::prefs.isInitialized) return
        prefs.edit().putString(KEY_QUIET_HOURS_END, MedicationNotificationPolicy.normalizeHhMm(hhMm)).apply()
    }

    fun isWeekendNotifEnabled(): Boolean = prefs.getBoolean(KEY_WEEKEND_NOTIF_ENABLED, true)
    fun setWeekendNotifEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_WEEKEND_NOTIF_ENABLED, enabled).apply()

    // --- Preferencias de visualización y ordenamiento por módulo ---
    fun getTreatmentViewMode(): String =
        if (::prefs.isInitialized) prefs.getString(KEY_TREATMENTS_VIEW_MODE, "LIST") ?: "LIST" else "LIST"

    fun setTreatmentViewMode(mode: String) {
        if (::prefs.isInitialized) prefs.edit().putString(KEY_TREATMENTS_VIEW_MODE, mode).apply()
    }

    fun getTreatmentSortOption(): String =
        if (::prefs.isInitialized) prefs.getString(KEY_TREATMENTS_SORT, "START_NEWEST") ?: "START_NEWEST" else "START_NEWEST"

    fun setTreatmentSortOption(option: String) {
        if (::prefs.isInitialized) prefs.edit().putString(KEY_TREATMENTS_SORT, option).apply()
    }

    fun getTherapyViewMode(): String =
        if (::prefs.isInitialized) prefs.getString(KEY_THERAPIES_VIEW_MODE, "LIST") ?: "LIST" else "LIST"

    fun setTherapyViewMode(mode: String) {
        if (::prefs.isInitialized) prefs.edit().putString(KEY_THERAPIES_VIEW_MODE, mode).apply()
    }

    fun getTherapySortOption(): String =
        if (::prefs.isInitialized) prefs.getString(KEY_THERAPIES_SORT, "START_NEWEST") ?: "START_NEWEST" else "START_NEWEST"

    fun setTherapySortOption(option: String) {
        if (::prefs.isInitialized) prefs.edit().putString(KEY_THERAPIES_SORT, option).apply()
    }

    // --- Privacidad de estado en línea (presencia en tiempo real) ---
    fun getPresenceVisibilityMode(): String =
        if (::prefs.isInitialized) prefs.getString(KEY_PRESENCE_VISIBILITY, "ALL_FAMILIES") ?: "ALL_FAMILIES" else "ALL_FAMILIES"

    fun setPresenceVisibilityMode(mode: String) {
        if (::prefs.isInitialized) prefs.edit().putString(KEY_PRESENCE_VISIBILITY, mode).apply()
    }

    fun getPresenceAwayMinutes(): Int =
        if (::prefs.isInitialized) prefs.getInt(KEY_PRESENCE_AWAY_MINUTES, 5).coerceIn(1, 60) else 5

    fun setPresenceAwayMinutes(minutes: Int) {
        if (::prefs.isInitialized) prefs.edit().putInt(KEY_PRESENCE_AWAY_MINUTES, minutes.coerceIn(1, 60)).apply()
    }

    fun getOrCreateDeviceSessionId(): String {
        if (!::prefs.isInitialized) return "android_${java.util.UUID.randomUUID()}"
        val existing = prefs.getString(KEY_PRESENCE_DEVICE_SESSION_ID, "").orEmpty()
        if (existing.isNotBlank()) return existing
        val created = "android_${java.util.UUID.randomUUID()}"
        prefs.edit().putString(KEY_PRESENCE_DEVICE_SESSION_ID, created).apply()
        return created
    }
}
