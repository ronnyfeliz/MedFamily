package com.feliz.medfamilia.util

import android.content.Context
import com.feliz.medfamilia.data.model.ReportScheduleConfig
import org.json.JSONArray
import org.json.JSONObject

object ReportScheduleStore {

    private const val PREFS_NAME = "medfamilia_prefs"
    private const val LEGACY_PREF_KEY = "report_schedules_cache_json"

    private fun keyForUser(userId: String): String {
        val clean = userId.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")
        return if (clean.isBlank()) LEGACY_PREF_KEY else "${LEGACY_PREF_KEY}_$clean"
    }

    fun saveAll(context: Context, list: List<ReportScheduleConfig>, userId: String = "") {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val scoped = if (userId.isBlank()) {
            list
        } else {
            list.filter { it.userId.isBlank() || it.userId == userId }
        }
        val arr = JSONArray()
        scoped.forEach { s ->
            arr.put(JSONObject().apply {
                put("scheduleId", s.scheduleId)
                put("userId", s.userId)
                put("familyId", s.familyId)
                put("name", s.name)
                put("frequency", s.frequency)
                put("executionTime", s.executionTime)
                put("reportType", s.reportType)
                put("module", s.module)
                put("treatmentId", s.treatmentId)
                put("treatmentName", s.treatmentName)
                put("exportFormat", s.exportFormat)
                put("recipients", JSONArray(s.recipients))
                put("enabled", s.enabled)
                put("lastRunDate", s.lastRunDate)
                put("lastRunPeriodKey", s.lastRunPeriodKey)
                put("lastRunTimestamp", s.lastRunTimestamp)
                put("lastRunStatus", s.lastRunStatus)
                put("lastRunMessage", s.lastRunMessage)
                put("lastExportedFile", s.lastExportedFile)
                put("timeZoneId", s.timeZoneId)
                put("isSystemManagedAutoReport", s.isSystemManagedAutoReport)
                put("useRollingPeriod", s.useRollingPeriod)
                put("createdAt", s.createdAt)
                put("updatedAt", s.updatedAt)
            })
        }
        prefs.edit().putString(keyForUser(userId), arr.toString()).apply()
    }

    fun loadAll(context: Context, userId: String = ""): List<ReportScheduleConfig> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val scopedKey = keyForUser(userId)
        val raw = prefs.getString(scopedKey, null)
            ?: if (userId.isNotBlank()) prefs.getString(LEGACY_PREF_KEY, null) else null
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val entryUserId = o.optString("userId")
                    if (userId.isNotBlank() && entryUserId.isNotBlank() && entryUserId != userId) {
                        continue
                    }
                    val recArr = o.optJSONArray("recipients")
                    val recList = buildList {
                        if (recArr != null) {
                            for (j in 0 until recArr.length()) {
                                add(recArr.optString(j))
                            }
                        }
                    }.filter { it.isNotBlank() }
                    add(
                        ReportScheduleConfig(
                            scheduleId = o.optString("scheduleId"),
                            userId = entryUserId,
                            familyId = o.optString("familyId"),
                            name = o.optString("name"),
                            frequency = o.optString("frequency", "WEEKLY"),
                            executionTime = o.optString("executionTime", "08:00"),
                            reportType = o.optString("reportType", "WEEKLY"),
                            module = o.optString("module", "TREATMENTS"),
                            treatmentId = o.optString("treatmentId"),
                            treatmentName = o.optString("treatmentName"),
                            exportFormat = o.optString("exportFormat", "PDF"),
                            recipients = recList,
                            enabled = o.optBoolean("enabled", true),
                            lastRunDate = o.optString("lastRunDate"),
                            lastRunPeriodKey = o.optString("lastRunPeriodKey"),
                            lastRunTimestamp = o.optLong("lastRunTimestamp", 0L),
                            lastRunStatus = o.optString("lastRunStatus", "PENDIENTE"),
                            lastRunMessage = o.optString("lastRunMessage"),
                            lastExportedFile = o.optString("lastExportedFile"),
                            timeZoneId = o.optString("timeZoneId"),
                            isSystemManagedAutoReport = o.optBoolean("isSystemManagedAutoReport", false),
                            useRollingPeriod = o.optBoolean("useRollingPeriod", false),
                            createdAt = o.optLong("createdAt", 0L),
                            updatedAt = o.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun hasEnabledSchedules(context: Context, userId: String = ""): Boolean {
        val loaded = loadAll(context, userId)
        return ReportScheduleEvaluator.shouldRunPeriodicWorker(loaded)
    }

    /** Verifica sin inicializar Firebase si alguna cuenta en caché tiene reportes automáticos activos. */
    fun hasAnyEnabledCachedSchedules(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val keys = prefs.all.keys.filter { it.startsWith(LEGACY_PREF_KEY) }
        return keys.any { key ->
            val raw = prefs.getString(key, null) ?: return@any false
            runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).any { idx ->
                    arr.getJSONObject(idx).optBoolean("enabled", false)
                }
            }.getOrDefault(false)
        }
    }
}
