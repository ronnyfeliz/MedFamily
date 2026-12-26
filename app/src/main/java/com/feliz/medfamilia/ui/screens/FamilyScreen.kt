package com.feliz.medfamilia.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyInvitation
import com.feliz.medfamilia.data.model.FamilyJoinRequest
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyMemberProfileView
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.repository.FamilySoleOwnerException
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.ChangeMemberRoleDialog
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.CreateCustomInviteDialog
import com.feliz.medfamilia.ui.components.CreateFamilyDialog
import com.feliz.medfamilia.ui.components.DesignateAdminConfirmDialog
import com.feliz.medfamilia.ui.components.EditFamilyProfileDialog
import com.feliz.medfamilia.ui.components.FamilyAvatar
import com.feliz.medfamilia.ui.components.FamilyAvatarZoomDialog
import com.feliz.medfamilia.ui.components.FamilyIdentityAndCapacityCard
import com.feliz.medfamilia.ui.components.FamilyInviteAdminCard
import com.feliz.medfamilia.ui.components.FamilyMemberProfileDialog
import com.feliz.medfamilia.ui.components.FamilySettingsDialog
import com.feliz.medfamilia.ui.components.PendingInvitationsAndRequestsSection
import com.feliz.medfamilia.ui.components.UserAvatar
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.FamilyAvatarPolicy
import com.feliz.medfamilia.util.FamilyGovernancePolicy
import com.feliz.medfamilia.util.FamilyPermissionsPolicy
import com.feliz.medfamilia.util.FamilySuccessionPolicy
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FamilyScreen(
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onJoinFamily: () -> Unit,
    onJoinWithPending: (String) -> Unit = { _ -> onJoinFamily() },
    onOpenPermissionsAdmin: (familyId: String, memberUid: String) -> Unit = { _, _ -> },
    onOpenChat: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()

    var userFamilies by remember { mutableStateOf<List<Family>>(emptyList()) }
    var family by remember { mutableStateOf<Family?>(null) }
    var members by remember { mutableStateOf<List<FamilyMember>>(emptyList()) }
    var invitations by remember { mutableStateOf<List<FamilyInvitation>>(emptyList()) }
    var joinRequests by remember { mutableStateOf<List<FamilyJoinRequest>>(emptyList()) }
    var memberNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var memberProfiles by remember { mutableStateOf<Map<String, FamilyMemberProfileView>>(emptyMap()) }
    var selectedProfile by remember { mutableStateOf<FamilyMemberProfileView?>(null) }

    var currentUserId by remember { mutableStateOf("") }
    var currentUserRole by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var operationInProgress by remember { mutableStateOf(false) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var showFamilyAvatarZoom by remember { mutableStateOf(false) }
    var showEditFamilyDialog by remember { mutableStateOf(false) }
    var editFamilyError by remember { mutableStateOf<String?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showCustomInviteDialog by remember { mutableStateOf(false) }
    var showRevokeAllConfirm by remember { mutableStateOf(false) }
    var inviteIdToRevoke by remember { mutableStateOf<String?>(null) }
    var isRevokingInvite by remember { mutableStateOf(false) }
    var showRemoveDialog by remember { mutableStateOf<String?>(null) }
    var roleEditTarget by remember { mutableStateOf<FamilyMember?>(null) }
    var adminToggleTarget by remember { mutableStateOf<Pair<FamilyMember, Boolean>?>(null) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var transferTarget by remember { mutableStateOf("") }
    var showDeleteFamilyDialog by remember { mutableStateOf(false) }
    var showLeaveFamilyDialog by remember { mutableStateOf(false) }
    var showSoleOwnerDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val pendingInvitePayload = remember { SettingsManager.getPendingFamilyInvite() }

    fun copyToClipboard(label: String, value: String, toastMessage: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
        scope.launch { snackbarHostState.showSnackbar(toastMessage) }
    }

    fun shareInvite(fam: Family) {
        val shareText = FamilyGovernancePolicy.buildShareInviteText(
            familyName = fam.name,
            publicId = fam.publicId,
            inviteCode = fam.inviteCode,
            inviteLink = fam.inviteLink.ifBlank {
                if (fam.inviteToken.isNotBlank()) FamilyGovernancePolicy.buildInviteLink(fam.inviteToken) else ""
            },
            expiresAt = fam.inviteExpiresAt
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.fam_share_subject, fam.name))
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.fam_share_chooser)))
    }

    fun loadFamily(preferredFamilyId: String? = null) {
        scope.launch {
            isLoading = true
            try {
                val uid = repository.getCurrentUserId()
                if (uid == null) {
                    isLoading = false
                    return@launch
                }
                currentUserId = uid
                val familiesList = repository.getUserFamilies()
                userFamilies = familiesList

                val targetId = when {
                    !preferredFamilyId.isNullOrBlank() && familiesList.any { it.familyId == preferredFamilyId } -> preferredFamilyId
                    else -> {
                        val activeId = repository.getUserFamilyId()
                        if (activeId.isNotBlank() && familiesList.any { it.familyId == activeId }) activeId
                        else familiesList.firstOrNull()?.familyId.orEmpty()
                    }
                }

                if (targetId.isNotBlank()) {
                    val loadedMembers = repository.getFamilyMembers(targetId)
                    val migratedFamily = repository.ensureFamilyGovernanceMigrated(targetId, loadedMembers)
                    if (migratedFamily != null && !migratedFamily.deleted) {
                        family = migratedFamily
                        members = loadedMembers
                        val role = loadedMembers.firstOrNull { it.uid == uid }?.role
                            ?: repository.getMemberRole(targetId, uid)
                        currentUserRole = role

                        val names = mutableMapOf<String, String>()
                        val profiles = mutableMapOf<String, FamilyMemberProfileView>()
                        for (member in loadedMembers) {
                            val name = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                candidateName = member.name,
                                knownUid = member.uid,
                                resolvedProfiles = mapOf(member.uid to repository.getUserName(member.uid))
                            )
                            names[member.uid] = name
                            repository.getVisibleFamilyMemberProfile(member.uid, targetId)?.let {
                                profiles[member.uid] = it
                            }
                        }
                        memberNames = names
                        memberProfiles = profiles

                        if (FamilyGovernancePolicy.isAdminRole(role)) {
                            invitations = repository.getFamilyInvitations(targetId)
                            joinRequests = repository.getPendingJoinRequests(targetId)
                        } else {
                            invitations = emptyList()
                            joinRequests = emptyList()
                        }
                    } else {
                        family = null
                        members = emptyList()
                        invitations = emptyList()
                        joinRequests = emptyList()
                    }
                } else {
                    family = null
                    members = emptyList()
                    invitations = emptyList()
                    joinRequests = emptyList()
                    currentUserRole = ""
                }
            } catch (e: Exception) {
                android.util.Log.e("FamilyScreen", "loadFamily failed", e)
            }
            isLoading = false
        }
    }

    fun triggerQuickRegenerate(familyId: String) {
        operationInProgress = true
        scope.launch {
            try {
                val inv = repository.createOrRegenerateFamilyInvitation(
                    familyId = familyId,
                    expiryDays = 30,
                    maxUses = 0,
                    revokePreviousActive = true
                )
                snackbarHostState.showSnackbar(context.getString(R.string.fam_regen_toast, FamilyGovernancePolicy.formatInviteCode(inv.code)))
                loadFamily(familyId)
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_regen_error))
            } finally {
                operationInProgress = false
            }
        }
    }

    LaunchedEffect(Unit) { loadFamily() }

    val activeFamily = family
    val actorMember = members.firstOrNull { it.uid == currentUserId }
    val actorPermContext = remember(activeFamily, actorMember) {
        FamilyPermissionsPolicy.resolveEffectivePermissions(activeFamily, actorMember)
    }
    val isAdmin = FamilyGovernancePolicy.isAdminRole(currentUserRole) || actorPermContext.isPrimaryAdmin
    val canEditIdentity = activeFamily != null && FamilyAvatarPolicy.canEditFamilyIdentity(activeFamily, actorMember, currentUserId)
    val canManageSettings = canEditIdentity
    val canManageInvites = actorPermContext.isPrimaryAdmin || actorPermContext.permissions.familyManageInvites
    val canOpenPermAdminPanel = actorPermContext.isPrimaryAdmin ||
        actorPermContext.permissions.familyManagePermissions ||
        actorPermContext.permissions.familyViewAuditLog
    val isOwner = activeFamily != null && FamilySuccessionPolicy.isOwner(activeFamily, currentUserId)
    val ownerName = activeFamily?.let {
        memberNames[FamilySuccessionPolicy.ownerId(it)]
            ?: if (FamilySuccessionPolicy.ownerId(it) == currentUserId) stringResource(R.string.fam_you_short) else stringResource(R.string.fperm_member_cap)
    } ?: ""

    val capacity = activeFamily?.let {
        FamilyGovernancePolicy.computeCapacity(it, members.size)
    }

    // Diálogo perfil miembro
    selectedProfile?.let { prof ->
        FamilyMemberProfileDialog(
            profile = prof,
            onDismiss = { selectedProfile = null }
        )
    }

    if (showCreateDialog) {
        CreateFamilyDialog(
            isCreating = operationInProgress,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, desc, maxMembers, requireApproval ->
                operationInProgress = true
                scope.launch {
                    try {
                        val created = repository.createFamily(
                            name = name,
                            description = desc,
                            maxMembers = maxMembers,
                            requireJoinApproval = requireApproval
                        )
                        showCreateDialog = false
                        snackbarHostState.showSnackbar(context.getString(R.string.fam_created_toast, created.publicId))
                        loadFamily(created.familyId)
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_create_error))
                    } finally {
                        operationInProgress = false
                    }
                }
            }
        )
    }

    if (showFamilyAvatarZoom && activeFamily != null) {
        FamilyAvatarZoomDialog(
            family = activeFamily,
            onDismiss = { showFamilyAvatarZoom = false },
            onEdit = if (canEditIdentity) {
                {
                    showFamilyAvatarZoom = false
                    editFamilyError = null
                    showEditFamilyDialog = true
                }
            } else null
        )
    }

    if (showEditFamilyDialog && activeFamily != null && canEditIdentity) {
        EditFamilyProfileDialog(
            family = activeFamily,
            saving = operationInProgress,
            errorMessage = editFamilyError,
            onDismiss = {
                editFamilyError = null
                showEditFamilyDialog = false
            },
            onSave = { draft ->
                operationInProgress = true
                editFamilyError = null
                scope.launch {
                    try {
                        repository.updateFamilyProfile(
                            familyId = activeFamily.familyId,
                            name = draft.name,
                            description = draft.description,
                            avatarMode = draft.avatarMode,
                            avatarUrl = draft.avatarUrl,
                            avatarStyle = draft.avatarStyle,
                            avatarSeed = draft.avatarSeed,
                            avatarColorHex = draft.avatarColorHex
                        )
                        showEditFamilyDialog = false
                        editFamilyError = null
                        snackbarHostState.showSnackbar(context.getString(R.string.fam_edit_saved_toast))
                        loadFamily(activeFamily.familyId)
                    } catch (e: Exception) {
                        editFamilyError = e.message ?: context.getString(R.string.fam_edit_save_error)
                        snackbarHostState.showSnackbar(editFamilyError ?: context.getString(R.string.fam_edit_save_error))
                    } finally {
                        operationInProgress = false
                    }
                }
            }
        )
    }

    if (showSettingsDialog && activeFamily != null && canManageSettings) {
        FamilySettingsDialog(
            family = activeFamily,
            activeMembersCount = members.size,
            saving = operationInProgress,
            actorIsPrimaryAdmin = actorPermContext.isPrimaryAdmin,
            onDismiss = { showSettingsDialog = false },
            onSave = { name, desc, maxMembers, requireApproval, requireTreatmentShareApproval, allowSelfTreatmentShareApproval ->
                operationInProgress = true
                scope.launch {
                    try {
                        repository.updateFamilySettings(
                            familyId = activeFamily.familyId,
                            name = name,
                            description = desc,
                            maxMembers = maxMembers,
                            requireJoinApproval = requireApproval,
                            requireTreatmentShareApproval = requireTreatmentShareApproval,
                            allowSelfTreatmentShareApproval = allowSelfTreatmentShareApproval
                        )
                        showSettingsDialog = false
                        snackbarHostState.showSnackbar(context.getString(R.string.fam_settings_updated))
                        loadFamily(activeFamily.familyId)
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_settings_error))
                    } finally {
                        operationInProgress = false
                    }
                }
            }
        )
    }

    if (showCustomInviteDialog && activeFamily != null) {
        CreateCustomInviteDialog(
            saving = operationInProgress,
            onDismiss = { showCustomInviteDialog = false },
            onCreate = { expiryDays, maxUses, revokePrev ->
                operationInProgress = true
                scope.launch {
                    try {
                        val inv = repository.createOrRegenerateFamilyInvitation(
                            familyId = activeFamily.familyId,
                            expiryDays = expiryDays,
                            maxUses = maxUses,
                            revokePreviousActive = revokePrev
                        )
                        showCustomInviteDialog = false
                        snackbarHostState.showSnackbar(context.getString(R.string.fam_invite_generated, FamilyGovernancePolicy.formatInviteCode(inv.code)))
                        loadFamily(activeFamily.familyId)
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_invite_gen_error))
                    } finally {
                        operationInProgress = false
                    }
                }
            }
        )
    }

    inviteIdToRevoke?.let { invId ->
        val fam = activeFamily
        val targetInv = invitations.firstOrNull { it.inviteId == invId }
        if (fam == null) {
            inviteIdToRevoke = null
        } else {
            AlertDialog(
                onDismissRequest = { if (!isRevokingInvite) inviteIdToRevoke = null },
                shape = RoundedCornerShape(20.dp),
                icon = {
                    Icon(
                        Icons.Default.LinkOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(30.dp)
                    )
                },
                title = {
                    Text(
                        text = stringResource(R.string.fam_revoke_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (targetInv != null && targetInv.code.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = targetInv.code,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.fam_revoke_msg),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isRevokingInvite && !operationInProgress,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            if (isRevokingInvite || operationInProgress) return@Button
                            isRevokingInvite = true
                            operationInProgress = true
                            scope.launch {
                                try {
                                    repository.revokeFamilyInvitation(fam.familyId, invId, revokeAllActive = false)
                                    inviteIdToRevoke = null
                                    snackbarHostState.showSnackbar(context.getString(R.string.fam_revoke_toast))
                                    loadFamily(fam.familyId)
                                } catch (e: Exception) {
                                    snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_revoke_error))
                                } finally {
                                    isRevokingInvite = false
                                    operationInProgress = false
                                }
                            }
                        }
                    ) {
                        if (isRevokingInvite) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onError
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.fam_revoking))
                        } else {
                            ActionButtonLabel(stringResource(R.string.fam_revoke_btn), Icons.Default.LinkOff, iconSize = 16.dp)
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isRevokingInvite,
                        onClick = { inviteIdToRevoke = null }
                    ) {
                        ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close, iconSize = 16.dp)
                    }
                }
            )
        }
    }

    if (showRevokeAllConfirm && activeFamily != null) {
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.fam_revoke_title),
            itemDescription = activeFamily.name,
            message = stringResource(R.string.fam_revoke_msg),
            consequences = stringResource(R.string.fam_revoke_consequences),
            confirmLabel = stringResource(R.string.fam_revoke_btn),
            cancelLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                if (operationInProgress) return@ConfirmDestructiveDialog
                showRevokeAllConfirm = false
                operationInProgress = true
                scope.launch {
                    try {
                        repository.revokeFamilyInvitation(
                            familyId = activeFamily.familyId,
                            inviteId = activeFamily.inviteToken,
                            revokeAllActive = true
                        )
                        snackbarHostState.showSnackbar(context.getString(R.string.fam_revoke_all_toast))
                        loadFamily(activeFamily.familyId)
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_revoke_all_error))
                    } finally {
                        operationInProgress = false
                    }
                }
            },
            onDismiss = { if (!operationInProgress) showRevokeAllConfirm = false }
        )
    }

    if (roleEditTarget != null && activeFamily != null) {
        val target = roleEditTarget!!
        val canAppointAdmin = FamilyPermissionsPolicy.canDesignateAdmin(
            activeFamily, actorMember, target, currentUserId
        )
        val canRevokeAdmin = FamilyPermissionsPolicy.canRevokeAdmin(
            activeFamily, actorMember, target, currentUserId
        )
        val canOpenTargetPerms = FamilyPermissionsPolicy.canManageMemberPermissions(
            activeFamily, actorMember, target, currentUserId
        )
        ChangeMemberRoleDialog(
            member = target,
            memberName = memberNames[target.uid] ?: stringResource(R.string.fperm_member_cap),
            actorIsOwner = isOwner,
            saving = operationInProgress,
            onDismiss = { roleEditTarget = null },
            onConfirmRole = { newRole ->
                operationInProgress = true
                scope.launch {
                    try {
                        repository.updateFamilyMemberRole(activeFamily.familyId, target.uid, newRole)
                        roleEditTarget = null
                        snackbarHostState.showSnackbar(context.getString(R.string.fam_role_updated))
                        loadFamily(activeFamily.familyId)
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_role_error))
                    } finally {
                        operationInProgress = false
                    }
                }
            },
            canAppointAdmin = canAppointAdmin,
            canRevokeAdmin = canRevokeAdmin,
            onOpenPermissions = if (canOpenTargetPerms) {
                { onOpenPermissionsAdmin(activeFamily.familyId, target.uid) }
            } else null
        )
    }

    adminToggleTarget?.let { (target, isCurrentlyAdmin) ->
        val fam = activeFamily
        if (fam != null) {
            DesignateAdminConfirmDialog(
                memberName = memberNames[target.uid] ?: stringResource(R.string.fperm_member_cap),
                familyName = fam.name,
                isCurrentlyAdmin = isCurrentlyAdmin,
                saving = operationInProgress,
                onDismiss = { adminToggleTarget = null },
                onConfirm = { fallbackProfile ->
                    operationInProgress = true
                    scope.launch {
                        try {
                            val res = if (isCurrentlyAdmin) {
                                repository.revokeFamilyAdmin(fam.familyId, target.uid, fallbackProfile)
                            } else {
                                repository.designateFamilyAdmin(fam.familyId, target.uid)
                            }
                            if (res.isSuccess) {
                                adminToggleTarget = null
                                snackbarHostState.showSnackbar(
                                    if (isCurrentlyAdmin) context.getString(R.string.fam_admin_revoked)
                                    else context.getString(
                                        R.string.fam_admin_designated,
                                        memberNames[target.uid] ?: context.getString(R.string.fperm_member_cap)
                                    )
                                )
                                loadFamily(fam.familyId)
                            } else {
                                snackbarHostState.showSnackbar(res.exceptionOrNull()?.message ?: context.getString(R.string.fam_op_error))
                            }
                        } finally {
                            operationInProgress = false
                        }
                    }
                }
            )
        }
    }

    if (showRemoveDialog != null && activeFamily != null) {
        val targetUid = showRemoveDialog!!
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.fam_remove_title),
            itemDescription = memberNames[targetUid] ?: stringResource(R.string.fperm_member_cap),
            message = stringResource(R.string.fam_remove_msg),
            consequences = stringResource(R.string.fam_remove_consequences),
            confirmLabel = stringResource(R.string.fam_remove_btn),
            onConfirm = {
                showRemoveDialog = null
                if (operationInProgress) return@ConfirmDestructiveDialog
                operationInProgress = true
                scope.launch {
                    try {
                        repository.removeFamilyMember(activeFamily.familyId, targetUid)
                        snackbarHostState.showSnackbar(context.getString(R.string.fam_removed_toast))
                        loadFamily(activeFamily.familyId)
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_remove_error))
                    } finally {
                        operationInProgress = false
                    }
                }
            },
            onDismiss = { showRemoveDialog = null }
        )
    }

    if (showTransferDialog && activeFamily != null) {
        val targets = FamilySuccessionPolicy.transferableTargets(activeFamily, members, currentUserId)
        AlertDialog(
            onDismissRequest = { if (!operationInProgress) showTransferDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.fam_transfer_title), fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.fam_transfer_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (targets.isEmpty()) {
                        Text(stringResource(R.string.fam_transfer_empty))
                    } else {
                        var expanded by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = !expanded }
                        ) {
                            OutlinedTextField(
                                value = if (transferTarget.isBlank()) "" else {
                                    com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                        candidateName = memberNames[transferTarget],
                                        knownUid = transferTarget
                                    )
                                },
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.fam_transfer_new_owner)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                            )
                            ExposedDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }
                            ) {
                                targets.forEach { candidate ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                                    candidateName = memberNames[candidate.uid],
                                                    knownUid = candidate.uid
                                                )
                                            )
                                        },
                                        onClick = {
                                            transferTarget = candidate.uid
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = transferTarget.isNotBlank() && !operationInProgress,
                    onClick = {
                        operationInProgress = true
                        scope.launch {
                            try {
                                repository.transferFamilyOwnership(activeFamily.familyId, transferTarget)
                                snackbarHostState.showSnackbar(context.getString(R.string.fam_transfer_toast))
                                showTransferDialog = false
                                transferTarget = ""
                                loadFamily(activeFamily.familyId)
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_transfer_error))
                            } finally {
                                operationInProgress = false
                            }
                        }
                    }
                ) { ActionButtonLabel(stringResource(R.string.fam_transfer_btn_upper), Icons.Default.SwapHoriz) }
            },
            dismissButton = {
                TextButton(enabled = !operationInProgress, onClick = { showTransferDialog = false }) {
                    ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close)
                }
            }
        )
    }

    if (showDeleteFamilyDialog && activeFamily != null) {
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.fam_delete_title),
            itemDescription = activeFamily.name,
            message = stringResource(R.string.fam_delete_msg),
            consequences = stringResource(R.string.fam_delete_consequences),
            confirmLabel = stringResource(R.string.action_confirm_upper),
            requireSecondConfirmation = true,
            helpTopic = HelpTopic.FAMILY_LEAVE_ACTION,
            onConfirm = {
                showDeleteFamilyDialog = false
                if (operationInProgress) return@ConfirmDestructiveDialog
                operationInProgress = true
                scope.launch {
                    try {
                        repository.deleteFamily(activeFamily.familyId)
                        snackbarHostState.showSnackbar(context.getString(R.string.fam_deactivated_toast))
                        loadFamily()
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_delete_error))
                    } finally {
                        operationInProgress = false
                    }
                }
            },
            onDismiss = { showDeleteFamilyDialog = false }
        )
    }

    if (showLeaveFamilyDialog && activeFamily != null) {
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.fam_leave_title),
            itemDescription = activeFamily.name,
            message = stringResource(R.string.fam_leave_msg),
            consequences = stringResource(R.string.fam_leave_consequences),
            confirmLabel = stringResource(R.string.action_confirm_upper),
            helpTopic = HelpTopic.FAMILY_LEAVE_ACTION,
            onConfirm = {
                showLeaveFamilyDialog = false
                if (operationInProgress) return@ConfirmDestructiveDialog
                operationInProgress = true
                scope.launch {
                    try {
                        repository.leaveFamily(activeFamily.familyId)
                        snackbarHostState.showSnackbar(context.getString(R.string.fam_left_toast))
                        loadFamily()
                    } catch (e: FamilySoleOwnerException) {
                        showSoleOwnerDialog = true
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_leave_error))
                    } finally {
                        operationInProgress = false
                    }
                }
            },
            onDismiss = { showLeaveFamilyDialog = false }
        )
    }

    if (showSoleOwnerDialog && activeFamily != null) {
        AlertDialog(
            onDismissRequest = { if (!operationInProgress) showSoleOwnerDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.fam_sole_owner_title), fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    stringResource(R.string.fam_sole_owner_body),
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    enabled = !operationInProgress,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    onClick = {
                        operationInProgress = true
                        scope.launch {
                            try {
                                repository.deleteFamily(activeFamily.familyId)
                                snackbarHostState.showSnackbar(context.getString(R.string.fam_deactivated_toast))
                                showSoleOwnerDialog = false
                                loadFamily()
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_deactivate_error))
                            } finally {
                                operationInProgress = false
                            }
                        }
                    }
                ) { ActionButtonLabel(stringResource(R.string.fam_delete_btn_upper), Icons.Default.DeleteForever) }
            },
            dismissButton = {
                TextButton(enabled = !operationInProgress, onClick = { showSoleOwnerDialog = false }) {
                    ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close)
                }
            }
        )
    }

    AppBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onOpenDrawer() }) {
                            Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.tr_list_menu_desc))
                        }
                    },
                    title = { Text(stringResource(R.string.fam_title), fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(onClick = { SoundManager.playClick(context); showCreateDialog = true }) {
                            Icon(Icons.Default.GroupAdd, contentDescription = stringResource(R.string.fam_create_desc))
                        }
                        IconButton(onClick = { SoundManager.playClick(context); onJoinFamily() }) {
                            Icon(Icons.Default.QrCode, contentDescription = stringResource(R.string.fam_join_code_desc))
                        }
                        ContextualHelpIcon(topic = HelpTopic.FAMILY_GOVERNANCE)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = Color.Transparent
        ) { padding ->
            when {
                isLoading -> {
                    Box(
                        Modifier.fillMaxSize().padding(padding),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator() }
                }

                activeFamily == null -> {
                    Box(
                        Modifier.fillMaxSize().padding(padding).padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.widthIn(max = 460.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                modifier = Modifier.size(84.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Groups,
                                        contentDescription = null,
                                        modifier = Modifier.size(44.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                stringResource(R.string.fam_empty_title),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                stringResource(R.string.fam_empty_sub),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (pendingInvitePayload.isNotBlank()) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(stringResource(R.string.fam_invite_detected), fontWeight = FontWeight.Bold)
                                        Text(
                                            stringResource(R.string.fam_invite_pending_sub),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Button(
                                            onClick = { onJoinWithPending(pendingInvitePayload) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            ActionButtonLabel(stringResource(R.string.fam_review_invite_btn), Icons.Default.MarkEmailRead)
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { SoundManager.playClick(context); showCreateDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(52.dp)
                            ) {
                                Icon(Icons.Default.GroupAdd, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.fam_create_cta_upper), fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { SoundManager.playClick(context); onJoinFamily() },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(52.dp)
                            ) {
                                Icon(Icons.Default.VpnKey, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.fam_join_cta_upper), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                else -> {
                    val f = activeFamily
                    val cap = capacity!!

                    @Composable
                    fun FamilySelectorStrip() {
                        if (userFamilies.size > 1) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                items(userFamilies, key = { it.familyId }) { famOption ->
                                    FilterChip(
                                        selected = famOption.familyId == f.familyId,
                                        onClick = {
                                            SoundManager.playClick(context)
                                            scope.launch {
                                                runCatching { repository.setActiveFamily(famOption.familyId) }
                                                loadFamily(famOption.familyId)
                                            }
                                        },
                                        label = { Text(famOption.name, fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = {
                                            FamilyAvatar(
                                                family = famOption,
                                                size = 20.dp,
                                                shape = CircleShape
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    @Composable
                    fun MembersHeaderItem() {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                stringResource(R.string.fam_current_members),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            com.feliz.medfamilia.ui.components.CircularCounterBadge(
                                count = members.size,
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.STANDARD,
                                showZero = true
                            )
                            Text(
                                "/ ${cap.maxMembers}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    @Composable
                    fun MemberCardItem(member: FamilyMember) {
                        val memberCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(f, member)
                        val memberIsDesignatedAdmin = FamilyPermissionsPolicy.isDesignatedAdmin(f, member)
                        val roleLabel = when {
                            memberCtx.isPrimaryAdmin -> stringResource(R.string.fam_role_primary_admin)
                            memberIsDesignatedAdmin -> stringResource(R.string.fam_role_designated_admin)
                            else -> memberCtx.profile.label
                        }
                        val roleColor = when {
                            memberCtx.isSuspended -> MaterialTheme.colorScheme.error
                            memberCtx.isPrimaryAdmin -> MaterialTheme.colorScheme.primary
                            memberIsDesignatedAdmin -> MaterialTheme.colorScheme.tertiary
                            memberCtx.effectiveRole == FamilyGovernancePolicy.ROLE_MEMBER_READONLY -> MaterialTheme.colorScheme.outline
                            else -> MaterialTheme.colorScheme.secondary
                        }
                        val memberIsOwner = FamilySuccessionPolicy.isOwner(f, member.uid)
                        val memberIsCreator = FamilySuccessionPolicy.isCreator(f, member.uid)
                        val canRemove = FamilySuccessionPolicy.canRemoveMember(f, currentUserId, actorMember, member)
                        val canEditPerms = FamilyPermissionsPolicy.canManageMemberPermissions(f, actorMember, member, currentUserId)
                        val canDesignateThis = !memberIsDesignatedAdmin &&
                            FamilyPermissionsPolicy.canDesignateAdmin(f, actorMember, member, currentUserId)
                        val canRevokeThis = memberIsDesignatedAdmin &&
                            FamilyPermissionsPolicy.canRevokeAdmin(f, actorMember, member, currentUserId)
                        val canChangeRole = FamilyGovernancePolicy.canChangeMemberRole(
                            f, actorMember, currentUserId, member,
                            if (member.role == FamilyGovernancePolicy.ROLE_ADMIN) FamilyGovernancePolicy.ROLE_MEMBER_CAREGIVER else FamilyGovernancePolicy.ROLE_ADMIN
                        ) || FamilyGovernancePolicy.canChangeMemberRole(
                            f, actorMember, currentUserId, member, FamilyGovernancePolicy.ROLE_MEMBER_READONLY
                        )
                        val canTransfer = isOwner && member.uid != currentUserId
                        val profileView = memberProfiles[member.uid]

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (profileView != null) selectedProfile = profileView },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (profileView != null && profileView.isPublic && profileView.userForAvatar != null) {
                                        UserAvatar(
                                            user = profileView.userForAvatar,
                                            fallbackUid = member.uid,
                                            fallbackName = memberNames[member.uid] ?: member.name,
                                            size = 44.dp
                                        )
                                    } else {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.Lock, contentDescription = stringResource(R.string.profile_visibility_private), modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            memberNames[member.uid] ?: stringResource(R.string.fam_member_short_fallback),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (profileView != null && profileView.isPublic && profileView.username.isNotBlank()) {
                                            Text(
                                                "@${profileView.username}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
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
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = roleColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            roleLabel,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = roleColor,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    if (memberIsOwner) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                stringResource(R.string.fam_badge_owner),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    if (memberIsCreator) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                stringResource(R.string.fam_badge_creator),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    if (memberCtx.isSuspended) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.errorContainer
                                        ) {
                                            Text(
                                                stringResource(R.string.fperm_suspended_badge),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                                Text(
                                    stringResource(
                                        R.string.fperm_active_perms_count,
                                        memberCtx.permissions.countEnabled(),
                                        memberCtx.permissions.totalCount()
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val hasRowActions = canEditPerms || canChangeRole || canTransfer || canRemove || canDesignateThis || canRevokeThis
                                if (hasRowActions) {
                                    HorizontalDivider(color = com.feliz.medfamilia.ui.theme.MedTheme.colors.subtleDivider)
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        itemVerticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (canEditPerms) {
                                            IconButton(onClick = { onOpenPermissionsAdmin(f.familyId, member.uid) }) {
                                                Icon(
                                                    Icons.Default.AdminPanelSettings,
                                                    contentDescription = stringResource(R.string.fperm_tab_perms),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        if (canChangeRole) {
                                            IconButton(onClick = { roleEditTarget = member }) {
                                                Icon(
                                                    Icons.Default.ManageAccounts,
                                                    contentDescription = stringResource(R.string.fam_action_change_role),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        if (canTransfer) {
                                            IconButton(onClick = {
                                                transferTarget = member.uid
                                                showTransferDialog = true
                                            }) {
                                                Icon(
                                                    Icons.Default.SwapHoriz,
                                                    contentDescription = stringResource(R.string.fam_transfer_title),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        if (canRemove) {
                                            IconButton(onClick = { showRemoveDialog = member.uid }) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = stringResource(R.string.fam_remove_btn),
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                        if (canDesignateThis) {
                                            OutlinedButton(
                                                onClick = { adminToggleTarget = member to false },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.heightIn(min = 40.dp)
                                            ) {
                                                Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    stringResource(R.string.fam_action_designate_admin),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        } else if (canRevokeThis) {
                                            TextButton(
                                                onClick = { adminToggleTarget = member to true },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier.heightIn(min = 40.dp)
                                            ) {
                                                Icon(Icons.Default.PersonRemove, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    stringResource(R.string.fam_action_revoke_admin_upper),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error,
                                                    maxLines = 2,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize().padding(padding)
                    ) {
                        val isWide = maxWidth >= 760.dp

                        if (isWide) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FamilySelectorStrip()
                                Row(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    LazyColumn(
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        item {
                                            FamilyIdentityAndCapacityCard(
                                                family = f,
                                                capacity = cap,
                                                ownerName = ownerName,
                                                currentUserRole = currentUserRole,
                                                isAdmin = canManageSettings,
                                                isOwner = isOwner,
                                                canEditIdentity = canEditIdentity,
                                                onCopyPublicId = { copyToClipboard("family_id", f.publicId, context.getString(R.string.fam_id_copied)) },
                                                onAvatarClick = { SoundManager.playClick(context); showFamilyAvatarZoom = true },
                                                onEditFamily = if (canEditIdentity) { { editFamilyError = null; showEditFamilyDialog = true } } else null,
                                                onOpenSettings = { showSettingsDialog = true },
                                                onOpenChat = { onOpenChat(f.familyId) },
                                                onTransferOwnership = { transferTarget = ""; showTransferDialog = true },
                                                onDeleteFamily = { showDeleteFamilyDialog = true },
                                                onLeaveFamily = { showLeaveFamilyDialog = true }
                                            )
                                        }
                                        if (canOpenPermAdminPanel) {
                                            item {
                                                Card(
                                                    shape = RoundedCornerShape(18.dp),
                                                    colors = CardDefaults.cardColors(
    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                            Text(stringResource(R.string.fperm_screen_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                        }
                                                        Text(
                                                            stringResource(R.string.fam_admin_panel_desc),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        Button(
                                                            onClick = { SoundManager.playClick(context); onOpenPermissionsAdmin(f.familyId, "") },
                                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                                            shape = RoundedCornerShape(12.dp)
                                                        ) {
                                                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                                                            Spacer(Modifier.width(8.dp))
                                                            Text(
                                                                stringResource(R.string.fam_admin_panel_cta),
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 2,
                                                                textAlign = TextAlign.Center
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (canManageInvites) {
                                            item {
                                                FamilyInviteAdminCard(
                                                    family = f,
                                                    isFull = cap.isFull,
                                                    operationInProgress = operationInProgress,
                                                    onCopyCode = {
                                                        copyToClipboard(
                                                            "invite_code",
                                                            FamilyGovernancePolicy.formatInviteCode(f.inviteCode),
                                                            context.getString(R.string.fam_code_copied)
                                                        )
                                                    },
                                                    onCopyLink = {
                                                        copyToClipboard("invite_link", f.inviteLink, context.getString(R.string.fam_link_copied))
                                                    },
                                                    onShareInvite = { shareInvite(f) },
                                                    onRegenerateQuick = { triggerQuickRegenerate(f.familyId) },
                                                    onOpenCustomInvite = { showCustomInviteDialog = true },
                                                    onRevokeActive = { showRevokeAllConfirm = true }
                                                )
                                            }
                                        }
                                    }

                                    LazyColumn(
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        item { MembersHeaderItem() }
                                        items(members, key = { it.uid }) { member ->
                                            MemberCardItem(member)
                                        }
                                        if (canManageInvites) {
                                            item {
                                                PendingInvitationsAndRequestsSection(
                                                    invitations = invitations,
                                                    joinRequests = joinRequests,
                                                    isFull = cap.isFull,
                                                    operationInProgress = operationInProgress,
                                                    onRevokeInvite = { invId ->
                                                        if (!operationInProgress && !isRevokingInvite) {
                                                            inviteIdToRevoke = invId
                                                        }
                                                    },
                                                    onReviewRequest = { reqId, approve ->
                                                        operationInProgress = true
                                                        scope.launch {
                                                            try {
                                                                repository.reviewJoinRequest(f.familyId, reqId, approve)
                                                                snackbarHostState.showSnackbar(context.getString(if (approve) R.string.fam_req_approved_toast else R.string.fam_req_rejected_toast))
                                                                loadFamily(f.familyId)
                                                            } catch (e: Exception) {
                                                                snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_req_error))
                                                            } finally {
                                                                operationInProgress = false
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                if (userFamilies.size > 1) {
                                    item { FamilySelectorStrip() }
                                }
                                item {
                                    FamilyIdentityAndCapacityCard(
                                        family = f,
                                        capacity = cap,
                                        ownerName = ownerName,
                                        currentUserRole = currentUserRole,
                                        isAdmin = canManageSettings,
                                        isOwner = isOwner,
                                        canEditIdentity = canEditIdentity,
                                        onCopyPublicId = { copyToClipboard("family_id", f.publicId, context.getString(R.string.fam_id_copied)) },
                                        onAvatarClick = { SoundManager.playClick(context); showFamilyAvatarZoom = true },
                                        onEditFamily = if (canEditIdentity) { { editFamilyError = null; showEditFamilyDialog = true } } else null,
                                        onOpenSettings = { showSettingsDialog = true },
                                        onOpenChat = { onOpenChat(f.familyId) },
                                        onTransferOwnership = { transferTarget = ""; showTransferDialog = true },
                                        onDeleteFamily = { showDeleteFamilyDialog = true },
                                        onLeaveFamily = { showLeaveFamilyDialog = true }
                                    )
                                }
                                if (canOpenPermAdminPanel) {
                                    item {
                                        Card(
                                            shape = RoundedCornerShape(18.dp),
                                            colors = CardDefaults.cardColors(
    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                    Text(stringResource(R.string.fperm_screen_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                }
                                                Text(
                                                    stringResource(R.string.fam_admin_panel_desc),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Button(
                                                    onClick = { SoundManager.playClick(context); onOpenPermissionsAdmin(f.familyId, "") },
                                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                                    shape = RoundedCornerShape(12.dp)
                                                ) {
                                                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        stringResource(R.string.fam_admin_panel_cta),
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 2,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (canManageInvites) {
                                    item {
                                        FamilyInviteAdminCard(
                                            family = f,
                                            isFull = cap.isFull,
                                            operationInProgress = operationInProgress,
                                            onCopyCode = {
                                                copyToClipboard(
                                                    "invite_code",
                                                    FamilyGovernancePolicy.formatInviteCode(f.inviteCode),
                                                    context.getString(R.string.fam_code_copied)
                                                )
                                            },
                                            onCopyLink = {
                                                copyToClipboard("invite_link", f.inviteLink, context.getString(R.string.fam_link_copied))
                                            },
                                            onShareInvite = { shareInvite(f) },
                                            onRegenerateQuick = {
                                                operationInProgress = true
                                                scope.launch {
                                                    try {
                                                        val inv = repository.createOrRegenerateFamilyInvitation(
                                                            familyId = f.familyId,
                                                            expiryDays = 30,
                                                            maxUses = 0,
                                                            revokePreviousActive = true
                                                        )
                                                        snackbarHostState.showSnackbar(context.getString(R.string.fam_regen_toast, FamilyGovernancePolicy.formatInviteCode(inv.code)))
                                                        loadFamily(f.familyId)
                                                    } catch (e: Exception) {
                                                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_regen_error))
                                                    } finally {
                                                        operationInProgress = false
                                                    }
                                                }
                                            },
                                            onOpenCustomInvite = { showCustomInviteDialog = true },
                                            onRevokeActive = { showRevokeAllConfirm = true }
                                        )
                                    }
                                    item {
                                        PendingInvitationsAndRequestsSection(
                                            invitations = invitations,
                                            joinRequests = joinRequests,
                                            isFull = cap.isFull,
                                            operationInProgress = operationInProgress,
                                            onRevokeInvite = { invId ->
                                                if (!operationInProgress && !isRevokingInvite) {
                                                    inviteIdToRevoke = invId
                                                }
                                            },
                                            onReviewRequest = { reqId, approve ->
                                                operationInProgress = true
                                                scope.launch {
                                                    try {
                                                        repository.reviewJoinRequest(f.familyId, reqId, approve)
                                                        snackbarHostState.showSnackbar(context.getString(if (approve) R.string.fam_req_approved_toast else R.string.fam_req_rejected_toast))
                                                        loadFamily(f.familyId)
                                                    } catch (e: Exception) {
                                                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.fam_req_error))
                                                    } finally {
                                                        operationInProgress = false
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                                item { MembersHeaderItem() }
                                items(members, key = { it.uid }) { member ->
                                    MemberCardItem(member)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
