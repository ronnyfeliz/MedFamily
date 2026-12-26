package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedStatusBadge
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.DoseJustificationPolicy
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Diálogo compacto y modernizado de confirmación para revertir el registro de una toma.
 * Conserva exactamente la firma, reglas de negocio y trazabilidad existentes,
 * añadiendo además protección local contra pulsaciones repetidas.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmRevertDialog(
    log: MedicationLog,
    patientName: String,
    medicationName: String,
    responsibleUserName: String,
    onConfirm: (reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    val semantic = MedTheme.colors
    val isDark = MedTheme.isDark
    val fontScale = LocalDensity.current.fontScale
    var confirmSubmitted by remember(log.logId) { mutableStateOf(false) }
    var reasonText by remember(log.logId) { mutableStateOf("") }
    var reasonError by remember(log.logId) { mutableStateOf<String?>(null) }
    val requiredReasonMsg = stringResource(R.string.crev_reason_err_empty)
    val canConfirm = !confirmSubmitted && reasonText.trim().isNotEmpty()

    val (currentStatusLabel, currentStatusIcon, currentStatusTone) = when (log.estado.trim().lowercase()) {
        "tomado" -> Triple(stringResource(R.string.crev_status_taken), MedIcons.CheckCircle, MedBadgeTone.SUCCESS)
        "olvidado", "no_tomado", "no tomado" -> Triple(stringResource(R.string.crev_status_missed), MedIcons.Cancel, MedBadgeTone.DANGER)
        else -> Triple(log.estado.replaceFirstChar { it.uppercase() }, MedIcons.Info, MedBadgeTone.NEUTRAL)
    }

    val formattedDate = remember(log.fecha) { formatRevertDate(log.fecha) }
    val rawTime = log.horaReal?.takeIf { it.isNotBlank() } ?: log.horaProgramada
    val formattedTime = remember(rawTime) { DateTimeUtils.formatTimeForDisplay(rawTime) }
    val dateTimeLabel = remember(formattedDate, formattedTime) {
        listOf(formattedDate, formattedTime).filter { it.isNotBlank() }.joinToString(", ")
    }

    val infoCardBg = lerp(
        MaterialTheme.colorScheme.surface,
        MaterialTheme.colorScheme.surfaceVariant,
        if (isDark) 0.55f else 0.65f
    )

    Dialog(
        onDismissRequest = { if (!confirmSubmitted) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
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
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Encabezado compacto: icono y título centrados + acceso discreto a ayuda
                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(semantic.dangerContainer.copy(alpha = if (isDark) 0.85f else 0.9f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = MedIcons.RestoreAction,
                            contentDescription = null,
                            tint = semantic.danger,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    ContextualHelpIcon(
                        topic = HelpTopic.REVERT_DOSE_ACTION,
                        modifier = Modifier.align(Alignment.TopEnd)
                    )
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.crev_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = stringResource(R.string.crev_msg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(14.dp))

                // Tarjeta informativa compacta con transición visual y detalles reales
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = infoCardBg,
                    border = BorderStroke(0.8.dp, semantic.cardBorder.copy(alpha = 0.75f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.crev_status_change),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                MedStatusBadge(
                                    label = currentStatusLabel,
                                    icon = currentStatusIcon,
                                    tone = currentStatusTone
                                )
                                Icon(
                                    imageVector = MedIcons.Forward,
                                    contentDescription = stringResource(R.string.crev_changes_to_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                MedStatusBadge(
                                    label = stringResource(R.string.crev_status_pending),
                                    icon = MedIcons.Schedule,
                                    tone = MedBadgeTone.INFO
                                )
                            }
                        }

                        HorizontalDivider(color = semantic.subtleDivider)

                        if (patientName.isNotBlank()) {
                            RevertDetailRow(label = stringResource(R.string.crev_lbl_patient), value = patientName)
                        }
                        RevertDetailRow(
                            label = stringResource(R.string.crev_lbl_medication),
                            value = medicationName.ifBlank { stringResource(R.string.crev_lbl_medication) },
                            emphasizeValue = true
                        )
                        if (dateTimeLabel.isNotBlank()) {
                            RevertDetailRow(label = stringResource(R.string.crev_lbl_datetime), value = dateTimeLabel)
                        }
                        if (responsibleUserName.isNotBlank()) {
                            RevertDetailRow(label = stringResource(R.string.crev_lbl_recorded_by), value = responsibleUserName)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = reasonText,
                    onValueChange = { input ->
                        if (input.length <= DoseJustificationPolicy.MAX_REASON_LENGTH) {
                            reasonText = input
                            if (input.isNotBlank()) reasonError = null
                        }
                    },
                    label = { Text(stringResource(R.string.crev_reason_label)) },
                    placeholder = { Text(stringResource(R.string.crev_reason_ph)) },
                    isError = reasonError != null,
                    enabled = !confirmSubmitted,
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    supportingText = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = reasonError ?: stringResource(R.string.crev_reason_hint),
                                color = if (reasonError != null) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${reasonText.trim().length}/${DoseJustificationPolicy.MAX_REASON_LENGTH}")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(14.dp))

                // Botones proporcionados y adaptables al ancho disponible / tamaño de fuente
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackVertically = maxWidth < 260.dp || fontScale >= 1.25f
                    val handleConfirm: () -> Unit = {
                        val trimmed = reasonText.trim()
                        if (trimmed.isEmpty()) {
                            reasonError = requiredReasonMsg
                        } else if (!confirmSubmitted) {
                            confirmSubmitted = true
                            onConfirm(trimmed)
                        }
                    }

                    if (stackVertically) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = handleConfirm,
                                enabled = canConfirm,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = semantic.danger,
                                    contentColor = semantic.onDanger
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                            ) {
                                ActionButtonLabel(
                                    text = stringResource(R.string.crev_btn_revert),
                                    icon = MedIcons.RestoreAction,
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
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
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
                            Button(
                                onClick = handleConfirm,
                                enabled = canConfirm,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = semantic.danger,
                                    contentColor = semantic.onDanger
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            ) {
                                ActionButtonLabel(
                                    text = stringResource(R.string.crev_btn_revert),
                                    icon = MedIcons.RestoreAction,
                                    iconSize = 18.dp,
                                    spacing = 6.dp,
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
private fun RevertDetailRow(
    label: String,
    value: String,
    emphasizeValue: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = if (emphasizeValue) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            fontWeight = if (emphasizeValue) FontWeight.SemiBold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatRevertDate(rawDate: String): String {
    val clean = rawDate.trim()
    if (clean.isEmpty()) return ""
    val iso = DateTimeUtils.parseFlexibleIsoDate(clean) ?: return clean
    return runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("dd/MM/yyyy", AppLocaleManager.activeLocale())) }.getOrDefault(clean)
}
