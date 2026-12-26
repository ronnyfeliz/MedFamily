package com.feliz.medfamilia.util

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.feliz.medfamilia.MainActivity
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.model.MedicalOrPersonalNote
import com.feliz.medfamilia.data.model.NoteContextType
import com.feliz.medfamilia.data.model.NotePrivacyMode
import com.feliz.medfamilia.data.model.NoteStatus
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.TherapySessionStatus
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.receiver.AlarmReceiver
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object NotificationHelper {
    private fun buildTapPendingIntent(
        context: Context,
        notification: AppNotification,
        requestCode: Int
    ): PendingIntent {
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        NotificationNavigation.putExtras(tapIntent, notification)
        return PendingIntent.getActivity(
            context,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }


    const val NO_VIB_SUFFIX = "_novib"
    const val CHANNEL_ID = "med_familia_channel"
    const val CHANNEL_ID_NO_VIB = "${CHANNEL_ID}$NO_VIB_SUFFIX"
    const val CHANNEL_NAME = "MedFamily Recordatorios"
    const val CHANNEL_TAKEN_ID = "med_familia_taken_channel"
    const val CHANNEL_TAKEN_ID_NO_VIB = "${CHANNEL_TAKEN_ID}$NO_VIB_SUFFIX"
    const val CHANNEL_NOT_TAKEN_ID = "med_familia_not_taken_channel"
    const val CHANNEL_NOT_TAKEN_ID_NO_VIB = "${CHANNEL_NOT_TAKEN_ID}$NO_VIB_SUFFIX"
    const val CHANNEL_STOCK_ID = "med_familia_stock_channel"
    const val CHANNEL_STOCK_ID_NO_VIB = "${CHANNEL_STOCK_ID}$NO_VIB_SUFFIX"
    const val CHANNEL_INFO_QUIET_ID = "med_familia_info_quiet_channel"

    /**
     * Resuelve el canal efectivo respetando `SettingsManager.isVibrationEnabled()`.
     * En Android 8+ la vibración es inmutable por canal; usar pares `*_novib` garantiza
     * que desactivar vibración surta efecto real sin recrear ni perder ajustes del canal base.
     */
    fun resolveChannelId(
        baseChannelId: String,
        vibrationEnabled: Boolean = SettingsManager.isVibrationEnabled()
    ): String {
        if (vibrationEnabled || baseChannelId == CHANNEL_INFO_QUIET_ID || baseChannelId.endsWith(NO_VIB_SUFFIX)) {
            return baseChannelId
        }
        return "$baseChannelId$NO_VIB_SUFFIX"
    }

    /**
     * Ajusta los parámetros de vibración del NotificationCompat.Builder para compatibilidad
     * con Android < 8 y para evitar que `DEFAULT_ALL` vuelva a activar `DEFAULT_VIBRATE`.
     */
    fun applyVibrationPreference(
        builder: NotificationCompat.Builder,
        vibrationEnabled: Boolean,
        includeSoundAndLightsDefaults: Boolean = false
    ): NotificationCompat.Builder {
        if (vibrationEnabled) {
            if (includeSoundAndLightsDefaults) {
                builder.setDefaults(NotificationCompat.DEFAULT_ALL)
            }
        } else {
            builder.setVibrate(longArrayOf(0L))
            if (includeSoundAndLightsDefaults) {
                builder.setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_LIGHTS)
            }
        }
        return builder
    }

    private const val SOUND_CACHE_DIR = "notification_sounds"
    private const val CHANNEL_VERSION_PREF = "channel_version"
    private const val CURRENT_CHANNEL_VERSION = 5

    fun getResourceUri(context: Context, rawResId: Int): Uri {
        return try {
            val entryName = context.resources.getResourceEntryName(rawResId)
            Uri.parse("android.resource://${context.packageName}/raw/$entryName")
        } catch (e: Exception) {
            Uri.parse("android.resource://${context.packageName}/$rawResId")
        }
    }

    fun getImportanceForPopup(popupMode: String): Int {
        return when (popupMode) {
            "panel" -> NotificationManager.IMPORTANCE_DEFAULT
            else -> NotificationManager.IMPORTANCE_HIGH
        }
    }

    fun ensureChannelsCreated(context: Context) {
        val prefs = context.getSharedPreferences("medfamilia_prefs", Context.MODE_PRIVATE)
        val savedVersion = prefs.getInt(CHANNEL_VERSION_PREF, 0)
        if (savedVersion < CURRENT_CHANNEL_VERSION) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.deleteNotificationChannel(CHANNEL_ID)
                manager.deleteNotificationChannel(CHANNEL_TAKEN_ID)
                manager.deleteNotificationChannel(CHANNEL_NOT_TAKEN_ID)
                manager.deleteNotificationChannel(CHANNEL_STOCK_ID)
            }
            createNotificationChannel(context)
            prefs.edit().putInt(CHANNEL_VERSION_PREF, CURRENT_CHANNEL_VERSION).apply()
        }
        ensureNoVibChannelsCreated(context)
        ChatMessageNotifier.createChatChannel(context)
    }

    private fun ensureNoVibChannelsCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val missing = listOf(
            CHANNEL_ID_NO_VIB,
            CHANNEL_TAKEN_ID_NO_VIB,
            CHANNEL_NOT_TAKEN_ID_NO_VIB,
            CHANNEL_STOCK_ID_NO_VIB
        ).any { manager.getNotificationChannel(it) == null }
        if (!missing) return

        val lctx = AppLocaleManager.localizedContext(context)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val popupMode = SettingsManager.getPopupMode()
        val reminderSoundUri = getResourceUri(context, R.raw.notification_med)

        if (manager.getNotificationChannel(CHANNEL_ID_NO_VIB) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID_NO_VIB,
                    lctx.getString(R.string.notif_channel_reminders_name),
                    getImportanceForPopup(popupMode)
                ).apply {
                    description = lctx.getString(R.string.notif_channel_reminders_desc)
                    setSound(reminderSoundUri, audioAttributes)
                    enableVibration(false)
                    vibrationPattern = null
                }
            )
        }
        if (manager.getNotificationChannel(CHANNEL_TAKEN_ID_NO_VIB) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_TAKEN_ID_NO_VIB,
                    lctx.getString(R.string.notif_channel_taken_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = lctx.getString(R.string.notif_channel_taken_desc)
                    setSound(getResourceUri(context, R.raw.sound_tomado), audioAttributes)
                    enableVibration(false)
                    vibrationPattern = null
                }
            )
        }
        if (manager.getNotificationChannel(CHANNEL_NOT_TAKEN_ID_NO_VIB) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_NOT_TAKEN_ID_NO_VIB,
                    lctx.getString(R.string.notif_channel_not_taken_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = lctx.getString(R.string.notif_channel_not_taken_desc)
                    setSound(getResourceUri(context, R.raw.sound_no_tomado), audioAttributes)
                    enableVibration(false)
                    vibrationPattern = null
                }
            )
        }
        if (manager.getNotificationChannel(CHANNEL_STOCK_ID_NO_VIB) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_STOCK_ID_NO_VIB,
                    lctx.getString(R.string.notif_channel_stock_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = lctx.getString(R.string.notif_channel_stock_desc)
                    setSound(reminderSoundUri, audioAttributes)
                    enableVibration(false)
                    vibrationPattern = null
                    setShowBadge(false)
                }
            )
        }
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val lctx = AppLocaleManager.localizedContext(context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val popupMode = SettingsManager.getPopupMode()

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val reminderSoundUri = getResourceUri(context, R.raw.notification_med)
            val reminderChannel = NotificationChannel(
                CHANNEL_ID, lctx.getString(R.string.notif_channel_reminders_name), getImportanceForPopup(popupMode)
            ).apply {
                description = lctx.getString(R.string.notif_channel_reminders_desc)
                setSound(reminderSoundUri, audioAttributes)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500)
            }

            val takenSoundUri = getResourceUri(context, R.raw.sound_tomado)
            val takenChannel = NotificationChannel(
                CHANNEL_TAKEN_ID, lctx.getString(R.string.notif_channel_taken_name), NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = lctx.getString(R.string.notif_channel_taken_desc)
                setSound(takenSoundUri, audioAttributes)
            }

            val notTakenSoundUri = getResourceUri(context, R.raw.sound_no_tomado)
            val notTakenChannel = NotificationChannel(
                CHANNEL_NOT_TAKEN_ID, lctx.getString(R.string.notif_channel_not_taken_name), NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = lctx.getString(R.string.notif_channel_not_taken_desc)
                setSound(notTakenSoundUri, audioAttributes)
            }

            val stockChannel = NotificationChannel(
                CHANNEL_STOCK_ID, lctx.getString(R.string.notif_channel_stock_name), NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = lctx.getString(R.string.notif_channel_stock_desc)
                setSound(reminderSoundUri, audioAttributes)
                enableVibration(true)
                setShowBadge(false)
            }

            val quietInfoChannel = NotificationChannel(
                CHANNEL_INFO_QUIET_ID, lctx.getString(R.string.notif_channel_quiet_info_name), NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = lctx.getString(R.string.notif_channel_quiet_info_desc)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(true)
            }

            manager.createNotificationChannel(reminderChannel)
            manager.createNotificationChannel(takenChannel)
            manager.createNotificationChannel(notTakenChannel)
            manager.createNotificationChannel(stockChannel)
            manager.createNotificationChannel(quietInfoChannel)
            ensureNoVibChannelsCreated(context)
            ChatMessageNotifier.createChatChannel(context)
        }
    }

    fun recreateChannelsForPopupMode(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val lctx = AppLocaleManager.localizedContext(context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val importance = getImportanceForPopup(SettingsManager.getPopupMode())
            val soundUri = getResourceUri(context, R.raw.notification_med)
            manager.deleteNotificationChannel(CHANNEL_ID)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, lctx.getString(R.string.notif_channel_reminders_name), importance
                ).apply {
                    description = lctx.getString(R.string.notif_channel_reminders_desc)
                    setSound(soundUri, audioAttributes)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 200, 500)
                }
            )
            manager.deleteNotificationChannel(CHANNEL_ID_NO_VIB)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID_NO_VIB, lctx.getString(R.string.notif_channel_reminders_name), importance
                ).apply {
                    description = lctx.getString(R.string.notif_channel_reminders_desc)
                    setSound(soundUri, audioAttributes)
                    enableVibration(false)
                    vibrationPattern = null
                }
            )
        }
    }

    private const val ALARM_KEYS_PREFS = "medfamilia_alarm_keys"
    private const val REGISTRY_SET_KEY = "scheduled_entries_v2"

    private fun readRegistry(context: Context): MutableMap<String, ScheduledAlarmEntry> {
        val prefs = context.getSharedPreferences(ALARM_KEYS_PREFS, Context.MODE_PRIVATE)
        val rawSet = prefs.getStringSet(REGISTRY_SET_KEY, emptySet()).orEmpty()
        val map = LinkedHashMap<String, ScheduledAlarmEntry>()
        rawSet.forEach { raw ->
            ScheduledAlarmEntry.decode(raw)?.let { entry ->
                map[entry.occurrenceKey] = entry
            }
        }
        return map
    }

    private fun writeRegistry(context: Context, entries: Map<String, ScheduledAlarmEntry>) {
        val prefs = context.getSharedPreferences(ALARM_KEYS_PREFS, Context.MODE_PRIVATE)
        val encoded = entries.values.map { it.encode() }.toSet()
        prefs.edit().putStringSet(REGISTRY_SET_KEY, encoded).apply()
    }

    private fun cancelAlarmEntry(context: Context, entry: ScheduledAlarmEntry) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        entry.slotTypes.forEach { slotType ->
            val intent = Intent(context, AlarmReceiver::class.java)
            val requestCode = MedicationNotificationPolicy.buildAlarmRequestCode(entry.occurrenceKey, slotType)
            val pendingIntent = PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun buildPublicLockscreenNotification(
        context: Context,
        channelId: String,
        bodyResId: Int = R.string.rcv_pending_reminder
    ) = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle("MedFamily")
        .setContentText(AppLocaleManager.localizedContext(context).getString(bodyResId))
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .build()

    fun scheduleAllAlarms(
        context: Context,
        medicationId: String,
        medicationName: String,
        horaProgramada: String,
        ventanaFin: String
    ) {
        scheduleAllAlarms(context, medicationId, medicationName, horaProgramada, ventanaFin, "", "paciente_principal", "", "", "", LocalDate.now())
    }

    /**
     * Programa alarmas únicas por (treatmentId, medicationId, scheduleKey, date, horaProgramada)
     * respetando las preferencias individuales y evitando colisiones o alarmas duplicadas.
     * Devuelve el conjunto de claves de ocurrencia efectivamente programadas.
     */
    fun scheduleAllAlarms(
        context: Context,
        medicationId: String,
        medicationName: String,
        horaProgramada: String,
        ventanaFin: String,
        treatmentId: String,
        patientId: String,
        familyId: String,
        logId: String = "",
        scheduleKey: String = "",
        targetDate: LocalDate = LocalDate.now(),
        skipPastTimes: Boolean = false,
        doseLabel: String = "",
        treatmentName: String = "",
        minutesBefore: Int = SettingsManager.getNotifMinutesBefore()
    ): Set<String> {
        val prefs = MedicationNotificationPolicy.currentPreferencesSnapshot()
        val isTreatment = treatmentId.isNotBlank()
        if (!MedicationNotificationPolicy.shouldScheduleMedicationSource(prefs, isTreatment)) {
            return emptySet()
        }
        val hora = DateTimeUtils.parseHourMinuteOrNull(horaProgramada) ?: return emptySet()
        val fin = DateTimeUtils.parseHourMinuteOrNull(ventanaFin) ?: hora
        val normHora = MedicationFormSpec.formatHhMm(hora)
        val effectiveKey = scheduleKey.ifBlank { normHora }
        val dateStr = targetDate.toString()
        val occurrenceKey = MedicationNotificationPolicy.buildOccurrenceKey(
            medicationId = medicationId,
            treatmentId = treatmentId,
            scheduleKey = effectiveKey,
            date = dateStr,
            timeHhMm = normHora
        )

        val lctx = AppLocaleManager.localizedContext(context)
        val displayLabel = MedicationFormSpec.formatAlarmDisplayLabel(
            medicationName = medicationName,
            doseLabel = doseLabel,
            treatmentName = treatmentName
        )
        val nowMillis = System.currentTimeMillis()
        val zoneId = ZoneId.systemDefault()
        val scheduledSlots = mutableSetOf<String>()

        MedicationFormSpec.computeAlarmSlots(
            hora = hora,
            fin = fin,
            minutesBefore = minutesBefore
        ).forEach { slot ->
            if (!MedicationNotificationPolicy.shouldAllowAlarmSlot(prefs, slot.type, isTreatment)) {
                return@forEach
            }
            val triggerDateTime = MedicationFormSpec.computeSlotTriggerDateTime(
                targetDate = targetDate,
                hora = hora,
                offsetMinutes = slot.offsetMinutes
            )
            var triggerTime = triggerDateTime
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()
            if (triggerTime <= nowMillis) {
                if (skipPastTimes) return@forEach
                triggerTime = triggerDateTime.plusDays(1)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()
            }
            val msg = when (slot.type) {
                "ANTES" -> if (minutesBefore == 15) {
                    lctx.getString(R.string.notif_alarm_before, displayLabel)
                } else {
                    "${slot.messagePrefix}: $displayLabel"
                }
                "HORA" -> lctx.getString(R.string.notif_alarm_at_time, displayLabel)
                "PRE_CLOSE" -> lctx.getString(R.string.notif_alarm_pre_close, displayLabel)
                "POST_CLOSE" -> lctx.getString(R.string.notif_alarm_post_close, displayLabel)
                else -> "${slot.messagePrefix}: $displayLabel"
            }
            scheduleAlarm(
                context = context,
                medicationId = medicationId,
                medicationName = medicationName,
                triggerTimeMillis = triggerTime,
                type = slot.type,
                message = msg,
                treatmentId = treatmentId,
                patientId = patientId,
                familyId = familyId,
                logId = logId,
                scheduleKey = effectiveKey,
                date = dateStr,
                timeHhMm = normHora,
                occurrenceKey = occurrenceKey
            )
            scheduledSlots += slot.type
        }

        if (scheduledSlots.isNotEmpty()) {
            registerAlarmKey(context, medicationId, effectiveKey)
            val registry = readRegistry(context)
            registry[occurrenceKey] = ScheduledAlarmEntry(
                occurrenceKey = occurrenceKey,
                treatmentId = treatmentId,
                medicationId = medicationId,
                scheduleKey = effectiveKey,
                date = dateStr,
                timeHhMm = normHora,
                slotTypes = scheduledSlots
            )
            writeRegistry(context, registry)
            return setOf(occurrenceKey)
        }
        return emptySet()
    }

    private fun registerAlarmKey(context: Context, medicationId: String, key: String) {
        if (medicationId.isBlank() || key.isBlank()) return
        val prefs = context.getSharedPreferences(ALARM_KEYS_PREFS, Context.MODE_PRIVATE)
        val current = prefs.getStringSet("keys_$medicationId", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (current.add(key)) {
            prefs.edit().putStringSet("keys_$medicationId", current).apply()
        }
    }

    private fun scheduleAlarm(
        context: Context,
        medicationId: String,
        medicationName: String,
        triggerTimeMillis: Long,
        type: String,
        message: String,
        treatmentId: String = "",
        patientId: String = "paciente_principal",
        familyId: String = "",
        logId: String = "",
        scheduleKey: String = "",
        date: String = "",
        timeHhMm: String = "",
        occurrenceKey: String = ""
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val effectiveOccurrence = occurrenceKey.ifBlank {
            MedicationNotificationPolicy.buildOccurrenceKey(
                medicationId = medicationId,
                treatmentId = treatmentId,
                scheduleKey = scheduleKey,
                date = date,
                timeHhMm = timeHhMm
            )
        }

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("medicationId", medicationId)
            putExtra("medicationName", medicationName)
            putExtra("message", message)
            putExtra("type", type)
            putExtra("treatmentId", treatmentId)
            putExtra("patientId", patientId)
            putExtra("familyId", familyId)
            putExtra("logId", logId)
            putExtra("scheduleKey", scheduleKey)
            putExtra("date", date)
            putExtra("timeHhMm", timeHhMm)
            putExtra("occurrenceKey", effectiveOccurrence)
            putExtra("privateVisibility", true)
        }

        val requestCode = MedicationNotificationPolicy.buildAlarmRequestCode(effectiveOccurrence, type)
        val pendingIntent = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canScheduleExact) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTimeMillis, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTimeMillis, pendingIntent)
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTimeMillis, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTimeMillis, pendingIntent)
            }
        }
    }

    /**
     * Cancela únicamente las alarmas asociadas a una toma específica, conservando las demás
     * horas, fechas o tratamientos del mismo medicamento.
     */
    fun cancelDoseAlarms(
        context: Context,
        medicationId: String,
        treatmentId: String = "",
        date: String = "",
        scheduleId: String = "",
        horaProgramada: String = ""
    ) {
        if (medicationId.isBlank()) return
        val registry = readRegistry(context)
        val toRemove = registry.values.filter { entry ->
            MedicationNotificationPolicy.matchesDoseForCancellation(
                entry = entry,
                medicationId = medicationId,
                treatmentId = treatmentId,
                date = date,
                scheduleId = scheduleId,
                horaProgramada = horaProgramada
            )
        }
        toRemove.forEach { entry ->
            cancelAlarmEntry(context, entry)
            registry.remove(entry.occurrenceKey)
        }
        writeRegistry(context, registry)
    }

    /**
     * Cancela todas las alarmas que ya no estén presentes en [activeOccurrenceKeys] tras
     * una sincronización completa de recordatorios.
     */
    fun pruneStaleAlarms(context: Context, activeOccurrenceKeys: Set<String>) {
        val registry = readRegistry(context)
        val stale = registry.values.filter { it.occurrenceKey !in activeOccurrenceKeys }
        stale.forEach { entry ->
            cancelAlarmEntry(context, entry)
            registry.remove(entry.occurrenceKey)
        }
        writeRegistry(context, registry)
    }

    /** Cancela todas las alarmas de medicamentos registradas en este dispositivo (ej. al cerrar sesión). */
    fun cancelAllRegisteredMedicationAlarms(context: Context) {
        val registry = readRegistry(context)
        val medIds = registry.values.map { it.medicationId }.toMutableSet()
        registry.values.forEach { cancelAlarmEntry(context, it) }
        writeRegistry(context, emptyMap())
        val prefs = context.getSharedPreferences(ALARM_KEYS_PREFS, Context.MODE_PRIVATE)
        prefs.all.keys.filter { it.startsWith("keys_") }.forEach { k ->
            medIds += k.removePrefix("keys_")
        }
        medIds.forEach { cancelLegacyAlarmsForMedication(context, it) }
    }

    fun cancelAllAlarms(context: Context, medicationId: String) {
        val registry = readRegistry(context)
        val toRemove = registry.values.filter { it.medicationId == medicationId }
        toRemove.forEach { entry ->
            cancelAlarmEntry(context, entry)
            registry.remove(entry.occurrenceKey)
        }
        writeRegistry(context, registry)
        cancelLegacyAlarmsForMedication(context, medicationId)
    }

    private fun cancelLegacyAlarmsForMedication(context: Context, medicationId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val types = listOf("ANTES", "HORA", "PRE_CLOSE", "POST_CLOSE", "REC1", "REC2", "REC3", "FINAL")
        val prefs = context.getSharedPreferences(ALARM_KEYS_PREFS, Context.MODE_PRIVATE)
        val storedKeys = prefs.getStringSet("keys_$medicationId", emptySet()).orEmpty()
        val allKeys = (storedKeys + "").distinct()

        allKeys.forEach { key ->
            types.forEach { type ->
                val intent = Intent(context, AlarmReceiver::class.java).apply {
                    putExtra("medicationId", medicationId)
                    putExtra("type", type)
                }
                val requestCode = if (key.isNotBlank()) {
                    "${medicationId}_${key}_${type}".hashCode()
                } else {
                    "${medicationId}_${type}".hashCode()
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    context, requestCode, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
        prefs.edit().remove("keys_$medicationId").apply()
    }

    fun showTakenNotification(
        context: Context,
        userName: String,
        medicationName: String,
        hora: String,
        familyId: String = "",
        treatmentId: String = "",
        patientId: String = "paciente_principal",
        medicationId: String = ""
    ) {
        val prefs = MedicationNotificationPolicy.currentPreferencesSnapshot()
        if (!MedicationNotificationPolicy.shouldShowNotificationType(prefs, "dose_taken", isFamilyEvent = false)) {
            return
        }
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val lctx = AppLocaleManager.localizedContext(context)
        val message = if (familyId.isNotBlank()) {
            lctx.getString(R.string.notif_taken_family_fmt, userName, medicationName, hora)
        } else {
            lctx.getString(R.string.notif_taken_self_fmt, medicationName, hora)
        }

        val navNotification = AppNotification(
            id = "taken_${System.currentTimeMillis()}",
            familyId = familyId,
            treatmentId = treatmentId,
            medicationId = medicationId,
            patientId = patientId,
            type = "dose_taken",
            targetRoute = if (treatmentId.isNotBlank()) "treatment_home/$treatmentId" else "home",
            mensaje = message
        )
        val vibrationEnabled = SettingsManager.isVibrationEnabled()
        val channelId = resolveChannelId(CHANNEL_TAKEN_ID, vibrationEnabled)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(lctx.getString(R.string.notif_taken_title))
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(buildPublicLockscreenNotification(context, channelId, R.string.notif_fam_med_lockscreen_body))
            .setContentIntent(buildTapPendingIntent(context, navNotification, "taken_${medicationName}".hashCode()))
            .setAutoCancel(true)
            .also { applyVibrationPreference(it, vibrationEnabled) }
            .build()

        val notificationId = "${medicationName}_taken_${System.currentTimeMillis()}".hashCode()
        notificationManager.notify(notificationId, notification)
    }

    fun showNotTakenNotification(
        context: Context,
        userName: String,
        medicationName: String,
        razon: String,
        familyId: String = "",
        treatmentId: String = "",
        patientId: String = "paciente_principal",
        medicationId: String = ""
    ) {
        val prefs = MedicationNotificationPolicy.currentPreferencesSnapshot()
        if (!MedicationNotificationPolicy.shouldShowNotificationType(prefs, "dose_missed", isFamilyEvent = false)) {
            return
        }
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val lctx = AppLocaleManager.localizedContext(context)
        val message = if (familyId.isNotBlank()) {
            lctx.getString(R.string.notif_not_taken_family_fmt, userName, medicationName, razon)
        } else {
            lctx.getString(R.string.notif_not_taken_self_fmt, medicationName, razon)
        }

        val navNotification = AppNotification(
            id = "nottaken_${System.currentTimeMillis()}",
            familyId = familyId,
            treatmentId = treatmentId,
            medicationId = medicationId,
            patientId = patientId,
            type = "dose_missed",
            targetRoute = if (treatmentId.isNotBlank()) "treatment_home/$treatmentId" else "home",
            mensaje = message
        )
        val vibrationEnabled = SettingsManager.isVibrationEnabled()
        val channelId = resolveChannelId(CHANNEL_NOT_TAKEN_ID, vibrationEnabled)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(lctx.getString(R.string.notif_not_taken_title))
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(buildPublicLockscreenNotification(context, channelId, R.string.notif_fam_med_lockscreen_body))
            .setContentIntent(buildTapPendingIntent(context, navNotification, "nottaken_${medicationName}".hashCode()))
            .setAutoCancel(true)
            .also { applyVibrationPreference(it, vibrationEnabled) }
            .build()

        val notificationId = "${medicationName}_nottaken_${System.currentTimeMillis()}".hashCode()
        notificationManager.notify(notificationId, notification)
    }

    fun showReversalNotification(
        context: Context,
        patientName: String,
        medicationName: String,
        previousState: String,
        newState: String,
        actorName: String,
        date: String,
        time: String,
        reason: String = "",
        familyId: String = "",
        treatmentId: String = "",
        medicationId: String = "",
        logId: String = ""
    ) {
        val prefs = MedicationNotificationPolicy.currentPreferencesSnapshot()
        if (!MedicationNotificationPolicy.shouldShowNotificationType(prefs, "dose_reversal", isFamilyEvent = false)) {
            return
        }
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val lctx = AppLocaleManager.localizedContext(context)
        val who = actorName.ifBlank { lctx.getString(R.string.notif_rev_actor_fallback) }
        val patient = patientName.ifBlank { lctx.getString(R.string.notif_rev_patient_fallback) }
        val med = medicationName.ifBlank { lctx.getString(R.string.vm_rep_med_fallback) }
        val reasonLine = if (reason.isNotBlank()) lctx.getString(R.string.notif_rev_reason_line_fmt, reason) else ""
        val prevLabel = AppLocaleManager.localizedStatusLabel(lctx, previousState)
        val newLabel = AppLocaleManager.localizedStatusLabel(lctx, newState)
        val message = lctx.getString(R.string.notif_rev_body_fmt, who, med, patient, prevLabel, newLabel, date, time, reasonLine)

        val navNotification = AppNotification(
            id = "reversal_${logId.ifBlank { System.currentTimeMillis().toString() }}",
            familyId = familyId,
            treatmentId = treatmentId,
            medicationId = medicationId,
            logId = logId,
            type = "dose_reversal",
            targetRoute = if (treatmentId.isNotBlank()) "treatment_home/$treatmentId" else "home",
            mensaje = message
        )
        val vibrationEnabled = SettingsManager.isVibrationEnabled()
        val channelId = resolveChannelId(CHANNEL_ID, vibrationEnabled)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(lctx.getString(R.string.notif_rev_title))
            .setContentText("$med: $prevLabel → $newLabel")
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(buildPublicLockscreenNotification(context, channelId, R.string.notif_fam_med_lockscreen_body))
            .setContentIntent(buildTapPendingIntent(context, navNotification, "reversal_${logId}_${System.currentTimeMillis()}".hashCode()))
            .setAutoCancel(true)
            .also { applyVibrationPreference(it, vibrationEnabled, includeSoundAndLightsDefaults = true) }
            .build()

        val notificationId = "reversal_${logId.ifBlank { medicationId }}_${System.currentTimeMillis()}".hashCode()
        notificationManager.notify(notificationId, notification)
    }

    fun showStockNotification(
        context: Context,
        mensaje: String,
        familyId: String = "",
        treatmentId: String = "",
        medicationId: String = ""
    ) {
        val prefs = MedicationNotificationPolicy.currentPreferencesSnapshot()
        if (!MedicationNotificationPolicy.shouldShowNotificationType(prefs, "stock", isFamilyEvent = false)) {
            return
        }
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val navNotification = AppNotification(
            id = "stock_${System.currentTimeMillis()}",
            familyId = familyId,
            treatmentId = treatmentId,
            medicationId = medicationId,
            patientId = "paciente_principal",
            type = "stock",
            targetRoute = "stock",
            mensaje = mensaje
        )
        val lctx = AppLocaleManager.localizedContext(context)
        val vibrationEnabled = SettingsManager.isVibrationEnabled()
        val channelId = resolveChannelId(CHANNEL_STOCK_ID, vibrationEnabled)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(lctx.getString(R.string.notif_stock_title))
            .setContentText(mensaje)
            .setStyle(NotificationCompat.BigTextStyle().bigText(mensaje))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(buildPublicLockscreenNotification(context, channelId, R.string.notif_fam_med_lockscreen_body))
            .setContentIntent(buildTapPendingIntent(context, navNotification, "stock_${System.currentTimeMillis()}".hashCode()))
            .setAutoCancel(true)
            .also { applyVibrationPreference(it, vibrationEnabled, includeSoundAndLightsDefaults = true) }
            .build()

        val notificationId = "stock_${medicationId}_${System.currentTimeMillis()}".hashCode()
        notificationManager.notify(notificationId, notification)
    }

    fun updateChannelSounds(context: Context, enable: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            updateOneChannelSound(context, manager, CHANNEL_ID, R.raw.notification_med, enable, audioAttributes, vibrate = true)
            updateOneChannelSound(context, manager, CHANNEL_ID_NO_VIB, R.raw.notification_med, enable, audioAttributes, vibrate = false)
            updateOneChannelSound(context, manager, CHANNEL_TAKEN_ID, R.raw.sound_tomado, enable, audioAttributes, vibrate = true)
            updateOneChannelSound(context, manager, CHANNEL_TAKEN_ID_NO_VIB, R.raw.sound_tomado, enable, audioAttributes, vibrate = false)
            updateOneChannelSound(context, manager, CHANNEL_NOT_TAKEN_ID, R.raw.sound_no_tomado, enable, audioAttributes, vibrate = true)
            updateOneChannelSound(context, manager, CHANNEL_NOT_TAKEN_ID_NO_VIB, R.raw.sound_no_tomado, enable, audioAttributes, vibrate = false)
            updateOneChannelSound(context, manager, CHANNEL_STOCK_ID, R.raw.notification_med, enable, audioAttributes, vibrate = true)
            updateOneChannelSound(context, manager, CHANNEL_STOCK_ID_NO_VIB, R.raw.notification_med, enable, audioAttributes, vibrate = false)
        }
    }

    private fun getChannelName(context: Context, channelId: String): String {
        val lctx = AppLocaleManager.localizedContext(context)
        return when (channelId.removeSuffix(NO_VIB_SUFFIX)) {
            CHANNEL_ID -> lctx.getString(R.string.notif_channel_reminders_name)
            CHANNEL_TAKEN_ID -> lctx.getString(R.string.notif_channel_taken_name)
            CHANNEL_NOT_TAKEN_ID -> lctx.getString(R.string.notif_channel_not_taken_name)
            CHANNEL_STOCK_ID -> lctx.getString(R.string.notif_channel_stock_name)
            else -> lctx.getString(R.string.notif_channel_reminders_name)
        }
    }

    private fun getChannelImportance(channelId: String): Int = when (channelId.removeSuffix(NO_VIB_SUFFIX)) {
        CHANNEL_ID -> getImportanceForPopup(SettingsManager.getPopupMode())
        CHANNEL_TAKEN_ID -> NotificationManager.IMPORTANCE_HIGH
        CHANNEL_NOT_TAKEN_ID -> NotificationManager.IMPORTANCE_HIGH
        CHANNEL_STOCK_ID -> NotificationManager.IMPORTANCE_LOW
        else -> NotificationManager.IMPORTANCE_DEFAULT
    }

    private fun updateOneChannelSound(
        context: Context,
        manager: NotificationManager,
        channelId: String,
        rawRes: Int,
        enable: Boolean,
        audioAttributes: AudioAttributes,
        vibrate: Boolean
    ) {
        manager.deleteNotificationChannel(channelId)
        val lctx = AppLocaleManager.localizedContext(context)
        val channel = NotificationChannel(channelId, getChannelName(context, channelId), getChannelImportance(channelId)).apply {
            description = lctx.getString(R.string.notif_generic_desc)
            if (enable) {
                setSound(getResourceUri(context, rawRes), audioAttributes)
            } else {
                setSound(null, null)
            }
            enableVibration(vibrate)
            vibrationPattern = if (vibrate && enable) longArrayOf(0, 500, 200, 500) else null
        }
        manager.createNotificationChannel(channel)
    }

    fun resolvePlanRemindersForDate(
        treatmentStatus: com.feliz.medfamilia.data.model.TreatmentStatus,
        plans: List<com.feliz.medfamilia.data.model.AdministrationPlan>,
        medicationName: String,
        patientName: String,
        targetDate: java.time.LocalDate = java.time.LocalDate.now()
    ): List<Pair<String, String>> {
        val slots = com.feliz.medfamilia.domain.dosing.DoseScheduleResolver.resolveForDate(
            treatmentStatus = treatmentStatus,
            plans = plans,
            targetDate = targetDate
        )
        return slots.map { slot ->
            val unitLabel = if (slot.unit == com.feliz.medfamilia.data.model.DoseUnit.OTHER && slot.customUnit.isNotBlank()) {
                slot.customUnit
            } else {
                slot.unit.label
            }
            val who = if (patientName.isNotBlank()) " para $patientName" else ""
            val title = "MedFamily • ${slot.time}"
            val body = "$medicationName$who: ${slot.prescribedQuantity} $unitLabel"
            title to body
        }
    }

    fun scheduleTherapySessionReminders(
        context: Context,
        therapy: Therapy,
        session: TherapySession
    ) {
        if (!SettingsManager.areNotificationsEnabled() || !SettingsManager.isNotifTreatmentRemindersEnabled()) {
            return
        }
        val status = TherapyEngine.parseTherapyStatus(therapy.status)
        val sStatus = TherapyEngine.parseSessionStatus(session.status)
        if (status != TherapyStatus.ACTIVE ||
            (sStatus != TherapySessionStatus.PENDING && sStatus != TherapySessionStatus.RESCHEDULED)
        ) {
            cancelTherapySessionAlarms(context, session.sessionId)
            return
        }
        val sDate = runCatching { LocalDate.parse(session.scheduledDate.trim()) }.getOrNull() ?: return
        val sTime = DateTimeUtils.parseHourMinuteOrNull(session.startTime) ?: return
        val sessionDateTime = LocalDateTime.of(sDate, sTime)
        val nowMillis = System.currentTimeMillis()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        // Programar recordatorios configurados (1d, 2h, 1h, 30m, personalizado) + aviso exacto de inicio
        val offsets = (therapy.reminderConfig.activeMinutesOffsets() + 0).distinct()
        val storedTypes = mutableSetOf<String>()
        offsets.forEach { minOffset ->
            val triggerAt = sessionDateTime.minusMinutes(minOffset.toLong())
            val triggerMillis = triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (triggerMillis <= nowMillis) return@forEach

            val offsetTag = "TH_${minOffset}"
            storedTypes.add(offsetTag)
            val lctx = AppLocaleManager.localizedContext(context)
            val leadText = when {
                minOffset == 0 -> lctx.getString(R.string.notif_th_lead_now_fmt, session.startTime)
                minOffset == 1440 -> lctx.getString(R.string.notif_th_lead_tomorrow_fmt, session.startTime)
                minOffset >= 60 -> lctx.getString(R.string.notif_th_lead_hours_fmt, minOffset / 60, session.startTime)
                else -> lctx.getString(R.string.notif_th_lead_min_fmt, minOffset, session.startTime)
            }
            val msg = lctx.getString(R.string.notif_th_body_fmt, session.sessionNumber, therapy.nombre, therapy.patientName, leadText)
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra("medicationId", session.sessionId)
                putExtra("medicationName", lctx.getString(R.string.notif_th_name_fmt, therapy.nombre))
                putExtra("message", msg)
                putExtra("type", offsetTag)
                putExtra("therapyId", therapy.therapyId)
                putExtra("sessionId", session.sessionId)
                putExtra("patientId", therapy.patientId)
                putExtra("familyId", therapy.familyId)
                putExtra("targetRoute", "therapy_detail/${therapy.therapyId}")
            }
            val requestCode = "therapy_${session.sessionId}_$offsetTag".hashCode()
            val pendingIntent = PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) alarmManager.canScheduleExactAlarms() else true
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        }
        val prefs = context.getSharedPreferences(ALARM_KEYS_PREFS, Context.MODE_PRIVATE)
        prefs.edit().putStringSet("therapy_keys_${session.sessionId}", storedTypes).apply()
    }

    fun cancelTherapySessionAlarms(context: Context, sessionId: String) {
        if (sessionId.isBlank()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = context.getSharedPreferences(ALARM_KEYS_PREFS, Context.MODE_PRIVATE)
        val keys = prefs.getStringSet("therapy_keys_$sessionId", emptySet()).orEmpty() +
            listOf("TH_0", "TH_30", "TH_60", "TH_120", "TH_1440")
        keys.distinct().forEach { offsetTag ->
            val intent = Intent(context, AlarmReceiver::class.java)
            val requestCode = "therapy_${sessionId}_$offsetTag".hashCode()
            val pi = PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pi)
            pi.cancel()
        }
        prefs.edit().remove("therapy_keys_$sessionId").apply()
    }

    fun syncTherapyReminders(
        context: Context,
        therapies: List<Therapy>,
        sessions: List<TherapySession>
    ) {
        val byId = therapies.associateBy { it.therapyId }
        val todayStr = LocalDate.now().toString()
        sessions.forEach { s ->
            val th = byId[s.therapyId]
            if (th == null || s.scheduledDate < todayStr) {
                cancelTherapySessionAlarms(context, s.sessionId)
            } else {
                scheduleTherapySessionReminders(context, th, s)
            }
        }
    }

    fun showChatScheduleNotification(
        context: Context,
        familyId: String,
        familyName: String,
        title: String,
        message: String,
        eventType: String,
        dedupKey: String
    ) {
        if (!SettingsManager.areNotificationsEnabled()) return
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val navNotification = AppNotification(
            id = dedupKey.ifBlank { "chat_sched_${familyId}_${System.currentTimeMillis()}" },
            familyId = familyId,
            type = eventType,
            targetRoute = if (familyId.isNotBlank()) "family_chat/$familyId" else "family_chat",
            mensaje = message
        )
        val lctx = AppLocaleManager.localizedContext(context)
        val vibrationEnabled = SettingsManager.isVibrationEnabled()
        val channelId = resolveChannelId(CHANNEL_ID, vibrationEnabled)
        val built = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title.ifBlank { lctx.getString(R.string.notif_chat_sched_title_fmt, familyName.ifBlank { "MedFamily" }) })
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(buildTapPendingIntent(context, navNotification, dedupKey.hashCode()))
            .setAutoCancel(true)
            .also { applyVibrationPreference(it, vibrationEnabled, includeSoundAndLightsDefaults = true) }
            .build()
        notificationManager.notify(dedupKey.hashCode(), built)
    }

    data class NoteReminderPayload(
        val title: String,
        val message: String,
        val targetRoute: String,
        val isPrivateContent: Boolean
    )

    fun buildSafeNoteReminderPayload(note: MedicalOrPersonalNote): NoteReminderPayload {
        val ctx = NotePolicies.parseContext(note.contextType)
        val privacy = NotePolicies.parsePrivacy(note.privacyMode)
        val isPrivate = ctx == NoteContextType.GENERAL || privacy != NotePrivacyMode.FAMILY_PUBLIC
        val title = if (isPrivate) {
            "Recordatorio de nota privada"
        } else {
            "Recordatorio de nota (${ctx.label})"
        }
        val message = if (isPrivate) {
            "Tienes una nota privada con recordatorio pendiente. Abre MedFamily para consultarla."
        } else {
            "Tienes un recordatorio pendiente en ${ctx.label.lowercase()}. Toca para abrir."
        }
        val route = when (ctx) {
            NoteContextType.GENERAL -> "notes_general"
            NoteContextType.TREATMENT -> if (note.treatmentId.isNotBlank()) "treatment_notes/${note.treatmentId}" else "my_notes"
            NoteContextType.FAMILY_CHAT -> if (note.familyId.isNotBlank()) "chat_notes/${note.familyId}" else "my_notes"
        }
        return NoteReminderPayload(
            title = title,
            message = message,
            targetRoute = route,
            isPrivateContent = isPrivate
        )
    }

    fun buildSafeNoteReminderPayload(context: Context, note: MedicalOrPersonalNote): NoteReminderPayload {
        val lctx = AppLocaleManager.localizedContext(context)
        val ctx = NotePolicies.parseContext(note.contextType)
        val privacy = NotePolicies.parsePrivacy(note.privacyMode)
        val isPrivate = ctx == NoteContextType.GENERAL || privacy != NotePrivacyMode.FAMILY_PUBLIC
        val ctxLabel = when (ctx) {
            NoteContextType.GENERAL -> lctx.getString(R.string.note_ctx_general)
            NoteContextType.TREATMENT -> lctx.getString(R.string.note_ctx_treatment)
            NoteContextType.FAMILY_CHAT -> lctx.getString(R.string.note_ctx_chat)
        }
        val title = if (isPrivate) {
            lctx.getString(R.string.notif_note_priv_title)
        } else {
            lctx.getString(R.string.notif_note_ctx_title_fmt, ctxLabel)
        }
        val message = if (isPrivate) {
            lctx.getString(R.string.notif_note_priv_body)
        } else {
            lctx.getString(R.string.notif_note_ctx_body_fmt, ctxLabel.lowercase(AppLocaleManager.activeLocale()))
        }
        val route = when (ctx) {
            NoteContextType.GENERAL -> "notes_general"
            NoteContextType.TREATMENT -> if (note.treatmentId.isNotBlank()) "treatment_notes/${note.treatmentId}" else "my_notes"
            NoteContextType.FAMILY_CHAT -> if (note.familyId.isNotBlank()) "chat_notes/${note.familyId}" else "my_notes"
        }
        return NoteReminderPayload(
            title = title,
            message = message,
            targetRoute = route,
            isPrivateContent = isPrivate
        )
    }

    fun scheduleNoteReminder(context: Context, note: MedicalOrPersonalNote) {
        if (note.noteId.isBlank()) return
        cancelNoteReminder(context, note.noteId)
        val triggerAt = note.reminderAtMillis ?: return
        if (!SettingsManager.areNotificationsEnabled()) return
        if (NotePolicies.parseStatus(note.status) != NoteStatus.ACTIVE) return
        if (!note.reminderEnabled || triggerAt <= System.currentTimeMillis()) return

        val payload = buildSafeNoteReminderPayload(context, note)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("medicationId", "note_${note.noteId}")
            putExtra("medicationName", payload.title)
            putExtra("message", payload.message)
            putExtra("type", "NOTE_REMINDER")
            putExtra("noteId", note.noteId)
            putExtra("treatmentId", if (payload.isPrivateContent) "" else note.treatmentId)
            putExtra("familyId", if (payload.isPrivateContent) "" else note.familyId)
            putExtra("targetRoute", payload.targetRoute)
            putExtra("privateVisibility", true)
        }
        val requestCode = "note_rem_${note.noteId}".hashCode()
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) alarmManager.canScheduleExactAlarms() else true
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    fun cancelNoteReminder(context: Context, noteId: String) {
        if (noteId.isBlank()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java)
        val requestCode = "note_rem_$noteId".hashCode()
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pi)
        pi.cancel()
    }
}
