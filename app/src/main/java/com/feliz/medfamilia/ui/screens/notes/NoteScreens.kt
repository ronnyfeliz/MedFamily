package com.feliz.medfamilia.ui.screens.notes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.feliz.medfamilia.data.model.MedicalOrPersonalNote
import com.feliz.medfamilia.data.model.NoteContextType
import com.feliz.medfamilia.data.model.NotePrivacyMode
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.components.notes.NoteBoardContent
import com.feliz.medfamilia.ui.components.notes.NoteExportGroupsZipDialog
import com.feliz.medfamilia.ui.components.notes.NoteExportSingleDialog
import com.feliz.medfamilia.ui.components.notes.NoteGroupEditDialog
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.NoteColorCatalog
import com.feliz.medfamilia.ui.viewmodel.NoteUiState
import com.feliz.medfamilia.ui.viewmodel.NoteViewModel
import com.feliz.medfamilia.ui.viewmodel.NoteViewModelFactory
import com.feliz.medfamilia.util.NotePolicies
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TreatmentPolicies

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteScopeScaffold(
    title: String,
    subtitle: String,
    uiState: NoteUiState,
    viewModel: NoteViewModel,
    defaultContextType: NoteContextType,
    allowedPrivacyModes: List<NotePrivacyMode>,
    canCreate: Boolean,
    readOnlyNotice: String = "",
    showOriginBadges: Boolean = false,
    onBack: () -> Unit,
    onOpenDrawer: (() -> Unit)? = null,
    onOpenTrash: (() -> Unit)? = null,
    onExportSingleNote: (MedicalOrPersonalNote) -> Unit = {},
    onExportGroups: () -> Unit = {},
    canEditPredicate: (MedicalOrPersonalNote) -> Boolean,
    canChangePrivacyPredicate: (MedicalOrPersonalNote) -> Boolean,
    canTrashPredicate: (MedicalOrPersonalNote) -> Boolean,
    headerExtra: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var exportSingleTarget by remember { mutableStateOf<MedicalOrPersonalNote?>(null) }
    var showExportGroupsDialog by remember { mutableStateOf(false) }
    var openedGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var showFolderMenu by remember { mutableStateOf(false) }
    var editOpenedGroupTarget by remember { mutableStateOf<com.feliz.medfamilia.data.model.NoteGroup?>(null) }
    var deleteOpenedGroupTarget by remember { mutableStateOf<com.feliz.medfamilia.data.model.NoteGroup?>(null) }
    val isDark = MedTheme.isDark

    val openedGroup = remember(openedGroupId, uiState.groups) {
        openedGroupId?.let { id -> uiState.groups.firstOrNull { it.groupId == id } }
    }
    LaunchedEffect(uiState.isLoading, uiState.groups, openedGroupId) {
        if (!uiState.isLoading && openedGroupId != null && uiState.groups.none { it.groupId == openedGroupId }) {
            openedGroupId = null
        }
    }

    editOpenedGroupTarget?.let { grp ->
        NoteGroupEditDialog(
            group = grp,
            isDark = isDark,
            onSave = { newName, newColor ->
                viewModel.renameOrRecolorGroup(grp.groupId, newName, newColor, null)
                editOpenedGroupTarget = null
            },
            onDismiss = { editOpenedGroupTarget = null }
        )
    }

    deleteOpenedGroupTarget?.let { grp ->
        val countInGroup = uiState.rawNotes.count { it.groupId == grp.groupId }
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.notes_delete_group_title),
            itemDescription = grp.name,
            message = stringResource(R.string.notes_delete_group_msg),
            consequences = if (countInGroup > 0) {
                pluralStringResource(R.plurals.notes_delete_group_consequences, countInGroup, countInGroup)
            } else {
                stringResource(R.string.notes_delete_group_empty_consequences)
            },
            confirmLabel = stringResource(R.string.action_confirm_upper),
            onConfirm = {
                openedGroupId = null
                viewModel.moveGroupToTrash(grp.groupId)
                deleteOpenedGroupTarget = null
            },
            onDismiss = { deleteOpenedGroupTarget = null }
        )
    }

    exportSingleTarget?.let { target ->
        NoteExportSingleDialog(
            note = target,
            uiState = uiState,
            onDismiss = { exportSingleTarget = null }
        )
    }

    if (showExportGroupsDialog) {
        NoteExportGroupsZipDialog(
            scopeLabel = title,
            uiState = uiState,
            onDismiss = { showExportGroupsDialog = false }
        )
    }

    LaunchedEffect(uiState.undoAction?.actionId) {
        val action = uiState.undoAction ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = action.label,
            actionLabel = context.getString(R.string.notes_undo_upper),
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.performUndo(action)
        } else {
            viewModel.clearUndo()
        }
    }

    LaunchedEffect(uiState.statusBanner, uiState.errorMessage) {
        val msg = uiState.errorMessage ?: uiState.statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        viewModel.clearBanners()
    }

    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background),
                    navigationIcon = {
                    if (openedGroup != null) {
                        IconButton(onClick = { SoundManager.playClick(context); openedGroupId = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.notes_back_to_notes_desc))
                        }
                    } else if (onOpenDrawer != null) {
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
                    if (openedGroup != null) {
                        val grpPal = NoteColorCatalog.resolve(openedGroup.colorKey)
                        val count = uiState.rawNotes.count { it.groupId == openedGroup.groupId }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = grpPal.borderFor(isDark),
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    openedGroup.name,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    pluralStringResource(R.plurals.notes_count_label, count, count),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        Column {
                            Text(
                                title,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (subtitle.isNotBlank()) {
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (openedGroup != null && canCreate) {
                        Box {
                            IconButton(onClick = { showFolderMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.notes_group_options_desc))
                            }
                            DropdownMenu(expanded = showFolderMenu, onDismissRequest = { showFolderMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.notes_group_rename_color)) },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = { showFolderMenu = false; editOpenedGroupTarget = openedGroup }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.notes_delete_group_title), color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = { showFolderMenu = false; deleteOpenedGroupTarget = openedGroup }
                                )
                            }
                        }
                    } else if (onOpenTrash != null) {
                        IconButton(onClick = { SoundManager.playClick(context); onOpenTrash() }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.notes_open_trash_desc))
                        }
                    }
                    ContextualHelpIcon(topic = HelpTopic.NOTES_BOARD)
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (openedGroup == null) {
                headerExtra?.invoke()
            }
            NoteBoardContent(
                uiState = uiState,
                defaultContextType = defaultContextType,
                allowedPrivacyModes = allowedPrivacyModes,
                canCreate = canCreate,
                readOnlyNotice = readOnlyNotice,
                showOriginBadges = showOriginBadges,
                onCreateNote = { t, c, color, grp, priv, allowed, links, remEnabled, remAt ->
                    viewModel.createNote(defaultContextType, t, c, color, grp, priv, allowed, links, remEnabled, remAt)
                },
                onEditNote = { n, t, c, color, grp, priv, allowed, links, remEnabled, remAt ->
                    viewModel.editNote(n, t, c, color, grp, priv, allowed, links, remEnabled, remAt)
                },
                onChangeColor = { n, color -> viewModel.changeNoteColor(n, color) },
                onMoveToGroup = { n, grp -> viewModel.moveNoteToGroup(n, grp) },
                onMoveToTrash = { n -> viewModel.moveToTrash(n) },
                onOpenRevisions = { n -> viewModel.loadRevisions(n.noteId) },
                onRestoreRevision = { n, rev -> viewModel.restoreRevisionVersion(n, rev) },
                onExportSingleNote = { note ->
                    exportSingleTarget = note
                    onExportSingleNote(note)
                },
                onExportGroups = {
                    showExportGroupsDialog = true
                    onExportGroups()
                },
                onViewModeChange = { viewModel.setViewMode(it) },
                onSortChange = { viewModel.setSortOption(it) },
                onFilterChange = { viewModel.updateFilter(it) },
                onCreateGroup = { name, color -> viewModel.createGroup(name, color) },
                onUpdateGroup = { gid, name, color, arch -> viewModel.renameOrRecolorGroup(gid, name, color, arch) },
                onTrashGroup = { gid -> viewModel.moveGroupToTrash(gid) },
                onAssignNotesToGroup = { notes, gid -> viewModel.assignNotesToGroup(notes, gid) },
                openedGroupId = openedGroupId,
                onOpenGroupChange = { openedGroupId = it },
                canEditPredicate = canEditPredicate,
                canChangePrivacyPredicate = canChangePrivacyPredicate,
                canTrashPredicate = canTrashPredicate,
                onRetry = { viewModel.reloadCurrentScope() },
                modifier = Modifier.fillMaxSize()
            )
        }
        }
    }
}

@Composable
fun ChatNotesScreen(
    familyId: String,
    onBack: () -> Unit,
    onOpenTrash: (() -> Unit)? = null,
    viewModel: NoteViewModel = viewModel(factory = NoteViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    LaunchedEffect(familyId) {
        viewModel.loadFamilyChatNotes(familyId)
    }

    val fam = uiState.activeFamily
    val uid = uiState.currentUid
    val myMember = uiState.activeFamilyMember
    val isChatInactive = fam != null && (!fam.chatActive || fam.deleted)
    val allowedModes = remember {
        NotePolicies.resolveAllowedPrivacyModes(NoteContextType.FAMILY_CHAT)
    }
    val canCreate = remember(uid, fam, myMember) {
        NotePolicies.canCreateNoteInContext(
            uid = uid,
            context = NoteContextType.FAMILY_CHAT,
            family = fam,
            familyMember = myMember
        )
    }
    val readOnlyNotice = if (isChatInactive) {
        stringResource(R.string.notes_chat_inactive_notice)
    } else ""

    NoteScopeScaffold(
        title = fam?.name?.let { stringResource(R.string.notes_chat_title_fmt, it) } ?: stringResource(R.string.notes_chat_title_default),
        subtitle = stringResource(R.string.notes_chat_subtitle),
        uiState = uiState,
        viewModel = viewModel,
        defaultContextType = NoteContextType.FAMILY_CHAT,
        allowedPrivacyModes = allowedModes,
        canCreate = canCreate && !isChatInactive,
        readOnlyNotice = readOnlyNotice,
        showOriginBadges = false,
        onBack = onBack,
        onOpenTrash = onOpenTrash,
        canEditPredicate = { note ->
            !isChatInactive && NotePolicies.canEditNote(note, uid, family = fam, familyMember = myMember)
        },
        canChangePrivacyPredicate = { note ->
            !isChatInactive && NotePolicies.canChangePrivacy(note, uid)
        },
        canTrashPredicate = { note ->
            !isChatInactive && NotePolicies.canMoveToTrash(note, uid, family = fam, familyMember = myMember)
        },
        headerExtra = {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        stringResource(R.string.notes_chat_privacy_banner),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    )
}

@Composable
fun TreatmentNotesScreen(
    treatmentId: String,
    onBack: () -> Unit,
    onOpenTrash: (() -> Unit)? = null,
    viewModel: NoteViewModel = viewModel(factory = NoteViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    LaunchedEffect(treatmentId) {
        viewModel.loadTreatmentNotes(treatmentId)
    }

    val tr = uiState.activeTreatment
    val uid = uiState.currentUid
    val isFinalized = tr != null && (TreatmentPolicies.isFinalized(tr) || tr.archived || tr.deletedAt != null)
    val allowedModes = remember(tr?.treatmentId, tr?.familyId) {
        NotePolicies.resolveAllowedPrivacyModes(NoteContextType.TREATMENT, tr)
    }
    val canCreate = remember(uid, tr, uiState.activeTreatmentPermCtx) {
        NotePolicies.canCreateNoteInContext(
            uid = uid,
            context = NoteContextType.TREATMENT,
            treatment = tr,
            treatmentPermCtx = uiState.activeTreatmentPermCtx
        )
    }
    val readOnlyNotice = when {
        tr == null -> ""
        tr.deletedAt != null || tr.archived ->
            stringResource(R.string.notes_tr_archived_notice)
        TreatmentPolicies.isFinalized(tr) ->
            stringResource(R.string.notes_tr_finalized_notice, tr.estado)
        else -> ""
    }
    val subtitle = when {
        tr == null -> stringResource(R.string.notes_tr_loading_sub)
        tr.familyId.isBlank() -> stringResource(R.string.notes_tr_private_sub, tr.patientName)
        else -> stringResource(
            R.string.notes_tr_family_sub,
            tr.patientName,
            uiState.activeFamily?.name ?: stringResource(R.string.notes_family_group_fallback)
        )
    }

    NoteScopeScaffold(
        title = tr?.nombre?.let { stringResource(R.string.notes_chat_title_fmt, it) } ?: stringResource(R.string.notes_tr_title_default),
        subtitle = subtitle,
        uiState = uiState,
        viewModel = viewModel,
        defaultContextType = NoteContextType.TREATMENT,
        allowedPrivacyModes = allowedModes,
        canCreate = canCreate && !isFinalized,
        readOnlyNotice = readOnlyNotice,
        showOriginBadges = false,
        onBack = onBack,
        onOpenTrash = onOpenTrash,
        canEditPredicate = { note ->
            !isFinalized && NotePolicies.canEditNote(note, uid, tr, uiState.activeTreatmentPermCtx)
        },
        canChangePrivacyPredicate = { note ->
            !isFinalized &&
                tr != null &&
                tr.familyId.isNotBlank() &&
                NotePolicies.canChangePrivacy(note, uid, tr)
        },
        canTrashPredicate = { note ->
            !isFinalized && NotePolicies.canMoveToTrash(note, uid, tr, uiState.activeTreatmentPermCtx)
        },
        headerExtra = if (tr != null && tr.familyId.isBlank()) {
            {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            stringResource(R.string.notes_tr_private_banner),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        } else null
    )
}

@Composable
fun GeneralNotesScreen(
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenMyNotes: () -> Unit,
    onOpenTrash: (() -> Unit)? = null,
    viewModel: NoteViewModel = viewModel(factory = NoteViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) {
        viewModel.loadGeneralNotes()
    }
    val uid = uiState.currentUid

    NoteScopeScaffold(
        title = stringResource(R.string.nav_general_notes),
        subtitle = stringResource(R.string.notes_general_subtitle),
        uiState = uiState,
        viewModel = viewModel,
        defaultContextType = NoteContextType.GENERAL,
        allowedPrivacyModes = listOf(NotePrivacyMode.PRIVATE_OWNER),
        canCreate = uid.isNotBlank(),
        readOnlyNotice = "",
        showOriginBadges = false,
        onBack = onBack,
        onOpenDrawer = onOpenDrawer,
        onOpenTrash = onOpenTrash,
        canEditPredicate = { note -> NotePolicies.canEditNote(note, uid) },
        canChangePrivacyPredicate = { false },
        canTrashPredicate = { note -> NotePolicies.canMoveToTrash(note, uid) },
        headerExtra = {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        stringResource(R.string.notes_general_banner),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenMyNotes, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        ActionButtonLabel(
                            text = stringResource(R.string.nav_my_notes),
                            icon = Icons.Default.EditNote,
                            iconSize = 16.dp,
                            spacing = 4.dp,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    )
}

@Composable
fun MyNotesScreen(
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenGeneralNotes: () -> Unit,
    onOpenTrash: (() -> Unit)? = null,
    viewModel: NoteViewModel = viewModel(factory = NoteViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) {
        viewModel.loadMyNotes()
    }
    val uid = uiState.currentUid

    NoteScopeScaffold(
        title = stringResource(R.string.nav_my_notes),
        subtitle = stringResource(R.string.notes_my_subtitle),
        uiState = uiState,
        viewModel = viewModel,
        defaultContextType = NoteContextType.GENERAL,
        allowedPrivacyModes = listOf(NotePrivacyMode.PRIVATE_OWNER),
        canCreate = uid.isNotBlank(),
        readOnlyNotice = "",
        showOriginBadges = true,
        onBack = onBack,
        onOpenDrawer = onOpenDrawer,
        onOpenTrash = onOpenTrash,
        canEditPredicate = { note ->
            val tr = uiState.allTreatmentsMap[note.treatmentId]
            val trPerm = tr?.familyId?.let { uiState.allTreatmentPermsMap[it] }
            val fam = uiState.allFamiliesMap[note.familyId]
            val mem = uiState.allMembersByFamily[note.familyId]
            NotePolicies.canEditNote(note, uid, tr, trPerm, fam, mem)
        },
        canChangePrivacyPredicate = { note ->
            val tr = uiState.allTreatmentsMap[note.treatmentId]
            NotePolicies.canChangePrivacy(note, uid, tr)
        },
        canTrashPredicate = { note ->
            val tr = uiState.allTreatmentsMap[note.treatmentId]
            val trPerm = tr?.familyId?.let { uiState.allTreatmentPermsMap[it] }
            val fam = uiState.allFamiliesMap[note.familyId]
            val mem = uiState.allMembersByFamily[note.familyId]
            NotePolicies.canMoveToTrash(note, uid, tr, trPerm, fam, mem)
        },
        headerExtra = {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.FolderCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        stringResource(R.string.notes_my_banner),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenGeneralNotes, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        ActionButtonLabel(
                            text = stringResource(R.string.notes_general_short),
                            icon = Icons.Default.Lock,
                            iconSize = 16.dp,
                            spacing = 4.dp,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    )
}
