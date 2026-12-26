package com.feliz.medfamilia.ui.screens

import android.util.Log
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.BadgedNavIcon
import com.feliz.medfamilia.ui.components.ConfirmRevertDialog
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.MedicationDetailModal
import com.feliz.medfamilia.ui.components.MedicationTypeIcon
import com.feliz.medfamilia.ui.components.TreatmentCompletedDialog
import com.feliz.medfamilia.ui.components.TreatmentProgressBarBlock
import com.feliz.medfamilia.ui.components.UserAvatar
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedCard
import com.feliz.medfamilia.ui.components.designsystem.MedDangerButton
import com.feliz.medfamilia.ui.components.designsystem.MedEmptyState
import com.feliz.medfamilia.ui.components.designsystem.MedIconButton
import com.feliz.medfamilia.ui.components.designsystem.MedLoadingState
import com.feliz.medfamilia.ui.components.designsystem.MedMessageBanner
import com.feliz.medfamilia.ui.components.designsystem.MedNavRow
import com.feliz.medfamilia.ui.components.designsystem.MedOfflineState
import com.feliz.medfamilia.ui.components.designsystem.MedOutlinedButton
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedSectionHeader
import com.feliz.medfamilia.ui.components.designsystem.MedStatCard
import com.feliz.medfamilia.ui.components.designsystem.MedStatusBadge
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedDimens
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.ui.viewmodel.HomeUiState
import com.feliz.medfamilia.ui.viewmodel.HomeViewModel
import com.feliz.medfamilia.ui.viewmodel.HomeViewModelFactory
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModel
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModelFactory
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.MedicationDetailFormatter
import com.feliz.medfamilia.util.NotificationHistory
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TreatmentComplianceStatus
import com.feliz.medfamilia.util.TreatmentProgressCalculator
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    patientId: String,
    onLogout: () -> Unit,
    onOpenDrawer: () -> Unit,
    onTreatmentClick: (String) -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    viewModel: HomeViewModel = viewModel(factory = HomeViewModelFactory(LocalContext.current)),
    treatmentViewModel: TreatmentViewModel = viewModel(factory = TreatmentViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    val treatmentState by treatmentViewModel.uiState.collectAsState()
    val unreadNotifCount by NotificationHistory.unreadCountFlow.collectAsState()
    val context = LocalContext.current
    val semantic = MedTheme.colors

    var showLogoutDialog by remember { mutableStateOf(false) }

    uiState.completedTreatmentEvent?.let { completedTreatment ->
        TreatmentCompletedDialog(
            treatment = completedTreatment,
            onDismiss = {
                viewModel.dismissCompletionCelebration()
                treatmentViewModel.loadTreatments()
            }
        )
    }

    LaunchedEffect(patientId) {
        Log.d("HomeScreen", "LaunchedEffect: loadData patientId=$patientId")
        viewModel.loadData(patientId)
        treatmentViewModel.refreshFromHome()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, patientId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadData(patientId, silent = viewModel.uiState.value.user != null)
                treatmentViewModel.refreshFromHome()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Reevaluar cada minuto por si una toma programada hoy acaba de vencer.
    LaunchedEffect(treatmentState.treatments) {
        while (true) {
            delay(60_000)
            treatmentViewModel.recalculateComplianceNow()
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                Icon(MedIcons.Logout, contentDescription = null, tint = semantic.danger)
            },
            title = {
                Text(stringResource(R.string.logout_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(stringResource(R.string.logout_confirm_message))
            },
            confirmButton = {
                MedDangerButton(
                    text = stringResource(R.string.action_exit),
                    icon = MedIcons.Logout,
                    onClick = {
                        showLogoutDialog = false
                        SoundManager.playClick(context)
                        onLogout()
                    }
                )
            },
            dismissButton = {
                MedTextButton(
                    text = stringResource(R.string.action_cancel),
                    icon = MedIcons.Close,
                    onClick = {
                        SoundManager.playClick(context)
                        showLogoutDialog = false
                    }
                )
            }
        )
    }

    AppBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        MedIconButton(
                            icon = MedIcons.Menu,
                            contentDescription = stringResource(R.string.nav_open_menu),
                            tint = MaterialTheme.colorScheme.onSurface,
                            onClick = {
                                SoundManager.playClick(context)
                                onOpenDrawer()
                            }
                        )
                    },
                    title = {
                        Text(
                            text = "MedFamily",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                SoundManager.playClick(context)
                                onOpenNotifications()
                            },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            BadgedNavIcon(
                                count = unreadNotifCount,
                                tone = CounterBadgeTone.ALERT,
                                badgeBorderColor = MaterialTheme.colorScheme.surface
                            ) {
                                Icon(
                                    MedIcons.Notifications,
                                    contentDescription = stringResource(R.string.nav_notifications)
                                )
                            }
                        }
                        ContextualHelpIcon(
                            topic = HelpTopic.HOME_DASHBOARD,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                        MedIconButton(
                            icon = MedIcons.Logout,
                            contentDescription = stringResource(R.string.action_logout),
                            tint = semantic.danger,
                            onClick = {
                                SoundManager.playClick(context)
                                showLogoutDialog = true
                            }
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            containerColor = Color.Transparent
        ) { padding ->

            when {
                !uiState.isConnected -> {
                    Log.d("HomeRender", "branch=no_connection")
                    MedOfflineState(
                        onRetry = {
                            SoundManager.playClick(context)
                            viewModel.loadData(patientId)
                            treatmentViewModel.refreshFromHome()
                        },
                        modifier = Modifier.fillMaxSize().padding(padding)
                    )
                }

                uiState.isLoading || (treatmentState.isLoading && treatmentState.treatments.isEmpty()) -> {
                    Log.d("HomeRender", "branch=loading isLoading=${uiState.isLoading} treatLoading=${treatmentState.isLoading} meds=${uiState.medications.size} logs=${uiState.logs.size}")
                    MedLoadingState(
                        message = stringResource(R.string.home_loading),
                        modifier = Modifier.fillMaxSize().padding(padding)
                    )
                }

                uiState.logs.isEmpty() && treatmentState.treatments.isEmpty() && !treatmentState.isProgressLoading -> {
                    Log.d("HomeRender", "branch=empty logs=${uiState.logs.size} treatments=${treatmentState.treatments.size}")
                    MedEmptyState(
                        icon = MedIcons.Medication,
                        title = stringResource(R.string.home_empty_title),
                        subtitle = stringResource(R.string.home_empty_subtitle),
                        modifier = Modifier.fillMaxSize().padding(padding)
                    )
                }

                else -> {
                    Log.d("HomeRender", "branch=content meds=${uiState.medications.size} logs=${uiState.logs.size} treatments=${treatmentState.treatments.size}")
                    val hasTreatments = treatmentState.treatments.isNotEmpty()
                    val hasPersonal = uiState.personalLogs.isNotEmpty()
                    val hasFamily = uiState.familyLogs.isNotEmpty()
                    val hasMedications = hasPersonal || hasFamily
                    val showSections = hasPersonal && hasFamily

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (uiState.offlineDoseActions.isNotEmpty()) {
                            item(key = "home_offline_queue") {
                                com.feliz.medfamilia.ui.components.OfflineDoseQueueBanner(
                                    actions = uiState.offlineDoseActions,
                                    onRetry = { viewModel.retryOfflineAction(it) },
                                    onDismiss = { viewModel.dismissOfflineAction(it) }
                                )
                            }
                        }
                        item {
                            val userName = uiState.user?.nombre?.takeIf { it.isNotBlank() }
                            val currentUsername = uiState.user?.username.orEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                UserAvatar(user = uiState.user, size = 46.dp)
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (userName != null) stringResource(R.string.home_greeting_user, userName) else stringResource(R.string.home_greeting_default),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        itemVerticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = DateTimeUtils.getTodayString(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (currentUsername.isNotBlank()) {
                                            Text(
                                                text = "@$currentUsername",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            val totalMeds = uiState.medications.size + treatmentState.homeTreatmentMedsCount
                            val activeTreatments = treatmentState.treatments.size
                            val standaloneTotal = uiState.logs.size
                            val standaloneCompleted = uiState.logs.count {
                                TreatmentProgressCalculator.isCompletedEstado(it.estado)
                            }
                            val standalonePending = uiState.logs.count {
                                TreatmentProgressCalculator.isPendingEstado(it.estado)
                            }
                            val standaloneMissed = uiState.logs.count {
                                TreatmentProgressCalculator.isOmittedEstado(it.estado)
                            }
                            val activeMedsCount = uiState.medications.count { it.activo } + treatmentState.homeActiveTreatmentMedsCount

                            val summary = treatmentState.homeTodayComplianceSummary
                            val complianceLoading = treatmentState.isLoading ||
                                treatmentState.isProgressLoading ||
                                (summary == null && activeTreatments > 0)
                            val resolvedSummary = summary
                            val isEvaluable = !complianceLoading &&
                                resolvedSummary != null &&
                                resolvedSummary.status == TreatmentComplianceStatus.EVALUABLE
                            val compliancePct = if (isEvaluable && resolvedSummary != null) {
                                resolvedSummary.percentage.coerceIn(0, 100)
                            } else 0
                            val animatedComplianceFraction by animateFloatAsState(
                                targetValue = if (isEvaluable) (compliancePct / 100f).coerceIn(0f, 1f) else 0f,
                                animationSpec = tween(durationMillis = 450),
                                label = "home_treatment_compliance"
                            )

                            val completedDisplay = standaloneCompleted + (resolvedSummary?.completedEvents ?: 0)
                            val pendingDisplay = standalonePending + (resolvedSummary?.pendingDueEvents ?: 0)
                            val missedDisplay = standaloneMissed + (resolvedSummary?.omittedEvents ?: 0)
                            val fontScale = LocalDensity.current.fontScale

                            val isDark = MedTheme.isDark
                            val summaryCardBg = lerp(
                                MaterialTheme.colorScheme.surface,
                                MaterialTheme.colorScheme.primaryContainer,
                                if (isDark) 0.28f else 0.34f
                            )
                            val progressTrackBg = lerp(
                                MaterialTheme.colorScheme.surface,
                                MaterialTheme.colorScheme.surfaceVariant,
                                if (isDark) 0.65f else 0.55f
                            )

                            MedCard(
                                containerColor = summaryCardBg,
                                borderColor = semantic.brandBlue.copy(alpha = if (isDark) 0.36f else 0.24f),
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val stackSummaryHeader = maxWidth < 310.dp || fontScale >= 1.15f
                                    val statusBadgeContent: @Composable () -> Unit = {
                                        when {
                                            complianceLoading -> {
                                                MedStatusBadge(
                                                    label = stringResource(R.string.home_badge_calculating),
                                                    icon = MedIcons.Schedule,
                                                    tone = MedBadgeTone.INFO
                                                )
                                            }
                                            isEvaluable -> {
                                                MedStatusBadge(
                                                    label = stringResource(R.string.home_badge_compliance, compliancePct),
                                                    icon = if (compliancePct >= 80) MedIcons.CheckCircle else MedIcons.Schedule,
                                                    tone = if (compliancePct >= 80) MedBadgeTone.SUCCESS else MedBadgeTone.INFO
                                                )
                                            }
                                            resolvedSummary?.status == TreatmentComplianceStatus.NO_DUE_EVENTS_YET -> {
                                                MedStatusBadge(
                                                    label = stringResource(R.string.home_badge_no_due),
                                                    icon = MedIcons.Schedule,
                                                    tone = MedBadgeTone.NEUTRAL
                                                )
                                            }
                                            resolvedSummary?.status == TreatmentComplianceStatus.NO_SCHEDULE_OR_PRN -> {
                                                MedStatusBadge(
                                                    label = if (resolvedSummary.prnAdministrationsCount > 0) stringResource(R.string.home_badge_prn) else stringResource(R.string.home_badge_no_schedule),
                                                    icon = MedIcons.Info,
                                                    tone = MedBadgeTone.NEUTRAL
                                                )
                                            }
                                            else -> {
                                                MedStatusBadge(
                                                    label = stringResource(R.string.home_badge_no_treatments),
                                                    icon = MedIcons.Info,
                                                    tone = MedBadgeTone.NEUTRAL
                                                )
                                            }
                                        }
                                    }
                                    if (stackSummaryHeader) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.home_summary_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            statusBadgeContent()
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(R.string.home_summary_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )
                                            statusBadgeContent()
                                        }
                                    }
                                }

                                Spacer(Modifier.height(2.dp))

                                if (complianceLoading) {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(CircleShape),
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = progressTrackBg
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        progress = { animatedComplianceFraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(CircleShape),
                                        color = when {
                                            !isEvaluable -> MaterialTheme.colorScheme.outlineVariant
                                            compliancePct >= 80 -> semantic.brandEmerald
                                            else -> MaterialTheme.colorScheme.primary
                                        },
                                        trackColor = progressTrackBg
                                    )
                                }

                                val complianceDetailText = when {
                                    complianceLoading -> stringResource(R.string.home_compliance_calculating)
                                    isEvaluable && resolvedSummary != null -> buildString {
                                        append(stringResource(R.string.home_compliance_progress, resolvedSummary.completedEvents, resolvedSummary.dueScheduledEvents))
                                        if (resolvedSummary.futureScheduledEvents > 0) {
                                            append(stringResource(R.string.home_compliance_future_suffix, resolvedSummary.futureScheduledEvents))
                                        }
                                    }
                                    resolvedSummary?.status == TreatmentComplianceStatus.NO_DUE_EVENTS_YET ->
                                        pluralStringResource(R.plurals.home_future_doses_today, resolvedSummary.futureScheduledEvents, resolvedSummary.futureScheduledEvents)
                                    resolvedSummary?.status == TreatmentComplianceStatus.NO_SCHEDULE_OR_PRN ->
                                        if (resolvedSummary.prnAdministrationsCount > 0) {
                                            stringResource(R.string.home_compliance_prn_count, resolvedSummary.prnAdministrationsCount)
                                        } else {
                                            stringResource(R.string.home_compliance_no_pending)
                                        }
                                    else -> stringResource(R.string.home_compliance_no_treatments)
                                }
                                Text(
                                    text = complianceDetailText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (standaloneTotal > 0) {
                                    Text(
                                        text = stringResource(R.string.home_standalone_progress, standaloneCompleted, standaloneTotal),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 2.dp),
                                    color = semantic.subtleDivider
                                )

                                val stats = listOf(
                                    DashboardStatItem(stringResource(R.string.home_stat_medications), totalMeds.toString(), MedIcons.Medication, semantic.brandBlue),
                                    DashboardStatItem(stringResource(R.string.home_stat_treatments), activeTreatments.toString(), MedIcons.Treatment, semantic.brandEmerald),
                                    DashboardStatItem(stringResource(R.string.home_stat_active), activeMedsCount.toString(), MedIcons.EventAvailable, semantic.brandSky),
                                    DashboardStatItem(stringResource(R.string.home_stat_completed), completedDisplay.toString(), MedIcons.CheckCircle, semantic.success),
                                    DashboardStatItem(stringResource(R.string.home_stat_pending), pendingDisplay.toString(), MedIcons.Schedule, semantic.warning),
                                    DashboardStatItem(stringResource(R.string.home_stat_missed), missedDisplay.toString(), MedIcons.Cancel, semantic.danger)
                                )
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val columns = when {
                                        maxWidth >= 520.dp && fontScale < 1.2f -> 3
                                        maxWidth < 210.dp -> 1
                                        else -> 2
                                    }
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        stats.chunked(columns).forEach { rowItems ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(IntrinsicSize.Max),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                rowItems.forEach { stat ->
                                                    DashboardStatTile(
                                                        label = stat.label,
                                                        value = stat.value,
                                                        icon = stat.icon,
                                                        accentColor = stat.accentColor,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .fillMaxHeight()
                                                    )
                                                }
                                                repeat(columns - rowItems.size) {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (unreadNotifCount > 0) {
                            item {
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                                    border = BorderStroke(1.dp, semantic.cardBorder),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                                ) {
                                    MedNavRow(
                                        icon = MedIcons.NotificationsActive,
                                        title = stringResource(R.string.home_recent_notifications),
                                        subtitle = stringResource(R.string.home_recent_notifications_sub),
                                        tint = semantic.brandBlue,
                                        badgeCount = unreadNotifCount,
                                        badgeTone = CounterBadgeTone.ALERT,
                                        showDivider = false,
                                        onClick = {
                                            SoundManager.playClick(context)
                                            onOpenNotifications()
                                        }
                                    )
                                }
                            }
                        }

                        if (hasTreatments) {
                            item {
                                MedSectionHeader(
                                    title = stringResource(R.string.home_section_treatments),
                                    leadingIcon = MedIcons.Treatment,
                                    accentColor = semantic.brandEmerald
                                )
                            }
                            items(treatmentState.treatments, key = { it.treatmentId }) { treatment ->
                                val isFamily = treatment.familyId.isNotBlank()
                                val progress = treatmentState.treatmentProgressMap[treatment.treatmentId]
                                MedCard(
                                    onClick = { onTreatmentClick(treatment.treatmentId) },
                                    contentPadding = PaddingValues(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(MaterialTheme.shapes.medium)
                                                .background(
                                                    (if (treatment.estado.equals("Completado", ignoreCase = true)) semantic.success
                                                    else MaterialTheme.colorScheme.primary).copy(alpha = 0.14f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                MedIcons.Treatment,
                                                contentDescription = null,
                                                tint = if (treatment.estado.equals("Completado", ignoreCase = true)) semantic.success else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = treatment.nombre,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (treatment.patientName.isNotBlank()) {
                                                Text(
                                                    text = treatment.patientName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val (statusTone, statusIcon) = com.feliz.medfamilia.ui.components.treatmentStatusBadgeSpec(treatment.estado)
                                        MedStatusBadge(
                                            label = AppLocaleManager.localizedStatusLabel(context, treatment.estado),
                                            icon = statusIcon,
                                            tone = statusTone
                                        )
                                        MedStatusBadge(
                                            label = if (isFamily) stringResource(R.string.home_scope_family) else stringResource(R.string.home_scope_personal),
                                            icon = if (isFamily) MedIcons.Family else MedIcons.Person,
                                            tone = if (isFamily) MedBadgeTone.FAMILY else MedBadgeTone.NEUTRAL
                                        )
                                    }
                                    if (progress != null) {
                                        HorizontalDivider(color = semantic.subtleDivider)
                                        TreatmentProgressBarBlock(
                                            treatment = treatment,
                                            progress = progress,
                                            compact = true
                                        )
                                    } else if (treatmentState.isProgressLoading) {
                                        HorizontalDivider(color = semantic.subtleDivider)
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(CircleShape),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    }
                                }
                            }
                            if (hasMedications) {
                                item { HorizontalDivider(color = semantic.subtleDivider) }
                            }
                        }

                        if (hasMedications) {
                            if (showSections) {
                                if (hasPersonal) {
                                    item {
                                        MedSectionHeader(
                                            title = stringResource(R.string.home_section_your_meds),
                                            subtitle = DateTimeUtils.getTodayString(),
                                            leadingIcon = MedIcons.Medication,
                                            accentColor = semantic.brandBlue
                                        )
                                    }
                                    items(uiState.personalLogs, key = { it.logId }) { log ->
                                        MedicationCardLog(log, uiState, viewModel, patientId)
                                    }
                                    item { Spacer(modifier = Modifier.height(6.dp)) }
                                }
                                if (hasFamily) {
                                    item {
                                        MedSectionHeader(
                                            title = stringResource(R.string.home_section_family_meds),
                                            leadingIcon = MedIcons.Family,
                                            accentColor = semantic.brandEmerald
                                        )
                                    }
                                    items(uiState.familyLogs, key = { it.logId }) { log ->
                                        MedicationCardLog(log, uiState, viewModel, patientId)
                                    }
                                }
                            } else {
                                item {
                                    MedSectionHeader(
                                        title = stringResource(R.string.home_section_today_meds),
                                        subtitle = DateTimeUtils.getTodayString(),
                                        leadingIcon = MedIcons.Medication,
                                        accentColor = semantic.brandBlue
                                    )
                                }
                                items(uiState.logs, key = { it.logId }) { log ->
                                    MedicationCardLog(log, uiState, viewModel, patientId)
                                }
                            }
                        }
                    }
                }
            }

            uiState.error?.let { errMsg ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    MedMessageBanner(message = errMsg, tone = MedBadgeTone.DANGER)
                }
            }
        }
    }
}

private data class DashboardStatItem(
    val label: String,
    val value: String,
    val icon: ImageVector,
    val accentColor: Color
)

@Composable
private fun DashboardStatTile(
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val isDark = MedTheme.isDark
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(MedDimens.borderWidth, MedTheme.colors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(accentColor.copy(alpha = if (isDark) 0.22f else 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

@Composable
fun MedicationCard(
    log: MedicationLog,
    medicationName: String,
    medicationDose: String,
    medicationTipo: String,
    stockDisponible: Boolean,
    stockCantidad: Double,
    markedByName: String?,
    inventoryPrivate: Boolean = false,
    canMarkTaken: Boolean = true,
    canMarkNotTaken: Boolean = true,
    canRevert: Boolean = true,
    offlineStatus: com.feliz.medfamilia.util.OfflineDoseStatus? = null,
    onMarkTaken: (customHoraReal: String?, offScheduleReason: String?) -> Unit,
    onMarkRazon: (String) -> Unit,
    onUndo: () -> Unit,
    onInspectMedication: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    com.feliz.medfamilia.ui.components.MedicationDoseCard(
        log = log,
        medicationName = medicationName,
        medicationDose = medicationDose,
        medicationTipo = medicationTipo,
        stockDisponible = stockDisponible,
        stockCantidad = stockCantidad,
        markedByName = markedByName,
        inventoryPrivate = inventoryPrivate,
        canMarkTaken = canMarkTaken,
        canMarkNotTaken = canMarkNotTaken,
        canRevert = canRevert,
        offlineStatus = offlineStatus,
        onMarkTaken = onMarkTaken,
        onMarkRazon = onMarkRazon,
        onUndo = onUndo,
        onInspectMedication = onInspectMedication,
        modifier = modifier
    )
}

@Composable
private fun MedicationCardLog(
    log: MedicationLog,
    uiState: HomeUiState,
    viewModel: HomeViewModel,
    patientId: String
) {
    val context = LocalContext.current
    val stockDisponible = uiState.medicationStock[log.medicationId] != false
    val stockCantidad = uiState.medicationCantidades[log.medicationId] ?: 0.0
    val tipo = uiState.medicationTipos[log.medicationId] ?: ""
    val medName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, uiState.medicationNames[log.medicationId])
    val responsibleName = uiState.userNames[log.userId] ?: ""
    var showRevertDialog by remember { mutableStateOf(false) }
    var showDetailModal by remember { mutableStateOf(false) }

    if (showDetailModal) {
        val repo = remember { com.feliz.medfamilia.data.repository.FirebaseRepository() }
        var historyBundle by remember(log.medicationId, log.familyId) {
            mutableStateOf<com.feliz.medfamilia.util.MedicationQuickHistoryBundle?>(null)
        }
        var historyLoading by remember(log.medicationId, log.familyId) { mutableStateOf(true) }
        LaunchedEffect(log.medicationId, log.familyId) {
            historyLoading = true
            historyBundle = com.feliz.medfamilia.util.MedicationDetailLoader.loadStandaloneMedicationHistory(
                repository = repo,
                familyId = log.familyId,
                medicationId = log.medicationId,
                permsMap = uiState.familyPermissionsMap
            )
            historyLoading = false
        }
        val medObj = uiState.medications.find { it.medicationId == log.medicationId }
            ?: historyBundle?.archivedStandaloneMedication
        val canViewHist = historyBundle?.canViewHistory ?: run {
            val ctx = if (log.familyId.isNotBlank()) uiState.familyPermissionsMap[log.familyId] else null
            log.familyId.isBlank() || (ctx != null && (ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.medViewHistory)))
        }
        val mergedNames = remember(uiState.userNames, historyBundle?.userNames) {
            uiState.userNames + historyBundle?.userNames.orEmpty()
        }
        val medInfo = MedicationDetailFormatter.fromStandaloneMedication(
            medicationId = log.medicationId,
            medication = medObj,
            schedules = uiState.medicationSchedules[log.medicationId].orEmpty(),
            patientName = uiState.user?.nombre,
            log = log,
            fallbackName = medName,
            fallbackTipo = tipo,
            fallbackStock = stockCantidad,
            historyLogs = historyBundle?.historyLogs.orEmpty(),
            stockMovements = historyBundle?.stockMovements.orEmpty(),
            userNames = mergedNames,
            canViewHistory = canViewHist,
            isHistoryLoading = historyLoading
        )
        MedicationDetailModal(
            info = medInfo,
            onDismiss = { showDetailModal = false }
        )
    }

    if (showRevertDialog) {
        ConfirmRevertDialog(
            log = log,
            patientName = uiState.user?.nombre.orEmpty(),
            medicationName = medName,
            responsibleUserName = responsibleName,
            onConfirm = { reason ->
                showRevertDialog = false
                SoundManager.playUndo(context)
                viewModel.undoMark(log, patientId, reason)
            },
            onDismiss = { showRevertDialog = false }
        )
    }

    val famCtx = if (log.familyId.isNotBlank()) uiState.familyPermissionsMap[log.familyId] else null
    val permCanTaken = famCtx == null || famCtx.isPrimaryAdmin || famCtx.permissions.medMarkTaken
    val permCanNotTaken = famCtx == null || famCtx.isPrimaryAdmin || famCtx.permissions.medMarkNotTaken
    val permCanRevert = famCtx == null || famCtx.isPrimaryAdmin || famCtx.permissions.medRevertAdministration

    MedicationCard(
        log = log,
        medicationName = medName,
        medicationDose = uiState.medicationDoses[log.medicationId] ?: "",
        medicationTipo = tipo,
        stockDisponible = stockDisponible,
        stockCantidad = stockCantidad,
        markedByName = uiState.userNames[log.userId],
        canMarkTaken = permCanTaken,
        canMarkNotTaken = permCanNotTaken,
        canRevert = permCanRevert,
        offlineStatus = uiState.offlineDoseActions.lastOrNull { it.logId == log.logId }?.status,
        onMarkTaken = { customHora, reason -> SoundManager.playTaken(context); viewModel.markAsTaken(log, customHora, reason) },
        onMarkRazon = { razon -> SoundManager.playNotTaken(context); viewModel.markRazon(log, razon) },
        onUndo = { showRevertDialog = true },
        onInspectMedication = { SoundManager.playClick(context); showDetailModal = true }
    )
}

@Composable
fun RazonDialog(
    medicationName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val razones = listOf(
        "Agotado" to stringResource(R.string.home_reason_out_of_stock),
        "Se olvidó" to stringResource(R.string.home_reason_forgot),
        "Efecto secundario" to stringResource(R.string.home_reason_side_effect),
        "Otro" to stringResource(R.string.home_reason_other)
    )
    var selectedRazon by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = { Icon(MedIcons.Cancel, contentDescription = null, tint = MedTheme.colors.danger) },
        title = {
            Text(
                stringResource(R.string.home_reason_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                Text(
                    text = medicationName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                razones.forEach { (rawReason, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable { selectedRazon = rawReason }
                            .background(
                                if (selectedRazon == rawReason)
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                else
                                    Color.Transparent
                            )
                            .padding(4.dp)
                    ) {
                        RadioButton(
                            selected = selectedRazon == rawReason,
                            onClick = { selectedRazon = rawReason }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            MedPrimaryButton(
                text = stringResource(R.string.action_confirm),
                icon = MedIcons.Confirm,
                enabled = selectedRazon.isNotEmpty(),
                onClick = {
                    if (selectedRazon.isNotEmpty()) onConfirm(selectedRazon)
                }
            )
        },
        dismissButton = {
            MedTextButton(
                text = stringResource(R.string.action_cancel),
                icon = MedIcons.Close,
                onClick = {
                    SoundManager.playClick(context)
                    onDismiss()
                }
            )
        }
    )
}
