package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.SettingsManager

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OutOfScheduleDoseDialog(
    medicationName: String,
    scheduledFecha: String,
    horaProgramada: String,
    ventanaInicio: String,
    ventanaFin: String,
    initialCurrentTime: String = DateTimeUtils.normalizeHourMinute(DateTimeUtils.getCurrentTimeString()) ?: "08:00",
    onConfirmActualTime: (actualTimeHhMm: String, reason: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val use24Hour = remember { SettingsManager.is24HourClock(context) }
    var confirmedOutOfSchedule by remember { mutableStateOf(false) }
    var actualTimeHhMm by remember { mutableStateOf(DateTimeUtils.normalizeHourMinute(initialCurrentTime) ?: "08:00") }
    var reasonText by remember { mutableStateOf("") }
    var reasonError by remember { mutableStateOf<String?>(null) }

    val startLabel = DateTimeUtils.formatTimeForDisplay(ventanaInicio.ifBlank { horaProgramada }, use24Hour)
    val endLabel = if (ventanaFin.isNotBlank() && ventanaFin != horaProgramada) {
        " - ${DateTimeUtils.formatTimeForDisplay(ventanaFin, use24Hour)}"
    } else ""

    if (!confirmedOutOfSchedule) {
        val currentTimeLabel = DateTimeUtils.formatTimeForDisplay(initialCurrentTime, use24Hour)
        val palette = MedTheme.colors
        AlertDialog(
            onDismissRequest = onDismiss,
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                Surface(
                    shape = CircleShape,
                    color = palette.warningContainer,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = palette.warning,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            },
            title = {
                Text(
                    text = stringResource(R.string.oos_confirm_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val confirmPrefix = stringResource(R.string.oos_confirm_prefix)
                    val confirmSuffix = stringResource(R.string.oos_confirm_suffix)
                    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
                    Text(
                        text = buildAnnotatedString {
                            append(confirmPrefix)
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = onSurfaceColor)) {
                                append(medicationName)
                            }
                            append(confirmSuffix)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(0.8.dp, palette.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = MedIcons.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.oos_lbl_scheduled),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "$startLabel$endLabel",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            HorizontalDivider(color = palette.subtleDivider)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccessTime,
                                    contentDescription = null,
                                    tint = palette.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.oos_lbl_current),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = currentTimeLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.warning
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.oos_question),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = stringResource(R.string.oos_note),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    MedTextButton(
                        text = stringResource(R.string.action_cancel),
                        icon = MedIcons.Close,
                        onClick = onDismiss
                    )
                    MedPrimaryButton(
                        text = stringResource(R.string.action_confirm_upper),
                        icon = MedIcons.Confirm,
                        onClick = { confirmedOutOfSchedule = true }
                    )
                }
            }
        )
    } else {
        val normalizedSelected = DateTimeUtils.normalizeHourMinute(actualTimeHhMm) ?: initialCurrentTime
        val previewOutside = DateTimeUtils.isOutsideScheduleWindow(
            fechaLog = scheduledFecha,
            horaReal = normalizedSelected,
            horaProgramada = horaProgramada,
            ventanaInicio = ventanaInicio,
            ventanaFin = ventanaFin
        )
        val canConfirm = !previewOutside || reasonText.trim().isNotBlank()

        AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Icon(
                    imageVector = Icons.Default.AccessTime,
                    contentDescription = null,
                    tint = if (previewOutside) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = stringResource(if (previewOutside) R.string.oos_title_outside else R.string.oos_title_actual),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.oos_body_fmt, medicationName, "$startLabel$endLabel"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    MedTimeSelectorField(
                        label = stringResource(R.string.oos_field_time),
                        timeHhMm = normalizedSelected,
                        onTimeSelected = { picked ->
                            actualTimeHhMm = picked
                            reasonError = null
                        },
                        dialogTitle = stringResource(R.string.oos_dialog_pick_time),
                        showCurrentTimeShortcut = true,
                        supportingText = if (previewOutside) {
                            stringResource(R.string.oos_hint_outside, "$startLabel$endLabel")
                        } else {
                            stringResource(R.string.oos_hint_inside)
                        }
                    )

                    if (previewOutside) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.oos_required_banner),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        OutlinedTextField(
                            value = reasonText,
                            onValueChange = { input ->
                                if (input.length <= 250) {
                                    reasonText = input
                                    if (input.isNotBlank()) reasonError = null
                                }
                            },
                            label = { Text(stringResource(R.string.oos_reason_label)) },
                            placeholder = { Text(stringResource(R.string.oos_reason_ph)) },
                            isError = reasonError != null,
                            supportingText = {
                                Text(
                                    text = reasonError ?: stringResource(R.string.oos_reason_support_fmt, reasonText.length),
                                    color = if (reasonError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Spacer(Modifier.height(2.dp))
                    }
                }
            },
            confirmButton = {
                MedPrimaryButton(
                    text = stringResource(R.string.action_confirm_upper),
                    icon = MedIcons.Confirm,
                    enabled = canConfirm,
                    onClick = {
                        val trimmedReason = reasonText.trim()
                        if (previewOutside && trimmedReason.isBlank()) {
                            reasonError = context.getString(R.string.oos_reason_err)
                            return@MedPrimaryButton
                        }
                        onConfirmActualTime(
                            normalizedSelected,
                            if (previewOutside) trimmedReason else null
                        )
                    }
                )
            },
            dismissButton = {
                MedTextButton(text = stringResource(R.string.action_cancel), icon = MedIcons.Close, onClick = onDismiss)
            }
        )
    }
}
