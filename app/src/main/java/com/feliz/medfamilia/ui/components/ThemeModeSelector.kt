package com.feliz.medfamilia.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.theme.MedBrandBlue
import com.feliz.medfamilia.ui.theme.MedBrandDeepBlue
import com.feliz.medfamilia.ui.theme.MedBrandEmerald
import com.feliz.medfamilia.ui.theme.MedBrandSky
import com.feliz.medfamilia.ui.theme.MedBrandSlateBlue
import com.feliz.medfamilia.ui.theme.MedBrandTurquoise
import com.feliz.medfamilia.ui.theme.MedCloud
import com.feliz.medfamilia.ui.theme.MedDimens
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedInk
import com.feliz.medfamilia.ui.theme.MedMist
import com.feliz.medfamilia.ui.theme.MedNightBg
import com.feliz.medfamilia.ui.theme.MedNightOnSurface
import com.feliz.medfamilia.ui.theme.MedNightOnSurfaceVariant
import com.feliz.medfamilia.ui.theme.MedNightOutlineVariant
import com.feliz.medfamilia.ui.theme.MedNightSurface
import com.feliz.medfamilia.ui.theme.MedTheme

private enum class ThemePreviewKind { LIGHT, DARK, SYSTEM }

private data class ThemeModeOption(
    val mode: String,
    val labelRes: Int,
    val icon: ImageVector,
    val previewKind: ThemePreviewKind
)

private val ThemeModeOptions = listOf(
    ThemeModeOption(
        mode = "light",
        labelRes = R.string.settings_theme_light_sub,
        icon = MedIcons.LightMode,
        previewKind = ThemePreviewKind.LIGHT
    ),
    ThemeModeOption(
        mode = "dark",
        labelRes = R.string.settings_theme_dark_sub,
        icon = MedIcons.DarkMode,
        previewKind = ThemePreviewKind.DARK
    ),
    ThemeModeOption(
        mode = "system",
        labelRes = R.string.settings_theme_system_short,
        icon = MedIcons.Settings,
        previewKind = ThemePreviewKind.SYSTEM
    )
)

/**
 * Selector visual compacto de tema (Claro, Oscuro, Sistema) con miniaturas
 * nativas de Compose construidas sobre la paleta oficial de MedFamily.
 */
@Composable
fun ThemeModeSelector(
    selectedMode: String,
    onSelectMode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val normalizedSelected = if (selectedMode == "dark" || selectedMode == "light") {
        selectedMode
    } else {
        "system"
    }
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val useHorizontal = maxWidth >= 276.dp && fontScale < 1.35f

        if (useHorizontal) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeModeOptions.forEach { option ->
                    ThemeModeCard(
                        option = option,
                        isSelected = normalizedSelected == option.mode,
                        compactHorizontal = false,
                        onClick = { onSelectMode(option.mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeModeOptions.forEach { option ->
                    ThemeModeCard(
                        option = option,
                        isSelected = normalizedSelected == option.mode,
                        compactHorizontal = true,
                        onClick = { onSelectMode(option.mode) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeModeCard(
    option: ThemeModeOption,
    isSelected: Boolean,
    compactHorizontal: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MedTheme.isDark
    val targetBorderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val targetContainerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.36f else 0.44f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val targetContentColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val targetBorderWidth = if (isSelected) 2.dp else 1.dp

    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = tween(durationMillis = 180),
        label = "themeCardBorderColor"
    )
    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = tween(durationMillis = 180),
        label = "themeCardContainerColor"
    )
    val contentColor by animateColorAsState(
        targetValue = targetContentColor,
        animationSpec = tween(durationMillis = 180),
        label = "themeCardContentColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = targetBorderWidth,
        animationSpec = tween(durationMillis = 180),
        label = "themeCardBorderWidth"
    )

    val cardShape = RoundedCornerShape(14.dp)
    val label = stringResource(option.labelRes)

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = MedDimens.touchTargetMin)
            .clip(cardShape)
            .selectable(
                selected = isSelected,
                onClick = onClick,
                role = Role.RadioButton
            ),
        shape = cardShape,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        if (compactHorizontal) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThemeMiniPreview(
                    kind = option.previewKind,
                    isSelected = isSelected,
                    showCornerBadge = false,
                    modifier = Modifier
                        .width(74.dp)
                        .height(44.dp)
                )
                Icon(
                    imageVector = option.icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else contentColor,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                ThemeSelectionDot(isSelected = isSelected)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeMiniPreview(
                    kind = option.previewKind,
                    isSelected = isSelected,
                    showCornerBadge = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeSelectionDot(
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    if (isSelected) {
        Box(
            modifier = modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = MedIcons.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                .border(
                    width = 1.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                    shape = CircleShape
                )
        )
    }
}

@Composable
private fun ThemeMiniPreview(
    kind: ThemePreviewKind,
    isSelected: Boolean,
    showCornerBadge: Boolean,
    modifier: Modifier = Modifier
) {
    val previewShape = RoundedCornerShape(10.dp)
    val previewBorder = when (kind) {
        ThemePreviewKind.LIGHT -> MedCloud
        ThemePreviewKind.DARK -> MedNightOutlineVariant
        ThemePreviewKind.SYSTEM -> MaterialTheme.colorScheme.outlineVariant
    }

    Box(
        modifier = modifier
            .clip(previewShape)
            .border(0.8.dp, previewBorder, previewShape)
    ) {
        when (kind) {
            ThemePreviewKind.LIGHT -> ThemePreviewSurface(
                background = MedMist,
                cardBg = Color.White,
                primaryAccent = MedBrandDeepBlue,
                secondaryAccent = MedBrandEmerald,
                iconAccent = MedBrandBlue,
                textPrimary = MedInk.copy(alpha = 0.72f),
                textSecondary = MedBrandSlateBlue.copy(alpha = 0.44f),
                cardBorder = MedCloud
            )

            ThemePreviewKind.DARK -> ThemePreviewSurface(
                background = MedNightBg,
                cardBg = MedNightSurface,
                primaryAccent = MedBrandSky,
                secondaryAccent = MedBrandTurquoise,
                iconAccent = MedBrandSky,
                textPrimary = MedNightOnSurface.copy(alpha = 0.88f),
                textSecondary = MedNightOnSurfaceVariant.copy(alpha = 0.56f),
                cardBorder = MedNightOutlineVariant
            )

            ThemePreviewKind.SYSTEM -> {
                Row(modifier = Modifier.fillMaxSize()) {
                    ThemePreviewSurface(
                        background = MedMist,
                        cardBg = Color.White,
                        primaryAccent = MedBrandDeepBlue,
                        secondaryAccent = MedBrandEmerald,
                        iconAccent = MedBrandBlue,
                        textPrimary = MedInk.copy(alpha = 0.72f),
                        textSecondary = MedBrandSlateBlue.copy(alpha = 0.44f),
                        cardBorder = MedCloud,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f))
                    )
                    ThemePreviewSurface(
                        background = MedNightBg,
                        cardBg = MedNightSurface,
                        primaryAccent = MedBrandSky,
                        secondaryAccent = MedBrandTurquoise,
                        iconAccent = MedBrandSky,
                        textPrimary = MedNightOnSurface.copy(alpha = 0.88f),
                        textSecondary = MedNightOnSurfaceVariant.copy(alpha = 0.56f),
                        cardBorder = MedNightOutlineVariant,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        if (showCornerBadge) {
            ThemeSelectionDot(
                isSelected = isSelected,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            )
        }
    }
}

@Composable
private fun ThemePreviewSurface(
    background: Color,
    cardBg: Color,
    primaryAccent: Color,
    secondaryAccent: Color,
    iconAccent: Color,
    textPrimary: Color,
    textSecondary: Color,
    cardBorder: Color,
    modifier: Modifier = Modifier.fillMaxSize()
) {
    Column(
        modifier = modifier
            .background(background)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Barra superior simulada con identidad azul y verde
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(primaryAccent)
            )
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(secondaryAccent)
            )
        }
        // Tarjeta simulada con icono y dos líneas de texto
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(5.dp))
                .background(cardBg)
                .border(0.5.dp, cardBorder, RoundedCornerShape(5.dp))
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(iconAccent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(secondaryAccent)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(textPrimary)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(textSecondary)
                )
            }
        }
        // Acción inferior simulada
        Box(
            modifier = Modifier
                .fillMaxWidth(0.5f)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(secondaryAccent.copy(alpha = 0.85f))
        )
    }
}
