package com.feliz.medfamilia.ui.components.chat

import androidx.compose.foundation.BorderStroke
import com.feliz.medfamilia.ui.components.FamilyAvatar
import com.feliz.medfamilia.util.FamilyAvatarPolicy
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyInvitation
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyMemberPresenceDoc
import com.feliz.medfamilia.data.model.PresenceStatus
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.rememberChatUnsavedChangesGuard
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.UserAvatar
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedStatusBadge
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.ChatExportEngine
import com.feliz.medfamilia.util.ChatExportFormat
import com.feliz.medfamilia.util.ChatExportModality
import com.feliz.medfamilia.util.ChatExportResult
import com.feliz.medfamilia.util.ChatPolicies
import com.feliz.medfamilia.util.FamilyGovernancePolicy
import com.feliz.medfamilia.util.FamilyPermissionsPolicy
import com.feliz.medfamilia.util.PresenceEvaluator
import com.feliz.medfamilia.util.FamilySuccessionPolicy
import com.feliz.medfamilia.util.UserDisplayNameResolver
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatExportModalDialog(
    familyName: String,
    isExporting: Boolean,
    progressFraction: Float,
    statusMessage: String,
    exportResult: ChatExportResult?,
    onStartExport: (ChatExportFormat) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedModality by remember { mutableStateOf(ChatExportModality.TEXT_ONLY) }
    var selectedTextFormat by remember { mutableStateOf(ChatExportFormat.TXT) }

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.chat_exp_title), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.chat_exp_group_fmt, familyName.ifBlank { stringResource(R.string.chat_family_fallback) }),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                if (isExporting) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                statusMessage.ifBlank { stringResource(R.string.chat_exp_processing) },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            LinearProgressIndicator(
                                progress = { progressFraction.coerceIn(0.02f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp))
                            )
                            Text(
                                stringResource(R.string.chat_exp_pct_fmt, (progressFraction * 100).toInt()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    return@Column
                }

                if (exportResult != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MedTheme.colors.successContainer,
                        contentColor = MedTheme.colors.onSuccessContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MedTheme.colors.success)
                                Text(stringResource(R.string.chat_exp_done_title), fontWeight = FontWeight.Bold, color = MedTheme.colors.onSuccessContainer)
                            }
                            Text(stringResource(R.string.chat_exp_file_fmt, exportResult.fileName), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.chat_exp_msgs_fmt, exportResult.messageCount), style = MaterialTheme.typography.labelSmall)
                            if (exportResult.format == ChatExportFormat.ZIP) {
                                val unavailSuffix = if (exportResult.unavailableMediaCount > 0) {
                                    stringResource(R.string.chat_exp_media_unavail_fmt, exportResult.unavailableMediaCount)
                                } else ""
                                Text(
                                    stringResource(R.string.chat_exp_media_pkg_fmt, exportResult.exportedMediaCount, unavailSuffix),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Text(
                                stringResource(R.string.chat_gallery_saved_downloads),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { ChatExportEngine.shareExportedFile(context, exportResult) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.chat_exp_share_file))
                            }
                        }
                    }
                    return@Column
                }

                Text(
                    stringResource(R.string.chat_exp_select_mode),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )

                ChatExportModality.entries.forEach { modality ->
                    val selected = selectedModality == modality
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedModality = modality }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadioButton(selected = selected, onClick = { selectedModality = modality })
                            Column(Modifier.weight(1f)) {
                                val modalityLabel = stringResource(
                                    if (modality == ChatExportModality.TEXT_ONLY) R.string.chat_exp_mod_text_label
                                    else R.string.chat_exp_mod_zip_label
                                )
                                val modalitySubtitle = stringResource(
                                    if (modality == ChatExportModality.TEXT_ONLY) R.string.chat_exp_mod_text_sub
                                    else R.string.chat_exp_mod_zip_sub
                                )
                                Text(modalityLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text(modalitySubtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                if (selectedModality == ChatExportModality.TEXT_ONLY) {
                    Text(stringResource(R.string.chat_exp_doc_format), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedTextFormat == ChatExportFormat.TXT,
                            onClick = { selectedTextFormat = ChatExportFormat.TXT },
                            label = { Text(stringResource(R.string.chat_exp_fmt_txt)) }
                        )
                        FilterChip(
                            selected = selectedTextFormat == ChatExportFormat.JSON,
                            onClick = { selectedTextFormat = ChatExportFormat.JSON },
                            label = { Text(stringResource(R.string.chat_exp_fmt_json)) }
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Default.FolderZip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                stringResource(R.string.chat_exp_zip_note),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (exportResult != null) {
                Button(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_done), Icons.Default.Check) }
            } else {
                Button(
                    enabled = !isExporting,
                    onClick = {
                        val format = if (selectedModality == ChatExportModality.WITH_MEDIA_ZIP) {
                            ChatExportFormat.ZIP
                        } else {
                            selectedTextFormat
                        }
                        onStartExport(format)
                    }
                ) {
                    ActionButtonLabel(stringResource(R.string.chat_exp_generate_btn), Icons.Default.Download)
                }
            }
        },
        dismissButton = {
            if (exportResult == null && !isExporting) {
                TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupInfoEditDialog(
    family: Family,
    chatConfig: FamilyChatConfig,
    onSave: (name: String, description: String) -> Unit,
    onDismiss: () -> Unit,
    startInEditMode: Boolean = true,
    canEditInfo: Boolean = true,
    canEditName: Boolean = false,
    canChangePhoto: Boolean = false,
    membersCount: Int = 0,
    members: List<FamilyMember> = emptyList(),
    memberProfiles: Map<String, User> = emptyMap(),
    presenceByUid: Map<String, FamilyMemberPresenceDoc> = emptyMap(),
    onInspectMember: ((String) -> Unit)? = null,
    onOpenPhotoViewer: () -> Unit = {},
    onSaveFull: ((name: String, description: String, photoUrl: String?, onResult: (Result<Unit>) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val currentName = family.name.ifBlank { chatConfig.familyName }.trim()
    val currentDesc = chatConfig.groupDescription.trim()
    val currentPhoto = chatConfig.photoUrl.trim()

    val canOpenEditor = canEditName || canEditInfo || canChangePhoto
    var isEditing by remember(family.familyId, startInEditMode, canOpenEditor) {
        mutableStateOf(startInEditMode && canOpenEditor)
    }
    var name by remember(family.familyId) { mutableStateOf(currentName) }
    var description by remember(family.familyId) { mutableStateOf(currentDesc) }
    var pendingPhotoUrl by remember(family.familyId) { mutableStateOf(currentPhoto) }
    var showInlinePhotoPicker by remember { mutableStateOf(false) }
    var showConfirmSave by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val cleanName = name.trim()
    val cleanDesc = description.trim()
    val nameChanged = canEditName && cleanName != currentName
    val descChanged = canEditInfo && cleanDesc != currentDesc
    val photoChanged = canChangePhoto && pendingPhotoUrl.trim() != currentPhoto
    val hasChanges = nameChanged || descChanged || photoChanged

    val nameValidationError = if (canEditName) FamilyGovernancePolicy.validateFamilyName(cleanName) else null
    val descValidationError = if (canEditInfo) FamilyGovernancePolicy.validateFamilyDescription(cleanDesc) else null
    val validationError = nameValidationError ?: descValidationError

    val unsavedGuard = rememberChatUnsavedChangesGuard(
        hasUnsavedChanges = isEditing && hasChanges && !isSaving,
        onConfirmExit = onDismiss
    )

    fun resetDraft() {
        name = currentName
        description = currentDesc
        pendingPhotoUrl = currentPhoto
        errorMsg = null
        showConfirmSave = false
    }

    fun requestCancelEdit() {
        if (isSaving) return
        if (startInEditMode) {
            unsavedGuard.requestAction {
                resetDraft()
                onDismiss()
            }
        } else {
            unsavedGuard.requestAction {
                resetDraft()
                isEditing = false
            }
        }
    }

    fun requestCloseDialog() {
        if (isSaving) return
        unsavedGuard.requestAction {
            resetDraft()
            onDismiss()
        }
    }

    fun executeSave() {
        if (!hasChanges || isSaving) return
        if (validationError != null) {
            errorMsg = validationError
            return
        }
        val finalPhotoArg: String? = if (photoChanged) pendingPhotoUrl.trim() else null
        if (onSaveFull != null) {
            isSaving = true
            errorMsg = null
            onSaveFull(
                if (canEditName) cleanName else currentName,
                if (canEditInfo) cleanDesc else currentDesc,
                finalPhotoArg
            ) { res ->
                isSaving = false
                if (res.isSuccess) {
                    showConfirmSave = false
                    unsavedGuard.markSaved()
                    if (startInEditMode) {
                        onDismiss()
                    } else {
                        isEditing = false
                        unsavedGuard.resetSaved()
                    }
                } else {
                    showConfirmSave = false
                    errorMsg = res.exceptionOrNull()?.message
                        ?: context.getString(R.string.chat_grp_save_error)
                }
            }
        } else {
            unsavedGuard.markSaved()
            onSave(cleanName, cleanDesc)
            showConfirmSave = false
            onDismiss()
        }
    }

    if (showInlinePhotoPicker) {
        ChatPhotoDialog(
            currentPhotoUrl = pendingPhotoUrl,
            onUpdatePhoto = { chosenUrl ->
                pendingPhotoUrl = chosenUrl.trim()
                errorMsg = null
            },
            onDismiss = { showInlinePhotoPicker = false }
        )
    }

    if (showConfirmSave) {
        AlertDialog(
            onDismissRequest = { if (!isSaving) showConfirmSave = false },
            shape = RoundedCornerShape(18.dp),
            icon = { Icon(Icons.Default.Save, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.chat_grp_confirm_title), fontWeight = FontWeight.Bold) },
            text = {
                val summary = buildList {
                    if (nameChanged) add(stringResource(R.string.chat_grp_sum_name_fmt, currentName, cleanName))
                    if (descChanged) add(stringResource(R.string.chat_grp_sum_desc))
                    if (photoChanged) add(stringResource(if (pendingPhotoUrl.isBlank()) R.string.chat_grp_sum_photo_reset else R.string.chat_grp_sum_photo_updated))
                }.joinToString("\n• ", prefix = "• ")
                Text(stringResource(R.string.chat_grp_confirm_msg_fmt, summary))
            },
            confirmButton = {
                Button(enabled = !isSaving, onClick = { executeSave() }) {
                    if (isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.chat_sched_saving))
                    } else {
                        ActionButtonLabel(stringResource(R.string.action_confirm_upper), Icons.Default.Check, iconSize = 16.dp)
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !isSaving, onClick = { showConfirmSave = false }) {
                    ActionButtonLabel(stringResource(R.string.action_back), Icons.Default.Close, iconSize = 16.dp)
                }
            }
        )
    }

    Dialog(
        onDismissRequest = { if (!isSaving) requestCloseDialog() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .heightIn(max = 700.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Encabezado del diálogo con botón lápiz (solo si tiene permiso) y cerrar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(if (isEditing) R.string.chat_grp_edit_title else R.string.chat_grp_info_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isEditing && canOpenEditor) {
                            IconButton(onClick = {
                                unsavedGuard.resetSaved()
                                name = currentName
                                description = currentDesc
                                pendingPhotoUrl = currentPhoto
                                errorMsg = null
                                isEditing = true
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = stringResource(R.string.chat_grp_edit_title),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(enabled = !isSaving, onClick = { requestCloseDialog() }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                if (!isEditing) {
                    // ── MODO SOLO LECTURA ──
                    val effectiveMembersCount = if (members.isNotEmpty()) members.size else membersCount
                    val activeLocale = AppLocaleManager.activeLocale()
                    val joinDateFmt = remember(activeLocale) { SimpleDateFormat("dd/MM/yyyy", activeLocale) }
                    val resolvedProfileNames = remember(memberProfiles) {
                        memberProfiles.mapValues { it.value.nombre }
                    }
                    val sortedMembers = remember(family, members, resolvedProfileNames, activeLocale) {
                        members.sortedWith(
                            compareBy<FamilyMember>(
                                { m ->
                                    val ctx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, m)
                                    val isOwner = FamilySuccessionPolicy.isOwner(family, m.uid)
                                    when {
                                        isOwner || ctx.isPrimaryAdmin -> 0
                                        FamilyPermissionsPolicy.isDesignatedAdmin(family, m) -> 1
                                        else -> 2
                                    }
                                },
                                { m ->
                                    UserDisplayNameResolver.resolveDisplayName(
                                        candidateName = m.name,
                                        knownUid = m.uid,
                                        resolvedProfiles = resolvedProfileNames
                                    ).lowercase(activeLocale)
                                }
                            )
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "group_header") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ChatMediaPreview(
                                    url = currentPhoto.ifBlank { "preset://ic_logo" },
                                    contentDescription = stringResource(R.string.chat_grp_photo_cd_fmt, currentName),
                                    modifier = Modifier
                                        .size(116.dp)
                                        .clip(CircleShape)
                                        .clickable { onOpenPhotoViewer() },
                                    contentScale = ContentScale.Crop
                                )
                                Text(
                                    text = currentName.ifBlank { stringResource(R.string.chat_family_fallback) },
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.chat_grp_members_label),
                                    count = effectiveMembersCount,
                                    tone = CounterBadgeTone.PRIMARY,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = true
                                )
                            }
                        }

                        item(key = "group_description") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.chat_grp_desc_label),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = currentDesc.ifBlank { stringResource(R.string.chat_grp_no_desc) },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontStyle = if (currentDesc.isBlank()) FontStyle.Italic else FontStyle.Normal,
                                        color = if (currentDesc.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        item(key = "members_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Group,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.chat_grp_members_short),
                                    count = effectiveMembersCount,
                                    tone = CounterBadgeTone.PRIMARY,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = true,
                                    textStyle = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (sortedMembers.isEmpty()) {
                            item(key = "members_empty") {
                                Text(
                                    text = stringResource(R.string.chat_grp_no_members),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(sortedMembers, key = { "member_${it.uid}" }) { m ->
                                key(m.uid) {
                                    val prof = memberProfiles[m.uid]
                                    val displayName = UserDisplayNameResolver.resolveDisplayName(
                                        candidateName = m.name,
                                        knownUid = m.uid,
                                        resolvedProfiles = resolvedProfileNames
                                    )
                                    val memberCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, m)
                                    val isOwner = FamilySuccessionPolicy.isOwner(family, m.uid)
                                    val isDesignatedAdmin = FamilyPermissionsPolicy.isDesignatedAdmin(family, m)
                                    val roleLabel = when {
                                        memberCtx.isPrimaryAdmin -> stringResource(R.string.chat_grp_role_primary_admin)
                                        isDesignatedAdmin -> stringResource(R.string.chat_grp_role_designated_admin)
                                        m.role == FamilyGovernancePolicy.ROLE_MEMBER_CAREGIVER && m.permissionProfile.isBlank() -> stringResource(R.string.fmp_role_caregiver)
                                        else -> ChatPolicies.localizedProfileLabel(context, memberCtx.profile)
                                    }
                                    val (roleTone, roleIcon) = when {
                                        memberCtx.isPrimaryAdmin -> MedBadgeTone.INFO to Icons.Default.AdminPanelSettings
                                        isDesignatedAdmin -> MedBadgeTone.FAMILY to Icons.Default.VerifiedUser
                                        m.role == FamilyGovernancePolicy.ROLE_MEMBER_READONLY -> MedBadgeTone.NEUTRAL to MedIcons.Visibility
                                        else -> MedBadgeTone.SUCCESS to MedIcons.Person
                                    }
                                    val resolvedPresence = PresenceEvaluator.resolveMemberPresence(
                                        uid = m.uid,
                                        displayName = displayName,
                                        username = prof?.username.orEmpty(),
                                        userForAvatar = prof,
                                        memberRole = m.role,
                                        presenceDoc = presenceByUid[m.uid],
                                        familyId = family.familyId
                                    )
                                    val presenceLabel = PresenceEvaluator.formatGroupMemberPresenceLabel(context, resolvedPresence)

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                                        border = BorderStroke(0.8.dp, MedTheme.colors.cardBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .let { mod ->
                                                if (onInspectMember != null) mod.clip(RoundedCornerShape(14.dp)).clickable { onInspectMember(m.uid) }
                                                else mod
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            UserAvatar(
                                                user = prof,
                                                fallbackUid = m.uid,
                                                fallbackName = displayName,
                                                size = 42.dp
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = displayName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                FlowRow(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    MedStatusBadge(
                                                        label = roleLabel,
                                                        icon = roleIcon,
                                                        tone = roleTone
                                                    )
                                                    if (isOwner) {
                                                        Surface(
                                                            shape = MaterialTheme.shapes.extraSmall,
                                                            color = MaterialTheme.colorScheme.primaryContainer,
                                                            border = BorderStroke(
                                                                0.5.dp,
                                                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
                                                            )
                                                        ) {
                                                            Text(
                                                                text = stringResource(R.string.fg_badge_owner),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                            )
                                                        }
                                                    }
                                                    if (memberCtx.isSuspended) {
                                                        MedStatusBadge(
                                                            label = stringResource(R.string.chat_grp_suspended_badge),
                                                            icon = MedIcons.Warning,
                                                            tone = MedBadgeTone.DANGER
                                                        )
                                                    }
                                                }
                                                if (presenceLabel.isNotBlank()) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                    ) {
                                                        PresenceStatusIndicator(
                                                            status = resolvedPresence.status,
                                                            size = 7.dp
                                                        )
                                                        Text(
                                                            text = presenceLabel,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = if (resolvedPresence.status == PresenceStatus.ONLINE) {
                                                                MedTheme.colors.success
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                            },
                                                            fontWeight = if (resolvedPresence.status == PresenceStatus.ONLINE) {
                                                                FontWeight.Medium
                                                            } else {
                                                                FontWeight.Normal
                                                            }
                                                        )
                                                    }
                                                }
                                                if (m.joinedAt > 0L) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.CalendarToday,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Text(
                                                            text = stringResource(R.string.chat_grp_joined_fmt, joinDateFmt.format(Date(m.joinedAt))),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (errorMsg != null) {
                            item(key = "group_error") {
                                Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
                            ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close, iconSize = 16.dp)
                        }
                    }
                } else {
                    // ── MODO EDICIÓN ──
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Vista previa en vivo del encabezado del grupo
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(contentAlignment = Alignment.BottomEnd) {
                                    ChatMediaPreview(
                                        url = pendingPhotoUrl.ifBlank { "preset://ic_logo" },
                                        contentDescription = stringResource(R.string.chat_grp_photo_cd_fmt, cleanName.ifBlank { currentName }),
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .clickable(enabled = canChangePhoto && !isSaving) { showInlinePhotoPicker = true },
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = stringResource(R.string.chat_grp_preview_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = cleanName.ifBlank { stringResource(R.string.chat_grp_name_placeholder) },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = cleanDesc.ifBlank { stringResource(R.string.chat_grp_desc_empty_short) },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (canChangePhoto) {
                            OutlinedButton(
                                onClick = { showInlinePhotoPicker = true },
                                enabled = !isSaving,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                ActionButtonLabel(
                                    text = stringResource(if (photoChanged) R.string.chat_grp_change_selected_photo else R.string.chat_grp_change_photo),
                                    icon = Icons.Default.PhotoCamera,
                                    iconSize = 17.dp
                                )
                            }
                        }

                        if (canEditName || canEditInfo) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = {
                                    if (canEditName && it.length <= FamilyGovernancePolicy.FAMILY_NAME_MAX) {
                                        name = it
                                        errorMsg = null
                                    }
                                },
                                label = { Text(stringResource(R.string.chat_grp_name_field_label)) },
                                supportingText = {
                                    Text("${cleanName.length}/${FamilyGovernancePolicy.FAMILY_NAME_MAX}")
                                },
                                isError = nameValidationError != null && name.isNotEmpty(),
                                singleLine = true,
                                readOnly = !canEditName,
                                enabled = !isSaving && canEditName,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                        if (canEditInfo) {
                            OutlinedTextField(
                                value = description,
                                onValueChange = {
                                    if (it.length <= FamilyGovernancePolicy.FAMILY_DESCRIPTION_MAX) {
                                        description = it
                                        errorMsg = null
                                    }
                                },
                                label = { Text(stringResource(R.string.chat_grp_desc_label)) },
                                supportingText = {
                                    Text("${cleanDesc.length}/${FamilyGovernancePolicy.FAMILY_DESCRIPTION_MAX}")
                                },
                                isError = descValidationError != null,
                                minLines = 2,
                                maxLines = 4,
                                enabled = !isSaving,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        if (errorMsg != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMsg.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    val saveBtnContent: @Composable () -> Unit = {
                        ActionButtonLabel(
                            text = stringResource(R.string.action_save),
                            icon = Icons.Default.Save,
                            iconSize = 16.dp
                        )
                    }
                    val cancelBtnContent: @Composable () -> Unit = {
                        ActionButtonLabel(
                            text = stringResource(R.string.action_cancel),
                            icon = Icons.Default.Close,
                            iconSize = 16.dp
                        )
                    }
                    val onSaveClick = {
                        if (validationError != null) {
                            errorMsg = validationError
                        } else if (hasChanges) {
                            showConfirmSave = true
                        }
                    }
                    val fontScale = LocalDensity.current.fontScale
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                    ) {
                        val stackButtons = maxWidth < 290.dp || fontScale >= 1.25f
                        if (stackButtons) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onSaveClick,
                                    enabled = hasChanges && validationError == null && !isSaving,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) { saveBtnContent() }
                                OutlinedButton(
                                    onClick = { requestCancelEdit() },
                                    enabled = !isSaving,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) { cancelBtnContent() }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { requestCancelEdit() },
                                    enabled = !isSaving,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { cancelBtnContent() }
                                Button(
                                    onClick = onSaveClick,
                                    enabled = hasChanges && validationError == null && !isSaving,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { saveBtnContent() }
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
fun GroupParticipantsManageDialog(
    family: Family,
    members: List<FamilyMember>,
    memberProfiles: Map<String, User>,
    currentUid: String,
    latestInvite: FamilyInvitation?,
    onGenerateInvite: () -> Unit,
    onRemoveParticipant: (FamilyMember) -> Unit,
    onInspectMember: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var removeConfirmTarget by remember { mutableStateOf<FamilyMember?>(null) }
    val activeCode = latestInvite?.code?.ifBlank { family.inviteCode } ?: family.inviteCode
    val activeLink = latestInvite?.link?.ifBlank { family.inviteLink } ?: family.inviteLink

    removeConfirmTarget?.let { target ->
        val name = memberProfiles[target.uid]?.nombre?.ifBlank { target.name } ?: target.name.ifBlank { stringResource(R.string.chat_member_fallback) }
        AlertDialog(
            onDismissRequest = { removeConfirmTarget = null },
            shape = RoundedCornerShape(18.dp),
            title = { Text(stringResource(R.string.chat_grp_remove_member_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.chat_grp_remove_member_msg_fmt, name, family.name)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    onClick = {
                        onRemoveParticipant(target)
                        removeConfirmTarget = null
                    }
                ) { ActionButtonLabel(stringResource(R.string.action_remove), Icons.Default.DeleteOutline) }
            },
            dismissButton = { TextButton(onClick = { removeConfirmTarget = null }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.chat_grp_manage_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.chat_grp_invite_title), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        if (activeCode.isNotBlank()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.chat_grp_invite_code_fmt, activeCode), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                IconButton(
                                    onClick = { clipboard.setText(AnnotatedString(activeLink.ifBlank { activeCode })) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.chat_grp_copy_invite_cd), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        FilledTonalButton(
                            onClick = onGenerateInvite,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(if (activeCode.isBlank()) R.string.chat_grp_gen_invite else R.string.chat_grp_gen_new_invite))
                        }
                    }
                }

                LabelWithCounterBadge(
                    label = stringResource(R.string.chat_grp_participants_label),
                    count = members.size,
                    tone = CounterBadgeTone.PRIMARY,
                    size = CounterBadgeSize.COMPACT,
                    showZero = true,
                    textStyle = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(members, key = { it.uid }) { m ->
                        val prof = memberProfiles[m.uid]
                        val displayName = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                            candidateName = m.name,
                            knownUid = m.uid,
                            resolvedProfiles = memberProfiles.mapValues { it.value.nombre }
                        )
                        val isTargetProtected = m.uid == currentUid ||
                            m.uid == family.createdBy ||
                            m.uid == family.ownerId ||
                            (m.role == "admin" && !FamilySuccessionPolicy.isOwner(family, currentUid))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onInspectMember(m.uid) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(
                                user = prof,
                                fallbackUid = m.uid,
                                fallbackName = displayName,
                                size = 34.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (m.role == "admin") stringResource(R.string.fmp_role_admin_short) else stringResource(R.string.chat_grp_member_role_fmt, m.role),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!isTargetProtected) {
                                IconButton(onClick = { removeConfirmTarget = m }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.chat_grp_remove_member_title), tint = MaterialTheme.colorScheme.error)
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
