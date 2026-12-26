package com.feliz.medfamilia.ui.components.notes

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.MedicalOrPersonalNote
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.data.model.NoteContextType
import com.feliz.medfamilia.data.model.NoteFilterState
import com.feliz.medfamilia.data.model.NoteGroup
import com.feliz.medfamilia.data.model.NoteLinkAttachment
import com.feliz.medfamilia.data.model.NotePrivacyMode
import com.feliz.medfamilia.data.model.NoteRevision
import com.feliz.medfamilia.data.model.NoteRevisionType
import com.feliz.medfamilia.data.model.NoteSortOption
import com.feliz.medfamilia.data.model.NoteViewMode
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.MedDateSelectorField
import com.feliz.medfamilia.ui.components.MedTimeSelectorField
import com.feliz.medfamilia.ui.components.help.ContextualHelpHeaderRow
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.viewmodel.NoteUiState
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.ChatOnlineLinkParser
import com.feliz.medfamilia.util.ChatUrlValidator
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.NoteColorCatalog
import com.feliz.medfamilia.util.NotePolicies
import com.feliz.medfamilia.util.SettingsManager
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

fun formatNoteTimestamp(millis: Long, noDateLabel: String = "Sin fecha"): String {
    if (millis <= 0L) return noDateLabel
    return runCatching {
        val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", AppLocaleManager.activeLocale())
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(fmt)
    }.getOrDefault(noDateLabel)
}

@Composable
fun NoteBoardContent(
    uiState: NoteUiState,
    defaultContextType: NoteContextType,
    allowedPrivacyModes: List<NotePrivacyMode>,
    canCreate: Boolean,
    readOnlyNotice: String = "",
    showOriginBadges: Boolean = false,
    onCreateNote: (title: String, content: String, colorKey: String, groupId: String, privacy: NotePrivacyMode, allowedUids: List<String>, links: List<NoteLinkAttachment>, remEnabled: Boolean, remAt: Long?) -> Unit,
    onEditNote: (note: MedicalOrPersonalNote, title: String, content: String, colorKey: String, groupId: String, privacy: NotePrivacyMode, allowedUids: List<String>, links: List<NoteLinkAttachment>, remEnabled: Boolean, remAt: Long?) -> Unit,
    onChangeColor: (MedicalOrPersonalNote, String) -> Unit,
    onMoveToGroup: (MedicalOrPersonalNote, String) -> Unit,
    onMoveToTrash: (MedicalOrPersonalNote) -> Unit,
    onOpenRevisions: (MedicalOrPersonalNote) -> Unit,
    onRestoreRevision: (MedicalOrPersonalNote, NoteRevision) -> Unit,
    onExportSingleNote: (MedicalOrPersonalNote) -> Unit = {},
    onExportGroups: () -> Unit = {},
    onViewModeChange: (NoteViewMode) -> Unit,
    onSortChange: (NoteSortOption) -> Unit,
    onFilterChange: (NoteFilterState) -> Unit,
    onCreateGroup: (name: String, colorKey: String) -> Unit,
    onUpdateGroup: (groupId: String, newName: String?, newColorKey: String?, archived: Boolean?) -> Unit,
    onTrashGroup: (groupId: String) -> Unit,
    onAssignNotesToGroup: (notes: List<MedicalOrPersonalNote>, targetGroupId: String) -> Unit = { notes, gid ->
        notes.forEach { onMoveToGroup(it, gid) }
    },
    openedGroupId: String? = null,
    onOpenGroupChange: (String?) -> Unit = {},
    canEditPredicate: (MedicalOrPersonalNote) -> Boolean,
    canChangePrivacyPredicate: (MedicalOrPersonalNote) -> Boolean,
    canTrashPredicate: (MedicalOrPersonalNote) -> Boolean,
    onRetry: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDark = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    var showFilters by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showGroupManager by remember { mutableStateOf(false) }
    var editorTarget by remember { mutableStateOf<Pair<MedicalOrPersonalNote?, Boolean>?>(null) } // note? to isCreate
    var detailTarget by remember { mutableStateOf<MedicalOrPersonalNote?>(null) }
    var colorPickerTarget by remember { mutableStateOf<MedicalOrPersonalNote?>(null) }
    var moveGroupTarget by remember { mutableStateOf<MedicalOrPersonalNote?>(null) }
    var trashConfirmTarget by remember { mutableStateOf<MedicalOrPersonalNote?>(null) }
    var renameGroupTarget by remember { mutableStateOf<NoteGroup?>(null) }
    var deleteGroupTarget by remember { mutableStateOf<NoteGroup?>(null) }
    var addExistingToGroupTarget by remember { mutableStateOf<NoteGroup?>(null) }
    var folderQuery by remember(openedGroupId) { mutableStateOf("") }

    val groupsById = remember(uiState.groups) { uiState.groups.associateBy { it.groupId } }
    val activeGroups = remember(uiState.groups) { uiState.groups.filter { !it.archived } }
    val visibleFolders = remember(uiState.groups, uiState.filterState.includeArchivedGroups) {
        uiState.groups.filter { uiState.filterState.includeArchivedGroups || !it.archived }
    }
    val openedGroup = openedGroupId?.let { groupsById[it] }
    val noteCountsByGroupId = remember(uiState.rawNotes) {
        uiState.rawNotes.groupingBy { it.groupId }.eachCount()
    }

    BackHandler(enabled = openedGroup != null) {
        onOpenGroupChange(null)
    }

    editorTarget?.let { (editingNote, _) ->
        NoteEditorDialog(
            initialNote = editingNote,
            initialGroupId = if (editingNote == null) openedGroup?.groupId.orEmpty() else "",
            defaultContext = editingNote?.let { NotePolicies.parseContext(it.contextType) } ?: defaultContextType,
            groups = activeGroups,
            members = uiState.activeMembers,
            memberProfiles = uiState.memberProfiles,
            currentUid = uiState.currentUid,
            allowedPrivacyModes = editingNote?.let { note ->
                val tr = uiState.activeTreatment ?: uiState.allTreatmentsMap[note.treatmentId]
                NotePolicies.resolveAllowedPrivacyModes(NotePolicies.parseContext(note.contextType), tr)
            } ?: allowedPrivacyModes,
            canChangePrivacy = editingNote == null || canChangePrivacyPredicate(editingNote),
            onQuickCreateGroup = onCreateGroup,
            onSave = { title, content, colorKey, groupId, privacy, allowedUids, links, remEnabled, remAt ->
                if (editingNote == null) {
                    onCreateNote(title, content, colorKey, groupId, privacy, allowedUids, links, remEnabled, remAt)
                } else {
                    onEditNote(editingNote, title, content, colorKey, groupId, privacy, allowedUids, links, remEnabled, remAt)
                }
                editorTarget = null
            },
            onDismiss = { editorTarget = null }
        )
    }

    detailTarget?.let { selectedNote ->
        // Keep synced with latest uiState version after restoreVersion or edit
        val liveNote = uiState.rawNotes.firstOrNull { it.noteId == selectedNote.noteId } ?: selectedNote
        val canEditThis = canEditPredicate(liveNote)
        val canTrashThis = canTrashPredicate(liveNote)
        NoteDetailAndHistoryDialog(
            note = liveNote,
            group = groupsById[liveNote.groupId],
            revisions = uiState.selectedNoteRevisions,
            isLoadingRevisions = uiState.isLoadingRevisions,
            canEdit = canEditThis,
            canTrash = canTrashThis,
            onLoadRevisions = { onOpenRevisions(liveNote) },
            onRestoreVersion = { rev -> onRestoreRevision(liveNote, rev) },
            onEdit = {
                detailTarget = null
                editorTarget = liveNote to false
            },
            onExport = {
                onExportSingleNote(liveNote)
            },
            onMoveToTrash = {
                detailTarget = null
                trashConfirmTarget = liveNote
            },
            onDismiss = { detailTarget = null }
        )
    }

    colorPickerTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { colorPickerTarget = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.note_color_title), fontWeight = FontWeight.Bold) },
            text = {
                NoteColorPickerGrid(
                    selectedKey = target.colorKey,
                    isDark = isDark,
                    onSelect = { key ->
                        onChangeColor(target, key)
                        colorPickerTarget = null
                    }
                )
            },
            confirmButton = { TextButton(onClick = { colorPickerTarget = null }) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) } }
        )
    }

    moveGroupTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { moveGroupTarget = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.note_move_group_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (target.groupId.isBlank()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth().clickable {
                            onMoveToGroup(target, "")
                            moveGroupTarget = null
                        }
                    ) {
                        Text(stringResource(R.string.nexp_ungrouped), modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Medium)
                    }
                    activeGroups.forEach { grp ->
                        val colorOpt = NoteColorCatalog.resolve(grp.colorKey)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colorOpt.backgroundFor(isDark),
                            border = BorderStroke(
                                if (target.groupId == grp.groupId) 2.dp else 1.dp,
                                if (target.groupId == grp.groupId) MaterialTheme.colorScheme.primary else colorOpt.borderFor(isDark)
                            ),
                            modifier = Modifier.fillMaxWidth().clickable {
                                onMoveToGroup(target, grp.groupId)
                                moveGroupTarget = null
                            }
                        ) {
                            Text(grp.name, color = colorOpt.contentFor(isDark), modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Medium)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { moveGroupTarget = null }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
        )
    }

    trashConfirmTarget?.let { target ->
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.note_trash_title),
            itemDescription = target.title,
            message = stringResource(R.string.note_trash_msg),
            consequences = stringResource(R.string.note_trash_cons_fmt, NotePolicies.TRASH_RETENTION_DAYS),
            confirmLabel = stringResource(R.string.action_confirm_upper),
            onConfirm = {
                onMoveToTrash(target)
                trashConfirmTarget = null
            },
            onDismiss = { trashConfirmTarget = null }
        )
    }

    renameGroupTarget?.let { target ->
        NoteGroupEditDialog(
            group = target,
            isDark = isDark,
            onSave = { newName, newColor ->
                onUpdateGroup(target.groupId, newName, newColor, null)
                renameGroupTarget = null
            },
            onDismiss = { renameGroupTarget = null }
        )
    }

    deleteGroupTarget?.let { target ->
        val countInGroup = noteCountsByGroupId[target.groupId] ?: 0
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.note_del_group_title),
            itemDescription = target.name,
            message = stringResource(R.string.note_del_group_msg),
            consequences = if (countInGroup > 0) {
                stringResource(R.string.note_del_group_cons_fmt, countInGroup)
            } else {
                stringResource(R.string.note_del_group_cons_empty)
            },
            confirmLabel = stringResource(R.string.action_confirm_upper),
            onConfirm = {
                if (openedGroupId == target.groupId) onOpenGroupChange(null)
                onTrashGroup(target.groupId)
                deleteGroupTarget = null
            },
            onDismiss = { deleteGroupTarget = null }
        )
    }

    addExistingToGroupTarget?.let { target ->
        val eligibleNotes = remember(uiState.rawNotes, target.groupId) {
            uiState.rawNotes.filter { note ->
                note.groupId != target.groupId && canEditPredicate(note)
            }
        }
        AddExistingNotesToGroupDialog(
            group = target,
            candidateNotes = eligibleNotes,
            groupsById = groupsById,
            isDark = isDark,
            onConfirm = { selected ->
                onAssignNotesToGroup(selected, target.groupId)
                addExistingToGroupTarget = null
            },
            onDismiss = { addExistingToGroupTarget = null }
        )
    }

    if (showGroupManager) {
        NoteGroupManagerDialog(
            groups = uiState.groups,
            canWrite = canCreate,
            isDark = isDark,
            onCreateGroup = onCreateGroup,
            onUpdateGroup = onUpdateGroup,
            onTrashGroup = { gid ->
                groupsById[gid]?.let { deleteGroupTarget = it }
            },
            onDismiss = { showGroupManager = false }
        )
    }

    if (openedGroup != null) {
        val folderNotes = remember(uiState.rawNotes, openedGroup.groupId, folderQuery, uiState.sortOption, groupsById) {
            val base = uiState.rawNotes.filter { it.groupId == openedGroup.groupId }
            NotePolicies.filterAndSortNotes(
                notes = base,
                filter = NoteFilterState(query = folderQuery, includeArchivedGroups = true),
                sort = uiState.sortOption,
                groupsById = groupsById
            )
        }
        val canAddExisting = remember(uiState.rawNotes, openedGroup.groupId) {
            uiState.rawNotes.any { it.groupId != openedGroup.groupId && canEditPredicate(it) }
        }
        val folderPalette = NoteColorCatalog.resolve(openedGroup.colorKey)

        Box(modifier = modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = folderPalette.backgroundFor(isDark),
                    border = BorderStroke(1.dp, folderPalette.borderFor(isDark)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = folderPalette.borderFor(isDark),
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = openedGroup.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = folderPalette.contentFor(isDark),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val folderCount = noteCountsByGroupId[openedGroup.groupId] ?: 0
                            val countLabel = pluralStringResource(R.plurals.note_folder_count, folderCount, folderCount)
                            Text(
                                text = if (openedGroup.archived) stringResource(R.string.note_archived_suffix_fmt, countLabel) else countLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = folderPalette.contentFor(isDark).copy(alpha = 0.78f)
                            )
                        }
                        if (canCreate && canAddExisting) {
                            OutlinedButton(
                                onClick = { addExistingToGroupTarget = openedGroup },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                ActionButtonLabel(stringResource(R.string.note_add_existing), Icons.Default.PlaylistAdd, iconSize = 16.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = folderQuery,
                    onValueChange = { folderQuery = it },
                    placeholder = { Text(stringResource(R.string.note_search_folder_fmt, openedGroup.name), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (folderQuery.isNotBlank()) {
                            IconButton(onClick = { folderQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear_search))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                when {
                    uiState.isLoading -> {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    folderNotes.isEmpty() -> {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(52.dp),
                                    tint = folderPalette.borderFor(isDark)
                                )
                                Text(
                                    stringResource(if (folderQuery.isBlank()) R.string.note_folder_empty else R.string.note_no_match),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (folderQuery.isBlank() && canCreate) {
                                    Text(
                                        stringResource(R.string.note_folder_empty_sub_fmt, openedGroup.name),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { editorTarget = null to true }) {
                                            ActionButtonLabel(stringResource(R.string.note_new_btn), Icons.Default.Add, iconSize = 16.dp)
                                        }
                                        if (canAddExisting) {
                                            OutlinedButton(onClick = { addExistingToGroupTarget = openedGroup }) {
                                                ActionButtonLabel(stringResource(R.string.note_add_existing), Icons.Default.PlaylistAdd, iconSize = 16.dp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    uiState.viewMode == NoteViewMode.GRID -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 165.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 84.dp)
                        ) {
                            gridItems(folderNotes, key = { it.noteId }) { note ->
                                NoteItemCard(
                                    note = note,
                                    group = openedGroup,
                                    isGrid = true,
                                    isDark = isDark,
                                    showOriginBadge = showOriginBadges,
                                    canEdit = canEditPredicate(note),
                                    canTrash = canTrashPredicate(note),
                                    onOpen = {
                                        detailTarget = note
                                        onOpenRevisions(note)
                                    },
                                    onEdit = { editorTarget = note to false },
                                    onChangeColor = { colorPickerTarget = note },
                                    onMoveGroup = { moveGroupTarget = note },
                                    onRemoveFromGroup = if (canEditPredicate(note)) {
                                        { onMoveToGroup(note, "") }
                                    } else null,
                                    onExport = { onExportSingleNote(note) },
                                    onMoveToTrash = { trashConfirmTarget = note }
                                )
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 84.dp)
                        ) {
                            items(folderNotes, key = { it.noteId }) { note ->
                                NoteItemCard(
                                    note = note,
                                    group = openedGroup,
                                    isGrid = false,
                                    isDark = isDark,
                                    showOriginBadge = showOriginBadges,
                                    canEdit = canEditPredicate(note),
                                    canTrash = canTrashPredicate(note),
                                    onOpen = {
                                        detailTarget = note
                                        onOpenRevisions(note)
                                    },
                                    onEdit = { editorTarget = note to false },
                                    onChangeColor = { colorPickerTarget = note },
                                    onMoveGroup = { moveGroupTarget = note },
                                    onRemoveFromGroup = if (canEditPredicate(note)) {
                                        { onMoveToGroup(note, "") }
                                    } else null,
                                    onExport = { onExportSingleNote(note) },
                                    onMoveToTrash = { trashConfirmTarget = note }
                                )
                            }
                        }
                    }
                }
            }

            if (canCreate) {
                FloatingActionButton(
                    onClick = { editorTarget = null to true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.note_new_in_cd_fmt, openedGroup.name))
                }
            }
        }
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (readOnlyNotice.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(readOnlyNotice, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }

            uiState.statusBanner?.let { banner ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MedTheme.colors.successContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        banner,
                        color = MedTheme.colors.onSuccessContainer,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            uiState.loadErrorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                        Text(
                            err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onRetry, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            ActionButtonLabel(stringResource(R.string.action_retry), Icons.Default.Refresh, iconSize = 14.dp, spacing = 4.dp)
                        }
                    }
                }
            }

            // Search bar
            OutlinedTextField(
                value = uiState.filterState.query,
                onValueChange = { onFilterChange(uiState.filterState.copy(query = it)) },
                placeholder = { Text(stringResource(R.string.note_search_ph), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.filterState.query.isNotBlank()) {
                        IconButton(onClick = { onFilterChange(uiState.filterState.copy(query = "")) }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear_search))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Toolbar: List/Grid + Sort + Filters + Groups + Export Groups
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = uiState.viewMode == NoteViewMode.GRID,
                    onClick = {
                        onViewModeChange(if (uiState.viewMode == NoteViewMode.GRID) NoteViewMode.LIST else NoteViewMode.GRID)
                    },
                    label = { Text(stringResource(if (uiState.viewMode == NoteViewMode.GRID) R.string.note_view_grid else R.string.note_view_list)) },
                    leadingIcon = {
                        Icon(
                            if (uiState.viewMode == NoteViewMode.GRID) Icons.Default.GridView else Icons.AutoMirrored.Filled.ViewList,
                            contentDescription = stringResource(R.string.note_cd_switch_view),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
                Box {
                    FilterChip(
                        selected = false,
                        onClick = { showSortMenu = true },
                        label = { Text(uiState.sortOption.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = stringResource(R.string.note_cd_sort), modifier = Modifier.size(16.dp)) }
                    )
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        NoteSortOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.label) },
                                leadingIcon = if (uiState.sortOption == opt) {
                                    { Icon(Icons.Default.Check, contentDescription = null) }
                                } else null,
                                onClick = { showSortMenu = false; onSortChange(opt) }
                            )
                        }
                    }
                }
                FilterChip(
                    selected = showFilters || uiState.filterState.activeFilterCount > 0,
                    onClick = { showFilters = !showFilters },
                    label = {
                        val c = uiState.filterState.activeFilterCount
                        LabelWithCounterBadge(
                            label = stringResource(R.string.cat_filters),
                            count = c,
                            tone = if (showFilters || c > 0) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                            size = CounterBadgeSize.COMPACT,
                            showZero = false
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = stringResource(R.string.cat_filters), modifier = Modifier.size(16.dp)) }
                )
                OutlinedButton(
                    onClick = { showGroupManager = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    LabelWithCounterBadge(
                        label = stringResource(R.string.note_groups_btn),
                        count = uiState.groups.size,
                        tone = CounterBadgeTone.NEUTRAL,
                        size = CounterBadgeSize.COMPACT,
                        showZero = true,
                        textStyle = MaterialTheme.typography.labelSmall
                    )
                }
                if (uiState.rawNotes.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onExportGroups,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.note_export_zip_btn), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Expandable filters (Origin / Privacy / Colors)
            AnimatedVisibility(visible = showFilters) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showOriginBadges) {
                            Text(stringResource(R.string.note_origin_label), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(
                                        selected = uiState.filterState.contextFilter == null,
                                        onClick = { onFilterChange(uiState.filterState.copy(contextFilter = null)) },
                                        label = { Text(stringResource(R.string.cat_all_m)) }
                                    )
                                }
                                items(NoteContextType.entries) { ctx ->
                                    FilterChip(
                                        selected = uiState.filterState.contextFilter == ctx,
                                        onClick = { onFilterChange(uiState.filterState.copy(contextFilter = if (uiState.filterState.contextFilter == ctx) null else ctx)) },
                                        label = { Text(ctx.label) }
                                    )
                                }
                            }
                        }
                        Text(stringResource(R.string.note_privacy_label), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = uiState.filterState.privacyFilter == null,
                                    onClick = { onFilterChange(uiState.filterState.copy(privacyFilter = null)) },
                                    label = { Text(stringResource(R.string.cat_all_f)) }
                                )
                            }
                            items(NotePrivacyMode.entries) { pm ->
                                FilterChip(
                                    selected = uiState.filterState.privacyFilter == pm,
                                    onClick = { onFilterChange(uiState.filterState.copy(privacyFilter = if (uiState.filterState.privacyFilter == pm) null else pm)) },
                                    label = { Text(pm.label) }
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = uiState.filterState.includeArchivedGroups,
                                    onCheckedChange = { onFilterChange(uiState.filterState.copy(includeArchivedGroups = it)) }
                                )
                                Text(stringResource(R.string.note_show_archived), style = MaterialTheme.typography.labelSmall)
                            }
                            if (uiState.filterState.activeFilterCount > 0) {
                                TextButton(onClick = { onFilterChange(NoteFilterState(query = uiState.filterState.query)) }) {
                                    ActionButtonLabel(stringResource(R.string.medexp_clear), Icons.Default.FilterAltOff, iconSize = 16.dp)
                                }
                            }
                        }
                    }
                }
            }

            // Groups horizontal filter bar
            if (uiState.groups.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = uiState.filterState.groupIdFilter.isBlank(),
                            onClick = { onFilterChange(uiState.filterState.copy(groupIdFilter = "")) },
                            label = {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.cat_all_f),
                                    count = uiState.rawNotes.size,
                                    tone = if (uiState.filterState.groupIdFilter.isBlank()) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = true
                                )
                            }
                        )
                    }
                    item {
                        FilterChip(
                            selected = uiState.filterState.groupIdFilter == NotePolicies.UNGROUPED_FILTER_TOKEN,
                            onClick = { onFilterChange(uiState.filterState.copy(groupIdFilter = NotePolicies.UNGROUPED_FILTER_TOKEN)) },
                            label = { Text(stringResource(R.string.nexp_ungrouped)) }
                        )
                    }
                    items(uiState.groups.filter { uiState.filterState.includeArchivedGroups || !it.archived }, key = { it.groupId }) { grp ->
                        val col = NoteColorCatalog.resolve(grp.colorKey)
                        FilterChip(
                            selected = uiState.filterState.groupIdFilter == grp.groupId,
                            onClick = {
                                val nextId = if (uiState.filterState.groupIdFilter == grp.groupId) "" else grp.groupId
                                onFilterChange(uiState.filterState.copy(groupIdFilter = nextId))
                            },
                            label = {
                                Text(if (grp.archived) stringResource(R.string.note_group_archived_fmt, grp.name) else grp.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            leadingIcon = {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(col.borderFor(isDark)))
                            }
                        )
                    }
                }
            }

            // Group Folders Grid (always visible when groups exist, even if empty)
            val showFolderSection = visibleFolders.isNotEmpty() && uiState.filterState.groupIdFilter.isBlank()

            // Notes Feed
            when {
                uiState.isLoading -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                uiState.loadErrorMessage != null && uiState.rawNotes.isEmpty() -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.error)
                            Text(
                                stringResource(R.string.note_load_err),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                uiState.loadErrorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = onRetry) {
                                ActionButtonLabel(stringResource(R.string.action_retry), Icons.Default.Refresh, iconSize = 16.dp)
                            }
                        }
                    }
                }

                uiState.visibleNotes.isEmpty() -> {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (showFolderSection) {
                            NoteGroupFoldersSection(
                                folders = visibleFolders,
                                noteCounts = noteCountsByGroupId,
                                canManage = canCreate,
                                isDark = isDark,
                                onOpenGroup = { onOpenGroupChange(it.groupId) },
                                onRenameGroup = { renameGroupTarget = it },
                                onToggleArchiveGroup = { grp -> onUpdateGroup(grp.groupId, null, null, !grp.archived) },
                                onDeleteGroup = { deleteGroupTarget = it }
                            )
                        }
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    stringResource(if (uiState.rawNotes.isEmpty()) R.string.note_empty_title else R.string.note_empty_filter),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    stringResource(if (canCreate) R.string.note_empty_create_sub else R.string.note_empty_ro_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                uiState.viewMode == NoteViewMode.GRID -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 165.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 84.dp)
                    ) {
                        if (showFolderSection) {
                            item(key = "folders_header", span = { GridItemSpan(maxLineSpan) }) {
                                NoteGroupFoldersSection(
                                    folders = visibleFolders,
                                    noteCounts = noteCountsByGroupId,
                                    canManage = canCreate,
                                    isDark = isDark,
                                    onOpenGroup = { onOpenGroupChange(it.groupId) },
                                    onRenameGroup = { renameGroupTarget = it },
                                    onToggleArchiveGroup = { grp -> onUpdateGroup(grp.groupId, null, null, !grp.archived) },
                                    onDeleteGroup = { deleteGroupTarget = it }
                                )
                            }
                        }
                        gridItems(uiState.visibleNotes, key = { it.noteId }) { note ->
                            NoteItemCard(
                                note = note,
                                group = groupsById[note.groupId],
                                isGrid = true,
                                isDark = isDark,
                                showOriginBadge = showOriginBadges,
                                canEdit = canEditPredicate(note),
                                canTrash = canTrashPredicate(note),
                                onOpen = {
                                    detailTarget = note
                                    onOpenRevisions(note)
                                },
                                onEdit = { editorTarget = note to false },
                                onChangeColor = { colorPickerTarget = note },
                                onMoveGroup = { moveGroupTarget = note },
                                onExport = { onExportSingleNote(note) },
                                onMoveToTrash = { trashConfirmTarget = note }
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 84.dp)
                    ) {
                        if (showFolderSection) {
                            item(key = "folders_header_list") {
                                NoteGroupFoldersSection(
                                    folders = visibleFolders,
                                    noteCounts = noteCountsByGroupId,
                                    canManage = canCreate,
                                    isDark = isDark,
                                    onOpenGroup = { onOpenGroupChange(it.groupId) },
                                    onRenameGroup = { renameGroupTarget = it },
                                    onToggleArchiveGroup = { grp -> onUpdateGroup(grp.groupId, null, null, !grp.archived) },
                                    onDeleteGroup = { deleteGroupTarget = it }
                                )
                            }
                        }
                        items(uiState.visibleNotes, key = { it.noteId }) { note ->
                            NoteItemCard(
                                note = note,
                                group = groupsById[note.groupId],
                                isGrid = false,
                                isDark = isDark,
                                showOriginBadge = showOriginBadges,
                                canEdit = canEditPredicate(note),
                                canTrash = canTrashPredicate(note),
                                onOpen = {
                                    detailTarget = note
                                    onOpenRevisions(note)
                                },
                                onEdit = { editorTarget = note to false },
                                onChangeColor = { colorPickerTarget = note },
                                onMoveGroup = { moveGroupTarget = note },
                                onExport = { onExportSingleNote(note) },
                                onMoveToTrash = { trashConfirmTarget = note }
                            )
                        }
                    }
                }
            }
        }

        if (canCreate) {
            FloatingActionButton(
                onClick = { editorTarget = null to true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.note_new_btn))
            }
        }
    }
}

@Composable
private fun NoteItemCard(
    note: MedicalOrPersonalNote,
    group: NoteGroup?,
    isGrid: Boolean,
    isDark: Boolean,
    showOriginBadge: Boolean,
    canEdit: Boolean,
    canTrash: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onChangeColor: () -> Unit,
    onMoveGroup: () -> Unit,
    onRemoveFromGroup: (() -> Unit)? = null,
    onExport: () -> Unit,
    onMoveToTrash: () -> Unit
) {
    val palette = NoteColorCatalog.resolve(note.colorKey)
    val privacy = NotePolicies.parsePrivacy(note.privacyMode)
    val context = NotePolicies.parseContext(note.contextType)
    var showMenu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = palette.backgroundFor(isDark),
            contentColor = palette.contentFor(isDark)
        ),
        border = BorderStroke(1.2.dp, palette.borderFor(isDark))
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Text(
                    text = note.title.ifBlank { stringResource(R.string.note_untitled) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.contentFor(isDark),
                    maxLines = if (isGrid) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    IconButton(onClick = { showMenu = true }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.note_cd_options), modifier = Modifier.size(17.dp), tint = palette.contentFor(isDark))
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.note_menu_view)) }, onClick = { showMenu = false; onOpen() })
                        if (canEdit) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.note_menu_edit)) }, onClick = { showMenu = false; onEdit() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.note_menu_color)) }, onClick = { showMenu = false; onChangeColor() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.note_menu_move)) }, onClick = { showMenu = false; onMoveGroup() })
                            if (onRemoveFromGroup != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.note_menu_remove_grp)) },
                                    onClick = { showMenu = false; onRemoveFromGroup() }
                                )
                            }
                        }
                        DropdownMenuItem(text = { Text(stringResource(R.string.note_menu_export)) }, onClick = { showMenu = false; onExport() })
                        if (canTrash) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.note_menu_trash), color = MaterialTheme.colorScheme.error) },
                                onClick = { showMenu = false; onMoveToTrash() }
                            )
                        }
                    }
                }
            }

            if (note.content.isNotBlank()) {
                Text(
                    text = note.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.contentFor(isDark).copy(alpha = 0.86f),
                    maxLines = if (isGrid) 4 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (showOriginBadge) {
                    val originText = when (context) {
                        NoteContextType.TREATMENT -> stringResource(R.string.note_origin_tr_fmt, note.treatmentName.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty())
                        NoteContextType.FAMILY_CHAT -> stringResource(R.string.note_origin_chat_fmt, note.familyName.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty())
                        NoteContextType.GENERAL -> stringResource(R.string.note_origin_general)
                    }
                    AssistChipTag(originText, palette.borderFor(isDark), palette.contentFor(isDark))
                }
                AssistChipTag(privacy.label, palette.borderFor(isDark), palette.contentFor(isDark))
                group?.let {
                    AssistChipTag(it.name, palette.borderFor(isDark), palette.contentFor(isDark))
                }
                if (note.attachedLinks.isNotEmpty()) {
                    AssistChipTag(
                        pluralStringResource(R.plurals.note_links_count, note.attachedLinks.size, note.attachedLinks.size),
                        palette.borderFor(isDark),
                        palette.contentFor(isDark)
                    )
                }
                if (note.reminderEnabled && note.reminderAtMillis != null) {
                    AssistChipTag(stringResource(R.string.note_reminder), palette.borderFor(isDark), palette.contentFor(isDark))
                }
            }

            Text(
                text = stringResource(R.string.note_modif_fmt, formatNoteTimestamp(note.effectiveUpdatedAt(), stringResource(R.string.tprof_no_date)), note.version),
                style = MaterialTheme.typography.labelSmall,
                color = palette.contentFor(isDark).copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AssistChipTag(label: String, border: Color, content: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = content.copy(alpha = 0.08f),
        border = BorderStroke(0.8.dp, border.copy(alpha = 0.6f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun NoteColorPickerGrid(
    selectedKey: String,
    isDark: Boolean,
    onSelect: (String) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(5),
        modifier = Modifier.fillMaxWidth().height(132.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        gridItems(NoteColorCatalog.options, key = { it.key }) { opt ->
            val selected = opt.key.equals(selectedKey, ignoreCase = true)
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onSelect(opt.key) }) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(opt.backgroundFor(isDark))
                        .border(if (selected) 2.5.dp else 1.2.dp, if (selected) MaterialTheme.colorScheme.primary else opt.borderFor(isDark), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(Icons.Default.Check, contentDescription = opt.label, tint = opt.contentFor(isDark), modifier = Modifier.size(18.dp))
                    }
                }
                Text(opt.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun NoteEditorDialog(
    initialNote: MedicalOrPersonalNote?,
    initialGroupId: String = "",
    defaultContext: NoteContextType,
    groups: List<NoteGroup>,
    members: List<FamilyMember>,
    memberProfiles: Map<String, User>,
    currentUid: String,
    allowedPrivacyModes: List<NotePrivacyMode>,
    canChangePrivacy: Boolean,
    onQuickCreateGroup: (name: String, colorKey: String) -> Unit,
    onSave: (
        title: String,
        content: String,
        colorKey: String,
        groupId: String,
        privacyMode: NotePrivacyMode,
        allowedUserIds: List<String>,
        attachedLinks: List<NoteLinkAttachment>,
        reminderEnabled: Boolean,
        reminderAtMillis: Long?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val context = LocalContext.current
    var title by remember(initialNote) { mutableStateOf(initialNote?.title.orEmpty()) }
    var content by remember(initialNote) { mutableStateOf(initialNote?.content.orEmpty()) }
    var colorKey by remember(initialNote) { mutableStateOf(initialNote?.colorKey ?: "DEFAULT") }
    var groupId by remember(initialNote, initialGroupId) { mutableStateOf(initialNote?.groupId ?: initialGroupId) }
    var privacy by remember(initialNote) {
        mutableStateOf(
            initialNote?.let { NotePolicies.parsePrivacy(it.privacyMode) }
                ?: allowedPrivacyModes.firstOrNull()
                ?: NotePrivacyMode.PRIVATE_OWNER
        )
    }
    var selectedAllowedUids by remember(initialNote) {
        mutableStateOf(initialNote?.allowedUserIds?.toSet() ?: emptySet())
    }
    var links by remember(initialNote) { mutableStateOf(initialNote?.attachedLinks ?: emptyList()) }
    var linkInput by remember { mutableStateOf("") }
    var linkError by remember { mutableStateOf<String?>(null) }

    var reminderEnabled by remember(initialNote) { mutableStateOf(initialNote?.reminderEnabled ?: false) }
    val initialZdt = remember(initialNote) {
        initialNote?.reminderAtMillis?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime()
        } ?: LocalDateTime.now().plusHours(1)
    }
    var reminderDateIso by remember(initialNote) { mutableStateOf(initialZdt.toLocalDate().toString()) }
    var reminderTimeHhMm by remember(initialNote) {
        mutableStateOf(initialZdt.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")))
    }

    var newGroupInline by remember { mutableStateOf("") }
    var showInlineGroup by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Column(
                modifier = Modifier.padding(16.dp).heightIn(max = 640.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (initialNote == null) stringResource(R.string.note_editor_new_fmt, defaultContext.label) else stringResource(R.string.note_menu_edit),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= NotePolicies.MAX_TITLE_LENGTH) title = it; validationError = null },
                    label = { Text(stringResource(R.string.note_title_req)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it; validationError = null },
                    label = { Text(stringResource(R.string.note_content_label)) },
                    minLines = 4,
                    maxLines = 8,
                    supportingText = { Text("${content.length}/${NotePolicies.MAX_CONTENT_LENGTH}") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // Grupo selector
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.note_group_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { showInlineGroup = !showInlineGroup }) {
                        ActionButtonLabel(
                            text = stringResource(if (showInlineGroup) R.string.note_hide else R.string.note_new_group),
                            icon = if (showInlineGroup) Icons.Default.VisibilityOff else Icons.Default.CreateNewFolder,
                            iconSize = 16.dp
                        )
                    }
                }
                if (showInlineGroup) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newGroupInline,
                            onValueChange = { newGroupInline = it },
                            placeholder = { Text(stringResource(R.string.note_group_name_ph)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            if (newGroupInline.isNotBlank()) {
                                onQuickCreateGroup(newGroupInline.trim(), colorKey)
                                newGroupInline = ""
                                showInlineGroup = false
                            }
                        }) { ActionButtonLabel(stringResource(R.string.note_create_btn), Icons.Default.Add, iconSize = 16.dp) }
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(selected = groupId.isBlank(), onClick = { groupId = "" }, label = { Text(stringResource(R.string.nexp_ungrouped)) })
                    }
                    items(groups, key = { it.groupId }) { g ->
                        FilterChip(selected = groupId == g.groupId, onClick = { groupId = g.groupId }, label = { Text(g.name) })
                    }
                }

                // Color
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.note_color_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    if (colorKey != "DEFAULT") {
                        TextButton(onClick = { colorKey = "DEFAULT" }) {
                            ActionButtonLabel(stringResource(R.string.note_restore_orig), Icons.Default.RestartAlt, iconSize = 16.dp)
                        }
                    }
                }
                NoteColorPickerGrid(selectedKey = colorKey, isDark = isDark, onSelect = { colorKey = it })

                // Privacidad contextual
                val privacyTitle = stringResource(R.string.note_privacy_label)
                ContextualHelpHeaderRow(
                    title = privacyTitle,
                    topic = HelpTopic.NOTE_PRIVACY_AND_REVISIONS
                ) {
                    Text(
                        privacyTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (allowedPrivacyModes.size <= 1 || !canChangePrivacy) {
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = when {
                                defaultContext == NoteContextType.GENERAL -> stringResource(R.string.note_priv_general_req)
                                allowedPrivacyModes.size <= 1 -> stringResource(R.string.note_priv_private_tr_req)
                                else -> stringResource(R.string.note_priv_locked_fmt, privacy.label)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(allowedPrivacyModes) { mode ->
                            FilterChip(
                                selected = privacy == mode,
                                onClick = { privacy = mode },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    Text(privacy.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (privacy == NotePrivacyMode.FAMILY_CUSTOM) {
                        val selectableMembers = members.filter { it.uid != currentUid }
                        if (selectableMembers.isEmpty()) {
                            Text(stringResource(R.string.note_no_other_members), style = MaterialTheme.typography.labelSmall)
                        } else {
                            val memberFallback = stringResource(R.string.fmp_role_member)
                            selectableMembers.forEach { m ->
                                val name = memberProfiles[m.uid]?.nombre?.ifBlank { m.name } ?: m.name.ifBlank { memberFallback }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        selectedAllowedUids = if (m.uid in selectedAllowedUids) selectedAllowedUids - m.uid else selectedAllowedUids + m.uid
                                    }
                                ) {
                                    Checkbox(
                                        checked = m.uid in selectedAllowedUids,
                                        onCheckedChange = { c ->
                                            selectedAllowedUids = if (c) selectedAllowedUids + m.uid else selectedAllowedUids - m.uid
                                        }
                                    )
                                    Text(name, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                // Adjuntos HTTPS únicamente (preparado sin Firebase Storage / Base64)
                Text(stringResource(R.string.note_links_hdr), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                var isLinkFieldFocused by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (linkError != null || isLinkFieldFocused) 1.5.dp else 1.dp,
                            color = when {
                                linkError != null -> MaterialTheme.colorScheme.error
                                isLinkFieldFocused -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outline
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        BasicTextField(
                            value = linkInput,
                            onValueChange = { linkInput = it; linkError = null },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .onFocusChanged { isLinkFieldFocused = it.isFocused },
                            decorationBox = { innerTextField ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    val showTruncated = !isLinkFieldFocused && linkInput.isNotEmpty()
                                    if (linkInput.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.note_links_ph),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(if (showTruncated) 0f else 1f)
                                    ) {
                                        innerTextField()
                                    }
                                    if (showTruncated) {
                                        Text(
                                            text = linkInput,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        )
                    }
                    Button(
                        onClick = {
                            val raw = linkInput.trim()
                            val check = ChatUrlValidator.validateAttachmentUrl(raw, isFile = true, allowLegacyDataUri = false)
                            if (check.isFailure) {
                                linkError = check.exceptionOrNull()?.message
                                return@Button
                            }
                            val validUrl = check.getOrThrow()
                            val preview = ChatOnlineLinkParser.buildFallbackPreview(validUrl)
                            links = (links + NoteLinkAttachment(
                                id = UUID.randomUUID().toString(),
                                url = validUrl,
                                title = preview?.title ?: context.getString(R.string.note_https_link),
                                platformOrType = preview?.badgeLabel ?: "HTTPS",
                                thumbnailUrl = preview?.thumbnailUrl.orEmpty(),
                                storageKind = "HTTPS_LINK"
                            )).distinctBy { it.url }
                            linkInput = ""
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(50.dp)
                    ) { ActionButtonLabel(stringResource(R.string.note_add_btn), Icons.Default.AddLink, iconSize = 16.dp, spacing = 4.dp) }
                }
                linkError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall) }
                links.forEach { link ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${link.platformOrType}: ${link.title}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { links = links.filterNot { it.id == link.id } }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.note_cd_remove_link), modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // Recordatorio opcional
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.note_rem_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.note_rem_sub), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }
                AnimatedVisibility(visible = reminderEnabled) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MedDateSelectorField(
                            label = stringResource(R.string.note_date_label),
                            isoDate = reminderDateIso,
                            minIsoDate = DateTimeUtils.getTodayString(),
                            onDateSelected = { reminderDateIso = it },
                            modifier = Modifier.weight(1f)
                        )
                        MedTimeSelectorField(
                            label = stringResource(R.string.note_time_label),
                            timeHhMm = reminderTimeHhMm,
                            onTimeSelected = { reminderTimeHhMm = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                validationError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        val remMillis = if (reminderEnabled) {
                            runCatching {
                                val d = LocalDate.parse(reminderDateIso)
                                val t = LocalTime.parse(reminderTimeHhMm)
                                LocalDateTime.of(d, t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                            }.getOrNull()
                        } else null
                        if (reminderEnabled && (remMillis == null || remMillis <= System.currentTimeMillis())) {
                            validationError = context.getString(R.string.note_err_future_rem)
                            return@Button
                        }
                        val err = NotePolicies.validateNoteDraft(title, content, links)
                        if (err != null) {
                            validationError = err
                            return@Button
                        }
                        onSave(
                            title, content, colorKey, groupId,
                            privacy, selectedAllowedUids.toList(), links,
                            reminderEnabled, remMillis
                        )
                    }) {
                        ActionButtonLabel(stringResource(if (initialNote == null) R.string.note_save_btn else R.string.action_save_changes), Icons.Default.Save)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteDetailAndHistoryDialog(
    note: MedicalOrPersonalNote,
    group: NoteGroup?,
    revisions: List<NoteRevision>,
    isLoadingRevisions: Boolean,
    canEdit: Boolean,
    canTrash: Boolean,
    onLoadRevisions: () -> Unit,
    onRestoreVersion: (NoteRevision) -> Unit,
    onEdit: () -> Unit,
    onExport: () -> Unit,
    onMoveToTrash: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showHistoryTab by remember { mutableStateOf(false) }
    var restoreConfirmRev by remember { mutableStateOf<NoteRevision?>(null) }

    restoreConfirmRev?.let { rev ->
        AlertDialog(
            onDismissRequest = { restoreConfirmRev = null },
            title = {
                ContextualHelpHeaderRow(
                    title = stringResource(R.string.note_restore_ver_fmt, rev.versionNumber),
                    topic = HelpTopic.NOTE_PRIVACY_AND_REVISIONS
                )
            },
            text = {
                Text(stringResource(R.string.note_restore_ver_body_fmt, rev.previousTitle.ifBlank { rev.newTitle }))
            },
            confirmButton = {
                Button(onClick = { onRestoreVersion(rev); restoreConfirmRev = null }) {
                    ActionButtonLabel(stringResource(R.string.note_restore_btn), Icons.Default.Restore)
                }
            },
            dismissButton = {
                TextButton(onClick = { restoreConfirmRev = null }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 20.dp)
                .widthIn(max = 600.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 720.dp)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = note.title.ifBlank { stringResource(R.string.note_untitled) },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp, top = 4.dp)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                TabRow(selectedTabIndex = if (showHistoryTab) 1 else 0) {
                    Tab(selected = !showHistoryTab, onClick = { showHistoryTab = false }) {
                        Text(
                            text = stringResource(R.string.note_tab_content),
                            modifier = Modifier.padding(vertical = 10.dp),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Tab(selected = showHistoryTab, onClick = { showHistoryTab = true; onLoadRevisions() }) {
                        LabelWithCounterBadge(
                            label = stringResource(R.string.note_tab_history),
                            count = revisions.size,
                            tone = if (showHistoryTab) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                            size = CounterBadgeSize.COMPACT,
                            showZero = true,
                            textStyle = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }

                if (!showHistoryTab) {
                    val noteCtx = NotePolicies.parseContext(note.contextType)
                    val notePrivacy = NotePolicies.parsePrivacy(note.privacyMode)
                    val originIcon = when (noteCtx) {
                        NoteContextType.GENERAL -> Icons.Default.Folder
                        NoteContextType.TREATMENT -> Icons.Default.MedicalServices
                        NoteContextType.FAMILY_CHAT -> Icons.Default.Forum
                    }
                    val privacyIcon = when (notePrivacy) {
                        NotePrivacyMode.PRIVATE_OWNER -> Icons.Default.Lock
                        NotePrivacyMode.FAMILY_PUBLIC -> Icons.Default.Public
                        NotePrivacyMode.FAMILY_CUSTOM -> Icons.Default.Group
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = originIcon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = noteCtx.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = privacyIcon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = notePrivacy.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            group?.let {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.FolderOpen,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = it.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp)
                        ) {
                            Text(
                                text = note.content.ifBlank { stringResource(R.string.note_no_text) },
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (note.content.isNotBlank()) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            )
                        }

                        if (note.attachedLinks.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    stringResource(R.string.note_attached_links),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                note.attachedLinks.forEach { l ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(l.url)).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    })
                                                }
                                            }
                                    ) {
                                        Row(
                                            Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    "${l.platformOrType} · ${l.title}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    l.url,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(
                                                Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = stringResource(R.string.note_cd_open_link),
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val userFallback = stringResource(R.string.common_user)
                            val noDateLabel = stringResource(R.string.tprof_no_date)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.note_created_meta_fmt,
                                        note.creatorName.ifBlank { userFallback },
                                        formatNoteTimestamp(note.effectiveCreatedAt(), noDateLabel)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(
                                        R.string.note_updated_meta_fmt,
                                        note.lastModifiedByName.ifBlank { userFallback },
                                        formatNoteTimestamp(note.effectiveUpdatedAt(), noDateLabel),
                                        note.version
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (note.reminderEnabled && note.reminderAtMillis != null) {
                                    Text(
                                        text = stringResource(R.string.note_rem_meta_fmt, formatNoteTimestamp(note.reminderAtMillis, noDateLabel)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                } else {
                    if (isLoadingRevisions) {
                        Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    } else if (revisions.isEmpty()) {
                        Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                            Text(
                                stringResource(R.string.note_no_history),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        val noDateLabel = stringResource(R.string.tprof_no_date)
                        LazyColumn(modifier = Modifier.weight(1f, fill = false).heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(revisions, key = { it.revisionId }) { rev ->
                                val typeLabel = runCatching { NoteRevisionType.valueOf(rev.revisionType).label }.getOrDefault(rev.revisionType)
                                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("v${rev.versionNumber} · $typeLabel", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                            Text(formatNoteTimestamp(rev.timestampMillis, noDateLabel), style = MaterialTheme.typography.labelSmall)
                                        }
                                        Text(
                                            stringResource(
                                                R.string.note_rev_actor_fmt,
                                                com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(rev.actorName, rev.actorUid)
                                            ),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                        if (rev.summary.isNotBlank()) Text(rev.summary, style = MaterialTheme.typography.bodySmall)
                                        if (rev.previousContent != rev.newContent && rev.previousContent.isNotBlank()) {
                                            Text(stringResource(R.string.note_rev_before_fmt, rev.previousContent), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text(stringResource(R.string.note_rev_after_fmt, rev.newContent), style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                        if (canEdit && rev.revisionType in setOf(NoteRevisionType.CONTENT_EDITED.name, NoteRevisionType.TITLE_CHANGED.name, NoteRevisionType.COLOR_CHANGED.name) && rev.previousContent.isNotBlank()) {
                                            TextButton(onClick = { restoreConfirmRev = rev }) {
                                                ActionButtonLabel(stringResource(R.string.note_rev_restore_prev), Icons.Default.History, iconSize = 16.dp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canEdit) {
                        Button(
                            onClick = onEdit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            ActionButtonLabel(stringResource(R.string.note_edit_btn), Icons.Default.Edit, iconSize = 18.dp)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExport,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            ActionButtonLabel(
                                text = stringResource(R.string.nexp_export),
                                icon = Icons.Default.Share,
                                iconSize = 16.dp,
                                spacing = 5.dp,
                                maxLines = 1
                            )
                        }
                        if (canTrash) {
                            OutlinedButton(
                                onClick = onMoveToTrash,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                ActionButtonLabel(
                                    text = stringResource(R.string.note_trash_btn),
                                    icon = Icons.Default.DeleteOutline,
                                    iconSize = 16.dp,
                                    spacing = 5.dp,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1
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
fun NoteGroupManagerDialog(
    groups: List<NoteGroup>,
    canWrite: Boolean,
    isDark: Boolean,
    onCreateGroup: (name: String, colorKey: String) -> Unit,
    onUpdateGroup: (groupId: String, newName: String?, newColorKey: String?, archived: Boolean?) -> Unit,
    onTrashGroup: (groupId: String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var newColor by remember { mutableStateOf("SKY") }
    var renameTarget by remember { mutableStateOf<NoteGroup?>(null) }
    var renameText by remember { mutableStateOf("") }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.note_rename_grp_title)) },
            text = {
                OutlinedTextField(value = renameText, onValueChange = { renameText = it }, label = { Text(stringResource(R.string.note_name_label)) }, singleLine = true)
            },
            confirmButton = {
                Button(enabled = renameText.isNotBlank(), onClick = {
                    onUpdateGroup(target.groupId, renameText.trim(), null, null)
                    renameTarget = null
                }) { ActionButtonLabel(stringResource(R.string.action_save), Icons.Default.Check) }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text(stringResource(R.string.note_grp_mgr_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (canWrite) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { if (it.length <= NotePolicies.MAX_GROUP_NAME_LENGTH) newName = it },
                        label = { Text(stringResource(R.string.note_new_group)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    NoteColorPickerGrid(selectedKey = newColor, isDark = isDark, onSelect = { newColor = it })
                    Button(
                        enabled = newName.isNotBlank(),
                        onClick = { onCreateGroup(newName.trim(), newColor); newName = "" },
                        modifier = Modifier.fillMaxWidth()
                    ) { ActionButtonLabel(stringResource(R.string.note_create_grp_btn), Icons.Default.CreateNewFolder) }
                    HorizontalDivider()
                }
                if (groups.isEmpty()) {
                    Text(stringResource(R.string.note_no_groups), style = MaterialTheme.typography.bodySmall)
                } else {
                    groups.forEach { grp ->
                        val col = NoteColorCatalog.resolve(grp.colorKey)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = col.backgroundFor(isDark),
                            border = BorderStroke(1.dp, col.borderFor(isDark)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(grp.name, fontWeight = FontWeight.SemiBold, color = col.contentFor(isDark))
                                    if (grp.archived) {
                                        Text(stringResource(R.string.note_archived_badge), style = MaterialTheme.typography.labelSmall, color = col.contentFor(isDark).copy(alpha = 0.7f))
                                    }
                                }
                                if (canWrite) {
                                    IconButton(onClick = { renameTarget = grp; renameText = grp.name }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.note_cd_rename), modifier = Modifier.size(16.dp), tint = col.contentFor(isDark))
                                    }
                                    IconButton(onClick = { onUpdateGroup(grp.groupId, null, null, !grp.archived) }, modifier = Modifier.size(28.dp)) {
                                        Icon(if (grp.archived) Icons.Default.Unarchive else Icons.Default.Archive, contentDescription = stringResource(R.string.note_cd_archive), modifier = Modifier.size(16.dp), tint = col.contentFor(isDark))
                                    }
                                    IconButton(onClick = { onTrashGroup(grp.groupId) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.note_del_group_title), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) } }
    )
}

@Composable
private fun NoteGroupFoldersSection(
    folders: List<NoteGroup>,
    noteCounts: Map<String, Int>,
    canManage: Boolean,
    isDark: Boolean,
    onOpenGroup: (NoteGroup) -> Unit,
    onRenameGroup: (NoteGroup) -> Unit,
    onToggleArchiveGroup: (NoteGroup) -> Unit,
    onDeleteGroup: (NoteGroup) -> Unit
) {
    val rows = remember(folders) { folders.chunked(2) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.note_folders_hdr),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { grp ->
                    NoteGroupFolderCard(
                        group = grp,
                        noteCount = noteCounts[grp.groupId] ?: 0,
                        canManage = canManage,
                        isDark = isDark,
                        onOpen = { onOpenGroup(grp) },
                        onRename = { onRenameGroup(grp) },
                        onToggleArchive = { onToggleArchiveGroup(grp) },
                        onDelete = { onDeleteGroup(grp) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun NoteGroupFolderCard(
    group: NoteGroup,
    noteCount: Int,
    canManage: Boolean,
    isDark: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = NoteColorCatalog.resolve(group.colorKey)
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.backgroundFor(isDark),
        contentColor = palette.contentFor(isDark),
        border = BorderStroke(1.2.dp, palette.borderFor(isDark)),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Folder,
                contentDescription = null,
                tint = palette.borderFor(isDark),
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.contentFor(isDark),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val countText = pluralStringResource(R.plurals.note_folder_count, noteCount, noteCount)
                Text(
                    text = if (group.archived) stringResource(R.string.note_archived_suffix_fmt, countText) else countText,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.contentFor(isDark).copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(onClick = { showMenu = true }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.note_cd_grp_opts),
                        tint = palette.contentFor(isDark),
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.note_open_folder)) },
                        leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) },
                        onClick = { showMenu = false; onOpen() }
                    )
                    if (canManage) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.note_rename_color)) },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = { showMenu = false; onRename() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(if (group.archived) R.string.note_unarchive else R.string.note_cd_archive)) },
                            leadingIcon = {
                                Icon(
                                    if (group.archived) Icons.Default.Unarchive else Icons.Default.Archive,
                                    contentDescription = null
                                )
                            },
                            onClick = { showMenu = false; onToggleArchive() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.note_del_group_title), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = { showMenu = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NoteGroupEditDialog(
    group: NoteGroup,
    isDark: Boolean,
    onSave: (name: String, colorKey: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(group.groupId) { mutableStateOf(group.name) }
    var colorKey by remember(group.groupId) { mutableStateOf(group.colorKey) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.note_edit_grp_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= NotePolicies.MAX_GROUP_NAME_LENGTH) name = it },
                    label = { Text(stringResource(R.string.note_group_name_ph)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                NoteColorPickerGrid(selectedKey = colorKey, isDark = isDark, onSelect = { colorKey = it })
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = { onSave(name.trim(), colorKey) }
            ) {
                ActionButtonLabel(stringResource(R.string.action_confirm_upper), Icons.Default.Check)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close)
            }
        }
    )
}

@Composable
private fun AddExistingNotesToGroupDialog(
    group: NoteGroup,
    candidateNotes: List<MedicalOrPersonalNote>,
    groupsById: Map<String, NoteGroup>,
    isDark: Boolean,
    onConfirm: (List<MedicalOrPersonalNote>) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val filtered = remember(candidateNotes, search) {
        val q = search.trim().lowercase()
        if (q.isBlank()) candidateNotes
        else candidateNotes.filter {
            it.title.lowercase().contains(q) || it.content.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.note_add_to_grp_fmt, group.name), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(stringResource(R.string.note_search_notes_ph), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (filtered.isEmpty()) {
                    Text(
                        stringResource(R.string.note_no_candidates),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    val ungroupedLabel = stringResource(R.string.nexp_ungrouped)
                    val untitledLabel = stringResource(R.string.note_untitled)
                    Column(
                        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        filtered.forEach { note ->
                            val checked = note.noteId in selectedIds
                            val curGrp = groupsById[note.groupId]?.name ?: ungroupedLabel
                            val notePal = NoteColorCatalog.resolve(note.colorKey)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else notePal.backgroundFor(isDark),
                                contentColor = if (checked) MaterialTheme.colorScheme.onPrimaryContainer
                                else notePal.contentFor(isDark),
                                border = BorderStroke(
                                    1.dp,
                                    if (checked) MaterialTheme.colorScheme.primary else notePal.borderFor(isDark)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedIds = if (checked) selectedIds - note.noteId else selectedIds + note.noteId
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selectedIds = if (isChecked) selectedIds + note.noteId else selectedIds - note.noteId
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = note.title.ifBlank { untitledLabel },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$curGrp · ${NotePolicies.parsePrivacy(note.privacyMode).label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedIds.isNotEmpty(),
                onClick = { onConfirm(candidateNotes.filter { it.noteId in selectedIds }) }
            ) {
                ActionButtonLabel(stringResource(R.string.action_confirm_upper), Icons.Default.Check)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close)
            }
        }
    )
}
