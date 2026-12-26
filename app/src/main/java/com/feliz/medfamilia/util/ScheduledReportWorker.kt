package com.feliz.medfamilia.util

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.feliz.medfamilia.MainActivity
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportHistoryEntry
import com.feliz.medfamilia.data.model.ReportScheduleConfig
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.google.firebase.auth.FirebaseAuth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import java.util.concurrent.TimeUnit

class ScheduledReportWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val authUser = FirebaseAuth.getInstance().currentUser ?: return Result.success()
        SettingsManager.init(context)

        val repository = FirebaseRepository()
        val forceId = inputData.getString(KEY_FORCE_SCHEDULE_ID).orEmpty()

        val remoteSchedules = runCatching { repository.getReportSchedules() }.getOrDefault(emptyList())
        val cachedSchedules = ReportScheduleStore.loadAll(context, authUser.uid)
        val merged = (remoteSchedules + cachedSchedules)
            .distinctBy { it.scheduleId }
            .filter { it.userId.isBlank() || it.userId == authUser.uid }
        if (merged.isEmpty()) {
            ReportScheduleCoordinator.syncPeriodicWork(context, hasEnabledSchedules = false)
            return Result.success()
        }

        // Si el usuario desactivó todas sus programaciones, detener futuras verificaciones periódicas.
        ReportScheduleCoordinator.syncPeriodicWork(
            context = context,
            hasEnabledSchedules = ReportScheduleEvaluator.shouldRunPeriodicWorker(merged)
        )

        val existingHistory = if (forceId.isBlank()) {
            runCatching { repository.getReportHistory(limit = 100) }.getOrDefault(emptyList())
        } else emptyList()

        val referenceNow = ZonedDateTime.now(ZoneId.systemDefault())
        val updatedSchedules = merged.toMutableList()

        for (i in updatedSchedules.indices) {
            val schedule = updatedSchedules[i]
            val shouldRun = if (forceId.isNotBlank()) {
                schedule.scheduleId == forceId
            } else {
                ReportScheduleEvaluator.isDue(schedule, referenceNow)
            }
            if (!shouldRun) continue

            val scheduleNow = ReportScheduleEvaluator.nowForSchedule(schedule, referenceNow)
            val periodKey = ReportScheduleEvaluator.executionWindowKey(schedule, scheduleNow.toLocalDate())
            val runDateIso = scheduleNow.toLocalDate().toString()
            val runTimeStr = scheduleNow.toLocalTime().let {
                "${it.hour.toString().padStart(2, '0')}:${it.minute.toString().padStart(2, '0')}"
            }
            val zoneIdStr = ReportScheduleEvaluator.safeZoneId(schedule.timeZoneId).id
            val isManagedPersonal = ReportScheduleEvaluator.isManagedAutoTreatmentSchedule(schedule)
            val effectiveFamilyId = if (isManagedPersonal) "" else schedule.familyId
            val deterministicEntryId = ReportScheduleEvaluator.buildDeterministicHistoryEntryId(
                scheduleId = schedule.scheduleId,
                periodKey = periodKey
            )

            // Evita duplicados entre dispositivos o reintentos de WorkManager antes de generar el archivo.
            if (forceId.isBlank()) {
                val alreadyRecorded = existingHistory.any { entry ->
                    entry.entryId == deterministicEntryId ||
                        (entry.scheduleId == schedule.scheduleId && entry.periodKey == periodKey)
                }
                if (alreadyRecorded) {
                    val synced = schedule.copy(
                        lastRunDate = runDateIso,
                        lastRunPeriodKey = periodKey,
                        timeZoneId = zoneIdStr,
                        updatedAt = System.currentTimeMillis()
                    )
                    updatedSchedules[i] = synced
                    runCatching { repository.saveReportSchedule(synced) }
                    continue
                }
            }

            var status = "EXITOSO"
            var message = ""
            var exportedFile = ""
            var savedEntryId = ""

            try {
                val range = ReportScheduleEvaluator.resolvePeriodForExecution(schedule, referenceNow)
                val module = ReportDataModule.entries.firstOrNull {
                    it.name.equals(schedule.module, ignoreCase = true)
                } ?: ReportDataModule.TREATMENTS
                val format = ExportFormat.entries.firstOrNull {
                    it.name.equals(schedule.exportFormat, ignoreCase = true)
                } ?: ExportFormat.PDF

                val generated = ReportDataAggregator.generate(
                    repository = repository,
                    module = module,
                    range = range,
                    treatmentId = schedule.treatmentId,
                    familyIdFilter = effectiveFamilyId
                )
                val exportData = generated.toExportData()
                val exportResult = ReportExporter.exportDetailed(context, exportData, format)
                val detail = exportResult.getOrThrow()
                exportedFile = detail.fileName

                val activeCount = generated.treatmentSummaries.count {
                    it.status.equals("Activo", ignoreCase = true)
                }
                val finishedCount = generated.treatmentSummaries.count {
                    it.status.equals("Completado", ignoreCase = true) ||
                        it.status.equals("Finalizado", ignoreCase = true)
                }
                val incidentsSummary = ReportScheduleEvaluator.formatIncidentsSummary(
                    missedDoses = generated.dosisOmitidas,
                    outOfScheduleDoses = generated.dosisFueraDeHorario,
                    reversionsCount = generated.reversionsCount,
                    modificationsCount = generated.modificationsCount
                )

                status = if (generated.isEmptyData) "SIN_DATOS" else "EXITOSO"
                message = if (generated.isEmptyData) {
                    "Ejecutado sin registros en el período (${generated.range.displayLabel}). Archivo generado: $exportedFile"
                } else {
                    "Cumplimiento ${generated.cumplimientoGeneral}% (${generated.dosisTomadas}/${generated.totalDosis}). Archivo: $exportedFile"
                }

                val targetEntryId = if (forceId.isBlank()) deterministicEntryId else ""
                val entryToSave = ReportHistoryEntry(
                    entryId = targetEntryId,
                    userId = authUser.uid,
                    familyId = effectiveFamilyId,
                    title = "${schedule.name.ifBlank { generated.title }} (Automático)",
                    module = module.label,
                    periodModality = range.modality.label,
                    periodLabel = range.displayLabel,
                    startDate = range.startDate,
                    endDate = range.endDate,
                    treatmentId = schedule.treatmentId,
                    treatmentName = schedule.treatmentName,
                    compliancePercent = generated.cumplimientoGeneral,
                    totalRecords = generated.rows.size,
                    exportFormat = format.label,
                    fileName = exportedFile,
                    status = status,
                    notes = buildString {
                        append(message)
                        if (generated.recomendacion.isNotBlank()) {
                            append("\n")
                            append(generated.recomendacion)
                        }
                    }.trim(),
                    generatedBy = generated.generatedBy,
                    generatedAt = System.currentTimeMillis(),
                    generatedAtDisplay = generated.generatedAt,
                    isAutomatic = true,
                    scheduleId = schedule.scheduleId,
                    periodKey = periodKey,
                    timeZoneId = zoneIdStr,
                    activeTreatmentsCount = activeCount,
                    finishedTreatmentsCount = finishedCount,
                    completedDoses = generated.dosisTomadas,
                    missedDoses = generated.dosisOmitidas,
                    pendingDoses = generated.dosisPendientes,
                    outOfScheduleDoses = generated.dosisFueraDeHorario,
                    evolutionSummary = generated.tendencia,
                    incidentsSummary = incidentsSummary
                )
                val saveRes = repository.saveReportHistoryEntry(entryToSave)
                if (saveRes.isFailure && forceId.isBlank()) {
                    // Si el documento determinista inmutable ya existía en Firestore, omitir notificación duplicada.
                    val errText = saveRes.exceptionOrNull()?.message.orEmpty()
                    if (errText.contains("ALREADY_EXISTS", true)) {
                        val synced = schedule.copy(
                            lastRunDate = runDateIso,
                            lastRunPeriodKey = periodKey,
                            timeZoneId = zoneIdStr,
                            updatedAt = System.currentTimeMillis()
                        )
                        updatedSchedules[i] = synced
                        runCatching { repository.saveReportSchedule(synced) }
                        continue
                    }
                }
                savedEntryId = saveRes.getOrDefault(targetEntryId)

                repository.saveAuditLog(
                    action = "scheduled_report",
                    entityType = "report",
                    entityId = schedule.scheduleId,
                    entityName = schedule.name.ifBlank { generated.title },
                    familyId = effectiveFamilyId,
                    details = "$message · Período: ${range.displayLabel} · Zona: $zoneIdStr",
                    result = status.lowercase()
                )

                val (safeTitle, safeBody) = ReportScheduleEvaluator.buildPrivacySafeNotificationContent(
                    context = context,
                    schedule = schedule,
                    isError = false
                )
                dispatchReportNotification(
                    context = context,
                    repository = repository,
                    schedule = schedule.copy(familyId = effectiveFamilyId),
                    title = safeTitle,
                    body = safeBody,
                    targetRoute = if (savedEntryId.isNotBlank()) {
                        "reports?tab=2&entryId=${Uri.encode(savedEntryId)}"
                    } else {
                        "reports?tab=2"
                    }
                )
            } catch (e: Exception) {
                Log.e("ScheduledReportWorker", "Execution failed for schedule ${schedule.scheduleId}", e)
                status = "ERROR"
                message = e.message ?: "Error al ejecutar el reporte programado."
                val (safeErrTitle, safeErrBody) = ReportScheduleEvaluator.buildPrivacySafeNotificationContent(
                    context = context,
                    schedule = schedule,
                    isError = true
                )
                runCatching {
                    repository.saveAuditLog(
                        action = "scheduled_report",
                        entityType = "report",
                        entityId = schedule.scheduleId,
                        entityName = schedule.name,
                        familyId = effectiveFamilyId,
                        details = message,
                        result = "error: $message"
                    )
                    dispatchReportNotification(
                        context = context,
                        repository = repository,
                        schedule = schedule.copy(familyId = effectiveFamilyId),
                        title = safeErrTitle,
                        body = safeErrBody,
                        targetRoute = "reports?tab=1"
                    )
                }
            }

            val updated = schedule.copy(
                familyId = effectiveFamilyId,
                timeZoneId = zoneIdStr,
                lastRunDate = runDateIso,
                lastRunPeriodKey = if (forceId.isNotBlank()) {
                    schedule.lastRunPeriodKey
                } else {
                    periodKey
                },
                lastRunTimestamp = System.currentTimeMillis(),
                lastRunStatus = status,
                lastRunMessage = "$runDateIso $runTimeStr · $message",
                lastExportedFile = exportedFile,
                updatedAt = System.currentTimeMillis()
            )
            updatedSchedules[i] = updated
            runCatching { repository.saveReportSchedule(updated) }
        }

        ReportScheduleStore.saveAll(context, updatedSchedules, authUser.uid)
        return Result.success()
    }

    private suspend fun dispatchReportNotification(
        context: Context,
        repository: FirebaseRepository,
        schedule: ReportScheduleConfig,
        title: String,
        body: String,
        targetRoute: String
    ) {
        val uid = repository.getCurrentUserId() ?: return
        val notif = AppNotification(
            id = UUID.randomUUID().toString(),
            userId = uid,
            familyId = schedule.familyId,
            treatmentId = schedule.treatmentId,
            type = "report",
            targetRoute = targetRoute,
            mensaje = "$title — $body",
            fecha = DateTimeUtils.getTodayString(),
            hora = DateTimeUtils.getCurrentTimeString(),
            leido = false,
            createdAt = System.currentTimeMillis()
        )
        runCatching { repository.saveNotification(notif) }

        val isManagedPersonal = ReportScheduleEvaluator.isManagedAutoTreatmentSchedule(schedule)
        if (!isManagedPersonal && schedule.familyId.isNotBlank()) {
            val members = runCatching { repository.getFamilyMembers(schedule.familyId) }.getOrDefault(emptyList())
            val allowedRecipients = schedule.recipients.map { it.lowercase() }.toSet()
            members.filter { it.uid != uid }.forEach { m ->
                val allow = allowedRecipients.isEmpty() ||
                    "familia" in allowedRecipients ||
                    "todos" in allowedRecipients ||
                    m.name.lowercase() in allowedRecipients ||
                    m.uid.lowercase() in allowedRecipients
                if (allow) {
                    runCatching {
                        repository.saveNotification(
                            notif.copy(id = UUID.randomUUID().toString(), userId = m.uid)
                        )
                    }
                }
            }
        }

        if (SettingsManager.areNotificationsEnabled()) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val tapIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            NotificationNavigation.putExtras(tapIntent, notif)
            val pi = PendingIntent.getActivity(
                context,
                ("rep_${schedule.scheduleId}_${targetRoute}").hashCode(),
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val vibrationEnabled = SettingsManager.isVibrationEnabled()
            val channelId = NotificationHelper.resolveChannelId(NotificationHelper.CHANNEL_ID, vibrationEnabled)
            val publicVersion = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("MedFamily")
                .setContentText(AppLocaleManager.localizedContext(context).getString(R.string.vm_rep_os_ready_public))
                .build()
            val built = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .also { NotificationHelper.applyVibrationPreference(it, vibrationEnabled) }
                .build()
            manager.notify(("sched_${schedule.scheduleId}_${System.currentTimeMillis()}").hashCode(), built)
        }
    }

    companion object {
        const val KEY_FORCE_SCHEDULE_ID = "FORCE_SCHEDULE_ID"
    }
}

object ReportScheduleCoordinator {

    private const val PERIODIC_WORK_NAME = "medfamily_periodic_report_worker"

    fun enqueuePeriodicCheck(context: Context) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<ScheduledReportWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    fun cancelPeriodicCheck(context: Context) {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
        }
    }

    fun syncPeriodicWork(context: Context, hasEnabledSchedules: Boolean) {
        if (hasEnabledSchedules) {
            enqueuePeriodicCheck(context)
        } else {
            cancelPeriodicCheck(context)
        }
    }

    fun triggerImmediateRun(context: Context, scheduleId: String? = null) {
        val dataBuilder = Data.Builder()
        if (!scheduleId.isNullOrBlank()) {
            dataBuilder.putString(ScheduledReportWorker.KEY_FORCE_SCHEDULE_ID, scheduleId)
        }
        val req = OneTimeWorkRequestBuilder<ScheduledReportWorker>()
            .setInputData(dataBuilder.build())
            .build()
        WorkManager.getInstance(context).enqueue(req)
    }
}
