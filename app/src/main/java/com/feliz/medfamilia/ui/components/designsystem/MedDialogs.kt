package com.feliz.medfamilia.ui.components.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme

/** Diálogo estándar del sistema de diseño con cabecera icónica y botones con icono obligatorio. */
@Composable
fun MedConfirmDialog(
    visible: Boolean,
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    icon: ImageVector = MedIcons.Info,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    confirmIcon: ImageVector = MedIcons.Confirm,
    cancelLabel: String = "",
    cancelIcon: ImageVector = MedIcons.Close,
    isDestructive: Boolean = false,
    confirmEnabled: Boolean = true,
    isLoading: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!visible) return

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isDestructive) MedTheme.colors.danger else iconTint
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        },
        confirmButton = {
            if (isDestructive) {
                MedDangerButton(
                    text = confirmLabel,
                    icon = confirmIcon,
                    enabled = confirmEnabled,
                    isLoading = isLoading,
                    onClick = onConfirm
                )
            } else {
                MedPrimaryButton(
                    text = confirmLabel,
                    icon = confirmIcon,
                    enabled = confirmEnabled,
                    isLoading = isLoading,
                    onClick = onConfirm
                )
            }
        },
        dismissButton = {
            MedTextButton(
                text = cancelLabel.ifBlank { stringResource(R.string.action_cancel) },
                icon = cancelIcon,
                enabled = !isLoading,
                onClick = onDismiss
            )
        }
    )
}
