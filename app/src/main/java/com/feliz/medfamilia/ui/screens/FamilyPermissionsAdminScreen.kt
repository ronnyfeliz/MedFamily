package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.AuditLog
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyMemberProfileView
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.PermissionModuleCategory
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.UserAvatar
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.FamilyPermissionsPolicy
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FamilyPermissionsAdminScreen(
    familyId: String,
    initialMemberUid: String = "",
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var family by remember { mutableStateOf<Family?>(null) }
    var members by remember { mutableStateOf<List<FamilyMember>>(emptyList()) }
    var memberNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var memberProfiles by remember { mutableStateOf<Map<String, FamilyMemberProfileView>>(emptyMap()) }
    var auditLogs by remember { mutableStateOf<List<AuditLog>>(emptyList()) }
    var currentUid by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }

    var selectedMemberUid by remember { mutableStateOf(initialMemberUid) }
    var draftProfile by remember { mutableStateOf(FamilyPermissionProfile.OPERATIONAL) }
    var draftPerms by remember { mutableStateOf(FamilyPermissions.operational()) }
    var savedPermsSnapshot by remember { mutableStateOf(FamilyPermissions.operational()) }

    var mobileTab by remember { mutableIntStateOf(0) } // 0=Integrantes, 1=Permisos, 2=Historial
    var wideRightTab by remember { mutableIntStateOf(0) } // 0=Permisos, 1=Historial

    var showConfirmSaveDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var showSuspendDialog by remember { mutableStateOf(false) }
    var auditFilterUid by remember { mutableStateOf("") }
    var auditFilterModule by remember { mutableStateOf("ALL") }

    fun syncDraftForSelected(fam: Family?, memberList: List<FamilyMember>, targetUid: String) {
        val m = memberList.firstOrNull { it.uid == targetUid } ?: return
        val ctx = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, m)
        val storedPerms = m.permissions ?: ctx.permissions
        draftProfile = ctx.profile
        draftPerms = storedPerms
        savedPermsSnapshot = storedPerms
    }

    fun loadAll(preserveSelection: Boolean = true) {
        scope.launch {
            isLoading = true
            try {
                val uid = repository.getCurrentUserId().orEmpty()
                currentUid = uid
                val f = repository.getFamily(familyId)
                val loadedMembers = repository.getFamilyMembers(familyId)
                family = f
                members = loadedMembers

                val names = mutableMapOf<String, String>()
                val profiles = mutableMapOf<String, FamilyMemberProfileView>()
                for (m in loadedMembers) {
                    names[m.uid] = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                        candidateName = m.name,
                        knownUid = m.uid,
                        resolvedProfiles = mapOf(m.uid to repository.getUserName(m.uid))
                    )
                    repository.getVisibleFamilyMemberProfile(m.uid, familyId)?.let { profiles[m.uid] = it }
                }
                memberNames = names
                memberProfiles = profiles

                val myCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(
                    f, loadedMembers.firstOrNull { it.uid == uid }
                )
                if (myCtx.isPrimaryAdmin || myCtx.permissions.familyViewAuditLog) {
                    auditLogs = repository.getAuditLogs(familyId = familyId, limit = 150)
                }

                val nextSelected = when {
                    preserveSelection && selectedMemberUid.isNotBlank() && loadedMembers.any { it.uid == selectedMemberUid } -> selectedMemberUid
                    initialMemberUid.isNotBlank() && loadedMembers.any { it.uid == initialMemberUid } -> initialMemberUid
                    else -> loadedMembers.firstOrNull { it.uid != uid }?.uid ?: loadedMembers.firstOrNull()?.uid.orEmpty()
                }
                selectedMemberUid = nextSelected
                if (initialMemberUid.isNotBlank() && !preserveSelection) {
                    mobileTab = 1
                }
                syncDraftForSelected(f, loadedMembers, nextSelected)
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fperm_load_error))
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(familyId) { loadAll(preserveSelection = false) }

    val activeFamily = family
    val actorMember = members.firstOrNull { it.uid == currentUid }
    val actorContext: EffectiveFamilyPermissionContext = FamilyPermissionsPolicy.resolveEffectivePermissions(activeFamily, actorMember)
    val selectedMember = members.firstOrNull { it.uid == selectedMemberUid }
    val selectedContext = FamilyPermissionsPolicy.resolveEffectivePermissions(activeFamily, selectedMember)
    val canEditSelected = activeFamily != null && selectedMember != null &&
        FamilyPermissionsPolicy.canManageMemberPermissions(activeFamily, actorMember, selectedMember, currentUid)
    val hasUnsavedChanges = draftPerms != savedPermsSnapshot || draftProfile != selectedContext.profile

    fun executeSavePermissions() {
        val target = selectedMember ?: return
        saving = true
        scope.launch {
            try {
                repository.updateMemberPermissions(
                    familyId = familyId,
                    targetUid = target.uid,
                    requestedProfile = draftProfile,
                    requestedPermissions = draftPerms
                )
                showConfirmSaveDialog = false
                snackbarHostState.showSnackbar(
                    context.getString(
                        R.string.fperm_saved_toast,
                        memberNames[target.uid] ?: context.getString(R.string.fperm_member_fallback)
                    )
                )
                loadAll(preserveSelection = true)
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fperm_save_error))
            } finally {
                saving = false
            }
        }
    }

    if (showConfirmSaveDialog && selectedMember != null) {
        val targetName = memberNames[selectedMember.uid] ?: stringResource(R.string.fperm_member_cap)
        val (beforeSum, afterSum) = FamilyPermissionsPolicy.summarizePermissionDiff(savedPermsSnapshot, draftPerms)
        AlertDialog(
            onDismissRequest = { if (!saving) showConfirmSaveDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.fperm_confirm_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.fperm_member_line, targetName), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.fperm_level_line, draftProfile.label), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.fperm_before_line, beforeSum), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.fperm_after_line, afterSum), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(R.string.fperm_confirm_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(enabled = !saving, onClick = { executeSavePermissions() }) {
                    ActionButtonLabel(stringResource(R.string.action_confirm_upper), Icons.Default.Save)
                }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { showConfirmSaveDialog = false }) { ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close) }
            }
        )
    }

    if (showResetConfirmDialog && selectedMember != null) {
        AlertDialog(
            onDismissRequest = { if (!saving) showResetConfirmDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.fperm_reset_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(
                        R.string.fperm_reset_body,
                        memberNames[selectedMember.uid] ?: stringResource(R.string.fperm_this_member)
                    )
                )
            },
            confirmButton = {
                Button(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            try {
                                repository.resetMemberPermissions(familyId, selectedMember.uid, FamilyPermissionProfile.OPERATIONAL)
                                showResetConfirmDialog = false
                                snackbarHostState.showSnackbar(context.getString(R.string.fperm_reset_toast))
                                loadAll(preserveSelection = true)
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fperm_reset_error))
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) { ActionButtonLabel(stringResource(R.string.fperm_reset_btn_upper), Icons.Default.RestartAlt) }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { showResetConfirmDialog = false }) { ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close) }
            }
        )
    }

    if (showSuspendDialog && selectedMember != null) {
        var hoursOption by remember { mutableIntStateOf(24) } // 24, 72, 168, 0 (indefinida)
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!saving) showSuspendDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.fperm_suspend_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(
                            R.string.fperm_suspend_body,
                            memberNames[selectedMember.uid] ?: stringResource(R.string.fperm_the_member)
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    val durations = listOf(
                        24 to stringResource(R.string.fperm_dur_24h),
                        72 to stringResource(R.string.fperm_dur_3d),
                        168 to stringResource(R.string.fperm_dur_7d),
                        0 to stringResource(R.string.fperm_dur_reactivation)
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        durations.forEach { (h, label) ->
                            FilterChip(
                                selected = hoursOption == h,
                                onClick = { hoursOption = h },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { if (it.length <= 160) reason = it },
                        label = { Text(stringResource(R.string.fperm_reason_opt)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    onClick = {
                        saving = true
                        scope.launch {
                            try {
                                repository.suspendMemberPermissions(
                                    familyId = familyId,
                                    targetUid = selectedMember.uid,
                                    durationHours = if (hoursOption == 0) null else hoursOption,
                                    reason = reason
                                )
                                showSuspendDialog = false
                                snackbarHostState.showSnackbar(context.getString(R.string.fperm_suspended_toast))
                                loadAll(preserveSelection = true)
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fperm_suspend_error))
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) { ActionButtonLabel(stringResource(R.string.fperm_suspend_btn_upper), Icons.Default.Block) }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { showSuspendDialog = false }) { ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close) }
            }
        )
    }

    @Composable
    fun MembersListPane(modifier: Modifier = Modifier, onMemberPicked: () -> Unit) {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                LabelWithCounterBadge(
                    label = stringResource(R.string.fperm_tab_members),
                    count = members.size,
                    tone = CounterBadgeTone.PRIMARY,
                    size = CounterBadgeSize.STANDARD,
                    showZero = true,
                    textStyle = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    stringResource(R.string.fperm_members_sub),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(members, key = { it.uid }) { m ->
                val ctx = FamilyPermissionsPolicy.resolveEffectivePermissions(activeFamily, m)
                val profView = memberProfiles[m.uid]
                val selected = m.uid == selectedMemberUid
                val activeCount = ctx.permissions.countEnabled()
                val totalCount = ctx.permissions.totalCount()
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            SoundManager.playClick(context)
                            selectedMemberUid = m.uid
                            syncDraftForSelected(activeFamily, members, m.uid)
                            onMemberPicked()
                        },
                    shape = RoundedCornerShape(14.dp),
                    border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.surface,
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (profView?.userForAvatar != null && profView.isPublic) {
                            UserAvatar(
                                user = profView.userForAvatar,
                                fallbackUid = m.uid,
                                fallbackName = memberNames[m.uid] ?: m.name,
                                size = 44.dp
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Person, contentDescription = null)
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    memberNames[m.uid] ?: stringResource(R.string.fperm_member_cap),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (m.uid == currentUid) {
                                    Text(stringResource(R.string.fperm_you_tag), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (ctx.isPrimaryAdmin) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        ctx.profile.label,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (ctx.isPrimaryAdmin) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                if (ctx.isSuspended) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.errorContainer
                                    ) {
                                        Text(
                                            stringResource(R.string.fperm_suspended_badge),
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Text(
                                stringResource(R.string.fperm_active_perms_count, activeCount, totalCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    @Composable
    fun MemberPermissionsEditorPane(modifier: Modifier = Modifier) {
        val m = selectedMember
        if (m == null) {
            Box(modifier, contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.fperm_select_member_hint))
            }
            return
        }
        val mName = memberNames[m.uid] ?: stringResource(R.string.fperm_member_cap)
        val activeLocale = AppLocaleManager.activeLocale()
        val dateFmt = remember(activeLocale) { SimpleDateFormat("dd/MM/yyyy HH:mm", activeLocale) }

        Column(modifier = modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Encabezado del integrante
                Card(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            stringResource(R.string.fperm_header_member_upper, mName.uppercase(activeLocale)),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            stringResource(
                                R.string.fperm_header_level_line,
                                draftProfile.label,
                                draftPerms.countEnabled(),
                                draftPerms.totalCount()
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (selectedContext.isPrimaryAdmin) {
                            Text(
                                stringResource(R.string.fperm_primary_admin_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else if (m.uid == currentUid) {
                            Text(
                                stringResource(R.string.fperm_self_lock_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                // Banner y acciones de suspensión temporal
                if (canEditSelected) {
                    if (selectedContext.isSuspended) {
                        val untilText = selectedContext.suspendedUntil?.takeIf { it > 0L }?.let {
                            stringResource(R.string.fperm_until_fmt, dateFmt.format(Date(it)))
                        } ?: stringResource(R.string.fperm_indefinite_suspension)
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            val fontScale = LocalDensity.current.fontScale
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                val stackReactivate = maxWidth < 310.dp || fontScale >= 1.25f
                                val reactivateAction: () -> Unit = {
                                    saving = true
                                    scope.launch {
                                        try {
                                            repository.restoreMemberPermissions(familyId, m.uid)
                                            snackbarHostState.showSnackbar(context.getString(R.string.fperm_reactivated_toast))
                                            loadAll(preserveSelection = true)
                                        } catch (e: Exception) {
                                            snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fperm_reactivate_error))
                                        } finally {
                                            saving = false
                                        }
                                    }
                                }
                                if (stackReactivate) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(stringResource(R.string.fperm_suspended_banner_title), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                                            Text(
                                                untilText + if (selectedContext.suspendedReason.isNotBlank()) " · ${selectedContext.suspendedReason}" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            Button(onClick = reactivateAction, enabled = !saving) {
                                                ActionButtonLabel(stringResource(R.string.fperm_reactivate_btn), Icons.Default.Restore, iconSize = 16.dp)
                                            }
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(stringResource(R.string.fperm_suspended_banner_title), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                                            Text(
                                                untilText + if (selectedContext.suspendedReason.isNotBlank()) " · ${selectedContext.suspendedReason}" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                        Button(onClick = reactivateAction, enabled = !saving) {
                                            ActionButtonLabel(stringResource(R.string.fperm_reactivate_btn), Icons.Default.Restore, iconSize = 16.dp)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { showSuspendDialog = true },
                            enabled = !saving,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PauseCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.fperm_suspend_title),
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Niveles / Perfiles predefinidos
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.fperm_access_level_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val profiles = FamilyPermissionProfile.entries.filter {
                        it != FamilyPermissionProfile.PRIMARY_ADMIN || actorContext.isPrimaryAdmin
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        profiles.forEach { prof ->
                            FilterChip(
                                selected = draftProfile == prof,
                                enabled = canEditSelected && !saving,
                                onClick = {
                                    draftProfile = prof
                                    if (prof != FamilyPermissionProfile.CUSTOM) {
                                        draftPerms = FamilyPermissionsPolicy.presetFor(prof)
                                    }
                                },
                                modifier = Modifier.heightIn(min = 32.dp),
                                label = {
                                    Text(
                                        text = prof.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 2,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                }
                            )
                        }
                    }
                    Text(
                        draftProfile.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Matriz por módulos A–E
                PermissionModuleCategory.entries.forEach { category ->
                    val itemsInCat = FamilyPermissionsPolicy.allDescriptors.filter { it.category == category }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                category.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                            HorizontalDivider(color = MedTheme.colors.subtleDivider)
                            itemsInCat.forEachIndexed { index, desc ->
                                val isManagePermLock = (
                                    desc.key == "familyManagePermissions" ||
                                        desc.key == "familyManageAdmins"
                                    ) && !actorContext.isPrimaryAdmin
                                val checked = desc.getter(draftPerms)
                                val isProtected = desc.key in setOf("familyManagePermissions", "familyManageAdmins")
                                PermissionOptionRow(
                                    label = desc.label,
                                    description = desc.description,
                                    isSensitive = desc.sensitive,
                                    isProtected = isProtected,
                                    checked = checked,
                                    enabled = canEditSelected && !saving && !isManagePermLock,
                                    onCheckedChange = { newVal ->
                                        val updated = desc.setter(draftPerms, newVal)
                                        draftPerms = updated
                                        draftProfile = FamilyPermissionsPolicy.detectMatchingProfile(updated)
                                    }
                                )
                                if (index < itemsInCat.lastIndex) {
                                    HorizontalDivider(color = MedTheme.colors.subtleDivider.copy(alpha = 0.7f))
                                }
                            }
                        }
                    }
                }
            }

            if (canEditSelected) {
                PermissionsActionFooter(
                    hasUnsavedChanges = hasUnsavedChanges,
                    saving = saving,
                    onSave = { showConfirmSaveDialog = true },
                    onCancel = { syncDraftForSelected(activeFamily, members, selectedMemberUid) },
                    onReset = { showResetConfirmDialog = true }
                )
            }
        }
    }

    @Composable
    fun FamilyAuditHistoryPane(modifier: Modifier = Modifier) {
        val canReadFamilyAudit = actorContext.isPrimaryAdmin || actorContext.permissions.familyViewAuditLog
        val activeLocale = AppLocaleManager.activeLocale()
        val dateFmt = remember(activeLocale) { SimpleDateFormat("dd/MM/yyyy HH:mm", activeLocale) }

        val filtered = remember(auditLogs, auditFilterUid, auditFilterModule) {
            auditLogs.filter { log ->
                val matchesUid = auditFilterUid.isBlank() || log.userId == auditFilterUid
                val matchesModule = when (auditFilterModule) {
                    "MEDS" -> log.entityType in setOf("medication", "medication_log", "medication_schedule", "treatment_medication")
                    "TREATS" -> log.entityType == "treatment"
                    "STOCK" -> log.entityType == "stock"
                    "SHOP" -> log.entityType == "shopping_item"
                    "FAMILY" -> log.entityType in setOf("family", "family_member", "family_invite", "family_join_request")
                    else -> true
                }
                matchesUid && matchesModule
            }
        }

        Column(modifier = modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!canReadFamilyAudit) {
                Text(
                    stringResource(R.string.fperm_audit_denied),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text(
                    stringResource(R.string.fperm_audit_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = auditFilterUid.isBlank(),
                            onClick = { auditFilterUid = "" },
                            label = { Text(stringResource(R.string.tr_list_filter_all)) }
                        )
                    }
                    items(members, key = { it.uid }) { m ->
                        FilterChip(
                            selected = auditFilterUid == m.uid,
                            onClick = { auditFilterUid = m.uid },
                            label = {
                                Text(
                                    com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                        candidateName = memberNames[m.uid],
                                        knownUid = m.uid
                                    )
                                )
                            }
                        )
                    }
                }
                val filterAllLabel = stringResource(R.string.tr_list_filter_all)
                val modules = listOf(
                    "ALL" to filterAllLabel,
                    "MEDS" to stringResource(R.string.fperm_mod_meds),
                    "TREATS" to stringResource(R.string.home_stat_treatments),
                    "STOCK" to stringResource(R.string.fperm_mod_stock),
                    "SHOP" to stringResource(R.string.fperm_mod_shop),
                    "FAMILY" to stringResource(R.string.fperm_mod_family)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(modules, key = { it.first }) { (key, label) ->
                        FilterChip(
                            selected = auditFilterModule == key,
                            onClick = { auditFilterModule = key },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.fperm_audit_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = filtered,
                            key = { index, log -> com.feliz.medfamilia.util.AuditLogParser.uniqueListKey(log, index) }
                        ) { _, log ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                                candidateName = log.userName,
                                                knownUid = log.userId,
                                                resolvedProfiles = memberNames
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            if (log.timestamp > 0L) dateFmt.format(Date(log.timestamp)) else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (log.details.isNotBlank()) {
                                        Text(log.details, style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (log.beforeState.isNotBlank() || log.afterState.isNotBlank()) {
                                        Text(
                                            stringResource(
                                                R.string.fperm_audit_before_after,
                                                log.beforeState.ifBlank { "—" },
                                                log.afterState.ifBlank { "—" }
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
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
    }

    AppBackground {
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
                                stringResource(R.string.fperm_screen_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            activeFamily?.let {
                                Text(
                                    it.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { loadAll(preserveSelection = true) }) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.tr_list_refresh_desc))
                        }
                        ContextualHelpIcon(topic = HelpTopic.FAMILY_PERMISSIONS_ADMIN)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = Color.Transparent
        ) { padding ->
            if (isLoading) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(padding)) {
                    val isWide = maxWidth >= 780.dp
                    if (isWide) {
                        Row(Modifier.fillMaxSize()) {
                            MembersListPane(
                                modifier = Modifier.weight(0.42f).fillMaxHeight(),
                                onMemberPicked = { wideRightTab = 0 }
                            )
                            VerticalDivider()
                            Column(Modifier.weight(0.58f).fillMaxHeight()) {
                                TabRow(
                                    selectedTabIndex = wideRightTab,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ) {
                                    Tab(selected = wideRightTab == 0, onClick = { wideRightTab = 0 }, text = { Text(stringResource(R.string.fperm_tab_individual_perms), maxLines = 1, overflow = TextOverflow.Ellipsis) })
                                    Tab(selected = wideRightTab == 1, onClick = { wideRightTab = 1 }, text = { Text(stringResource(R.string.fperm_tab_action_history), maxLines = 1, overflow = TextOverflow.Ellipsis) })
                                }
                                if (wideRightTab == 0) {
                                    MemberPermissionsEditorPane(Modifier.weight(1f))
                                } else {
                                    FamilyAuditHistoryPane(Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            TabRow(
                                selectedTabIndex = mobileTab,
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.primary
                            ) {
                                Tab(selected = mobileTab == 0, onClick = { mobileTab = 0 }, text = { Text(stringResource(R.string.fperm_tab_members), maxLines = 1, overflow = TextOverflow.Ellipsis) })
                                Tab(selected = mobileTab == 1, onClick = { mobileTab = 1 }, text = { Text(stringResource(R.string.fperm_tab_perms), maxLines = 1, overflow = TextOverflow.Ellipsis) })
                                Tab(selected = mobileTab == 2, onClick = { mobileTab = 2 }, text = { Text(stringResource(R.string.fperm_tab_history), maxLines = 1, overflow = TextOverflow.Ellipsis) })
                            }
                            when (mobileTab) {
                                0 -> MembersListPane(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    onMemberPicked = { mobileTab = 1 }
                                )
                                1 -> MemberPermissionsEditorPane(Modifier.weight(1f).fillMaxWidth())
                                else -> FamilyAuditHistoryPane(Modifier.weight(1f).fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecurityLevelBadge(isProtected: Boolean) {
    val bgColor = if (isProtected) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }
    val fgColor = if (isProtected) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(0.5.dp, fgColor.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isProtected) Icons.Default.Lock else Icons.Default.WarningAmber,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = fgColor
            )
            Text(
                text = stringResource(if (isProtected) R.string.fperm_badge_protected else R.string.fperm_badge_sensitive),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fgColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionOptionRow(
    label: String,
    description: String,
    isSensitive: Boolean,
    isProtected: Boolean,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSensitive) FontWeight.SemiBold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isSensitive) {
                    SecurityLevelBadge(isProtected = isProtected)
                }
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.widthIn(min = 52.dp)
        )
    }
}

@Composable
private fun PermissionsActionFooter(
    hasUnsavedChanges: Boolean,
    saving: Boolean,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onReset: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MedTheme.colors.subtleDivider)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSave,
                    enabled = hasUnsavedChanges && !saving,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.fperm_footer_save),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                }

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackSecondary = maxWidth < 520.dp || fontScale >= 1.15f
                    if (stackSecondary) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = onCancel,
                                enabled = hasUnsavedChanges && !saving,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.fperm_footer_cancel),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                            TextButton(
                                onClick = onReset,
                                enabled = !saving,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.fperm_footer_reset),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onCancel,
                                enabled = hasUnsavedChanges && !saving,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.fperm_footer_cancel),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            TextButton(
                                onClick = onReset,
                                enabled = !saving,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.fperm_footer_reset),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
