package com.feliz.medfamilia.util

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.google.firebase.auth.FirebaseAuth
import java.util.concurrent.TimeUnit

/**
 * Reprograma recordatorios y alarmas en segundo plano de forma segura bajo las
 * restricciones de Android 12+/14+/15 (tras reinicio, cambio de hora/zona horaria,
 * actualización de la app, cambios de preferencias o de forma periódica diaria).
 */
class ReminderRescheduleWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val user = FirebaseAuth.getInstance().currentUser
            if (user == null) {
                NotificationHelper.cancelAllRegisteredMedicationAlarms(applicationContext)
                PeriodicReminderWorker.cancel(applicationContext)
                cancelPeriodic(applicationContext)
                return Result.success()
            }
            val repo = FirebaseRepository()
            repo.syncDeviceReminders(applicationContext)
            PeriodicReminderWorker.syncSchedule(applicationContext)
            FamilyMedicationNotifier.startMonitor(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "ReminderRescheduleWorker failed", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "ReminderRescheduleWkr"
        private const val UNIQUE_WORK_NAME = "medfamily_reschedule_reminders"
        private const val UNIQUE_DAILY_WORK_NAME = "medfamily_reschedule_reminders_daily"

        fun enqueueNow(context: Context) {
            runCatching {
                val request = OneTimeWorkRequestBuilder<ReminderRescheduleWorker>().build()
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
            }.onFailure { err ->
                Log.w(TAG, "Could not enqueue ReminderRescheduleWorker: ${err.message}")
            }
        }

        /** Garantiza reprogramación diaria automática incluso si la app no se abre en >48 h. */
        fun syncPeriodicSchedule(context: Context) {
            runCatching {
                val request = PeriodicWorkRequestBuilder<ReminderRescheduleWorker>(
                    1L, TimeUnit.DAYS
                ).build()
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(
                        UNIQUE_DAILY_WORK_NAME,
                        ExistingPeriodicWorkPolicy.KEEP,
                        request
                    )
            }.onFailure { err ->
                Log.w(TAG, "Could not sync daily ReminderRescheduleWorker: ${err.message}")
            }
        }

        fun cancelPeriodic(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .cancelUniqueWork(UNIQUE_DAILY_WORK_NAME)
            }
        }
    }
}
