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
import com.feliz.medfamilia.R
import com.feliz.medfamilia.receiver.AlarmReceiver
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object NotificationHelper {

    const val CHANNEL_ID = "med_familia_channel"
    const val CHANNEL_NAME = "MedFamily Recordatorios"
    const val CHANNEL_TAKEN_ID = "med_familia_taken_channel"
    const val CHANNEL_NOT_TAKEN_ID = "med_familia_not_taken_channel"
    const val CHANNEL_STOCK_ID = "med_familia_stock_channel"

    private const val SOUND_CACHE_DIR = "notification_sounds"
    private const val CHANNEL_VERSION_PREF = "channel_version"
    private const val CURRENT_CHANNEL_VERSION = 4

    private fun getResourceUri(context: Context, rawResId: Int): Uri {
        return try {
            val entryName = context.resources.getResourceEntryName(rawResId)
            Uri.parse("android.resource://${context.packageName}/raw/$entryName")
        } catch (e: Exception) {
            getSoundUriFromCache(context, rawResId)
        }
    }

    private fun getSoundUriFromCache(context: Context, rawResId: Int): Uri {
        val cacheDir = File(context.cacheDir, SOUND_CACHE_DIR)
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val entryName = context.resources.getResourceEntryName(rawResId)
        val cacheFile = File(cacheDir, "$entryName.wav")
        if (!cacheFile.exists()) {
            try {
                context.resources.openRawResource(rawResId).use { input ->
                    cacheFile.outputStream().use { output -> input.copyTo(output) }
                }
            } catch (e: Exception) {
                Log.e("NotificationHelper", "Failed to cache sound $entryName", e)
            }
        }
        return Uri.fromFile(cacheFile)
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
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val popupMode = SettingsManager.getPopupMode()

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val reminderSoundUri = getResourceUri(context, R.raw.notification_med)
            val reminderChannel = NotificationChannel(
                CHANNEL_ID, CHANNEL_NAME, getImportanceForPopup(popupMode)
            ).apply {
                description = "Recordatorios de medicación"
                setSound(reminderSoundUri, audioAttributes)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500)
            }

            val takenSoundUri = getResourceUri(context, R.raw.sound_tomado)
            val takenChannel = NotificationChannel(
                CHANNEL_TAKEN_ID, "MedFamily Tomado", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Confirmación de medicamento tomado"
                setSound(takenSoundUri, audioAttributes)
            }

            val notTakenSoundUri = getResourceUri(context, R.raw.sound_no_tomado)
            val notTakenChannel = NotificationChannel(
                CHANNEL_NOT_TAKEN_ID, "MedFamily No Tomado", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Confirmación de medicamento no tomado"
                setSound(notTakenSoundUri, audioAttributes)
            }

            val stockChannel = NotificationChannel(
                CHANNEL_STOCK_ID, "MedFamily Stock", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Cambios de stock de medicamentos"
                setSound(reminderSoundUri, audioAttributes)
                enableVibration(true)
                setShowBadge(false)
            }

            manager.createNotificationChannel(reminderChannel)
            manager.createNotificationChannel(takenChannel)
            manager.createNotificationChannel(notTakenChannel)
            manager.createNotificationChannel(stockChannel)
        }
    }

    fun recreateChannelsForPopupMode(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            manager.deleteNotificationChannel(CHANNEL_ID)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, CHANNEL_NAME, getImportanceForPopup(SettingsManager.getPopupMode())
                ).apply {
                    description = "Recordatorios de medicación"
                    setSound(getResourceUri(context, R.raw.notification_med), audioAttributes)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 200, 500)
                }
            )
        }
    }

    fun scheduleAllAlarms(
        context: Context,
        medicationId: String,
        medicationName: String,
        horaProgramada: String,
        ventanaFin: String
    ) {
        val formatter = DateTimeFormatter.ofPattern("H:mm")
        val hora = LocalTime.parse(horaProgramada, formatter)
        val fin = LocalTime.parse(ventanaFin, formatter)
        val today = LocalDate.now()

        scheduleAlarm(context, medicationId, medicationName, hora.minusMinutes(15), today, "ANTES", "En 15 minutos: $medicationName")
        scheduleAlarm(context, medicationId, medicationName, hora, today, "HORA", "Hora de tomar: $medicationName")
        scheduleAlarm(context, medicationId, medicationName, hora.plusMinutes(15), today, "REC1", "Recordatorio: $medicationName no marcado")
        scheduleAlarm(context, medicationId, medicationName, hora.plusMinutes(30), today, "REC2", "Recordatorio: $medicationName no marcado")
        scheduleAlarm(context, medicationId, medicationName, fin, today, "FINAL", "Ultima oportunidad: $medicationName")
    }

    private fun scheduleAlarm(
        context: Context,
        medicationId: String,
        medicationName: String,
        time: LocalTime,
        date: LocalDate,
        type: String,
        message: String
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("medicationId", medicationId)
            putExtra("medicationName", medicationName)
            putExtra("message", message)
            putExtra("type", type)
        }

        val requestCode = "${medicationId}_${type}".hashCode()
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

        types.forEach { type ->
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra("medicationId", medicationId)
                putExtra("type", type)
            }
            val requestCode = "${medicationId}_${type}".hashCode()
            val pendingIntent = PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun showTakenNotification(context: Context, userName: String, medicationName: String, hora: String, familyId: String = "") {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val message = if (familyId.isNotBlank()) {
            "$userName administró $medicationName a las $hora"
        } else {
            "Se administró $medicationName a las $hora"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_TAKEN_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Medicamento administrado")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        val notificationId = "${medicationName}_taken_${System.currentTimeMillis()}".hashCode()
        notificationManager.notify(notificationId, notification)
    }

    fun showNotTakenNotification(context: Context, userName: String, medicationName: String, razon: String, familyId: String = "") {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val message = if (familyId.isNotBlank()) {
            "$userName reportó que $medicationName no fue tomado. Razón: $razon"
        } else {
            "Se marcó como no administrado $medicationName - $razon"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_NOT_TAKEN_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Medicamento no tomado")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        val notificationId = "${medicationName}_nottaken_${System.currentTimeMillis()}".hashCode()
        notificationManager.notify(notificationId, notification)
    }

    fun showStockNotification(context: Context, mensaje: String) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val notification = NotificationCompat.Builder(context, CHANNEL_STOCK_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Cambio de stock")
            .setContentText(mensaje)
            .setStyle(NotificationCompat.BigTextStyle().bigText(mensaje))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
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

    private fun getChannelName(channelId: String): String = when (channelId) {
        CHANNEL_ID -> CHANNEL_NAME
        CHANNEL_TAKEN_ID -> "MedFamily Tomado"
        CHANNEL_NOT_TAKEN_ID -> "MedFamily No Tomado"
        CHANNEL_STOCK_ID -> "MedFamily Stock"
        else -> CHANNEL_NAME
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
        if (enable) {
            val channel = NotificationChannel(channelId, getChannelName(channelId), getChannelImportance(channelId)).apply {
                description = "Notificaciones de MedFamily"
                setSound(getResourceUri(context, rawRes), audioAttributes)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500)
            }
            manager.createNotificationChannel(channel)
        } else {
            val channel = NotificationChannel(channelId, getChannelName(channelId), getChannelImportance(channelId)).apply {
                description = "Notificaciones de MedFamily"
                setSound(null, null)
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }
}
