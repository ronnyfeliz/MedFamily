package com.feliz.medfamilia.ui.components.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.ui.theme.MedDimens
import com.feliz.medfamilia.ui.theme.MedTheme

@Composable
private fun MedButtonContent(
    text: String,
    icon: ImageVector,
    isLoading: Boolean = false,
    iconSize: Dp = MedDimens.iconSm,
    textStyle: TextStyle = MaterialTheme.typography.labelLarge
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MedDimens.spaceSm)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(iconSize),
                strokeWidth = 2.dp,
                color = LocalContentColor.current
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(iconSize)
            )
        }
        Text(
            text = text,
            style = textStyle,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Botón principal de acción con icono vectorial obligatorio y altura táctil accesible. */
@Composable
fun MedPrimaryButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    shape: Shape = MaterialTheme.shapes.medium,
    colors: ButtonColors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary
    ),
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
) {
    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        modifier = modifier.defaultMinSize(minHeight = MedDimens.buttonMinHeight),
        shape = shape,
        colors = colors,
        contentPadding = contentPadding
    ) {
        MedButtonContent(text = text, icon = icon, isLoading = isLoading)
    }
}

/** Botón secundario tonal con icono vectorial obligatorio. */
@Composable
fun MedSecondaryButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    shape: Shape = MaterialTheme.shapes.medium,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 11.dp)
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled && !isLoading,
        modifier = modifier.defaultMinSize(minHeight = MedDimens.buttonMinHeight),
        shape = shape,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ),
        contentPadding = contentPadding
    ) {
        MedButtonContent(text = text, icon = icon, isLoading = isLoading)
    }
}

/** Botón delineado adaptativo para acciones alternativas o filtros. */
@Composable
fun MedOutlinedButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    shape: Shape = MaterialTheme.shapes.medium,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    contentColor: Color = MaterialTheme.colorScheme.primary,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 11.dp)
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !isLoading,
        modifier = modifier.defaultMinSize(minHeight = MedDimens.buttonMinHeight),
        shape = shape,
        border = BorderStroke(MedDimens.borderWidth, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
        contentPadding = contentPadding
    ) {
        MedButtonContent(text = text, icon = icon, isLoading = isLoading)
    }
}

/** Botón de texto con icono vectorial para diálogos y acciones secundarias. */
@Composable
fun MedTextButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.primary
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minHeight = MedDimens.compactButtonMinHeight),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.textButtonColors(contentColor = contentColor)
    ) {
        MedButtonContent(
            text = text,
            icon = icon,
            iconSize = MedDimens.iconXs,
            textStyle = MaterialTheme.typography.labelLarge
        )
    }
}

/** Botón destructivo de alto contraste para acciones irreversibles o de eliminación. */
@Composable
fun MedDangerButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    shape: Shape = MaterialTheme.shapes.medium
) {
    val palette = MedTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        modifier = modifier.defaultMinSize(minHeight = MedDimens.buttonMinHeight),
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.danger,
            contentColor = palette.onDanger
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
    ) {
        MedButtonContent(text = text, icon = icon, isLoading = isLoading)
    }
}

/** Botón de icono compacto que garantiza descripción accesible y área táctil mínima de 48 dp. */
@Composable
fun MedIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    containerColor: Color = Color.Transparent,
    iconSize: Dp = MedDimens.iconMd
) {
    if (containerColor == Color.Transparent) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier
                .defaultMinSize(minWidth = MedDimens.touchTargetMin, minHeight = MedDimens.touchTargetMin)
                .semantics { this.contentDescription = contentDescription }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    } else {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = containerColor,
            modifier = modifier
                .defaultMinSize(minWidth = MedDimens.touchTargetMin, minHeight = MedDimens.touchTargetMin)
        ) {
            Box(contentAlignment = Alignment.Center) {
                IconButton(onClick = onClick, enabled = enabled) {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDescription,
                        tint = tint,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
        }
    }
}
