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


    const val CHANNEL_ID = "med_familia_channel"
    const val CHANNEL_NAME = "MedFamily Recordatorios"
    const val CHANNEL_TAKEN_ID = "med_familia_taken_channel"
    const val CHANNEL_NOT_TAKEN_ID = "med_familia_not_taken_channel"
    const val CHANNEL_STOCK_ID = "med_familia_stock_channel"

    private const val SOUND_CACHE_DIR = "notification_sounds"
    private const val CHANNEL_VERSION_PREF = "channel_version"
    private const val CURRENT_CHANNEL_VERSION = 4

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
        ChatMessageNotifier.createChatChannel(context)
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

            manager.createNotificationChannel(reminderChannel)
            manager.createNotificationChannel(takenChannel)
            manager.createNotificationChannel(notTakenChannel)
            manager.createNotificationChannel(stockChannel)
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
            manager.deleteNotificationChannel(CHANNEL_ID)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, lctx.getString(R.string.notif_channel_reminders_name), getImportanceForPopup(SettingsManager.getPopupMode())
                ).apply {
                    description = lctx.getString(R.string.notif_channel_reminders_desc)
                    setSound(getResourceUri(context, R.raw.notification_med), audioAttributes)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 200, 500)
                }
            )
        }
    }

    private const val ALARM_KEYS_PREFS = "medfamilia_alarm_keys"

    fun scheduleAllAlarms(
        context: Context,
        medicationId: String,
        medicationName: String,
        horaProgramada: String,
        ventanaFin: String
    ) {
        scheduleAllAlarms(context, medicationId, medicationName, horaProgramada, ventanaFin, "", "paciente_principal", "", "", "")
    }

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
        scheduleKey: String = ""
    ) {
        if (!SettingsManager.areNotificationsEnabled()) return
        val effectiveKey = scheduleKey.ifBlank { horaProgramada.trim() }
        val hora = DateTimeUtils.parseHourMinuteOrNull(horaProgramada) ?: return
        val fin = DateTimeUtils.parseHourMinuteOrNull(ventanaFin) ?: hora
        val today = LocalDate.now()

        val lctx = AppLocaleManager.localizedContext(context)
        registerAlarmKey(context, medicationId, effectiveKey)
        MedicationFormSpec.computeAlarmSlots(hora, fin).forEach { slot ->
            val msg = when (slot.type) {
                "ANTES" -> lctx.getString(R.string.notif_alarm_before, medicationName)
                "HORA" -> lctx.getString(R.string.notif_alarm_at_time, medicationName)
                "REC1", "REC2" -> lctx.getString(R.string.notif_alarm_reminder, medicationName)
                "FINAL" -> lctx.getString(R.string.notif_alarm_final, medicationName)
                else -> "${slot.messagePrefix}: $medicationName"
            }
            scheduleAlarm(
                context,
                medicationId,
                medicationName,
                slot.time,
                today,
                slot.type,
                msg,
                treatmentId,
                patientId,
                familyId,
                logId,
                effectiveKey
            )
        }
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
        time: LocalTime,
        date: LocalDate,
        type: String,
        message: String,
        treatmentId: String = "",
        patientId: String = "paciente_principal",
        familyId: String = "",
        logId: String = "",
        scheduleKey: String = ""
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("medicationId", medicationId)
            putExtra("medicationName", medicationName)
            putExtra("message", message)
            putExtra("type", type)
            putExtra("treatmentId", treatmentId)
            putExtra("patientId", patientId)
            putExtra("familyId", familyId)
            putExtra("logId", logId)
        }

        val requestCode = if (scheduleKey.isNotBlank()) {
            "${medicationId}_${scheduleKey}_${type}".hashCode()
        } else {
            "${medicationId}_${type}".hashCode()
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        var triggerTime = date.atTime(time)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        if (triggerTime <= System.currentTimeMillis()) {
            // Si la hora ya pasó hoy, programarla para mañana
            triggerTime = date.plusDays(1).atTime(time)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }

        val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canScheduleExact) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            }
        }
    }

    fun cancelAllAlarms(context: Context, medicationId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val types = listOf("ANTES", "HORA", "REC1", "REC2", "FINAL")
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
        val notification = NotificationCompat.Builder(context, CHANNEL_TAKEN_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(lctx.getString(R.string.notif_taken_title))
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(buildTapPendingIntent(context, navNotification, "taken_${medicationName}".hashCode()))
            .setAutoCancel(true)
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
        val notification = NotificationCompat.Builder(context, CHANNEL_NOT_TAKEN_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(lctx.getString(R.string.notif_not_taken_title))
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(buildTapPendingIntent(context, navNotification, "nottaken_${medicationName}".hashCode()))
            .setAutoCancel(true)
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
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(lctx.getString(R.string.notif_rev_title))
            .setContentText("$med: $prevLabel → $newLabel")
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(buildTapPendingIntent(context, navNotification, "reversal_${logId}_${System.currentTimeMillis()}".hashCode()))
            .setAutoCancel(true)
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
        val notification = NotificationCompat.Builder(context, CHANNEL_STOCK_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(lctx.getString(R.string.notif_stock_title))
            .setContentText(mensaje)
            .setStyle(NotificationCompat.BigTextStyle().bigText(mensaje))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(buildTapPendingIntent(context, navNotification, "stock_${System.currentTimeMillis()}".hashCode()))
            .setAutoCancel(true)
            .build()

        val notificationId = "stock_${System.currentTimeMillis()}".hashCode()
        notificationManager.notify(notificationId, notification)
    }

    fun updateChannelSounds(context: Context, enable: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            updateOneChannelSound(context, manager, CHANNEL_ID, R.raw.notification_med, enable, audioAttributes)
            updateOneChannelSound(context, manager, CHANNEL_TAKEN_ID, R.raw.sound_tomado, enable, audioAttributes)
            updateOneChannelSound(context, manager, CHANNEL_NOT_TAKEN_ID, R.raw.sound_no_tomado, enable, audioAttributes)
            updateOneChannelSound(context, manager, CHANNEL_STOCK_ID, R.raw.notification_med, enable, audioAttributes)
        }
    }

    private fun getChannelName(context: Context, channelId: String): String {
        val lctx = AppLocaleManager.localizedContext(context)
        return when (channelId) {
            CHANNEL_ID -> lctx.getString(R.string.notif_channel_reminders_name)
            CHANNEL_TAKEN_ID -> lctx.getString(R.string.notif_channel_taken_name)
            CHANNEL_NOT_TAKEN_ID -> lctx.getString(R.string.notif_channel_not_taken_name)
            CHANNEL_STOCK_ID -> lctx.getString(R.string.notif_channel_stock_name)
            else -> lctx.getString(R.string.notif_channel_reminders_name)
        }
    }

    private fun getChannelImportance(channelId: String): Int = when (channelId) {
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
        audioAttributes: AudioAttributes
    ) {
        manager.deleteNotificationChannel(channelId)
        val lctx = AppLocaleManager.localizedContext(context)
        if (enable) {
            val channel = NotificationChannel(channelId, getChannelName(context, channelId), getChannelImportance(channelId)).apply {
                description = lctx.getString(R.string.notif_generic_desc)
                setSound(getResourceUri(context, rawRes), audioAttributes)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500)
            }
            manager.createNotificationChannel(channel)
        } else {
            val channel = NotificationChannel(channelId, getChannelName(context, channelId), getChannelImportance(channelId)).apply {
                description = lctx.getString(R.string.notif_generic_desc)
                setSound(null, null)
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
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
        val built = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title.ifBlank { lctx.getString(R.string.notif_chat_sched_title_fmt, familyName.ifBlank { "MedFamily" }) })
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(buildTapPendingIntent(context, navNotification, dedupKey.hashCode()))
            .setAutoCancel(true)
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
