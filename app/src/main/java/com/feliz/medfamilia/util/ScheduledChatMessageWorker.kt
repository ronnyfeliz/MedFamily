package com.feliz.medfamilia.util

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.feliz.medfamilia.data.model.ChatScheduleEvaluation
import com.feliz.medfamilia.data.repository.ChatRepository
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.google.firebase.auth.FirebaseAuth
import java.util.concurrent.TimeUnit

class ScheduledChatMessageWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val currentUser = FirebaseAuth.getInstance().currentUser ?: return Result.success()
        SettingsManager.init(applicationContext)
        NotificationHelper.createNotificationChannel(applicationContext)
        val mainRepo = FirebaseRepository()
        val chatRepo = ChatRepository(mainRepo)
        val uid = currentUser.uid

        val families = runCatching { mainRepo.getAuthorizedFamiliesForChat() }.getOrDefault(emptyList())
        for (family in families) {
            val members = runCatching { mainRepo.getFamilyMembers(family.familyId) }.getOrDefault(emptyList())
            val currentMember = members.firstOrNull { it.uid == uid }
            val updatedCfg = chatRepo.syncScheduleTransitionIfNeeded(applicationContext, family, currentMember)
            val eval = ChatScheduleEvaluator.evaluate(updatedCfg)
            ChatScheduleCoordinator.scheduleNextBoundary(applicationContext, family.familyId, eval)
        }
        return Result.success()
    }
}

object ChatScheduleCoordinator {

    private const val PERIODIC_WORK_NAME = "medfamily_periodic_chat_schedule_worker"

    fun enqueuePeriodicCheck(context: Context) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<ScheduledChatMessageWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }

    fun scheduleExactOneShot(context: Context, delayMillis: Long, scheduledId: String) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<ScheduledChatMessageWorker>()
                .setInitialDelay(delayMillis.coerceAtLeast(1000L), TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .addTag("chat_sched_$scheduledId")
                .build()
            WorkManager.getInstance(context).enqueue(req)
        }
    }

    fun scheduleNextBoundary(
        context: Context,
        familyId: String,
        evaluation: ChatScheduleEvaluation
    ) {
        val now = System.currentTimeMillis()
        val nextAt = listOfNotNull(
            evaluation.nextOpenEpochMillis,
            evaluation.nextCloseEpochMillis
        ).filter { it > now }.minOrNull() ?: return

        val delayMillis = (nextAt - now + 1500L).coerceAtLeast(2000L)
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<ScheduledChatMessageWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .addTag("chat_boundary_$familyId")
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "medfamily_chat_boundary_$familyId",
                ExistingWorkPolicy.REPLACE,
                req
            )
        }
    }
}
