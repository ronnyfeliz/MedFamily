package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyCapacityStatus
import com.feliz.medfamilia.data.model.FamilyInvitation
import com.feliz.medfamilia.data.model.FamilyJoinRequest
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.ui.components.CircularCounterBadge
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.ContextualHelpSize
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.FamilyGovernancePolicy
import com.feliz.medfamilia.util.FamilyPermissionsPolicy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CreateFamilyDialog(
    isCreating: Boolean,
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, maxMembers: Int, requireApproval: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var maxMembers by remember { mutableIntStateOf(FamilyGovernancePolicy.DEFAULT_MAX_MEMBERS) }
    var requireApproval by remember { mutableStateOf(false) }
    var touchedName by remember { mutableStateOf(false) }

    val nameError = if (touchedName) FamilyGovernancePolicy.validateFamilyName(name) else null
    val descError = FamilyGovernancePolicy.validateFamilyDescription(description)
    val canSubmit = FamilyGovernancePolicy.validateFamilyName(name) == null &&
        descError == null &&
        FamilyGovernancePolicy.validateMaxMembers(maxMembers, 1) == null &&
        !isCreating

    AlertDialog(
        onDismissRequest = { if (!isCreating) onDismiss() },
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Default.GroupAdd,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                Column {
                    Text(stringResource(R.string.fg_create_title), fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.fg_create_sub),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        if (it.length <= FamilyGovernancePolicy.FAMILY_NAME_MAX) {
                            name = it
                            touchedName = true
                        }
                    },
                    label = { Text(stringResource(R.string.fg_name_label)) },
                    placeholder = { Text(stringResource(R.string.fg_name_ph)) },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                nameError ?: stringResource(R.string.fg_name_support, FamilyGovernancePolicy.FAMILY_NAME_MIN, FamilyGovernancePolicy.FAMILY_NAME_MAX),
                                color = if (nameError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${name.trim().length}/${FamilyGovernancePolicy.FAMILY_NAME_MAX}")
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = {
                        if (it.length <= FamilyGovernancePolicy.FAMILY_DESCRIPTION_MAX) {
                            description = it
                        }
                    },
                    label = { Text(stringResource(R.string.fg_desc_label)) },
                    placeholder = {
                        Text(stringResource(R.string.fg_desc_ph))
                    },
                    minLines = 2,
                    maxLines = 4,
                    isError = descError != null,
                    supportingText = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                descError ?: stringResource(R.string.fg_optional),
                                color = if (descError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text("${description.trim().length}/${FamilyGovernancePolicy.FAMILY_DESCRIPTION_MAX}")
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.fg_max_cap_label),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    pluralStringResource(R.plurals.fg_max_members_chip, maxMembers, maxMembers),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Slider(
                            value = maxMembers.toFloat(),
                            onValueChange = { maxMembers = it.roundToInt().coerceIn(FamilyGovernancePolicy.MIN_MEMBERS_LIMIT, FamilyGovernancePolicy.MAX_MEMBERS_LIMIT) },
                            valueRange = FamilyGovernancePolicy.MIN_MEMBERS_LIMIT.toFloat()..FamilyGovernancePolicy.MAX_MEMBERS_LIMIT.toFloat()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.fg_req_approval_title),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.fg_req_approval_sub),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = requireApproval,
                                onCheckedChange = { requireApproval = it }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    touchedName = true
                    if (canSubmit) {
                        onCreate(name.trim(), description.trim(), maxMembers, requireApproval)
                    }
                },
                enabled = !isCreating && name.isNotBlank(),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isCreating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.fg_create_btn_upper), fontWeight = FontWeight.Bold)
                } else {
                    ActionButtonLabel(stringResource(R.string.fg_create_btn_upper), Icons.Default.GroupAdd, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isCreating
            ) {
                ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyIdentityAndCapacityCard(
    family: Family,
    capacity: FamilyCapacityStatus,
    ownerName: String,
    currentUserRole: String,
    isAdmin: Boolean,
    isOwner: Boolean,
    canEditIdentity: Boolean = isAdmin,
    onCopyPublicId: () -> Unit,
    onAvatarClick: (() -> Unit)? = null,
    onEditFamily: (() -> Unit)? = null,
    onOpenSettings: () -> Unit,
    onOpenChat: () -> Unit,
    onTransferOwnership: () -> Unit,
    onDeleteFamily: () -> Unit,
    onLeaveFamily: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    val capacityColor = when {
        capacity.isFull -> MaterialTheme.colorScheme.error
        capacity.occupancyFraction >= 0.8f -> MedTheme.colors.warning
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FamilyAvatar(
                        family = family,
                        size = 56.dp,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = if (onAvatarClick != null) {
                            Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onAvatarClick() }
                        } else {
                            Modifier
                        }
                    )
                    Text(
                        text = family.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (canEditIdentity && onEditFamily != null) {
                        FilledTonalIconButton(
                            onClick = onEditFamily,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.fam_edit_title),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isAdmin) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Text(
                            text = FamilyGovernancePolicy.roleDisplayLabel(currentUserRole),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isAdmin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (isOwner) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.fg_badge_owner),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (family.description.isNotBlank()) {
                Text(
                    text = family.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // ID único público de familia (separado del código de invitación e ID interno).
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.fg_unique_id_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = family.publicId.ifBlank { stringResource(R.string.fg_assigning) },
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.fg_current_owner_fmt, ownerName),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (family.publicId.isNotBlank()) {
                        IconButton(onClick = onCopyPublicId) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = stringResource(R.string.fg_copy_id_cd),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Indicador visual de capacidad máxima e integrantes disponibles
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = capacityColor.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, capacityColor.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.fg_group_cap_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = capacityColor,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${capacity.activeMembers} / ${capacity.maxMembers}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = capacityColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    LinearProgressIndicator(
                        progress = { capacity.occupancyFraction },
                        color = capacityColor,
                        trackColor = capacityColor.copy(alpha = 0.18f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.fg_cap_max_row),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${capacity.maxMembers}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.fg_cap_current_row),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${capacity.activeMembers}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.fg_cap_avail_row),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${capacity.availableSpaces}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = capacityColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (capacity.isFull) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        FamilyGovernancePolicy.FULL_FAMILY_TITLE,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        FamilyGovernancePolicy.FULL_FAMILY_MESSAGE,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Política de incorporación de tratamientos (independiente por familia)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (family.requireTreatmentShareApproval) R.string.fg_tr_policy_mode_b
                            else R.string.fg_tr_policy_mode_a
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = stringResource(
                            when {
                                family.requireTreatmentShareApproval && family.allowSelfTreatmentShareApproval -> R.string.fg_tr_policy_b_self
                                family.requireTreatmentShareApproval -> R.string.fg_tr_policy_b_std
                                else -> R.string.fg_tr_policy_a_desc
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onOpenChat,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.fg_open_chat_btn), fontWeight = FontWeight.SemiBold)
            }

            if (isAdmin) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackConfigButtons = isOwner && (maxWidth < 340.dp || fontScale >= 1.15f)
                    if (stackConfigButtons) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.fg_settings_btn), maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = onTransferOwnership,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.fg_transfer_btn), maxLines = 1, softWrap = false)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.fg_settings_btn), maxLines = 1, softWrap = false)
                            }
                            if (isOwner) {
                                OutlinedButton(
                                    onClick = onTransferOwnership,
                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.fg_transfer_btn), maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackDestructive = isOwner && (maxWidth < 360.dp || fontScale >= 1.15f)
                if (stackDestructive) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        TextButton(
                            onClick = onLeaveFamily,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(MedIcons.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.fg_leave_btn), style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                        }
                        TextButton(
                            onClick = onDeleteFamily,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.fg_delete_btn), style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isOwner) Arrangement.SpaceBetween else Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onLeaveFamily,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Icon(MedIcons.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.fg_leave_btn), style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                        }
                        if (isOwner) {
                            TextButton(
                                onClick = onDeleteFamily,
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.fg_delete_btn), style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }

            Text(
                stringResource(R.string.fg_creator_protected_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun FamilyInviteAdminCard(
    family: Family,
    isFull: Boolean,
    operationInProgress: Boolean,
    onCopyCode: () -> Unit,
    onCopyLink: () -> Unit,
    onShareInvite: () -> Unit,
    onRegenerateQuick: () -> Unit,
    onOpenCustomInvite: () -> Unit,
    onRevokeActive: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    val isRevoked = family.inviteRevoked || family.inviteCode.isBlank()
    val formattedCode = if (isRevoked) stringResource(R.string.fg_inv_revoked_code) else FamilyGovernancePolicy.formatInviteCode(family.inviteCode)
    val isExpired = family.inviteExpiresAt != null && family.inviteExpiresAt > 0L && System.currentTimeMillis() > family.inviteExpiresAt
    val expiryText = family.inviteExpiresAt?.takeIf { it > 0L }?.let { ts ->
        SimpleDateFormat("dd/MM/yyyy HH:mm", AppLocaleManager.activeLocale()).format(Date(ts))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.VpnKey, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(R.string.fg_inv_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ContextualHelpIcon(
                        topic = HelpTopic.FAMILY_GOVERNANCE,
                        size = ContextualHelpSize.INLINE
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when {
                        isRevoked -> MaterialTheme.colorScheme.errorContainer
                        isExpired -> MedTheme.colors.warningContainer
                        else -> MedTheme.colors.successContainer
                    }
                ) {
                    Text(
                        text = stringResource(
                            when {
                                isRevoked -> R.string.fg_inv_status_revoked
                                isExpired -> R.string.fg_inv_status_expired
                                else -> R.string.fg_inv_status_active
                            }
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isRevoked -> MaterialTheme.colorScheme.onErrorContainer
                            isExpired -> MedTheme.colors.onWarningContainer
                            else -> MedTheme.colors.onSuccessContainer
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Código de invitación destacado
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isRevoked) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    val stackCodeAction = maxWidth < 380.dp || fontScale >= 1.15f
                    val codeStyle = if (maxWidth < 240.dp || fontScale >= 1.25f) {
                        MaterialTheme.typography.titleMedium
                    } else {
                        MaterialTheme.typography.titleLarge
                    }
                    if (stackCodeAction) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    stringResource(R.string.fg_inv_code_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formattedCode,
                                    style = codeStyle,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isRevoked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (expiryText != null && !isRevoked) {
                                    Text(
                                        stringResource(R.string.fg_inv_expires_fmt, expiryText),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = onCopyCode,
                                enabled = !isRevoked && !operationInProgress,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.fg_copy_code_btn), maxLines = 1, softWrap = false)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    stringResource(R.string.fg_inv_code_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formattedCode,
                                    style = codeStyle,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isRevoked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (expiryText != null && !isRevoked) {
                                    Text(
                                        stringResource(R.string.fg_inv_expires_fmt, expiryText),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = onCopyCode,
                                enabled = !isRevoked && !operationInProgress,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.fg_copy_code_btn), maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }

            if (family.inviteLink.isNotBlank() && !isRevoked) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.fg_inv_link_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = family.inviteLink,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val stackLinkButtons = maxWidth < 320.dp || fontScale >= 1.15f
                            if (stackLinkButtons) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onCopyLink,
                                        enabled = !operationInProgress,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.fg_copy_link_btn), maxLines = 1, softWrap = false)
                                    }
                                    Button(
                                        onClick = onShareInvite,
                                        enabled = !operationInProgress && !isFull,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.shist_share_btn), maxLines = 1, softWrap = false)
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onCopyLink,
                                        enabled = !operationInProgress,
                                        modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.fg_copy_link_btn), maxLines = 1, softWrap = false)
                                    }
                                    Button(
                                        onClick = onShareInvite,
                                        enabled = !operationInProgress && !isFull,
                                        modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.shist_share_btn), maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isFull) {
                Text(
                    stringResource(R.string.fg_inv_full_warn),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackInviteActions = maxWidth < 340.dp || fontScale >= 1.15f
                if (stackInviteActions) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRegenerateQuick,
                            enabled = !operationInProgress,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.fg_inv_regen_btn), maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onOpenCustomInvite,
                            enabled = !operationInProgress,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.fg_inv_new_btn), maxLines = 1, softWrap = false)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRegenerateQuick,
                            enabled = !operationInProgress,
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.fg_inv_regen_btn), maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onOpenCustomInvite,
                            enabled = !operationInProgress,
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.fg_inv_new_btn), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            if (!isRevoked) {
                TextButton(
                    onClick = onRevokeActive,
                    enabled = !operationInProgress,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.fg_inv_revoke_all_btn), maxLines = 2, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PendingInvitationsAndRequestsSection(
    invitations: List<FamilyInvitation>,
    joinRequests: List<FamilyJoinRequest>,
    isFull: Boolean,
    operationInProgress: Boolean,
    onRevokeInvite: (String) -> Unit,
    onReviewRequest: (requestId: String, approve: Boolean) -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", AppLocaleManager.activeLocale()) }
    val fontScale = LocalDensity.current.fontScale

    if (joinRequests.isNotEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LabelWithCounterBadge(
                    label = stringResource(R.string.fg_req_pending_title),
                    count = joinRequests.size,
                    tone = CounterBadgeTone.WARNING,
                    size = CounterBadgeSize.STANDARD,
                    textStyle = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    fillTextWeight = true,
                    modifier = Modifier.fillMaxWidth()
                )
                joinRequests.forEach { req ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(req.userName, fontWeight = FontWeight.SemiBold)
                            if (req.userEmail.isNotBlank()) {
                                Text(
                                    req.userEmail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                stringResource(R.string.fg_req_requested_fmt, dateFmt.format(Date(req.createdAt))),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onReviewRequest(req.requestId, true) },
                                    enabled = !operationInProgress && !isFull,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    ActionButtonLabel(stringResource(if (isFull) R.string.fg_family_full_btn else R.string.fg_approve_btn), Icons.Default.Check)
                                }
                                OutlinedButton(
                                    onClick = { onReviewRequest(req.requestId, false) },
                                    enabled = !operationInProgress,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    ActionButtonLabel(stringResource(R.string.fg_reject_btn), Icons.Default.Block)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val activeCount = invitations.count { it.status == "ACTIVE" }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    stringResource(R.string.fg_inv_issued_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f, fill = false)
                )
                CircularCounterBadge(
                    count = activeCount,
                    tone = CounterBadgeTone.CHAT,
                    size = CounterBadgeSize.COMPACT,
                    showZero = true
                )
                Text(
                    "/",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CircularCounterBadge(
                    count = invitations.size,
                    tone = CounterBadgeTone.NEUTRAL,
                    size = CounterBadgeSize.COMPACT,
                    showZero = true
                )
            }
            Text(
                stringResource(R.string.fg_inv_issued_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (invitations.isEmpty()) {
                Text(
                    stringResource(R.string.fg_inv_issued_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    invitations.take(10).forEach { inv ->
                        val statusLabel = stringResource(
                            when (inv.status) {
                                "ACTIVE" -> R.string.fg_inv_row_active
                                "USED" -> R.string.fg_inv_row_used
                                "EXPIRED" -> R.string.fg_inv_row_expired
                                else -> R.string.fg_inv_row_revoked
                            }
                        )
                        val badgeColor = when (inv.status) {
                            "ACTIVE" -> MedTheme.colors.success
                            "USED" -> MaterialTheme.colorScheme.primary
                            "EXPIRED" -> MedTheme.colors.warning
                            else -> MaterialTheme.colorScheme.error
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                val stackRevoke = inv.status == "ACTIVE" && (maxWidth < 420.dp || fontScale >= 1.15f)
                                val infoContent: @Composable () -> Unit = {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            itemVerticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                FamilyGovernancePolicy.formatInviteCode(inv.code),
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = badgeColor.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    statusLabel,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = badgeColor,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                        Text(
                                            stringResource(
                                                R.string.fg_inv_by_uses_fmt,
                                                inv.createdByName.ifBlank { stringResource(R.string.chat_role_admin) },
                                                inv.usedCount,
                                                if (inv.maxUses > 0) "/${inv.maxUses}" else stringResource(R.string.fg_inv_multiple)
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (inv.expiresAt != null && inv.expiresAt > 0L) {
                                            Text(
                                                stringResource(R.string.fg_inv_expires_fmt, dateFmt.format(Date(inv.expiresAt))),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (stackRevoke) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        infoContent()
                                        HorizontalDivider(color = MedTheme.colors.subtleDivider)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(
                                                onClick = { onRevokeInvite(inv.inviteId) },
                                                enabled = !operationInProgress,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier.heightIn(min = 38.dp),
                                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                            ) {
                                                ActionButtonLabel(stringResource(R.string.fg_inv_revoke_btn), Icons.Default.LinkOff, iconSize = 16.dp, style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) { infoContent() }
                                        if (inv.status == "ACTIVE") {
                                            TextButton(
                                                onClick = { onRevokeInvite(inv.inviteId) },
                                                enabled = !operationInProgress,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier.heightIn(min = 38.dp),
                                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                            ) {
                                                ActionButtonLabel(stringResource(R.string.fg_inv_revoke_btn), Icons.Default.LinkOff, iconSize = 16.dp, style = MaterialTheme.typography.labelMedium)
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
    }
}

@Composable
fun FamilySettingsDialog(
    family: Family,
    activeMembersCount: Int,
    saving: Boolean,
    actorIsPrimaryAdmin: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        description: String,
        maxMembers: Int,
        requireApproval: Boolean,
        requireTreatmentShareApproval: Boolean,
        allowSelfTreatmentShareApproval: Boolean
    ) -> Unit
) {
    var name by remember { mutableStateOf(family.name) }
    var description by remember { mutableStateOf(family.description) }
    val minAllowed = maxOf(FamilyGovernancePolicy.MIN_MEMBERS_LIMIT, activeMembersCount)
    var maxMembers by remember {
        mutableIntStateOf(
            FamilyGovernancePolicy.effectiveMaxMembers(family).coerceIn(minAllowed, FamilyGovernancePolicy.MAX_MEMBERS_LIMIT)
        )
    }
    var requireApproval by remember { mutableStateOf(family.requireJoinApproval) }
    var requireTreatmentShareApproval by remember { mutableStateOf(family.requireTreatmentShareApproval) }
    var allowSelfTreatmentShareApproval by remember { mutableStateOf(family.allowSelfTreatmentShareApproval) }

    val nameError = FamilyGovernancePolicy.validateFamilyName(name)
    val descError = FamilyGovernancePolicy.validateFamilyDescription(description)
    val capError = FamilyGovernancePolicy.validateMaxMembers(maxMembers, activeMembersCount)

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.fg_set_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= FamilyGovernancePolicy.FAMILY_NAME_MAX) name = it },
                    label = { Text(stringResource(R.string.fg_set_name_label)) },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = {
                        Text(nameError ?: "${name.trim().length}/${FamilyGovernancePolicy.FAMILY_NAME_MAX}")
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= FamilyGovernancePolicy.FAMILY_DESCRIPTION_MAX) description = it },
                    label = { Text(stringResource(R.string.fg_set_desc_label)) },
                    minLines = 2,
                    maxLines = 4,
                    isError = descError != null,
                    supportingText = {
                        Text(descError ?: "${description.trim().length}/${FamilyGovernancePolicy.FAMILY_DESCRIPTION_MAX}")
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.fg_set_max_label), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { if (maxMembers > minAllowed) maxMembers-- },
                                    enabled = maxMembers > minAllowed && !saving,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.fg_dec_cd))
                                }
                                Text(
                                    "$maxMembers",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                                IconButton(
                                    onClick = { if (maxMembers < FamilyGovernancePolicy.MAX_MEMBERS_LIMIT) maxMembers++ },
                                    enabled = maxMembers < FamilyGovernancePolicy.MAX_MEMBERS_LIMIT && !saving,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.fg_inc_cd))
                                }
                            }
                        }
                        Text(
                            stringResource(R.string.fg_set_active_min_fmt, activeMembersCount, minAllowed),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (capError != null) {
                            Text(capError, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.fg_req_approval_title), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(
                                    stringResource(R.string.fg_set_approval_sub),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = requireApproval, onCheckedChange = { requireApproval = it })
                        }
                        HorizontalDivider()
                        Text(
                            stringResource(R.string.fg_set_tr_policy_hdr),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            stringResource(R.string.fg_set_tr_policy_fam_fmt, family.name),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = !requireTreatmentShareApproval,
                                onClick = { requireTreatmentShareApproval = false }
                            )
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.fg_set_mode_a_title), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    stringResource(R.string.fg_set_mode_a_sub),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = requireTreatmentShareApproval,
                                onClick = { requireTreatmentShareApproval = true }
                            )
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.fg_set_mode_b_title), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    stringResource(R.string.fg_set_mode_b_sub),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (requireTreatmentShareApproval) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.fg_set_self_approve_title),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        stringResource(if (actorIsPrimaryAdmin) R.string.fg_set_self_approve_admin else R.string.fg_set_self_approve_locked),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = allowSelfTreatmentShareApproval,
                                    enabled = actorIsPrimaryAdmin && !saving,
                                    onCheckedChange = { allowSelfTreatmentShareApproval = it }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        name.trim(),
                        description.trim(),
                        maxMembers,
                        requireApproval,
                        requireTreatmentShareApproval,
                        allowSelfTreatmentShareApproval
                    )
                },
                enabled = !saving && nameError == null && descError == null && capError == null
            ) {
                ActionButtonLabel(stringResource(R.string.fg_set_save_upper), Icons.Default.Save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateCustomInviteDialog(
    saving: Boolean,
    onDismiss: () -> Unit,
    onCreate: (expiryDays: Int?, maxUses: Int, revokePrevious: Boolean) -> Unit
) {
    var expiryOption by remember { mutableStateOf(30) } // 1, 7, 30, 0 (ilimitada)
    var singleUse by remember { mutableStateOf(false) }
    var revokePrevious by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.fg_cinv_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.fg_cinv_validity), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                val options = listOf(
                    1 to stringResource(R.string.fg_cinv_24h),
                    7 to stringResource(R.string.fg_cinv_7d),
                    30 to stringResource(R.string.fg_cinv_30d),
                    0 to stringResource(R.string.fg_cinv_unlimited)
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    options.forEach { (days, label) ->
                        FilterChip(
                            selected = expiryOption == days,
                            onClick = { expiryOption = days },
                            modifier = Modifier.heightIn(min = 32.dp),
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 2,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.fg_cinv_single_title), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text(
                            stringResource(R.string.fg_cinv_single_sub),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = singleUse, onCheckedChange = { singleUse = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.fg_cinv_revoke_prev_title), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text(
                            stringResource(R.string.fg_cinv_revoke_prev_sub),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = revokePrevious, onCheckedChange = { revokePrevious = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val days = if (expiryOption == 0) null else expiryOption
                    val uses = if (singleUse) 1 else 0
                    onCreate(days, uses, revokePrevious)
                },
                enabled = !saving
            ) {
                ActionButtonLabel(stringResource(R.string.fg_cinv_generate_upper), Icons.Default.AddLink)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close) }
        }
    )
}

@Composable
fun ChangeMemberRoleDialog(
    member: FamilyMember,
    memberName: String,
    actorIsOwner: Boolean,
    saving: Boolean,
    onDismiss: () -> Unit,
    onConfirmRole: (String) -> Unit,
    canAppointAdmin: Boolean = actorIsOwner,
    canRevokeAdmin: Boolean = actorIsOwner,
    onOpenPermissions: (() -> Unit)? = null
) {
    var selectedRole by remember { mutableStateOf(member.role) }
    val adminLabel = stringResource(R.string.fg_role_admin_desig)
    val caregiverLabel = stringResource(R.string.fg_role_caregiver)
    val readonlyLabel = stringResource(R.string.fg_role_readonly)
    val roles = buildList {
        if (member.role == FamilyGovernancePolicy.ROLE_ADMIN || canAppointAdmin) {
            add(FamilyGovernancePolicy.ROLE_ADMIN to adminLabel)
        }
        if (member.role != FamilyGovernancePolicy.ROLE_ADMIN || canRevokeAdmin) {
            add(FamilyGovernancePolicy.ROLE_MEMBER_CAREGIVER to caregiverLabel)
            add(FamilyGovernancePolicy.ROLE_MEMBER_READONLY to readonlyLabel)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.fg_role_dlg_title_fmt, memberName), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.fg_role_dlg_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                roles.forEach { (roleKey, roleLabel) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedRole == roleKey,
                            onClick = { selectedRole = roleKey }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(roleLabel, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (onOpenPermissions != null) {
                    TextButton(onClick = { onDismiss(); onOpenPermissions() }) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.fg_role_open_perms))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmRole(selectedRole) },
                enabled = !saving && selectedRole != member.role
            ) {
                ActionButtonLabel(stringResource(R.string.fg_role_update_upper), Icons.Default.ManageAccounts)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close) }
        }
    )
}

@Composable
fun DesignateAdminConfirmDialog(
    memberName: String,
    familyName: String,
    isCurrentlyAdmin: Boolean,
    saving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (revokeFallbackProfile: FamilyPermissionProfile) -> Unit
) {
    var fallbackProfile by remember { mutableStateOf(FamilyPermissionProfile.OPERATIONAL) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                stringResource(if (isCurrentlyAdmin) R.string.fg_desig_revoke_title else R.string.fg_desig_appoint_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isCurrentlyAdmin) {
                        stringResource(R.string.fg_desig_revoke_lead, memberName, familyName)
                    } else {
                        stringResource(R.string.fg_desig_appoint_lead, memberName, familyName)
                    },
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    stringResource(if (isCurrentlyAdmin) R.string.fg_desig_revoke_body else R.string.fg_desig_appoint_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isCurrentlyAdmin) {
                    Text(stringResource(R.string.fg_desig_new_level), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    listOf(FamilyPermissionProfile.OPERATIONAL, FamilyPermissionProfile.READ_ONLY).forEach { prof ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = fallbackProfile == prof,
                                onClick = { fallbackProfile = prof }
                            )
                            Text(
                                stringResource(
                                    when (prof) {
                                        FamilyPermissionProfile.OPERATIONAL -> R.string.fg_prof_operational
                                        FamilyPermissionProfile.READ_ONLY -> R.string.fg_prof_readonly
                                        else -> R.string.fg_prof_custom
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(fallbackProfile) },
                enabled = !saving,
                colors = if (isCurrentlyAdmin) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                ActionButtonLabel(
                    text = stringResource(if (isCurrentlyAdmin) R.string.action_confirm_upper else R.string.fg_desig_btn),
                    icon = if (isCurrentlyAdmin) Icons.Default.DeleteOutline else Icons.Default.AdminPanelSettings
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close) }
        }
    )
}
