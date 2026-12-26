package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import android.util.Log
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentShareRequest
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CatalogOrganizationToolbar
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.components.CircularCounterBadge
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.BadgedNavIcon
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.MedicalExportSheetDialog
import com.feliz.medfamilia.ui.components.TreatmentAdvancedFilterPanel
import com.feliz.medfamilia.ui.components.TreatmentProgressBarBlock
import com.feliz.medfamilia.ui.components.TreatmentShareRejectReasonDialog
import com.feliz.medfamilia.ui.components.TreatmentShareRequestDetailDialog
import com.feliz.medfamilia.ui.components.TreatmentShareRequestStatusChip
import com.feliz.medfamilia.ui.components.TreatmentShareRequestsCenterDialog
import com.feliz.medfamilia.ui.components.formatRequestTimestamp
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModel
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModelFactory
import com.feliz.medfamilia.util.CatalogViewMode
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.ExportPermissionGuard
import com.feliz.medfamilia.util.MedicalExportKind
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TreatmentDisplayItem
import com.feliz.medfamilia.util.TreatmentExportScope
import com.feliz.medfamilia.util.TreatmentPolicies
import com.feliz.medfamilia.util.TreatmentProgress
import com.feliz.medfamilia.util.TreatmentTimeCalculator
import kotlinx.coroutines.delay
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreatmentListScreen(
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onTreatmentClick: (String) -> Unit,
    onAddTreatment: () -> Unit,
    onEditTreatment: (String) -> Unit = {},
    viewModel: TreatmentViewModel = viewModel(factory = TreatmentViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    var showDeleteDialog by remember { mutableStateOf<Treatment?>(null) }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var showRequestsCenter by remember { mutableStateOf(false) }
    var inspectRequest by remember { mutableStateOf<TreatmentShareRequest?>(null) }
    var rejectReasonTarget by remember { mutableStateOf<TreatmentShareRequest?>(null) }
    var reqProcessing by remember { mutableStateOf(false) }
    val repository = remember { FirebaseRepository() }
    val currentUserId = remember { repository.getCurrentUserId() ?: "" }
    var today by remember { mutableStateOf(LocalDate.now()) }
    var authorizedPatients by remember { mutableStateOf<List<Patient>>(emptyList()) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportInitialScope by remember { mutableStateOf(TreatmentExportScope.ALL_ACCESSIBLE) }
    var exportTreatmentId by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        authorizedPatients = runCatching { repository.getAuthorizedPatientsForUser(includeArchived = true) }.getOrDefault(emptyList())
        while (true) {
            today = LocalDate.now()
            delay(60_000)
        }
    }

    val exportableTreatments = remember(uiState.treatments, uiState.archivedTreatments, uiState.familyPermissionsMap, currentUserId) {
        ExportPermissionGuard.filterAuthorizedTreatments(
            treatments = (uiState.treatments + uiState.archivedTreatments).distinctBy { it.treatmentId },
            permsMap = uiState.familyPermissionsMap,
            currentUid = currentUserId
        )
    }
    val exportablePatients = remember(authorizedPatients, uiState.familyPermissionsMap, currentUserId) {
        ExportPermissionGuard.filterAuthorizedPatients(authorizedPatients, uiState.familyPermissionsMap, currentUserId)
    }

    LaunchedEffect(Unit) {
        Log.d("TreatmentList", "LaunchedEffect: loadTreatments")
        viewModel.loadTreatments()
    }

    val availablePatients = remember(uiState.allTreatmentDisplayItems) {
        uiState.allTreatmentDisplayItems
            .map { it.treatment.patientName.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val availableMedications = remember(uiState.allTreatmentDisplayItems) {
        uiState.allTreatmentDisplayItems
            .flatMap { it.medicationNames }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val isArchivedView = uiState.filterState.statusCategory == "ARCHIVADO"
    val catalogTotalCount = if (isArchivedView) uiState.archivedTreatments.size else uiState.treatments.size
    val displayedItems = remember(uiState.filteredTreatments, uiState.visibleCount) {
        uiState.filteredTreatments.take(uiState.visibleCount)
    }

    if (showDeleteDialog != null) {
        val t = showDeleteDialog!!
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.tr_list_delete_title),
            itemDescription = t.nombre.ifBlank { stringResource(R.string.tr_home_default_title) },
            message = stringResource(R.string.tr_list_delete_message),
            consequences = stringResource(R.string.tr_list_delete_consequences),
            confirmLabel = stringResource(R.string.action_confirm).uppercase(AppLocaleManager.activeLocale()),
            requireSecondConfirmation = true,
            onConfirm = {
                SoundManager.playClick(context)
                viewModel.deleteTreatment(t.treatmentId)
                showDeleteDialog = null
            },
            onDismiss = { showDeleteDialog = null }
        )
    }

    inspectRequest?.let { req ->
        TreatmentShareRequestDetailDialog(
            request = req,
            family = uiState.familiesMap[req.targetFamilyId],
            permCtx = uiState.familyPermissionsMap[req.targetFamilyId],
            currentUid = currentUserId,
            busy = reqProcessing,
            onDismiss = { inspectRequest = null },
            onApprove = {
                reqProcessing = true
                viewModel.respondToTreatmentShareRequest(req, approve = true) {
                    reqProcessing = false
                    inspectRequest = null
                }
            },
            onReject = {
                rejectReasonTarget = req
            },
            onCancelRequest = {
                reqProcessing = true
                viewModel.cancelTreatmentShareRequest(req) {
                    reqProcessing = false
                    inspectRequest = null
                }
            }
        )
    }

    rejectReasonTarget?.let { req ->
        TreatmentShareRejectReasonDialog(
            treatmentName = req.treatmentName,
            busy = reqProcessing,
            onDismiss = { rejectReasonTarget = null },
            onConfirmReject = { reason ->
                reqProcessing = true
                viewModel.respondToTreatmentShareRequest(req, approve = false, rejectionReason = reason) {
                    reqProcessing = false
                    rejectReasonTarget = null
                    inspectRequest = null
                }
            }
        )
    }

    if (showRequestsCenter) {
        TreatmentShareRequestsCenterDialog(
            requests = uiState.shareRequestsHistory,
            familiesMap = uiState.familiesMap,
            permsMap = uiState.familyPermissionsMap,
            currentUid = currentUserId,
            busy = reqProcessing,
            onInspect = { inspectRequest = it },
            onApprove = { req ->
                reqProcessing = true
                viewModel.respondToTreatmentShareRequest(req, approve = true) { reqProcessing = false }
            },
            onReject = { req -> rejectReasonTarget = req },
            onCancel = { req ->
                reqProcessing = true
                viewModel.cancelTreatmentShareRequest(req) { reqProcessing = false }
            },
            onDismiss = { showRequestsCenter = false }
        )
    }

    if (showExportDialog) {
        MedicalExportSheetDialog(
            kind = MedicalExportKind.TREATMENTS,
            availablePatients = exportablePatients,
            availableTreatments = exportableTreatments,
            initialTreatmentId = exportTreatmentId,
            initialTreatmentScope = exportInitialScope,
            onDismiss = { showExportDialog = false }
        )
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onOpenDrawer() }) {
                            Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.tr_list_menu_desc))
                        }
                    },
                    title = { Text(stringResource(R.string.nav_treatments), fontWeight = FontWeight.Bold) },
                    actions = {
                        if (uiState.shareRequestsHistory.isNotEmpty()) {
                            IconButton(onClick = { SoundManager.playClick(context); showRequestsCenter = true }) {
                                BadgedNavIcon(
                                    count = uiState.pendingIncomingShareRequests.size,
                                    tone = CounterBadgeTone.WARNING,
                                    badgeBorderColor = MaterialTheme.colorScheme.surface
                                ) {
                                    Icon(Icons.Default.AssignmentTurnedIn, contentDescription = stringResource(R.string.tr_list_requests_desc))
                                }
                            }
                        }
                        if (uiState.archivedTreatments.isNotEmpty() || isArchivedView) {
                            TextButton(onClick = {
                                SoundManager.playClick(context)
                                viewModel.updateFilter(
                                    uiState.filterState.copy(statusCategory = if (isArchivedView) "" else "ARCHIVADO")
                                )
                            }) {
                                if (isArchivedView) {
                                    ActionButtonLabel(stringResource(R.string.tr_list_view_active), MedIcons.Visibility)
                                } else {
                                    LabelWithCounterBadge(
                                        label = stringResource(R.string.tr_list_archived_chip),
                                        count = uiState.archivedTreatments.size,
                                        leadingIcon = MedIcons.Archive,
                                        tone = CounterBadgeTone.NEUTRAL,
                                        size = CounterBadgeSize.COMPACT
                                    )
                                }
                            }
                        }
                        if (exportableTreatments.isNotEmpty()) {
                            IconButton(onClick = {
                                SoundManager.playClick(context)
                                exportInitialScope = TreatmentExportScope.ALL_ACCESSIBLE
                                exportTreatmentId = ""
                                showExportDialog = true
                            }) {
                                Icon(Icons.Default.FileDownload, contentDescription = stringResource(R.string.tr_list_export_desc))
                            }
                        }
                        IconButton(onClick = { SoundManager.playClick(context); viewModel.loadTreatments() }) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.tr_list_refresh_desc))
                        }
                        ContextualHelpIcon(topic = HelpTopic.TREATMENTS_LIST)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { SoundManager.playClick(context); onAddTreatment() },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.tr_list_add_desc))
                }
            },
            containerColor = Color.Transparent
        ) { padding ->
            LazyVerticalGrid(
                columns = if (uiState.viewMode == CatalogViewMode.GRID) GridCells.Adaptive(minSize = 165.dp) else GridCells.Fixed(1),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CatalogOrganizationToolbar(
                            query = uiState.filterState.query,
                            searchPlaceholder = stringResource(R.string.tr_list_search_hint),
                            onQueryChange = { q ->
                                viewModel.updateFilter(uiState.filterState.copy(query = q))
                            },
                            viewMode = uiState.viewMode,
                            onViewModeChange = { mode ->
                                SoundManager.playClick(context)
                                viewModel.setViewMode(mode)
                            },
                            sortOption = uiState.sortOption,
                            onSortChange = { opt ->
                                SoundManager.playClick(context)
                                viewModel.setSortOption(opt)
                            },
                            filtersExpanded = filtersExpanded,
                            onToggleFiltersExpanded = {
                                SoundManager.playClick(context)
                                filtersExpanded = !filtersExpanded
                            },
                            activeFilterCount = uiState.filterState.activeFilterCount,
                            hasAnyFilter = uiState.filterState.hasAnyActiveFilter,
                            onClearAllFilters = {
                                SoundManager.playClick(context)
                                viewModel.clearFilters()
                            },
                            displayedCount = displayedItems.size,
                            filteredTotalCount = uiState.filteredTreatments.size,
                            catalogTotalCount = catalogTotalCount,
                            accentColor = MaterialTheme.colorScheme.primary
                        )

                        if (exportableTreatments.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playClick(context)
                                    exportInitialScope = TreatmentExportScope.MULTIPLE_TREATMENTS
                                    exportTreatmentId = ""
                                    showExportDialog = true
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                ActionButtonLabel(stringResource(R.string.tr_list_export_btn), Icons.Default.FileDownload)
                            }
                        }

                        if (!filtersExpanded) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "" to stringResource(R.string.tr_list_filter_all),
                                    "ACTIVO" to stringResource(R.string.tr_list_filter_active),
                                    "PAUSADO" to stringResource(R.string.tr_list_filter_paused),
                                    "FINALIZADO" to stringResource(R.string.tr_list_filter_finished),
                                    "CANCELADO" to stringResource(R.string.tr_list_filter_cancelled),
                                    "ARCHIVADO" to stringResource(R.string.tr_list_filter_archived)
                                ).forEach { (key, label) ->
                                    FilterChip(
                                        selected = uiState.filterState.statusCategory == key,
                                        onClick = {
                                            SoundManager.playClick(context)
                                            viewModel.updateFilter(uiState.filterState.copy(statusCategory = key))
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }

                        TreatmentAdvancedFilterPanel(
                            visible = filtersExpanded,
                            filter = uiState.filterState,
                            availablePatients = availablePatients,
                            availableMedications = availableMedications,
                            onFilterChange = { viewModel.updateFilter(it) }
                        )
                    }
                }

                if (!isArchivedView && uiState.pendingIncomingShareRequests.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.tr_list_pending_requests),
                                    count = uiState.pendingIncomingShareRequests.size,
                                    tone = CounterBadgeTone.WARNING,
                                    textStyle = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    textColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 2,
                                    fillTextWeight = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                uiState.pendingIncomingShareRequests.forEach { req ->
                                    val fam = uiState.familiesMap[req.targetFamilyId]
                                    val ctx = uiState.familyPermissionsMap[req.targetFamilyId]
                                    val canApprove = com.feliz.medfamilia.util.TreatmentSharePolicy
                                        .evaluateRequestResponsePermission(fam, req, ctx, currentUserId, approve = true).isSuccess
                                    val canReject = com.feliz.medfamilia.util.TreatmentSharePolicy
                                        .evaluateRequestResponsePermission(fam, req, ctx, currentUserId, approve = false).isSuccess
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { inspectRequest = req }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${req.treatmentName.ifBlank { stringResource(R.string.tr_home_default_title) }} → ${req.targetFamilyName}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TreatmentShareRequestStatusChip(req.status)
                                            }
                                            Text(
                                                text = stringResource(R.string.tr_list_requested_by, req.requestedByName.ifBlank { stringResource(R.string.tr_list_member_fallback) }) +
                                                    if (req.patientName.isNotBlank()) stringResource(R.string.tr_list_patient_suffix, req.patientName) else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = stringResource(R.string.tr_list_date_line, formatRequestTimestamp(req.createdAt)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (req.treatmentDescription.isNotBlank()) {
                                                Text(
                                                    text = req.treatmentDescription,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                TextButton(
                                                    onClick = { inspectRequest = req },
                                                    shape = RoundedCornerShape(10.dp),
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                ) { ActionButtonLabel(stringResource(R.string.tr_list_view_details), Icons.Default.Visibility, iconSize = 14.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall) }
                                                if (canReject) {
                                                    OutlinedButton(
                                                        onClick = { rejectReasonTarget = req },
                                                        enabled = !reqProcessing,
                                                        modifier = Modifier.weight(1f),
                                                        shape = RoundedCornerShape(10.dp),
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                    ) { ActionButtonLabel(stringResource(R.string.tr_list_reject), Icons.Default.Block, iconSize = 14.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall) }
                                                }
                                                if (canApprove) {
                                                    Button(
                                                        onClick = {
                                                            reqProcessing = true
                                                            viewModel.respondToTreatmentShareRequest(req, approve = true) {
                                                                reqProcessing = false
                                                            }
                                                        },
                                                        enabled = !reqProcessing,
                                                        modifier = Modifier.weight(1f),
                                                        shape = RoundedCornerShape(10.dp),
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                    ) { ActionButtonLabel(stringResource(R.string.tr_list_approve), Icons.Default.Check, iconSize = 14.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall) }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (uiState.shareRequestsHistory.size > uiState.pendingIncomingShareRequests.size) {
                                    TextButton(onClick = { showRequestsCenter = true }) {
                                        LabelWithCounterBadge(
                                            label = stringResource(R.string.tr_list_full_requests_history),
                                            count = uiState.shareRequestsHistory.size,
                                            leadingIcon = MedIcons.History,
                                            tone = CounterBadgeTone.PRIMARY,
                                            size = CounterBadgeSize.COMPACT,
                                            maxLines = 2,
                                            fillTextWeight = true
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                when {
                    uiState.isLoading && uiState.allTreatmentDisplayItems.isEmpty() -> {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                    displayedItems.isEmpty() -> {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Favorite,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    val catalogEmpty = uiState.treatments.isEmpty() && uiState.archivedTreatments.isEmpty()
                                    Text(
                                        if (catalogEmpty) stringResource(R.string.tr_list_empty_title) else stringResource(R.string.tr_list_empty_filtered_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        if (catalogEmpty) stringResource(R.string.tr_list_empty_sub) else stringResource(R.string.tr_list_empty_filtered_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!catalogEmpty && uiState.filterState.hasAnyActiveFilter) {
                                        OutlinedButton(onClick = { viewModel.clearFilters() }) {
                                            ActionButtonLabel(stringResource(R.string.tr_list_clear_filters), Icons.Default.FilterAltOff)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        gridItems(
                            items = displayedItems,
                            key = { (if (it.treatment.archived) "arch-" else "") + it.treatment.treatmentId }
                        ) { item ->
                            val treatment = item.treatment
                            val famCtx = if (treatment.familyId.isNotBlank()) uiState.familyPermissionsMap[treatment.familyId] else null
                            val canEditTreatment = !treatment.archived && !TreatmentPolicies.isFinalized(treatment) &&
                                if (treatment.familyId.isNotBlank()) {
                                    famCtx != null && (famCtx.isPrimaryAdmin || (!famCtx.isSuspended && famCtx.permissions.treatEdit))
                                } else {
                                    TreatmentPolicies.canManage(treatment, currentUserId)
                                }
                            val canDeleteTreatment = !treatment.archived && !TreatmentPolicies.isFinalized(treatment) &&
                                if (treatment.familyId.isNotBlank()) {
                                    famCtx != null && (famCtx.isPrimaryAdmin || (!famCtx.isSuspended && famCtx.permissions.treatDelete))
                                } else {
                                    TreatmentPolicies.canManage(treatment, currentUserId)
                                }
                            val canRestore = if (treatment.familyId.isNotBlank()) {
                                famCtx != null && (famCtx.isPrimaryAdmin || (!famCtx.isSuspended && famCtx.permissions.treatEdit))
                            } else {
                                TreatmentPolicies.canManage(treatment, currentUserId)
                            }

                            val canExportTreatment = ExportPermissionGuard.canExportTreatment(
                                treatment = treatment,
                                permsMap = uiState.familyPermissionsMap,
                                currentUid = currentUserId
                            )

                            if (treatment.archived) {
                                ArchivedTreatmentCard(
                                    treatment = treatment,
                                    isGrid = uiState.viewMode == CatalogViewMode.GRID,
                                    canRestore = canRestore,
                                    onRestore = {
                                        SoundManager.playClick(context)
                                        viewModel.restoreTreatment(treatment.treatmentId)
                                    }
                                )
                            } else if (uiState.viewMode == CatalogViewMode.GRID) {
                                TreatmentGridCard(
                                    item = item,
                                    canEdit = canEditTreatment,
                                    canDelete = canDeleteTreatment,
                                    canExport = canExportTreatment,
                                    onClick = {
                                        SoundManager.playClick(context)
                                        onTreatmentClick(treatment.treatmentId)
                                    },
                                    onEdit = {
                                        SoundManager.playClick(context)
                                        onEditTreatment(treatment.treatmentId)
                                    },
                                    onExport = {
                                        SoundManager.playClick(context)
                                        exportTreatmentId = treatment.treatmentId
                                        exportInitialScope = TreatmentExportScope.SINGLE_TREATMENT
                                        showExportDialog = true
                                    },
                                    onDelete = { showDeleteDialog = treatment }
                                )
                            } else {
                                TreatmentCard(
                                    item = item,
                                    today = today,
                                    canEdit = canEditTreatment,
                                    canDelete = canDeleteTreatment,
                                    canExport = canExportTreatment,
                                    onClick = {
                                        SoundManager.playClick(context)
                                        onTreatmentClick(treatment.treatmentId)
                                    },
                                    onEdit = {
                                        SoundManager.playClick(context)
                                        onEditTreatment(treatment.treatmentId)
                                    },
                                    onExport = {
                                        SoundManager.playClick(context)
                                        exportTreatmentId = treatment.treatmentId
                                        exportInitialScope = TreatmentExportScope.SINGLE_TREATMENT
                                        showExportDialog = true
                                    },
                                    onDelete = { showDeleteDialog = treatment }
                                )
                            }
                        }

                        if (displayedItems.size < uiState.filteredTreatments.size) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    OutlinedButton(onClick = { viewModel.loadMoreCatalogItems() }) {
                                        val remaining = uiState.filteredTreatments.size - displayedItems.size
                                        LabelWithCounterBadge(
                                            label = stringResource(R.string.tr_list_load_more),
                                            count = remaining,
                                            leadingIcon = MedIcons.ExpandMore,
                                            tone = CounterBadgeTone.PRIMARY,
                                            size = CounterBadgeSize.COMPACT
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

@Composable
private fun treatmentStatusColor(treatment: Treatment): Color = when {
    treatment.estado.equals("Activo", ignoreCase = true) -> MedTheme.colors.success
    treatment.estado.equals("Completado", ignoreCase = true) -> MedTheme.colors.success
    treatment.estado.equals("Suspendido", ignoreCase = true) -> MedTheme.colors.warning
    treatment.estado.equals("Finalizado", ignoreCase = true) -> MedTheme.colors.info
    treatment.estado.equals("Cancelado", ignoreCase = true) -> MedTheme.colors.danger
    else -> MaterialTheme.colorScheme.outline
}

@Composable
private fun TreatmentCard(
    item: TreatmentDisplayItem,
    today: LocalDate,
    canEdit: Boolean,
    canDelete: Boolean,
    canExport: Boolean = false,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onExport: () -> Unit = {},
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val treatment = item.treatment
    val progress = item.progress
    val statusColor = treatmentStatusColor(treatment)
    val timeText = TreatmentTimeCalculator.calendarText(treatment, today)
    val effectiveText = if (treatment.estado == "Suspendido") {
        TreatmentTimeCalculator.effectiveText(treatment, today)
    } else ""
    val isFamily = treatment.familyId.isNotBlank()
    val endIso = treatment.fechaFin.ifBlank { treatment.completedDate }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Favorite,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        treatment.nombre,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (treatment.patientName.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                stringResource(R.string.tr_list_patient_line, treatment.patientName),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (treatment.patientId.isNotBlank()) {
                                Icon(
                                    Icons.Default.VerifiedUser,
                                    contentDescription = stringResource(R.string.tr_list_registered_patient_desc),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                    val dateParts = buildList {
                        if (treatment.fechaInicio.isNotBlank()) add(stringResource(R.string.tr_list_start_line, DateTimeUtils.formatDateDisplay(treatment.fechaInicio)))
                        if (endIso.isNotBlank()) add(stringResource(R.string.tr_list_end_line, DateTimeUtils.formatDateDisplay(endIso)))
                    }
                    if (dateParts.isNotEmpty()) {
                        Text(
                            dateParts.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (treatment.responsibleProfessional.isNotBlank()) {
                        Text(
                            stringResource(R.string.tr_list_prof_line, treatment.responsibleProfessional),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (item.nextActivityLabel.isNotBlank()) {
                        Text(
                            item.nextActivityLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (item.medicationNames.isNotEmpty()) {
                        val medSummary = if (item.medicationNames.size <= 3) {
                            item.medicationNames.joinToString(", ")
                        } else {
                            "${item.medicationNames.take(3).joinToString(", ")} +${item.medicationNames.size - 3}"
                        }
                        Text(
                            stringResource(R.string.tr_list_meds_line, medSummary),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (timeText.isNotBlank()) {
                        Text(
                            stringResource(R.string.tr_list_time_line, timeText),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (effectiveText.isNotBlank()) {
                        Text(
                            stringResource(R.string.tr_list_effective_line, effectiveText),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    if (treatment.estado.equals("Completado", ignoreCase = true) && treatment.completedDate.isNotBlank()) {
                        Text(
                            stringResource(R.string.tr_list_completed_on, DateTimeUtils.formatDateDisplay(treatment.completedDate)) +
                                if (treatment.completedTime.isNotBlank()) " · ${treatment.completedTime}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MedTheme.colors.success
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColor.copy(alpha = 0.15f)
                        ) {
                            Text(
                                AppLocaleManager.localizedStatusLabel(context, treatment.estado),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                fontWeight = if (treatment.estado.equals("Completado", ignoreCase = true)) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isFamily) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                if (isFamily) stringResource(R.string.home_scope_family) else stringResource(R.string.home_scope_personal),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isFamily) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (treatment.tipoTratamiento.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    treatment.tipoTratamiento,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (canExport) {
                        IconButton(onClick = onExport, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Default.FileDownload,
                                contentDescription = stringResource(R.string.tr_list_export_one_desc),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (canEdit) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = stringResource(R.string.tr_list_edit_one_desc),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (canDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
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
                compact = true
            )
        }
    }
}

@Composable
private fun TreatmentGridCard(
    item: TreatmentDisplayItem,
    canEdit: Boolean,
    canDelete: Boolean,
    canExport: Boolean = false,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onExport: () -> Unit = {},
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val treatment = item.treatment
    val progress = item.progress
    val statusColor = treatmentStatusColor(treatment)
    val startLabel = if (treatment.fechaInicio.isNotBlank()) DateTimeUtils.formatDateDisplay(treatment.fechaInicio) else stringResource(R.string.tr_list_no_start)
    val dosesLabel = when {
        progress.isPrnOnly -> stringResource(R.string.tr_list_prn_doses, progress.completedSessions)
        progress.totalSessions > 0 -> stringResource(R.string.tr_list_doses_ratio, progress.completedSessions, progress.totalSessions)
        else -> stringResource(R.string.tr_list_med_abbr, item.medicationsCount)
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Favorite, contentDescription = null, tint = statusColor, modifier = Modifier.size(16.dp))
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        AppLocaleManager.localizedStatusLabel(context, treatment.estado),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    treatment.nombre.ifBlank { stringResource(R.string.tr_home_default_title) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        treatment.patientName.ifBlank { stringResource(R.string.tr_list_no_patient) },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (treatment.patientId.isNotBlank()) {
                        Icon(
                            Icons.Default.VerifiedUser,
                            contentDescription = stringResource(R.string.tr_list_linked_patient_desc),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        dosesLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${progress.percentage}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                LinearProgressIndicator(
                    progress = { (progress.percentage / 100f).coerceIn(0f, 1f) },
                    color = statusColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.tr_list_start_line, startLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    item.nextActivityLabel.ifBlank { pluralStringResource(R.plurals.tr_list_med_count, item.medicationsCount, item.medicationsCount) },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.nextActivityLabel.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (canExport || canEdit || canDelete) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canExport) {
                        IconButton(onClick = onExport, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.FileDownload, contentDescription = stringResource(R.string.tr_list_action_export), tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (canEdit) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.tr_list_action_edit), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (canDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchivedTreatmentCard(
    treatment: Treatment,
    isGrid: Boolean,
    canRestore: Boolean,
    onRestore: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
    ) {
        if (isGrid) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    treatment.nombre.ifBlank { stringResource(R.string.tr_home_default_title) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    stringResource(R.string.status_archived) + if (treatment.patientName.isNotBlank()) " · ${treatment.patientName}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (canRestore) {
                    TextButton(onClick = onRestore, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.tr_list_action_restore), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(treatment.nombre.ifBlank { stringResource(R.string.tr_home_default_title) }, fontWeight = FontWeight.Medium)
                    Text(
                        stringResource(R.string.status_archived) + if (treatment.patientName.isNotBlank()) " · ${treatment.patientName}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (canRestore) {
                    TextButton(onClick = onRestore) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.tr_list_action_restore))
                    }
                }
            }
        }
    }
}
