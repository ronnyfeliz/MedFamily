package com.feliz.medfamilia.util

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.feliz.medfamilia.MainActivity
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.google.firebase.auth.FirebaseAuth
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Ejecuta la preferencia existente `reminder_frequency` (`daily`, `3_days`, `5_days`,
 * `weekly`, `2_weeks`, `off`) enviando únicamente resúmenes informativos periódicos
 * cuando corresponde, sin alterar jamás horarios ni dosis médicas.
 */
class PeriodicReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = MedicationNotificationPolicy.currentPreferencesSnapshot()
        val intervalDays = MedicationNotificationPolicy.intervalDaysForReminderFrequency(prefs.reminderFrequency)
            ?: return Result.success()
        if (!MedicationNotificationPolicy.shouldShowNotificationType(
                prefs = prefs,
                rawType = "info",
                isFamilyEvent = false,
                dayOfWeek = LocalDate.now().dayOfWeek
            )
        ) {
            return Result.success()
        }
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return Result.success()
        return try {
            val repo = FirebaseRepository()
            val treatments = repo.getAllTreatments().filter {
                MedicationNotificationPolicy.isTreatmentActiveOnDate(it, LocalDate.now())
            }
            if (treatments.isEmpty()) return Result.success()

            val lctx = AppLocaleManager.localizedContext(applicationContext)
            val body = lctx.getString(R.string.notif_periodic_summary_body, treatments.size)
            val nid = "periodic_info_${LocalDate.now()}_$intervalDays"
            val notif = AppNotification(
                id = nid,
                userId = uid,
                familyId = "",
                type = "info",
                targetRoute = "treatments",
                mensaje = body,
                fecha = DateTimeUtils.getTodayString(),
                hora = DateTimeUtils.getCurrentTimeString(),
                leido = false,
                createdAt = System.currentTimeMillis()
            )
            NotificationHistory.mergeRemote(listOf(notif))
            NotificationHelper.ensureChannelsCreated(applicationContext)
            val quiet = MedicationNotificationPolicy.shouldSilenceForQuietHours(prefs, "info", LocalTime.now())
            val channelId = MedicationNotificationPolicy.channelIdForType("info", prefs, LocalTime.now())

            val tapIntent = Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            NotificationNavigation.putExtras(tapIntent, notif)
            val pi = PendingIntent.getActivity(
                applicationContext,
                nid.hashCode(),
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val built = NotificationCompat.Builder(applicationContext, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(lctx.getString(R.string.notif_periodic_summary_title))
                .setContentText(body)
                .setPriority(if (quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)
                .setSilent(quiet)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .also { NotificationHelper.applyVibrationPreference(it, prefs.vibrationEnabled && !quiet) }
                .build()
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            runCatching { nm.notify("periodic_info_${UUID.randomUUID()}".hashCode(), built) }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "PeriodicReminderWorker failed: ${e.message}")
            Result.success()
        }
    }

    companion object {
        private const val TAG = "PeriodicReminderWkr"
        private const val UNIQUE_WORK_NAME = "medfamily_periodic_info_reminders"

        fun syncSchedule(context: Context) {
            runCatching {
                val wm = WorkManager.getInstance(context.applicationContext)
                val prefs = MedicationNotificationPolicy.currentPreferencesSnapshot()
                val intervalDays = MedicationNotificationPolicy
                    .intervalDaysForReminderFrequency(prefs.reminderFrequency)
                if (!prefs.masterEnabled || !prefs.infoEnabled || intervalDays == null) {
                    wm.cancelUniqueWork(UNIQUE_WORK_NAME)
                    return@runCatching
                }
                val request = PeriodicWorkRequestBuilder<PeriodicReminderWorker>(
                    intervalDays, TimeUnit.DAYS
                ).build()
                wm.enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            }.onFailure { err ->
                Log.w(TAG, "Could not sync PeriodicReminderWorker: ${err.message}")
            }
        }

        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
            }
        }
    }
}
