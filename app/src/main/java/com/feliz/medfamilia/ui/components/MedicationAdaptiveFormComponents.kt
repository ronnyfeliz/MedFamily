package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.components.designsystem.MedDangerButton
import com.feliz.medfamilia.ui.components.designsystem.MedOutlinedButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AdministrationFrequencyType
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.MedicationFormSpec

/**
 * Diálogo obligatorio de confirmación antes de marcar un medicamento como agotado.
 * Nunca elimina el registro ni su historial.
 */
@Composable
fun ConfirmOutOfStockDialog(
    visible: Boolean,
    medicationName: String,
    currentStockLabel: String,
    treatmentName: String = "",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        icon = {
            Icon(
                imageVector = MedIcons.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.medform_oos_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            val medLine = stringResource(R.string.medform_oos_med_fmt, medicationName.ifBlank { stringResource(R.string.medform_oos_fallback) })
            val trLine = if (treatmentName.isNotBlank()) stringResource(R.string.medform_oos_tr_fmt, treatmentName) else ""
            val stockLine = if (currentStockLabel.isNotBlank()) stringResource(R.string.medform_oos_stock_fmt, currentStockLabel) else ""
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = medLine + trLine + stockLine,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(R.string.medform_oos_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            MedDangerButton(
                text = stringResource(R.string.action_confirm_upper),
                icon = MedIcons.Warning,
                onClick = onConfirm
            )
        },
        dismissButton = {
            MedTextButton(
                text = stringResource(R.string.action_cancel),
                icon = MedIcons.Close,
                onClick = onDismiss
            )
        }
    )
}

/**
 * Campos adaptativos separados claramente:
 * 1) Concentración
 * 2) Dosis administrada por toma (+ unidad)
 * 3) Cantidad consumida del inventario por toma (+ unidad)
 * 4) Vía de administración e instrucciones especiales
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MedicationDoseDetailsSection(
    formKey: String,
    concentracion: String,
    onConcentracionChange: (String) -> Unit,
    dosisText: String,
    onDosisTextChange: (String) -> Unit,
    dosisUnidad: String,
    onDosisUnidadChange: (String) -> Unit,
    cantidadPorTomaText: String,
    onCantidadPorTomaTextChange: (String) -> Unit,
    dispenseUnit: String,
    onDispenseUnitChange: (String) -> Unit,
    viaAdministracion: String,
    onViaAdministracionChange: (String) -> Unit,
    instruccionesEspeciales: String,
    onInstruccionesEspecialesChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = remember(formKey) { MedicationFormSpec.profileFor(formKey) }
    var routeExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f),
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = MedIcons.Medication,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.medform_dose_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.medform_dose_sub_fmt, profile.categoryLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (profile.showConcentrationField) {
                OutlinedTextField(
                    value = concentracion,
                    onValueChange = onConcentracionChange,
                    label = { Text(stringResource(R.string.medform_conc_label)) },
                    placeholder = { Text(profile.concentrationHint) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }

            ExposedDropdownMenuBox(
                expanded = routeExpanded,
                onExpandedChange = { routeExpanded = it }
            ) {
                OutlinedTextField(
                    value = viaAdministracion.ifBlank { profile.defaultRoute },
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.medform_route_label)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = routeExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = routeExpanded,
                    onDismissRequest = { routeExpanded = false }
                ) {
                    profile.routeOptions.forEach { route ->
                        DropdownMenuItem(
                            text = { Text(route) },
                            onClick = {
                                onViaAdministracionChange(route)
                                routeExpanded = false
                            }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.medform_dose_per_hdr),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                OutlinedTextField(
                    value = dosisText,
                    onValueChange = onDosisTextChange,
                    label = { Text(stringResource(R.string.medform_qty_unit_fmt, dosisUnidad.ifBlank { profile.defaultDoseUnit })) },
                    placeholder = {
                        Text(stringResource(if (profile.supportsFreeInstructionAmount) R.string.medform_qty_ph_free else R.string.medform_qty_ph_num))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (profile.allowsDecimal) KeyboardType.Decimal else KeyboardType.Number
                    )
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    profile.doseUnitOptions.forEach { unit ->
                        FilterChip(
                            selected = dosisUnidad.equals(unit, ignoreCase = true),
                            onClick = { onDosisUnidadChange(unit) },
                            label = { Text(unit, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.medform_inv_cons_hdr),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(R.string.medform_inv_cons_sub),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = cantidadPorTomaText,
                    onValueChange = onCantidadPorTomaTextChange,
                    label = { Text(stringResource(R.string.medform_deduct_label_fmt, dispenseUnit.ifBlank { profile.defaultConsumptionUnit })) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (profile.allowsDecimal) KeyboardType.Decimal else KeyboardType.Number
                    )
                )
                if (profile.consumptionUnitOptions.size > 1) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        profile.consumptionUnitOptions.forEach { unit ->
                            FilterChip(
                                selected = dispenseUnit.equals(unit, ignoreCase = true),
                                onClick = { onDispenseUnitChange(unit) },
                                label = { Text(unit, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = instruccionesEspeciales,
                onValueChange = onInstruccionesEspecialesChange,
                label = { Text(stringResource(R.string.medform_instr_label)) },
                placeholder = {
                    Text(
                        stringResource(
                            if (profile.supportsFreeInstructionAmount) R.string.medform_instr_ph_free
                            else R.string.medform_instr_ph_std
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp)
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ) {
                Text(
                    text = stringResource(R.string.medform_disclaimer),
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

/**
 * Sección adaptable para cantidad total disponible en inventario (admite decimales
 * y selector de unidad acorde a la presentación).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicationInventorySection(
    formKey: String,
    inventoryUnit: String,
    onInventoryUnitChange: (String) -> Unit,
    stockActualText: String,
    onStockActualTextChange: (String) -> Unit,
    stockMinimoText: String,
    onStockMinimoTextChange: (String) -> Unit,
    stockInicialText: String? = null,
    onStockInicialTextChange: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val profile = remember(formKey) { MedicationFormSpec.profileFor(formKey) }
    val unitLabel = inventoryUnit.ifBlank { profile.defaultInventoryUnit }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f),
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = MedIcons.Stock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.medform_inv_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.medform_inv_sub_fmt, unitLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (profile.inventoryUnitOptions.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    profile.inventoryUnitOptions.forEach { unit ->
                        FilterChip(
                            selected = unitLabel.equals(unit, ignoreCase = true),
                            onClick = { onInventoryUnitChange(unit) },
                            label = { Text(unit, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            val keyboardType = if (profile.allowsDecimal) KeyboardType.Decimal else KeyboardType.Number
            if (stockInicialText != null && onStockInicialTextChange != null) {
                OutlinedTextField(
                    value = stockInicialText,
                    onValueChange = onStockInicialTextChange,
                    label = { Text(stringResource(R.string.medform_initial_qty_fmt, unitLabel)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = stockActualText,
                    onValueChange = onStockActualTextChange,
                    label = { Text(stringResource(R.string.medform_avail_qty_fmt, unitLabel)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType)
                )
                OutlinedTextField(
                    value = stockMinimoText,
                    onValueChange = onStockMinimoTextChange,
                    label = { Text(stringResource(R.string.medform_min_alert_fmt, unitLabel)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType)
                )
            }
        }
    }
}

/**
 * Selector estructurado de frecuencia de administración con las 12 frecuencias
 * predefinidas más opción puntual / sin frecuencia periódica, motivo/restricciones
 * para uso según necesidad (PRN) y configuración personalizada de intervalo y días.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MedicationFrequencySelectorCard(
    frequencyType: AdministrationFrequencyType,
    onFrequencyTypeChange: (AdministrationFrequencyType) -> Unit,
    customIntervalMode: String, // "hours" | "days"
    onCustomIntervalModeChange: (String) -> Unit,
    customIntervalValue: String,
    onCustomIntervalValueChange: (String) -> Unit,
    customSelectedDays: Set<String>,
    onCustomSelectedDaysChange: (Set<String>) -> Unit,
    prnReason: String,
    onPrnReasonChange: (String) -> Unit,
    prnRestrictions: String,
    onPrnRestrictionsChange: (String) -> Unit,
    onApplySuggestedClockTimes: ((startTimeHhMm: String) -> Unit)? = null,
    initialStartTime: String = "08:00",
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val normalizedInitialStart = remember(initialStartTime) {
        com.feliz.medfamilia.util.DateTimeUtils.normalizeHourMinute(initialStartTime) ?: "08:00"
    }
    var baseStartTime by remember(normalizedInitialStart) { mutableStateOf(normalizedInitialStart) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f),
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = MedIcons.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.medform_freq_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = frequencyType.shortHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = it }
            ) {
                OutlinedTextField(
                    value = frequencyType.label,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.medform_freq_select)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    AdministrationFrequencyType.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(option.label, fontWeight = FontWeight.Medium)
                                    Text(
                                        option.shortHint,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                onFrequencyTypeChange(option)
                                expanded = false
                            }
                        )
                    }
                }
            }

            if (frequencyType == AdministrationFrequencyType.CUSTOM) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.medform_custom_interval),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = customIntervalMode == "hours",
                            onClick = { onCustomIntervalModeChange("hours") },
                            label = { Text(stringResource(R.string.medform_by_hours)) }
                        )
                        FilterChip(
                            selected = customIntervalMode == "days",
                            onClick = { onCustomIntervalModeChange("days") },
                            label = { Text(stringResource(R.string.medform_by_days)) }
                        )
                    }
                    OutlinedTextField(
                        value = customIntervalValue,
                        onValueChange = onCustomIntervalValueChange,
                        label = {
                            Text(stringResource(if (customIntervalMode == "days") R.string.medform_every_days else R.string.medform_every_hours))
                        },
                        placeholder = { Text(stringResource(if (customIntervalMode == "days") R.string.medform_eg_3 else R.string.medform_eg_10)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    Text(
                        text = stringResource(R.string.medform_specific_days),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MedicationFormSpec.WEEK_DAYS.forEach { day ->
                            val selected = day in customSelectedDays
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onCustomSelectedDaysChange(
                                        if (selected) customSelectedDays - day else customSelectedDays + day
                                    )
                                },
                                label = { Text(MedicationFormSpec.weekDayDisplayLabel(day)) }
                            )
                        }
                    }
                }
            }

            if (frequencyType == AdministrationFrequencyType.AS_NEEDED) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = prnReason,
                        onValueChange = onPrnReasonChange,
                        label = { Text(stringResource(R.string.medform_prn_reason)) },
                        placeholder = { Text(stringResource(R.string.medform_prn_reason_ph)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = prnRestrictions,
                        onValueChange = onPrnRestrictionsChange,
                        label = { Text(stringResource(R.string.medform_prn_limit)) },
                        placeholder = { Text(stringResource(R.string.medform_prn_limit_ph)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = stringResource(R.string.medform_prn_note),
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            if (frequencyType == AdministrationFrequencyType.ONE_TIME) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = stringResource(R.string.medform_onetime_note),
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            if (frequencyType.requiresPeriodicSchedules && onApplySuggestedClockTimes != null) {
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MedTimeSelectorField(
                        label = stringResource(R.string.medform_first_dose),
                        timeHhMm = baseStartTime,
                        onTimeSelected = { baseStartTime = it },
                        dialogTitle = stringResource(R.string.medform_first_dose_title),
                        modifier = Modifier.weight(1f)
                    )
                    MedOutlinedButton(
                        text = stringResource(R.string.medform_gen_times),
                        icon = MedIcons.Schedule,
                        onClick = { onApplySuggestedClockTimes(baseStartTime) }
                    )
                }
            }
        }
    }
}

/**
 * Diálogo de confirmación antes de sobrescribir horarios existentes o editados manualmente
 * al pulsar «Generar horas».
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmReplaceSchedulesDialog(
    currentCount: Int,
    generatedTimes: List<String>,
    windowMinutes: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    currentTimes: List<String> = emptyList()
) {
    val semantic = MedTheme.colors
    val isDark = MedTheme.isDark
    val fontScale = LocalDensity.current.fontScale
    var confirmSubmitted by remember(currentCount, currentTimes, generatedTimes, windowMinutes) { mutableStateOf(false) }

    val formattedCurrentTimes = remember(currentTimes) {
        currentTimes.mapNotNull { raw ->
            val trimmed = raw.trim()
            if (trimmed.isBlank()) null else DateTimeUtils.formatTimeForDisplay(trimmed)
        }
    }
    val formattedTimes = remember(generatedTimes) {
        generatedTimes.map { DateTimeUtils.formatTimeForDisplay(it) }
    }
    val summaryBg = lerp(
        MaterialTheme.colorScheme.surface,
        MaterialTheme.colorScheme.surfaceVariant,
        if (isDark) 0.55f else 0.65f
    )
    val resolvedCurrentCount = maxOf(currentCount, formattedCurrentTimes.size)
    val currentLabel = pluralStringResource(R.plurals.medform_current_schedules_label, resolvedCurrentCount)
    val newLabel = pluralStringResource(R.plurals.medform_new_schedules_label, formattedTimes.size)

    Dialog(
        onDismissRequest = { if (!confirmSubmitted) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semantic.cardBorder.copy(alpha = 0.7f)),
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(semantic.infoContainer.copy(alpha = if (isDark) 0.85f else 0.9f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MedIcons.Schedule,
                        contentDescription = null,
                        tint = semantic.info,
                        modifier = Modifier.size(25.dp)
                    )
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.medform_replace_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = stringResource(R.string.medform_replace_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = summaryBg,
                    border = BorderStroke(0.8.dp, semantic.cardBorder.copy(alpha = 0.75f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = currentLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                CircularCounterBadge(
                                    count = resolvedCurrentCount,
                                    tone = CounterBadgeTone.WARNING,
                                    size = CounterBadgeSize.STANDARD,
                                    showZero = true
                                )
                            }

                            if (formattedCurrentTimes.isNotEmpty()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    formattedCurrentTimes.forEach { formattedTime ->
                                        SchedulePreviewTimeChip(
                                            formattedTime = formattedTime,
                                            iconTint = semantic.warning
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = semantic.subtleDivider)

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = newLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                CircularCounterBadge(
                                    count = formattedTimes.size,
                                    tone = CounterBadgeTone.TEAL,
                                    size = CounterBadgeSize.STANDARD,
                                    showZero = true
                                )
                            }

                            if (formattedTimes.isNotEmpty()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    formattedTimes.forEach { formattedTime ->
                                        SchedulePreviewTimeChip(
                                            formattedTime = formattedTime,
                                            iconTint = semantic.info
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = semantic.subtleDivider)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = MedIcons.Timer,
                                contentDescription = null,
                                tint = semantic.info,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.medform_window_fmt, windowMinutes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = MedIcons.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.medform_history_kept),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(16.dp))

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackVertically = maxWidth < 276.dp || fontScale >= 1.15f
                    val handleConfirm: () -> Unit = {
                        if (!confirmSubmitted) {
                            confirmSubmitted = true
                            onConfirm()
                        }
                    }

                    if (stackVertically) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = handleConfirm,
                                enabled = !confirmSubmitted,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                            ) {
                                ActionButtonLabel(
                                    text = stringResource(R.string.action_confirm_upper),
                                    icon = MedIcons.Confirm,
                                    iconSize = 18.dp,
                                    spacing = 6.dp,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            OutlinedButton(
                                onClick = onDismiss,
                                enabled = !confirmSubmitted,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                            ) {
                                ActionButtonLabel(
                                    text = stringResource(R.string.action_cancel),
                                    icon = MedIcons.Close,
                                    iconSize = 17.dp,
                                    spacing = 6.dp,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                enabled = !confirmSubmitted,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            ) {
                                ActionButtonLabel(
                                    text = stringResource(R.string.action_cancel),
                                    icon = MedIcons.Close,
                                    iconSize = 16.dp,
                                    spacing = 5.dp,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Button(
                                onClick = handleConfirm,
                                enabled = !confirmSubmitted,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            ) {
                                ActionButtonLabel(
                                    text = stringResource(R.string.action_confirm_upper),
                                    icon = MedIcons.Confirm,
                                    iconSize = 16.dp,
                                    spacing = 5.dp,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SchedulePreviewTimeChip(
    formattedTime: String,
    iconTint: Color
) {
    val semantic = MedTheme.colors
    val isDark = MedTheme.isDark
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            0.9.dp,
            semantic.cardBorder.copy(alpha = if (isDark) 0.8f else 0.95f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = MedIcons.Schedule,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
