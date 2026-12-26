package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportDateRange
import com.feliz.medfamilia.data.model.ReportFrequency
import com.feliz.medfamilia.data.model.ReportHistoryEntry
import com.feliz.medfamilia.data.model.ReportHistoryScope
import com.feliz.medfamilia.data.model.ReportPeriodModality
import com.feliz.medfamilia.data.model.ReportScheduleConfig
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.AutoTreatmentReportsSection
import com.feliz.medfamilia.ui.components.CircularCounterBadge
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.ReportHistoryDetailDialog
import com.feliz.medfamilia.ui.components.ReportScheduleDialog
import com.feliz.medfamilia.util.ReportScheduleEvaluator
import java.time.ZoneId
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedLoadingState
import com.feliz.medfamilia.ui.components.designsystem.MedMessageBanner
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.ui.viewmodel.ReportProcessingPhase
import com.feliz.medfamilia.ui.viewmodel.ReportScreenUiState
import com.feliz.medfamilia.ui.viewmodel.ReportViewModel
import com.feliz.medfamilia.ui.viewmodel.ReportViewModelFactory
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.ExportFormat
import com.feliz.medfamilia.util.GeneratedReportResult
import com.feliz.medfamilia.util.PatientTherapyConsolidationEngine
import com.feliz.medfamilia.util.ReportPeriodCalculator
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TherapyEngine
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneOffset
import java.time.format.TextStyle

@StringRes
internal fun reportDataModuleLabelRes(module: ReportDataModule): Int = when (module) {
    ReportDataModule.TREATMENTS -> R.string.rep_mod_treatments
    ReportDataModule.MEDICATIONS -> R.string.rep_mod_medications
    ReportDataModule.THERAPIES -> R.string.rep_mod_therapies
    ReportDataModule.APPOINTMENTS -> R.string.rep_mod_appointments
    ReportDataModule.INVENTORY -> R.string.rep_mod_inventory
    ReportDataModule.ACTIVITIES -> R.string.rep_mod_activities
    ReportDataModule.GENERAL -> R.string.rep_mod_general
}

@StringRes
internal fun reportHistoryScopeLabelRes(scope: ReportHistoryScope): Int = when (scope) {
    ReportHistoryScope.ALL -> R.string.rep_scope_all
    ReportHistoryScope.PATIENT -> R.string.rep_scope_patient
    ReportHistoryScope.TREATMENT -> R.string.rep_scope_treatment
    ReportHistoryScope.THERAPY -> R.string.rep_scope_therapy
    ReportHistoryScope.MEDICATIONS -> R.string.rep_scope_medications
    ReportHistoryScope.ACTIVITIES -> R.string.rep_scope_activities
    ReportHistoryScope.FAMILY_MEMBER -> R.string.rep_scope_member
    ReportHistoryScope.FULL_FAMILY -> R.string.rep_scope_full_family
}

@StringRes
internal fun reportFrequencyLabelRes(freq: ReportFrequency): Int = when (freq) {
    ReportFrequency.DAILY -> R.string.rep_freq_daily
    ReportFrequency.WEEKLY -> R.string.rep_freq_weekly
    ReportFrequency.MONTHLY -> R.string.rep_freq_monthly
    ReportFrequency.YEARLY -> R.string.rep_freq_yearly
}

private fun localizedReportStatusLabel(context: android.content.Context, raw: String): String = when (raw.uppercase()) {
    "EXPORTADO" -> context.getString(R.string.rep_hist_status_exported)
    "EXITOSO" -> context.getString(R.string.rep_hist_status_success)
    "GENERADO" -> context.getString(R.string.rep_hist_status_generated)
    "ERROR" -> context.getString(R.string.rep_hist_status_error)
    else -> raw
}

private val WhatsAppGreen = com.feliz.medfamilia.ui.theme.WhatsAppBrandGreen
private val TelegramBlue = com.feliz.medfamilia.ui.theme.TelegramBrandBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    initialModule: ReportDataModule = ReportDataModule.TREATMENTS,
    initialPatientId: String = "",
    initialScope: ReportHistoryScope = ReportHistoryScope.ALL,
    initialTab: Int = 0,
    initialHistoryEntryId: String = "",
    viewModel: ReportViewModel = viewModel(factory = ReportViewModelFactory(LocalContext.current))
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadInitialData()
    }

    var activeTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) } // 0 = Generar, 1 = Programar, 2 = Historial
    var selectedHistoryEntry by remember { mutableStateOf<ReportHistoryEntry?>(null) }
    var consumedHistoryEntryId by remember(initialHistoryEntryId) { mutableStateOf("") }

    LaunchedEffect(initialTab) {
        if (initialTab in 0..2) activeTab = initialTab
    }

    LaunchedEffect(initialHistoryEntryId, uiState.history, uiState.isBootLoading) {
        if (!uiState.isBootLoading && initialHistoryEntryId.isNotBlank() && consumedHistoryEntryId != initialHistoryEntryId) {
            val match = uiState.history.firstOrNull { it.entryId == initialHistoryEntryId }
            if (match != null) {
                activeTab = 2
                selectedHistoryEntry = match
                consumedHistoryEntryId = initialHistoryEntryId
            } else {
                activeTab = 2
                consumedHistoryEntryId = initialHistoryEntryId
            }
        }
    }

    // Filter & Period selection state
    var selectedModule by remember(initialModule) { mutableStateOf(initialModule) }
    var selectedScope by remember(initialScope, initialPatientId) {
        mutableStateOf(
            if (initialPatientId.isNotBlank() && initialScope == ReportHistoryScope.ALL) ReportHistoryScope.PATIENT
            else initialScope
        )
    }
    var selectedFamilyId by remember { mutableStateOf("") }
    var selectedPatientId by remember(initialPatientId) { mutableStateOf(initialPatientId) }
    var selectedTreatmentId by remember { mutableStateOf("") }
    var selectedTherapyId by remember { mutableStateOf("") }
    var selectedTherapistFilter by remember { mutableStateOf("") }
    var selectedTherapyTypeFilter by remember { mutableStateOf("") }
    var selectedMedicationId by remember { mutableStateOf("") }
    var selectedMemberUid by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf("todos") }

    var selectedModality by remember { mutableStateOf(ReportPeriodModality.WEEKLY) }
    val today = remember { LocalDate.now() }
    val initWeekYear = remember { ReportPeriodCalculator.currentIsoWeekYear(today) }

    var selectedDailyDate by remember { mutableStateOf(today) }
    var selectedWeekYear by remember { mutableIntStateOf(initWeekYear.first) }
    var selectedWeekNumber by remember { mutableIntStateOf(initWeekYear.second) }
    var selectedMonthYear by remember { mutableIntStateOf(today.year) }
    var selectedMonthValue by remember { mutableIntStateOf(today.monthValue) }
    var selectedYearValue by remember { mutableIntStateOf(today.year) }
    var customFromIso by remember { mutableStateOf(today.minusDays(6).toString()) }
    var customToIso by remember { mutableStateOf(today.toString()) }
    var periodValidationError by remember { mutableStateOf<String?>(null) }

    var whatsappFormat by remember { mutableStateOf(ExportFormat.PDF) }

    // DatePicker dialog control: "daily", "custom_from", "custom_to", or null
    var datePickerTarget by remember { mutableStateOf<String?>(null) }

    // Schedule editor state
    var scheduleDialogTarget by remember { mutableStateOf<ReportScheduleConfig?>(null) }
    var showCreateScheduleDialog by remember { mutableStateOf(false) }
    var showExportTreatmentDialog by remember { mutableStateOf(false) }
    val currentUserId = remember {
        com.feliz.medfamilia.data.repository.FirebaseRepository().getCurrentUserId().orEmpty()
    }
    val exportableTreatments = remember(uiState.treatments, uiState.familyPermissionsMap, currentUserId) {
        com.feliz.medfamilia.util.ExportPermissionGuard.filterAuthorizedTreatments(
            uiState.treatments, uiState.familyPermissionsMap, currentUserId
        )
    }
    val exportablePatients = remember(uiState.patients, uiState.familyPermissionsMap, currentUserId) {
        com.feliz.medfamilia.util.ExportPermissionGuard.filterAuthorizedPatients(
            uiState.patients, uiState.familyPermissionsMap, currentUserId
        )
    }

    val activeRangeResult: Result<ReportDateRange> = remember(
        selectedModality,
        selectedDailyDate,
        selectedWeekYear,
        selectedWeekNumber,
        selectedMonthYear,
        selectedMonthValue,
        selectedYearValue,
        customFromIso,
        customToIso
    ) {
        when (selectedModality) {
            ReportPeriodModality.NOW -> Result.success(ReportPeriodCalculator.nowSnapshot())
            ReportPeriodModality.DAILY -> Result.success(ReportPeriodCalculator.dailyForDate(selectedDailyDate))
            ReportPeriodModality.WEEKLY -> Result.success(ReportPeriodCalculator.weeklyForIsoWeek(selectedWeekYear, selectedWeekNumber))
            ReportPeriodModality.MONTHLY -> Result.success(ReportPeriodCalculator.monthlyFor(selectedMonthYear, selectedMonthValue))
            ReportPeriodModality.YEARLY -> Result.success(ReportPeriodCalculator.yearlyFor(selectedYearValue))
            ReportPeriodModality.CUSTOM -> ReportPeriodCalculator.customRange(customFromIso, customToIso)
            ReportPeriodModality.FULL_HISTORY -> Result.success(ReportPeriodCalculator.fullHistoryUnboundedRange())
        }
    }

    if (datePickerTarget != null) {
        val initialIso = when (datePickerTarget) {
            "daily" -> selectedDailyDate.toString()
            "custom_from" -> customFromIso
            else -> customToIso
        }
        val initialMillis = ReportPeriodCalculator.parseIsoDate(initialIso)
            ?.atStartOfDay(ZoneOffset.UTC)
            ?.toInstant()
            ?.toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { datePickerTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        when (datePickerTarget) {
                            "daily" -> selectedDailyDate = picked
                            "custom_from" -> customFromIso = picked.toString()
                            "custom_to" -> customToIso = picked.toString()
                        }
                        periodValidationError = null
                    }
                    datePickerTarget = null
                }) { ActionButtonLabel(stringResource(R.string.action_accept), Icons.Default.Check) }
            },
            dismissButton = {
                TextButton(onClick = { datePickerTarget = null }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showCreateScheduleDialog || scheduleDialogTarget != null) {
        ReportScheduleDialog(
            initial = scheduleDialogTarget,
            treatments = uiState.treatments,
            familyMembers = uiState.familyMembers,
            currentUserName = uiState.userDisplayName,
            onDismiss = {
                showCreateScheduleDialog = false
                scheduleDialogTarget = null
            },
            onSave = { config ->
                viewModel.saveSchedule(config)
                showCreateScheduleDialog = false
                scheduleDialogTarget = null
            }
        )
    }

    selectedHistoryEntry?.let { detailEntry ->
        ReportHistoryDetailDialog(
            entry = detailEntry,
            onDismiss = { selectedHistoryEntry = null },
            onOpenInGenerator = { entry ->
                val resolvedModule = ReportDataModule.entries.firstOrNull {
                    it.label.equals(entry.module, ignoreCase = true) ||
                        it.name.equals(entry.module, ignoreCase = true)
                } ?: ReportDataModule.TREATMENTS
                selectedModule = resolvedModule
                if (entry.treatmentId.isNotBlank() && uiState.treatments.any { it.treatmentId == entry.treatmentId }) {
                    selectedTreatmentId = entry.treatmentId
                    selectedScope = ReportHistoryScope.TREATMENT
                }
                if (entry.startDate.isNotBlank() && entry.endDate.isNotBlank()) {
                    if (entry.startDate == entry.endDate) {
                        val parsedDay = ReportPeriodCalculator.parseIsoDate(entry.startDate)
                        if (parsedDay != null) {
                            selectedModality = ReportPeriodModality.DAILY
                            selectedDailyDate = parsedDay
                        }
                    } else {
                        val parsedStart = ReportPeriodCalculator.parseIsoDate(entry.startDate)
                        val parsedEnd = ReportPeriodCalculator.parseIsoDate(entry.endDate)
                        val isFullCalendarMonth = parsedStart != null && parsedEnd != null &&
                            parsedStart.dayOfMonth == 1 &&
                            parsedStart.year == parsedEnd.year &&
                            parsedStart.monthValue == parsedEnd.monthValue &&
                            parsedEnd.dayOfMonth == parsedStart.lengthOfMonth()
                        if (isFullCalendarMonth && parsedStart != null) {
                            selectedModality = ReportPeriodModality.MONTHLY
                            selectedMonthYear = parsedStart.year
                            selectedMonthValue = parsedStart.monthValue
                        } else {
                            selectedModality = ReportPeriodModality.CUSTOM
                            customFromIso = entry.startDate
                            customToIso = entry.endDate
                        }
                    }
                } else {
                    val matchedMod = ReportPeriodModality.entries.firstOrNull {
                        it.label.equals(entry.periodModality, ignoreCase = true)
                    }
                    if (matchedMod != null) selectedModality = matchedMod
                }
                selectedHistoryEntry = null
                activeTab = 0
            }
        )
    }

    if (showExportTreatmentDialog && exportableTreatments.isNotEmpty()) {
        val initScope = when {
            selectedTreatmentId.isNotBlank() -> com.feliz.medfamilia.util.TreatmentExportScope.SINGLE_TREATMENT
            selectedPatientId.isNotBlank() -> com.feliz.medfamilia.util.TreatmentExportScope.BY_PATIENT
            else -> com.feliz.medfamilia.util.TreatmentExportScope.MULTIPLE_TREATMENTS
        }
        com.feliz.medfamilia.ui.components.MedicalExportSheetDialog(
            kind = com.feliz.medfamilia.util.MedicalExportKind.TREATMENTS,
            availablePatients = exportablePatients,
            availableTreatments = exportableTreatments,
            initialTreatmentId = selectedTreatmentId,
            initialPatientId = selectedPatientId,
            initialTreatmentScope = initScope,
            onDismiss = { showExportTreatmentDialog = false }
        )
    }

    AppBackground {
        Scaffold(
            topBar = {
                val fontScale = LocalDensity.current.fontScale
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val useTwoRowHeader = maxWidth < 330.dp || fontScale >= 1.35f
                    val titleStyle = if (maxWidth >= 380.dp && fontScale < 1.15f) {
                        MaterialTheme.typography.titleLarge
                    } else {
                        MaterialTheme.typography.titleMedium
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                        ) {
                            if (useTwoRowHeader) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 46.dp)
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { SoundManager.playClick(context); onOpenDrawer() },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.shop_menu_cd))
                                    }
                                    Text(
                                        text = stringResource(R.string.rep_title),
                                        style = titleStyle,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (exportableTreatments.isNotEmpty()) {
                                        IconButton(
                                            onClick = { SoundManager.playClick(context); showExportTreatmentDialog = true },
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(Icons.Default.FileDownload, contentDescription = stringResource(R.string.rep_export_treatment_cd))
                                        }
                                    }
                                    IconButton(
                                        onClick = { SoundManager.playClick(context); viewModel.loadInitialData() },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.rep_refresh_cd))
                                    }
                                    ContextualHelpIcon(
                                        topic = HelpTopic.REPORTS,
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { SoundManager.playClick(context); onOpenDrawer() },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.shop_menu_cd))
                                    }
                                    Text(
                                        text = stringResource(R.string.rep_title),
                                        style = titleStyle,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 2.dp, end = 4.dp)
                                    )
                                    if (exportableTreatments.isNotEmpty()) {
                                        IconButton(
                                            onClick = { SoundManager.playClick(context); showExportTreatmentDialog = true },
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(Icons.Default.FileDownload, contentDescription = stringResource(R.string.rep_export_treatment_cd))
                                        }
                                    }
                                    IconButton(
                                        onClick = { SoundManager.playClick(context); viewModel.loadInitialData() },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.rep_refresh_cd))
                                    }
                                    ContextualHelpIcon(
                                        topic = HelpTopic.REPORTS,
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            containerColor = Color.Transparent
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                val fontScale = LocalDensity.current.fontScale
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val useScrollableTabs = maxWidth < 420.dp || fontScale >= 1.15f
                    val tabHorizontalPadding = if (useScrollableTabs) 12.dp else 8.dp
                    val tabContent: @Composable () -> Unit = {
                        Tab(
                            selected = activeTab == 0,
                            onClick = { activeTab = 0 },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.rep_tab_generate),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (activeTab == 0) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = tabHorizontalPadding, vertical = 12.dp)
                            )
                        }
                        Tab(
                            selected = activeTab == 1,
                            onClick = { activeTab = 1 },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.rep_tab_schedule),
                                count = uiState.schedules.count { it.enabled },
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelLarge,
                                fontWeight = if (activeTab == 1) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = tabHorizontalPadding, vertical = 12.dp)
                            )
                        }
                        Tab(
                            selected = activeTab == 2,
                            onClick = {
                                activeTab = 2
                                viewModel.loadSchedulesAndHistoryOnly()
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.rep_tab_history),
                                count = uiState.history.size,
                                tone = CounterBadgeTone.NEUTRAL,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelLarge,
                                fontWeight = if (activeTab == 2) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = tabHorizontalPadding, vertical = 12.dp)
                            )
                        }
                    }

                    if (useScrollableTabs) {
                        ScrollableTabRow(
                            selectedTabIndex = activeTab,
                            edgePadding = 4.dp,
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary,
                            divider = {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            }
                        ) {
                            tabContent()
                        }
                    } else {
                        TabRow(
                            selectedTabIndex = activeTab,
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary,
                            divider = {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            }
                        ) {
                            tabContent()
                        }
                    }
                }

                // Banners & Processing Indicator
                if (uiState.isBusy) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = uiState.progressMessage.ifBlank { uiState.phase.label },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                uiState.progressFraction?.let { frac ->
                                    Text(
                                        text = "${(frac * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                TextButton(onClick = { viewModel.cancelActiveOperation() }) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_cancel))
                                }
                            }
                            uiState.progressFraction?.let { frac ->
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { frac.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }
                }

                uiState.statusBanner?.let { banner ->
                    MedMessageBanner(
                        message = banner,
                        tone = MedBadgeTone.SUCCESS,
                        icon = MedIcons.CheckCircle,
                        onDismiss = { viewModel.clearBanners() },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                (periodValidationError ?: uiState.errorMessage)?.let { err ->
                    MedMessageBanner(
                        message = err,
                        tone = MedBadgeTone.DANGER,
                        icon = MedIcons.Error,
                        onDismiss = { periodValidationError = null; viewModel.clearBanners() },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                if (uiState.isBootLoading) {
                    MedLoadingState(
                        message = stringResource(R.string.rep_loading),
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    when (activeTab) {
                        0 -> GenerateTabContent(
                            uiState = uiState,
                            selectedModule = selectedModule,
                            onSelectModule = { selectedModule = it },
                            selectedScope = selectedScope,
                            onSelectScope = { newScope ->
                                selectedScope = newScope
                                when (newScope) {
                                    ReportHistoryScope.TREATMENT -> if (selectedModule != ReportDataModule.TREATMENTS) selectedModule = ReportDataModule.TREATMENTS
                                    ReportHistoryScope.THERAPY -> selectedModule = ReportDataModule.THERAPIES
                                    ReportHistoryScope.MEDICATIONS -> selectedModule = ReportDataModule.MEDICATIONS
                                    ReportHistoryScope.ACTIVITIES -> selectedModule = ReportDataModule.ACTIVITIES
                                    ReportHistoryScope.FULL_FAMILY -> if (selectedFamilyId.isBlank()) selectedFamilyId = uiState.userFamilyId
                                    else -> Unit
                                }
                            },
                            selectedFamilyId = selectedFamilyId,
                            onSelectFamilyId = {
                                selectedFamilyId = it
                                selectedPatientId = ""
                                selectedTreatmentId = ""
                                selectedTherapyId = ""
                                selectedTherapistFilter = ""
                                selectedTherapyTypeFilter = ""
                                selectedMedicationId = ""
                            },
                            selectedPatientId = selectedPatientId,
                            onSelectPatientId = {
                                selectedPatientId = it
                                selectedTreatmentId = ""
                                selectedTherapyId = ""
                                selectedTherapistFilter = ""
                                selectedTherapyTypeFilter = ""
                                selectedMedicationId = ""
                            },
                            selectedTreatmentId = selectedTreatmentId,
                            onSelectTreatmentId = { selectedTreatmentId = it },
                            selectedTherapyId = selectedTherapyId,
                            onSelectTherapyId = { selectedTherapyId = it },
                            selectedTherapistFilter = selectedTherapistFilter,
                            onSelectTherapistFilter = { selectedTherapistFilter = it },
                            selectedTherapyTypeFilter = selectedTherapyTypeFilter,
                            onSelectTherapyTypeFilter = { selectedTherapyTypeFilter = it },
                            selectedMedicationId = selectedMedicationId,
                            onSelectMedicationId = { selectedMedicationId = it },
                            selectedMemberUid = selectedMemberUid,
                            onSelectMemberUid = { selectedMemberUid = it },
                            selectedStatusFilter = selectedStatusFilter,
                            onSelectStatusFilter = { selectedStatusFilter = it },
                            selectedModality = selectedModality,
                            onSelectModality = { selectedModality = it; periodValidationError = null },
                            selectedDailyDate = selectedDailyDate,
                            onSelectDailyDate = { selectedDailyDate = it },
                            selectedWeekYear = selectedWeekYear,
                            selectedWeekNumber = selectedWeekNumber,
                            onChangeWeek = { y, w -> selectedWeekYear = y; selectedWeekNumber = w },
                            selectedMonthYear = selectedMonthYear,
                            selectedMonthValue = selectedMonthValue,
                            onChangeMonth = { y, m -> selectedMonthYear = y; selectedMonthValue = m },
                            selectedYearValue = selectedYearValue,
                            onChangeYear = { selectedYearValue = it },
                            customFromIso = customFromIso,
                            onChangeCustomFrom = { customFromIso = it; periodValidationError = null },
                            customToIso = customToIso,
                            onChangeCustomTo = { customToIso = it; periodValidationError = null },
                            onOpenCalendar = { target -> datePickerTarget = target },
                            activeRangeResult = activeRangeResult,
                            onGenerate = {
                                SoundManager.playClick(context)
                                activeRangeResult.fold(
                                    onSuccess = { range ->
                                        periodValidationError = null
                                        viewModel.generateReport(
                                            module = selectedModule,
                                            range = range,
                                            treatmentId = selectedTreatmentId,
                                            patientId = selectedPatientId,
                                            statusFilter = selectedStatusFilter,
                                            scopeType = selectedScope,
                                            medicationId = selectedMedicationId,
                                            memberUid = selectedMemberUid,
                                            familyId = selectedFamilyId,
                                            therapyId = if (selectedModule == ReportDataModule.THERAPIES || selectedScope == ReportHistoryScope.THERAPY) selectedTherapyId else "",
                                            therapistFilter = if (selectedModule == ReportDataModule.THERAPIES || selectedScope == ReportHistoryScope.THERAPY) selectedTherapistFilter else "",
                                            therapyTypeFilter = if (selectedModule == ReportDataModule.THERAPIES || selectedScope == ReportHistoryScope.THERAPY) selectedTherapyTypeFilter else ""
                                        )
                                    },
                                    onFailure = { ex ->
                                        periodValidationError = ex.message
                                    }
                                )
                            },
                            onExport = { fmt ->
                                SoundManager.playClick(context)
                                viewModel.exportReport(fmt)
                            },
                            canExportTreatment = exportableTreatments.isNotEmpty(),
                            onOpenExportTreatment = {
                                SoundManager.playClick(context)
                                showExportTreatmentDialog = true
                            },
                            whatsappFormat = whatsappFormat,
                            onSelectWhatsAppFormat = { whatsappFormat = it },
                            onShareWhatsApp = {
                                SoundManager.playClick(context)
                                viewModel.shareOnWhatsApp(context, whatsappFormat)
                            },
                            onShareTelegram = {
                                SoundManager.playClick(context)
                                viewModel.shareOnTelegram(context, whatsappFormat)
                            },
                            onShareSystem = {
                                SoundManager.playClick(context)
                                viewModel.shareWithSystemChooser(context, whatsappFormat)
                            }
                        )
                        1 -> SchedulesTabContent(
                            uiState = uiState,
                            canExportOrSchedule = uiState.userFamilyId.isBlank() || (uiState.familyPermissionsMap[uiState.userFamilyId]?.let {
                                it.isPrimaryAdmin || (!it.isSuspended && it.permissions.reportsExportAndSchedule)
                            } != false),
                            onToggleManagedFrequency = { freq, enabled ->
                                SoundManager.playClick(context)
                                viewModel.saveManagedAutoReportSetting(frequency = freq, enabled = enabled)
                            },
                            onChangeManagedTime = { freq, hhmm ->
                                SoundManager.playClick(context)
                                viewModel.saveManagedAutoReportSetting(frequency = freq, executionTime = hhmm)
                            },
                            onChangeManagedFormat = { freq, fmt ->
                                SoundManager.playClick(context)
                                viewModel.saveManagedAutoReportSetting(frequency = freq, exportFormat = fmt.name)
                            },
                            onAddSchedule = { showCreateScheduleDialog = true },
                            onEditSchedule = { scheduleDialogTarget = it },
                            onToggleSchedule = { s, enabled -> viewModel.toggleSchedule(s, enabled) },
                            onRunNow = { viewModel.runScheduleNow(it) },
                            onDelete = { viewModel.deleteSchedule(it.scheduleId) }
                        )
                        2 -> HistoryTabContent(
                            entries = uiState.history,
                            onSelectEntry = { entry ->
                                SoundManager.playClick(context)
                                selectedHistoryEntry = entry
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GenerateTabContent(
    uiState: ReportScreenUiState,
    selectedModule: ReportDataModule,
    onSelectModule: (ReportDataModule) -> Unit,
    selectedScope: ReportHistoryScope,
    onSelectScope: (ReportHistoryScope) -> Unit,
    selectedFamilyId: String,
    onSelectFamilyId: (String) -> Unit,
    selectedPatientId: String,
    onSelectPatientId: (String) -> Unit,
    selectedTreatmentId: String,
    onSelectTreatmentId: (String) -> Unit,
    selectedTherapyId: String,
    onSelectTherapyId: (String) -> Unit,
    selectedTherapistFilter: String,
    onSelectTherapistFilter: (String) -> Unit,
    selectedTherapyTypeFilter: String,
    onSelectTherapyTypeFilter: (String) -> Unit,
    selectedMedicationId: String,
    onSelectMedicationId: (String) -> Unit,
    selectedMemberUid: String,
    onSelectMemberUid: (String) -> Unit,
    selectedStatusFilter: String,
    onSelectStatusFilter: (String) -> Unit,
    selectedModality: ReportPeriodModality,
    onSelectModality: (ReportPeriodModality) -> Unit,
    selectedDailyDate: LocalDate,
    onSelectDailyDate: (LocalDate) -> Unit,
    selectedWeekYear: Int,
    selectedWeekNumber: Int,
    onChangeWeek: (Int, Int) -> Unit,
    selectedMonthYear: Int,
    selectedMonthValue: Int,
    onChangeMonth: (Int, Int) -> Unit,
    selectedYearValue: Int,
    onChangeYear: (Int) -> Unit,
    customFromIso: String,
    onChangeCustomFrom: (String) -> Unit,
    customToIso: String,
    onChangeCustomTo: (String) -> Unit,
    onOpenCalendar: (String) -> Unit,
    activeRangeResult: Result<ReportDateRange>,
    onGenerate: () -> Unit,
    onExport: (ExportFormat) -> Unit,
    canExportTreatment: Boolean = false,
    onOpenExportTreatment: () -> Unit = {},
    whatsappFormat: ExportFormat,
    onSelectWhatsAppFormat: (ExportFormat) -> Unit,
    onShareWhatsApp: () -> Unit,
    onShareTelegram: () -> Unit,
    onShareSystem: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val activeReportFamilyId = selectedFamilyId.ifBlank {
            uiState.treatments.firstOrNull { it.treatmentId == selectedTreatmentId }?.familyId
                ?: uiState.therapies.firstOrNull { it.therapyId == selectedTherapyId }?.familyId
                ?: uiState.userFamilyId
        }
        val canExportReports = activeReportFamilyId.isBlank() || uiState.familyPermissionsMap[activeReportFamilyId]?.let { ctx ->
            val therapyPermOk = (selectedModule != ReportDataModule.THERAPIES && uiState.currentReport?.module != ReportDataModule.THERAPIES) || ctx.permissions.therapyGenerateReports
            ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.reportsExportAndSchedule && therapyPermOk)
        } != false
        val isWide = maxWidth >= 720.dp
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier.weight(0.48f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ControlsPanel(
                        uiState, selectedModule, onSelectModule, selectedScope, onSelectScope,
                        selectedFamilyId, onSelectFamilyId, selectedPatientId, onSelectPatientId,
                        selectedTreatmentId, onSelectTreatmentId, selectedTherapyId, onSelectTherapyId,
                        selectedTherapistFilter, onSelectTherapistFilter,
                        selectedTherapyTypeFilter, onSelectTherapyTypeFilter,
                        selectedMedicationId, onSelectMedicationId,
                        selectedMemberUid, onSelectMemberUid, selectedStatusFilter, onSelectStatusFilter,
                        selectedModality, onSelectModality, selectedDailyDate, onSelectDailyDate,
                        selectedWeekYear, selectedWeekNumber, onChangeWeek, selectedMonthYear,
                        selectedMonthValue, onChangeMonth, selectedYearValue, onChangeYear,
                        customFromIso, onChangeCustomFrom, customToIso, onChangeCustomTo,
                        onOpenCalendar, activeRangeResult, onGenerate
                    )
                }
                Column(
                    modifier = Modifier.weight(0.52f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    PreviewAndExportPanel(
                        report = uiState.currentReport,
                        isBusy = uiState.isBusy,
                        canExport = canExportReports,
                        onExport = onExport,
                        canExportTreatment = canExportTreatment,
                        onOpenExportTreatment = onOpenExportTreatment,
                        whatsappFormat = whatsappFormat,
                        onSelectWhatsAppFormat = onSelectWhatsAppFormat,
                        onShareWhatsApp = onShareWhatsApp,
                        onShareTelegram = onShareTelegram,
                        onShareSystem = onShareSystem
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ControlsPanel(
                    uiState, selectedModule, onSelectModule, selectedScope, onSelectScope,
                    selectedFamilyId, onSelectFamilyId, selectedPatientId, onSelectPatientId,
                    selectedTreatmentId, onSelectTreatmentId, selectedTherapyId, onSelectTherapyId,
                    selectedTherapistFilter, onSelectTherapistFilter,
                    selectedTherapyTypeFilter, onSelectTherapyTypeFilter,
                    selectedMedicationId, onSelectMedicationId,
                    selectedMemberUid, onSelectMemberUid, selectedStatusFilter, onSelectStatusFilter,
                    selectedModality, onSelectModality, selectedDailyDate, onSelectDailyDate,
                    selectedWeekYear, selectedWeekNumber, onChangeWeek, selectedMonthYear,
                    selectedMonthValue, onChangeMonth, selectedYearValue, onChangeYear,
                    customFromIso, onChangeCustomFrom, customToIso, onChangeCustomTo,
                    onOpenCalendar, activeRangeResult, onGenerate
                )
                PreviewAndExportPanel(
                    report = uiState.currentReport,
                    isBusy = uiState.isBusy,
                    canExport = canExportReports,
                    onExport = onExport,
                    canExportTreatment = canExportTreatment,
                    onOpenExportTreatment = onOpenExportTreatment,
                    whatsappFormat = whatsappFormat,
                    onSelectWhatsAppFormat = onSelectWhatsAppFormat,
                    onShareWhatsApp = onShareWhatsApp,
                    onShareTelegram = onShareTelegram,
                    onShareSystem = onShareSystem
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ControlsPanel(
    uiState: ReportScreenUiState,
    selectedModule: ReportDataModule,
    onSelectModule: (ReportDataModule) -> Unit,
    selectedScope: ReportHistoryScope,
    onSelectScope: (ReportHistoryScope) -> Unit,
    selectedFamilyId: String,
    onSelectFamilyId: (String) -> Unit,
    selectedPatientId: String,
    onSelectPatientId: (String) -> Unit,
    selectedTreatmentId: String,
    onSelectTreatmentId: (String) -> Unit,
    selectedTherapyId: String,
    onSelectTherapyId: (String) -> Unit,
    selectedTherapistFilter: String,
    onSelectTherapistFilter: (String) -> Unit,
    selectedTherapyTypeFilter: String,
    onSelectTherapyTypeFilter: (String) -> Unit,
    selectedMedicationId: String,
    onSelectMedicationId: (String) -> Unit,
    selectedMemberUid: String,
    onSelectMemberUid: (String) -> Unit,
    selectedStatusFilter: String,
    onSelectStatusFilter: (String) -> Unit,
    selectedModality: ReportPeriodModality,
    onSelectModality: (ReportPeriodModality) -> Unit,
    selectedDailyDate: LocalDate,
    onSelectDailyDate: (LocalDate) -> Unit,
    selectedWeekYear: Int,
    selectedWeekNumber: Int,
    onChangeWeek: (Int, Int) -> Unit,
    selectedMonthYear: Int,
    selectedMonthValue: Int,
    onChangeMonth: (Int, Int) -> Unit,
    selectedYearValue: Int,
    onChangeYear: (Int) -> Unit,
    customFromIso: String,
    onChangeCustomFrom: (String) -> Unit,
    customToIso: String,
    onChangeCustomTo: (String) -> Unit,
    onOpenCalendar: (String) -> Unit,
    activeRangeResult: Result<ReportDateRange>,
    onGenerate: () -> Unit
) {
    val context = LocalContext.current
    // 1. Module & Scope Card
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Assessment, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.rep_sec_source_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }

            Text(stringResource(R.string.rep_module_label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            ReportChipFlowGroup(
                items = ReportDataModule.entries,
                itemLabel = { context.getString(reportDataModuleLabelRes(it)) },
                isSelected = { selectedModule == it },
                onItemClick = onSelectModule
            )

            Text(stringResource(R.string.rep_scope_label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            ReportChipFlowGroup(
                items = ReportHistoryScope.entries,
                itemLabel = { context.getString(reportHistoryScopeLabelRes(it)) },
                isSelected = { selectedScope == it },
                onItemClick = onSelectScope
            )

            if (uiState.families.isNotEmpty() && (uiState.families.size > 1 || selectedScope == ReportHistoryScope.FULL_FAMILY)) {
                var famExpanded by remember { mutableStateOf(false) }
                val famLabel = uiState.families.firstOrNull { it.familyId == selectedFamilyId }?.name
                    ?: stringResource(R.string.rep_all_families)
                ExposedDropdownMenuBox(expanded = famExpanded, onExpandedChange = { famExpanded = it }) {
                    OutlinedTextField(
                        value = famLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.rep_family_label)) },
                        trailingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (selectedFamilyId.isBlank()) {
                                    CircularCounterBadge(
                                        count = uiState.families.size,
                                        tone = CounterBadgeTone.NEUTRAL,
                                        size = CounterBadgeSize.COMPACT
                                    )
                                }
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = famExpanded)
                            }
                        },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(expanded = famExpanded, onDismissRequest = { famExpanded = false }) {
                        DropdownMenuItem(
                            text = {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.rep_all_families),
                                    count = uiState.families.size,
                                    tone = CounterBadgeTone.NEUTRAL,
                                    size = CounterBadgeSize.COMPACT
                                )
                            },
                            onClick = { onSelectFamilyId(""); famExpanded = false }
                        )
                        uiState.families.forEach { fam ->
                            DropdownMenuItem(
                                text = { Text(fam.name) },
                                onClick = { onSelectFamilyId(fam.familyId); famExpanded = false }
                            )
                        }
                    }
                }
            }

            if (uiState.patients.isNotEmpty()) {
                var patExpanded by remember { mutableStateOf(false) }
                val filteredPatients = uiState.patients.filter { selectedFamilyId.isBlank() || it.familyId == selectedFamilyId }
                val patLabel = filteredPatients.firstOrNull { it.patientId == selectedPatientId }?.nombre
                    ?: stringResource(R.string.rep_all_patients)
                ExposedDropdownMenuBox(expanded = patExpanded, onExpandedChange = { patExpanded = it }) {
                    OutlinedTextField(
                        value = patLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.rep_patient_label)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = patExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(expanded = patExpanded, onDismissRequest = { patExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.rep_all_patients)) },
                            onClick = { onSelectPatientId(""); patExpanded = false }
                        )
                        filteredPatients.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.nombre) },
                                onClick = { onSelectPatientId(p.patientId); patExpanded = false }
                            )
                        }
                    }
                }
            }

            if (selectedModule != ReportDataModule.APPOINTMENTS && selectedModule != ReportDataModule.THERAPIES) {
                var trExpanded by remember { mutableStateOf(false) }
                val filteredTreatments = uiState.treatments.filter { t ->
                    (selectedFamilyId.isBlank() || t.familyId == selectedFamilyId) &&
                        (selectedPatientId.isBlank() || t.patientId == selectedPatientId)
                }
                val selectedTrLabel = filteredTreatments.firstOrNull { it.treatmentId == selectedTreatmentId }?.let { t ->
                    "${t.nombre} (${AppLocaleManager.localizedStatusLabel(context, t.estado)})"
                } ?: stringResource(R.string.rep_all_treatments)

                ExposedDropdownMenuBox(expanded = trExpanded, onExpandedChange = { trExpanded = it }) {
                    OutlinedTextField(
                        value = selectedTrLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.rep_treatment_label)) },
                        trailingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (selectedTreatmentId.isBlank()) {
                                    CircularCounterBadge(
                                        count = filteredTreatments.size,
                                        tone = CounterBadgeTone.NEUTRAL,
                                        size = CounterBadgeSize.COMPACT,
                                        showZero = true
                                    )
                                }
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = trExpanded)
                            }
                        },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(expanded = trExpanded, onDismissRequest = { trExpanded = false }) {
                        DropdownMenuItem(
                            text = {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.rep_all_treatments),
                                    count = filteredTreatments.size,
                                    tone = CounterBadgeTone.NEUTRAL,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = true
                                )
                            },
                            onClick = { onSelectTreatmentId(""); trExpanded = false }
                        )
                        filteredTreatments.forEach { t ->
                            val suffix = stringResource(
                                when {
                                    t.estado.equals("Completado", true) -> R.string.rep_suffix_completed_100
                                    t.estado.equals("Finalizado", true) -> R.string.rep_suffix_finished
                                    t.estado.equals("Suspendido", true) -> R.string.rep_suffix_suspended
                                    t.archived -> R.string.rep_suffix_archived
                                    else -> R.string.rep_suffix_active
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("${t.nombre} - ${t.patientName}$suffix") },
                                onClick = { onSelectTreatmentId(t.treatmentId); trExpanded = false }
                            )
                        }
                    }
                }
            }

            if (selectedModule == ReportDataModule.THERAPIES) {
                Text(stringResource(R.string.rep_therapy_mode_label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                val singleLbl = stringResource(R.string.rep_therapy_mode_single)
                val patLbl = stringResource(R.string.rep_therapy_mode_patient)
                ReportChipFlowGroup(
                    items = listOf(
                        ReportHistoryScope.THERAPY to singleLbl,
                        ReportHistoryScope.PATIENT to patLbl
                    ),
                    itemLabel = { it.second },
                    isSelected = { selectedScope == it.first },
                    onItemClick = { onSelectScope(it.first) }
                )
            }

            if (selectedModule == ReportDataModule.THERAPIES || selectedScope == ReportHistoryScope.THERAPY) {
                val selPatName = uiState.patients.firstOrNull { it.patientId == selectedPatientId }?.nombre.orEmpty()
                val baseScopeTherapies = uiState.therapies.filter { th ->
                    (selectedFamilyId.isBlank() || th.familyId == selectedFamilyId) &&
                        (selectedPatientId.isBlank() || PatientTherapyConsolidationEngine.matchesPatient(
                            th.patientId, th.patientName, selectedPatientId, selPatName
                        ))
                }
                val availableTherapists = baseScopeTherapies
                    .flatMap { listOf(it.therapistName) + it.additionalTherapists }
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sortedBy { it.lowercase() }
                if (availableTherapists.isNotEmpty()) {
                    var therapistExp by remember { mutableStateOf(false) }
                    val therapistLbl = selectedTherapistFilter.ifBlank { stringResource(R.string.rep_all_therapists) }
                    ExposedDropdownMenuBox(expanded = therapistExp, onExpandedChange = { therapistExp = it }) {
                        OutlinedTextField(
                            value = therapistLbl,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.rep_therapist_label)) },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (selectedTherapistFilter.isBlank()) {
                                        CircularCounterBadge(
                                            count = availableTherapists.size,
                                            tone = CounterBadgeTone.TEAL,
                                            size = CounterBadgeSize.COMPACT,
                                            showZero = true
                                        )
                                    }
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = therapistExp)
                                }
                            },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(expanded = therapistExp, onDismissRequest = { therapistExp = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.rep_all_therapists)) },
                                onClick = { onSelectTherapistFilter(""); therapistExp = false }
                            )
                            availableTherapists.forEach { tName ->
                                DropdownMenuItem(
                                    text = { Text(tName) },
                                    onClick = { onSelectTherapistFilter(tName); onSelectTherapyId(""); therapistExp = false }
                                )
                            }
                        }
                    }
                }

                val availableTypes = baseScopeTherapies.mapNotNull { it.therapyType.trim().takeIf { t -> t.isNotBlank() } }
                    .distinct()
                    .sortedBy { it.lowercase() }
                if (availableTypes.isNotEmpty()) {
                    var typeExp by remember { mutableStateOf(false) }
                    val typeLbl = selectedTherapyTypeFilter.ifBlank { stringResource(R.string.rep_all_therapy_types) }
                    ExposedDropdownMenuBox(expanded = typeExp, onExpandedChange = { typeExp = it }) {
                        OutlinedTextField(
                            value = typeLbl,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.rep_therapy_type_label)) },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (selectedTherapyTypeFilter.isBlank()) {
                                        CircularCounterBadge(
                                            count = availableTypes.size,
                                            tone = CounterBadgeTone.PRIMARY,
                                            size = CounterBadgeSize.COMPACT,
                                            showZero = true
                                        )
                                    }
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExp)
                                }
                            },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(expanded = typeExp, onDismissRequest = { typeExp = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.rep_all_therapy_types_long)) },
                                onClick = { onSelectTherapyTypeFilter(""); typeExp = false }
                            )
                            availableTypes.forEach { tType ->
                                DropdownMenuItem(
                                    text = { Text(tType) },
                                    onClick = { onSelectTherapyTypeFilter(tType); onSelectTherapyId(""); typeExp = false }
                                )
                            }
                        }
                    }
                }

                var thExpanded by remember { mutableStateOf(false) }
                val filteredTherapies = baseScopeTherapies.filter { th ->
                    (selectedTherapistFilter.isBlank() || th.therapistName.equals(selectedTherapistFilter, ignoreCase = true)) &&
                        (selectedTherapyTypeFilter.isBlank() || th.therapyType.equals(selectedTherapyTypeFilter, ignoreCase = true))
                }
                val selectedThLabel = filteredTherapies.firstOrNull { it.therapyId == selectedTherapyId }?.let { th ->
                    "${th.nombre} (${stringResource(therapyStatusLabelRes(TherapyEngine.parseTherapyStatus(th.status)))})"
                } ?: stringResource(R.string.rep_all_therapies)

                ExposedDropdownMenuBox(expanded = thExpanded, onExpandedChange = { thExpanded = it }) {
                    OutlinedTextField(
                        value = selectedThLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.rep_therapy_label)) },
                        trailingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (selectedTherapyId.isBlank()) {
                                    CircularCounterBadge(
                                        count = filteredTherapies.size,
                                        tone = CounterBadgeTone.NEUTRAL,
                                        size = CounterBadgeSize.COMPACT,
                                        showZero = true
                                    )
                                }
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = thExpanded)
                            }
                        },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(expanded = thExpanded, onDismissRequest = { thExpanded = false }) {
                        DropdownMenuItem(
                            text = {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.rep_all_therapies),
                                    count = filteredTherapies.size,
                                    tone = CounterBadgeTone.NEUTRAL,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = true
                                )
                            },
                            onClick = { onSelectTherapyId(""); thExpanded = false }
                        )
                        filteredTherapies.forEach { th ->
                            val stLabel = stringResource(therapyStatusLabelRes(TherapyEngine.parseTherapyStatus(th.status)))
                            DropdownMenuItem(
                                text = { Text("${th.nombre} · ${th.patientName} ($stLabel)") },
                                onClick = { onSelectTherapyId(th.therapyId); thExpanded = false }
                            )
                        }
                    }
                }
            }

            if ((selectedModule == ReportDataModule.MEDICATIONS || selectedScope == ReportHistoryScope.MEDICATIONS) && uiState.medicationOptions.isNotEmpty()) {
                var medExpanded by remember { mutableStateOf(false) }
                val filteredMeds = uiState.medicationOptions.filter { m ->
                    (selectedFamilyId.isBlank() || m.familyId == selectedFamilyId) &&
                        (selectedPatientId.isBlank() || m.patientId == selectedPatientId) &&
                        (selectedTreatmentId.isBlank() || m.treatmentId == selectedTreatmentId)
                }
                val medLabel = filteredMeds.firstOrNull { it.medicationId == selectedMedicationId }?.let {
                    "${it.name} (${it.sourceLabel})"
                } ?: stringResource(R.string.rep_all_meds)
                ExposedDropdownMenuBox(expanded = medExpanded, onExpandedChange = { medExpanded = it }) {
                    OutlinedTextField(
                        value = medLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.rep_medication_label)) },
                        trailingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (selectedMedicationId.isBlank()) {
                                    CircularCounterBadge(
                                        count = filteredMeds.size,
                                        tone = CounterBadgeTone.NEUTRAL,
                                        size = CounterBadgeSize.COMPACT,
                                        showZero = true
                                    )
                                }
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = medExpanded)
                            }
                        },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(expanded = medExpanded, onDismissRequest = { medExpanded = false }) {
                        DropdownMenuItem(
                            text = {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.rep_all_meds),
                                    count = filteredMeds.size,
                                    tone = CounterBadgeTone.NEUTRAL,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = true
                                )
                            },
                            onClick = { onSelectMedicationId(""); medExpanded = false }
                        )
                        filteredMeds.forEach { m ->
                            DropdownMenuItem(
                                text = { Text("${m.name} · ${m.sourceLabel}") },
                                onClick = { onSelectMedicationId(m.medicationId); medExpanded = false }
                            )
                        }
                    }
                }
            }

            if (uiState.familyMembers.isNotEmpty() && (selectedScope == ReportHistoryScope.FAMILY_MEMBER || selectedScope == ReportHistoryScope.FULL_FAMILY || selectedScope == ReportHistoryScope.ALL)) {
                var memExpanded by remember { mutableStateOf(false) }
                val memLabel = uiState.familyMembers.firstOrNull { it.uid == selectedMemberUid }?.let {
                    com.feliz.medfamilia.util.UserDisplayNameResolver.formatMemberWithRole(it)
                } ?: stringResource(R.string.rep_all_members)
                ExposedDropdownMenuBox(expanded = memExpanded, onExpandedChange = { memExpanded = it }) {
                    OutlinedTextField(
                        value = memLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.rep_member_label)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = memExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(expanded = memExpanded, onDismissRequest = { memExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.rep_all_members)) },
                            onClick = { onSelectMemberUid(""); memExpanded = false }
                        )
                        uiState.familyMembers.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(com.feliz.medfamilia.util.UserDisplayNameResolver.formatMemberWithRole(m)) },
                                onClick = { onSelectMemberUid(m.uid); memExpanded = false }
                            )
                        }
                    }
                }
            }

            Text(stringResource(R.string.rep_status_label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            val stAll = stringResource(R.string.rep_st_all)
            val stTaken = stringResource(R.string.rep_st_taken)
            val stMissed = stringResource(R.string.rep_st_missed)
            val stMissedAuto = stringResource(R.string.rep_st_missed_auto)
            val stMissedManual = stringResource(R.string.rep_st_missed_manual)
            val stPending = stringResource(R.string.rep_st_pending)
            val stOff = stringResource(R.string.rep_st_off_schedule)
            ReportChipFlowGroup(
                items = listOf(
                    "todos" to stAll,
                    "tomado" to stTaken,
                    "olvidado" to stMissed,
                    "olvidado_auto" to stMissedAuto,
                    "olvidado_manual" to stMissedManual,
                    "pendiente" to stPending,
                    "fuera_horario" to stOff
                ),
                itemLabel = { it.second },
                isSelected = { selectedStatusFilter == it.first },
                onItemClick = { onSelectStatusFilter(it.first) }
            )
        }
    }

    // 2. Period Modality Selector Card
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.rep_sec_period_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }

            // Highlighted Independent Full History Quick Card
            val fullSelected = selectedModality == ReportPeriodModality.FULL_HISTORY
            Surface(
                onClick = { onSelectModality(ReportPeriodModality.FULL_HISTORY) },
                shape = RoundedCornerShape(12.dp),
                color = if (fullSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
                border = if (fullSelected) {
                    androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                } else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = fullSelected,
                        onClick = { onSelectModality(ReportPeriodModality.FULL_HISTORY) }
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.rep_full_history_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (fullSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            stringResource(R.string.rep_full_history_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            ReportChipFlowGroup(
                items = ReportPeriodModality.entries.filter { it != ReportPeriodModality.FULL_HISTORY },
                itemLabel = { context.getString(reportPeriodModalityLabelRes(it)) },
                isSelected = { selectedModality == it },
                onItemClick = onSelectModality
            )

            val today = LocalDate.now()
            when (selectedModality) {
                ReportPeriodModality.NOW -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.rep_now_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                ReportPeriodModality.FULL_HISTORY -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.rep_full_history_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                ReportPeriodModality.DAILY -> {
                    val dayToday = stringResource(R.string.rep_day_today)
                    val dayYest = stringResource(R.string.rep_day_yesterday)
                    val day2d = stringResource(R.string.rep_day_2d_ago)
                    ReportChipFlowGroup(
                        items = listOf(
                            today to dayToday,
                            today.minusDays(1) to dayYest,
                            today.minusDays(2) to day2d
                        ),
                        itemLabel = { it.second },
                        isSelected = { selectedDailyDate == it.first },
                        onItemClick = { onSelectDailyDate(it.first) }
                    )
                    OutlinedButton(
                        onClick = { onOpenCalendar("daily") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.rep_pick_day, DateTimeUtils.formatDateDisplay(selectedDailyDate.toString())))
                    }
                }

                ReportPeriodModality.WEEKLY -> {
                    val curWy = ReportPeriodCalculator.currentIsoWeekYear(today)
                    val prevWy = ReportPeriodCalculator.currentIsoWeekYear(today.minusWeeks(1))
                    val wkCur = stringResource(R.string.rep_week_current)
                    val wkPrev = stringResource(R.string.rep_week_prev)
                    ReportChipFlowGroup(
                        items = listOf(
                            curWy to wkCur,
                            prevWy to wkPrev
                        ),
                        itemLabel = { it.second },
                        isSelected = { selectedWeekYear == it.first.first && selectedWeekNumber == it.first.second },
                        onItemClick = { onChangeWeek(it.first.first, it.first.second) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val maxW = ReportPeriodCalculator.isoWeeksInYear(selectedWeekYear)
                        IconButton(onClick = {
                            if (selectedWeekNumber > 1) {
                                onChangeWeek(selectedWeekYear, selectedWeekNumber - 1)
                            } else {
                                val py = selectedWeekYear - 1
                                onChangeWeek(py, ReportPeriodCalculator.isoWeeksInYear(py))
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.rep_week_prev_cd))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.rep_week_label, selectedWeekNumber, selectedWeekYear), fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.rep_week_max, maxW, selectedWeekYear), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = {
                            if (selectedWeekNumber < maxW) {
                                onChangeWeek(selectedWeekYear, selectedWeekNumber + 1)
                            } else {
                                onChangeWeek(selectedWeekYear + 1, 1)
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.rep_week_next_cd))
                        }
                    }
                }

                ReportPeriodModality.MONTHLY -> {
                    val prevMonth = today.minusMonths(1)
                    val moCur = stringResource(R.string.rep_month_current)
                    val moPrev = stringResource(R.string.rep_month_prev)
                    val activeLocale = remember { AppLocaleManager.activeLocale() }
                    val localizedMonthName = remember(selectedMonthValue, activeLocale) {
                        Month.of(selectedMonthValue.coerceIn(1, 12))
                            .getDisplayName(TextStyle.FULL, activeLocale)
                            .replaceFirstChar { it.titlecase(activeLocale) }
                    }
                    ReportChipFlowGroup(
                        items = listOf(
                            (today.year to today.monthValue) to moCur,
                            (prevMonth.year to prevMonth.monthValue) to moPrev
                        ),
                        itemLabel = { it.second },
                        isSelected = { selectedMonthYear == it.first.first && selectedMonthValue == it.first.second },
                        onItemClick = { onChangeMonth(it.first.first, it.first.second) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = {
                            if (selectedMonthValue > 1) onChangeMonth(selectedMonthYear, selectedMonthValue - 1)
                            else onChangeMonth(selectedMonthYear - 1, 12)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.rep_month_prev_cd))
                        }
                        Text(
                            "$localizedMonthName $selectedMonthYear",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        IconButton(onClick = {
                            if (selectedMonthValue < 12) onChangeMonth(selectedMonthYear, selectedMonthValue + 1)
                            else onChangeMonth(selectedMonthYear + 1, 1)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.rep_month_next_cd))
                        }
                    }
                }

                ReportPeriodModality.YEARLY -> {
                    val yrCur = stringResource(R.string.rep_year_current, today.year)
                    val yrPrev = stringResource(R.string.rep_year_prev, today.year - 1)
                    ReportChipFlowGroup(
                        items = listOf(
                            today.year to yrCur,
                            (today.year - 1) to yrPrev
                        ),
                        itemLabel = { it.second },
                        isSelected = { selectedYearValue == it.first },
                        onItemClick = { onChangeYear(it.first) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { onChangeYear((selectedYearValue - 1).coerceAtLeast(2000)) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.rep_year_prev_cd))
                        }
                        Text(stringResource(R.string.rep_year_label, selectedYearValue), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { onChangeYear((selectedYearValue + 1).coerceAtMost(today.year + 2)) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.rep_year_next_cd))
                        }
                    }
                }

                ReportPeriodModality.CUSTOM -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.feliz.medfamilia.ui.components.MedDateSelectorField(
                            label = stringResource(R.string.rep_from_upper),
                            isoDate = customFromIso,
                            maxIsoDate = customToIso.takeIf { it.isNotBlank() },
                            onDateSelected = onChangeCustomFrom,
                            modifier = Modifier.weight(1f)
                        )
                        com.feliz.medfamilia.ui.components.MedDateSelectorField(
                            label = stringResource(R.string.rep_to_upper),
                            isoDate = customToIso,
                            minIsoDate = customFromIso.takeIf { it.isNotBlank() },
                            onDateSelected = onChangeCustomTo,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            activeRangeResult.fold(
                onSuccess = { r ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = r.displayLabel,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                onFailure = { ex ->
                    Text(
                        text = ex.message ?: stringResource(R.string.rep_invalid_range),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            )

            Button(
                onClick = onGenerate,
                enabled = !uiState.isBusy && activeRangeResult.isSuccess,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.rep_generate_btn), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PreviewAndExportPanel(
    report: GeneratedReportResult?,
    isBusy: Boolean,
    canExport: Boolean,
    onExport: (ExportFormat) -> Unit,
    canExportTreatment: Boolean = false,
    onOpenExportTreatment: () -> Unit = {},
    whatsappFormat: ExportFormat,
    onSelectWhatsAppFormat: (ExportFormat) -> Unit,
    onShareWhatsApp: () -> Unit,
    onShareTelegram: () -> Unit,
    onShareSystem: () -> Unit
) {
    if (report == null) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.rep_preview_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.rep_preview_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val context = LocalContext.current

    // Preview Card
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    if (report.reportSubtitle.isNotBlank()) {
                        Text(
                            report.reportSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(report.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(report.range.displayLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (report.cumplimientoGeneral >= 80) MedTheme.colors.successContainer else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Text(
                        "${report.cumplimientoGeneral}%",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (report.cumplimientoGeneral >= 80) MedTheme.colors.onSuccessContainer else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (report.completionSummary.isNotBlank()) {
                Surface(shape = RoundedCornerShape(10.dp), color = MedTheme.colors.successContainer) {
                    Text(
                        report.completionSummary,
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MedTheme.colors.onSuccessContainer
                    )
                }
            }

            LinearProgressIndicator(
                progress = { (report.cumplimientoGeneral / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = if (report.cumplimientoGeneral >= 80) MedTheme.colors.success else MaterialTheme.colorScheme.primary
            )

            Text("${report.scope} · ${report.filters}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (report.validationWarnings.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            stringResource(R.string.rep_integrity_warning),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        report.validationWarnings.forEach { warn ->
                            Text(
                                "• $warn",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
            if (report.treatmentSummaries.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LabelWithCounterBadge(
                            label = stringResource(R.string.rep_tr_summaries_title),
                            count = report.treatmentSummaries.size,
                            tone = CounterBadgeTone.PRIMARY,
                            size = CounterBadgeSize.COMPACT,
                            textStyle = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            textColor = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            fillTextWeight = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        report.treatmentSummaries.take(10).forEach { ts ->
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    stringResource(
                                        R.string.rep_tr_summary_line1,
                                        ts.patientName.ifBlank { stringResource(R.string.rep_not_identified) },
                                        ts.treatmentName.ifBlank { stringResource(R.string.rep_unnamed) }
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(
                                        R.string.rep_tr_summary_line2,
                                        ts.startDate.ifBlank { stringResource(R.string.rep_no_date) },
                                        ts.endDate.ifBlank { stringResource(R.string.rep_no_date) },
                                        ts.status.ifBlank { stringResource(R.string.rep_unknown) }
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (report.treatmentSummaries.size > 10) {
                            Text(
                                stringResource(R.string.rep_more_treatments, report.treatmentSummaries.size - 10),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            } else if (report.patientSummaryName.isNotBlank() || report.treatmentStartDate.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (report.patientSummaryName.isNotBlank()) {
                            Text(stringResource(R.string.rep_patient_fmt, report.patientSummaryName), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        }
                        if (report.treatmentSummaryName.isNotBlank()) {
                            Text(stringResource(R.string.rep_tr_scope_fmt, report.treatmentSummaryName), style = MaterialTheme.typography.bodySmall)
                        }
                        if (report.treatmentStartDate.isNotBlank()) {
                            Text(
                                stringResource(R.string.rep_start_end_fmt, report.treatmentStartDate, report.treatmentEndDateOrStatus),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (report.totalDurationLabel.isNotBlank()) {
                            Text(stringResource(R.string.rep_total_dur_fmt, report.totalDurationLabel), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricBox(stringResource(R.string.rep_metric_scheduled), report.totalDosis.toString(), Modifier.weight(1f))
                MetricBox(stringResource(R.string.rep_metric_completed), report.dosisTomadas.toString(), Modifier.weight(1f))
                MetricBox(stringResource(R.string.rep_metric_pending), report.dosisPendientes.toString(), Modifier.weight(1f))
                MetricBox(stringResource(R.string.rep_metric_missed), report.dosisOmitidas.toString(), Modifier.weight(1f))
            }
            if (report.dosisOmitidas > 0 || report.dosisOmitidasAuto > 0 || report.dosisOmitidasManual > 0) {
                Text(
                    text = stringResource(R.string.rep_missed_split_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricBox(stringResource(R.string.rep_metric_missed_auto), report.dosisOmitidasAuto.toString(), Modifier.weight(1f))
                    MetricBox(stringResource(R.string.rep_metric_missed_manual), report.dosisOmitidasManual.toString(), Modifier.weight(1f))
                }
            }
            if (report.reversionsCount > 0 || report.modificationsCount > 0 || report.gapPeriods.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricBox(stringResource(R.string.rep_metric_reversions), report.reversionsCount.toString(), Modifier.weight(1f))
                    MetricBox(stringResource(R.string.rep_metric_changes), report.modificationsCount.toString(), Modifier.weight(1f))
                    MetricBox(stringResource(R.string.rep_metric_gaps), report.gapPeriods.size.toString(), Modifier.weight(1f))
                }
            }

            if (report.medicamentoMasOlvidado.isNotBlank()) {
                Text(stringResource(R.string.rep_most_missed, report.medicamentoMasOlvidado), style = MaterialTheme.typography.bodySmall)
            }
            if (report.diaMasIncumplimiento.isNotBlank()) {
                Text(stringResource(R.string.rep_critical_day, report.diaMasIncumplimiento), style = MaterialTheme.typography.bodySmall)
            }
            if (report.horarioMasAfectado.isNotBlank()) {
                Text(stringResource(R.string.rep_critical_time, report.horarioMasAfectado), style = MaterialTheme.typography.bodySmall)
            }

            if (report.executiveConclusions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.rep_conclusions_title), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    report.executiveConclusions.forEach { conclusion ->
                        Text("• $conclusion", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            } else {
                Text(report.recomendacion, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    if (report.therapySummaries.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LabelWithCounterBadge(
                    label = stringResource(R.string.rep_therapy_tracking_title),
                    count = report.therapySummaries.size,
                    tone = CounterBadgeTone.TEAL,
                    size = CounterBadgeSize.STANDARD,
                    textStyle = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    fillTextWeight = true,
                    modifier = Modifier.fillMaxWidth()
                )
                report.therapySummaries.take(10).forEach { ts ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${ts.therapyName} (${ts.therapyType})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text(ts.progressLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(
                                stringResource(
                                    R.string.rep_therapy_meta,
                                    ts.patientName,
                                    ts.therapistName.ifBlank { stringResource(R.string.rep_unassigned) },
                                    ts.endDateOrStatus
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                stringResource(
                                    R.string.rep_therapy_counts,
                                    ts.completedCount,
                                    ts.plannedCount,
                                    ts.missedCount,
                                    ts.cancelledCount,
                                    ts.pendingCount
                                ),
                                style = MaterialTheme.typography.labelSmall
                            )
                            if (ts.objectives.isNotBlank()) {
                                Text(stringResource(R.string.rep_objectives_fmt, ts.objectives), style = MaterialTheme.typography.labelSmall)
                            }
                            if (ts.evolutionSummary.isNotBlank()) {
                                Text(stringResource(R.string.rep_evolution_fmt, ts.evolutionSummary), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (ts.therapistNotesSummary.isNotBlank()) {
                                Text(stringResource(R.string.rep_therapist_notes_fmt, ts.therapistNotesSummary), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (ts.costSummary.isNotBlank()) {
                                Text(stringResource(R.string.rep_finances_fmt, ts.costSummary), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }

    if (report.medicationSummaries.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabelWithCounterBadge(
                    label = stringResource(R.string.rep_med_summary_title),
                    count = report.medicationSummaries.size,
                    tone = CounterBadgeTone.PRIMARY,
                    size = CounterBadgeSize.STANDARD,
                    textStyle = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    fillTextWeight = true,
                    modifier = Modifier.fillMaxWidth()
                )
                report.medicationSummaries.take(15).forEach { m ->
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${m.medicationName} · ${m.sourceLabel}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            stringResource(
                                R.string.rep_med_line1,
                                m.startDate,
                                m.endDateOrStatus,
                                m.doseScheduleSummary.ifBlank { m.frequency }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            stringResource(
                                R.string.rep_med_line2,
                                m.completedCount,
                                m.totalRecorded,
                                m.missedCount,
                                m.reversionsCount,
                                m.currentStockLabel
                            ),
                            style = MaterialTheme.typography.labelSmall
                        )
                        HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }

    if (report.reversionsAndModifications.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabelWithCounterBadge(
                    label = stringResource(R.string.rep_incidents_title),
                    count = report.reversionsAndModifications.size,
                    tone = CounterBadgeTone.WARNING,
                    size = CounterBadgeSize.STANDARD,
                    maxLines = 2,
                    textStyle = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    fillTextWeight = true,
                    modifier = Modifier.fillMaxWidth()
                )
                report.reversionsAndModifications.take(15).forEach { ev ->
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${ev.date} ${ev.time} · ${ev.eventType}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.tertiary)
                            Text(ev.responsible, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${ev.entityName}: ${ev.previousState} -> ${ev.newState}", style = MaterialTheme.typography.bodySmall)
                        if (ev.reasonOrDetail.isNotBlank()) {
                            Text(ev.reasonOrDetail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                    }
                }
                if (report.reversionsAndModifications.size > 15) {
                    Text(
                        stringResource(R.string.rep_incidents_more, report.reversionsAndModifications.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (report.gapPeriods.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LabelWithCounterBadge(
                    label = stringResource(R.string.rep_gaps_title),
                    count = report.gapPeriods.size,
                    tone = CounterBadgeTone.NEUTRAL,
                    size = CounterBadgeSize.STANDARD,
                    textStyle = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    fillTextWeight = true,
                    modifier = Modifier.fillMaxWidth()
                )
                report.gapPeriods.take(10).forEach { g ->
                    Text(
                        stringResource(R.string.rep_gap_item, g.startDate, g.endDate, g.description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Export Options Card with Icons
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.rep_export_section_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (!canExport) {
                Text(
                    text = stringResource(R.string.rep_no_export_perm),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val exportIcons: Map<ExportFormat, ImageVector> = mapOf(
                    ExportFormat.PNG to Icons.Default.Image,
                    ExportFormat.PDF to Icons.Default.PictureAsPdf,
                    ExportFormat.EXCEL to Icons.Default.TableChart,
                    ExportFormat.CSV to Icons.Default.TableChart,
                    ExportFormat.JSON to Icons.Default.Code,
                    ExportFormat.TXT to Icons.Default.Description
                )
                ExportFormat.entries.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { fmt ->
                            OutlinedButton(
                                onClick = { onExport(fmt) },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(exportIcons[fmt] ?: Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    stringResource(exportFormatLabelRes(fmt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                if (canExportTreatment) {
                    Button(
                        onClick = onOpenExportTreatment,
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.rep_export_treatment_upper), fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Text(stringResource(R.string.rep_send_summary_title), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                ReportChipFlowGroup(
                    items = listOf(ExportFormat.PDF, ExportFormat.PNG, ExportFormat.EXCEL, ExportFormat.TXT),
                    itemLabel = { it.name },
                    isSelected = { whatsappFormat == it },
                    onItemClick = onSelectWhatsAppFormat
                )
                Button(
                    onClick = onShareWhatsApp,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = com.feliz.medfamilia.ui.theme.OnWhatsAppBrand)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.rep_share_wa_fmt, whatsappFormat.name), fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onShareTelegram,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TelegramBlue, contentColor = com.feliz.medfamilia.ui.theme.OnTelegramBrand)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.rep_share_tg_fmt, whatsappFormat.name), fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onShareSystem,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.rep_share_sys_fmt, whatsappFormat.name), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Detailed Preview Table Card
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LabelWithCounterBadge(
                label = stringResource(R.string.rep_rows_title),
                count = report.rows.size,
                tone = CounterBadgeTone.PRIMARY,
                size = CounterBadgeSize.STANDARD,
                showZero = true,
                textStyle = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                fillTextWeight = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (report.rows.isEmpty()) {
                Text(
                    stringResource(R.string.rep_rows_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                report.rows.take(25).forEach { row ->
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${row.date} · ${row.time} · ${row.entryType}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                row.status,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    row.isRevision -> MaterialTheme.colorScheme.tertiary
                                    row.status.contains("Tomad", true) || row.status.contains("Complet", true) -> MedTheme.colors.success
                                    row.status.contains("Omit", true) || row.status.contains("Cancel", true) -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                        val detailSuffix = if (row.doseDetail.isNotBlank()) " (${row.doseDetail})" else ""
                        Text("${row.patient} · ${row.treatment} / ${row.medication}$detailSuffix", style = MaterialTheme.typography.bodySmall)
                        Text(
                            stringResource(R.string.rep_responsible_fmt, row.responsible) +
                                if (row.observation.isNotBlank()) stringResource(R.string.rep_obs_suffix, row.observation) else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
                    }
                }
                if (report.rows.size > 25) {
                    Text(
                        stringResource(R.string.rep_rows_more, report.rows.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SchedulesTabContent(
    uiState: ReportScreenUiState,
    canExportOrSchedule: Boolean,
    onToggleManagedFrequency: (ReportFrequency, Boolean) -> Unit,
    onChangeManagedTime: (ReportFrequency, String) -> Unit,
    onChangeManagedFormat: (ReportFrequency, ExportFormat) -> Unit,
    onAddSchedule: () -> Unit,
    onEditSchedule: (ReportScheduleConfig) -> Unit,
    onToggleSchedule: (ReportScheduleConfig, Boolean) -> Unit,
    onRunNow: (ReportScheduleConfig) -> Unit,
    onDelete: (ReportScheduleConfig) -> Unit
) {
    val context = LocalContext.current
    val customSchedules = remember(uiState.schedules) {
        uiState.schedules.filterNot { ReportScheduleEvaluator.isManagedAutoTreatmentSchedule(it) }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AutoTreatmentReportsSection(
            schedules = uiState.schedules,
            currentUserId = uiState.currentUserId,
            activeTimeZoneId = ZoneId.systemDefault().id,
            onToggleFrequency = onToggleManagedFrequency,
            onChangeTime = onChangeManagedTime,
            onChangeFormat = onChangeManagedFormat,
            onRunNow = onRunNow
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Text(
            text = stringResource(R.string.rep_custom_schedules_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )

        if (canExportOrSchedule) {
            Button(
                onClick = onAddSchedule,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.rep_new_schedule_btn), fontWeight = FontWeight.SemiBold)
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Text(
                    text = stringResource(R.string.rep_no_schedule_perm),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (customSchedules.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.rep_no_custom_schedules_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.rep_no_custom_schedules_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            customSchedules.forEach { s ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.name.ifBlank { stringResource(R.string.rep_scheduled_default) }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                val freqLabel = stringResource(reportFrequencyLabelRes(ReportScheduleEvaluator.parseFrequency(s.frequency)))
                                val monthInfo = when {
                                    s.frequency.equals(ReportFrequency.MONTHLY.name, ignoreCase = true) &&
                                        s.selectedYear >= 2000 && s.selectedMonth in 1..12 ->
                                        " · ${s.selectedMonth.toString().padStart(2, '0')}/${s.selectedYear}"
                                    s.frequency.equals(ReportFrequency.MONTHLY.name, ignoreCase = true) ->
                                        stringResource(R.string.rep_monthly_day_fmt, s.monthlyDayOfMonth) +
                                            if (s.reportPreviousMonth) stringResource(R.string.rep_prev_month_suffix) else ""
                                    else -> ""
                                }
                                Text(
                                    "$freqLabel$monthInfo · ${s.executionTime} · ${s.module} · ${s.exportFormat}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = s.enabled,
                                enabled = canExportOrSchedule,
                                onCheckedChange = { onToggleSchedule(s, it) }
                            )
                        }
                        if (s.recipients.isNotEmpty()) {
                            Text(
                                stringResource(R.string.rep_recipients_fmt, s.recipients.joinToString()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (s.lastRunMessage.isNotBlank()) {
                            Text(
                                stringResource(
                                    R.string.rep_last_run_fmt,
                                    localizedReportStatusLabel(context, s.lastRunStatus),
                                    s.lastRunMessage
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = when (s.lastRunStatus) {
                                    "EXITOSO" -> MedTheme.colors.success
                                    "ERROR" -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (canExportOrSchedule) {
                                TextButton(onClick = { onRunNow(s) }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.rep_run_now_btn))
                                }
                                TextButton(onClick = { onEditSchedule(s) }) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.rep_edit_btn))
                                }
                                TextButton(onClick = { onDelete(s) }) {
                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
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
private fun HistoryTabContent(
    entries: List<ReportHistoryEntry>,
    onSelectEntry: (ReportHistoryEntry) -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (entries.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(stringResource(R.string.rep_hist_empty_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.rep_hist_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            entries.forEach { e ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectEntry(e) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                e.title.ifBlank { stringResource(R.string.rep_default_title) },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = when (e.status) {
                                    "EXPORTADO", "EXITOSO", "GENERADO" -> MedTheme.colors.successContainer
                                    "ERROR" -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = when (e.status) {
                                    "EXPORTADO", "EXITOSO", "GENERADO" -> MedTheme.colors.onSuccessContainer
                                    "ERROR" -> MaterialTheme.colorScheme.onErrorContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            ) {
                                Text(
                                    localizedReportStatusLabel(context, e.status),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Text("${e.module} · ${e.periodLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            stringResource(R.string.rep_hist_meta, e.exportFormat, e.compliancePercent, e.totalRecords),
                            style = MaterialTheme.typography.labelSmall
                        )
                        if (e.fileName.isNotBlank()) {
                            Text(stringResource(R.string.rep_hist_file, e.fileName), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${e.generatedAtDisplay} · ${stringResource(if (e.isAutomatic) R.string.rep_origin_auto else R.string.rep_origin_manual)} · ${e.generatedBy}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.rep_view_detail_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ReportChipFlowGroup(
    items: List<T>,
    itemLabel: (T) -> String,
    isSelected: (T) -> Boolean,
    onItemClick: (T) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items.forEach { item ->
            FilterChip(
                selected = isSelected(item),
                onClick = { onItemClick(item) },
                label = {
                    Text(
                        text = itemLabel(item),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}
