package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.DoctorContact
import com.feliz.medfamilia.data.model.TreatmentProfessionalAssignment
import com.feliz.medfamilia.util.AppLocaleManager
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.feliz.medfamilia.ui.components.designsystem.MedIconButton
import com.feliz.medfamilia.ui.components.designsystem.MedOutlinedButton
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.TreatmentProfessionalHelper

const val EMPTY_MEDICAL_DIRECTORY_MESSAGE =
    "Todavía no tienes profesionales registrados en tu Directorio Médico"

@Composable
fun DoctorInitialsAvatar(
    fullName: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = TreatmentProfessionalHelper.doctorInitials(fullName),
                style = if (size >= 42.dp) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1
            )
        }
    }
}

private fun formatAssociationDateLabel(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    return runCatching {
        val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy", AppLocaleManager.activeLocale())
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate().format(fmt)
    }.getOrDefault("")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfessionalRoleChip(
    label: String,
    isPrimary: Boolean
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isPrimary) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
        border = if (isPrimary) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)) else null
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isPrimary) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfessionalActionBar(
    onSetPrimary: (() -> Unit)?,
    onReplace: (() -> Unit)?,
    onRemoveAssociation: (() -> Unit)?
) {
    if (onSetPrimary == null && onReplace == null && onRemoveAssociation == null) return
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (onSetPrimary != null) {
            MedTextButton(
                text = stringResource(R.string.tprof_act_primary),
                icon = Icons.Rounded.StarOutline,
                onClick = onSetPrimary
            )
        }
        if (onReplace != null) {
            MedTextButton(
                text = stringResource(R.string.tprof_act_replace),
                icon = Icons.Rounded.SwapHoriz,
                onClick = onReplace
            )
        }
        if (onRemoveAssociation != null) {
            MedTextButton(
                text = stringResource(R.string.tprof_act_unlink),
                icon = Icons.Rounded.LinkOff,
                contentColor = MaterialTheme.colorScheme.error,
                onClick = onRemoveAssociation
            )
        }
    }
}

@Composable
fun TreatmentProfessionalCard(
    doctor: DoctorContact,
    modifier: Modifier = Modifier,
    showContact: Boolean = false,
    roleBadge: String? = null,
    isPrimary: Boolean = false,
    associatedAtMillis: Long = 0L,
    onSetPrimary: (() -> Unit)? = null,
    onReplace: (() -> Unit)? = null,
    onOpenDetail: (() -> Unit)? = null,
    onRemoveAssociation: (() -> Unit)? = null
) {
    val specialtyText = TreatmentProfessionalHelper.formatSpecialty(doctor)
    val workplaceText = TreatmentProfessionalHelper.formatWorkplaces(doctor)
    val contactText = if (showContact) TreatmentProfessionalHelper.formatContactInfo(doctor) else ""
    val assocDate = remember(associatedAtMillis) { formatAssociationDateLabel(associatedAtMillis) }
    val assocLabel = if (assocDate.isNotBlank()) stringResource(R.string.tprof_assoc_fmt, assocDate) else ""
    val semantic = MedTheme.colors
    val hasActions = onSetPrimary != null || onReplace != null || onRemoveAssociation != null

    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onOpenDetail != null) Modifier.clickable(onClick = onOpenDetail) else Modifier),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isPrimary) 1.2.dp else 1.dp,
            color = if (isPrimary) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DoctorInitialsAvatar(fullName = doctor.fullName, size = 44.dp)

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = doctor.fullName.ifBlank { stringResource(R.string.tprof_health_prof) },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (doctor.isFavorite) {
                            Icon(
                                imageVector = MedIcons.Star,
                                contentDescription = stringResource(R.string.tprof_favorite_cd),
                                tint = semantic.warning,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (!roleBadge.isNullOrBlank()) {
                        ProfessionalRoleChip(label = roleBadge, isPrimary = isPrimary)
                    }
                }

                if (!hasActions && onOpenDetail != null) {
                    Icon(
                        imageVector = MedIcons.ChevronRight,
                        contentDescription = stringResource(R.string.tprof_open_dir_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (specialtyText.isNotBlank() || workplaceText.isNotBlank() || contactText.isNotBlank() || assocLabel.isNotBlank()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (specialtyText.isNotBlank()) {
                        Text(
                            text = specialtyText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (workplaceText.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = MedIcons.Hospital,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = workplaceText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (contactText.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = MedIcons.Phone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = contactText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (assocLabel.isNotBlank()) {
                        Text(
                            text = assocLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            ProfessionalActionBar(
                onSetPrimary = onSetPrimary,
                onReplace = onReplace,
                onRemoveAssociation = onRemoveAssociation
            )
        }
    }
}

@Composable
fun UnavailableProfessionalCard(
    displayName: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    roleBadge: String? = null,
    isPrimary: Boolean = false,
    associatedAtMillis: Long = 0L,
    onSetPrimary: (() -> Unit)? = null,
    onReplace: (() -> Unit)? = null,
    onRemoveAssociation: (() -> Unit)? = null
) {
    val assocDate = remember(associatedAtMillis) { formatAssociationDateLabel(associatedAtMillis) }
    val assocLabel = if (assocDate.isNotBlank()) stringResource(R.string.tprof_assoc_fmt, assocDate) else ""
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (isPrimary) 1.2.dp else 1.dp,
            color = if (isPrimary) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = if (isPrimary) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = MedIcons.Person,
                            contentDescription = null,
                            tint = if (isPrimary) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = displayName.ifBlank { stringResource(R.string.tprof_unavail_name) },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!roleBadge.isNullOrBlank()) {
                        ProfessionalRoleChip(label = roleBadge, isPrimary = isPrimary)
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (assocLabel.isNotBlank()) {
                    Text(
                        text = assocLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                    )
                }
            }

            ProfessionalActionBar(
                onSetPrimary = onSetPrimary,
                onReplace = onReplace,
                onRemoveAssociation = onRemoveAssociation
            )
        }
    }
}

/**
 * Selector múltiple reutilizable de profesionales del Directorio Médico.
 * Nunca crea ni elimina registros del directorio: únicamente devuelve IDs seleccionados.
 */
@Composable
fun TreatmentProfessionalsSelectorDialog(
    doctors: List<DoctorContact>,
    initiallySelectedIds: Set<String>,
    loading: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
    onOpenMedicalDirectory: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var draftSelection by remember(initiallySelectedIds) { mutableStateOf(initiallySelectedIds) }
    val filteredDoctors = remember(doctors, searchQuery) {
        TreatmentProfessionalHelper.filterDoctors(doctors, searchQuery)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 560.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = MedIcons.MedicalServices,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.tprof_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (draftSelection.isNotEmpty()) {
                        CircularCounterBadge(
                            count = draftSelection.size,
                            tone = CounterBadgeTone.PRIMARY,
                            size = CounterBadgeSize.STANDARD
                        )
                    }
                    MedIconButton(
                        icon = MedIcons.Close,
                        contentDescription = stringResource(R.string.tprof_close_sel_cd),
                        onClick = onDismiss
                    )
                }

                when {
                    loading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = stringResource(R.string.tprof_loading_dir),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    doctors.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = MedIcons.Hospital,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.tprof_empty_dir_msg),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(R.string.tprof_empty_dir_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            MedPrimaryButton(
                                text = stringResource(R.string.tprof_go_dir_btn),
                                icon = MedIcons.OpenExternal,
                                onClick = {
                                    onDismiss()
                                    onOpenMedicalDirectory()
                                }
                            )
                        }
                    }

                    else -> {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            placeholder = { Text(stringResource(R.string.tprof_search_ph)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = MedIcons.Search,
                                    contentDescription = null
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    MedIconButton(
                                        icon = MedIcons.Close,
                                        contentDescription = stringResource(R.string.action_clear_search),
                                        onClick = { searchQuery = "" }
                                    )
                                }
                            }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.chat_selected_label),
                                count = draftSelection.size,
                                tone = CounterBadgeTone.TEAL,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelMedium,
                                textColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (draftSelection.isNotEmpty()) {
                                MedTextButton(
                                    text = stringResource(R.string.tprof_clear_sel),
                                    icon = MedIcons.Clear,
                                    onClick = { draftSelection = emptySet() }
                                )
                            }
                        }

                        if (filteredDoctors.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.tprof_no_match_fmt, searchQuery.trim()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                MedTextButton(
                                    text = stringResource(R.string.action_clear_search),
                                    icon = MedIcons.Close,
                                    onClick = { searchQuery = "" }
                                )
                            }
                        } else {
                            val uniqueFilteredDoctors = remember(filteredDoctors) {
                                filteredDoctors.distinctBy { it.doctorId }
                            }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                items(uniqueFilteredDoctors, key = { it.doctorId }) { doctor ->
                                    val isSelected = doctor.doctorId in draftSelection
                                    val specialty = TreatmentProfessionalHelper.formatSpecialty(doctor)
                                    val workplaces = TreatmentProfessionalHelper.formatWorkplaces(doctor)
                                    val contact = TreatmentProfessionalHelper.formatContactInfo(doctor)

                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                draftSelection = TreatmentProfessionalHelper.toggleSelection(
                                                    draftSelection,
                                                    doctor.doctorId
                                                )
                                            },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                                        },
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                            }
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Checkbox(
                                                checked = isSelected,
                                                onCheckedChange = {
                                                    draftSelection = TreatmentProfessionalHelper.toggleSelection(
                                                        draftSelection,
                                                        doctor.doctorId
                                                    )
                                                }
                                            )
                                            DoctorInitialsAvatar(fullName = doctor.fullName, size = 40.dp)
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = doctor.fullName.ifBlank { stringResource(R.string.tprof_prof_short) },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (isSelected) {
                                                        Surface(
                                                            shape = RoundedCornerShape(999.dp),
                                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                        ) {
                                                            Text(
                                                                text = stringResource(R.string.tprof_badge_linked),
                                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                fontWeight = FontWeight.SemiBold
                                                            )
                                                        }
                                                    }
                                                }
                                                if (specialty.isNotBlank()) {
                                                    Text(
                                                        text = specialty,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (workplaces.isNotBlank()) {
                                                    Text(
                                                        text = workplaces,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (contact.isNotBlank()) {
                                                    Text(
                                                        text = contact,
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
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (doctors.isNotEmpty() && !loading) {
                        MedTextButton(
                            text = stringResource(R.string.tprof_btn_dir),
                            icon = MedIcons.OpenExternal,
                            onClick = {
                                onDismiss()
                                onOpenMedicalDirectory()
                            }
                        )
                    } else {
                        Spacer(Modifier.size(1.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MedTextButton(
                            text = stringResource(if (doctors.isEmpty()) R.string.action_close else R.string.action_cancel),
                            icon = MedIcons.Close,
                            onClick = onDismiss
                        )
                        if (doctors.isNotEmpty() && !loading) {
                            MedPrimaryButton(
                                text = stringResource(R.string.action_confirm),
                                icon = MedIcons.Confirm,
                                onClick = { onConfirm(draftSelection) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Sección de solo lectura para mostrar en el detalle del tratamiento los profesionales
 * responsables asociados (resolviendo fichas vivas del Directorio Médico cuando estén
 * accesibles, o usando un respaldo seguro sin exponer IDs internos).
 */
@Composable
fun TreatmentProfessionalsDetailSection(
    professionalIds: List<String>,
    responsibleSummary: String,
    doctors: List<DoctorContact>,
    onOpenDoctorInDirectory: (String) -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    assignments: List<TreatmentProfessionalAssignment> = emptyList(),
    primaryProfessionalId: String = ""
) {
    val doctorsById = remember(doctors) { doctors.associateBy { it.doctorId } }
    val resolved = remember(professionalIds, doctorsById) {
        TreatmentProfessionalHelper.resolveAssociations(professionalIds, doctorsById)
    }
    val activeAssignments = remember(assignments) { assignments.filter { it.active } }
    val formerAssignments = remember(assignments) {
        assignments.filter { !it.active }.sortedByDescending { it.endedAt ?: it.startedAt }
    }
    var showFormerHistory by remember { mutableStateOf(false) }
    val noDateLabel = stringResource(R.string.tprof_no_date)
    val locale = AppLocaleManager.activeLocale()
    val dateFmt = remember(locale) { DateTimeFormatter.ofPattern("dd/MM/yyyy", locale) }
    fun fmtEpoch(millis: Long?): String = if (millis == null || millis <= 0L) noDateLabel else {
        runCatching {
            Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFmt)
        }.getOrDefault(noDateLabel)
    }
    val fallbackNames = remember(responsibleSummary, resolved.found, doctors) {
        TreatmentProfessionalHelper.extractUnresolvedFallbackNames(
            responsibleSummary = responsibleSummary,
            resolvedDoctors = resolved.found,
            allKnownDoctors = doctors
        )
    }
    val hasAnyContent = resolved.found.isNotEmpty() ||
        resolved.missingIds.isNotEmpty() ||
        responsibleSummary.isNotBlank() ||
        assignments.isNotEmpty()
    if (!hasAnyContent) return

    val effectivePrimaryId = primaryProfessionalId.ifBlank {
        activeAssignments.firstOrNull { it.role.equals(TreatmentProfessionalHelper.ROLE_RESPONSIBLE, ignoreCase = true) }?.doctorId.orEmpty()
    }.ifBlank { resolved.found.firstOrNull()?.doctorId.orEmpty() }

    val badgeCount = when {
        activeAssignments.isNotEmpty() -> activeAssignments.size
        resolved.totalLinkedCount > 0 -> resolved.totalLinkedCount
        else -> TreatmentProfessionalHelper.parseSummaryNames(responsibleSummary).size
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = MedIcons.MedicalServices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                LabelWithCounterBadge(
                    label = stringResource(R.string.tprof_title),
                    count = badgeCount,
                    tone = CounterBadgeTone.PRIMARY,
                    size = CounterBadgeSize.COMPACT,
                    textStyle = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    fillTextWeight = true,
                    modifier = Modifier.weight(1f)
                )
            }

            if (loading && resolved.missingIds.isNotEmpty() && resolved.found.isEmpty()) {
                UnavailableProfessionalCard(
                    displayName = responsibleSummary.trim().ifBlank { stringResource(R.string.tprof_loading_profs) },
                    subtitle = stringResource(R.string.tprof_checking_dir)
                )
            } else {
                val sortedActiveAssignments = remember(activeAssignments) {
                    TreatmentProfessionalHelper.sortActiveWithPrimaryFirst(activeAssignments)
                }
                val primaryLabel = stringResource(R.string.tprof_role_primary)
                val collabLabel = stringResource(R.string.tprof_role_collab)
                val manualEntryMsg = stringResource(R.string.tprof_manual_entry)
                val missingRecordMsg = stringResource(R.string.tprof_missing_record)
                val unavailName = stringResource(R.string.tprof_unavail_name)
                if (sortedActiveAssignments.isNotEmpty()) {
                    sortedActiveAssignments.forEach { assignment ->
                        val isPrimary = assignment.role.equals(TreatmentProfessionalHelper.ROLE_RESPONSIBLE, ignoreCase = true)
                        val roleLabel = if (isPrimary) primaryLabel else collabLabel
                        val assocEpoch = assignment.associatedAt.takeIf { it > 0L } ?: assignment.startedAt
                        val doc = assignment.doctorId.takeIf { it.isNotBlank() }?.let { doctorsById[it] }
                        if (doc != null) {
                            TreatmentProfessionalCard(
                                doctor = doc,
                                showContact = false,
                                roleBadge = roleLabel,
                                isPrimary = isPrimary,
                                associatedAtMillis = assocEpoch,
                                onOpenDetail = { onOpenDoctorInDirectory(doc.doctorId) }
                            )
                        } else {
                            val sub = when {
                                assignment.doctorId.isBlank() -> manualEntryMsg
                                else -> listOfNotNull(
                                    assignment.specialty.takeIf { it.isNotBlank() },
                                    missingRecordMsg
                                ).joinToString(" · ")
                            }
                            UnavailableProfessionalCard(
                                displayName = assignment.displayName.ifBlank { unavailName },
                                subtitle = sub,
                                roleBadge = roleLabel,
                                isPrimary = isPrimary,
                                associatedAtMillis = assocEpoch
                            )
                        }
                    }
                } else {
                    val orderedFound = remember(resolved.found, effectivePrimaryId) {
                        resolved.found.sortedByDescending { it.doctorId == effectivePrimaryId }
                    }
                    orderedFound.forEach { doctor ->
                        val isPrimary = doctor.doctorId == effectivePrimaryId
                        TreatmentProfessionalCard(
                            doctor = doctor,
                            showContact = false,
                            roleBadge = if (isPrimary) primaryLabel else collabLabel,
                            isPrimary = isPrimary,
                            onOpenDetail = { onOpenDoctorInDirectory(doctor.doctorId) }
                        )
                    }

                    if (resolved.missingIds.isNotEmpty()) {
                        resolved.missingIds.forEachIndexed { idx, missingId ->
                            val label = fallbackNames.getOrNull(idx)
                                ?: if (resolved.found.isEmpty() && responsibleSummary.isNotBlank()) responsibleSummary.trim()
                                else unavailName
                            val isPrimary = missingId == effectivePrimaryId
                            UnavailableProfessionalCard(
                                displayName = label,
                                subtitle = missingRecordMsg,
                                roleBadge = if (isPrimary) primaryLabel else collabLabel,
                                isPrimary = isPrimary
                            )
                        }
                    } else if (resolved.found.isEmpty() && responsibleSummary.isNotBlank()) {
                        UnavailableProfessionalCard(
                            displayName = responsibleSummary.trim(),
                            subtitle = manualEntryMsg,
                            roleBadge = primaryLabel,
                            isPrimary = true
                        )
                    }
                }

                if (formerAssignments.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    MedTextButton(
                        text = if (showFormerHistory) {
                            pluralStringResource(R.plurals.tprof_hide_history, formerAssignments.size, formerAssignments.size)
                        } else {
                            pluralStringResource(R.plurals.tprof_show_history, formerAssignments.size, formerAssignments.size)
                        },
                        icon = MedIcons.History,
                        onClick = { showFormerHistory = !showFormerHistory }
                    )
                    if (showFormerHistory) {
                        val formerNameFallback = stringResource(R.string.tprof_former_name)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            formerAssignments.forEach { prev ->
                                val periodText = "${fmtEpoch(prev.startedAt)} – ${fmtEpoch(prev.endedAt)}"
                                val actorText = prev.endedByName.ifBlank { prev.assignedByName }.let {
                                    if (it.isNotBlank()) stringResource(R.string.tprof_former_changed_fmt, it) else ""
                                }
                                val reasonText = if (prev.reason.isNotBlank()) stringResource(R.string.tprof_former_reason_fmt, prev.reason) else ""
                                val specText = if (prev.specialty.isNotBlank()) " · ${prev.specialty}" else ""
                                val roleText = if (prev.role.equals(TreatmentProfessionalHelper.ROLE_RESPONSIBLE, ignoreCase = true)) {
                                    primaryLabel
                                } else {
                                    collabLabel
                                }
                                UnavailableProfessionalCard(
                                    displayName = prev.displayName.ifBlank { formerNameFallback },
                                    subtitle = stringResource(R.string.tprof_former_sub_fmt, specText, periodText, actorText, reasonText),
                                    roleBadge = stringResource(R.string.tprof_former_badge_fmt, roleText)
                                )
                            }
                        }
                    }
                }

                if (resolved.found.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.tprof_tap_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
