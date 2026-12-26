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
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.service.MedicationForegroundService
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.MedicationNotificationPolicy
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.NotificationHistory
import com.feliz.medfamilia.util.NotificationNavigation
import com.feliz.medfamilia.util.ReminderRescheduleWorker
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        Log.d("BootCompletedReceiver", "System event $action. Restoring scheduled work...")
        // WorkManager sí cumple las restricciones en segundo plano de Android 12+/14+/15.
        ReminderRescheduleWorker.enqueueNow(context)
        ReminderRescheduleWorker.syncPeriodicSchedule(context)
        try {
            MedicationForegroundService.start(context)
        } catch (e: Exception) {
            Log.w("BootCompletedReceiver", "Could not start foreground service on $action (restricted on API 31+)", e)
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

    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        val scheduleKey = intent.getStringExtra("scheduleKey") ?: ""
        val date = intent.getStringExtra("date") ?: ""
        val timeHhMm = intent.getStringExtra("timeHhMm") ?: ""
        val occurrenceKey = intent.getStringExtra("occurrenceKey") ?: ""
        val explicitTargetRoute = intent.getStringExtra("targetRoute") ?: ""
        val privateVisibility = intent.getBooleanExtra("privateVisibility", false)

        val isNoteReminder = type == "NOTE_REMINDER"
        val isTherapyReminder = therapyId.isNotBlank() || type.startsWith("TH_")

        // No disparar avisos médicos cuando no hay sesión iniciada.
        if (FirebaseAuth.getInstance().currentUser == null) {
            return
        }

        val prefs = MedicationNotificationPolicy.currentPreferencesSnapshot()
        if (isNoteReminder) {
            if (!prefs.masterEnabled) return
        } else if (isTherapyReminder) {
            if (!prefs.masterEnabled || !prefs.treatmentRemindersEnabled) return
        } else {
            if (!MedicationNotificationPolicy.shouldAllowAlarmSlot(prefs, type, treatmentId.isNotBlank())) {
                return
            }
        }

        val shouldCheckRemote = !isNoteReminder && !isTherapyReminder &&
            (logId.isNotBlank() || (medicationId.isNotBlank() && date.isNotBlank() && timeHhMm.isNotBlank()))

        if (shouldCheckRemote) {
            val appCtx = context.applicationContext
            val pendingResult = goAsync()
            receiverScope.launch {
                try {
                    val alreadyResolved = isDoseAlreadyResolvedRemotely(
                        logId = logId,
                        medicationId = medicationId,
                        treatmentId = treatmentId,
                        familyId = familyId,
                        date = date,
                        timeHhMm = timeHhMm
                    )
                    if (alreadyResolved) {
                        NotificationHelper.cancelDoseAlarms(
                            context = appCtx,
                            medicationId = medicationId,
                            treatmentId = treatmentId,
                            date = date,
                            scheduleId = scheduleKey,
                            horaProgramada = timeHhMm
                        )
                        return@launch
                    }
                    postAlarmNotification(
                        context = appCtx,
                        medicationId = medicationId,
                        medicationName = medicationName,
                        message = message,
                        type = type,
                        treatmentId = treatmentId,
                        patientId = patientId,
                        familyId = familyId,
                        logId = logId,
                        therapyId = therapyId,
                        sessionId = sessionId,
                        scheduleKey = scheduleKey,
                        date = date,
                        timeHhMm = timeHhMm,
                        occurrenceKey = occurrenceKey,
                        explicitTargetRoute = explicitTargetRoute,
                        privateVisibility = privateVisibility || !isNoteReminder
                    )
                } finally {
                    pendingResult.finish()
                }
            }
        } else {
            postAlarmNotification(
                context = context.applicationContext,
                medicationId = medicationId,
                medicationName = medicationName,
                message = message,
                type = type,
                treatmentId = treatmentId,
                patientId = patientId,
                familyId = familyId,
                logId = logId,
                therapyId = therapyId,
                sessionId = sessionId,
                scheduleKey = scheduleKey,
                date = date,
                timeHhMm = timeHhMm,
                occurrenceKey = occurrenceKey,
                explicitTargetRoute = explicitTargetRoute,
                privateVisibility = privateVisibility || !isNoteReminder
            )
        }
    }

    private suspend fun isDoseAlreadyResolvedRemotely(
        logId: String,
        medicationId: String,
        treatmentId: String,
        familyId: String,
        date: String,
        timeHhMm: String
    ): Boolean {
        val db = FirebaseFirestore.getInstance()
        return withTimeoutOrNull(6_000L) {
            runCatching {
                if (logId.isNotBlank()) {
                    val snap = db.collection("medication_log").document(logId).get().await()
                    if (snap.exists()) {
                        return@runCatching MedicationNotificationPolicy.isDoseAlreadyResolved(
                            snap.getString("estado")
                        )
                    }
                }
                if (medicationId.isNotBlank() && date.isNotBlank() && timeHhMm.isNotBlank()) {
                    val normTarget = MedicationNotificationPolicy.normalizeHhMm(timeHhMm)
                    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
                    var query = db.collection("medication_log")
                        .whereEqualTo("familyId", familyId)
                        .whereEqualTo("medicationId", medicationId)
                        .whereEqualTo("fecha", date)
                    if (familyId.isBlank() && uid.isNotBlank()) {
                        query = query.whereEqualTo("userId", uid)
                    }
                    val snap = query.get().await()
                    return@runCatching snap.documents.any { doc ->
                        val docTreat = doc.getString("treatmentId").orEmpty()
                        val docTime = MedicationNotificationPolicy.normalizeHhMm(
                            doc.getString("horaProgramada").orEmpty()
                        )
                        val docEstado = doc.getString("estado")
                        (treatmentId.isBlank() || docTreat == treatmentId) &&
                            docTime == normTarget &&
                            MedicationNotificationPolicy.isDoseAlreadyResolved(docEstado)
                    }
                }
                false
            }.getOrDefault(false)
        } ?: false
    }

    private fun postAlarmNotification(
        context: Context,
        medicationId: String,
        medicationName: String,
        message: String,
        type: String,
        treatmentId: String,
        patientId: String,
        familyId: String,
        logId: String,
        therapyId: String,
        sessionId: String,
        scheduleKey: String,
        date: String,
        timeHhMm: String,
        occurrenceKey: String,
        explicitTargetRoute: String,
        privateVisibility: Boolean
    ) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val isNoteReminder = type == "NOTE_REMINDER"
        val isTherapyReminder = therapyId.isNotBlank() || type.startsWith("TH_")
        val resolvedType = when {
            isNoteReminder -> "note_reminder"
            isTherapyReminder -> "therapy_reminder"
            else -> MedicationNotificationPolicy.notificationTypeForSlot(type)
        }
        val resolvedRoute = explicitTargetRoute.ifBlank {
            when {
                isTherapyReminder && therapyId.isNotBlank() -> "therapy_detail/$therapyId"
                treatmentId.isNotBlank() -> "treatment_home/$treatmentId"
                else -> "home"
            }
        }
        val effectiveOccurrence = occurrenceKey.ifBlank {
            MedicationNotificationPolicy.buildOccurrenceKey(
                medicationId = medicationId,
                treatmentId = treatmentId,
                scheduleKey = scheduleKey,
                date = date,
                timeHhMm = timeHhMm
            )
        }

        val navNotification = AppNotification(
            id = "${effectiveOccurrence}_${type}_${System.currentTimeMillis()}",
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
            "${effectiveOccurrence}_${type}_tap".hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri: Uri? = when (type) {
            "tomado" -> NotificationHelper.getResourceUri(context, R.raw.sound_tomado)
            "no_tomado" -> NotificationHelper.getResourceUri(context, R.raw.sound_no_tomado)
            else -> NotificationHelper.getResourceUri(context, R.raw.notification_med)
        }

        val lctx = AppLocaleManager.localizedContext(context)
        val vibrationEnabled = com.feliz.medfamilia.util.SettingsManager.isVibrationEnabled()
        val effectiveChannel = NotificationHelper.resolveChannelId(NotificationHelper.CHANNEL_ID, vibrationEnabled)
        val publicPlaceholder = if (privateVisibility || isNoteReminder) {
            NotificationCompat.Builder(context, effectiveChannel)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("MedFamily")
                .setContentText(lctx.getString(R.string.rcv_pending_reminder))
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .build()
        } else null

        val notificationBuilder = NotificationCompat.Builder(context, effectiveChannel)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if (isNoteReminder) medicationName else "MedFamily - $medicationName")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setSound(soundUri)
            .setContentIntent(pendingIntent)
        NotificationHelper.applyVibrationPreference(notificationBuilder, vibrationEnabled)

        if (privateVisibility || isNoteReminder) {
            notificationBuilder
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicPlaceholder)
        }
        val notification = notificationBuilder.build()

        val notificationId = MedicationNotificationPolicy.buildNotificationId(effectiveOccurrence, type)
        notificationManager.notify(notificationId, notification)

        NotificationHistory.add(
            mensaje = message,
            familyId = if (isNoteReminder) "" else familyId,
            treatmentId = if (isNoteReminder) "" else treatmentId,
            type = resolvedType,
            targetRoute = resolvedRoute,
            medicationId = if (isNoteReminder) "" else medicationId,
            patientId = patientId,
            logId = logId
        )
    }
}
