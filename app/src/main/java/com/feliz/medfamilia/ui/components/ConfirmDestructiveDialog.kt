package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.components.designsystem.MedDangerButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.components.help.ContextualHelpHeaderRow
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme

/**
 * Diálogo global de confirmación para acciones destructivas de MedFamily.
 *
 * Reglas que aplica:
 * - Nunca ejecuta la acción antes de una confirmación explícita.
 * - Cancelar cierra sin tocar datos.
 * - Bloquea pulsaciones repetidas mientras la operación está en curso.
 * - Muestra el elemento afectado y explica las consecuencias.
 * - Permite una segunda confirmación para operaciones especialmente sensibles.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmDestructiveDialog(
    visible: Boolean,
    title: String,
    message: String,
    itemDescription: String? = null,
    consequences: String? = null,
    confirmLabel: String = "",
    cancelLabel: String = "",
    requireSecondConfirmation: Boolean = false,
    helpTopic: HelpTopic? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return

    val resolvedConfirmLabel = confirmLabel.ifBlank { stringResource(R.string.action_delete) }
    val resolvedCancelLabel = cancelLabel.ifBlank { stringResource(R.string.action_cancel) }
    var step by remember(visible) { mutableStateOf(1) }
    var processing by remember(visible) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!processing) onDismiss() },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = MedIcons.Warning,
                contentDescription = null,
                tint = MedTheme.colors.danger,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            if (helpTopic != null && step == 1) {
                ContextualHelpHeaderRow(
                    title = title,
                    topic = helpTopic,
                    titleContent = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                )
            } else {
                Text(
                    text = if (step == 1) title else stringResource(R.string.cdest_extra_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (step == 1) {
                    if (!itemDescription.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(0.8.dp, MedTheme.colors.cardBorder),
                            modifier = Modifier
                                .wrapContentWidth(Alignment.CenterHorizontally)
                                .widthIn(max = 280.dp)
                        ) {
                            Text(
                                text = itemDescription,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!consequences.isNullOrBlank()) {
                        Text(
                            text = consequences,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.cdest_extra_msg),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!itemDescription.isNullOrBlank()) {
                        Text(
                            text = itemDescription,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                MedTextButton(
                    text = if (step == 2 && requireSecondConfirmation) stringResource(R.string.action_back) else resolvedCancelLabel,
                    icon = if (step == 2 && requireSecondConfirmation) MedIcons.Back else MedIcons.Close,
                    enabled = !processing,
                    onClick = {
                        if (step == 2 && requireSecondConfirmation) step = 1 else onDismiss()
                    }
                )
                MedDangerButton(
                    text = if (requireSecondConfirmation && step == 1) stringResource(R.string.action_continue) else resolvedConfirmLabel,
                    icon = if (requireSecondConfirmation && step == 1) MedIcons.Forward else MedIcons.Delete,
                    enabled = !processing,
                    isLoading = processing,
                    onClick = {
                        if (processing) return@MedDangerButton
                        if (requireSecondConfirmation && step == 1) {
                            step = 2
                        } else {
                            processing = true
                            onConfirm()
                        }
                    }
                )
            }
        }
    )
}
