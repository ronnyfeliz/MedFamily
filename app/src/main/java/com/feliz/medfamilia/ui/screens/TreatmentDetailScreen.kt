package com.feliz.medfamilia.ui.screens

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.data.model.DoctorContact
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.ui.components.TreatmentProfessionalsDetailSection
import com.feliz.medfamilia.ui.components.designsystem.MedIconButton
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.model.TreatmentShareRequest
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.FamilyShareSelectorDialog
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.MedicationDetailModal
import com.feliz.medfamilia.ui.components.TreatmentShareRejectReasonDialog
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedStatusBadge
import com.feliz.medfamilia.ui.components.TreatmentShareRequestDetailDialog
import com.feliz.medfamilia.ui.components.TreatmentShareRequestStatusChip
import com.feliz.medfamilia.ui.components.formatRequestTimestamp
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.ui.components.MedicalExportSheetDialog
import com.feliz.medfamilia.ui.components.MedicationTypeIcon
import com.feliz.medfamilia.ui.components.TreatmentCompletedDialog
import com.feliz.medfamilia.ui.components.TreatmentProgressBarBlock
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.ContextualHelpSize
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModel
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModelFactory
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.ExportPermissionGuard
import com.feliz.medfamilia.util.MedicalExportKind
import com.feliz.medfamilia.util.MedicationDetailFormatter
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TreatmentExportScope
import com.feliz.medfamilia.util.TreatmentPolicies
import com.feliz.medfamilia.util.TreatmentProgress
import com.feliz.medfamilia.util.TreatmentProgressCalculator
import com.feliz.medfamilia.util.TreatmentTimeCalculator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreatmentDetailScreen(
    treatmentId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onAddMedication: (String) -> Unit,
    onEditMedication: (String) -> Unit,
    onTreatmentHome: (String) -> Unit,
    onDeleteMedication: (String, String) -> Unit,
    onConfigureDosingPlan: (String) -> Unit = {},
    onOpenNotes: (String) -> Unit = {},
    onOpenPatientHistory: (String) -> Unit = {},
    onOpenMedicalDirectory: (String) -> Unit = {},
    externalMessage: String? = null,
    onExternalMessageShown: () -> Unit = {},
    viewModel: TreatmentViewModel = viewModel(factory = TreatmentViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var deleteTarget by remember { mutableStateOf<TreatmentMedication?>(null) }
    var histRevertTarget by remember { mutableStateOf<MedicationLog?>(null) }
    var inspectMedicationId by remember { mutableStateOf<String?>(null) }
    var currentUserId by remember { mutableStateOf("") }
    var today by remember { mutableStateOf(LocalDate.now()) }
    var statusProcessing by remember { mutableStateOf(false) }

    var showFinalizeDialog by remember { mutableStateOf(false) }
    var showSuspendDialog by remember { mutableStateOf(false) }
    var showReactivateDialog by remember { mutableStateOf(false) }
    var showReopenDialog by remember { mutableStateOf(false) }
    var showUnlinkDialog by remember { mutableStateOf(false) }
    var manualCompletionSummary by remember { mutableStateOf<Treatment?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var authorizedPatients by remember { mutableStateOf<List<Patient>>(emptyList()) }
    var directoryDoctors by remember { mutableStateOf<List<DoctorContact>>(emptyList()) }
    var directoryDoctorsLoading by remember { mutableStateOf(true) }

    var finalizeDate by remember { mutableStateOf(DateTimeUtils.getTodayString()) }
    var finalizeReason by remember { mutableStateOf("") }
    var suspendFrom by remember { mutableStateOf(DateTimeUtils.getTodayString()) }
    var suspendUntil by remember { mutableStateOf("") }
    var suspendIndefinite by remember { mutableStateOf(false) }
    var suspendReason by remember { mutableStateOf("") }
    var reactivateDate by remember { mutableStateOf(DateTimeUtils.getTodayString()) }
    var reactivateReason by remember { mutableStateOf("") }
    var reopenDate by remember { mutableStateOf(DateTimeUtils.getTodayString()) }
    var reopenReason by remember { mutableStateOf("") }

    LaunchedEffect(treatmentId) {
        Log.d("TreatmentDetail", "LaunchedEffect: loadTreatment $treatmentId")
        viewModel.loadTreatment(treatmentId)
        viewModel.loadStockMovements(treatmentId)
    }

    LaunchedEffect(externalMessage) {
        val msg = externalMessage?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Long)
        onExternalMessageShown()
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        val repo = com.feliz.medfamilia.data.repository.FirebaseRepository()
        currentUserId = repo.getCurrentUserId() ?: ""
        authorizedPatients = runCatching { repo.getAuthorizedPatientsForUser(includeArchived = true) }.getOrDefault(emptyList())
        directoryDoctorsLoading = true
        directoryDoctors = runCatching { repo.getDoctors() }.getOrDefault(emptyList())
        directoryDoctorsLoading = false
        while (true) {
            today = LocalDate.now()
            delay(60_000)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val repo = com.feliz.medfamilia.data.repository.FirebaseRepository()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    directoryDoctors = runCatching { repo.getDoctors() }.getOrDefault(emptyList())
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val treatment = uiState.currentTreatment
    val famCtx = treatment?.familyId?.takeIf { it.isNotBlank() }?.let { uiState.familyPermissionsMap[it] }
    val canManage = treatment?.let { t ->
        if (t.familyId.isNotBlank()) {
            famCtx == null || famCtx.isPrimaryAdmin || famCtx.permissions.treatFinalize
        } else {
            TreatmentPolicies.canManage(t, currentUserId)
        }
    } == true
    val canEdit = treatment?.let { t ->
        TreatmentPolicies.canEdit(t) && if (t.familyId.isNotBlank()) {
            famCtx == null || famCtx.isPrimaryAdmin || famCtx.permissions.treatEdit
        } else {
            TreatmentPolicies.canManage(t, currentUserId)
        }
    } == true
    val canAddMed = treatment?.let { t ->
        TreatmentPolicies.canEdit(t) && if (t.familyId.isNotBlank()) {
            famCtx == null || famCtx.isPrimaryAdmin || famCtx.permissions.medCreate || famCtx.permissions.stockCreateProduct
        } else {
            TreatmentPolicies.canManage(t, currentUserId)
        }
    } == true
    val canEditMeds = treatment?.let { t ->
        TreatmentPolicies.canEdit(t) && if (t.familyId.isNotBlank()) {
            famCtx == null || famCtx.isPrimaryAdmin || famCtx.permissions.medEdit || famCtx.permissions.medDelete || famCtx.permissions.medEditSchedulesAndDoses
        } else {
            TreatmentPolicies.canManage(t, currentUserId)
        }
    } == true
    var linkableFamilies by remember { mutableStateOf<List<com.feliz.medfamilia.data.model.Family>>(emptyList()) }
    var linkablePermsMap by remember { mutableStateOf<Map<String, EffectiveFamilyPermissionContext>>(emptyMap()) }
    var showLinkFamilyDialog by remember { mutableStateOf(false) }
    var inspectShareRequest by remember { mutableStateOf<TreatmentShareRequest?>(null) }
    var rejectShareRequestTarget by remember { mutableStateOf<TreatmentShareRequest?>(null) }
    var structuredNoteCount by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(treatment?.treatmentId, treatment?.familyId) {
        val t = treatment
        structuredNoteCount = if (t == null) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                com.feliz.medfamilia.data.repository.NoteRepository().getTreatmentNotes(t, famCtx).size
            }.getOrNull()
        }
    }

    LaunchedEffect(treatment?.familyId) {
        if (treatment != null && treatment.familyId.isBlank() && TreatmentPolicies.canManage(treatment, currentUserId)) {
            val repo = com.feliz.medfamilia.data.repository.FirebaseRepository()
            val allFams = repo.getUserFamilies()
            val permsMap = repo.getAllMyFamilyPermissions()
            linkablePermsMap = permsMap
            linkableFamilies = allFams.filter { fam ->
                val c = permsMap[fam.familyId]
                c != null && !c.isSuspended
            }
        }
    }

    fun showMessage(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun runStatusAction(action: (onDone: (Result<Unit>) -> Unit) -> Unit) {
        if (statusProcessing) return
        statusProcessing = true
        action { result ->
            statusProcessing = false
            if (result.isSuccess) {
                showMessage(context.getString(R.string.tr_det_op_completed))
                showFinalizeDialog = false
                showSuspendDialog = false
                showReactivateDialog = false
                showReopenDialog = false
                showUnlinkDialog = false
            } else {
                showMessage(result.exceptionOrNull()?.message ?: context.getString(R.string.tr_det_op_failed))
            }
        }
    }

    inspectMedicationId?.let { medId ->
        val repo = remember { com.feliz.medfamilia.data.repository.FirebaseRepository() }
        val trFamilyId = uiState.currentTreatment?.familyId.orEmpty()
        var historyBundle by remember(medId, treatmentId, trFamilyId) {
            mutableStateOf<com.feliz.medfamilia.util.MedicationQuickHistoryBundle?>(null)
        }
        var historyLoading by remember(medId, treatmentId, trFamilyId) { mutableStateOf(true) }
        LaunchedEffect(medId, treatmentId, trFamilyId) {
            historyLoading = true
            historyBundle = com.feliz.medfamilia.util.MedicationDetailLoader.loadTreatmentMedicationHistory(
                repository = repo,
                treatmentId = treatmentId,
                familyId = trFamilyId,
                medicationId = medId,
                permsMap = uiState.familyPermissionsMap
            )
            historyLoading = false
        }
        val medObj = uiState.medications.find { it.medicationId == medId }
            ?: historyBundle?.archivedTreatmentMedication
        val canViewHist = historyBundle?.canViewHistory ?: ExportPermissionGuard
            .canViewFamilyHistoryLogs(trFamilyId, uiState.familyPermissionsMap)
        val mergedNames = remember(uiState.userNames, historyBundle?.userNames) {
            uiState.userNames + historyBundle?.userNames.orEmpty()
        }
        val medInfo = MedicationDetailFormatter.fromTreatmentMedication(
            medicationId = medId,
            treatment = uiState.currentTreatment,
            medication = medObj,
            schedules = uiState.medicationSchedules[medId].orEmpty(),
            plans = uiState.administrationPlans[medId].orEmpty(),
            progress = uiState.currentProgress,
            fallbackName = uiState.medicationNames[medId],
            fallbackTipo = uiState.medicationTipos[medId],
            fallbackDoseAmount = uiState.medicationDoseAmounts[medId],
            fallbackStock = if (uiState.medicationInventoryAccessible[medId] == false) null else uiState.medicationCantidades[medId],
            inventoryPrivate = uiState.medicationInventoryAccessible[medId] == false,
            historyLogs = historyBundle?.historyLogs.orEmpty(),
            administrationLogs = historyBundle?.administrationLogs.orEmpty(),
            stockMovements = historyBundle?.stockMovements.orEmpty(),
            userNames = mergedNames,
            canViewHistory = canViewHist,
            isHistoryLoading = historyLoading
        )
        MedicationDetailModal(
            info = medInfo,
            onDismiss = { inspectMedicationId = null }
        )
    }

    uiState.pendingPrivateInventoryConfirm?.let { pending ->
        com.feliz.medfamilia.ui.components.PrivateInventoryDoseConfirmDialog(
            medicationName = pending.medicationName,
            onConfirm = {
                SoundManager.playTaken(context)
                viewModel.confirmPrivateInventoryDose()
            },
            onDismiss = { viewModel.dismissPrivateInventoryConfirm() }
        )
    }

    histRevertTarget?.let { targetLog ->
        com.feliz.medfamilia.ui.components.ConfirmRevertDialog(
            log = targetLog,
            patientName = uiState.currentTreatment?.patientName.orEmpty(),
            medicationName = com.feliz.medfamilia.util.MedicationDisplay.name(
                targetLog.medicationName,
                uiState.medicationNames[targetLog.medicationId]
            ),
            responsibleUserName = uiState.userNames[targetLog.userId].orEmpty(),
            onConfirm = { reason ->
                histRevertTarget = null
                SoundManager.playUndo(context)
                viewModel.undoMark(targetLog, treatmentId, reason)
            },
            onDismiss = { histRevertTarget = null }
        )
    }

    deleteTarget?.let { target ->
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.tr_det_remove_med_title),
            itemDescription = target.nombre.ifBlank { stringResource(R.string.dosing_med_default) },
            message = stringResource(R.string.tr_det_remove_med_msg),
            consequences = stringResource(R.string.tr_det_remove_med_consequences),
            confirmLabel = stringResource(R.string.tr_det_remove_med_confirm),
            onConfirm = {
                SoundManager.playClick(context)
                onDeleteMedication(target.medicationId, treatmentId)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }

    val completionModalTarget = uiState.completedTreatmentEvent ?: manualCompletionSummary
    if (completionModalTarget != null) {
        TreatmentCompletedDialog(
            treatment = completionModalTarget,
            progress = uiState.currentProgress,
            onDismiss = {
                manualCompletionSummary = null
                viewModel.dismissCompletionCelebration()
            }
        )
    }

    if (showFinalizeDialog && treatment != null) {
        AlertDialog(
            onDismissRequest = { if (!statusProcessing) showFinalizeDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.tr_det_finalize_title), fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.tr_det_finalize_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    com.feliz.medfamilia.ui.components.MedDateSelectorField(
                        label = stringResource(R.string.tr_det_effective_date_req),
                        isoDate = finalizeDate,
                        onDateSelected = { finalizeDate = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = finalizeReason,
                        onValueChange = { finalizeReason = it },
                        label = { Text(stringResource(R.string.tr_det_reason_note_opt)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !statusProcessing && isValidIsoDate(finalizeDate),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    onClick = {
                        runStatusAction { done ->
                            viewModel.finalizeTreatment(
                                treatmentId, finalizeDate, finalizeReason.trim(), done
                            )
                        }
                    }
                ) { ActionButtonLabel(stringResource(R.string.action_confirm).uppercase(AppLocaleManager.activeLocale()), Icons.Default.CheckCircle) }
            },
            dismissButton = {
                TextButton(enabled = !statusProcessing, onClick = { showFinalizeDialog = false }) {
                    ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close)
                }
            }
        )
    }

    if (showSuspendDialog && treatment != null) {
        AlertDialog(
            onDismissRequest = { if (!statusProcessing) showSuspendDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.tr_det_suspend_title), fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.tr_det_suspend_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    com.feliz.medfamilia.ui.components.MedDateSelectorField(
                        label = stringResource(R.string.dosing_start_date_req),
                        isoDate = suspendFrom,
                        onDateSelected = {
                            suspendFrom = it
                            if (!suspendIndefinite && suspendUntil.isNotBlank() && suspendUntil < it) {
                                suspendUntil = it
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.tr_det_indefinite_suspend), fontWeight = FontWeight.Medium)
                            Text(
                                stringResource(R.string.tr_det_indefinite_suspend_sub),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = suspendIndefinite,
                            onCheckedChange = { suspendIndefinite = it }
                        )
                    }
                    if (!suspendIndefinite) {
                        com.feliz.medfamilia.ui.components.MedDateSelectorField(
                            label = stringResource(R.string.tr_det_planned_resume_req),
                            isoDate = suspendUntil,
                            onDateSelected = { suspendUntil = it },
                            minIsoDate = suspendFrom.takeIf { it.isNotBlank() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = suspendReason,
                        onValueChange = { suspendReason = it },
                        label = { Text(stringResource(R.string.tr_det_reason_opt)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val valid = !statusProcessing && isValidIsoDate(suspendFrom) &&
                    (suspendIndefinite || isValidIsoDate(suspendUntil))
                Button(
                    enabled = valid,
                    onClick = {
                        runStatusAction { done ->
                            viewModel.suspendTreatment(
                                treatmentId,
                                suspendFrom,
                                if (suspendIndefinite) "" else suspendUntil,
                                suspendIndefinite,
                                suspendReason.trim(),
                                done
                            )
                        }
                    }
                ) { ActionButtonLabel(stringResource(R.string.action_confirm).uppercase(AppLocaleManager.activeLocale()), Icons.Default.Pause) }
            },
            dismissButton = {
                TextButton(enabled = !statusProcessing, onClick = { showSuspendDialog = false }) {
                    ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close)
                }
            }
        )
    }

    if (showReactivateDialog && treatment != null) {
        AlertDialog(
            onDismissRequest = { if (!statusProcessing) showReactivateDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.tr_det_reactivate_title), fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.tr_det_reactivate_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    com.feliz.medfamilia.ui.components.MedDateSelectorField(
                        label = stringResource(R.string.tr_det_resume_date_req),
                        isoDate = reactivateDate,
                        onDateSelected = { reactivateDate = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reactivateReason,
                        onValueChange = { reactivateReason = it },
                        label = { Text(stringResource(R.string.dosing_notes_opt)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !statusProcessing && isValidIsoDate(reactivateDate),
                    onClick = {
                        runStatusAction { done ->
                            viewModel.reactivateTreatment(
                                treatmentId, reactivateDate, reactivateReason.trim(), done
                            )
                        }
                    }
                ) { ActionButtonLabel(stringResource(R.string.action_confirm).uppercase(AppLocaleManager.activeLocale()), Icons.Default.PlayArrow) }
            },
            dismissButton = {
                TextButton(enabled = !statusProcessing, onClick = { showReactivateDialog = false }) {
                    ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close)
                }
            }
        )
    }

    if (showReopenDialog && treatment != null) {
        AlertDialog(
            onDismissRequest = { if (!statusProcessing) showReopenDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.tr_det_reopen_title), fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.tr_det_reopen_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    com.feliz.medfamilia.ui.components.MedDateSelectorField(
                        label = stringResource(R.string.tr_det_reopen_date_req),
                        isoDate = reopenDate,
                        onDateSelected = { reopenDate = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reopenReason,
                        onValueChange = { reopenReason = it },
                        label = { Text(stringResource(R.string.tr_det_reopen_reason_req)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !statusProcessing && isValidIsoDate(reopenDate) && reopenReason.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    onClick = {
                        runStatusAction { done ->
                            viewModel.reopenTreatment(
                                treatmentId, reopenDate, reopenReason.trim(), done
                            )
                        }
                    }
                ) { ActionButtonLabel(stringResource(R.string.action_confirm).uppercase(AppLocaleManager.activeLocale()), Icons.Default.Refresh) }
            },
            dismissButton = {
                TextButton(enabled = !statusProcessing, onClick = { showReopenDialog = false }) {
                    ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close)
                }
            }
        )
    }

    if (showUnlinkDialog && treatment != null) {
        AlertDialog(
            onDismissRequest = { if (!statusProcessing) showUnlinkDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.tr_det_unlink_title), fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.tr_det_unlink_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !statusProcessing,
                    onClick = {
                        runStatusAction { done ->
                            viewModel.unlinkTreatmentFromFamily(treatmentId, "", done)
                        }
                    }
                ) { ActionButtonLabel(stringResource(R.string.action_confirm).uppercase(AppLocaleManager.activeLocale()), Icons.Default.LinkOff) }
            },
            dismissButton = {
                TextButton(enabled = !statusProcessing, onClick = { showUnlinkDialog = false }) {
                    ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close)
                }
            }
        )
    }

    if (showLinkFamilyDialog && treatment != null) {
        FamilyShareSelectorDialog(
            families = linkableFamilies,
            familyPermissions = linkablePermsMap,
            currentUid = currentUserId,
            treatment = treatment,
            isNewDraft = false,
            initiallySelectedFamilyId = linkableFamilies.firstOrNull()?.familyId.orEmpty(),
            busy = statusProcessing,
            onDismiss = { showLinkFamilyDialog = false },
            onConfirmShare = { fam, note, _ ->
                if (statusProcessing) return@FamilyShareSelectorDialog
                statusProcessing = true
                // Los medicamentos vinculados heredan automáticamente la visibilidad del tratamiento
                // sin crear copias ni modificar el inventario centralizado.
                viewModel.shareTreatmentWithFamily(treatmentId, fam, note, emptyList()) { res ->
                    statusProcessing = false
                    if (res.isSuccess) {
                        showLinkFamilyDialog = false
                        showMessage(res.getOrNull() ?: context.getString(R.string.tr_det_op_completed))
                    } else {
                        showMessage(res.exceptionOrNull()?.message ?: context.getString(R.string.tr_det_share_failed))
                    }
                }
            }
        )
    }

    inspectShareRequest?.let { req ->
        val ctx = linkablePermsMap[req.targetFamilyId] ?: uiState.familyPermissionsMap[req.targetFamilyId]
        val fam = uiState.familiesMap[req.targetFamilyId]
        TreatmentShareRequestDetailDialog(
            request = req,
            family = fam,
            permCtx = ctx,
            currentUid = currentUserId,
            busy = statusProcessing,
            onDismiss = { inspectShareRequest = null },
            onApprove = {
                runStatusAction { done ->
                    viewModel.respondToTreatmentShareRequest(req, approve = true) { res ->
                        inspectShareRequest = null
                        done(res)
                    }
                }
            },
            onReject = { rejectShareRequestTarget = req },
            onCancelRequest = {
                runStatusAction { done ->
                    viewModel.cancelTreatmentShareRequest(req) { res ->
                        inspectShareRequest = null
                        done(res)
                    }
                }
            }
        )
    }

    rejectShareRequestTarget?.let { req ->
        TreatmentShareRejectReasonDialog(
            treatmentName = req.treatmentName,
            busy = statusProcessing,
            onDismiss = { rejectShareRequestTarget = null },
            onConfirmReject = { reason ->
                runStatusAction { done ->
                    viewModel.respondToTreatmentShareRequest(req, approve = false, rejectionReason = reason) { res ->
                        rejectShareRequestTarget = null
                        inspectShareRequest = null
                        done(res)
                    }
                }
            }
        )
    }

    val canExportTreatment = treatment?.let {
        ExportPermissionGuard.canExportTreatment(it, uiState.familyPermissionsMap, currentUserId)
    } == true

    if (showExportDialog && treatment != null) {
        val patList = authorizedPatients.ifEmpty {
            if (treatment.patientId.isNotBlank()) listOf(Patient(patientId = treatment.patientId, nombre = treatment.patientName, familyId = treatment.familyId, userId = currentUserId))
            else emptyList()
        }
        MedicalExportSheetDialog(
            kind = MedicalExportKind.TREATMENTS,
            availablePatients = patList,
            availableTreatments = listOf(treatment),
            initialTreatmentId = treatment.treatmentId,
            initialPatientId = treatment.patientId,
            initialTreatmentScope = TreatmentExportScope.SINGLE_TREATMENT,
            onDismiss = { showExportDialog = false }
        )
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    title = {
                        Column {
                            Text(treatment?.nombre ?: stringResource(R.string.tr_home_default_title), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            treatment?.let {
                                Text(
                                    "${it.patientName} · ${AppLocaleManager.localizedStatusLabel(context, it.estado)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        if (canExportTreatment) {
                            IconButton(onClick = {
                                SoundManager.playClick(context)
                                showExportDialog = true
                            }) {
                                Icon(Icons.Default.FileDownload, contentDescription = stringResource(R.string.tr_list_export_one_desc))
                            }
                        }
                        IconButton(onClick = {
                            SoundManager.playClick(context)
                            treatment?.let { onTreatmentHome(treatmentId) }
                        }) {
                            Icon(Icons.Default.Home, contentDescription = stringResource(R.string.tr_det_home_desc))
                        }
                        IconButton(
                            enabled = canEdit,
                            onClick = {
                                SoundManager.playClick(context)
                                treatment?.let { onEdit(treatmentId) }
                            }
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = stringResource(R.string.tr_list_action_edit),
                                tint = if (canEdit) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                        }
                        ContextualHelpIcon(topic = HelpTopic.TREATMENT_DETAIL)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            containerColor = Color.Transparent
        ) { padding ->
            when {
                uiState.isLoading -> {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.error != null && treatment == null -> {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.tr_det_error_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                uiState.error ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { viewModel.loadTreatment(treatmentId) }) {
                                ActionButtonLabel(stringResource(R.string.action_retry), Icons.Default.Refresh)
                            }
                        }
                    }
                }
                treatment == null -> {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.tr_det_not_found), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                else -> {
                    val progress = uiState.currentProgress
                        ?: TreatmentProgressCalculator.calculate(
                            treatment = treatment,
                            medications = uiState.medications,
                            logs = uiState.logs,
                            today = today
                        )
                    val canOpenPatientProfile = treatment.patientId.isNotBlank() &&
                        authorizedPatients.any { it.patientId == treatment.patientId }
                    val medicationTypes = remember(uiState.medications) {
                        uiState.medications.associate { it.medicationId to it.tipo }
                    }
                    val sortedMovements = remember(uiState.stockMovements) {
                        com.feliz.medfamilia.util.StockMovementPolicy.sortNewestFirst(uiState.stockMovements)
                    }
                    val currentHistDate = uiState.historicalDate.ifBlank { DateTimeUtils.getTodayString() }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(bottom = 40.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "lifecycle") {
                            TreatmentLifecycleCard(
                                treatment = treatment,
                                progress = progress,
                                today = today,
                                canManage = canManage,
                                canExportTreatment = canExportTreatment,
                                onExportTreatment = {
                                    SoundManager.playClick(context)
                                    showExportDialog = true
                                },
                                canOpenPatientProfile = canOpenPatientProfile,
                                onOpenPatientProfile = { onOpenPatientHistory(treatment.patientId) },
                                onFinalize = { showFinalizeDialog = true },
                                onSuspend = { showSuspendDialog = true },
                                onReactivate = { showReactivateDialog = true },
                                onReopen = { showReopenDialog = true },
                                onUnlink = { showUnlinkDialog = true },
                                onShowCompletionSummary = { manualCompletionSummary = treatment }
                            )
                        }

                        item(key = "professionals") {
                            TreatmentProfessionalsDetailSection(
                                professionalIds = treatment.professionalIds,
                                responsibleSummary = treatment.responsibleProfessional,
                                doctors = directoryDoctors,
                                loading = directoryDoctorsLoading,
                                assignments = treatment.professionalAssignments,
                                primaryProfessionalId = treatment.primaryProfessionalId,
                                onOpenDoctorInDirectory = { doctorId ->
                                    SoundManager.playClick(context)
                                    onOpenMedicalDirectory(doctorId)
                                },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }

                        if (treatment.description.isNotBlank() || treatment.assignedMemberNames.isNotEmpty() || treatment.notas.isNotBlank()) {
                            item(key = "notes_summary") {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    )
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (treatment.description.isNotBlank()) {
                                            Text(treatment.description, style = MaterialTheme.typography.bodySmall)
                                        }
                                        if (treatment.assignedMemberNames.isNotEmpty()) {
                                            Text(
                                                stringResource(R.string.tr_det_assigned_members, treatment.assignedMemberNames.joinToString(", ")),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (treatment.notas.isNotBlank()) {
                                            Text(treatment.notas, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "structured_notes_card") {
                            Card(
                                onClick = { SoundManager.playClick(context); onOpenNotes(treatment.treatmentId) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    ) {
                                        Icon(
                                            Icons.Default.EditNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(8.dp).size(22.dp)
                                        )
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        LabelWithCounterBadge(
                                            label = stringResource(R.string.tr_det_structured_notes),
                                            count = structuredNoteCount ?: 0,
                                            tone = CounterBadgeTone.PRIMARY,
                                            size = CounterBadgeSize.COMPACT,
                                            textStyle = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            when {
                                                TreatmentPolicies.isFinalized(treatment) ->
                                                    stringResource(R.string.tr_det_notes_readonly)
                                                treatment.familyId.isBlank() ->
                                                    stringResource(R.string.tr_det_notes_private)
                                                else ->
                                                    stringResource(R.string.tr_det_notes_shared)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!TreatmentPolicies.isFinalized(treatment)) {
                                        FilledTonalIconButton(
                                            onClick = { SoundManager.playClick(context); onOpenNotes(treatment.treatmentId) },
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Add,
                                                contentDescription = stringResource(R.string.tr_det_open_create_note_desc)
                                            )
                                        }
                                    } else {
                                        Text(
                                            stringResource(R.string.tr_det_view_short),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        if (treatment.familyId.isBlank() && linkableFamilies.isNotEmpty()) {
                            item(key = "share_with_family") {
                                OutlinedButton(
                                    onClick = { showLinkFamilyDialog = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    ActionButtonLabel(stringResource(R.string.med_form_share_title), Icons.Default.Share)
                                }
                            }
                        }

                        if (uiState.shareRequests.isNotEmpty()) {
                            item(key = "share_requests") {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LabelWithCounterBadge(
                                            label = stringResource(R.string.tr_det_share_history_title),
                                            count = uiState.shareRequests.size,
                                            tone = CounterBadgeTone.PRIMARY,
                                            size = CounterBadgeSize.COMPACT,
                                            textStyle = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            fillTextWeight = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        uiState.shareRequests.forEach { req ->
                                            val ctx = linkablePermsMap[req.targetFamilyId] ?: uiState.familyPermissionsMap[req.targetFamilyId]
                                            val fam = uiState.familiesMap[req.targetFamilyId]
                                            val canApproveReq = com.feliz.medfamilia.util.TreatmentSharePolicy
                                                .evaluateRequestResponsePermission(fam, req, ctx, currentUserId, approve = true).isSuccess
                                            val canRejectReq = com.feliz.medfamilia.util.TreatmentSharePolicy
                                                .evaluateRequestResponsePermission(fam, req, ctx, currentUserId, approve = false).isSuccess
                                            val canCancelReq = com.feliz.medfamilia.util.TreatmentSharePolicy
                                                .canCancelShareRequest(req, ctx, currentUserId)

                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = req.targetFamilyName,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        TreatmentShareRequestStatusChip(req.status)
                                                    }
                                                    Text(
                                                        text = stringResource(R.string.tr_det_requester_line, req.requestedByName.ifBlank { stringResource(R.string.tr_list_member_fallback) }, formatRequestTimestamp(req.createdAt)),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (req.status == "APPROVED" || req.status == "REJECTED") {
                                                        Text(
                                                            text = stringResource(R.string.tr_det_resolved_by_line, req.reviewedByName.ifBlank { "Admin" }, formatRequestTimestamp(req.reviewedAt)),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        TextButton(
                                                            onClick = { inspectShareRequest = req },
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                        ) {
                                                            ActionButtonLabel(stringResource(R.string.tr_list_view_details), Icons.Default.Visibility, iconSize = 14.dp, spacing = 3.dp, style = MaterialTheme.typography.labelSmall)
                                                        }
                                                        if (canCancelReq) {
                                                            TextButton(
                                                                onClick = {
                                                                    runStatusAction { done -> viewModel.cancelTreatmentShareRequest(req, done) }
                                                                },
                                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                            ) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close, iconSize = 14.dp, spacing = 3.dp, style = MaterialTheme.typography.labelSmall) }
                                                        }
                                                        if (canRejectReq) {
                                                            OutlinedButton(
                                                                onClick = { rejectShareRequestTarget = req },
                                                                modifier = Modifier.weight(1f),
                                                                shape = RoundedCornerShape(10.dp),
                                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                            ) { ActionButtonLabel(stringResource(R.string.tr_det_reject_title), Icons.Default.Block, iconSize = 14.dp, spacing = 3.dp, style = MaterialTheme.typography.labelSmall) }
                                                        }
                                                        if (canApproveReq) {
                                                            Button(
                                                                onClick = {
                                                                    runStatusAction { done ->
                                                                        viewModel.respondToTreatmentShareRequest(req, approve = true, onDone = done)
                                                                    }
                                                                },
                                                                modifier = Modifier.weight(1f),
                                                                shape = RoundedCornerShape(10.dp),
                                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                            ) { ActionButtonLabel(stringResource(R.string.tr_det_approve_title), Icons.Default.Check, iconSize = 14.dp, spacing = 3.dp, style = MaterialTheme.typography.labelSmall) }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        uiState.error?.let { message ->
                            item(key = "error_banner") {
                                Text(
                                    message,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        item(key = "section_tabs") {
                            Column(modifier = Modifier.padding(top = 6.dp)) {
                                TabRow(selectedTabIndex = selectedTab) {
                                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                                        Text(
                                            stringResource(R.string.tr_det_tab_meds),
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Tab(selected = selectedTab == 1, onClick = {
                                        selectedTab = 1
                                        viewModel.loadHistoricalLogs(treatmentId, currentHistDate)
                                    }) {
                                        Text(
                                            stringResource(R.string.tr_det_tab_log),
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }) {
                                        Text(
                                            stringResource(R.string.tr_det_tab_history),
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        when (selectedTab) {
                            0 -> {
                                if (canAddMed) {
                                    item(key = "add_med_action") {
                                        FilledTonalButton(
                                            onClick = { SoundManager.playClick(context); onAddMedication(treatmentId) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            ActionButtonLabel(stringResource(R.string.med_form_add_title), Icons.Default.Add, iconSize = 18.dp)
                                        }
                                    }
                                }
                                if (uiState.medications.isEmpty()) {
                                    item(key = "meds_empty") {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 36.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                stringResource(R.string.tr_det_no_meds),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    items(uiState.medications, key = { "med_${it.medicationId}" }) { med ->
                                        val invAccessible = uiState.medicationInventoryAccessible[med.medicationId] != false
                                        val cantidad = if (invAccessible) (uiState.medicationCantidades[med.medicationId] ?: med.stockActual) else 0.0
                                        val cantStr = if (cantidad % 1.0 == 0.0) cantidad.toInt().toString() else cantidad.toString()
                                        val minStr = if (med.stockMinimo % 1.0 == 0.0) med.stockMinimo.toInt().toString() else med.stockMinimo.toString()
                                        val lowStock = invAccessible && cantidad <= med.stockMinimo && cantidad > 0
                                        val outOfStock = invAccessible && cantidad <= 0
                                        val medIsFamily = treatment.familyId.isNotBlank()

                                        Card(
                                            onClick = {
                                                if (canEditMeds) onEditMedication(med.medicationId)
                                                else { SoundManager.playClick(context); inspectMedicationId = med.medicationId }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = CardDefaults.cardColors(
                                                containerColor = when {
                                                    outOfStock -> MaterialTheme.colorScheme.errorContainer
                                                    lowStock -> MaterialTheme.colorScheme.tertiaryContainer
                                                    else -> MaterialTheme.colorScheme.surface
                                                },
                                                contentColor = when {
                                                    outOfStock -> MaterialTheme.colorScheme.onErrorContainer
                                                    lowStock -> MaterialTheme.colorScheme.onTertiaryContainer
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        ) {
                                            Column(modifier = Modifier.padding(14.dp)) {
                                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .clickable { SoundManager.playClick(context); inspectMedicationId = med.medicationId }
                                                            .padding(4.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        MedicationTypeIcon(
                                                            tipo = med.tipo,
                                                            size = 28.dp,
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                    Spacer(Modifier.width(8.dp))
                                                    Column(Modifier.weight(1f)) {
                                                        Row(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .clickable { SoundManager.playClick(context); inspectMedicationId = med.medicationId }
                                                                .padding(vertical = 2.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text(
                                                                med.nombre,
                                                                style = MaterialTheme.typography.titleMedium,
                                                                modifier = Modifier.weight(1f, fill = false)
                                                            )
                                                            Spacer(Modifier.width(6.dp))
                                                            Icon(
                                                                imageVector = Icons.Default.Info,
                                                                contentDescription = stringResource(R.string.tr_det_med_details_desc),
                                                                modifier = Modifier.size(16.dp),
                                                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                                                            )
                                                        }
                                                        Text(
                                                            med.tipo.replaceFirstChar { it.uppercase() },
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    if (canEditMeds) {
                                                        IconButton(onClick = {
                                                            deleteTarget = uiState.medications
                                                                .find { it.medicationId == med.medicationId }
                                                                ?: TreatmentMedication(medicationId = med.medicationId)
                                                        }) {
                                                            Icon(
                                                                Icons.Default.Delete,
                                                                contentDescription = stringResource(R.string.action_delete),
                                                                tint = MaterialTheme.colorScheme.error
                                                            )
                                                        }
                                                    }
                                                }
                                                Spacer(Modifier.height(4.dp))
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    MedStatusBadge(
                                                        label = stringResource(if (medIsFamily) R.string.tr_med_vis_family else R.string.tr_med_vis_personal),
                                                        icon = if (medIsFamily) MedIcons.Family else MedIcons.Lock,
                                                        tone = if (medIsFamily) MedBadgeTone.FAMILY else MedBadgeTone.NEUTRAL
                                                    )
                                                }
                                                Spacer(Modifier.height(4.dp))
                                                if (invAccessible) {
                                                    Text(
                                                        stringResource(R.string.tr_det_stock_line, cantStr, med.stockInicial.toString(), minStr),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (outOfStock) MaterialTheme.colorScheme.error
                                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                } else {
                                                    Text(
                                                        stringResource(R.string.tr_med_inv_private_hint),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (med.dosis > 0) {
                                                    Text(
                                                        stringResource(R.string.tr_det_dose_freq_line, med.dosis.toString(), med.frecuencia.ifBlank { "N/A" }),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (canEditMeds) {
                                                    TextButton(
                                                        onClick = { onConfigureDosingPlan(med.medicationId) },
                                                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                                                    ) {
                                                        ActionButtonLabel(
                                                            text = stringResource(R.string.tr_det_configure_dosing),
                                                            icon = Icons.Default.EditNote,
                                                            iconSize = 16.dp,
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            1 -> {
                                if (uiState.offlineDoseActions.isNotEmpty()) {
                                    item(key = "hist_offline_queue") {
                                        com.feliz.medfamilia.ui.components.OfflineDoseQueueBanner(
                                            actions = uiState.offlineDoseActions,
                                            onRetry = { viewModel.retryOfflineAction(it) },
                                            onDismiss = { viewModel.dismissOfflineAction(it) },
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                }
                                item(key = "hist_date_nav") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        IconButton(
                                            onClick = { viewModel.navigateHistoricalDate(treatmentId, -1) },
                                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        ) {
                                            Icon(MedIcons.Previous, contentDescription = stringResource(R.string.tr_det_prev_day))
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Icon(MedIcons.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            DateTimeUtils.formatDateDisplay(currentHistDate),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        IconButton(
                                            onClick = { viewModel.navigateHistoricalDate(treatmentId, 1) },
                                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        ) {
                                            Icon(MedIcons.Next, contentDescription = stringResource(R.string.tr_det_next_day))
                                        }
                                    }
                                }
                                if (uiState.historicalLogs.isEmpty()) {
                                    item(key = "logs_empty") {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 36.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(
                                                Icons.Default.HourglassEmpty,
                                                contentDescription = null,
                                                modifier = Modifier.size(48.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                stringResource(R.string.tr_det_no_logs_date),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    items(uiState.historicalLogs, key = { "log_${it.logId}" }) { log ->
                                        val trActiveForEdit = uiState.currentTreatment?.let {
                                            it.estado.equals("Activo", ignoreCase = true) && !it.archived
                                        } ?: false
                                        val famCtx = if (log.familyId.isNotBlank()) uiState.familyPermissionsMap[log.familyId] else null
                                        val allowTaken = trActiveForEdit && (famCtx == null || famCtx.isPrimaryAdmin || famCtx.permissions.medMarkTaken)
                                        val allowNotTaken = trActiveForEdit && (famCtx == null || famCtx.isPrimaryAdmin || famCtx.permissions.medMarkNotTaken)
                                        val allowRevert = trActiveForEdit && (famCtx == null || famCtx.isPrimaryAdmin || (famCtx.permissions.medRevertAdministration || famCtx.permissions.treatEditCompliance))
                                        val histInvAccessible = uiState.medicationInventoryAccessible[log.medicationId] != false
                                        val stockCantidad = if (histInvAccessible) (uiState.medicationCantidades[log.medicationId] ?: 0.0) else 0.0
                                        val medTipo = medicationTypes[log.medicationId] ?: uiState.medicationTipos[log.medicationId].orEmpty()
                                        val doseLabel = uiState.medicationDoseAmounts[log.medicationId]?.let {
                                            val s = if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
                                            "$s $medTipo"
                                        } ?: ""
                                        com.feliz.medfamilia.ui.components.MedicationDoseCard(
                                            log = log,
                                            medicationName = com.feliz.medfamilia.util.MedicationDisplay.name(
                                                log.medicationName,
                                                uiState.medicationNames[log.medicationId]
                                            ),
                                            medicationDose = doseLabel,
                                            medicationTipo = medTipo,
                                            stockDisponible = if (histInvAccessible) stockCantidad > 0.0 else true,
                                            stockCantidad = stockCantidad,
                                            markedByName = uiState.userNames[log.userId],
                                            inventoryPrivate = !histInvAccessible,
                                            canMarkTaken = allowTaken,
                                            canMarkNotTaken = allowNotTaken,
                                            canRevert = allowRevert,
                                            offlineStatus = uiState.offlineDoseActions.lastOrNull { it.logId == log.logId }?.status,
                                            onMarkTaken = { customHora, reason ->
                                                if (histInvAccessible) SoundManager.playTaken(context)
                                                viewModel.markAsTaken(log, treatmentId, customHora, reason)
                                            },
                                            onMarkRazon = { razon ->
                                                SoundManager.playNotTaken(context)
                                                viewModel.markRazon(log, razon, treatmentId)
                                            },
                                            onUndo = { histRevertTarget = log },
                                            onInspectMedication = {
                                                SoundManager.playClick(context)
                                                inspectMedicationId = log.medicationId
                                            },
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                }
                            }
                            2 -> {
                                if (sortedMovements.isEmpty()) {
                                    item(key = "movs_empty") {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 36.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                stringResource(R.string.tr_det_no_history),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    items(sortedMovements, key = { "mov_${it.movementId}" }) { mov ->
                                        val category = com.feliz.medfamilia.util.StockMovementPolicy.resolveCategory(mov)
                                        val movSemantic = MedTheme.colors
                                        val accentColor = when (category) {
                                            com.feliz.medfamilia.util.StockMovementCategory.ENTRADA -> movSemantic.success
                                            com.feliz.medfamilia.util.StockMovementCategory.SALIDA -> movSemantic.warning
                                            com.feliz.medfamilia.util.StockMovementCategory.ELIMINACION -> movSemantic.danger
                                        }
                                        val actionLabel = com.feliz.medfamilia.util.StockMovementPolicy.actionDisplayTitle(mov)
                                        val cantidadStr = com.feliz.medfamilia.util.StockMovementPolicy.formatQuantityDelta(mov)

                                        Card(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                    Surface(
                                                        modifier = Modifier.size(10.dp),
                                                        shape = CircleShape,
                                                        color = accentColor
                                                    ) {}
                                                    val movTipo = medicationTypes[mov.medicationId]
                                                    if (!movTipo.isNullOrBlank()) {
                                                        Spacer(Modifier.width(8.dp))
                                                        MedicationTypeIcon(
                                                            tipo = movTipo,
                                                            size = 22.dp,
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                    Spacer(Modifier.width(8.dp))
                                                    Column(Modifier.weight(1f)) {
                                                        Text(
                                                            mov.medicationName.ifBlank { stringResource(R.string.dosing_med_default) },
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            "$actionLabel · ${category.label}" + if (cantidadStr != "0") " · $cantidadStr" else "",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = accentColor,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    }
                                                    Text(
                                                        com.feliz.medfamilia.util.StockMovementPolicy.formatDateTimeLabel(mov),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (mov.estadoAnterior.isNotBlank() || mov.estadoNuevo.isNotBlank()) {
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        stringResource(R.string.tr_det_stock_pair, mov.estadoAnterior.ifBlank { "—" }, mov.estadoNuevo.ifBlank { "—" }),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (mov.observaciones.isNotBlank()) {
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        mov.observaciones,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (mov.revertsMovementId.isNotBlank()) {
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        stringResource(R.string.tr_det_reverts_mov_fmt, mov.revertsMovementId.take(12)),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                if (mov.usuarioResponsable.isNotBlank()) {
                                                    Spacer(Modifier.height(4.dp))
                                                    val actorPrefix = if (mov.accion in setOf("consumo", "reversion", "no_tomado")) {
                                                        "Administrado por"
                                                    } else {
                                                        "Usuario"
                                                    }
                                                    Text(
                                                        "$actorPrefix: ${mov.usuarioResponsable}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TreatmentLifecycleCard(
    treatment: Treatment,
    progress: TreatmentProgress,
    today: LocalDate,
    canManage: Boolean,
    canExportTreatment: Boolean = false,
    onExportTreatment: () -> Unit = {},
    canOpenPatientProfile: Boolean = false,
    onOpenPatientProfile: () -> Unit = {},
    onFinalize: () -> Unit,
    onSuspend: () -> Unit,
    onReactivate: () -> Unit,
    onReopen: () -> Unit,
    onUnlink: () -> Unit,
    onShowCompletionSummary: () -> Unit
) {
    val context = LocalContext.current
    val isCompleted = treatment.estado.equals("Completado", ignoreCase = true)
    val calendar = TreatmentTimeCalculator.calendarText(treatment, today)
    val effective = TreatmentTimeCalculator.effectiveText(treatment, today)
    val semantic = MedTheme.colors
    val statusColor = when {
        isCompleted -> semantic.success
        treatment.estado.equals("Activo", ignoreCase = true) -> semantic.success
        treatment.estado.equals("Suspendido", ignoreCase = true) -> semantic.warning
        treatment.estado.equals("Finalizado", ignoreCase = true) -> semantic.info
        treatment.estado.equals("Cancelado", ignoreCase = true) -> semantic.danger
        else -> MaterialTheme.colorScheme.outline
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.tr_det_time_header),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Surface(shape = RoundedCornerShape(6.dp), color = statusColor.copy(alpha = 0.15f)) {
                    Text(
                        if (isCompleted) stringResource(R.string.tr_det_completed_upper) else AppLocaleManager.localizedStatusLabel(context, treatment.estado),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isCompleted) FontWeight.Bold else FontWeight.Normal,
                        color = statusColor
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (calendar.isBlank()) stringResource(R.string.tr_det_no_start_recorded) else calendar,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (treatment.estado == "Suspendido") {
                Text(
                    stringResource(R.string.tr_list_effective_line, effective),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.tr_det_start_prefix, treatment.fechaInicio.ifBlank { stringResource(R.string.tr_det_unrecorded) }) +
                    when {
                        isCompleted && treatment.completedDate.isNotBlank() ->
                            stringResource(R.string.tr_det_completed_suffix, DateTimeUtils.formatDateDisplay(treatment.completedDate)) +
                                if (treatment.completedTime.isNotBlank()) " (${treatment.completedTime})" else ""
                        treatment.estado == "Finalizado" && treatment.fechaFin.isNotBlank() ->
                            stringResource(R.string.tr_det_end_suffix, treatment.fechaFin)
                        treatment.fechaFin.isNotBlank() ->
                            stringResource(R.string.tr_det_planned_end_suffix, treatment.fechaFin)
                        else -> ""
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (treatment.patientName.isNotBlank() || treatment.patientId.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isLinked = treatment.patientId.isNotBlank()
                    Icon(
                        imageVector = if (isLinked) Icons.Default.VerifiedUser else Icons.Default.Person,
                        contentDescription = null,
                        tint = if (isLinked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isLinked) {
                            stringResource(R.string.tr_det_patient_linked, treatment.patientName)
                        } else {
                            stringResource(R.string.tr_det_patient_manual, treatment.patientName)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isLinked) FontWeight.Medium else FontWeight.Normal,
                        color = if (isLinked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (canOpenPatientProfile) {
                        TextButton(
                            onClick = onOpenPatientProfile,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(stringResource(R.string.tr_det_view_profile), style = MaterialTheme.typography.labelMedium)
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(8.dp))
            TreatmentProgressBarBlock(
                treatment = treatment,
                progress = progress,
                compact = false,
                onShowCompletionSummary = if (isCompleted) onShowCompletionSummary else null
            )
            if (treatment.estado == "Suspendido") {
                val until = if (treatment.suspendedIndefinite) stringResource(R.string.tr_det_indefinite)
                else treatment.suspendedUntil.ifBlank { stringResource(R.string.tr_det_no_date) }
                Text(
                    stringResource(R.string.tr_det_suspended_line, treatment.suspendedFrom.ifBlank { stringResource(R.string.tr_det_no_date) }, until),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
                val planned = TreatmentTimeCalculator.parseDate(treatment.suspendedUntil)
                val resumeDue = !treatment.suspendedIndefinite && planned != null &&
                    !planned.isAfter(today)
                if (resumeDue) {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
                    ) {
                        Text(
                            stringResource(R.string.tr_det_resume_due_warning),
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            if (treatment.finalizationReason.isNotBlank()) {
                Text(
                    stringResource(R.string.tr_det_finalization_reason, treatment.finalizationReason),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (canManage) {
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (treatment.estado) {
                        "Activo" -> {
                            OutlinedButton(onClick = onSuspend, shape = RoundedCornerShape(10.dp)) {
                                Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.tr_det_action_suspend))
                            }
                            Button(
                                onClick = onFinalize,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.tr_det_action_finalize))
                            }
                        }
                        "Suspendido" -> {
                            Button(onClick = onReactivate, shape = RoundedCornerShape(10.dp)) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.tr_det_action_reactivate))
                            }
                            OutlinedButton(
                                onClick = onFinalize,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.tr_det_action_finalize))
                            }
                        }
                        "Finalizado", "Completado" -> {
                            OutlinedButton(onClick = onReopen, shape = RoundedCornerShape(10.dp)) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.tr_det_action_reopen_owner))
                            }
                        }
                    }
                    ContextualHelpIcon(
                        topic = HelpTopic.TREATMENT_ARCHIVE_ACTION,
                        size = ContextualHelpSize.INLINE
                    )
                }
                if (treatment.familyId.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onUnlink,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.tr_det_action_unlink_family))
                    }
                }
            } else {
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.tr_det_owner_only_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (canExportTreatment) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onExportTreatment,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    ActionButtonLabel(stringResource(R.string.tr_list_export_btn), Icons.Default.FileDownload)
                }
            }
        }
    }
}

@Composable
private fun MedicationsTab(
    medications: List<TreatmentMedication>,
    cantidades: Map<String, Double>,
    canEdit: Boolean,
    onEdit: (String) -> Unit,
    onConfigureDosing: (String) -> Unit = {},
    onInspectMedication: (String) -> Unit = {},
    onDelete: (String) -> Unit
) {
    if (medications.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.tr_det_no_meds),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(medications, key = { it.medicationId }) { med ->
                val cantidad = cantidades[med.medicationId] ?: med.stockActual
                val cantStr = if (cantidad % 1.0 == 0.0) cantidad.toInt().toString() else cantidad.toString()
                val minStr = if (med.stockMinimo % 1.0 == 0.0) med.stockMinimo.toInt().toString() else med.stockMinimo.toString()
                val lowStock = cantidad <= med.stockMinimo && cantidad > 0
                val outOfStock = cantidad <= 0

                Card(
                    onClick = { if (canEdit) onEdit(med.medicationId) else onInspectMedication(med.medicationId) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            outOfStock -> MaterialTheme.colorScheme.errorContainer
                            lowStock -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.surface
                        },
                        contentColor = when {
                            outOfStock -> MaterialTheme.colorScheme.onErrorContainer
                            lowStock -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onInspectMedication(med.medicationId) }
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                MedicationTypeIcon(
                                    tipo = med.tipo,
                                    size = 28.dp,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onInspectMedication(med.medicationId) }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        med.nombre,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = stringResource(R.string.tr_det_med_details_desc),
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                                    )
                                }
                                Text(
                                    med.tipo.replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (canEdit) {
                                IconButton(onClick = { onDelete(med.medicationId) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.tr_det_stock_line, cantStr, med.stockInicial.toString(), minStr),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (outOfStock) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (med.dosis > 0) {
                            Text(
                                stringResource(R.string.tr_det_dose_freq_line, med.dosis.toString(), med.frecuencia.ifBlank { "N/A" }),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (canEdit) {
                            TextButton(
                                onClick = { onConfigureDosing(med.medicationId) },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                            ) {
                                ActionButtonLabel(
                                    text = stringResource(R.string.tr_det_configure_dosing),
                                    icon = Icons.Default.EditNote,
                                    iconSize = 16.dp,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoricalLogsTab(
    date: String,
    logs: List<MedicationLog>,
    medicationNames: Map<String, String>,
    medicationTypes: Map<String, String> = emptyMap(),
    userNames: Map<String, String> = emptyMap(),
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            IconButton(onClick = onPreviousDay, modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)) {
                Icon(MedIcons.Previous, contentDescription = stringResource(R.string.tr_det_prev_day))
            }
            Spacer(Modifier.width(8.dp))
            Icon(MedIcons.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(4.dp))
            Text(
                DateTimeUtils.formatDateDisplay(date),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = onNextDay, modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)) {
                Icon(MedIcons.Next, contentDescription = stringResource(R.string.tr_det_next_day))
            }
        }

        if (logs.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.HourglassEmpty,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.tr_det_no_logs_date),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(logs, key = { it.logId }) { log ->
                    val isTaken = log.estado == "tomado"
                    val isOutOfSchedule = isTaken && log.fueraDeHorario
                    val isMissed = log.estado == "olvidado"
                    val isAutoMissed = isMissed && com.feliz.medfamilia.util.DoseAutoClosurePolicy.isAutoMissed(log)
                    val semantic = MedTheme.colors
                    val (badgeBg, badgeFg, statusText, statusIcon) = when {
                        isOutOfSchedule -> listOf(semantic.warningContainer, semantic.onWarningContainer, stringResource(R.string.tr_det_taken_off_schedule), Icons.Default.Schedule)
                        isTaken -> listOf(semantic.successContainer, semantic.onSuccessContainer, stringResource(R.string.status_taken), Icons.Default.CheckCircle)
                        isAutoMissed -> listOf(semantic.warningContainer, semantic.onWarningContainer, stringResource(R.string.mdet_missed_auto), Icons.Default.Schedule)
                        isMissed -> listOf(semantic.dangerContainer, semantic.onDangerContainer, stringResource(R.string.mdet_missed_manual), Icons.Default.Warning)
                        else -> listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, stringResource(R.string.status_pending), Icons.Default.HourglassEmpty)
                    }
                    val shortDate = if (log.fecha.isNotBlank()) DateTimeUtils.formatShortDateDisplay(log.fecha) else ""

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isOutOfSchedule) semantic.warningContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(0.8.dp, (badgeFg as Color).copy(alpha = 0.28f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            // 1. Etiqueta de estado arriba
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeBg as Color
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = statusIcon as androidx.compose.ui.graphics.vector.ImageVector,
                                        contentDescription = null,
                                        tint = badgeFg,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = statusText as String,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeFg,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val medTipo = medicationTypes[log.medicationId]
                                if (!medTipo.isNullOrBlank()) {
                                    MedicationTypeIcon(
                                        tipo = medTipo,
                                        size = 20.dp,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = com.feliz.medfamilia.util.MedicationDisplay.name(
                                        log.medicationName,
                                        medicationNames[log.medicationId]
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // 2. Programado y Tomado en líneas separadas
                            if (log.horaProgramada.isNotBlank()) {
                                val progTime = DateTimeUtils.formatTimeForDisplay(log.horaProgramada)
                                Text(
                                    text = if (shortDate.isNotBlank()) stringResource(R.string.tr_det_scheduled_dt, shortDate, progTime) else stringResource(R.string.tr_det_scheduled_t, progTime),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!log.horaReal.isNullOrBlank()) {
                                val realTime = DateTimeUtils.formatTimeForDisplay(log.horaReal)
                                val realLabel = if (isTaken) stringResource(R.string.status_taken) else stringResource(R.string.tr_det_recorded_label)
                                Text(
                                    text = if (shortDate.isNotBlank()) "$realLabel: $shortDate, $realTime" else "$realLabel: $realTime",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            // 3. Motivo y responsable al final
                            val reasonText = log.razon?.takeIf { it.isNotBlank() }
                                ?: if (isAutoMissed) com.feliz.medfamilia.util.DoseAutoClosurePolicy.REASON_AUTO_NOT_RECORDED else null
                            if (!reasonText.isNullOrBlank()) {
                                Text(
                                    text = stringResource(R.string.tr_det_reason_label, reasonText),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isAutoMissed) {
                                Text(
                                    text = stringResource(R.string.tr_det_missed_auto_actor),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                val adminBy = userNames[log.userId]
                                if (!adminBy.isNullOrBlank()) {
                                    Text(
                                        text = stringResource(R.string.tr_det_responsible_label, adminBy),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryTab(
    movements: List<StockMovement>,
    medicationTypes: Map<String, String> = emptyMap()
) {
    if (movements.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.tr_det_no_history),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        val sorted = remember(movements) {
            com.feliz.medfamilia.util.StockMovementPolicy.sortNewestFirst(movements)
        }
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(sorted, key = { it.movementId }) { mov ->
                val category = com.feliz.medfamilia.util.StockMovementPolicy.resolveCategory(mov)
                val movSemantic = MedTheme.colors
                val accentColor = when (category) {
                    com.feliz.medfamilia.util.StockMovementCategory.ENTRADA -> movSemantic.success
                    com.feliz.medfamilia.util.StockMovementCategory.SALIDA -> movSemantic.warning
                    com.feliz.medfamilia.util.StockMovementCategory.ELIMINACION -> movSemantic.danger
                }
                val actionLabel = com.feliz.medfamilia.util.StockMovementPolicy.actionDisplayTitle(mov)
                val cantidadStr = com.feliz.medfamilia.util.StockMovementPolicy.formatQuantityDelta(mov)

                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.size(10.dp),
                                shape = CircleShape,
                                color = accentColor
                            ) {}
                            val movTipo = medicationTypes[mov.medicationId]
                            if (!movTipo.isNullOrBlank()) {
                                Spacer(Modifier.width(8.dp))
                                MedicationTypeIcon(
                                    tipo = movTipo,
                                    size = 22.dp,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    mov.medicationName.ifBlank { stringResource(R.string.dosing_med_default) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "$actionLabel · ${category.label}" + if (cantidadStr != "0") " · $cantidadStr" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accentColor,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                com.feliz.medfamilia.util.StockMovementPolicy.formatDateTimeLabel(mov),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (mov.estadoAnterior.isNotBlank() || mov.estadoNuevo.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.tr_det_stock_pair, mov.estadoAnterior.ifBlank { "—" }, mov.estadoNuevo.ifBlank { "—" }),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (mov.observaciones.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                mov.observaciones,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (mov.usuarioResponsable.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            val actorPrefix = if (mov.accion in setOf("consumo", "reversion", "no_tomado")) {
                                stringResource(R.string.tr_det_administered_by)
                            } else {
                                stringResource(R.string.common_user)
                            }
                            Text(
                                "$actorPrefix: ${mov.usuarioResponsable}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun isValidIsoDate(value: String): Boolean {
    return try {
        LocalDate.parse(value.trim())
        true
    } catch (_: Exception) {
        false
    }
}
