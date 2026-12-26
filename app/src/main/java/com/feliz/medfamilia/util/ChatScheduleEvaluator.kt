package com.feliz.medfamilia.util

import android.content.Context
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatClosedWritePolicy
import com.feliz.medfamilia.data.model.ChatDayScheduleConfig
import com.feliz.medfamilia.data.model.ChatManualOverrideMode
import com.feliz.medfamilia.data.model.ChatScheduleEvaluation
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.defaultWeekChatSchedule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class TimeZoneOption(
    val zoneId: String,
    val label: String
)

object ChatScheduleEvaluator {

    const val CLOSED_NOTICE_TEXT =
        "El chat familiar está cerrado en este momento. Podrás enviar mensajes nuevamente cuando se abra según el horario establecido."

    val orderedDays: List<Pair<String, String>> = listOf(
        "1" to "Lunes",
        "2" to "Martes",
        "3" to "Miércoles",
        "4" to "Jueves",
        "5" to "Viernes",
        "6" to "Sábado",
        "7" to "Domingo"
    )

    val shortDayNames: Map<String, String> = mapOf(
        "1" to "Lun",
        "2" to "Mar",
        "3" to "Mié",
        "4" to "Jue",
        "5" to "Vie",
        "6" to "Sáb",
        "7" to "Dom"
    )

    private val time12hFormatter = DateTimeFormatter.ofPattern("hh:mm a", Locale.forLanguageTag("es-ES"))
    private val time24hFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    fun resolveZoneId(rawZone: String, fallbackOffsetMinutes: Int = 0): ZoneId {
        val clean = rawZone.trim()
        if (clean.isNotEmpty()) {
            val parsed = runCatching { ZoneId.of(clean) }.getOrNull()
            if (parsed != null) return parsed
        }
        return runCatching { ZoneOffset.ofTotalSeconds(fallbackOffsetMinutes * 60) }
            .getOrElse { ZoneId.systemDefault() }
    }

    fun currentOffsetMinutes(zoneId: ZoneId, atMillis: Long = System.currentTimeMillis()): Int {
        val offset = zoneId.rules.getOffset(Instant.ofEpochMilli(atMillis))
        return offset.totalSeconds / 60
    }

    fun parseClosedWritePolicy(raw: String): ChatClosedWritePolicy =
        ChatClosedWritePolicy.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: ChatClosedWritePolicy.NO_ONE

    fun parseManualOverrideMode(raw: String): ChatManualOverrideMode =
        ChatManualOverrideMode.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: ChatManualOverrideMode.NONE

    fun normalizedDaySchedules(raw: Map<String, ChatDayScheduleConfig>): Map<String, ChatDayScheduleConfig> {
        val base = defaultWeekChatSchedule().toMutableMap()
        raw.forEach { (k, v) ->
            if (k in base) {
                base[k] = v.copy(
                    openMinute = v.openMinute.coerceIn(0, 1439),
                    closeMinute = v.closeMinute.coerceIn(0, 1439)
                )
            }
        }
        return base
    }

    fun evaluate(
        config: FamilyChatConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): ChatScheduleEvaluation {
        val zoneId = resolveZoneId(config.scheduleTimeZone, config.scheduleTimezoneOffsetMinutes)
        val offsetMin = currentOffsetMinutes(zoneId, nowMillis)
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val policy = parseClosedWritePolicy(config.closedWritePolicy)
        val schedules = normalizedDaySchedules(config.daySchedules)
        val rawOverride = parseManualOverrideMode(config.manualOverrideMode)
        val until = config.manualOverrideUntilMillis
        val hasUntil = until != null && until > 0L
        val overrideActive = rawOverride != ChatManualOverrideMode.NONE && (!hasUntil || nowMillis < until!!)
        val effectiveOverride = if (overrideActive) rawOverride else ChatManualOverrideMode.NONE

        val autoActive = config.autoScheduleEnabled && !config.autoSchedulePaused
        val scheduledOpenNow = if (!autoActive) {
            true
        } else {
            isScheduleWindowOpen(nowZdt, schedules)
        }

        val isOpen = when (effectiveOverride) {
            ChatManualOverrideMode.MANUAL_OPEN,
            ChatManualOverrideMode.OPEN_EXTRA -> true
            ChatManualOverrideMode.MANUAL_CLOSED,
            ChatManualOverrideMode.CLOSED_EXTRA -> false
            ChatManualOverrideMode.NONE -> scheduledOpenNow
        }

        val todayRule = schedules[nowZdt.dayOfWeek.value.toString()] ?: ChatDayScheduleConfig()
        val todayLabel = when {
            config.autoSchedulePaused -> "Programación en pausa temporal"
            !config.autoScheduleEnabled -> "Sin restricción horaria"
            !todayRule.enabled -> "Cerrado todo el día (${orderedDays[nowZdt.dayOfWeek.value - 1].second})"
            todayRule.openMinute == todayRule.closeMinute -> "Abierto 24 horas"
            else -> "${formatMinuteOfDay12h(todayRule.openMinute)} – ${formatMinuteOfDay12h(todayRule.closeMinute)}"
        }

        val nextOpen = if (autoActive) findNextBoundary(nowMillis, zoneId, schedules, lookForOpen = true) else null
        val nextClose = if (autoActive) findNextBoundary(nowMillis, zoneId, schedules, lookForOpen = false) else null

        val effectiveNextOpen = when {
            effectiveOverride in setOf(ChatManualOverrideMode.MANUAL_CLOSED, ChatManualOverrideMode.CLOSED_EXTRA) &&
                hasUntil && until!! > nowMillis -> until
            else -> nextOpen
        }
        val effectiveNextClose = when {
            effectiveOverride in setOf(ChatManualOverrideMode.MANUAL_OPEN, ChatManualOverrideMode.OPEN_EXTRA) &&
                hasUntil && until!! > nowMillis -> until
            else -> nextClose
        }

        val eventKey = computeCurrentEventKey(
            config = config,
            overrideActive = overrideActive,
            overrideMode = effectiveOverride,
            autoActive = autoActive,
            isOpen = isOpen,
            nowMillis = nowMillis,
            zoneId = zoneId,
            schedules = schedules
        )

        val closedNotice = when {
            isOpen -> ""
            effectiveOverride == ChatManualOverrideMode.CLOSED_EXTRA ->
                "$CLOSED_NOTICE_TEXT (Cierre extraordinario${if (config.manualOverrideReason.isNotBlank()) ": ${config.manualOverrideReason}" else ""})."
            effectiveOverride == ChatManualOverrideMode.MANUAL_CLOSED ->
                "$CLOSED_NOTICE_TEXT (Cerrado manualmente por administración)."
            else -> CLOSED_NOTICE_TEXT
        }

        return ChatScheduleEvaluation(
            isOpen = isOpen,
            autoScheduleEnabled = config.autoScheduleEnabled,
            autoSchedulePaused = config.autoSchedulePaused,
            manualOverride = effectiveOverride,
            manualOverrideActive = overrideActive,
            manualOverrideUntilMillis = if (overrideActive) until else null,
            manualOverrideByName = config.manualOverrideByName,
            closedWritePolicy = policy,
            timeZoneId = zoneId.id,
            timezoneOffsetMinutes = offsetMin,
            todayWindowLabel = todayLabel,
            nextOpenEpochMillis = effectiveNextOpen,
            nextCloseEpochMillis = effectiveNextClose,
            nextOpenDisplay = effectiveNextOpen?.let { formatBoundaryDisplay(it, nowZdt.toLocalDate(), zoneId) }.orEmpty(),
            nextCloseDisplay = effectiveNextClose?.let { formatBoundaryDisplay(it, nowZdt.toLocalDate(), zoneId) }.orEmpty(),
            statusHeadline = if (isOpen) "CHAT ABIERTO" else "CHAT CERRADO",
            closedNotice = closedNotice,
            transitionEventKey = eventKey
        )
    }

    fun isScheduleWindowOpen(
        zdt: ZonedDateTime,
        daySchedules: Map<String, ChatDayScheduleConfig>
    ): Boolean {
        val dow = zdt.dayOfWeek.value
        val prevDow = if (dow == 1) 7 else dow - 1
        val localMin = zdt.hour * 60 + zdt.minute
        val today = daySchedules[dow.toString()] ?: ChatDayScheduleConfig()
        val yesterday = daySchedules[prevDow.toString()] ?: ChatDayScheduleConfig()

        val todayOpen = today.enabled && when {
            today.openMinute < today.closeMinute -> localMin in today.openMinute until today.closeMinute
            today.openMinute > today.closeMinute -> localMin >= today.openMinute
            else -> true
        }
        val wrapOpen = yesterday.enabled &&
            yesterday.openMinute > yesterday.closeMinute &&
            localMin < yesterday.closeMinute
        return todayOpen || wrapOpen
    }

    fun findNextBoundary(
        fromMillis: Long,
        zoneId: ZoneId,
        daySchedules: Map<String, ChatDayScheduleConfig>,
        lookForOpen: Boolean
    ): Long? {
        val startZdt = Instant.ofEpochMilli(fromMillis).atZone(zoneId)
        val baseDate = startZdt.toLocalDate()
        var best: Long? = null

        for (offset in -1..8) {
            val date = baseDate.plusDays(offset.toLong())
            val rule = daySchedules[date.dayOfWeek.value.toString()] ?: ChatDayScheduleConfig()
            if (!rule.enabled || rule.openMinute == rule.closeMinute) continue

            val candidateMillis = if (lookForOpen) {
                val openZdt = ZonedDateTime.of(
                    date,
                    LocalTime.of(rule.openMinute / 60, rule.openMinute % 60),
                    zoneId
                )
                openZdt.toInstant().toEpochMilli()
            } else {
                val closeDate = if (rule.openMinute > rule.closeMinute) date.plusDays(1) else date
                val closeZdt = ZonedDateTime.of(
                    closeDate,
                    LocalTime.of(rule.closeMinute / 60, rule.closeMinute % 60),
                    zoneId
                )
                closeZdt.toInstant().toEpochMilli()
            }

            if (candidateMillis <= fromMillis) continue
            val beforeOpen = isScheduleWindowOpen(Instant.ofEpochMilli(candidateMillis - 1000L).atZone(zoneId), daySchedules)
            val atOpen = isScheduleWindowOpen(Instant.ofEpochMilli(candidateMillis + 1000L).atZone(zoneId), daySchedules)
            val isRealTransition = if (lookForOpen) (!beforeOpen && atOpen) else (beforeOpen && !atOpen)
            if (isRealTransition && (best == null || candidateMillis < best)) {
                best = candidateMillis
            }
        }
        return best
    }

    fun nextOppositeBoundary(
        config: FamilyChatConfig,
        openingNow: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        if (!config.autoScheduleEnabled || config.autoSchedulePaused) return null
        val zoneId = resolveZoneId(config.scheduleTimeZone, config.scheduleTimezoneOffsetMinutes)
        val schedules = normalizedDaySchedules(config.daySchedules)
        return findNextBoundary(nowMillis, zoneId, schedules, lookForOpen = !openingNow)
    }

    private fun computeCurrentEventKey(
        config: FamilyChatConfig,
        overrideActive: Boolean,
        overrideMode: ChatManualOverrideMode,
        autoActive: Boolean,
        isOpen: Boolean,
        nowMillis: Long,
        zoneId: ZoneId,
        schedules: Map<String, ChatDayScheduleConfig>
    ): String {
        if (overrideActive) {
            return "OVERRIDE_${overrideMode.name}_${config.manualOverrideAtMillis}"
        }
        if (!autoActive) return ""
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val baseDate = nowZdt.toLocalDate()
        var latestTs = -1L
        var latestPrefix = if (isOpen) "AUTO_OPEN" else "AUTO_CLOSE"
        var latestDate = baseDate.toString()
        var latestMin = 0

        for (offset in -7..0) {
            val date = baseDate.plusDays(offset.toLong())
            val rule = schedules[date.dayOfWeek.value.toString()] ?: ChatDayScheduleConfig()
            if (!rule.enabled || rule.openMinute == rule.closeMinute) continue

            val candidates = listOf(
                Triple("AUTO_OPEN", date, rule.openMinute),
                Triple(
                    "AUTO_CLOSE",
                    if (rule.openMinute > rule.closeMinute) date.plusDays(1) else date,
                    rule.closeMinute
                )
            )
            for ((prefix, boundaryDate, minute) in candidates) {
                val ts = ZonedDateTime.of(
                    boundaryDate,
                    LocalTime.of(minute / 60, minute % 60),
                    zoneId
                ).toInstant().toEpochMilli()
                if (ts <= nowMillis && ts > latestTs) {
                    val expectedOpen = prefix == "AUTO_OPEN"
                    if (expectedOpen == isOpen) {
                        latestTs = ts
                        latestPrefix = prefix
                        latestDate = boundaryDate.toString()
                        latestMin = minute
                    }
                }
            }
        }
        return if (latestTs > 0L) "${latestPrefix}_${latestDate}_$latestMin" else ""
    }

    fun applyScheduleToAllDays(
        openMinute: Int,
        closeMinute: Int,
        enabled: Boolean = true
    ): Map<String, ChatDayScheduleConfig> {
        val rule = ChatDayScheduleConfig(
            enabled = enabled,
            openMinute = openMinute.coerceIn(0, 1439),
            closeMinute = closeMinute.coerceIn(0, 1439)
        )
        return (1..7).associate { it.toString() to rule }
    }

    fun applyScheduleToWeekdays(
        current: Map<String, ChatDayScheduleConfig>,
        openMinute: Int,
        closeMinute: Int,
        enabled: Boolean = true
    ): Map<String, ChatDayScheduleConfig> {
        val mutable = normalizedDaySchedules(current).toMutableMap()
        val rule = ChatDayScheduleConfig(enabled, openMinute.coerceIn(0, 1439), closeMinute.coerceIn(0, 1439))
        for (d in 1..5) mutable[d.toString()] = rule
        return mutable
    }

    fun applyScheduleToWeekend(
        current: Map<String, ChatDayScheduleConfig>,
        openMinute: Int,
        closeMinute: Int,
        enabled: Boolean = true
    ): Map<String, ChatDayScheduleConfig> {
        val mutable = normalizedDaySchedules(current).toMutableMap()
        val rule = ChatDayScheduleConfig(enabled, openMinute.coerceIn(0, 1439), closeMinute.coerceIn(0, 1439))
        for (d in 6..7) mutable[d.toString()] = rule
        return mutable
    }

    fun copyDayScheduleToDays(
        current: Map<String, ChatDayScheduleConfig>,
        sourceDayKey: String,
        targetDayKeys: Set<String>
    ): Map<String, ChatDayScheduleConfig> {
        val normalized = normalizedDaySchedules(current)
        val source = normalized[sourceDayKey] ?: return normalized
        val mutable = normalized.toMutableMap()
        targetDayKeys.forEach { target ->
            if (target in mutable) mutable[target] = source.copy()
        }
        return mutable
    }

    fun formatMinuteOfDay12h(minuteOfDay: Int): String {
        val clean = minuteOfDay.coerceIn(0, 1439)
        return LocalTime.of(clean / 60, clean % 60).format(time12hFormatter)
    }

    fun formatMinuteOfDay24h(minuteOfDay: Int): String {
        val clean = minuteOfDay.coerceIn(0, 1439)
        return LocalTime.of(clean / 60, clean % 60).format(time24hFormatter)
    }

    fun formatBoundaryDisplay(
        epochMillis: Long,
        today: LocalDate,
        zoneId: ZoneId
    ): String {
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        val timeText = zdt.toLocalTime().format(time12hFormatter)
        val date = zdt.toLocalDate()
        return when {
            date == today -> "Hoy, $timeText"
            date == today.plusDays(1) -> "Mañana, $timeText"
            else -> {
                val shortDay = shortDayNames[date.dayOfWeek.value.toString()].orEmpty()
                "$shortDay ${date.dayOfMonth}/${date.monthValue}, $timeText"
            }
        }
    }

    fun commonTimeZones(): List<TimeZoneOption> {
        val deviceId = ZoneId.systemDefault().id
        val base = listOf(
            TimeZoneOption("America/Santo_Domingo", "República Dominicana (UTC-4)"),
            TimeZoneOption("America/New_York", "Este EE. UU. — Nueva York"),
            TimeZoneOption("America/Mexico_City", "México — CDMX"),
            TimeZoneOption("America/Bogota", "Colombia — Bogotá (UTC-5)"),
            TimeZoneOption("America/Lima", "Perú — Lima (UTC-5)"),
            TimeZoneOption("America/Santiago", "Chile — Santiago"),
            TimeZoneOption("America/Argentina/Buenos_Aires", "Argentina — Buenos Aires"),
            TimeZoneOption("Europe/Madrid", "España — Madrid"),
            TimeZoneOption("UTC", "Tiempo Universal (UTC)")
        )
        return if (base.any { it.zoneId == deviceId }) base
        else listOf(TimeZoneOption(deviceId, "Zona del dispositivo ($deviceId)")) + base
    }

    fun closedNoticeText(context: Context): String =
        AppLocaleManager.localizedContext(context).getString(R.string.sched_closed_notice)

    fun localizedDayName(context: Context, dayKey: String): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return when (dayKey) {
            "1" -> ctx.getString(R.string.sched_day_1)
            "2" -> ctx.getString(R.string.sched_day_2)
            "3" -> ctx.getString(R.string.sched_day_3)
            "4" -> ctx.getString(R.string.sched_day_4)
            "5" -> ctx.getString(R.string.sched_day_5)
            "6" -> ctx.getString(R.string.sched_day_6)
            "7" -> ctx.getString(R.string.sched_day_7)
            else -> dayKey
        }
    }

    fun localizedShortDayName(context: Context, dayKey: String): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return when (dayKey) {
            "1" -> ctx.getString(R.string.sched_sday_1)
            "2" -> ctx.getString(R.string.sched_sday_2)
            "3" -> ctx.getString(R.string.sched_sday_3)
            "4" -> ctx.getString(R.string.sched_sday_4)
            "5" -> ctx.getString(R.string.sched_sday_5)
            "6" -> ctx.getString(R.string.sched_sday_6)
            "7" -> ctx.getString(R.string.sched_sday_7)
            else -> dayKey
        }
    }

    fun localizedClosedWritePolicyLabel(context: Context, policy: ChatClosedWritePolicy): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return when (policy) {
            ChatClosedWritePolicy.NO_ONE -> ctx.getString(R.string.sched_policy_no_one_lbl)
            ChatClosedWritePolicy.ADMINS_ONLY -> ctx.getString(R.string.sched_policy_admins_lbl)
            ChatClosedWritePolicy.HISTORY_ONLY -> ctx.getString(R.string.sched_policy_history_lbl)
        }
    }

    fun localizedClosedWritePolicyDescription(context: Context, policy: ChatClosedWritePolicy): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return when (policy) {
            ChatClosedWritePolicy.NO_ONE -> ctx.getString(R.string.sched_policy_no_one_desc)
            ChatClosedWritePolicy.ADMINS_ONLY -> ctx.getString(R.string.sched_policy_admins_desc)
            ChatClosedWritePolicy.HISTORY_ONLY -> ctx.getString(R.string.sched_policy_history_desc)
        }
    }

    fun localizedManualOverrideLabel(context: Context, mode: ChatManualOverrideMode): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return when (mode) {
            ChatManualOverrideMode.NONE -> ctx.getString(R.string.sched_ov_none)
            ChatManualOverrideMode.MANUAL_OPEN -> ctx.getString(R.string.sched_ov_manual_open)
            ChatManualOverrideMode.MANUAL_CLOSED -> ctx.getString(R.string.sched_ov_manual_closed)
            ChatManualOverrideMode.OPEN_EXTRA -> ctx.getString(R.string.sched_ov_extra_open)
            ChatManualOverrideMode.CLOSED_EXTRA -> ctx.getString(R.string.sched_ov_extra_close)
        }
    }

    fun formatMinuteOfDayForLocale(
        minuteOfDay: Int,
        locale: Locale,
        use24Hour: Boolean = false
    ): String {
        val clean = minuteOfDay.coerceIn(0, 1439)
        val pattern = if (use24Hour) "HH:mm" else "hh:mm a"
        return LocalTime.of(clean / 60, clean % 60).format(DateTimeFormatter.ofPattern(pattern, locale))
    }

    fun localizedFormatMinuteOfDay(
        context: Context,
        minuteOfDay: Int,
        use24Hour: Boolean = SettingsManager.is24HourClock(context)
    ): String = formatMinuteOfDayForLocale(minuteOfDay, AppLocaleManager.activeLocale(), use24Hour)

    fun localizedTodayWindowLabel(
        context: Context,
        config: FamilyChatConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val ctx = AppLocaleManager.localizedContext(context)
        val zoneId = resolveZoneId(config.scheduleTimeZone, config.scheduleTimezoneOffsetMinutes)
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val schedules = normalizedDaySchedules(config.daySchedules)
        val todayRule = schedules[nowZdt.dayOfWeek.value.toString()] ?: ChatDayScheduleConfig()
        val locale = AppLocaleManager.activeLocale()
        val use24h = SettingsManager.is24HourClock(ctx)
        return when {
            config.autoSchedulePaused -> ctx.getString(R.string.sched_today_paused)
            !config.autoScheduleEnabled -> ctx.getString(R.string.sched_today_unrestricted)
            !todayRule.enabled -> ctx.getString(
                R.string.sched_today_closed_fmt,
                localizedDayName(ctx, nowZdt.dayOfWeek.value.toString())
            )
            todayRule.openMinute == todayRule.closeMinute -> ctx.getString(R.string.sched_today_24h)
            else -> {
                val o = formatMinuteOfDayForLocale(todayRule.openMinute, locale, use24h)
                val c = formatMinuteOfDayForLocale(todayRule.closeMinute, locale, use24h)
                "$o – $c"
            }
        }
    }

    fun formatBoundaryForLocale(
        epochMillis: Long,
        today: LocalDate,
        zoneId: ZoneId,
        locale: Locale,
        use24Hour: Boolean,
        todayPattern: String,
        tomorrowPattern: String,
        shortDayProvider: (String) -> String
    ): String {
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        val timePattern = if (use24Hour) "HH:mm" else "hh:mm a"
        val timeText = zdt.toLocalTime().format(DateTimeFormatter.ofPattern(timePattern, locale))
        val date = zdt.toLocalDate()
        return when {
            date == today -> String.format(locale, todayPattern, timeText)
            date == today.plusDays(1) -> String.format(locale, tomorrowPattern, timeText)
            else -> {
                val shortDay = shortDayProvider(date.dayOfWeek.value.toString())
                "$shortDay ${date.dayOfMonth}/${date.monthValue}, $timeText"
            }
        }
    }

    fun localizedBoundaryDisplay(
        context: Context,
        epochMillis: Long,
        today: LocalDate,
        zoneId: ZoneId
    ): String {
        val ctx = AppLocaleManager.localizedContext(context)
        val locale = AppLocaleManager.activeLocale()
        val use24h = SettingsManager.is24HourClock(ctx)
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        val timePattern = if (use24h) "HH:mm" else "hh:mm a"
        val timeText = zdt.toLocalTime().format(DateTimeFormatter.ofPattern(timePattern, locale))
        val date = zdt.toLocalDate()
        return when {
            date == today -> ctx.getString(R.string.sched_bound_today_fmt, timeText)
            date == today.plusDays(1) -> ctx.getString(R.string.sched_bound_tomorrow_fmt, timeText)
            else -> {
                val shortDay = localizedShortDayName(ctx, date.dayOfWeek.value.toString())
                "$shortDay ${date.dayOfMonth}/${date.monthValue}, $timeText"
            }
        }
    }

    fun localizedNextOpenDisplay(
        context: Context,
        evaluation: ChatScheduleEvaluation,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val epoch = evaluation.nextOpenEpochMillis ?: return ""
        if (epoch <= 0L) return ""
        val zoneId = resolveZoneId(evaluation.timeZoneId, evaluation.timezoneOffsetMinutes)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return localizedBoundaryDisplay(context, epoch, today, zoneId)
    }

    fun localizedNextCloseDisplay(
        context: Context,
        evaluation: ChatScheduleEvaluation,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val epoch = evaluation.nextCloseEpochMillis ?: return ""
        if (epoch <= 0L) return ""
        val zoneId = resolveZoneId(evaluation.timeZoneId, evaluation.timezoneOffsetMinutes)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return localizedBoundaryDisplay(context, epoch, today, zoneId)
    }

    fun commonTimeZones(context: Context): List<TimeZoneOption> {
        val ctx = AppLocaleManager.localizedContext(context)
        val deviceId = ZoneId.systemDefault().id
        val base = listOf(
            TimeZoneOption("America/Santo_Domingo", ctx.getString(R.string.sched_tz_rd)),
            TimeZoneOption("America/New_York", ctx.getString(R.string.sched_tz_ny)),
            TimeZoneOption("America/Mexico_City", ctx.getString(R.string.sched_tz_mx)),
            TimeZoneOption("America/Bogota", ctx.getString(R.string.sched_tz_co)),
            TimeZoneOption("America/Lima", ctx.getString(R.string.sched_tz_pe)),
            TimeZoneOption("America/Santiago", ctx.getString(R.string.sched_tz_cl)),
            TimeZoneOption("America/Argentina/Buenos_Aires", ctx.getString(R.string.sched_tz_ar)),
            TimeZoneOption("Europe/Madrid", ctx.getString(R.string.sched_tz_es)),
            TimeZoneOption("UTC", ctx.getString(R.string.sched_tz_utc))
        )
        return if (base.any { it.zoneId == deviceId }) base
        else listOf(TimeZoneOption(deviceId, ctx.getString(R.string.sched_tz_device_fmt, deviceId))) + base
    }
}
