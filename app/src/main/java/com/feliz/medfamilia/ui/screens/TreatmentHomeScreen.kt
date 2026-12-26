package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import android.util.Log
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.ui.components.ConfirmRevertDialog
import com.feliz.medfamilia.ui.components.MedicationDetailModal
import com.feliz.medfamilia.ui.components.TreatmentCompletedDialog
import com.feliz.medfamilia.ui.components.TreatmentProgressBarBlock
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModel
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModelFactory
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.MedicationDetailFormatter
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TreatmentProgressCalculator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreatmentHomeScreen(
    treatmentId: String,
    onBack: () -> Unit,
    viewModel: TreatmentViewModel = viewModel(factory = TreatmentViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    var revertTarget by remember { mutableStateOf<MedicationLog?>(null) }
    var inspectTargetLog by remember { mutableStateOf<MedicationLog?>(null) }
    var manualCompletionSummary by remember { mutableStateOf<Treatment?>(null) }

    val detailTarget = inspectTargetLog
    if (detailTarget != null) {
        val repo = remember { com.feliz.medfamilia.data.repository.FirebaseRepository() }
        val trFamilyId = uiState.currentTreatment?.familyId ?: detailTarget.familyId
        var historyBundle by remember(detailTarget.medicationId, treatmentId, trFamilyId) {
            mutableStateOf<com.feliz.medfamilia.util.MedicationQuickHistoryBundle?>(null)
        }
        var historyLoading by remember(detailTarget.medicationId, treatmentId, trFamilyId) {
            mutableStateOf(true)
        }
        LaunchedEffect(detailTarget.medicationId, treatmentId, trFamilyId) {
            historyLoading = true
            historyBundle = com.feliz.medfamilia.util.MedicationDetailLoader.loadTreatmentMedicationHistory(
                repository = repo,
                treatmentId = treatmentId,
                familyId = trFamilyId,
                medicationId = detailTarget.medicationId,
                permsMap = uiState.familyPermissionsMap
            )
            historyLoading = false
        }
        val medObj = uiState.medications.find { it.medicationId == detailTarget.medicationId }
            ?: historyBundle?.archivedTreatmentMedication
        val canViewHist = historyBundle?.canViewHistory ?: com.feliz.medfamilia.util.ExportPermissionGuard
            .canViewFamilyHistoryLogs(trFamilyId, uiState.familyPermissionsMap)
        val mergedNames = remember(uiState.userNames, historyBundle?.userNames) {
            uiState.userNames + historyBundle?.userNames.orEmpty()
        }
        val detailInvAccessible = uiState.medicationInventoryAccessible[detailTarget.medicationId] != false
        val medInfo = MedicationDetailFormatter.fromTreatmentMedication(
            medicationId = detailTarget.medicationId,
            treatment = uiState.currentTreatment,
            medication = medObj,
            schedules = uiState.medicationSchedules[detailTarget.medicationId].orEmpty(),
            plans = uiState.administrationPlans[detailTarget.medicationId].orEmpty(),
            progress = uiState.currentProgress,
            log = detailTarget,
            fallbackName = uiState.medicationNames[detailTarget.medicationId],
            fallbackTipo = uiState.medicationTipos[detailTarget.medicationId],
            fallbackDoseAmount = uiState.medicationDoseAmounts[detailTarget.medicationId],
            fallbackStock = if (detailInvAccessible) uiState.medicationCantidades[detailTarget.medicationId] else null,
            inventoryPrivate = !detailInvAccessible,
            historyLogs = historyBundle?.historyLogs.orEmpty(),
            administrationLogs = historyBundle?.administrationLogs.orEmpty(),
            stockMovements = historyBundle?.stockMovements.orEmpty(),
            userNames = mergedNames,
            canViewHistory = canViewHist,
            isHistoryLoading = historyLoading
        )
        MedicationDetailModal(
            info = medInfo,
            onDismiss = { inspectTargetLog = null }
        )
    }

    val completionTarget = uiState.completedTreatmentEvent ?: manualCompletionSummary
    if (completionTarget != null) {
        TreatmentCompletedDialog(
            treatment = completionTarget,
            progress = uiState.currentProgress,
            onDismiss = {
                manualCompletionSummary = null
                viewModel.dismissCompletionCelebration()
            }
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

    if (revertTarget != null) {
        val log = revertTarget!!
        val medName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, uiState.medicationNames[log.medicationId])
        ConfirmRevertDialog(
            log = log,
            patientName = uiState.currentTreatment?.patientName.orEmpty(),
            medicationName = medName,
            responsibleUserName = uiState.userNames[log.userId].orEmpty(),
            onConfirm = { reason ->
                revertTarget = null
                SoundManager.playUndo(context)
                viewModel.undoMark(log, treatmentId, reason)
            },
            onDismiss = { revertTarget = null }
        )
    }

    LaunchedEffect(treatmentId) {
        Log.d("TreatmentHome", "LaunchedEffect: loadTreatment $treatmentId")
        viewModel.loadTreatment(treatmentId)
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    title = {
                        Column {
                            Text(
                                uiState.currentTreatment?.nombre ?: stringResource(R.string.tr_home_default_title),
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            Text(
                                DateTimeUtils.getTodayString(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        ContextualHelpIcon(topic = HelpTopic.TREATMENT_DETAIL)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            containerColor = Color.Transparent
        ) { padding ->
            when {
                uiState.isLoading -> {
                    Log.d("TreatmentHomeRender", "branch=loading isLoading=${uiState.isLoading} logs=${uiState.logs.size} currentTreatment=${uiState.currentTreatment?.treatmentId}")
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.logs.isEmpty() -> {
                    Log.d("TreatmentHomeRender", "branch=empty logs=${uiState.logs.size} isLoading=${uiState.isLoading}")
                    val t = uiState.currentTreatment
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (t != null) {
                            val progress = uiState.currentProgress
                                ?: TreatmentProgressCalculator.calculate(treatment = t, medications = uiState.medications)
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.tr_home_tracking_title),
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(1.dp, MedTheme.colors.cardBorder)
                                ) {
                                    TreatmentProgressBarBlock(
                                        treatment = t,
                                        progress = progress,
                                        compact = false,
                                        onShowCompletionSummary = if (t.estado.equals("Completado", ignoreCase = true)) {
                                            { manualCompletionSummary = t }
                                        } else null,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val isCompleted = t?.estado.equals("Completado", ignoreCase = true)
                                Text(
                                    text = if (isCompleted) stringResource(R.string.tr_home_completed_title) else stringResource(R.string.tr_home_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (isCompleted) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isCompleted) MedTheme.colors.success else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (isCompleted) stringResource(R.string.tr_home_completed_sub)
                                    else stringResource(R.string.tr_home_empty_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                else -> {
                    Log.d("TreatmentHomeRender", "branch=content logs=${uiState.logs.size} meds=${uiState.medications.size} currentTreatment=${uiState.currentTreatment?.treatmentId}")
                    val currentTreatment = uiState.currentTreatment
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (currentTreatment != null) {
                            item {
                                val progress = uiState.currentProgress
                                    ?: TreatmentProgressCalculator.calculate(
                                        treatment = currentTreatment,
                                        medications = uiState.medications,
                                        logs = uiState.logs
                                    )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Seguimiento del tratamiento",
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surface
                                        ),
                                        border = BorderStroke(1.dp, MedTheme.colors.cardBorder)
                                    ) {
                                        TreatmentProgressBarBlock(
                                            treatment = currentTreatment,
                                            progress = progress,
                                            compact = false,
                                            onShowCompletionSummary = if (currentTreatment.estado.equals("Completado", ignoreCase = true)) {
                                                { manualCompletionSummary = currentTreatment }
                                            } else null,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (uiState.offlineDoseActions.isNotEmpty()) {
                            item(key = "tr_home_offline_queue") {
                                com.feliz.medfamilia.ui.components.OfflineDoseQueueBanner(
                                    actions = uiState.offlineDoseActions,
                                    onRetry = { viewModel.retryOfflineAction(it) },
                                    onDismiss = { viewModel.dismissOfflineAction(it) }
                                )
                            }
                        }
                        item {
                            val uniqueTodayMedNames = remember(uiState.logs, uiState.medicationNames) {
                                uiState.logs
                                    .distinctBy { log ->
                                        log.medicationId.ifBlank {
                                            com.feliz.medfamilia.util.MedicationDisplay
                                                .name(log.medicationName, uiState.medicationNames[log.medicationId])
                                                .lowercase()
                                        }
                                    }
                                    .map { log ->
                                        com.feliz.medfamilia.util.MedicationDisplay
                                            .name(log.medicationName, uiState.medicationNames[log.medicationId])
                                    }
                                    .filter { it.isNotBlank() }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(stringResource(R.string.home_section_today_meds), style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        DateTimeUtils.getTodayString(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (uniqueTodayMedNames.isNotEmpty()) {
                                    val medCount = uniqueTodayMedNames.size
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = MedIcons.Medication,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = pluralStringResource(R.plurals.tr_home_scheduled_meds, medCount, medCount),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            Text(
                                                text = uniqueTodayMedNames.joinToString(" · "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        items(uiState.logs, key = { it.logId }) { log ->
                            val invAccessible = uiState.medicationInventoryAccessible[log.medicationId] != false
                            val stockCantidad = if (invAccessible) (uiState.medicationCantidades[log.medicationId] ?: 0.0) else 0.0
                            val tipo = uiState.medicationTipos[log.medicationId] ?: ""
                            val famCtx = if (log.familyId.isNotBlank()) uiState.familyPermissionsMap[log.familyId] else null
                            val allowTaken = famCtx == null || famCtx.isPrimaryAdmin || famCtx.permissions.medMarkTaken
                            val allowNotTaken = famCtx == null || famCtx.isPrimaryAdmin || famCtx.permissions.medMarkNotTaken
                            val allowRevert = famCtx == null || famCtx.isPrimaryAdmin || (famCtx.permissions.medRevertAdministration || famCtx.permissions.treatEditCompliance)
                            MedicationCard(
                                log = log,
                                medicationName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, uiState.medicationNames[log.medicationId]),
                                medicationDose = uiState.medicationDoseAmounts[log.medicationId]?.let {
                                    val s = if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
                                    "$s $tipo"
                                } ?: "",
                                medicationTipo = tipo,
                                stockDisponible = if (invAccessible) stockCantidad > 0.0 else true,
                                stockCantidad = stockCantidad,
                                markedByName = uiState.userNames[log.userId],
                                inventoryPrivate = !invAccessible,
                                canMarkTaken = allowTaken,
                                canMarkNotTaken = allowNotTaken,
                                canRevert = allowRevert,
                                offlineStatus = uiState.offlineDoseActions.lastOrNull { it.logId == log.logId }?.status,
                                onMarkTaken = { customHora, reason ->
                                    if (invAccessible) SoundManager.playTaken(context)
                                    viewModel.markAsTaken(log, treatmentId, customHora, reason)
                                },
                                onMarkRazon = { razon -> SoundManager.playNotTaken(context); viewModel.markRazon(log, razon, treatmentId) },
                                onUndo = { revertTarget = log },
                                onInspectMedication = { SoundManager.playClick(context); inspectTargetLog = log }
                            )
                        }
                    }
                }
            }

            uiState.error?.let {
                Snackbar(Modifier.padding(16.dp), shape = RoundedCornerShape(12.dp)) { Text(it) }
            }
        }
    }
}
