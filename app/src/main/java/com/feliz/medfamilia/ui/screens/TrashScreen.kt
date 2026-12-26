package com.feliz.medfamilia.ui.screens

import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.NoteDeleteScope
import com.feliz.medfamilia.data.repository.TrashItem
import com.feliz.medfamilia.data.repository.TrashItemType
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.components.notes.formatNoteTimestamp
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.ui.viewmodel.TrashViewModel
import com.feliz.medfamilia.ui.viewmodel.TrashViewModelFactory
import com.feliz.medfamilia.util.NotePolicies
import com.feliz.medfamilia.util.SoundManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    onBack: () -> Unit,
    onOpenDrawer: (() -> Unit)? = null,
    viewModel: TrashViewModel = viewModel(factory = TrashViewModelFactory(LocalContext.current))
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var deleteConfirmTarget by remember { mutableStateOf<TrashItem?>(null) }
    var showEmptyConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.loadTrash(autoPurgeExpired = true)
    }

    LaunchedEffect(uiState.statusBanner, uiState.errorMessage) {
        val msg = uiState.errorMessage ?: uiState.statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        viewModel.clearBanners()
    }

    deleteConfirmTarget?.let { target ->
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.trash_delete_forever_title),
            itemDescription = target.title,
            message = stringResource(R.string.trash_delete_forever_msg),
            consequences = stringResource(R.string.trash_delete_forever_consequences),
            confirmLabel = stringResource(R.string.trash_delete_forever_confirm),
            helpTopic = HelpTopic.TRASH_PERMANENT_DELETE,
            onConfirm = {
                viewModel.permanentlyDeleteItem(target)
                deleteConfirmTarget = null
            },
            onDismiss = { deleteConfirmTarget = null }
        )
    }

    val eligiblePurgeCount = remember(uiState.rawItems) {
        uiState.rawItems.count { it.permanentDeleteSupported && it.canPermanentlyDelete }
    }

    if (showEmptyConfirm) {
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.trash_empty_title),
            message = pluralStringResource(R.plurals.trash_empty_msg, eligiblePurgeCount, eligiblePurgeCount),
            consequences = pluralStringResource(R.plurals.trash_empty_consequences, eligiblePurgeCount, eligiblePurgeCount),
            confirmLabel = pluralStringResource(R.plurals.trash_empty_confirm, eligiblePurgeCount, eligiblePurgeCount),
            helpTopic = HelpTopic.TRASH_PERMANENT_DELETE,
            onConfirm = {
                viewModel.emptyEligibleTrash()
                showEmptyConfirm = false
            },
            onDismiss = { showEmptyConfirm = false }
        )
    }

    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background),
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
                        LabelWithCounterBadge(
                            label = stringResource(R.string.nav_trash),
                            count = uiState.rawItems.size,
                            tone = CounterBadgeTone.PRIMARY,
                            size = CounterBadgeSize.STANDARD,
                            textStyle = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.trash_retention_subtitle, NotePolicies.TRASH_RETENTION_DAYS),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (eligiblePurgeCount > 0) {
                        IconButton(
                            enabled = !uiState.isProcessing,
                            onClick = { showEmptyConfirm = true }
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = stringResource(R.string.trash_empty_desc))
                        }
                    }
                    ContextualHelpIcon(topic = HelpTopic.TRASH_BIN)
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(R.string.trash_info_banner, NotePolicies.TRASH_RETENTION_DAYS),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            OutlinedTextField(
                value = uiState.query,
                onValueChange = { viewModel.setQuery(it) },
                placeholder = { Text(stringResource(R.string.trash_search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.query.isNotBlank()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.d3_action_clear))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = uiState.typeFilter == null,
                        onClick = { viewModel.setTypeFilter(null) },
                        label = {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.tr_list_filter_all),
                                count = uiState.rawItems.size,
                                tone = if (uiState.typeFilter == null) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true
                            )
                        }
                    )
                }
                items(TrashItemType.entries) { type ->
                    val count = uiState.rawItems.count { it.type == type }
                    FilterChip(
                        selected = uiState.typeFilter == type,
                        onClick = { viewModel.setTypeFilter(if (uiState.typeFilter == type) null else type) },
                        label = {
                            LabelWithCounterBadge(
                                label = stringResource(trashItemTypeLabelRes(type)),
                                count = count,
                                tone = if (uiState.typeFilter == type) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true
                            )
                        }
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = uiState.scopeFilter == null,
                        onClick = { viewModel.setScopeFilter(null) },
                        label = { Text(stringResource(R.string.trash_scope_all)) }
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.scopeFilter == NoteDeleteScope.PERSONAL,
                        onClick = {
                            viewModel.setScopeFilter(if (uiState.scopeFilter == NoteDeleteScope.PERSONAL) null else NoteDeleteScope.PERSONAL)
                        },
                        label = { Text(stringResource(noteDeleteScopeLabelRes(NoteDeleteScope.PERSONAL))) }
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.scopeFilter == NoteDeleteScope.CONTEXT_SHARED,
                        onClick = {
                            viewModel.setScopeFilter(if (uiState.scopeFilter == NoteDeleteScope.CONTEXT_SHARED) null else NoteDeleteScope.CONTEXT_SHARED)
                        },
                        label = { Text(stringResource(noteDeleteScopeLabelRes(NoteDeleteScope.CONTEXT_SHARED))) }
                    )
                }
            }

            if (uiState.isLoading) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (uiState.visibleItems.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            stringResource(if (uiState.rawItems.isEmpty()) R.string.trash_empty_state else R.string.trash_no_filter_results),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(uiState.visibleItems, key = { "${it.type.name}:${it.id}" }) { item ->
                        TrashItemCard(
                            item = item,
                            busy = uiState.isProcessing,
                            onRestore = { viewModel.restoreItem(item) },
                            onDeleteForever = { deleteConfirmTarget = item }
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun TrashItemCard(
    item: TrashItem,
    busy: Boolean,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        stringResource(trashItemTypeLabelRes(item.type)),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (item.daysRemaining <= 3) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        if (item.isExpired) {
                            stringResource(R.string.trash_expired_badge, NotePolicies.TRASH_RETENTION_DAYS)
                        } else {
                            pluralStringResource(R.plurals.trash_days_remaining, item.daysRemaining, item.daysRemaining)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (item.daysRemaining <= 3) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item.subtitle.isNotBlank()) {
                Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(
                "${item.originLabel} · ${stringResource(noteDeleteScopeLabelRes(item.deleteScope))}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                stringResource(R.string.trash_deleted_at, formatNoteTimestamp(item.deletedAtMillis)) +
                    if (item.deletedByName.isNotBlank()) stringResource(R.string.trash_deleted_by_suffix, item.deletedByName) else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    enabled = item.canRestore && !busy,
                    onClick = onRestore,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.d3_action_restore), style = MaterialTheme.typography.labelMedium)
                }
                if (item.permanentDeleteSupported) {
                    Button(
                        enabled = item.canPermanentlyDelete && !busy,
                        onClick = onDeleteForever,
                        colors = ButtonDefaults.buttonColors(containerColor = MedTheme.colors.danger, contentColor = MedTheme.colors.onDanger),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_delete), style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Text(
                        stringResource(R.string.trash_clinical_protected),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun trashItemTypeLabelRes(type: TrashItemType): Int = when (type) {
    TrashItemType.NOTE -> R.string.trash_type_note
    TrashItemType.NOTE_GROUP -> R.string.trash_type_note_group
    TrashItemType.TREATMENT -> R.string.trash_type_treatment
    TrashItemType.THERAPY -> R.string.trash_type_therapy
}

private fun noteDeleteScopeLabelRes(scope: NoteDeleteScope): Int = when (scope) {
    NoteDeleteScope.PERSONAL -> R.string.trash_scope_personal
    NoteDeleteScope.CONTEXT_SHARED -> R.string.trash_scope_shared
    NoteDeleteScope.NONE -> R.string.trash_scope_recorded
}
