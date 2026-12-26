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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.TherapyCostMode
import com.feliz.medfamilia.data.model.TherapyPaymentStatus
import com.feliz.medfamilia.data.model.TherapyShareRequest
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CatalogOrganizationToolbar
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.TherapyAdvancedFilterPanel
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import androidx.compose.runtime.ReadOnlyComposable
import com.feliz.medfamilia.ui.theme.MedBrandTurquoise
import com.feliz.medfamilia.ui.theme.TherapyAccentLight
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.ui.viewmodel.TherapyViewModel
import com.feliz.medfamilia.ui.viewmodel.TherapyViewModelFactory
import com.feliz.medfamilia.util.CatalogViewMode
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TherapyDisplayItem
import com.feliz.medfamilia.util.TherapyEngine

internal val TherapyAccentTeal: Color
    @Composable
    @ReadOnlyComposable
    get() = if (MedTheme.isDark) MedBrandTurquoise else TherapyAccentLight

internal val TherapyDarkTeal: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.primary

internal val TherapySuccessGreen: Color
    @Composable
    @ReadOnlyComposable
    get() = MedTheme.colors.success

internal val TherapyAmber: Color
    @Composable
    @ReadOnlyComposable
    get() = MedTheme.colors.warning

internal val TherapyDangerRed: Color
    @Composable
    @ReadOnlyComposable
    get() = MedTheme.colors.danger

@Composable
internal fun therapyAccentButtonColors() = ButtonDefaults.buttonColors(
    containerColor = TherapyAccentTeal,
    contentColor = if (MedTheme.isDark) MaterialTheme.colorScheme.onSecondary else Color.White
)

@Composable
internal fun therapySuccessButtonColors() = ButtonDefaults.buttonColors(
    containerColor = TherapySuccessGreen,
    contentColor = MedTheme.colors.onSuccess
)

@Composable
internal fun therapyDarkTealButtonColors() = ButtonDefaults.buttonColors(
    containerColor = TherapyDarkTeal,
    contentColor = MaterialTheme.colorScheme.onPrimary
)

@Composable
internal fun therapyAmberButtonColors() = ButtonDefaults.buttonColors(
    containerColor = TherapyAmber,
    contentColor = MedTheme.colors.onWarning
)

@Composable
internal fun therapyDangerButtonColors() = ButtonDefaults.buttonColors(
    containerColor = TherapyDangerRed,
    contentColor = MedTheme.colors.onDanger
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TherapyListScreen(
    onOpenDrawer: (() -> Unit)? = null,
    onBack: () -> Unit,
    onCreateTherapy: () -> Unit,
    onOpenTherapyDetail: (String) -> Unit,
    onEditTherapy: (String) -> Unit = {},
    onOpenCalendar: () -> Unit,
    onOpenReports: () -> Unit,
    viewModel: TherapyViewModel = viewModel(factory = TherapyViewModelFactory(LocalContext.current))
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val uiState by viewModel.uiState.collectAsState()

    var filtersExpanded by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.loadOverview()
    }

    val canCreateAnywhere = remember(uiState) {
        uiState.families.isEmpty() || uiState.families.any { uiState.canCreateInFamily(it.familyId) } || uiState.canCreateInFamily("")
    }

    val availablePatients = remember(uiState.allTherapyDisplayItems) {
        uiState.allTherapyDisplayItems.map { it.therapy.patientName.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val availableSpecialties = remember(uiState.allTherapyDisplayItems) {
        uiState.allTherapyDisplayItems.map { it.therapy.therapyType.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val availableTherapists = remember(uiState.allTherapyDisplayItems) {
        uiState.allTherapyDisplayItems
            .flatMap { listOf(it.therapy.therapistName) + it.therapy.additionalTherapists }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val availableCenters = remember(uiState.allTherapyDisplayItems) {
        uiState.allTherapyDisplayItems.map { it.therapy.centerName.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val canViewAnyCosts = remember(uiState.allTherapyDisplayItems) {
        uiState.allTherapyDisplayItems.isEmpty() || uiState.allTherapyDisplayItems.any { it.canViewCosts }
    }

    val isArchivedView = uiState.filterState.statusCategory == "ARCHIVED"
    val catalogTotalCount = if (isArchivedView) uiState.archivedTherapies.size else uiState.therapies.size
    val displayedItems = remember(uiState.filteredTherapies, uiState.visibleCount) {
        uiState.filteredTherapies.take(uiState.visibleCount)
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        if (onOpenDrawer != null) {
                            IconButton(onClick = { SoundManager.playClick(context); onOpenDrawer() }) {
                                Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.tr_list_menu_desc))
                            }
                        } else {
                            IconButton(onClick = { SoundManager.playClick(context); onBack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                            }
                        }
                    },
                    title = {
                        Column {
                            Text(stringResource(R.string.nav_therapies), fontWeight = FontWeight.Bold)
                            Text(
                                stringResource(R.string.th_list_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = TherapyAccentTeal
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { SoundManager.playClick(context); onOpenCalendar() }) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = stringResource(R.string.appt_calendar_desc))
                        }
                        IconButton(onClick = { SoundManager.playClick(context); onOpenReports() }) {
                            Icon(Icons.Default.Assessment, contentDescription = stringResource(R.string.th_list_reports_desc))
                        }
                        IconButton(onClick = { SoundManager.playClick(context); viewModel.loadOverview() }) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.tr_list_refresh_desc))
                        }
                        ContextualHelpIcon(topic = HelpTopic.THERAPIES_LIST)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                uiState.statusMessage?.let { msg ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Surface(
                            color = TherapySuccessGreen.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(msg, style = MaterialTheme.typography.bodySmall, color = TherapySuccessGreen, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.clearMessages() }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = TherapySuccessGreen, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                uiState.errorMessage?.let { err ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.clearMessages() }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                // Header CTA + Quick Navigation Card
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = TherapyAccentTeal.copy(alpha = if (darkTheme) 0.18f else 0.10f),
                        border = BorderStroke(1.dp, TherapyAccentTeal.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.th_list_module_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TherapyAccentTeal
                                    )
                                    Text(
                                        stringResource(R.string.th_list_module_counts, uiState.therapies.size, uiState.allSessions.size),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = { SoundManager.playClick(context); onOpenCalendar() },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.th_list_calendar_btn))
                                }
                            }
                            if (canCreateAnywhere) {
                                Button(
                                    onClick = { SoundManager.playClick(context); onCreateTherapy() },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = therapyAccentButtonColors()
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.th_list_create_cta), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Pending cross-family sharing approval requests
                if (uiState.pendingShareRequests.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ShareRequestsBanner(
                            requests = uiState.pendingShareRequests,
                            onApprove = { viewModel.respondShareRequest(it, true) },
                            onReject = { viewModel.respondShareRequest(it, false) }
                        )
                    }
                }

                // Unified Organization Toolbar + Advanced Filters
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CatalogOrganizationToolbar(
                            query = uiState.filterState.query,
                            searchPlaceholder = stringResource(R.string.th_list_search_hint),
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
                            filteredTotalCount = uiState.filteredTherapies.size,
                            catalogTotalCount = catalogTotalCount,
                            accentColor = TherapyAccentTeal
                        )

                        if (!filtersExpanded) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "" to stringResource(R.string.th_list_filter_all),
                                    "ACTIVE" to stringResource(R.string.th_list_filter_active),
                                    "PAUSED" to stringResource(R.string.th_list_filter_paused),
                                    "FINISHED" to stringResource(R.string.th_list_filter_finished),
                                    "CANCELLED" to stringResource(R.string.th_list_filter_cancelled),
                                    "ARCHIVED" to stringResource(R.string.th_list_filter_archived)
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

                        TherapyAdvancedFilterPanel(
                            visible = filtersExpanded,
                            filter = uiState.filterState,
                            availablePatients = availablePatients,
                            availableSpecialties = availableSpecialties,
                            availableTherapists = availableTherapists,
                            availableCenters = availableCenters,
                            canViewCosts = canViewAnyCosts,
                            onFilterChange = { viewModel.updateFilter(it) }
                        )
                    }
                }

                if (uiState.isLoading && uiState.allTherapyDisplayItems.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = TherapyAccentTeal)
                        }
                    }
                } else if (displayedItems.isEmpty()) {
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
                                    Icons.Default.AccessibilityNew,
                                    contentDescription = null,
                                    tint = TherapyAccentTeal,
                                    modifier = Modifier.size(44.dp)
                                )
                                val catalogEmpty = uiState.therapies.isEmpty() && uiState.archivedTherapies.isEmpty()
                                Text(
                                    stringResource(if (catalogEmpty) R.string.th_list_empty_title else R.string.th_list_empty_filtered_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    stringResource(if (catalogEmpty) R.string.th_list_empty_sub else R.string.th_list_empty_filtered_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!catalogEmpty && uiState.filterState.hasAnyActiveFilter) {
                                    OutlinedButton(onClick = { viewModel.clearFilters() }) {
                                        ActionButtonLabel(stringResource(R.string.th_list_clear_filters), Icons.Default.FilterAltOff)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    gridItems(
                        items = displayedItems,
                        key = { (if (it.therapy.archived) "arch-" else "") + it.therapy.therapyId }
                    ) { item ->
                        val therapy = item.therapy
                        val canEdit = !therapy.archived && uiState.canEdit(therapy)
                        if (uiState.viewMode == CatalogViewMode.GRID) {
                            TherapyGridCard(
                                item = item,
                                canEdit = canEdit,
                                onClick = {
                                    SoundManager.playClick(context)
                                    onOpenTherapyDetail(therapy.therapyId)
                                },
                                onEdit = {
                                    SoundManager.playClick(context)
                                    onEditTherapy(therapy.therapyId)
                                }
                            )
                        } else {
                            TherapyCard(
                                item = item,
                                canEdit = canEdit,
                                onClick = {
                                    SoundManager.playClick(context)
                                    onOpenTherapyDetail(therapy.therapyId)
                                },
                                onEdit = {
                                    SoundManager.playClick(context)
                                    onEditTherapy(therapy.therapyId)
                                }
                            )
                        }
                    }

                    if (displayedItems.size < uiState.filteredTherapies.size) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.loadMoreTherapies() },
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    val remaining = uiState.filteredTherapies.size - displayedItems.size
                                    LabelWithCounterBadge(
                                        label = stringResource(R.string.th_list_load_more),
                                        count = remaining,
                                        tone = CounterBadgeTone.PRIMARY,
                                        size = CounterBadgeSize.COMPACT,
                                        leadingIcon = MedIcons.ExpandMore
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
private fun ShareRequestsBanner(
    requests: List<TherapyShareRequest>,
    onApprove: (TherapyShareRequest) -> Unit,
    onReject: (TherapyShareRequest) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LabelWithCounterBadge(
                label = stringResource(R.string.th_list_share_requests_title),
                count = requests.size,
                tone = CounterBadgeTone.WARNING,
                size = CounterBadgeSize.STANDARD,
                textStyle = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                fillTextWeight = true,
                modifier = Modifier.fillMaxWidth()
            )
            requests.forEach { req ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(R.string.th_list_share_req_head, req.therapyName, req.patientName),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            stringResource(R.string.th_list_share_req_by, req.requestedByName, req.targetFamilyName),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (req.note.isNotBlank()) {
                            Text(req.note, style = MaterialTheme.typography.labelSmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onApprove(req) },
                                colors = therapySuccessButtonColors(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                ActionButtonLabel(stringResource(R.string.th_list_approve), Icons.Default.Check, iconSize = 16.dp)
                            }
                            OutlinedButton(
                                onClick = { onReject(req) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                ActionButtonLabel(stringResource(R.string.th_list_reject), Icons.Default.Block, iconSize = 16.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TherapyCard(
    item: TherapyDisplayItem,
    canEdit: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit
) {
    val therapy = item.therapy
    val progress = item.progress
    val financials = item.financials
    val status = TherapyEngine.parseTherapyStatus(therapy.status)
    val canSeeCosts = item.canViewCosts

    val statusColor = when (status) {
        TherapyStatus.ACTIVE -> TherapyAccentTeal
        TherapyStatus.PAUSED -> TherapyAmber
        TherapyStatus.FINISHED -> TherapySuccessGreen
        TherapyStatus.CANCELLED -> TherapyDangerRed
    }
    val endIso = therapy.actualEndDate.ifBlank { therapy.estimatedEndDate }

    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TherapyAccentTeal.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            // Left teal identity bar distinguishing Therapies from Treatments
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(TherapyAccentTeal)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = TherapyAccentTeal.copy(alpha = 0.14f)
                    ) {
                        Text(
                            stringResource(R.string.th_list_card_badge, therapy.therapyType.uppercase()),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = TherapyAccentTeal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = statusColor.copy(alpha = 0.15f)
                        ) {
                            Text(
                                stringResource(if (therapy.archived) R.string.th_status_archived_fem else therapyStatusLabelRes(status)),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (canEdit) {
                            IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = stringResource(R.string.th_list_edit_desc),
                                    tint = TherapyAccentTeal,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    therapy.nombre,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val metaParts = listOfNotNull(
                    therapy.patientName.takeIf { it.isNotBlank() }?.let { stringResource(R.string.th_list_meta_patient, it) },
                    therapy.therapistName.takeIf { it.isNotBlank() }?.let { stringResource(R.string.th_list_meta_prof, it) },
                    therapy.centerName.takeIf { it.isNotBlank() }
                )
                if (metaParts.isNotEmpty()) {
                    Text(
                        metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val dateParts = buildList {
                    if (therapy.startDate.isNotBlank()) add(stringResource(R.string.mhist_start_prefix, DateTimeUtils.formatDateDisplay(therapy.startDate)))
                    if (endIso.isNotBlank()) add(stringResource(R.string.th_list_meta_end, DateTimeUtils.formatDateDisplay(endIso)))
                }
                if (dateParts.isNotEmpty()) {
                    Text(
                        dateParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Real progress bar (cancelled excluded)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (therapy.unlimitedSessions) {
                                stringResource(R.string.th_list_progress_unlimited, progress.completedCount, progress.plannedTotal)
                            } else {
                                stringResource(R.string.th_list_progress_limited, progress.completedCount, progress.plannedTotal)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            progress.progressPercentLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TherapyAccentTeal,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (progress.progressPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                        color = if (progress.hasReached100Percent) TherapySuccessGreen else TherapyAccentTeal,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val nextTxt = item.nextActivityLabel.ifBlank { stringResource(R.string.th_list_no_upcoming) }
                    Text(
                        nextTxt,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.nextActivityLabel.isNotBlank()) TherapyAccentTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (canSeeCosts) {
                        val payColor = when (financials.paymentStatus) {
                            TherapyPaymentStatus.FREE -> TherapyAccentTeal
                            TherapyPaymentStatus.PAID -> TherapySuccessGreen
                            TherapyPaymentStatus.PARTIAL -> TherapyAmber
                            TherapyPaymentStatus.OVERDUE -> TherapyDangerRed
                            TherapyPaymentStatus.PENDING -> MaterialTheme.colorScheme.secondary
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = payColor.copy(alpha = 0.14f)
                        ) {
                            val lbl = if (financials.costMode == TherapyCostMode.FREE) {
                                stringResource(R.string.th_pay_free)
                            } else {
                                stringResource(
                                    R.string.th_list_pay_pending_fmt,
                                    stringResource(therapyPaymentStatusLabelRes(financials.paymentStatus)),
                                    TherapyEngine.formatMoney(financials.currency, financials.pendingTotalCost)
                                )
                            }
                            Text(
                                lbl,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = payColor,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TherapyGridCard(
    item: TherapyDisplayItem,
    canEdit: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit
) {
    val therapy = item.therapy
    val progress = item.progress
    val financials = item.financials
    val status = TherapyEngine.parseTherapyStatus(therapy.status)
    val statusColor = when (status) {
        TherapyStatus.ACTIVE -> TherapyAccentTeal
        TherapyStatus.PAUSED -> TherapyAmber
        TherapyStatus.FINISHED -> TherapySuccessGreen
        TherapyStatus.CANCELLED -> TherapyDangerRed
    }
    val startLabel = if (therapy.startDate.isNotBlank()) DateTimeUtils.formatDateDisplay(therapy.startDate) else stringResource(R.string.th_list_grid_no_start)
    val sessionSummary = if (therapy.unlimitedSessions) {
        stringResource(R.string.th_list_grid_unlimited, progress.completedCount)
    } else {
        stringResource(R.string.th_list_grid_limited, progress.completedCount, progress.plannedTotal)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TherapyAccentTeal.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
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
                        .background(TherapyAccentTeal.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = TherapyAccentTeal, modifier = Modifier.size(16.dp))
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        stringResource(if (therapy.archived) R.string.th_status_archived_fem else therapyStatusLabelRes(status)),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    therapy.nombre,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    therapy.patientName.ifBlank { stringResource(R.string.th_list_grid_no_patient) },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        sessionSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        progress.progressPercentLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = TherapyAccentTeal
                    )
                }
                LinearProgressIndicator(
                    progress = { (progress.progressPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                    color = if (progress.hasReached100Percent) TherapySuccessGreen else TherapyAccentTeal,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.mhist_start_prefix, startLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    item.nextActivityLabel.ifBlank { stringResource(R.string.th_list_no_upcoming) },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.nextActivityLabel.isNotBlank()) TherapyAccentTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.canViewCosts || canEdit) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.canViewCosts) {
                        Text(
                            stringResource(
                                if (financials.costMode == TherapyCostMode.FREE) R.string.th_pay_free
                                else therapyPaymentStatusLabelRes(financials.paymentStatus)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    if (canEdit) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.pat_action_edit), tint = TherapyAccentTeal, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

internal fun therapyStatusLabelRes(status: TherapyStatus): Int = when (status) {
    TherapyStatus.ACTIVE -> R.string.th_status_active
    TherapyStatus.PAUSED -> R.string.th_status_paused
    TherapyStatus.FINISHED -> R.string.th_status_finished
    TherapyStatus.CANCELLED -> R.string.th_status_cancelled
}

internal fun therapyPaymentStatusLabelRes(status: TherapyPaymentStatus): Int = when (status) {
    TherapyPaymentStatus.FREE -> R.string.th_pay_free
    TherapyPaymentStatus.PENDING -> R.string.th_pay_pending
    TherapyPaymentStatus.PARTIAL -> R.string.th_pay_partial
    TherapyPaymentStatus.PAID -> R.string.th_pay_paid
    TherapyPaymentStatus.OVERDUE -> R.string.th_pay_overdue
}
