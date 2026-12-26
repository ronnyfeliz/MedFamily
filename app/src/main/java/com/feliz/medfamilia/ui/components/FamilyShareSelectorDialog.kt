package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.PresenceEvaluator
import com.feliz.medfamilia.util.TreatmentShareDecision
import com.feliz.medfamilia.util.TreatmentSharePolicy

/**
 * Selector visual de familia para compartir o vincular un tratamiento.
 * Evalúa permisos, políticas de aprobación administrativa y evita duplicación de registros.
 */
@Composable
fun FamilyShareSelectorDialog(
    families: List<Family>,
    familyPermissions: Map<String, EffectiveFamilyPermissionContext>,
    currentUid: String,
    treatment: Treatment? = null,
    isNewDraft: Boolean = false,
    initiallySelectedFamilyId: String = "",
    busy: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmShare: (family: Family, note: String, decision: TreatmentShareDecision) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFamilyId by remember(families, initiallySelectedFamilyId) {
        mutableStateOf(
            initiallySelectedFamilyId.takeIf { id -> families.any { it.familyId == id } }
                ?: families.firstOrNull { fam ->
                    val d = TreatmentSharePolicy.evaluateShareEligibility(
                        treatment = treatment,
                        targetFamily = fam,
                        permCtx = familyPermissions[fam.familyId],
                        uid = currentUid,
                        isNewDraft = isNewDraft
                    )
                    d == TreatmentShareDecision.AUTO_SHARE || d == TreatmentShareDecision.REQUIRES_APPROVAL
                }?.familyId.orEmpty()
        )
    }
    var requestNote by remember { mutableStateOf("") }

    val filteredFamilies = remember(families, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) families
        else families.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.description.contains(q, ignoreCase = true)
        }
    }

    val selectedFamily = families.firstOrNull { it.familyId == selectedFamilyId }
    val selectedDecision = selectedFamily?.let { fam ->
        TreatmentSharePolicy.evaluateShareEligibility(
            treatment = treatment,
            targetFamily = fam,
            permCtx = familyPermissions[fam.familyId],
            uid = currentUid,
            isNewDraft = isNewDraft
        )
    }
    val canSubmit = !busy && selectedFamily != null &&
        (selectedDecision == TreatmentShareDecision.AUTO_SHARE || selectedDecision == TreatmentShareDecision.REQUIRES_APPROVAL)

    val configuration = LocalConfiguration.current
    val maxDialogHeight = (configuration.screenHeightDp * 0.88f).dp
    val fontScale = LocalDensity.current.fontScale
    val isApprovalAction = selectedDecision == TreatmentShareDecision.REQUIRES_APPROVAL

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxDialogHeight)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Encabezado fijo y accesible
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.fss_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.fss_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { if (!busy) onDismiss() },
                            enabled = !busy,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Aviso compacto de conservación del tratamiento
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.fss_no_dup_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    if (families.size > 3) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.fss_search_ph)) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Zona desplazable de familias
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                    ) {
                        if (filteredFamilies.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Group,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (families.isEmpty()) stringResource(R.string.fss_empty_none)
                                        else stringResource(R.string.fss_empty_query_fmt, searchQuery),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(filteredFamilies, key = { it.familyId }) { fam ->
                                    val ctx = familyPermissions[fam.familyId]
                                    val decision = TreatmentSharePolicy.evaluateShareEligibility(
                                        treatment = treatment,
                                        targetFamily = fam,
                                        permCtx = ctx,
                                        uid = currentUid,
                                        isNewDraft = isNewDraft
                                    )
                                    val isSelected = fam.familyId == selectedFamilyId
                                    val selectable = decision == TreatmentShareDecision.AUTO_SHARE ||
                                        decision == TreatmentShareDecision.REQUIRES_APPROVAL

                                    val (statusText, statusColor) = when (decision) {
                                        TreatmentShareDecision.AUTO_SHARE -> stringResource(R.string.fss_dec_auto) to MedTheme.colors.success
                                        TreatmentShareDecision.REQUIRES_APPROVAL -> stringResource(R.string.fss_dec_approval) to MedTheme.colors.warning
                                        TreatmentShareDecision.ALREADY_SHARED -> stringResource(R.string.fss_dec_already) to MaterialTheme.colorScheme.primary
                                        TreatmentShareDecision.FORBIDDEN -> stringResource(R.string.fss_dec_forbidden) to MaterialTheme.colorScheme.error
                                    }

                                    val roleLabel = when {
                                        ctx == null -> stringResource(R.string.fss_role_none)
                                        ctx.isPrimaryAdmin -> stringResource(R.string.fss_role_primary_admin)
                                        ctx.isSuspended -> stringResource(R.string.fss_role_suspended)
                                        else -> ctx.profile.label
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        },
                                        border = BorderStroke(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = selectable && !busy) { selectedFamilyId = fam.familyId }
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                FamilyAvatar(
                                                    family = fam,
                                                    size = 46.dp,
                                                    shape = CircleShape,
                                                    border = BorderStroke(
                                                        width = if (isSelected) 2.dp else 1.dp,
                                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.outlineVariant
                                                    )
                                                )
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Text(
                                                        text = fam.name.ifBlank { stringResource(R.string.fss_family_fallback) },
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = stringResource(
                                                            R.string.fss_your_role_fmt,
                                                            roleLabel,
                                                            PresenceEvaluator.formatMemberCountLabel(
                                                                LocalContext.current,
                                                                fam.activeMemberCount
                                                            )
                                                        ),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier.size(48.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    RadioButton(
                                                        selected = isSelected,
                                                        onClick = if (selectable && !busy) ({ selectedFamilyId = fam.familyId }) else null,
                                                        enabled = selectable && !busy
                                                    )
                                                }
                                            }

                                            // Fila independiente para etiquetas de vinculación / bloqueo
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = statusColor.copy(alpha = 0.14f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (selectable) Icons.Default.VerifiedUser else Icons.Default.Lock,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp),
                                                        tint = statusColor
                                                    )
                                                    Text(
                                                        text = statusText,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = statusColor,
                                                        softWrap = true
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isApprovalAction) {
                        OutlinedTextField(
                            value = requestNote,
                            onValueChange = { if (it.length <= 200) requestNote = it },
                            label = { Text(stringResource(R.string.fss_note_label)) },
                            singleLine = false,
                            maxLines = 3,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Acciones inferiores adaptables (>= 48 dp, sin textos cortados)
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val confirmLabel = stringResource(
                            if (isApprovalAction) R.string.fss_btn_request else R.string.fss_btn_share
                        )
                        val cancelLabel = stringResource(R.string.action_cancel)
                        val stackVertically = maxWidth < 320.dp ||
                            fontScale >= 1.15f ||
                            isApprovalAction ||
                            confirmLabel.length > 10 ||
                            cancelLabel.length > 10

                        if (stackVertically) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (selectedFamily != null && selectedDecision != null) {
                                            onConfirmShare(selectedFamily, requestNote.trim(), selectedDecision)
                                        }
                                    },
                                    enabled = canSubmit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    ActionButtonLabel(
                                        text = confirmLabel,
                                        icon = Icons.Default.CheckCircle,
                                        maxLines = 2
                                    )
                                }
                                OutlinedButton(
                                    onClick = onDismiss,
                                    enabled = !busy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    ActionButtonLabel(
                                        text = cancelLabel,
                                        icon = Icons.Default.Close,
                                        maxLines = 2
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    enabled = !busy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    ActionButtonLabel(
                                        text = cancelLabel,
                                        icon = Icons.Default.Close,
                                        maxLines = 1
                                    )
                                }
                                Button(
                                    onClick = {
                                        if (selectedFamily != null && selectedDecision != null) {
                                            onConfirmShare(selectedFamily, requestNote.trim(), selectedDecision)
                                        }
                                    },
                                    enabled = canSubmit,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    ActionButtonLabel(
                                        text = confirmLabel,
                                        icon = Icons.Default.CheckCircle,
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
}
