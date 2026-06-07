package com.feliz.medfamilia.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Log

object SettingsManager {

    private const val PREFS_NAME = "medfamilia_prefs"
    private const val KEY_NOTIFICATIONS = "notifications_enabled"
    private const val KEY_SOUNDS = "sounds_enabled"
    private const val KEY_CLICKS = "clicks_enabled"
    private const val KEY_DARK_MODE = "dark_mode"
    private const val KEY_POPUP_MODE = "popup_mode"
    private const val KEY_LANGUAGE = "language"
    private const val KEY_REPORT_WEEKLY = "report_weekly"
    private const val KEY_REPORT_MONTHLY = "report_monthly"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        Log.d("SettingsManager", "SettingsManager initialized")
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

    fun isDarkMode(): Boolean {
        return prefs.getBoolean(KEY_DARK_MODE, false)
    }

    fun setDarkMode(enabled: Boolean) {
        Log.d("SettingsManager", "Dark mode: $enabled")
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
    }

    fun getPopupMode(): String {
        return prefs.getString(KEY_POPUP_MODE, "both") ?: "both"
    }

    fun setPopupMode(mode: String) {
        Log.d("SettingsManager", "Popup mode: $mode")
        prefs.edit().putString(KEY_POPUP_MODE, mode).apply()
    }

    fun getLanguage(): String {
        return prefs.getString(KEY_LANGUAGE, "es") ?: "es"
    }

    fun setLanguage(lang: String) {
        Log.d("SettingsManager", "Language: $lang")
        prefs.edit().putString(KEY_LANGUAGE, lang).apply()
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
}
