package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.MedicationFormSpec
import com.feliz.medfamilia.util.MedicationRestockPolicy
import com.feliz.medfamilia.util.MedicationRestockSuggestion
import com.feliz.medfamilia.util.MedicationRestockTarget
import com.feliz.medfamilia.util.RestockSuggestionSource
import com.feliz.medfamilia.util.StockMovementPolicy
import java.util.UUID

/**
 * Diálogo de reposición real para medicamentos en Inventario.
 * Autocompleta únicamente datos reales (factor de empaque configurado, última entrada
 * o stock inicial legado) y nunca usa `stockMinimo` ni inventa cantidades predeterminadas.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RestockMedicationDialog(
    target: MedicationRestockTarget,
    suggestion: MedicationRestockSuggestion,
    isOnline: Boolean = true,
    busy: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmRestock: (addedInventoryUnits: Double, note: String, requestId: String) -> Unit
) {
    val context = LocalContext.current
    val requestId = remember(target.medicationId) { UUID.randomUUID().toString() }
    var inPurchaseUnits by remember(target.medicationId) { mutableStateOf(false) }
    var amountText by remember(target.medicationId) {
        mutableStateOf(
            suggestion.suggestedQuantity?.let { MedicationFormSpec.formatQuantity(it) }.orEmpty()
        )
    }
    var noteText by remember(target.medicationId) { mutableStateOf("") }
    var errorText by remember(target.medicationId) { mutableStateOf<String?>(null) }

    val parsedAmount = MedicationFormSpec.parseDecimal(amountText) ?: 0.0
    val addedInvUnits = MedicationRestockPolicy.computeAddedInventoryUnits(
        inputAmount = parsedAmount,
        inPurchaseUnits = inPurchaseUnits,
        unitsPerPurchase = suggestion.unitsPerPurchase
    )
    val nextStock = MedicationRestockPolicy.round2(target.currentStock + addedInvUnits)
    val activeUnit = if (inPurchaseUnits) suggestion.purchaseUnit else suggestion.inventoryUnit

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = stringResource(R.string.med_restock_title_fmt, target.name),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!isOnline) {
                    Surface(
                        color = MedTheme.colors.warningContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.WifiOff,
                                contentDescription = null,
                                tint = MedTheme.colors.warning,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.stk_restock_offline),
                                style = MaterialTheme.typography.labelSmall,
                                color = MedTheme.colors.onWarningContainer
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(
                        R.string.med_restock_current_fmt,
                        MedicationFormSpec.formatStockWithUnit(target.currentStock, suggestion.inventoryUnit, target.tipo)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (suggestion.hasPurchasePackConfig) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !inPurchaseUnits,
                            enabled = !busy,
                            onClick = {
                                if (inPurchaseUnits) {
                                    inPurchaseUnits = false
                                    suggestion.suggestedQuantity?.let {
                                        amountText = MedicationFormSpec.formatQuantity(it)
                                    }
                                    errorText = null
                                }
                            },
                            label = { Text(suggestion.inventoryUnit, maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = inPurchaseUnits,
                            enabled = !busy,
                            onClick = {
                                if (!inPurchaseUnits) {
                                    inPurchaseUnits = true
                                    amountText = "1"
                                    errorText = null
                                }
                            },
                            label = {
                                Text(
                                    "${suggestion.purchaseUnit} (×${StockMovementPolicy.formatNumber(suggestion.unitsPerPurchase)})",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorText = null },
                    enabled = !busy,
                    label = { Text(stringResource(R.string.med_restock_qty_label_fmt, activeUnit)) },
                    placeholder = { Text(stringResource(R.string.med_restock_qty_ph)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                val sourceHint = when (suggestion.source) {
                    RestockSuggestionSource.UNITS_PER_PURCHASE -> stringResource(
                        R.string.med_restock_src_pack_fmt,
                        suggestion.purchaseUnit,
                        MedicationFormSpec.formatStockWithUnit(
                            suggestion.unitsPerPurchase,
                            suggestion.inventoryUnit,
                            target.tipo
                        )
                    )
                    RestockSuggestionSource.LAST_RESTOCK_MOVEMENT -> stringResource(R.string.med_restock_src_last_mov)
                    RestockSuggestionSource.LEGACY_INITIAL_STOCK -> stringResource(R.string.med_restock_src_initial)
                    RestockSuggestionSource.NONE -> stringResource(R.string.med_restock_src_none)
                }
                Text(
                    text = sourceHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    enabled = !busy,
                    label = { Text(stringResource(R.string.sup_note_optional)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (addedInvUnits > 0.0) {
                    Text(
                        text = stringResource(
                            R.string.med_restock_preview_fmt,
                            MedicationFormSpec.formatStockWithUnit(addedInvUnits, suggestion.inventoryUnit, target.tipo),
                            MedicationFormSpec.formatStockWithUnit(nextStock, suggestion.inventoryUnit, target.tipo)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MedTheme.colors.success,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            MedPrimaryButton(
                text = stringResource(if (isOnline) R.string.med_restock_confirm_btn else R.string.sup_btn_offline),
                icon = if (isOnline) Icons.Default.Add else Icons.Default.WifiOff,
                enabled = isOnline && !busy,
                onClick = {
                    val amt = MedicationFormSpec.parseDecimal(amountText) ?: -1.0
                    val invUnits = MedicationRestockPolicy.computeAddedInventoryUnits(
                        inputAmount = amt,
                        inPurchaseUnits = inPurchaseUnits,
                        unitsPerPurchase = suggestion.unitsPerPurchase
                    )
                    if (!MedicationRestockPolicy.isValidQuantity(invUnits)) {
                        errorText = context.getString(R.string.med_restock_invalid_qty)
                    } else {
                        onConfirmRestock(invUnits, noteText.trim(), requestId)
                    }
                }
            )
        },
        dismissButton = {
            MedTextButton(
                text = stringResource(R.string.action_cancel),
                icon = Icons.Default.Close,
                onClick = { if (!busy) onDismiss() }
            )
        }
    )
}
