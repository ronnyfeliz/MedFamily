package com.feliz.medfamilia.receiver

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationCompat
import com.feliz.medfamilia.MainActivity
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.service.MedicationForegroundService
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.NotificationHistory
import com.feliz.medfamilia.util.NotificationNavigation

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Log.d("BootCompletedReceiver", "Device booted. Restoring scheduled work...")
        try {
            MedicationForegroundService.start(context)
        } catch (e: Exception) {
            Log.w("BootCompletedReceiver", "Could not start foreground service on boot (restricted on API 31+)", e)
        }
        if (com.feliz.medfamilia.util.ReportScheduleStore.hasAnyEnabledCachedSchedules(context)) {
            com.feliz.medfamilia.util.ReportScheduleCoordinator.enqueuePeriodicCheck(context)
        } else {
            com.feliz.medfamilia.util.ReportScheduleCoordinator.cancelPeriodicCheck(context)
        }
        com.feliz.medfamilia.util.ChatScheduleCoordinator.enqueuePeriodicCheck(context)
    }
}

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val medicationId = intent.getStringExtra("medicationId") ?: return
        val medicationName = intent.getStringExtra("medicationName") ?: return
        val message = intent.getStringExtra("message") ?: return
        val type = intent.getStringExtra("type") ?: return
        val treatmentId = intent.getStringExtra("treatmentId") ?: ""
        val patientId = intent.getStringExtra("patientId") ?: "paciente_principal"
        val familyId = intent.getStringExtra("familyId") ?: ""
        val logId = intent.getStringExtra("logId") ?: ""
        val therapyId = intent.getStringExtra("therapyId") ?: ""
        val sessionId = intent.getStringExtra("sessionId") ?: ""
        val explicitTargetRoute = intent.getStringExtra("targetRoute") ?: ""
        val privateVisibility = intent.getBooleanExtra("privateVisibility", false)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val isNoteReminder = type == "NOTE_REMINDER"
        val resolvedType = when {
            isNoteReminder -> "note_reminder"
            therapyId.isNotBlank() -> "therapy_reminder"
            else -> "medication_reminder"
        }
        val resolvedRoute = explicitTargetRoute.ifBlank {
            when {
                therapyId.isNotBlank() -> "therapy_detail/$therapyId"
                treatmentId.isNotBlank() -> "treatment_home/$treatmentId"
                else -> "home"
            }
        }

        val navNotification = AppNotification(
            id = "${medicationId}_${type}_${System.currentTimeMillis()}",
            familyId = familyId,
            treatmentId = treatmentId,
            therapyId = therapyId,
            sessionId = sessionId,
            medicationId = medicationId,
            patientId = patientId,
            logId = logId,
            type = resolvedType,
            targetRoute = resolvedRoute,
            mensaje = message
        )

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        NotificationNavigation.putExtras(tapIntent, navNotification)

        val pendingIntent = PendingIntent.getActivity(
            context,
            "${medicationId}_${type}_tap".hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri: Uri? = when (type) {
            "tomado" -> NotificationHelper.getResourceUri(context, com.feliz.medfamilia.R.raw.sound_tomado)
            "no_tomado" -> NotificationHelper.getResourceUri(context, com.feliz.medfamilia.R.raw.sound_no_tomado)
            else -> NotificationHelper.getResourceUri(context, com.feliz.medfamilia.R.raw.notification_med)
        }

        val publicPlaceholder = if (privateVisibility || isNoteReminder) {
            NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("MedFamily")
                .setContentText(com.feliz.medfamilia.util.AppLocaleManager.localizedContext(context).getString(com.feliz.medfamilia.R.string.rcv_pending_reminder))
                .build()
        } else null

        val notificationBuilder = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if (isNoteReminder) medicationName else "MedFamily - $medicationName")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setSound(soundUri)
            .setContentIntent(pendingIntent)

        if (privateVisibility || isNoteReminder) {
            notificationBuilder
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicPlaceholder)
        }
        val notification = notificationBuilder.build()

        val notificationId = "${medicationId}_${type}".hashCode()
        notificationManager.notify(notificationId, notification)

        NotificationHistory.add(
            "$message",
            familyId = if (privateVisibility || isNoteReminder) "" else familyId,
            treatmentId = if (privateVisibility || isNoteReminder) "" else treatmentId
        )
    }
}
