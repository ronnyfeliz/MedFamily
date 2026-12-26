package com.feliz.medfamilia.ui.components.notes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.MedicalOrPersonalNote
import com.feliz.medfamilia.data.model.NoteExportFormat
import com.feliz.medfamilia.data.repository.NoteRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.help.ContextualHelpHeaderRow
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.ui.viewmodel.NoteUiState
import com.feliz.medfamilia.util.NoteExportEngine
import com.feliz.medfamilia.util.NoteExportResult
import kotlinx.coroutines.launch

@Composable
fun NoteExportSingleDialog(
    note: MedicalOrPersonalNote,
    uiState: NoteUiState,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedFormat by remember { mutableStateOf(NoteExportFormat.PDF) }
    var isExporting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<NoteExportResult?>(null) }

    val ungroupedLabel = stringResource(R.string.nexp_ungrouped)
    val groupName = remember(note.groupId, uiState.groups, ungroupedLabel) {
        uiState.groups.firstOrNull { it.groupId == note.groupId }?.name ?: ungroupedLabel
    }

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        title = {
            ContextualHelpHeaderRow(
                title = stringResource(R.string.nexp_single_title),
                topic = HelpTopic.NOTE_EXPORT
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    note.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (result == null) {
                    Text(
                        stringResource(R.string.nexp_single_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NoteExportFormat.entries.forEach { fmt ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedFormat == fmt,
                                onClick = { selectedFormat = fmt },
                                enabled = !isExporting
                            )
                            Spacer(Modifier.width(4.dp))
                            Column {
                                Text(fmt.label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    stringResource(
                                        when (fmt) {
                                            NoteExportFormat.PDF -> R.string.nexp_fmt_pdf_desc
                                            NoteExportFormat.TXT -> R.string.nexp_fmt_txt_desc
                                            NoteExportFormat.JSON -> R.string.nexp_fmt_json_desc
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (isExporting) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    errorMsg?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    val r = result!!
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MedTheme.colors.success)
                        Text(stringResource(R.string.nexp_done_title), fontWeight = FontWeight.Bold, color = MedTheme.colors.onSuccessContainer)
                    }
                    Text(stringResource(R.string.nexp_file_fmt, r.fileName), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.nexp_loc_fmt, r.downloadLocation), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            if (result == null) {
                Button(
                    enabled = !isExporting,
                    onClick = {
                        isExporting = true
                        errorMsg = null
                        scope.launch {
                            val revs = runCatching { NoteRepository().getNoteRevisions(note.noteId) }.getOrDefault(emptyList())
                            val tr = uiState.activeTreatment ?: uiState.allTreatmentsMap[note.treatmentId]
                            val trPerm = uiState.activeTreatmentPermCtx ?: tr?.familyId?.let { uiState.allTreatmentPermsMap[it] }
                            val fam = uiState.activeFamily ?: uiState.allFamiliesMap[note.familyId]
                            val mem = uiState.activeFamilyMember ?: uiState.allMembersByFamily[note.familyId]
                            val res = NoteExportEngine.exportSingleNote(
                                context = context,
                                note = note,
                                format = selectedFormat,
                                uid = uiState.currentUid,
                                groupName = groupName,
                                revisions = revs,
                                treatment = tr,
                                treatmentPermCtx = trPerm,
                                family = fam,
                                familyMember = mem
                            )
                            isExporting = false
                            res.onSuccess { result = it }
                                .onFailure { errorMsg = it.message ?: context.getString(R.string.nexp_err_single) }
                        }
                    }
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (isExporting) R.string.nexp_generating else R.string.nexp_export))
                }
            } else {
                Button(onClick = { NoteExportEngine.shareExportedFile(context, result!!) }) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.shist_share_btn))
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isExporting, onClick = onDismiss) {
                ActionButtonLabel(stringResource(if (result == null) R.string.action_cancel else R.string.action_close), Icons.Default.Close)
            }
        }
    )
}

@Composable
fun NoteExportGroupsZipDialog(
    scopeLabel: String,
    uiState: NoteUiState,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeGroups = remember(uiState.groups) { uiState.groups.filter { !it.archived } }
    var selectedGroupIds by remember(activeGroups) { mutableStateOf(activeGroups.map { it.groupId }.toSet()) }
    var includeUngrouped by remember { mutableStateOf(true) }
    var internalFormat by remember { mutableStateOf(NoteExportFormat.PDF) }
    var isExporting by remember { mutableStateOf(false) }
    var progressPair by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<NoteExportResult?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        title = {
            ContextualHelpHeaderRow(
                title = stringResource(R.string.nexp_zip_title),
                topic = HelpTopic.NOTE_EXPORT
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (result == null) {
                    Text(
                        stringResource(R.string.nexp_zip_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(stringResource(R.string.nexp_zip_fmt_label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NoteExportFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = internalFormat == fmt,
                                onClick = { if (!isExporting) internalFormat = fmt },
                                label = { Text(fmt.label) }
                            )
                        }
                    }

                    Text(stringResource(R.string.nexp_zip_groups_label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    activeGroups.forEach { grp ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(
                                checked = grp.groupId in selectedGroupIds,
                                enabled = !isExporting,
                                onCheckedChange = { checked ->
                                    selectedGroupIds = if (checked) selectedGroupIds + grp.groupId else selectedGroupIds - grp.groupId
                                }
                            )
                            Text(grp.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Checkbox(
                            checked = includeUngrouped,
                            enabled = !isExporting,
                            onCheckedChange = { includeUngrouped = it }
                        )
                        Text(stringResource(R.string.nexp_zip_include_ungrouped), style = MaterialTheme.typography.bodySmall)
                    }

                    if (isExporting) {
                        val (done, total) = progressPair ?: (0 to 1)
                        LinearProgressIndicator(
                            progress = { if (total > 0) done.toFloat() / total.toFloat() else 0f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(stringResource(R.string.nexp_zip_progress_fmt, done, total), style = MaterialTheme.typography.labelSmall)
                    }
                    errorMsg?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    val r = result!!
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MedTheme.colors.success)
                        Text(
                            pluralStringResource(R.plurals.nexp_zip_exported_title, r.exportedCount, r.exportedCount),
                            fontWeight = FontWeight.Bold,
                            color = MedTheme.colors.onSuccessContainer
                        )
                    }
                    Text(stringResource(R.string.nexp_file_fmt, r.fileName), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.nexp_loc_fmt, r.downloadLocation), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (r.skippedUnauthorizedCount > 0) {
                        Text(
                            stringResource(R.string.nexp_zip_skipped_fmt, r.skippedUnauthorizedCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (result == null) {
                Button(
                    enabled = !isExporting && (selectedGroupIds.isNotEmpty() || includeUngrouped),
                    onClick = {
                        isExporting = true
                        errorMsg = null
                        progressPair = 0 to uiState.visibleNotes.size.coerceAtLeast(1)
                        scope.launch {
                            val treatmentsMap = buildMap {
                                uiState.activeTreatment?.let { put(it.treatmentId, it) }
                                putAll(uiState.allTreatmentsMap)
                            }
                            val trPermsMap = buildMap {
                                val activeTr = uiState.activeTreatment
                                val activePerm = uiState.activeTreatmentPermCtx
                                if (activeTr != null && activePerm != null && activeTr.familyId.isNotBlank()) {
                                    put(activeTr.familyId, activePerm)
                                }
                                putAll(uiState.allTreatmentPermsMap)
                            }
                            val familiesMap = buildMap {
                                uiState.activeFamily?.let { put(it.familyId, it) }
                                putAll(uiState.allFamiliesMap)
                            }
                            val membersMap = buildMap {
                                val af = uiState.activeFamily
                                if (af != null) put(af.familyId, uiState.activeFamilyMember)
                                putAll(uiState.allMembersByFamily)
                            }
                            val res = NoteExportEngine.exportGroupsZip(
                                context = context,
                                notes = uiState.rawNotes,
                                groups = uiState.groups,
                                selectedGroupIds = selectedGroupIds,
                                includeUngrouped = includeUngrouped,
                                internalFormat = internalFormat,
                                uid = uiState.currentUid,
                                scopeLabel = scopeLabel,
                                treatmentsMap = treatmentsMap,
                                treatmentPermsMap = trPermsMap,
                                familiesMap = familiesMap,
                                membersByFamily = membersMap,
                                onProgress = { done, total -> progressPair = done to total }
                            )
                            isExporting = false
                            res.onSuccess { result = it }
                                .onFailure { errorMsg = it.message ?: context.getString(R.string.nexp_zip_err) }
                        }
                    }
                ) {
                    Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (isExporting) R.string.nexp_generating else R.string.nexp_zip_generate))
                }
            } else {
                Button(onClick = { NoteExportEngine.shareExportedFile(context, result!!) }) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.nexp_zip_share))
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isExporting, onClick = onDismiss) {
                ActionButtonLabel(stringResource(if (result == null) R.string.action_cancel else R.string.action_close), Icons.Default.Close)
            }
        }
    )
}
