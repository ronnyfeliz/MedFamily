package com.feliz.medfamilia.ui.components.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.theme.MedDimens
import com.feliz.medfamilia.ui.theme.MedIcons

/** Indicador de carga uniforme con mensaje contextual. */
@Composable
fun MedLoadingState(
    modifier: Modifier = Modifier,
    message: String = ""
) {
    val resolvedMessage = message.ifBlank { stringResource(R.string.ds_loading) }
    Box(
        modifier = modifier.padding(MedDimens.spaceXl),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MedDimens.spaceMd)
        ) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp
            )
            Text(
                text = resolvedMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Estado vacío estandarizado con icono vectorial, jerarquía visual clara y acción opcional. */
@Composable
fun MedEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    onAction: (() -> Unit)? = null
) {
    Box(
        modifier = modifier.padding(MedDimens.spaceXl),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MedDimens.spaceSm)
        ) {
            Box(
                modifier = Modifier
                    .size(MedDimens.emptyStateIconBox)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(Modifier.height(6.dp))
                MedPrimaryButton(
                    text = actionLabel,
                    icon = actionIcon ?: MedIcons.Refresh,
                    onClick = onAction
                )
            }
        }
    }
}

/** Estado de falta de conectividad consistente en toda la aplicación. */
@Composable
fun MedOfflineState(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "",
    subtitle: String = ""
) {
    MedEmptyState(
        icon = MedIcons.Offline,
        title = title.ifBlank { stringResource(R.string.ds_offline_title) },
        subtitle = subtitle.ifBlank { stringResource(R.string.ds_offline_sub) },
        modifier = modifier,
        iconTint = MaterialTheme.colorScheme.error,
        actionLabel = stringResource(R.string.action_retry),
        actionIcon = MedIcons.Refresh,
        onAction = onRetry
    )
}

/** Banner informativo, de éxito, advertencia o error que combina color e icono vectorial. */
@Composable
fun MedMessageBanner(
    message: String,
    modifier: Modifier = Modifier,
    tone: MedBadgeTone = MedBadgeTone.INFO,
    icon: ImageVector? = null,
    onDismiss: (() -> Unit)? = null
) {
    val (bgColor, fgColor) = medTonePalette(tone)
    val resolvedIcon = icon ?: when (tone) {
        MedBadgeTone.SUCCESS -> MedIcons.CheckCircle
        MedBadgeTone.WARNING -> MedIcons.Warning
        MedBadgeTone.DANGER -> MedIcons.Error
        else -> MedIcons.Info
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = bgColor,
        contentColor = fgColor,
        border = BorderStroke(0.8.dp, fgColor.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = resolvedIcon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = fgColor,
                modifier = Modifier.weight(1f)
            )
            if (onDismiss != null) {
                MedIconButton(
                    icon = MedIcons.Close,
                    contentDescription = stringResource(R.string.ds_dismiss_banner_cd),
                    tint = fgColor,
                    onClick = onDismiss,
                    iconSize = 18.dp
                )
            }
        }
    }
}
