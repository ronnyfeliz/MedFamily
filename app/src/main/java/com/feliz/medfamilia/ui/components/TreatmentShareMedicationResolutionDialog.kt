package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.MedicationShareAction
import com.feliz.medfamilia.data.model.MedicationSharePlanItem
import com.feliz.medfamilia.data.repository.TreatmentSharePrep
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.CentralInventoryPolicy
import com.feliz.medfamilia.util.MedicationFormSpec
import com.feliz.medfamilia.util.MedicationIconCatalog
import com.feliz.medfamilia.util.TreatmentShareDecision

private data class MedResolutionDraft(
    val action: MedicationShareAction,
    val targetInventoryItemId: String = "",
    val targetInventoryName: String = ""
)

/**
 * Permite al propietario decidir explícitamente cómo gestionar cada medicamento personal
 * o incompatible antes de compartir un tratamiento con una familia.
 * Nunca convierte medicamentos personales ni transfiere existencias automáticamente.
 */
@Composable
fun TreatmentShareMedicationResolutionDialog(
    targetFamily: Family,
    prep: TreatmentSharePrep,
    decision: TreatmentShareDecision,
    busy: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (List<MedicationSharePlanItem>) -> Unit
) {
    val isApprovalRequest = decision == TreatmentShareDecision.REQUIRES_APPROVAL
    val allowCreateCopy = isApprovalRequest || prep.canCreateInTargetFamily

    val selections = remember(prep.treatment.treatmentId, targetFamily.familyId, prep.medsNeedingResolution.map { it.medicationId }) {
        mutableStateMapOf<String, MedResolutionDraft>()
    }

    val needIds = remember(prep.medsNeedingResolution) {
        prep.medsNeedingResolution.map { it.medicationId }.toSet()
    }
    val reservedCompatibleIds = remember(prep.activeTreatmentMeds, needIds) {
        prep.activeTreatmentMeds
            .filter { it.medicationId !in needIds }
            .mapNotNull { it.inventoryItemId.trim().takeIf { id -> id.isNotEmpty() } }
            .toSet()
    }

    val builtPlan = remember(
        prep,
        selections.toMap()
    ) {
        prep.medsNeedingResolution.mapNotNull { tm ->
            val draft = selections[tm.medicationId] ?: return@mapNotNull null
            val srcInv = prep.sourceInventoryById[tm.inventoryItemId.trim()]
            MedicationSharePlanItem(
                treatmentMedicationId = tm.medicationId,
                medicationName = srcInv?.nombre?.ifBlank { tm.nombre } ?: tm.nombre,
                medicationType = srcInv?.tipo?.ifBlank { tm.tipo } ?: tm.tipo,
                concentracion = srcInv?.concentracion?.ifBlank { tm.concentracion } ?: tm.concentracion,
                viaAdministracion = srcInv?.viaAdministracion?.ifBlank { tm.viaAdministracion } ?: tm.viaAdministracion,
                dosisUnidad = srcInv?.dosisUnidad?.ifBlank { tm.dosisUnidad } ?: tm.dosisUnidad,
                dispenseUnit = tm.dispenseUnit.ifBlank { srcInv?.dispenseUnit.orEmpty() },
                inventoryUnit = srcInv?.inventoryUnit?.ifBlank { tm.inventoryUnit } ?: tm.inventoryUnit,
                purchaseUnit = srcInv?.purchaseUnit?.ifBlank { tm.purchaseUnit } ?: tm.purchaseUnit,
                unitsPerPurchase = srcInv?.unitsPerPurchase?.takeIf { it > 0.0 } ?: tm.unitsPerPurchase,
                stockMinimo = (srcInv?.stockMinimo ?: tm.stockMinimo).coerceAtLeast(0.0),
                dosisPorToma = tm.dosis.takeIf { it > 0.0 } ?: (srcInv?.dosisPorToma ?: 0.0),
                cantidadPorToma = tm.cantidadPorToma.takeIf { it >= 0.0 } ?: (srcInv?.cantidadPorToma ?: 1.0),
                instruccionesEspeciales = tm.instruccionesEspeciales.ifBlank { srcInv?.instruccionesEspeciales.orEmpty() },
                sourceInventoryItemId = tm.inventoryItemId.trim(),
                sourceFamilyId = srcInv?.familyId ?: tm.familyId,
                action = draft.action.name,
                targetInventoryItemId = if (draft.action == MedicationShareAction.LINK_EXISTING) draft.targetInventoryItemId else "",
                targetInventoryName = if (draft.action == MedicationShareAction.LINK_EXISTING) draft.targetInventoryName else ""
            )
        }
    }

    val validationError = remember(prep, builtPlan, allowCreateCopy) {
        if (builtPlan.size != prep.medsNeedingResolution.size) {
            "missing"
        } else {
            CentralInventoryPolicy.validateMedicationSharePlan(
                activeTreatmentMeds = prep.activeTreatmentMeds,
                sourceInventoryById = prep.sourceInventoryById,
                planItems = builtPlan,
                targetFamilyMeds = prep.targetFamilyMeds,
                targetFamilyId = targetFamily.familyId,
                canCreateInTarget = allowCreateCopy
            ).exceptionOrNull()?.message
        }
    }

    val canConfirm = !busy && validationError == null

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.tsm_res_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.tsm_res_subtitle_fmt, targetFamily.name),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { if (!busy) onDismiss() }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.tsm_res_privacy_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(prep.medsNeedingResolution, key = { it.medicationId }) { tm ->
                        val srcInv = prep.sourceInventoryById[tm.inventoryItemId.trim()]
                        val displayName = srcInv?.nombre?.ifBlank { tm.nombre } ?: tm.nombre
                        val displayTipo = srcInv?.tipo?.ifBlank { tm.tipo } ?: tm.tipo
                        val displayConc = srcInv?.concentracion?.ifBlank { tm.concentracion } ?: tm.concentracion
                        val personalStockVal = srcInv?.stockCantidad ?: tm.stockActual
                        val personalUnit = (srcInv?.inventoryUnit?.ifBlank { tm.inventoryUnit } ?: tm.inventoryUnit)
                            .ifBlank { MedicationFormSpec.profileFor(displayTipo).defaultInventoryUnit }

                        val compatibleMatches = remember(tm.medicationId, prep.targetFamilyMeds, targetFamily.familyId) {
                            CentralInventoryPolicy.compatibleFamilyMedicationsFor(
                                tm = tm,
                                sourceInventoryMed = srcInv,
                                targetFamilyMeds = prep.targetFamilyMeds,
                                targetFamilyId = targetFamily.familyId
                            )
                        }
                        val exactExistingDup = remember(tm.medicationId, prep.targetFamilyMeds, targetFamily.familyId) {
                            CentralInventoryPolicy.findDuplicate(
                                candidates = prep.targetFamilyMeds,
                                familyId = targetFamily.familyId,
                                nombre = displayName,
                                concentracion = displayConc,
                                tipo = displayTipo
                            )
                        }
                        val chosenDraft = selections[tm.medicationId]
                        val takenByOtherIds = remember(selections.toMap(), tm.medicationId, reservedCompatibleIds) {
                            reservedCompatibleIds + selections.entries
                                .filter { it.key != tm.medicationId && it.value.action == MedicationShareAction.LINK_EXISTING }
                                .map { it.value.targetInventoryItemId }
                                .filter { it.isNotBlank() }
                        }
                        val createDisabledReason = when {
                            !allowCreateCopy -> stringResource(R.string.tsm_res_create_no_perm)
                            exactExistingDup != null -> stringResource(R.string.tsm_res_create_dup_fmt, exactExistingDup.nombre)
                            else -> null
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (chosenDraft != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MedicationTypeIcon(tipo = displayTipo, size = 24.dp)
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = listOf(displayName, displayConc).filter { it.isNotBlank() }.joinToString(" · "),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = MedicationIconCatalog.formDisplayName(displayTipo),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.tsm_res_personal_stock_fmt,
                                                MedicationFormSpec.formatQuantity(personalStockVal),
                                                personalUnit
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                                // Opción 1: Vincular a medicamento familiar existente compatible
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = stringResource(R.string.tsm_res_opt_link_title),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                if (compatibleMatches.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.tsm_res_no_compatible),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        compatibleMatches.forEach { match ->
                                            val cand = match.medication
                                            val alreadyUsed = cand.medicationId in takenByOtherIds
                                            val isSelected = chosenDraft?.action == MedicationShareAction.LINK_EXISTING &&
                                                chosenDraft.targetInventoryItemId == cand.medicationId
                                            val candUnit = cand.inventoryUnit.ifBlank { MedicationFormSpec.profileFor(cand.tipo).defaultInventoryUnit }
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                else MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.outlineVariant
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(enabled = !busy && !alreadyUsed) {
                                                        selections[tm.medicationId] = MedResolutionDraft(
                                                            action = MedicationShareAction.LINK_EXISTING,
                                                            targetInventoryItemId = cand.medicationId,
                                                            targetInventoryName = cand.nombre
                                                        )
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    RadioButton(
                                                        selected = isSelected,
                                                        onClick = if (!busy && !alreadyUsed) ({
                                                            selections[tm.medicationId] = MedResolutionDraft(
                                                                action = MedicationShareAction.LINK_EXISTING,
                                                                targetInventoryItemId = cand.medicationId,
                                                                targetInventoryName = cand.nombre
                                                            )
                                                        }) else null,
                                                        enabled = !busy && !alreadyUsed,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    Column(Modifier.weight(1f)) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Text(
                                                                text = listOf(cand.nombre, cand.concentracion).filter { it.isNotBlank() }.joinToString(" · "),
                                                                style = MaterialTheme.typography.bodySmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f, fill = false)
                                                            )
                                                            if (match.isExactMatch) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(999.dp),
                                                                    color = MedTheme.colors.success.copy(alpha = 0.16f)
                                                                ) {
                                                                    Text(
                                                                        text = stringResource(R.string.tsm_res_exact_match),
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MedTheme.colors.success,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        Text(
                                                            text = if (alreadyUsed) {
                                                                stringResource(R.string.tsm_res_already_assigned)
                                                            } else {
                                                                stringResource(
                                                                    R.string.tsm_res_family_stock_fmt,
                                                                    MedicationFormSpec.formatQuantity(cand.stockCantidad),
                                                                    candUnit
                                                                )
                                                            },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (alreadyUsed) MaterialTheme.colorScheme.error
                                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Opción 2: Crear ficha familiar independiente (stock = 0)
                                val createSelected = chosenDraft?.action == MedicationShareAction.CREATE_FAMILY_COPY
                                val canPickCreate = !busy && createDisabledReason == null
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (createSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        width = if (createSelected) 1.5.dp else 1.dp,
                                        color = if (createSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = canPickCreate) {
                                            selections[tm.medicationId] = MedResolutionDraft(
                                                action = MedicationShareAction.CREATE_FAMILY_COPY
                                            )
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        RadioButton(
                                            selected = createSelected,
                                            onClick = if (canPickCreate) ({
                                                selections[tm.medicationId] = MedResolutionDraft(
                                                    action = MedicationShareAction.CREATE_FAMILY_COPY
                                                )
                                            }) else null,
                                            enabled = canPickCreate,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Icon(
                                            Icons.Default.AddCircleOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = if (canPickCreate) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.tsm_res_opt_create_title),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (canPickCreate) MaterialTheme.colorScheme.onSurface
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = createDisabledReason ?: stringResource(
                                                    if (isApprovalRequest) R.string.tsm_res_opt_create_approval_sub
                                                    else R.string.tsm_res_opt_create_sub
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (createDisabledReason != null && exactExistingDup != null) MedTheme.colors.warning
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (validationError != null && validationError != "missing") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        Text(
                            text = validationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close)
                    }
                    Button(
                        onClick = { if (canConfirm) onConfirm(builtPlan) },
                        enabled = canConfirm,
                        modifier = Modifier.weight(1.3f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isApprovalRequest) R.string.fss_btn_request_upper
                                else R.string.fss_btn_share_upper
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
