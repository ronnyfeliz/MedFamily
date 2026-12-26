package com.feliz.medfamilia.ui.viewmodel

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.feliz.medfamilia.MainActivity
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportDateRange
import com.feliz.medfamilia.data.model.ReportFrequency
import com.feliz.medfamilia.data.model.ReportHistoryEntry
import com.feliz.medfamilia.data.model.ReportHistoryScope
import com.feliz.medfamilia.data.model.ReportPeriodModality
import com.feliz.medfamilia.data.model.ReportScheduleConfig
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.repository.TherapyRepository
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.ExportFormat
import com.feliz.medfamilia.util.GeneratedReportResult
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.NotificationNavigation
import com.feliz.medfamilia.util.ReportDataAggregator
import com.feliz.medfamilia.util.ReportExporter
import com.feliz.medfamilia.util.ReportScheduleCoordinator
import com.feliz.medfamilia.util.ReportScheduleEvaluator
import com.feliz.medfamilia.util.ReportScheduleStore
import com.feliz.medfamilia.util.ReportShareHelper
import com.feliz.medfamilia.util.SettingsManager
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID

enum class ReportProcessingPhase(val label: String) {
    IDLE(""),
    LOADING_DATA("Consultando registros reales..."),
    EXPORTING("Generando archivo corporativo..."),
    SHARING("Preparando envío por WhatsApp...")
}

data class ReportMedicationOption(
    val medicationId: String,
    val name: String,
    val sourceLabel: String,
    val treatmentId: String = "",
    val patientId: String = "",
    val familyId: String = ""
)

data class ReportScreenUiState(
    val isBootLoading: Boolean = true,
    val phase: ReportProcessingPhase = ReportProcessingPhase.IDLE,
    val progressFraction: Float? = null,
    val progressMessage: String = "",
    val treatments: List<Treatment> = emptyList(),
    val therapies: List<Therapy> = emptyList(),
    val therapistOptions: List<String> = emptyList(),
    val therapyTypeOptions: List<String> = emptyList(),
    val patients: List<Patient> = emptyList(),
    val families: List<Family> = emptyList(),
    val familyMembers: List<FamilyMember> = emptyList(),
    val medicationOptions: List<ReportMedicationOption> = emptyList(),
    val currentUserId: String = "",
    val userDisplayName: String = "",
    val userFamilyId: String = "",
    val familyPermissionsMap: Map<String, EffectiveFamilyPermissionContext> = emptyMap(),
    val currentReport: GeneratedReportResult? = null,
    val schedules: List<ReportScheduleConfig> = emptyList(),
    val history: List<ReportHistoryEntry> = emptyList(),
    val statusBanner: String? = null,
    val errorMessage: String? = null
) {
    val isBusy: Boolean get() = phase != ReportProcessingPhase.IDLE
}

class ReportViewModel(private val appContext: Context) : ViewModel() {

    private val repository = FirebaseRepository()
    private val _uiState = MutableStateFlow(ReportScreenUiState())
    val uiState: StateFlow<ReportScreenUiState> = _uiState

    private var generateJob: Job? = null
    private var exportJob: Job? = null

    private fun lctx(): Context = AppLocaleManager.localizedContext(appContext)
    private fun str(id: Int, vararg args: Any): String = lctx().getString(id, *args)

    fun loadInitialData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBootLoading = true, errorMessage = null) }
            try {
                val uid = withContext(Dispatchers.IO) { repository.getCurrentUserId() }
                if (uid == null) {
                    _uiState.update {
                        it.copy(
                            isBootLoading = false,
                            errorMessage = str(R.string.vm_rep_sign_in)
                        )
                    }
                    return@launch
                }

                val data = withContext(Dispatchers.IO) {
                    withTimeout(30_000L) {
                        val user = repository.getUser(uid)
                        val name = repository.getUserName(uid).ifBlank { user?.nombre ?: str(R.string.vm_user_fallback) }
                        val familyId = user?.familyId ?: ""
                        val permsMap = repository.getAllMyFamilyPermissions()
                        val families = runCatching { repository.getUserFamilies() }.getOrDefault(emptyList())
                            .filter { fam ->
                                permsMap[fam.familyId]?.let { it.isPrimaryAdmin || (!it.isSuspended && it.permissions.reportsView) } != false
                            }
                        val authFamilyIds = (permsMap.keys + listOfNotNull(familyId.takeIf { it.isNotBlank() }))
                            .distinct()
                            .filter { fid -> permsMap[fid]?.let { it.isPrimaryAdmin || (!it.isSuspended && it.permissions.reportsView) } ?: true }

                        val personal = repository.getPersonalTreatments(uid)
                        val familyTreatments = authFamilyIds.flatMap { fid ->
                            runCatching { repository.getTreatments(fid) }.getOrDefault(emptyList())
                        }
                        val archivedPersonal = runCatching { repository.getArchivedTreatments(uid, "") }.getOrDefault(emptyList())
                        val archivedFamily = authFamilyIds.flatMap { fid ->
                            runCatching { repository.getArchivedTreatments(uid, fid) }.getOrDefault(emptyList())
                        }
                        val treatments = (personal + familyTreatments + archivedPersonal + archivedFamily)
                            .filter { t ->
                                val statusOk = t.estado.equals("Activo", ignoreCase = true) ||
                                    t.estado.equals("Completado", ignoreCase = true) ||
                                    t.estado.equals("Finalizado", ignoreCase = true) ||
                                    t.estado.equals("Suspendido", ignoreCase = true) ||
                                    t.archived
                                val permOk = t.familyId.isBlank() || permsMap[t.familyId]?.let {
                                    it.isPrimaryAdmin || (!it.isSuspended && it.permissions.reportsView)
                                } == true
                                statusOk && permOk
                            }
                            .distinctBy { it.treatmentId }

                        val patients = repository.getPatients().filter { p ->
                            val famOk = p.familyId.isBlank() || permsMap[p.familyId]?.let {
                                it.isPrimaryAdmin || (!it.isSuspended && (it.permissions.patientsView || it.permissions.reportsView))
                            } == true
                            !p.archivado && famOk
                        }
                        val members = authFamilyIds.flatMap { fid ->
                            runCatching { repository.getFamilyMembers(fid) }.getOrDefault(emptyList())
                        }.distinctBy { it.uid }

                        val trMedOptions = treatments.flatMap { tr ->
                            runCatching { repository.getTreatmentMedicationsIncludingArchived(tr.treatmentId) }
                                .getOrDefault(emptyList())
                                .map { m ->
                                    ReportMedicationOption(
                                        medicationId = m.medicationId,
                                        name = m.nombre.ifBlank { str(R.string.vm_rep_med_fallback) },
                                        sourceLabel = tr.nombre.ifBlank { str(R.string.vm_rep_tr_fallback) },
                                        treatmentId = tr.treatmentId,
                                        patientId = tr.patientId,
                                        familyId = tr.familyId
                                    )
                                }
                        }
                        val standaloneMeds = runCatching {
                            repository.getMedicationsForReport(patients.map { it.patientId }, authFamilyIds)
                        }.getOrDefault(emptyList()).map { m ->
                            ReportMedicationOption(
                                medicationId = m.medicationId,
                                name = m.nombre.ifBlank { str(R.string.vm_rep_med_fallback) },
                                sourceLabel = str(R.string.vm_rep_standalone),
                                treatmentId = "",
                                patientId = m.patientId,
                                familyId = m.familyId
                            )
                        }
                        val medicationOptions = (trMedOptions + standaloneMeds)
                            .distinctBy { it.medicationId }
                            .sortedBy { it.name.lowercase() }

                        val remoteSchedules = repository.getReportSchedules()
                        val therapies = runCatching {
                            TherapyRepository(repository).getAccessibleTherapies(includeArchived = true)
                                .filter { th ->
                                    th.familyId.isBlank() || permsMap[th.familyId]?.let {
                                        it.isPrimaryAdmin || (!it.isSuspended && it.permissions.reportsView && it.permissions.therapyView && it.permissions.therapyGenerateReports)
                                    } == true
                                }
                        }.getOrDefault(emptyList())
                        val localSchedules = ReportScheduleStore.loadAll(appContext, uid)
                        val mergedSchedules = (remoteSchedules + localSchedules)
                            .distinctBy { it.scheduleId }
                            .filter { it.userId.isBlank() || it.userId == uid }
                        ReportScheduleStore.saveAll(appContext, mergedSchedules, uid)
                        ReportScheduleCoordinator.syncPeriodicWork(
                            appContext,
                            ReportScheduleEvaluator.shouldRunPeriodicWorker(mergedSchedules)
                        )
                        val history = repository.getReportHistory(limit = 40)
                        val therapistOpts = therapies.mapNotNull { it.therapistName.trim().takeIf { n -> n.isNotBlank() } }
                            .distinct()
                            .sortedBy { it.lowercase() }
                        val therapyTypeOpts = therapies.mapNotNull { it.therapyType.trim().takeIf { t -> t.isNotBlank() } }
                            .distinct()
                            .sortedBy { it.lowercase() }
                        BootData(uid, name, familyId, permsMap, treatments, therapies, therapistOpts, therapyTypeOpts, patients, families, members, medicationOptions, mergedSchedules, history)
                    }
                }
                _uiState.update {
                    it.copy(
                        isBootLoading = false,
                        currentUserId = data.userId,
                        userDisplayName = data.userName,
                        userFamilyId = data.familyId,
                        familyPermissionsMap = data.permsMap,
                        treatments = data.treatments,
                        therapies = data.therapies,
                        therapistOptions = data.therapistOptions,
                        therapyTypeOptions = data.therapyTypeOptions,
                        patients = data.patients,
                        families = data.families,
                        familyMembers = data.members,
                        medicationOptions = data.medicationOptions,
                        schedules = data.schedules,
                        history = data.history
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isBootLoading = false) }
            } catch (e: Exception) {
                Log.e("ReportVM", "loadInitialData failed", e)
                _uiState.update {
                    it.copy(
                        isBootLoading = false,
                        errorMessage = str(R.string.vm_rep_load_err_fmt, e.message ?: str(R.string.vm_th_conn_err))
                    )
                }
            }
        }
    }

    private fun canViewReportsFor(familyId: String): Boolean {
        if (familyId.isBlank()) return true
        val ctx = _uiState.value.familyPermissionsMap[familyId] ?: return false
        return ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.reportsView)
    }

    private fun canExportOrScheduleFor(familyId: String, module: ReportDataModule? = null): Boolean {
        if (familyId.isBlank()) return true
        val ctx = _uiState.value.familyPermissionsMap[familyId] ?: return false
        if (!ctx.isPrimaryAdmin && (ctx.isSuspended || !ctx.permissions.reportsExportAndSchedule)) return false
        if (module == ReportDataModule.THERAPIES && !ctx.isPrimaryAdmin && !ctx.permissions.therapyGenerateReports) return false
        return true
    }

    fun generateReport(
        module: ReportDataModule,
        range: ReportDateRange,
        treatmentId: String,
        patientId: String,
        statusFilter: String,
        scopeType: ReportHistoryScope = ReportHistoryScope.ALL,
        medicationId: String = "",
        memberUid: String = "",
        familyId: String = "",
        therapyId: String = "",
        therapistFilter: String = "",
        therapyTypeFilter: String = ""
    ) {
        if (_uiState.value.isBusy) return
        val selectedTr = _uiState.value.treatments.firstOrNull { it.treatmentId == treatmentId }
        val selectedTh = _uiState.value.therapies.firstOrNull { it.therapyId == therapyId }
        val scopeFamilyId = familyId.ifBlank {
            selectedTr?.familyId?.ifBlank { selectedTh?.familyId ?: _uiState.value.userFamilyId }
                ?: selectedTh?.familyId?.ifBlank { _uiState.value.userFamilyId }
                ?: _uiState.value.userFamilyId
        }
        if (scopeFamilyId.isNotBlank() && !canViewReportsFor(scopeFamilyId) && _uiState.value.treatments.isEmpty() && _uiState.value.therapies.isEmpty()) {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_rep_no_view_perm)) }
            return
        }
        generateJob?.cancel()
        generateJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    phase = ReportProcessingPhase.LOADING_DATA,
                    progressFraction = 0.02f,
                    progressMessage = if (range.modality == ReportPeriodModality.FULL_HISTORY) {
                        str(R.string.vm_rep_start_full)
                    } else {
                        str(R.string.vm_rep_querying)
                    },
                    errorMessage = null,
                    statusBanner = null
                )
            }
            try {
                val result = withContext(Dispatchers.IO) {
                    val generated = ReportDataAggregator.generate(
                        repository = repository,
                        module = module,
                        range = range,
                        treatmentId = treatmentId,
                        patientFilterId = patientId,
                        statusFilter = statusFilter,
                        authorizedTreatments = if (familyId.isNotBlank()) null else _uiState.value.treatments,
                        scopeType = scopeType,
                        medicationIdFilter = medicationId,
                        memberUidFilter = memberUid,
                        familyIdFilter = familyId,
                        therapyId = therapyId,
                        therapistFilter = therapistFilter,
                        therapyTypeFilter = therapyTypeFilter,
                        onProgress = { fraction, msg ->
                            _uiState.update { state ->
                                state.copy(
                                    progressFraction = fraction.coerceIn(0f, 1f),
                                    progressMessage = msg
                                )
                            }
                        }
                    )
                    val uid = repository.getCurrentUserId().orEmpty()
                    val activeCount = generated.treatmentSummaries.count { it.status.equals("Activo", ignoreCase = true) }
                    val finishedCount = generated.treatmentSummaries.count {
                        it.status.equals("Completado", ignoreCase = true) ||
                            it.status.equals("Finalizado", ignoreCase = true)
                    }
                    val entry = ReportHistoryEntry(
                        userId = uid,
                        familyId = scopeFamilyId,
                        title = generated.title,
                        module = module.label,
                        periodModality = range.modality.label,
                        periodLabel = generated.range.displayLabel,
                        startDate = generated.range.startDate,
                        endDate = generated.range.endDate,
                        treatmentId = treatmentId.ifBlank { therapyId },
                        treatmentName = selectedTr?.nombre ?: selectedTh?.nombre.orEmpty(),
                        compliancePercent = generated.cumplimientoGeneral,
                        totalRecords = generated.rows.size,
                        exportFormat = "Vista previa",
                        status = if (generated.isEmptyData) "SIN_DATOS" else "GENERADO",
                        notes = generated.recomendacion,
                        generatedBy = generated.generatedBy,
                        generatedAt = System.currentTimeMillis(),
                        generatedAtDisplay = generated.generatedAt,
                        isAutomatic = false,
                        periodKey = generated.range.periodKey,
                        timeZoneId = ZoneId.systemDefault().id,
                        activeTreatmentsCount = activeCount,
                        finishedTreatmentsCount = finishedCount,
                        completedDoses = generated.dosisTomadas,
                        missedDoses = generated.dosisOmitidas,
                        pendingDoses = generated.dosisPendientes,
                        outOfScheduleDoses = generated.dosisFueraDeHorario,
                        evolutionSummary = generated.tendencia,
                        incidentsSummary = ReportScheduleEvaluator.formatIncidentsSummary(
                            missedDoses = generated.dosisOmitidas,
                            outOfScheduleDoses = generated.dosisFueraDeHorario,
                            reversionsCount = generated.reversionsCount,
                            modificationsCount = generated.modificationsCount
                        )
                    )
                    runCatching { repository.saveReportHistoryEntry(entry) }
                    runCatching {
                        repository.saveAuditLog(
                            action = "generate_report",
                            entityType = "report",
                            entityId = generated.range.periodKey,
                            entityName = generated.title,
                            familyId = scopeFamilyId,
                            details = "Módulo: ${module.label} · Alcance: ${scopeType.label} · Período: ${generated.range.displayLabel} · Registros: ${generated.rows.size}"
                        )
                    }
                    if (!generated.isEmptyData && range.modality == ReportPeriodModality.FULL_HISTORY) {
                        runCatching {
                            dispatchReportReadyNotification(
                                title = str(R.string.vm_rep_notif_full_title),
                                body = str(R.string.vm_rep_notif_full_body_fmt, generated.title, generated.rows.size, generated.range.displayLabel),
                                familyId = scopeFamilyId,
                                treatmentId = treatmentId
                            )
                        }
                    }
                    generated
                }
                val updatedHistory = runCatching {
                    withContext(Dispatchers.IO) { repository.getReportHistory(limit = 40) }
                }.getOrDefault(_uiState.value.history)

                _uiState.update {
                    it.copy(
                        currentReport = result,
                        history = updatedHistory,
                        errorMessage = when {
                            result.validationWarnings.isNotEmpty() ->
                                str(R.string.vm_rep_incomplete_warn_fmt, result.validationWarnings.joinToString("\n• "))
                            result.isEmptyData ->
                                str(R.string.vm_rep_empty_period_fmt, result.range.displayLabel)
                            else -> null
                        },
                        statusBanner = if (!result.isEmptyData && result.validationWarnings.isEmpty()) {
                            str(R.string.vm_th_rep_done_fmt, result.rows.size, result.cumplimientoGeneral)
                        } else null
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(statusBanner = str(R.string.vm_rep_cancelled)) }
            } catch (e: Exception) {
                Log.e("ReportVM", "generateReport failed", e)
                _uiState.update {
                    it.copy(
                        errorMessage = str(R.string.vm_rep_gen_err_fmt, e.message ?: str(R.string.vm_rep_conn_or_query))
                    )
                }
            } finally {
                _uiState.update { it.copy(phase = ReportProcessingPhase.IDLE, progressFraction = null, progressMessage = "") }
                generateJob = null
            }
        }
    }

    fun exportReport(format: ExportFormat) {
        val current = _uiState.value.currentReport ?: run {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_th_rep_need_first_exp)) }
            return
        }
        val scopeFamilyId = _uiState.value.userFamilyId
        if (scopeFamilyId.isNotBlank() && !canExportOrScheduleFor(scopeFamilyId, current.module) &&
            _uiState.value.treatments.none { it.familyId.isBlank() } &&
            _uiState.value.therapies.none { it.familyId.isBlank() }
        ) {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_rep_no_export_perm)) }
            return
        }
        if (_uiState.value.isBusy) return
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    phase = ReportProcessingPhase.EXPORTING,
                    progressFraction = 0.05f,
                    progressMessage = str(R.string.vm_rep_export_progress_fmt, current.rows.size, format.label),
                    errorMessage = null,
                    statusBanner = null
                )
            }
            try {
                val output = withContext(Dispatchers.IO) {
                    val exportData = current.toExportData()
                    val res = ReportExporter.exportDetailed(appContext, exportData, format) { frac ->
                        _uiState.update { st ->
                            st.copy(
                                progressFraction = frac.coerceIn(0f, 1f),
                                progressMessage = str(R.string.vm_rep_writing_pct_fmt, format.label, (frac * 100).toInt())
                            )
                        }
                    }.getOrThrow()
                    val uid = repository.getCurrentUserId().orEmpty()
                    runCatching {
                        repository.saveReportHistoryEntry(
                            ReportHistoryEntry(
                                userId = uid,
                                familyId = _uiState.value.userFamilyId,
                                title = current.title,
                                module = current.module.label,
                                periodModality = current.range.modality.label,
                                periodLabel = current.range.displayLabel,
                                startDate = current.range.startDate,
                                endDate = current.range.endDate,
                                compliancePercent = current.cumplimientoGeneral,
                                totalRecords = current.rows.size,
                                exportFormat = format.label,
                                fileName = res.fileName,
                                status = "EXPORTADO",
                                notes = res.message,
                                generatedBy = current.generatedBy,
                                generatedAt = System.currentTimeMillis(),
                                generatedAtDisplay = current.generatedAt,
                                isAutomatic = false
                            )
                        )
                        repository.saveAuditLog(
                            action = "export_report",
                            entityType = "report",
                            entityId = res.fileName,
                            entityName = current.title,
                            familyId = _uiState.value.userFamilyId,
                            details = "Formato: ${format.label} · Período: ${current.range.displayLabel} · Archivo: ${res.fileName}"
                        )
                        if (current.isFullHistory || current.rows.size >= 100) {
                            dispatchReportReadyNotification(
                                title = str(R.string.vm_rep_notif_exp_title_fmt, format.label),
                                body = str(R.string.vm_rep_notif_exp_body_fmt, current.title, res.fileName, current.rows.size),
                                familyId = _uiState.value.userFamilyId,
                                treatmentId = ""
                            )
                        }
                    }
                    res
                }
                val updatedHistory = runCatching {
                    withContext(Dispatchers.IO) { repository.getReportHistory(limit = 40) }
                }.getOrDefault(_uiState.value.history)
                _uiState.update {
                    it.copy(
                        history = updatedHistory,
                        statusBanner = output.message
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(statusBanner = str(R.string.vm_rep_exp_cancelled)) }
            } catch (e: Exception) {
                Log.e("ReportVM", "exportReport failed for format=${format.name}", e)
                _uiState.update {
                    it.copy(errorMessage = str(R.string.vm_rep_exp_err_fmt, format.label, e.message ?: str(R.string.vm_rep_write_err)))
                }
            } finally {
                _uiState.update { it.copy(phase = ReportProcessingPhase.IDLE, progressFraction = null, progressMessage = "") }
                exportJob = null
            }
        }
    }

    fun shareOnWhatsApp(activityContext: Context, format: ExportFormat) {
        shareReportViaChannel(activityContext, format, channel = "whatsapp")
    }

    fun shareOnTelegram(activityContext: Context, format: ExportFormat) {
        shareReportViaChannel(activityContext, format, channel = "telegram")
    }

    fun shareWithSystemChooser(activityContext: Context, format: ExportFormat) {
        shareReportViaChannel(activityContext, format, channel = "system")
    }

    private fun shareReportViaChannel(
        activityContext: Context,
        format: ExportFormat,
        channel: String
    ) {
        val channelLabel = when (channel) {
            "telegram" -> "Telegram"
            "whatsapp" -> "WhatsApp"
            else -> str(R.string.vm_channel_system)
        }
        val current = _uiState.value.currentReport ?: run {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_th_rep_need_first_share)) }
            return
        }
        val scopeFamilyId = _uiState.value.userFamilyId
        if (scopeFamilyId.isNotBlank() && !canExportOrScheduleFor(scopeFamilyId, current.module) &&
            _uiState.value.treatments.none { it.familyId.isBlank() } &&
            _uiState.value.therapies.none { it.familyId.isBlank() }
        ) {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_rep_no_share_perm)) }
            return
        }
        if (_uiState.value.isBusy) return
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    phase = ReportProcessingPhase.SHARING,
                    errorMessage = null,
                    statusBanner = null
                )
            }
            try {
                val res = withTimeout(20_000L) {
                    val data = current.toExportData()
                    when (channel) {
                        "telegram" -> ReportShareHelper.shareViaTelegram(activityContext, data, format)
                        "whatsapp" -> ReportShareHelper.shareViaWhatsApp(activityContext, data, format)
                        else -> ReportShareHelper.shareViaSystemChooser(activityContext, data, format)
                    }.getOrThrow()
                }
                withContext(Dispatchers.IO) {
                    runCatching {
                        repository.saveAuditLog(
                            action = "share_report_$channel",
                            entityType = "report",
                            entityId = res.fileName,
                            entityName = current.title,
                            familyId = _uiState.value.userFamilyId,
                            details = "Canal: $channelLabel · Formato adjunto: ${format.label} · ${res.message}"
                        )
                    }
                }
                _uiState.update { it.copy(statusBanner = res.message) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(statusBanner = str(R.string.vm_rep_share_cancelled)) }
            } catch (e: Exception) {
                Log.e("ReportVM", "shareReportViaChannel($channel) failed", e)
                _uiState.update {
                    it.copy(errorMessage = str(R.string.vm_rep_share_err_fmt, channelLabel, e.message ?: str(R.string.vm_rep_prep_err)))
                }
            } finally {
                _uiState.update { it.copy(phase = ReportProcessingPhase.IDLE) }
                exportJob = null
            }
        }
    }

    fun cancelActiveOperation() {
        generateJob?.cancel()
        exportJob?.cancel()
        generateJob = null
        exportJob = null
        _uiState.update {
            it.copy(
                phase = ReportProcessingPhase.IDLE,
                progressFraction = null,
                progressMessage = "",
                statusBanner = str(R.string.vm_rep_op_cancelled)
            )
        }
    }

    fun clearBanners() {
        _uiState.update { it.copy(errorMessage = null, statusBanner = null) }
    }

    fun saveManagedAutoReportSetting(
        frequency: ReportFrequency,
        enabled: Boolean? = null,
        executionTime: String? = null,
        exportFormat: String? = null
    ) {
        viewModelScope.launch {
            try {
                val uid = withContext(Dispatchers.IO) {
                    repository.getCurrentUserId() ?: throw IllegalStateException(str(R.string.vm_err_unauthenticated))
                }
                val zoneId = ZoneId.systemDefault().id
                val target = ReportScheduleEvaluator.updateManagedSchedule(
                    schedules = _uiState.value.schedules,
                    userId = uid,
                    frequency = frequency,
                    enabled = enabled,
                    executionTime = executionTime,
                    exportFormat = exportFormat,
                    timeZoneId = zoneId
                )
                saveSchedule(target)
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = str(R.string.vm_rep_auto_err_fmt, e.message ?: str(R.string.vm_th_conn_err))) }
            }
        }
    }

    fun saveSchedule(schedule: ReportScheduleConfig) {
        val isManagedPersonal = ReportScheduleEvaluator.isManagedAutoTreatmentSchedule(schedule)
        val effectiveFamilyId = if (isManagedPersonal) "" else schedule.familyId.ifBlank { _uiState.value.userFamilyId }
        val parsedModule = ReportDataModule.entries.firstOrNull { it.name.equals(schedule.module, ignoreCase = true) }
        if (!isManagedPersonal && effectiveFamilyId.isNotBlank() && !canExportOrScheduleFor(effectiveFamilyId, parsedModule)) {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_rep_no_sched_perm)) }
            return
        }
        viewModelScope.launch {
            try {
                val uid = withContext(Dispatchers.IO) {
                    repository.getCurrentUserId() ?: throw IllegalStateException(str(R.string.vm_err_unauthenticated))
                }
                val resolvedZone = ReportScheduleEvaluator.safeZoneId(schedule.timeZoneId).id
                val enriched = schedule.copy(
                    userId = uid,
                    familyId = effectiveFamilyId,
                    timeZoneId = resolvedZone,
                    updatedAt = System.currentTimeMillis()
                )
                val savedId = withContext(Dispatchers.IO) {
                    repository.saveReportSchedule(enriched).getOrThrow()
                }
                val finalSchedule = enriched.copy(scheduleId = savedId)
                val updated = (_uiState.value.schedules.filterNot { it.scheduleId == savedId } + finalSchedule)
                    .sortedByDescending { it.updatedAt }
                ReportScheduleStore.saveAll(appContext, updated, uid)
                ReportScheduleCoordinator.syncPeriodicWork(
                    appContext,
                    ReportScheduleEvaluator.shouldRunPeriodicWorker(updated)
                )
                val statusMsg = when {
                    isManagedPersonal && finalSchedule.enabled ->
                        str(R.string.vm_rep_sched_on_fmt, finalSchedule.name, finalSchedule.executionTime, resolvedZone)
                    isManagedPersonal && !finalSchedule.enabled ->
                        str(R.string.vm_rep_sched_off_fmt, finalSchedule.name)
                    else ->
                        str(R.string.vm_rep_sched_saved_fmt, finalSchedule.name)
                }
                _uiState.update {
                    it.copy(
                        currentUserId = uid,
                        schedules = updated,
                        statusBanner = statusMsg
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = str(R.string.vm_rep_sched_save_err_fmt, e.message ?: str(R.string.vm_th_conn_err))) }
            }
        }
    }

    fun toggleSchedule(schedule: ReportScheduleConfig, enabled: Boolean) {
        saveSchedule(schedule.copy(enabled = enabled, updatedAt = System.currentTimeMillis()))
    }

    fun deleteSchedule(scheduleId: String) {
        val existing = _uiState.value.schedules.firstOrNull { it.scheduleId == scheduleId }
        val isManagedPersonal = existing?.let { ReportScheduleEvaluator.isManagedAutoTreatmentSchedule(it) } == true
        val targetFamilyId = if (isManagedPersonal) "" else existing?.familyId?.ifBlank { _uiState.value.userFamilyId } ?: _uiState.value.userFamilyId
        if (!isManagedPersonal && targetFamilyId.isNotBlank() && !canExportOrScheduleFor(targetFamilyId)) {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_rep_no_sched_mod_perm)) }
            return
        }
        viewModelScope.launch {
            try {
                val uid = withContext(Dispatchers.IO) {
                    repository.getCurrentUserId().orEmpty()
                }
                withContext(Dispatchers.IO) {
                    repository.deleteReportSchedule(scheduleId).getOrThrow()
                }
                val updated = _uiState.value.schedules.filterNot { it.scheduleId == scheduleId }
                ReportScheduleStore.saveAll(appContext, updated, uid)
                ReportScheduleCoordinator.syncPeriodicWork(
                    appContext,
                    ReportScheduleEvaluator.shouldRunPeriodicWorker(updated)
                )
                _uiState.update { it.copy(schedules = updated, statusBanner = str(R.string.vm_rep_sched_deleted)) }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = str(R.string.vm_rep_sched_del_err_fmt, e.message ?: str(R.string.vm_th_conn_err))) }
            }
        }
    }

    fun runScheduleNow(schedule: ReportScheduleConfig) {
        val isManagedPersonal = ReportScheduleEvaluator.isManagedAutoTreatmentSchedule(schedule)
        val effectiveFamilyId = if (isManagedPersonal) "" else schedule.familyId.ifBlank { _uiState.value.userFamilyId }
        val parsedModule = ReportDataModule.entries.firstOrNull { it.name.equals(schedule.module, ignoreCase = true) }
        if (!isManagedPersonal && effectiveFamilyId.isNotBlank() && !canExportOrScheduleFor(effectiveFamilyId, parsedModule)) {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_rep_no_sched_run_perm)) }
            return
        }
        ReportScheduleCoordinator.triggerImmediateRun(appContext, schedule.scheduleId)
        _uiState.update {
            it.copy(statusBanner = str(R.string.vm_rep_sched_started_fmt, schedule.name))
        }
        viewModelScope.launch {
            kotlinx.coroutines.delay(2500)
            loadSchedulesAndHistoryOnly()
        }
    }

    fun loadSchedulesAndHistoryOnly() {
        viewModelScope.launch {
            runCatching {
                val uid = withContext(Dispatchers.IO) { repository.getCurrentUserId().orEmpty() }
                val (schedules, history) = withContext(Dispatchers.IO) {
                    val s = repository.getReportSchedules()
                    val h = repository.getReportHistory(limit = 40)
                    s to h
                }
                ReportScheduleStore.saveAll(appContext, schedules, uid)
                ReportScheduleCoordinator.syncPeriodicWork(
                    appContext,
                    ReportScheduleEvaluator.shouldRunPeriodicWorker(schedules)
                )
                _uiState.update {
                    it.copy(
                        currentUserId = uid.ifBlank { it.currentUserId },
                        schedules = schedules,
                        history = history
                    )
                }
            }
        }
    }

    private suspend fun dispatchReportReadyNotification(
        title: String,
        body: String,
        familyId: String,
        treatmentId: String
    ) {
        val uid = repository.getCurrentUserId() ?: return
        val notif = AppNotification(
            id = UUID.randomUUID().toString(),
            userId = uid,
            familyId = familyId,
            treatmentId = treatmentId,
            type = "report",
            targetRoute = "reports?tab=2",
            mensaje = "$title — $body",
            fecha = DateTimeUtils.getTodayString(),
            hora = DateTimeUtils.getCurrentTimeString(),
            leido = false,
            createdAt = System.currentTimeMillis()
        )
        runCatching { repository.saveNotification(notif) }

        if (SettingsManager.areNotificationsEnabled()) {
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val tapIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            NotificationNavigation.putExtras(tapIntent, notif)
            val pi = PendingIntent.getActivity(
                appContext,
                ("rep_manual_${System.currentTimeMillis()}").hashCode(),
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val safeOsTitle = str(R.string.vm_rep_os_ready_title)
            val safeOsBody = str(R.string.vm_rep_os_ready_body)
            val vibrationEnabled = SettingsManager.isVibrationEnabled()
            val channelId = NotificationHelper.resolveChannelId(NotificationHelper.CHANNEL_ID, vibrationEnabled)
            val publicVersion = NotificationCompat.Builder(appContext, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("MedFamily")
                .setContentText(str(R.string.vm_rep_os_ready_public))
                .build()
            val built = NotificationCompat.Builder(appContext, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(safeOsTitle)
                .setContentText(safeOsBody)
                .setStyle(NotificationCompat.BigTextStyle().bigText(safeOsBody))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .also { NotificationHelper.applyVibrationPreference(it, vibrationEnabled) }
                .build()
            manager.notify(("manual_rep_${System.currentTimeMillis()}").hashCode(), built)
        }
    }

    private data class BootData(
        val userId: String,
        val userName: String,
        val familyId: String,
        val permsMap: Map<String, EffectiveFamilyPermissionContext>,
        val treatments: List<Treatment>,
        val therapies: List<Therapy>,
        val therapistOptions: List<String>,
        val therapyTypeOptions: List<String>,
        val patients: List<Patient>,
        val families: List<Family>,
        val members: List<FamilyMember>,
        val medicationOptions: List<ReportMedicationOption>,
        val schedules: List<ReportScheduleConfig>,
        val history: List<ReportHistoryEntry>
    )
}
