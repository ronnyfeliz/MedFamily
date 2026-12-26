package com.feliz.medfamilia.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.*
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedMessageBanner
import com.feliz.medfamilia.ui.components.help.ContextualHelpHeaderRow
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.ui.viewmodel.TherapyUiState
import com.feliz.medfamilia.ui.viewmodel.TherapyViewModel
import com.feliz.medfamilia.ui.viewmodel.TherapyViewModelFactory
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.ExportFormat
import com.feliz.medfamilia.util.ReportPeriodCalculator
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TherapyEngine
import com.feliz.medfamilia.util.TherapyFinancialSummary
import com.feliz.medfamilia.util.TherapyProgressSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

private val DetailTabResIds = listOf(
    R.string.th_det_tab_summary,
    R.string.th_det_tab_info,
    R.string.th_det_tab_calendar,
    R.string.th_det_tab_sessions,
    R.string.th_det_tab_progress,
    R.string.th_det_tab_prof,
    R.string.th_det_tab_costs,
    R.string.th_det_tab_obs,
    R.string.th_cal_tab_history,
    R.string.th_det_tab_reports
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TherapyDetailScreen(
    therapyId: String,
    onBack: () -> Unit,
    onEditTherapy: (String) -> Unit,
    onOpenFullReportCenter: () -> Unit,
    viewModel: TherapyViewModel = viewModel(factory = TherapyViewModelFactory(LocalContext.current))
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(therapyId) {
        viewModel.loadTherapyDetail(therapyId)
    }

    var activeTab by remember { mutableIntStateOf(0) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showStatusMenu by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }

    // Modal state for session actions
    var markCompletedTarget by remember { mutableStateOf<TherapySession?>(null) }
    var markNotCompletedTarget by remember { mutableStateOf<TherapySession?>(null) }
    var revertTarget by remember { mutableStateOf<TherapySession?>(null) }
    var editScheduleTarget by remember { mutableStateOf<TherapySession?>(null) }
    var editNotesTarget by remember { mutableStateOf<TherapySession?>(null) }
    var showPaymentDialog by remember { mutableStateOf(false) }

    val therapy = uiState.currentTherapy
    val sessions = uiState.currentSessions
    val payments = uiState.currentPayments
    val reversions = uiState.currentReversions
    val progress = uiState.currentProgress
    val financials = uiState.currentFinancials

    // Celebration modal upon 100% completion
    uiState.completedTherapyCelebration?.let { finished ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissCompletionCelebration() },
            shape = RoundedCornerShape(22.dp),
            icon = {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = TherapySuccessGreen,
                    modifier = Modifier.size(48.dp)
                )
            },
            title = {
                Text(stringResource(R.string.th_det_celebration_title), fontWeight = FontWeight.Bold, color = TherapySuccessGreen)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.th_det_celebration_body, finished.nombre),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(stringResource(R.string.th_list_meta_patient, finished.patientName), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(
                            R.string.th_det_celebration_sessions,
                            progress?.completedCount ?: finished.totalSessionsPlanned,
                            progress?.plannedTotal ?: finished.totalSessionsPlanned
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (finished.actualEndDate.isNotBlank()) {
                        Text(stringResource(R.string.th_det_celebration_end_date, DateTimeUtils.formatDateDisplay(finished.actualEndDate)), style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.dismissCompletionCelebration() },
                    colors = therapySuccessButtonColors()
                ) { ActionButtonLabel(stringResource(R.string.action_accept), Icons.Default.Check) }
            }
        )
    }

    // Archive / Soft delete dialog
    if (therapy != null) {
        ConfirmDestructiveDialog(
            visible = showDeleteConfirm,
            title = stringResource(R.string.th_det_archive_title),
            message = stringResource(R.string.th_det_archive_msg),
            itemDescription = stringResource(R.string.th_det_archive_item, therapy.nombre, therapy.patientName),
            consequences = stringResource(R.string.th_det_archive_consequences),
            confirmLabel = stringResource(R.string.th_det_archive_confirm),
            helpTopic = HelpTopic.THERAPY_ARCHIVE_ACTION,
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteTherapy(therapy.therapyId, reason = context.getString(R.string.th_det_archive_reason)) {
                    onBack()
                }
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    // Session Action Modals
    markCompletedTarget?.let { s ->
        MarkSessionCompletedDialog(
            session = s,
            onDismiss = { markCompletedTarget = null },
            onConfirm = { dur, acts, obs, evo, rec, inc, objs, nextActs ->
                viewModel.markSessionAttendance(
                    sessionId = s.sessionId,
                    targetStatus = TherapySessionStatus.COMPLETED,
                    actualDurationMinutes = dur,
                    activitiesPerformed = acts,
                    therapistObservations = obs,
                    evolutionObserved = evo,
                    recommendations = rec,
                    incidents = inc,
                    objectivesWorked = objs,
                    nextActivities = nextActs
                )
                markCompletedTarget = null
            }
        )
    }

    markNotCompletedTarget?.let { s ->
        MarkSessionNotCompletedDialog(
            session = s,
            onDismiss = { markNotCompletedTarget = null },
            onConfirm = { reason, notes ->
                viewModel.markSessionAttendance(
                    sessionId = s.sessionId,
                    targetStatus = TherapySessionStatus.NOT_COMPLETED,
                    notCompletedReason = reason,
                    notCompletedNotes = notes
                )
                markNotCompletedTarget = null
            }
        )
    }

    revertTarget?.let { s ->
        RevertSessionConfirmDialog(
            session = s,
            therapy = therapy,
            onDismiss = { revertTarget = null },
            onConfirm = { reason ->
                viewModel.revertSession(s.sessionId, reason)
                revertTarget = null
            }
        )
    }

    editScheduleTarget?.let { s ->
        TherapySessionScheduleDialog(
            session = s,
            onDismiss = { editScheduleTarget = null },
            onSave = { updated ->
                viewModel.saveIndividualSession(updated, notifyChange = true)
                editScheduleTarget = null
            }
        )
    }

    editNotesTarget?.let { s ->
        EditSessionNotesDialog(
            session = s,
            onDismiss = { editNotesTarget = null },
            onSave = { updated ->
                viewModel.updateSessionClinicalNotes(updated)
                editNotesTarget = null
            }
        )
    }

    if (showPaymentDialog && therapy != null) {
        RegisterTherapyPaymentDialog(
            therapy = therapy,
            sessions = sessions,
            defaultPayerName = uiState.currentUserName,
            onDismiss = { showPaymentDialog = false },
            onSave = { payment ->
                viewModel.registerPayment(payment)
                showPaymentDialog = false
            }
        )
    }

    if (showShareDialog && therapy != null) {
        ShareTherapyFamilyDialog(
            therapy = therapy,
            families = uiState.families,
            onDismiss = { showShareDialog = false },
            onShare = { targetFam, note ->
                viewModel.shareTherapyWithFamily(therapy.therapyId, targetFam, note)
                showShareDialog = false
            }
        )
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
                                therapy?.nombre ?: stringResource(R.string.th_det_title_default),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (therapy != null) {
                                Text(
                                    stringResource(R.string.th_det_subtitle_fmt, therapy.patientName),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TherapyAccentTeal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        if (therapy != null && uiState.canEdit(therapy)) {
                            Box {
                                IconButton(onClick = { showStatusMenu = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.th_det_menu_desc))
                                }
                                DropdownMenu(expanded = showStatusMenu, onDismissRequest = { showStatusMenu = false }) {
                                    TherapyStatus.entries.forEach { st ->
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.th_det_mark_as, stringResource(therapyStatusLabelRes(st)))) },
                                            onClick = {
                                                showStatusMenu = false
                                                viewModel.changeTherapyStatus(therapy.therapyId, st)
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.th_form_edit_title)) },
                                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                        onClick = {
                                            showStatusMenu = false
                                            onEditTherapy(therapy.therapyId)
                                        }
                                    )
                                    if (uiState.families.size > 1) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.th_det_share_other_fam)) },
                                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                            onClick = {
                                                showStatusMenu = false
                                                showShareDialog = true
                                            }
                                        )
                                    }
                                    if (uiState.canDelete(therapy)) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.th_det_archive_confirm), color = TherapyDangerRed) },
                                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = TherapyDangerRed) },
                                            onClick = {
                                                showStatusMenu = false
                                                showDeleteConfirm = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        ContextualHelpIcon(topic = HelpTopic.THERAPY_DETAIL)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            containerColor = Color.Transparent
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                uiState.statusMessage?.let { msg ->
                    MedMessageBanner(
                        message = msg,
                        tone = MedBadgeTone.SUCCESS,
                        onDismiss = { viewModel.clearMessages() },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                uiState.errorMessage?.let { err ->
                    MedMessageBanner(
                        message = err,
                        tone = MedBadgeTone.DANGER,
                        onDismiss = { viewModel.clearMessages() },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                if (uiState.isLoading || therapy == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (uiState.isLoading) CircularProgressIndicator(color = TherapyAccentTeal)
                        else Text(stringResource(R.string.th_det_not_found))
                    }
                } else {
                    ScrollableTabRow(selectedTabIndex = activeTab, edgePadding = 8.dp) {
                        DetailTabResIds.forEachIndexed { idx, titleRes ->
                            Tab(
                                selected = activeTab == idx,
                                onClick = { activeTab = idx },
                                text = { Text(stringResource(titleRes), maxLines = 1) }
                            )
                        }
                    }

                    when (activeTab) {
                        0 -> SummaryTab(
                            therapy = therapy,
                            progress = progress,
                            financials = financials,
                            uiState = uiState,
                            onMarkCompleted = { markCompletedTarget = it },
                            onGoSessions = { activeTab = 3 },
                            onGoPayments = { activeTab = 6 },
                            onGoReports = { activeTab = 9 }
                        )
                        1 -> GeneralInfoTab(
                            therapy = therapy,
                            uiState = uiState,
                            onEdit = { onEditTherapy(therapy.therapyId) },
                            onOpenShare = { showShareDialog = true }
                        )
                        2 -> ScheduleCalendarTab(
                            therapy = therapy,
                            sessions = sessions,
                            canSchedule = uiState.canSchedule(therapy),
                            onEditSession = { editScheduleTarget = it },
                            onGenerateMore = { viewModel.generateMoreUnlimitedSessions(therapy.therapyId, 12) }
                        )
                        3 -> SessionsTab(
                            therapy = therapy,
                            sessions = sessions,
                            uiState = uiState,
                            onMarkCompleted = { markCompletedTarget = it },
                            onMarkNotCompleted = { markNotCompletedTarget = it },
                            onCancelSession = { s ->
                                viewModel.markSessionAttendance(
                                    sessionId = s.sessionId,
                                    targetStatus = TherapySessionStatus.CANCELLED,
                                    notCompletedReason = context.getString(R.string.th_det_cancel_reason_default)
                                )
                            },
                            onRevertSession = { revertTarget = it },
                            onEditSchedule = { editScheduleTarget = it },
                            onEditNotes = { editNotesTarget = it }
                        )
                        4 -> ProgressTab(therapy = therapy, sessions = sessions, progress = progress)
                        5 -> ProfessionalLocationTab(therapy = therapy)
                        6 -> CostsPaymentsTab(
                            therapy = therapy,
                            payments = payments,
                            financials = financials,
                            uiState = uiState,
                            onOpenRegisterPayment = { showPaymentDialog = true }
                        )
                        7 -> ClinicalObservationsTab(
                            sessions = sessions,
                            canEditNotes = uiState.canMarkCompleted(therapy) || uiState.canEdit(therapy),
                            onEditNotes = { editNotesTarget = it }
                        )
                        8 -> HistoryAuditTab(sessions = sessions, reversions = reversions)
                        9 -> EmbeddedTherapyReportsTab(
                            therapy = therapy,
                            uiState = uiState,
                            onGenerate = { range, statusFilter ->
                                viewModel.generateTherapyReport(therapy.therapyId, range, statusFilter)
                            },
                            onExport = { fmt -> viewModel.exportTherapyReport(fmt) },
                            onShareWhatsApp = { fmt -> viewModel.shareTherapyReportWhatsApp(context, fmt) },
                            onShareTelegram = { fmt -> viewModel.shareTherapyReportTelegram(context, fmt) },
                            onShareSystem = { fmt -> viewModel.shareTherapyReportSystemChooser(context, fmt) },
                            onOpenFullCenter = onOpenFullReportCenter
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryTab(
    therapy: Therapy,
    progress: TherapyProgressSummary?,
    financials: TherapyFinancialSummary?,
    uiState: TherapyUiState,
    onMarkCompleted: (TherapySession) -> Unit,
    onGoSessions: () -> Unit,
    onGoPayments: () -> Unit,
    onGoReports: () -> Unit
) {
    val st = TherapyEngine.parseTherapyStatus(therapy.status)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, TherapyAccentTeal.copy(alpha = 0.25f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(therapy.therapyType, color = TherapyAccentTeal, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                        Text(stringResource(therapyStatusLabelRes(st)), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }
                    Text(therapy.nombre, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.th_list_meta_patient, therapy.patientName), style = MaterialTheme.typography.bodyMedium)
                    progress?.let { pr ->
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.th_det_current_compliance, pr.progressPercentLabel),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = TherapyAccentTeal,
                                maxLines = 1,
                                softWrap = false
                            )
                            LabelWithCounterBadge(
                                label = stringResource(R.string.th_det_active_ratio_prefix, pr.completedCount),
                                count = pr.plannedTotal,
                                tone = CounterBadgeTone.TEAL,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelSmall,
                                textColor = TherapyAccentTeal
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (pr.progressPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                            color = if (pr.hasReached100Percent) TherapySuccessGreen else TherapyAccentTeal,
                            modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(6.dp))
                        )
                    }
                }
            }
        }

        progress?.nextSession?.let { next ->
            item {
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.th_det_next_session_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(
                                R.string.th_det_session_num_line,
                                next.sessionNumber,
                                DateTimeUtils.formatDateDisplay(next.scheduledDate),
                                next.startTime,
                                next.endTime
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (next.locationSummary.isNotBlank()) {
                            Text(next.locationSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (uiState.canMarkCompleted(therapy)) {
                            Button(
                                onClick = { onMarkCompleted(next) },
                                colors = therapySuccessButtonColors(),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.th_det_mark_done_cta))
                            }
                        }
                    }
                }
            }
        }

        if (uiState.canViewCosts(therapy) && financials != null) {
            item {
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.th_det_econ_summary_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (financials.costMode == TherapyCostMode.FREE) {
                            Text(
                                stringResource(R.string.th_det_free_line, therapy.freeProvider.ifBlank { stringResource(R.string.th_det_no_cost) }),
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            Text(
                                stringResource(R.string.th_det_status_line, stringResource(therapyPaymentStatusLabelRes(financials.paymentStatus))),
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                stringResource(R.string.th_det_done_vs_paid, financials.realizedSessionsCount, financials.paidSessionsCount),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                stringResource(
                                    R.string.th_det_paid_pending_line,
                                    TherapyEngine.formatMoney(financials.currency, financials.totalPaid),
                                    TherapyEngine.formatMoney(financials.currency, financials.pendingTotalCost)
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (financials.realizedUnpaidCost > 0.0) {
                                Text(
                                    stringResource(
                                        R.string.th_det_realized_unpaid_warn,
                                        TherapyEngine.formatMoney(financials.currency, financials.realizedUnpaidCost)
                                    ),
                                    color = TherapyDangerRed,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        TextButton(onClick = onGoPayments) { ActionButtonLabel(stringResource(R.string.th_det_go_payments), Icons.Default.Payments, iconSize = 16.dp) }
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onGoSessions, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    ActionButtonLabel(stringResource(R.string.th_det_view_sessions), Icons.Default.EventRepeat, iconSize = 16.dp)
                }
                OutlinedButton(onClick = onGoReports, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    ActionButtonLabel(stringResource(R.string.th_det_tab_reports), Icons.Default.Assessment, iconSize = 16.dp)
                }
            }
        }
    }
}

@Composable
private fun GeneralInfoTab(
    therapy: Therapy,
    uiState: TherapyUiState,
    onEdit: () -> Unit,
    onOpenShare: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoRow(stringResource(R.string.th_det_info_name), therapy.nombre)
                    InfoRow(stringResource(R.string.th_det_info_type), therapy.therapyType)
                    InfoRow(stringResource(R.string.th_cal_patient_label), therapy.patientName)
                    InfoRow(stringResource(R.string.th_form_status_label), stringResource(therapyStatusLabelRes(TherapyEngine.parseTherapyStatus(therapy.status))))
                    InfoRow(stringResource(R.string.mhist_row_start), DateTimeUtils.formatDateDisplay(therapy.startDate))
                    if (therapy.estimatedEndDate.isNotBlank()) InfoRow(stringResource(R.string.th_det_info_est_end), DateTimeUtils.formatDateDisplay(therapy.estimatedEndDate))
                    if (therapy.actualEndDate.isNotBlank()) InfoRow(stringResource(R.string.th_det_info_actual_end), DateTimeUtils.formatDateDisplay(therapy.actualEndDate))
                    InfoRow(
                        stringResource(R.string.th_det_info_planned),
                        if (therapy.unlimitedSessions) stringResource(R.string.th_det_info_unlimited)
                        else stringResource(R.string.th_det_info_planned_fmt, therapy.totalSessionsPlanned, therapy.programDurationWeeks)
                    )
                    InfoRow(
                        stringResource(R.string.th_det_info_dur_acts),
                        stringResource(R.string.th_det_info_dur_acts_fmt, therapy.sessionDurationMinutes, therapy.activitiesPerSessionCount)
                    )
                    if (therapy.description.isNotBlank()) InfoRow(stringResource(R.string.th_det_info_desc), therapy.description)
                    if (therapy.objectives.isNotBlank()) InfoRow(stringResource(R.string.th_det_info_objectives), therapy.objectives)
                    if (therapy.sharedWithFamilyIds.isNotEmpty()) {
                        InfoRow(stringResource(R.string.th_det_info_shared_with), stringResource(R.string.th_det_info_shared_fmt, therapy.sharedWithFamilyIds.size))
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (uiState.canEdit(therapy)) {
                    Button(
                        onClick = onEdit,
                        colors = therapyAccentButtonColors(),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.th_form_edit_title))
                    }
                }
                if (uiState.families.size > 1 && uiState.canEdit(therapy)) {
                    OutlinedButton(
                        onClick = onOpenShare,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.th_det_share_family_btn))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleCalendarTab(
    therapy: Therapy,
    sessions: List<TherapySession>,
    canSchedule: Boolean,
    onEditSession: (TherapySession) -> Unit,
    onGenerateMore: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (therapy.unlimitedSessions && canSchedule) {
            item {
                OutlinedButton(
                    onClick = onGenerateMore,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.th_det_gen_more_12w))
                }
            }
        }
        items(sessions, key = { it.sessionId }) { s ->
            val st = TherapyEngine.parseSessionStatus(s.status)
            Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            stringResource(R.string.th_det_session_date_head, s.sessionNumber, DateTimeUtils.formatDateDisplay(s.scheduledDate)),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text("${s.startTime} - ${s.endTime} (${s.plannedDurationMinutes} min) · ${stringResource(therapySessionStatusLabelRes(st))}", style = MaterialTheme.typography.bodySmall)
                        if (s.customModified && s.originalDate.isNotBlank()) {
                            Text(
                                stringResource(R.string.th_det_custom_rescheduled, DateTimeUtils.formatDateDisplay(s.originalDate), s.originalStartTime),
                                style = MaterialTheme.typography.labelSmall,
                                color = TherapyAmber
                            )
                        }
                    }
                    if (canSchedule && st in setOf(TherapySessionStatus.PENDING, TherapySessionStatus.RESCHEDULED)) {
                        IconButton(onClick = { onEditSession(s) }) {
                            Icon(Icons.Default.EditCalendar, contentDescription = stringResource(R.string.th_cal_reschedule_btn), tint = TherapyAccentTeal)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionsTab(
    therapy: Therapy,
    sessions: List<TherapySession>,
    uiState: TherapyUiState,
    onMarkCompleted: (TherapySession) -> Unit,
    onMarkNotCompleted: (TherapySession) -> Unit,
    onCancelSession: (TherapySession) -> Unit,
    onRevertSession: (TherapySession) -> Unit,
    onEditSchedule: (TherapySession) -> Unit,
    onEditNotes: (TherapySession) -> Unit
) {
    var statusFilter by remember { mutableStateOf("ALL") }
    val filtered = remember(sessions, statusFilter) {
        if (statusFilter == "ALL") sessions else sessions.filter {
            TherapyEngine.parseSessionStatus(it.status).name == statusFilter
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "ALL" to stringResource(R.string.th_list_filter_all),
                TherapySessionStatus.PENDING.name to stringResource(R.string.th_det_filter_pending),
                TherapySessionStatus.COMPLETED.name to stringResource(R.string.th_det_filter_completed),
                TherapySessionStatus.NOT_COMPLETED.name to stringResource(R.string.th_det_filter_not_completed),
                TherapySessionStatus.CANCELLED.name to stringResource(R.string.th_det_filter_cancelled)
            ).forEach { (k, lbl) ->
                FilterChip(
                    selected = statusFilter == k,
                    onClick = { statusFilter = k },
                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filtered, key = { it.sessionId }) { s ->
                val st = TherapyEngine.parseSessionStatus(s.status)
                val stColor = when (st) {
                    TherapySessionStatus.COMPLETED -> TherapySuccessGreen
                    TherapySessionStatus.NOT_COMPLETED -> TherapyDangerRed
                    TherapySessionStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
                    TherapySessionStatus.RESCHEDULED -> TherapyAmber
                    TherapySessionStatus.PENDING -> TherapyAccentTeal
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, stColor.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.th_det_session_date_head, s.sessionNumber, DateTimeUtils.formatDateDisplay(s.scheduledDate)),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(shape = RoundedCornerShape(6.dp), color = stColor.copy(alpha = 0.14f)) {
                                Text(stringResource(therapySessionStatusLabelRes(st)), color = stColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }
                        Text(stringResource(R.string.th_det_sess_schedule_line, s.startTime, s.endTime, s.plannedDurationMinutes), style = MaterialTheme.typography.bodySmall)
                        if (s.recordedByName.isNotBlank()) {
                            Text(
                                stringResource(R.string.th_det_recorded_by_line, s.recordedByName, DateTimeUtils.formatDateDisplay(s.completedDate), s.completedTime),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (s.notCompletedReason.isNotBlank()) {
                            Text(stringResource(R.string.th_det_not_done_reason, s.notCompletedReason), style = MaterialTheme.typography.bodySmall, color = TherapyDangerRed)
                        }
                        if (s.evolutionObserved.isNotBlank()) {
                            Text(stringResource(R.string.th_det_evolution_line, s.evolutionObserved), style = MaterialTheme.typography.bodySmall)
                        }
                        if (s.revertedCount > 0) {
                            Text(stringResource(R.string.th_det_reversions_line, s.revertedCount, s.lastRevertedBy), style = MaterialTheme.typography.labelSmall, color = TherapyAmber)
                        }

                        // Action Buttons based on state & permissions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (st == TherapySessionStatus.PENDING || st == TherapySessionStatus.RESCHEDULED) {
                                if (uiState.canMarkCompleted(therapy)) {
                                    Button(
                                        onClick = { onMarkCompleted(s) },
                                        colors = therapySuccessButtonColors(),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        ActionButtonLabel(stringResource(R.string.th_det_act_completed), Icons.Default.CheckCircle, iconSize = 14.dp, spacing = 3.dp, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (uiState.canMarkNotCompleted(therapy)) {
                                    OutlinedButton(
                                        onClick = { onMarkNotCompleted(s) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        ActionButtonLabel(stringResource(R.string.th_det_act_not_completed), Icons.Default.Cancel, iconSize = 14.dp, spacing = 3.dp, style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(
                                        onClick = { onCancelSession(s) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                    ) {
                                        ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close, iconSize = 14.dp, spacing = 3.dp, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (uiState.canSchedule(therapy)) {
                                    IconButton(onClick = { onEditSchedule(s) }) {
                                        Icon(Icons.Default.EditCalendar, contentDescription = stringResource(R.string.th_cal_reschedule_btn), modifier = Modifier.size(18.dp))
                                    }
                                }
                            } else {
                                if (uiState.canRevertSession(therapy)) {
                                    OutlinedButton(
                                        onClick = { onRevertSession(s) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        ActionButtonLabel(stringResource(R.string.th_det_act_revert), MedIcons.Undo, iconSize = 14.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (uiState.canMarkCompleted(therapy) || uiState.canEdit(therapy)) {
                                    TextButton(onClick = { onEditNotes(s) }) {
                                        ActionButtonLabel(stringResource(R.string.th_det_act_clinical_notes), Icons.Default.EditNote, iconSize = 15.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgressTab(
    therapy: Therapy,
    sessions: List<TherapySession>,
    progress: TherapyProgressSummary?
) {
    if (progress == null) return
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.th_det_prog_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            progress.progressPercentLabel,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = TherapyAccentTeal,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            stringResource(R.string.th_list_progress_limited, progress.completedCount, progress.plannedTotal),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (progress.progressPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                        color = if (progress.hasReached100Percent) TherapySuccessGreen else TherapyAccentTeal,
                        modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))
                    )
                    LabelWithCounterBadge(
                        label = stringResource(R.string.th_det_prog_cancelled_excluded),
                        count = progress.cancelledCount,
                        tone = CounterBadgeTone.NEUTRAL,
                        size = CounterBadgeSize.COMPACT,
                        showZero = true,
                        textStyle = MaterialTheme.typography.labelSmall,
                        textColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    InfoRow(stringResource(R.string.th_det_prog_done), progress.completedCount.toString())
                    InfoRow(stringResource(R.string.th_det_prog_pending), progress.pendingCount.toString())
                    InfoRow(stringResource(R.string.th_det_prog_not_done), progress.notCompletedCount.toString())
                    InfoRow(stringResource(R.string.th_det_prog_cancelled), progress.cancelledCount.toString())
                    progress.daysRemaining?.let { InfoRow(stringResource(R.string.th_det_prog_days_rem), stringResource(R.string.th_det_prog_days_val, it)) }
                    progress.nextSession?.let {
                        InfoRow(stringResource(R.string.th_det_prog_next), "#${it.sessionNumber} · ${DateTimeUtils.formatDateDisplay(it.scheduledDate)} ${it.startTime}")
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfessionalLocationTab(therapy: Therapy) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.th_det_prof_header), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    InfoRow(stringResource(R.string.th_det_prof_primary), therapy.therapistName.ifBlank { stringResource(R.string.common_unspecified) })
                    if (therapy.additionalTherapists.isNotEmpty()) {
                        InfoRow(stringResource(R.string.th_det_prof_assoc), therapy.additionalTherapists.joinToString(", "))
                    }
                    InfoRow(stringResource(R.string.th_form_specialty), therapy.specialty.ifBlank { therapy.therapyType })
                    InfoRow(stringResource(R.string.th_form_center), therapy.centerName.ifBlank { stringResource(R.string.common_unspecified) })
                    if (therapy.phone.isNotBlank()) InfoRow(stringResource(R.string.mhist_row_phone), therapy.phone)
                    if (therapy.email.isNotBlank()) InfoRow(stringResource(R.string.mhist_row_email), therapy.email)
                    if (therapy.professionalAddress.isNotBlank()) InfoRow(stringResource(R.string.th_form_prof_address), therapy.professionalAddress)
                    if (therapy.additionalProInfo.isNotBlank()) InfoRow(stringResource(R.string.th_det_prof_notes), therapy.additionalProInfo)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (therapy.phone.isNotBlank()) {
                            OutlinedButton(onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${therapy.phone}")))
                                }
                            }) {
                                Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.th_det_action_call))
                            }
                        }
                        if (therapy.email.isNotBlank()) {
                            OutlinedButton(onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${therapy.email}")))
                                }
                            }) {
                                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.mhist_row_email))
                            }
                        }
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.th_det_loc_header), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val lt = TherapyEngine.parseLocationType(therapy.locationType)
                    InfoRow(
                        stringResource(R.string.th_det_loc_modality),
                        if (lt == TherapyLocationType.OTHER && therapy.locationTypeCustom.isNotBlank()) therapy.locationTypeCustom
                        else stringResource(therapyLocationTypeLabelRes(lt))
                    )
                    if (therapy.exactAddress.isNotBlank()) InfoRow(stringResource(R.string.th_det_loc_address), therapy.exactAddress)
                    if (therapy.locationReferences.isNotBlank()) InfoRow(stringResource(R.string.th_form_references), therapy.locationReferences)
                    if (therapy.locationInstructions.isNotBlank()) InfoRow(stringResource(R.string.th_det_loc_instructions), therapy.locationInstructions)
                }
            }
        }
    }
}

@Composable
private fun CostsPaymentsTab(
    therapy: Therapy,
    payments: List<TherapyPayment>,
    financials: TherapyFinancialSummary?,
    uiState: TherapyUiState,
    onOpenRegisterPayment: () -> Unit
) {
    if (!uiState.canViewCosts(therapy)) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.th_det_costs_denied),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        financials?.let { fin ->
            item {
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.th_det_costs_header), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        InfoRow(stringResource(R.string.th_det_costs_modality), stringResource(therapyCostModeLabelRes(fin.costMode)))
                        InfoRow(stringResource(R.string.th_det_costs_overall_status), stringResource(therapyPaymentStatusLabelRes(fin.paymentStatus)))
                        if (fin.costMode == TherapyCostMode.FREE) {
                            InfoRow(stringResource(R.string.th_det_costs_free_provider), therapy.freeProvider.ifBlank { stringResource(R.string.th_det_costs_not_indicated) })
                            InfoRow(stringResource(R.string.th_det_costs_coverage), therapy.coveredByInstitution.ifBlank { stringResource(R.string.th_det_costs_not_indicated) })
                        } else {
                            InfoRow(stringResource(R.string.th_det_costs_total_sched), TherapyEngine.formatMoney(fin.currency, fin.scheduledTotalCost))
                            InfoRow(stringResource(R.string.th_det_costs_done_vs_paid), stringResource(R.string.th_det_costs_done_vs_paid_val, fin.realizedSessionsCount, fin.paidSessionsCount))
                            InfoRow(stringResource(R.string.th_det_costs_total_paid), TherapyEngine.formatMoney(fin.currency, fin.totalPaid))
                            InfoRow(stringResource(R.string.th_det_costs_pending_total), TherapyEngine.formatMoney(fin.currency, fin.pendingTotalCost))
                            if (fin.realizedUnpaidCost > 0.0) {
                                Surface(
                                    color = TherapyDangerRed.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        LabelWithCounterBadge(
                                            label = stringResource(R.string.th_det_costs_pending_done),
                                            count = fin.realizedUnpaidSessionsCount,
                                            tone = CounterBadgeTone.ALERT,
                                            size = CounterBadgeSize.COMPACT,
                                            showZero = true,
                                            textStyle = MaterialTheme.typography.bodySmall,
                                            textColor = TherapyDangerRed,
                                            fontWeight = FontWeight.Bold,
                                            fillTextWeight = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            TherapyEngine.formatMoney(fin.currency, fin.realizedUnpaidCost),
                                            color = TherapyDangerRed,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }

                        if (uiState.canManagePayments(therapy) && fin.costMode != TherapyCostMode.FREE) {
                            Button(
                                onClick = onOpenRegisterPayment,
                                colors = therapyAccentButtonColors(),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.th_det_costs_register_btn))
                            }
                        }
                    }
                }
            }
        }

        item {
            LabelWithCounterBadge(
                label = stringResource(R.string.th_det_payments_history),
                count = payments.size,
                tone = CounterBadgeTone.TEAL,
                size = CounterBadgeSize.STANDARD,
                showZero = true,
                textStyle = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                fillTextWeight = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (payments.isEmpty()) {
            item {
                Text(stringResource(R.string.th_det_payments_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(payments, key = { it.paymentId }) { p ->
                val cur = therapy.currency.ifBlank { "RD$" }
                Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(TherapyEngine.formatMoney(cur, p.amountPaid), fontWeight = FontWeight.Bold, color = TherapySuccessGreen)
                            Text("${DateTimeUtils.formatDateDisplay(p.paymentDate)} ${p.paymentTime}", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(stringResource(R.string.th_det_payment_meta, p.paymentMethod, p.paidByName.ifBlank { p.recordedByName }), style = MaterialTheme.typography.bodySmall)
                        if (p.receiptNumber.isNotBlank()) Text(stringResource(R.string.th_det_payment_receipt, p.receiptNumber), style = MaterialTheme.typography.labelSmall)
                        if (p.observations.isNotBlank()) Text(p.observations, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClinicalObservationsTab(
    sessions: List<TherapySession>,
    canEditNotes: Boolean,
    onEditNotes: (TherapySession) -> Unit
) {
    val withNotes = sessions.filter {
        it.activitiesPerformed.isNotBlank() ||
            it.therapistObservations.isNotBlank() ||
            it.evolutionObserved.isNotBlank() ||
            it.recommendations.isNotBlank() ||
            it.incidents.isNotBlank() ||
            it.objectivesWorked.isNotBlank() ||
            it.nextActivities.isNotBlank() ||
            TherapyEngine.parseSessionStatus(it.status) == TherapySessionStatus.COMPLETED
    }
    if (withNotes.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.th_det_obs_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(withNotes, key = { it.sessionId }) { s ->
            Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.th_det_session_date_head, s.sessionNumber, DateTimeUtils.formatDateDisplay(s.scheduledDate)), fontWeight = FontWeight.Bold)
                        if (canEditNotes) {
                            IconButton(onClick = { onEditNotes(s) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.th_det_obs_edit_desc), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    if (s.activitiesPerformed.isNotBlank()) InfoRow(stringResource(R.string.th_det_obs_activities), s.activitiesPerformed)
                    if (s.objectivesWorked.isNotBlank()) InfoRow(stringResource(R.string.th_det_obs_objectives), s.objectivesWorked)
                    if (s.evolutionObserved.isNotBlank()) InfoRow(stringResource(R.string.th_det_obs_evolution), s.evolutionObserved)
                    if (s.therapistObservations.isNotBlank()) InfoRow(stringResource(R.string.th_det_obs_therapist), s.therapistObservations)
                    if (s.recommendations.isNotBlank()) InfoRow(stringResource(R.string.th_det_obs_recommendations), s.recommendations)
                    if (s.incidents.isNotBlank()) InfoRow(stringResource(R.string.th_det_obs_incidents), s.incidents)
                    if (s.nextActivities.isNotBlank()) InfoRow(stringResource(R.string.th_det_obs_next_acts), s.nextActivities)
                }
            }
        }
    }
}

@Composable
private fun HistoryAuditTab(
    sessions: List<TherapySession>,
    reversions: List<TherapySessionReversion>
) {
    val recorded = sessions.filter {
        TherapyEngine.parseSessionStatus(it.status) !in setOf(TherapySessionStatus.PENDING, TherapySessionStatus.RESCHEDULED)
    }.sortedWith(compareByDescending<TherapySession> { it.completedDate.ifBlank { it.scheduledDate } }.thenByDescending { it.completedTime })

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (reversions.isNotEmpty()) {
            item {
                LabelWithCounterBadge(
                    label = stringResource(R.string.th_det_hist_reversions),
                    count = reversions.size,
                    tone = CounterBadgeTone.WARNING,
                    size = CounterBadgeSize.STANDARD,
                    textStyle = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    fillTextWeight = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            items(reversions, key = { it.reversionId }) { rev ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TherapyAmber.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Sesión #${rev.sessionNumber}: ${rev.previousStatus} -> ${rev.newStatus}", fontWeight = FontWeight.Bold, color = TherapyAmber)
                        Text(stringResource(R.string.th_det_hist_rev_by, rev.revertedByName, DateTimeUtils.formatDateDisplay(rev.revertedDate), rev.revertedTime), style = MaterialTheme.typography.labelSmall)
                        Text(stringResource(R.string.th_det_hist_reason, rev.reason), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            LabelWithCounterBadge(
                label = stringResource(R.string.th_det_hist_attendance),
                count = recorded.size,
                tone = CounterBadgeTone.PRIMARY,
                size = CounterBadgeSize.STANDARD,
                showZero = true,
                textStyle = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                fillTextWeight = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (recorded.isEmpty()) {
            item { Text(stringResource(R.string.th_det_hist_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(recorded, key = { it.sessionId }) { s ->
                val st = TherapyEngine.parseSessionStatus(s.status)
                Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(stringResource(R.string.th_det_session_date_head, s.sessionNumber, stringResource(therapySessionStatusLabelRes(st))), fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.th_det_hist_sched_date, DateTimeUtils.formatDateDisplay(s.scheduledDate), s.startTime), style = MaterialTheme.typography.bodySmall)
                        if (s.recordedByName.isNotBlank()) {
                            Text(stringResource(R.string.th_det_recorded_by_line, s.recordedByName, DateTimeUtils.formatDateDisplay(s.completedDate), s.completedTime), style = MaterialTheme.typography.labelSmall)
                        }
                        if (s.notCompletedReason.isNotBlank()) Text(stringResource(R.string.th_det_hist_reason, s.notCompletedReason), style = MaterialTheme.typography.bodySmall, color = TherapyDangerRed)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmbeddedTherapyReportsTab(
    therapy: Therapy,
    uiState: TherapyUiState,
    onGenerate: (com.feliz.medfamilia.data.model.ReportDateRange, String) -> Unit,
    onExport: (ExportFormat) -> Unit,
    onShareWhatsApp: (ExportFormat) -> Unit,
    onShareTelegram: (ExportFormat) -> Unit,
    onShareSystem: (ExportFormat) -> Unit,
    onOpenFullCenter: () -> Unit
) {
    if (!uiState.canGenerateReports(therapy)) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.th_det_rep_denied), style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    val today = remember { LocalDate.now() }
    val initWeek = remember { ReportPeriodCalculator.currentIsoWeekYear(today) }
    var modality by remember { mutableStateOf(ReportPeriodModality.FULL_HISTORY) }
    var customFromIso by remember { mutableStateOf(today.minusDays(29).toString()) }
    var customToIso by remember { mutableStateOf(today.toString()) }
    var datePickerTarget by remember { mutableStateOf<String?>(null) } // "from" | "to" | null
    var statusFilter by remember { mutableStateOf("todos") }
    var whatsappFmt by remember { mutableStateOf(ExportFormat.PDF) }

    if (datePickerTarget != null) {
        val initIso = if (datePickerTarget == "from") customFromIso else customToIso
        val initMillis = runCatching { LocalDate.parse(initIso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
        val pState = rememberDatePickerState(initialSelectedDateMillis = initMillis)
        DatePickerDialog(
            onDismissRequest = { datePickerTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    pState.selectedDateMillis?.let { m ->
                        val iso = Instant.ofEpochMilli(m).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        if (datePickerTarget == "from") customFromIso = iso else customToIso = iso
                    }
                    datePickerTarget = null
                }) { ActionButtonLabel(stringResource(R.string.action_accept), Icons.Default.Check) }
            },
            dismissButton = { TextButton(onClick = { datePickerTarget = null }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
        ) { DatePicker(state = pState) }
    }

    val resolvedRange = remember(modality, today, initWeek, customFromIso, customToIso) {
        when (modality) {
            ReportPeriodModality.NOW -> ReportPeriodCalculator.nowSnapshot()
            ReportPeriodModality.DAILY -> ReportPeriodCalculator.dailyForDate(today)
            ReportPeriodModality.WEEKLY -> ReportPeriodCalculator.weeklyForIsoWeek(initWeek.first, initWeek.second)
            ReportPeriodModality.MONTHLY -> ReportPeriodCalculator.monthlyFor(today.year, today.monthValue)
            ReportPeriodModality.YEARLY -> ReportPeriodCalculator.yearlyFor(today.year)
            ReportPeriodModality.CUSTOM -> ReportPeriodCalculator.customRange(customFromIso, customToIso).getOrDefault(ReportPeriodCalculator.fullHistoryUnboundedRange())
            ReportPeriodModality.FULL_HISTORY -> ReportPeriodCalculator.fullHistoryUnboundedRange()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.th_det_rep_title_fmt, therapy.nombre), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.th_det_rep_period_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    ReportPeriodModality.entries.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { mod ->
                                FilterChip(
                                    selected = modality == mod,
                                    onClick = { modality = mod },
                                    label = { Text(stringResource(reportPeriodModalityLabelRes(mod)), style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                    if (modality == ReportPeriodModality.CUSTOM) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { datePickerTarget = "from" }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                                ActionButtonLabel(stringResource(R.string.th_det_rep_from, DateTimeUtils.formatDateDisplay(customFromIso)), Icons.Default.CalendarMonth, iconSize = 15.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(onClick = { datePickerTarget = "to" }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                                ActionButtonLabel(stringResource(R.string.th_det_rep_to, DateTimeUtils.formatDateDisplay(customToIso)), Icons.Default.CalendarMonth, iconSize = 15.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "todos" to stringResource(R.string.tr_list_filter_all),
                            "tomado" to stringResource(R.string.th_det_filter_completed),
                            "olvidado" to stringResource(R.string.th_det_rep_filter_absences),
                            "pendiente" to stringResource(R.string.th_det_filter_pending)
                        ).forEach { (k, lbl) ->
                                FilterChip(
                                    selected = statusFilter == k,
                                    onClick = { statusFilter = k },
                                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                    }

                    Button(
                        onClick = { onGenerate(resolvedRange, statusFilter) },
                        enabled = !uiState.isBusy,
                        colors = therapyAccentButtonColors(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.th_det_rep_generate_cta))
                    }

                    OutlinedButton(onClick = onOpenFullCenter, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        ActionButtonLabel(stringResource(R.string.th_det_rep_adv_filters), Icons.Default.FilterList)
                    }
                }
            }
        }

        if (uiState.reportProgress != null) {
            item {
                LinearProgressIndicator(progress = { uiState.reportProgress }, modifier = Modifier.fillMaxWidth())
                Text(uiState.reportProgressMsg, style = MaterialTheme.typography.labelSmall)
            }
        }

        uiState.currentReport?.let { rep ->
            item {
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(rep.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.th_det_rep_compliance_fmt, rep.range.displayLabel, rep.cumplimientoGeneral), color = TherapyAccentTeal, fontWeight = FontWeight.SemiBold)
                        Text(
                            stringResource(R.string.th_det_rep_totals_fmt, rep.totalDosis, rep.dosisTomadas, rep.dosisOmitidas, rep.dosisPendientes),
                            style = MaterialTheme.typography.bodySmall
                        )
                        rep.therapySummaries.forEach { ts ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(stringResource(R.string.th_det_rep_ts_progress, ts.progressLabel, ts.completedCount, ts.plannedCount), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TherapyAccentTeal)
                                    if (ts.objectives.isNotBlank()) Text(stringResource(R.string.th_det_rep_ts_obj, ts.objectives), style = MaterialTheme.typography.labelSmall)
                                    if (ts.evolutionSummary.isNotBlank()) Text(stringResource(R.string.th_det_rep_ts_evo, ts.evolutionSummary), style = MaterialTheme.typography.labelSmall)
                                    if (ts.therapistNotesSummary.isNotBlank()) Text(stringResource(R.string.th_det_rep_ts_notes, ts.therapistNotesSummary), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        rep.executiveConclusions.forEach { line ->
                            Text("• $line", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(stringResource(R.string.th_det_rep_export_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onExport(ExportFormat.PDF) },
                                enabled = !uiState.isBusy,
                                colors = therapyAccentButtonColors(),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) { ActionButtonLabel(stringResource(R.string.th_det_rep_export_pdf), Icons.Default.PictureAsPdf, iconSize = 15.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                            Button(
                                onClick = { onExport(ExportFormat.EXCEL) },
                                enabled = !uiState.isBusy,
                                colors = therapyDarkTealButtonColors(),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) { ActionButtonLabel(stringResource(R.string.th_det_rep_export_excel), Icons.Default.TableChart, iconSize = 15.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                        }
                        listOf(ExportFormat.PNG, ExportFormat.CSV, ExportFormat.JSON, ExportFormat.TXT).chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                row.forEach { fmt ->
                                    val fmtIcon = when (fmt) {
                                        ExportFormat.PNG -> Icons.Default.Image
                                        ExportFormat.CSV -> Icons.Default.TableChart
                                        ExportFormat.JSON -> Icons.Default.Code
                                        ExportFormat.TXT -> Icons.Default.Description
                                        else -> Icons.Default.FileDownload
                                    }
                                    OutlinedButton(
                                        onClick = { onExport(fmt) },
                                        enabled = !uiState.isBusy,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) { ActionButtonLabel(fmt.label, fmtIcon, iconSize = 15.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                        }
                        Text(stringResource(R.string.th_det_rep_share_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf(ExportFormat.PDF, ExportFormat.PNG, ExportFormat.EXCEL).forEach { fmt ->
                                FilterChip(
                                    selected = whatsappFmt == fmt,
                                    onClick = { whatsappFmt = fmt },
                                    label = { Text(fmt.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Button(
                            onClick = { onShareWhatsApp(whatsappFmt) },
                            colors = ButtonDefaults.buttonColors(containerColor = com.feliz.medfamilia.ui.theme.WhatsAppBrandGreen, contentColor = com.feliz.medfamilia.ui.theme.OnWhatsAppBrand),
                            enabled = !uiState.isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.th_det_rep_share_wa, whatsappFmt.label), fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { onShareTelegram(whatsappFmt) },
                            colors = ButtonDefaults.buttonColors(containerColor = com.feliz.medfamilia.ui.theme.TelegramBrandBlue, contentColor = com.feliz.medfamilia.ui.theme.OnTelegramBrand),
                            enabled = !uiState.isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.th_det_rep_share_tg, whatsappFmt.label), fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onShareSystem(whatsappFmt) },
                            enabled = !uiState.isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.th_det_rep_share_sys, whatsappFmt.label), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun MarkSessionCompletedDialog(
    session: TherapySession,
    onDismiss: () -> Unit,
    onConfirm: (Int?, String, String, String, String, String, String, String) -> Unit
) {
    var durStr by remember { mutableStateOf(session.plannedDurationMinutes.toString()) }
    var activities by remember { mutableStateOf(session.activitiesPerformed) }
    var objectives by remember { mutableStateOf(session.objectivesWorked) }
    var evolution by remember { mutableStateOf(session.evolutionObserved) }
    var observations by remember { mutableStateOf(session.therapistObservations) }
    var recommendations by remember { mutableStateOf(session.recommendations) }
    var incidents by remember { mutableStateOf(session.incidents) }
    var nextActs by remember { mutableStateOf(session.nextActivities) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        title = { Text(stringResource(R.string.th_det_mark_done_title, session.sessionNumber), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = durStr,
                    onValueChange = { if (it.all { c -> c.isDigit() }) durStr = it },
                    label = { Text(stringResource(R.string.th_det_actual_dur)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = activities, onValueChange = { activities = it }, label = { Text(stringResource(R.string.th_det_obs_activities)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = objectives, onValueChange = { objectives = it }, label = { Text(stringResource(R.string.th_det_objectives_worked_req)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = evolution, onValueChange = { evolution = it }, label = { Text(stringResource(R.string.th_det_obs_evolution)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = observations, onValueChange = { observations = it }, label = { Text(stringResource(R.string.th_det_obs_therapist)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = recommendations, onValueChange = { recommendations = it }, label = { Text(stringResource(R.string.th_det_obs_recommendations)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = incidents, onValueChange = { incidents = it }, label = { Text(stringResource(R.string.th_det_obs_incidents)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = nextActs, onValueChange = { nextActs = it }, label = { Text(stringResource(R.string.th_det_obs_next_acts)) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(durStr.toIntOrNull(), activities, observations, evolution, recommendations, incidents, objectives, nextActs)
                },
                colors = therapySuccessButtonColors()
            ) { ActionButtonLabel(stringResource(R.string.action_confirm_upper), Icons.Default.CheckCircle) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
    )
}

@Composable
private fun MarkSessionNotCompletedDialog(
    session: TherapySession,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    val context = LocalContext.current
    var selectedReason by remember { mutableStateOf(DefaultTherapyCatalogs.notCompletedReasons.first()) }
    var customReason by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        title = { Text(stringResource(R.string.th_det_mark_not_done_title, session.sessionNumber), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.th_det_main_reason), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                DefaultTherapyCatalogs.notCompletedReasons.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedReason == r, onClick = { selectedReason = r; err = null })
                        Text(r, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (selectedReason == "Otro motivo") {
                    OutlinedTextField(
                        value = customReason,
                        onValueChange = { customReason = it; err = null },
                        label = { Text(stringResource(R.string.th_det_specify_reason_req)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(stringResource(R.string.th_det_extra_obs)) }, modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalReason = if (selectedReason == "Otro motivo") customReason.trim() else selectedReason
                    if (finalReason.isBlank()) err = context.getString(R.string.th_det_err_specify_reason) else onConfirm(finalReason, notes)
                },
                colors = therapyDangerButtonColors()
            ) { ActionButtonLabel(stringResource(R.string.action_confirm_upper), Icons.Default.Cancel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
    )
}

@Composable
private fun RevertSessionConfirmDialog(
    session: TherapySession,
    therapy: Therapy?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val context = LocalContext.current
    var reason by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    val currentStatusLabel = stringResource(therapySessionStatusLabelRes(TherapyEngine.parseSessionStatus(session.status)))
    val targetLabel = stringResource(
        therapySessionStatusLabelRes(
            if (session.originalDate.isNotBlank()) TherapySessionStatus.RESCHEDULED else TherapySessionStatus.PENDING
        )
    )
    val dialogTitle = stringResource(R.string.th_det_revert_title)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        icon = { Icon(Icons.Default.WarningAmber, contentDescription = null, tint = TherapyAmber) },
        title = {
            ContextualHelpHeaderRow(
                title = dialogTitle,
                topic = HelpTopic.REVERT_DOSE_ACTION,
                titleContent = {
                    Text(
                        dialogTitle,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.th_det_revert_body, targetLabel), style = MaterialTheme.typography.bodySmall)
                InfoRow(stringResource(R.string.th_cal_patient_label), therapy?.patientName ?: session.patientName)
                InfoRow(
                    stringResource(R.string.th_det_revert_therapy_sess),
                    "${therapy?.nombre ?: session.therapyName} · #${session.sessionNumber}"
                )
                InfoRow(stringResource(R.string.th_det_revert_status_pair), "$currentStatusLabel -> $targetLabel")
                if (session.recordedByName.isNotBlank()) {
                    InfoRow(
                        stringResource(R.string.th_det_revert_orig_resp),
                        "${session.recordedByName} (${DateTimeUtils.formatDateDisplay(session.completedDate)} ${session.completedTime})"
                    )
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; err = null },
                    label = { Text(stringResource(R.string.th_det_revert_reason_req)) },
                    modifier = Modifier.fillMaxWidth()
                )
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (reason.isBlank()) err = context.getString(R.string.th_det_revert_reason_err)
                    else onConfirm(reason.trim())
                },
                colors = therapyAmberButtonColors()
            ) { ActionButtonLabel(stringResource(R.string.action_confirm_upper), Icons.Default.Restore) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close) }
        }
    )
}

@Composable
private fun EditSessionNotesDialog(
    session: TherapySession,
    onDismiss: () -> Unit,
    onSave: (TherapySession) -> Unit
) {
    var activities by remember { mutableStateOf(session.activitiesPerformed) }
    var objectives by remember { mutableStateOf(session.objectivesWorked) }
    var evolution by remember { mutableStateOf(session.evolutionObserved) }
    var observations by remember { mutableStateOf(session.therapistObservations) }
    var recommendations by remember { mutableStateOf(session.recommendations) }
    var incidents by remember { mutableStateOf(session.incidents) }
    var nextActs by remember { mutableStateOf(session.nextActivities) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        title = { Text(stringResource(R.string.th_det_notes_dialog_title, session.sessionNumber), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = activities, onValueChange = { activities = it }, label = { Text(stringResource(R.string.th_det_obs_activities)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = objectives, onValueChange = { objectives = it }, label = { Text(stringResource(R.string.th_det_obs_objectives)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = evolution, onValueChange = { evolution = it }, label = { Text(stringResource(R.string.th_det_obs_evolution)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = observations, onValueChange = { observations = it }, label = { Text(stringResource(R.string.th_det_obs_therapist)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = recommendations, onValueChange = { recommendations = it }, label = { Text(stringResource(R.string.th_det_obs_recommendations)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = incidents, onValueChange = { incidents = it }, label = { Text(stringResource(R.string.th_det_notes_incidents_short)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = nextActs, onValueChange = { nextActs = it }, label = { Text(stringResource(R.string.th_det_notes_next_short)) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        session.copy(
                            activitiesPerformed = activities.trim(),
                            objectivesWorked = objectives.trim(),
                            evolutionObserved = evolution.trim(),
                            therapistObservations = observations.trim(),
                            recommendations = recommendations.trim(),
                            incidents = incidents.trim(),
                            nextActivities = nextActs.trim()
                        )
                    )
                },
                colors = therapyAccentButtonColors()
            ) { ActionButtonLabel(stringResource(R.string.th_det_notes_save_btn), Icons.Default.Save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegisterTherapyPaymentDialog(
    therapy: Therapy,
    sessions: List<TherapySession>,
    defaultPayerName: String,
    onDismiss: () -> Unit,
    onSave: (TherapyPayment) -> Unit
) {
    val context = LocalContext.current
    val defaultAmount = TherapyEngine.calculateSessionCost(therapy)
    var amountStr by remember { mutableStateOf(if (defaultAmount > 0.0) defaultAmount.toString() else "") }
    var selectedSessionId by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(DefaultTherapyCatalogs.paymentMethods.first()) }
    var paidByName by remember { mutableStateOf(defaultPayerName) }
    var receiptNumber by remember { mutableStateOf("") }
    var observations by remember { mutableStateOf("") }
    var paymentDate by remember { mutableStateOf(DateTimeUtils.getTodayString()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        val initMillis = runCatching { LocalDate.parse(paymentDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
        val state = rememberDatePickerState(initialSelectedDateMillis = initMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { m -> paymentDate = Instant.ofEpochMilli(m).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    showDatePicker = false
                }) { ActionButtonLabel(stringResource(R.string.action_accept), Icons.Default.Check) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
        ) { DatePicker(state = state) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        title = { Text(stringResource(R.string.th_det_pay_dialog_title, therapy.currency), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' }; err = null },
                    label = { Text(stringResource(R.string.th_det_pay_amount_req, therapy.currency)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
                    ActionButtonLabel(stringResource(R.string.th_det_pay_date_btn, DateTimeUtils.formatDateDisplay(paymentDate)), Icons.Default.CalendarMonth)
                }
                if (sessions.isNotEmpty()) {
                    var sessExp by remember { mutableStateOf(false) }
                    val sessLbl = sessions.firstOrNull { it.sessionId == selectedSessionId }?.let {
                        "#" + it.sessionNumber + " (" + DateTimeUtils.formatDateDisplay(it.scheduledDate) + ")"
                    } ?: stringResource(R.string.th_det_pay_general)
                    ExposedDropdownMenuBox(expanded = sessExp, onExpandedChange = { sessExp = it }) {
                        OutlinedTextField(
                            value = sessLbl,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.th_det_pay_apply_to)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sessExp) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = sessExp, onDismissRequest = { sessExp = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.th_det_pay_general)) }, onClick = { selectedSessionId = ""; sessExp = false })
                            sessions.filter { TherapyEngine.parseSessionStatus(it.status) != TherapySessionStatus.CANCELLED }.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.th_det_session_date_head, s.sessionNumber, DateTimeUtils.formatDateDisplay(s.scheduledDate))) },
                                    onClick = { selectedSessionId = s.sessionId; sessExp = false }
                                )
                            }
                        }
                    }
                }
                Text(stringResource(R.string.th_det_pay_method_label), style = MaterialTheme.typography.labelLarge)
                DefaultTherapyCatalogs.paymentMethods.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                }
                OutlinedTextField(value = paidByName, onValueChange = { paidByName = it }, label = { Text(stringResource(R.string.th_det_pay_payer)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = receiptNumber, onValueChange = { receiptNumber = it }, label = { Text(stringResource(R.string.th_det_pay_receipt_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = observations, onValueChange = { observations = it }, label = { Text(stringResource(R.string.pat_field_notes)) }, modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountStr.toDoubleOrNull()
                    if (amt == null || amt <= 0.0) err = context.getString(R.string.th_det_pay_err_amount)
                    else {
                        onSave(
                            TherapyPayment(
                                therapyId = therapy.therapyId,
                                sessionId = selectedSessionId,
                                scheduledCost = defaultAmount,
                                amountPaid = amt,
                                paymentDate = paymentDate,
                                paymentMethod = method,
                                paidByName = paidByName.trim(),
                                receiptNumber = receiptNumber.trim(),
                                observations = observations.trim()
                            )
                        )
                    }
                },
                colors = therapySuccessButtonColors()
            ) { ActionButtonLabel(stringResource(R.string.th_det_pay_save_btn), Icons.Default.Payments) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
    )
}

@Composable
private fun ShareTherapyFamilyDialog(
    therapy: Therapy,
    families: List<Family>,
    onDismiss: () -> Unit,
    onShare: (Family, String) -> Unit
) {
    val candidates = families.filter { it.familyId != therapy.familyId && it.familyId !in therapy.sharedWithFamilyIds }
    var selectedFamily by remember { mutableStateOf(candidates.firstOrNull()) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        title = { Text(stringResource(R.string.th_det_share_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (candidates.isEmpty()) {
                    Text(stringResource(R.string.th_det_share_empty))
                } else {
                    Text(stringResource(R.string.th_det_share_select_dest), style = MaterialTheme.typography.labelLarge)
                    candidates.forEach { f ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedFamily?.familyId == f.familyId, onClick = { selectedFamily = f })
                            Text(f.name)
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(stringResource(R.string.th_det_share_note_label)) }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (candidates.isNotEmpty()) {
                Button(
                    onClick = { selectedFamily?.let { onShare(it, note) } },
                    enabled = selectedFamily != null,
                    colors = therapyAccentButtonColors()
                ) { ActionButtonLabel(stringResource(R.string.th_det_share_send_btn), Icons.AutoMirrored.Filled.Send) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) } }
    )
}

internal fun reportPeriodModalityLabelRes(modality: ReportPeriodModality): Int = when (modality) {
    ReportPeriodModality.NOW -> R.string.rep_period_now
    ReportPeriodModality.DAILY -> R.string.rep_period_daily
    ReportPeriodModality.WEEKLY -> R.string.rep_period_weekly
    ReportPeriodModality.MONTHLY -> R.string.rep_period_monthly
    ReportPeriodModality.YEARLY -> R.string.rep_period_yearly
    ReportPeriodModality.CUSTOM -> R.string.rep_period_custom
    ReportPeriodModality.FULL_HISTORY -> R.string.rep_period_full_history
}
