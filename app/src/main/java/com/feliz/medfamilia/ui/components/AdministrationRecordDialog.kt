package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.AdministrationStatus
import com.feliz.medfamilia.data.model.DoseUnit
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.theme.MedIcons

@Composable
fun AdministrationRecordDialog(
    medicationName: String,
    prescribedQuantity: Double,
    unit: DoseUnit,
    isPrn: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (AdministrationStatus, Double, String, String, String) -> Unit
) {
    var selectedAction by remember { mutableStateOf(AdministrationStatus.TAKEN_AS_PRESCRIBED) }
    var actualQuantityText by remember { mutableStateOf(prescribedQuantity.toString()) }
    var reason by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = { Icon(MedIcons.Medication, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.adm_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isPrn) stringResource(R.string.adm_prn_fmt, medicationName)
                    else stringResource(R.string.adm_prescribed_fmt, medicationName, prescribedQuantity.toString(), unit.label),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )

                if (!isPrn) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedAction == AdministrationStatus.TAKEN_AS_PRESCRIBED,
                            onClick = { selectedAction = AdministrationStatus.TAKEN_AS_PRESCRIBED },
                            label = { Text(stringResource(R.string.adm_chip_prescribed), style = MaterialTheme.typography.labelSmall) }
                        )
                        FilterChip(
                            selected = selectedAction == AdministrationStatus.TAKEN_DIFFERENT_DOSE,
                            onClick = { selectedAction = AdministrationStatus.TAKEN_DIFFERENT_DOSE },
                            label = { Text(stringResource(R.string.adm_chip_different), style = MaterialTheme.typography.labelSmall) }
                        )
                        FilterChip(
                            selected = selectedAction == AdministrationStatus.NOT_TAKEN,
                            onClick = { selectedAction = AdministrationStatus.NOT_TAKEN },
                            label = { Text(stringResource(R.string.adm_chip_not_taken), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                if (isPrn || selectedAction == AdministrationStatus.TAKEN_DIFFERENT_DOSE) {
                    OutlinedTextField(
                        value = actualQuantityText,
                        onValueChange = { actualQuantityText = it },
                        label = { Text(stringResource(R.string.adm_actual_qty_fmt, unit.label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (isPrn || selectedAction != AdministrationStatus.TAKEN_AS_PRESCRIBED) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(stringResource(if (isPrn) R.string.adm_reason_symptom else R.string.adm_reason)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.adm_notes_opt)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            MedPrimaryButton(
                text = stringResource(R.string.adm_btn_save),
                icon = MedIcons.Confirm,
                onClick = {
                    val qty = when {
                        selectedAction == AdministrationStatus.NOT_TAKEN -> 0.0
                        selectedAction == AdministrationStatus.TAKEN_AS_PRESCRIBED && !isPrn -> prescribedQuantity
                        else -> actualQuantityText.replace(",", ".").toDoubleOrNull() ?: prescribedQuantity
                    }
                    onConfirm(
                        if (isPrn) AdministrationStatus.TAKEN_AS_PRESCRIBED else selectedAction,
                        qty,
                        if (isPrn) "" else reason.trim(),
                        if (isPrn) reason.trim() else "",
                        notes.trim()
                    )
                }
            )
        },
        dismissButton = {
            MedTextButton(text = stringResource(R.string.action_cancel), icon = MedIcons.Close, onClick = onDismiss)
        }
    )
}
