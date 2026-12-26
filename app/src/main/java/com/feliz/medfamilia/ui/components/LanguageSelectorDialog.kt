package com.feliz.medfamilia.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLanguageOption
import com.feliz.medfamilia.util.AppLocaleManager
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Selector de idioma moderno, adaptable (móvil, tablet y escritorio) con banderas vectoriales
 * nítidas, nombres nativos y localizados, y estados interactivos suaves (hover, foco, pulsación
 * y selección). Preserva íntegramente las opciones y la lógica de [AppLocaleManager].
 */
@Composable
fun LanguageSelectorDialog(
    languages: List<AppLanguageOption>,
    selectedLanguage: String,
    onSelectLanguage: (String) -> Unit,
    onComingSoonClick: (AppLanguageOption) -> Unit,
    onDismiss: () -> Unit
) {
    val semantic = MedTheme.colors
    val isDark = MedTheme.isDark
    val context = LocalContext.current
    val fontScale = LocalDensity.current.fontScale
    var searchQuery by remember { mutableStateOf("") }
    val normalizedQuery = searchQuery.trim().lowercase(Locale.ROOT)

    val filteredLanguages = remember(languages, normalizedQuery, context) {
        if (normalizedQuery.isEmpty()) {
            languages
        } else {
            val lctx = AppLocaleManager.localizedContext(context)
            languages.filter { opt ->
                val localized = lctx.getString(localizedLanguageNameRes(opt.code))
                opt.nativeName.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                    localized.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                    opt.code.lowercase(Locale.ROOT).contains(normalizedQuery)
            }
        }
    }

    val availableLanguages = remember(filteredLanguages) { filteredLanguages.filter { it.isAvailable } }
    val upcomingLanguages = remember(filteredLanguages) { filteredLanguages.filterNot { it.isAvailable } }

    val headerGradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.36f else 0.56f),
            MaterialTheme.colorScheme.surface
        )
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 560.dp)
                .heightIn(max = 760.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = 1.dp,
                color = semantic.cardBorder.copy(alpha = if (isDark) 0.78f else 0.92f)
            ),
            shadowElevation = if (isDark) 10.dp else 14.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Encabezado fijo con gradiente suave, icono de marca y cierre rápido
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerGradient)
                        .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primary.copy(
                                alpha = if (isDark) 0.20f else 0.12f
                            ),
                            border = BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(
                                    alpha = if (isDark) 0.38f else 0.22f
                                )
                            ),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = MedIcons.Language,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(14.dp))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 1.dp, end = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_language_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = stringResource(R.string.settings_language_dialog_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 17.sp
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = MedIcons.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = semantic.subtleDivider)

                // Buscador compacto para localizar rápido cualquiera de los idiomas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isDark) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = semantic.cardBorder.copy(alpha = if (isDark) 0.72f else 0.85f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = MedIcons.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.settings_language_search_hint),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = MedIcons.Close,
                                        contentDescription = stringResource(R.string.action_clear_search),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = semantic.subtleDivider)

                // Cuerpo desplazable adaptable a móvil, tablet y escritorio
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                ) {
                    val useTwoColsAvailable = maxWidth >= 460.dp && fontScale <= 1.25f
                    val useTwoColsUpcoming = maxWidth >= 360.dp && fontScale <= 1.25f

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        if (availableLanguages.isEmpty() && upcomingLanguages.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = MedIcons.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = stringResource(R.string.settings_language_no_results, searchQuery.trim()),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (availableLanguages.isNotEmpty()) {
                            LanguageSectionHeader(
                                icon = MedIcons.CheckCircle,
                                iconTint = semantic.success,
                                title = stringResource(R.string.settings_language_available_section),
                                count = availableLanguages.size,
                                counterTone = CounterBadgeTone.TEAL
                            )
                            Spacer(Modifier.height(10.dp))

                            if (useTwoColsAvailable) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    availableLanguages.chunked(2).forEach { pair ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            pair.forEach { option ->
                                                AvailableLanguageCard(
                                                    option = option,
                                                    isSelected = selectedLanguage == option.code,
                                                    onClick = { onSelectLanguage(option.code) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            if (pair.size == 1) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    availableLanguages.forEach { option ->
                                        AvailableLanguageCard(
                                            option = option,
                                            isSelected = selectedLanguage == option.code,
                                            onClick = { onSelectLanguage(option.code) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        if (upcomingLanguages.isNotEmpty()) {
                            if (availableLanguages.isNotEmpty()) {
                                Spacer(Modifier.height(16.dp))
                                HorizontalDivider(color = semantic.subtleDivider)
                                Spacer(Modifier.height(14.dp))
                            }

                            LanguageSectionHeader(
                                icon = MedIcons.Schedule,
                                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                                title = stringResource(R.string.common_coming_soon),
                                count = upcomingLanguages.size,
                                counterTone = CounterBadgeTone.NEUTRAL
                            )
                            Spacer(Modifier.height(10.dp))

                            if (useTwoColsUpcoming) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    upcomingLanguages.chunked(2).forEach { pair ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            pair.forEach { option ->
                                                UpcomingLanguageCard(
                                                    option = option,
                                                    onClick = { onComingSoonClick(option) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            if (pair.size == 1) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    upcomingLanguages.forEach { option ->
                                        UpcomingLanguageCard(
                                            option = option,
                                            onClick = { onComingSoonClick(option) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = semantic.subtleDivider)

                // Pie fijo con resumen del idioma activo y botón de cierre
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    val showActiveSummary = maxWidth >= 280.dp
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (showActiveSummary) {
                            Arrangement.SpaceBetween
                        } else {
                            Arrangement.End
                        }
                    ) {
                        if (showActiveSummary) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(
                                    alpha = if (isDark) 0.55f else 0.72f
                                ),
                                border = BorderStroke(
                                    0.7.dp,
                                    semantic.cardBorder.copy(alpha = 0.7f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LanguageFlagBadge(
                                        languageCode = selectedLanguage,
                                        width = 22.dp,
                                        height = 15.dp,
                                        cornerRadius = 4.dp
                                    )
                                    Text(
                                        text = AppLocaleManager.optionLabel(selectedLanguage),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, semantic.cardBorder),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            ActionButtonLabel(
                                text = stringResource(R.string.action_close),
                                icon = MedIcons.Close,
                                iconSize = 17.dp,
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

@Composable
private fun LanguageSectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    count: Int,
    counterTone: CounterBadgeTone
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = title.uppercase(AppLocaleManager.activeLocale()),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        CircularCounterBadge(
            count = count,
            tone = counterTone,
            size = CounterBadgeSize.COMPACT,
            showZero = false
        )
    }
}

@Composable
private fun AvailableLanguageCard(
    option: AppLanguageOption,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = MedTheme.colors
    val isDark = MedTheme.isDark
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val baseSurface = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val selectedSurface = lerp(
        MaterialTheme.colorScheme.surface,
        MaterialTheme.colorScheme.primaryContainer,
        if (isDark) 0.44f else 0.50f
    )
    val hoveredSurface = lerp(
        baseSurface,
        MaterialTheme.colorScheme.surfaceVariant,
        if (isDark) 0.60f else 0.72f
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            isSelected -> selectedSurface
            isHovered || isFocused -> hoveredSurface
            else -> baseSurface
        },
        animationSpec = tween(durationMillis = 160),
        label = "lang_card_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.primary
            isHovered || isFocused -> MaterialTheme.colorScheme.primary.copy(
                alpha = if (isDark) 0.62f else 0.48f
            )
            else -> semantic.cardBorder.copy(alpha = if (isDark) 0.72f else 0.90f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "lang_card_border"
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "lang_card_scale"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0.85f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "lang_check_scale"
    )

    val localizedName = stringResource(localizedLanguageNameRes(option.code))
    val showLocalizedName = !localizedName.equals(option.nativeName, ignoreCase = true)
    val isoCode = option.code.uppercase(Locale.ROOT)
    val shape = RoundedCornerShape(16.dp)

    Surface(
        modifier = modifier
            .scale(scale)
            .semantics {
                role = Role.RadioButton
                selected = isSelected
            }
            .clip(shape)
            .hoverable(interactionSource = interactionSource)
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(
                    color = MaterialTheme.colorScheme.primary
                ),
                onClick = onClick
            ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(width = if (isSelected) 1.5.dp else 1.dp, color = borderColor),
        shadowElevation = if (isSelected && !isDark) 2.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .border(
                        width = if (isSelected) 1.2.dp else 0.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            Color.Transparent
                        },
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(if (isSelected) 2.dp else 0.dp)
            ) {
                LanguageFlagBadge(
                    languageCode = option.code,
                    width = 38.dp,
                    height = 26.dp,
                    cornerRadius = 6.dp
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = option.nativeName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(
                                alpha = if (isDark) 0.24f else 0.14f
                            )
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(
                                alpha = if (isDark) 0.72f else 0.90f
                            )
                        }
                    ) {
                        Text(
                            text = isoCode,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }

                    if (showLocalizedName) {
                        Text(
                            text = localizedName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }

                    if (isSelected) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = semantic.successContainer.copy(
                                alpha = if (isDark) 0.85f else 0.95f
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(semantic.success)
                                )
                                Text(
                                    text = stringResource(R.string.settings_language_active_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    color = semantic.onSuccessContainer,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            // Indicador de selección moderno (círculo animado con check)
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .scale(checkScale)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                    )
                    .border(
                        width = if (isSelected) 0.dp else 1.5.dp,
                        color = when {
                            isSelected -> Color.Transparent
                            isHovered || isFocused -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                        },
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = MedIcons.Confirm,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun UpcomingLanguageCard(
    option: AppLanguageOption,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = MedTheme.colors
    val isDark = MedTheme.isDark
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val baseBg = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    }
    val hoverBg = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.66f)
    }

    val containerColor by animateColorAsState(
        targetValue = if (isHovered || isFocused) hoverBg else baseBg,
        animationSpec = tween(durationMillis = 140),
        label = "upcoming_lang_bg"
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "upcoming_lang_scale"
    )

    val localizedName = stringResource(localizedLanguageNameRes(option.code))
    val isoCode = option.code.uppercase(Locale.ROOT)
    val shape = RoundedCornerShape(13.dp)

    Surface(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .hoverable(interactionSource = interactionSource)
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                onClick = onClick
            ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(
            width = 0.8.dp,
            color = if (isHovered || isFocused) {
                semantic.cardBorder
            } else {
                semantic.cardBorder.copy(alpha = if (isDark) 0.50f else 0.65f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LanguageFlagBadge(
                languageCode = option.code,
                width = 26.dp,
                height = 18.dp,
                cornerRadius = 4.dp,
                modifier = Modifier.alpha(0.62f)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.nativeName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$localizedName · $isoCode",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = semantic.disabledText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = MedIcons.Schedule,
                contentDescription = null,
                tint = semantic.disabledText,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

private fun localizedLanguageNameRes(code: String): Int = when (code.lowercase(Locale.ROOT)) {
    "es" -> R.string.settings_language_name_es
    "en" -> R.string.settings_language_name_en
    "fr" -> R.string.settings_language_name_fr
    "it" -> R.string.settings_language_name_it
    "pt" -> R.string.settings_language_name_pt
    "ja" -> R.string.settings_language_name_ja
    "zh" -> R.string.settings_language_name_zh
    "ko" -> R.string.settings_language_name_ko
    "ru" -> R.string.settings_language_name_ru
    "nl" -> R.string.settings_language_name_nl
    "da" -> R.string.settings_language_name_da
    "sv" -> R.string.settings_language_name_sv
    "nan" -> R.string.settings_language_name_nan
    "tr" -> R.string.settings_language_name_tr
    "el" -> R.string.settings_language_name_el
    "ar" -> R.string.settings_language_name_ar
    "th" -> R.string.settings_language_name_th
    "id" -> R.string.settings_language_name_id
    "gd" -> R.string.settings_language_name_gd
    "hi" -> R.string.settings_language_name_hi
    "no" -> R.string.settings_language_name_no
    "is" -> R.string.settings_language_name_is
    "fi" -> R.string.settings_language_name_fi
    "cs" -> R.string.settings_language_name_cs
    "lt" -> R.string.settings_language_name_lt
    "sk" -> R.string.settings_language_name_sk
    "vi" -> R.string.settings_language_name_vi
    "ga" -> R.string.settings_language_name_ga
    "bg" -> R.string.settings_language_name_bg
    "hu" -> R.string.settings_language_name_hu
    "sl" -> R.string.settings_language_name_sl
    "ht" -> R.string.settings_language_name_ht
    "uk" -> R.string.settings_language_name_uk
    "de" -> R.string.settings_language_name_de
    "ro" -> R.string.settings_language_name_ro
    "be" -> R.string.settings_language_name_be
    "hr" -> R.string.settings_language_name_hr
    "ka" -> R.string.settings_language_name_ka
    "sr" -> R.string.settings_language_name_sr
    "sq" -> R.string.settings_language_name_sq
    "pl" -> R.string.settings_language_name_pl
    "fil" -> R.string.settings_language_name_fil
    "he" -> R.string.settings_language_name_he
    "fa" -> R.string.settings_language_name_fa
    else -> R.string.settings_language_name_es
}

/**
 * Bandera vectorial nítida dibujada en Compose [Canvas] (sin depender de fuentes emoji ni
 * recursos externos). Mantiene proporciones limpias y borde sutil en modo claro y oscuro.
 */
@Composable
fun LanguageFlagBadge(
    languageCode: String,
    modifier: Modifier = Modifier,
    width: Dp = 36.dp,
    height: Dp = 25.dp,
    cornerRadius: Dp = 6.dp
) {
    val isDark = MedTheme.isDark
    val borderColor = if (isDark) {
        Color.White.copy(alpha = 0.22f)
    } else {
        Color.Black.copy(alpha = 0.14f)
    }
    val shape = RoundedCornerShape(cornerRadius)
    val code = languageCode.trim().lowercase(Locale.ROOT)

    Box(
        modifier = modifier
            .size(width = width, height = height)
            .clip(shape)
            .border(width = 0.6.dp, color = borderColor, shape = shape)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            when (code) {
                "es" -> drawSpainFlag(w, h)
                "en" -> drawUkFlag(w, h)
                "fr" -> drawVerticalTricolor(w, h, Color(0xFF002654), Color.White, Color(0xFFCE1126))
                "it" -> drawVerticalTricolor(w, h, Color(0xFF009246), Color.White, Color(0xFFCE2B37))
                "pt" -> drawPortugalFlag(w, h)
                "ja" -> drawJapanFlag(w, h)
                "zh" -> drawChinaFlag(w, h)
                "ko" -> drawKoreaFlag(w, h)
                "ru" -> drawHorizontalTricolor(w, h, Color.White, Color(0xFF0039A6), Color(0xFFD52B1E))
                "nl" -> drawHorizontalTricolor(w, h, Color(0xFFAE1C28), Color.White, Color(0xFF21468B))
                "da" -> drawNordicCross(w, h, Color(0xFFC60C30), Color.White)
                "sv" -> drawNordicCross(w, h, Color(0xFF006AA7), Color(0xFFFECC00))
                "nan" -> drawTaiwanFlag(w, h)
                "tr" -> drawTurkeyFlag(w, h)
                "el" -> drawGreeceFlag(w, h)
                "ar" -> drawArabicFlag(w, h)
                "th" -> drawThailandFlag(w, h)
                "id" -> drawHorizontalBicolor(w, h, Color(0xFFCE1126), Color.White)
                "gd" -> drawScotlandFlag(w, h)
                "hi" -> drawIndiaFlag(w, h)
                "no" -> drawNordicCross(w, h, Color(0xFFBA0C2F), Color.White, Color(0xFF00205B))
                "is" -> drawNordicCross(w, h, Color(0xFF02529C), Color.White, Color(0xFFDC1E35))
                "fi" -> drawNordicCross(w, h, Color.White, Color(0xFF003580))
                "cs" -> drawCzechFlag(w, h)
                "lt" -> drawHorizontalTricolor(w, h, Color(0xFFFDB913), Color(0xFF006A44), Color(0xFFC1272D))
                "sk" -> drawEmblemTricolor(w, h, Color.White, Color(0xFF0B4EA2), Color(0xFFEE1C25), Color(0xFFEE1C25))
                "vi" -> drawVietnamFlag(w, h)
                "ga" -> drawVerticalTricolor(w, h, Color(0xFF169B62), Color.White, Color(0xFFFF883E))
                "bg" -> drawHorizontalTricolor(w, h, Color.White, Color(0xFF00966E), Color(0xFFD62612))
                "hu" -> drawHorizontalTricolor(w, h, Color(0xFFCE2939), Color.White, Color(0xFF477050))
                "sl" -> drawEmblemTricolor(w, h, Color.White, Color(0xFF005DA4), Color(0xFFED1C24), Color(0xFF005DA4))
                "ht" -> drawHaitiFlag(w, h)
                "uk" -> drawHorizontalBicolor(w, h, Color(0xFF0057B7), Color(0xFFFFD700))
                "de" -> drawHorizontalTricolor(w, h, Color(0xFF111111), Color(0xFFDD0000), Color(0xFFFFCE00))
                "ro" -> drawVerticalTricolor(w, h, Color(0xFF002B7F), Color(0xFFFCD116), Color(0xFFCE1126))
                "be" -> drawBelarusFlag(w, h)
                "hr" -> drawCroatiaFlag(w, h)
                "ka" -> drawGeorgiaFlag(w, h)
                "sr" -> drawEmblemTricolor(w, h, Color(0xFFC6363C), Color(0xFF0C4076), Color.White, Color(0xFFC6363C))
                "sq" -> drawAlbaniaFlag(w, h)
                "pl" -> drawHorizontalBicolor(w, h, Color.White, Color(0xFFDC143C))
                "fil" -> drawPhilippinesFlag(w, h)
                "he" -> drawIsraelFlag(w, h)
                "fa" -> drawIranFlag(w, h)
                else -> drawRect(color = Color(0xFF335C85))
            }
        }
    }
}

private fun DrawScope.drawVerticalTricolor(w: Float, h: Float, c1: Color, c2: Color, c3: Color) {
    val third = w / 3f
    drawRect(color = c1, topLeft = Offset.Zero, size = Size(third + 0.5f, h))
    drawRect(color = c2, topLeft = Offset(third, 0f), size = Size(third + 0.5f, h))
    drawRect(color = c3, topLeft = Offset(third * 2f, 0f), size = Size(third + 0.5f, h))
}

private fun DrawScope.drawHorizontalTricolor(w: Float, h: Float, c1: Color, c2: Color, c3: Color) {
    val third = h / 3f
    drawRect(color = c1, topLeft = Offset.Zero, size = Size(w, third + 0.5f))
    drawRect(color = c2, topLeft = Offset(0f, third), size = Size(w, third + 0.5f))
    drawRect(color = c3, topLeft = Offset(0f, third * 2f), size = Size(w, third + 0.5f))
}

private fun DrawScope.drawHorizontalBicolor(w: Float, h: Float, top: Color, bottom: Color) {
    drawRect(color = top, topLeft = Offset.Zero, size = Size(w, h * 0.5f + 0.5f))
    drawRect(color = bottom, topLeft = Offset(0f, h * 0.5f), size = Size(w, h * 0.5f))
}

private fun DrawScope.drawNordicCross(
    w: Float,
    h: Float,
    bg: Color,
    outerCross: Color,
    innerCross: Color? = null
) {
    drawRect(color = bg, size = Size(w, h))
    val cx = w * 0.34f
    val cy = h * 0.50f
    val outer = h * (if (innerCross != null) 0.28f else 0.20f)
    drawRect(color = outerCross, topLeft = Offset(0f, cy - outer * 0.5f), size = Size(w, outer))
    drawRect(color = outerCross, topLeft = Offset(cx - outer * 0.5f, 0f), size = Size(outer, h))
    if (innerCross != null) {
        val inner = h * 0.14f
        drawRect(color = innerCross, topLeft = Offset(0f, cy - inner * 0.5f), size = Size(w, inner))
        drawRect(color = innerCross, topLeft = Offset(cx - inner * 0.5f, 0f), size = Size(inner, h))
    }
}

private fun DrawScope.drawEmblemTricolor(
    w: Float,
    h: Float,
    c1: Color,
    c2: Color,
    c3: Color,
    emblem: Color
) {
    drawHorizontalTricolor(w, h, c1, c2, c3)
    drawOval(
        color = emblem,
        topLeft = Offset(w * 0.24f, h * 0.28f),
        size = Size(h * 0.22f, h * 0.28f)
    )
    drawOval(
        color = Color.White.copy(alpha = 0.7f),
        topLeft = Offset(w * 0.24f + h * 0.055f, h * 0.34f),
        size = Size(h * 0.11f, h * 0.14f)
    )
}

private fun DrawScope.drawTaiwanFlag(w: Float, h: Float) {
    drawRect(color = Color(0xFFFE0000), size = Size(w, h))
    drawRect(color = Color(0xFF000095), size = Size(w * 0.50f, h * 0.50f))
    val cx = w * 0.25f
    val cy = h * 0.25f
    drawCircle(color = Color.White, radius = h * 0.11f, center = Offset(cx, cy))
    for (i in 0 until 12) {
        val a = i * 30.0 * (PI / 180.0)
        drawLine(
            color = Color.White,
            start = Offset(cx + (h * 0.11f * cos(a)).toFloat(), cy + (h * 0.11f * sin(a)).toFloat()),
            end = Offset(cx + (h * 0.175f * cos(a)).toFloat(), cy + (h * 0.175f * sin(a)).toFloat()),
            strokeWidth = h * 0.032f
        )
    }
}

private fun DrawScope.drawTurkeyFlag(w: Float, h: Float) {
    val red = Color(0xFFE30A17)
    drawRect(color = red, size = Size(w, h))
    drawCircle(color = Color.White, radius = h * 0.25f, center = Offset(w * 0.40f, h * 0.50f))
    drawCircle(color = red, radius = h * 0.20f, center = Offset(w * 0.45f, h * 0.50f))
    drawFivePointStar(w * 0.62f, h * 0.50f, h * 0.11f, h * 0.044f, Color.White, -18f)
}

private fun DrawScope.drawGreeceFlag(w: Float, h: Float) {
    val blue = Color(0xFF0D5EAF)
    val stripeH = h / 9f
    for (i in 0 until 9) {
        drawRect(
            color = if (i % 2 == 0) blue else Color.White,
            topLeft = Offset(0f, i * stripeH),
            size = Size(w, stripeH + 0.5f)
        )
    }
    val cw = stripeH * 5f
    drawRect(color = blue, size = Size(cw, cw))
    drawRect(color = Color.White, topLeft = Offset(0f, cw * 0.40f), size = Size(cw, cw * 0.20f))
    drawRect(color = Color.White, topLeft = Offset(cw * 0.40f, 0f), size = Size(cw * 0.20f, cw))
}

private fun DrawScope.drawArabicFlag(w: Float, h: Float) {
    drawRect(color = Color(0xFF006C35), size = Size(w, h))
    drawLine(
        color = Color.White,
        start = Offset(w * 0.24f, h * 0.42f),
        end = Offset(w * 0.76f, h * 0.42f),
        strokeWidth = h * 0.09f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color.White,
        start = Offset(w * 0.30f, h * 0.62f),
        end = Offset(w * 0.70f, h * 0.62f),
        strokeWidth = h * 0.055f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawThailandFlag(w: Float, h: Float) {
    val u = h / 6f
    drawRect(color = Color(0xFFA51931), topLeft = Offset(0f, 0f), size = Size(w, u + 0.5f))
    drawRect(color = Color.White, topLeft = Offset(0f, u), size = Size(w, u + 0.5f))
    drawRect(color = Color(0xFF2D2A4A), topLeft = Offset(0f, u * 2f), size = Size(w, u * 2f + 0.5f))
    drawRect(color = Color.White, topLeft = Offset(0f, u * 4f), size = Size(w, u + 0.5f))
    drawRect(color = Color(0xFFA51931), topLeft = Offset(0f, u * 5f), size = Size(w, u))
}

private fun DrawScope.drawScotlandFlag(w: Float, h: Float) {
    drawRect(color = Color(0xFF005EB8), size = Size(w, h))
    drawLine(color = Color.White, start = Offset.Zero, end = Offset(w, h), strokeWidth = h * 0.20f)
    drawLine(color = Color.White, start = Offset(w, 0f), end = Offset(0f, h), strokeWidth = h * 0.20f)
}

private fun DrawScope.drawIndiaFlag(w: Float, h: Float) {
    drawHorizontalTricolor(w, h, Color(0xFFFF9933), Color.White, Color(0xFF138808))
    val c = Offset(w * 0.50f, h * 0.50f)
    drawCircle(color = Color(0xFF000080), radius = h * 0.115f, center = c, style = Stroke(width = h * 0.025f))
    drawCircle(color = Color(0xFF000080), radius = h * 0.028f, center = c)
}

private fun DrawScope.drawCzechFlag(w: Float, h: Float) {
    drawHorizontalBicolor(w, h, Color.White, Color(0xFFD7141A))
    val path = Path().apply {
        moveTo(0f, 0f)
        lineTo(w * 0.48f, h * 0.50f)
        lineTo(0f, h)
        close()
    }
    drawPath(path = path, color = Color(0xFF11457E))
}

private fun DrawScope.drawVietnamFlag(w: Float, h: Float) {
    drawRect(color = Color(0xFFDA251D), size = Size(w, h))
    drawFivePointStar(w * 0.50f, h * 0.50f, h * 0.28f, h * 0.108f, Color(0xFFFFFF00), -90f)
}

private fun DrawScope.drawHaitiFlag(w: Float, h: Float) {
    drawHorizontalBicolor(w, h, Color(0xFF00209F), Color(0xFFD21034))
    drawRect(color = Color.White, topLeft = Offset(w * 0.41f, h * 0.37f), size = Size(w * 0.18f, h * 0.26f))
    drawCircle(color = Color(0xFF1B7A3E), radius = h * 0.055f, center = Offset(w * 0.50f, h * 0.50f))
}

private fun DrawScope.drawBelarusFlag(w: Float, h: Float) {
    drawRect(color = Color(0xFFC8313E), size = Size(w, h * 0.66f + 0.5f))
    drawRect(color = Color(0xFF4AA657), topLeft = Offset(0f, h * 0.66f), size = Size(w, h * 0.34f))
    drawRect(color = Color.White, size = Size(w * 0.14f, h))
    drawRect(color = Color(0xFFC8313E), topLeft = Offset(w * 0.04f, h * 0.10f), size = Size(w * 0.06f, h * 0.30f))
    drawRect(color = Color(0xFFC8313E), topLeft = Offset(w * 0.04f, h * 0.60f), size = Size(w * 0.06f, h * 0.30f))
}

private fun DrawScope.drawCroatiaFlag(w: Float, h: Float) {
    drawHorizontalTricolor(w, h, Color(0xFFFF0000), Color.White, Color(0xFF171796))
    val left = w * 0.42f
    val top = h * 0.30f
    val cw = w * 0.16f
    val ch = h * 0.36f
    drawRect(color = Color.White, topLeft = Offset(left, top), size = Size(cw, ch))
    val cellW = cw / 3f
    val cellH = ch / 3f
    for (r in 0..2) {
        for (c in 0..2) {
            if ((r + c) % 2 == 0) {
                drawRect(
                    color = Color(0xFFFF0000),
                    topLeft = Offset(left + c * cellW, top + r * cellH),
                    size = Size(cellW, cellH)
                )
            }
        }
    }
}

private fun DrawScope.drawGeorgiaFlag(w: Float, h: Float) {
    val red = Color(0xFFFF0000)
    drawRect(color = Color.White, size = Size(w, h))
    drawRect(color = red, topLeft = Offset(0f, h * 0.40f), size = Size(w, h * 0.20f))
    drawRect(color = red, topLeft = Offset(w * 0.42f, 0f), size = Size(w * 0.16f, h))
    val pts = listOf(
        Offset(w * 0.21f, h * 0.20f),
        Offset(w * 0.79f, h * 0.20f),
        Offset(w * 0.21f, h * 0.80f),
        Offset(w * 0.79f, h * 0.80f)
    )
    val len = h * 0.14f
    val thick = h * 0.05f
    pts.forEach { p ->
        drawRect(color = red, topLeft = Offset(p.x - len * 0.5f, p.y - thick * 0.5f), size = Size(len, thick))
        drawRect(color = red, topLeft = Offset(p.x - thick * 0.5f, p.y - len * 0.5f), size = Size(thick, len))
    }
}

private fun DrawScope.drawAlbaniaFlag(w: Float, h: Float) {
    drawRect(color = Color(0xFFE41E20), size = Size(w, h))
    val ink = Color(0xFF111111)
    drawOval(color = ink, topLeft = Offset(w * 0.42f, h * 0.28f), size = Size(w * 0.16f, h * 0.44f))
    drawLine(color = ink, start = Offset(w * 0.30f, h * 0.38f), end = Offset(w * 0.70f, h * 0.38f), strokeWidth = h * 0.11f, cap = StrokeCap.Round)
    drawLine(color = ink, start = Offset(w * 0.34f, h * 0.58f), end = Offset(w * 0.66f, h * 0.58f), strokeWidth = h * 0.08f, cap = StrokeCap.Round)
}

private fun DrawScope.drawPhilippinesFlag(w: Float, h: Float) {
    drawHorizontalBicolor(w, h, Color(0xFF0038A8), Color(0xFFCE1126))
    val path = Path().apply {
        moveTo(0f, 0f)
        lineTo(w * 0.42f, h * 0.50f)
        lineTo(0f, h)
        close()
    }
    drawPath(path = path, color = Color.White)
    val gold = Color(0xFFFCD116)
    drawCircle(color = gold, radius = h * 0.11f, center = Offset(w * 0.15f, h * 0.50f))
    drawCircle(color = gold, radius = h * 0.036f, center = Offset(w * 0.055f, h * 0.19f))
    drawCircle(color = gold, radius = h * 0.036f, center = Offset(w * 0.055f, h * 0.81f))
    drawCircle(color = gold, radius = h * 0.036f, center = Offset(w * 0.32f, h * 0.50f))
}

private fun DrawScope.drawIsraelFlag(w: Float, h: Float) {
    val blue = Color(0xFF0038B8)
    drawRect(color = Color.White, size = Size(w, h))
    drawRect(color = blue, topLeft = Offset(0f, h * 0.12f), size = Size(w, h * 0.13f))
    drawRect(color = blue, topLeft = Offset(0f, h * 0.75f), size = Size(w, h * 0.13f))
    val cx = w * 0.50f
    val cy = h * 0.50f
    val r = h * 0.18f
    val up = Path().apply {
        moveTo(cx, cy - r)
        lineTo(cx + r * 0.866f, cy + r * 0.5f)
        lineTo(cx - r * 0.866f, cy + r * 0.5f)
        close()
    }
    val down = Path().apply {
        moveTo(cx, cy + r)
        lineTo(cx + r * 0.866f, cy - r * 0.5f)
        lineTo(cx - r * 0.866f, cy - r * 0.5f)
        close()
    }
    drawPath(up, color = blue, style = Stroke(width = h * 0.035f))
    drawPath(down, color = blue, style = Stroke(width = h * 0.035f))
}

private fun DrawScope.drawIranFlag(w: Float, h: Float) {
    drawHorizontalTricolor(w, h, Color(0xFF239F40), Color.White, Color(0xFFDA0000))
    drawCircle(
        color = Color(0xFFDA0000),
        radius = h * 0.085f,
        center = Offset(w * 0.50f, h * 0.50f),
        style = Stroke(width = h * 0.028f)
    )
    drawLine(
        color = Color(0xFFDA0000),
        start = Offset(w * 0.50f, h * 0.40f),
        end = Offset(w * 0.50f, h * 0.60f),
        strokeWidth = h * 0.026f
    )
}

private fun DrawScope.drawSpainFlag(w: Float, h: Float) {
    val red = Color(0xFFC60B1E)
    val yellow = Color(0xFFFFC400)
    drawRect(color = red, size = Size(w, h * 0.25f + 0.5f))
    drawRect(color = yellow, topLeft = Offset(0f, h * 0.25f), size = Size(w, h * 0.50f + 0.5f))
    drawRect(color = red, topLeft = Offset(0f, h * 0.75f), size = Size(w, h * 0.25f + 0.5f))
    // Escudo estilizado discreto en el tercio izquierdo
    val crestX = w * 0.30f
    val crestY = h * 0.50f
    drawOval(
        color = Color(0xFFAD1519),
        topLeft = Offset(crestX - h * 0.08f, crestY - h * 0.11f),
        size = Size(h * 0.16f, h * 0.22f)
    )
    drawRect(
        color = Color(0xFFF1BF00),
        topLeft = Offset(crestX - h * 0.055f, crestY - h * 0.145f),
        size = Size(h * 0.11f, h * 0.045f)
    )
    drawLine(
        color = Color(0xFFBDBDBD),
        start = Offset(crestX - h * 0.115f, crestY - h * 0.08f),
        end = Offset(crestX - h * 0.115f, crestY + h * 0.10f),
        strokeWidth = h * 0.028f
    )
    drawLine(
        color = Color(0xFFBDBDBD),
        start = Offset(crestX + h * 0.115f, crestY - h * 0.08f),
        end = Offset(crestX + h * 0.115f, crestY + h * 0.10f),
        strokeWidth = h * 0.028f
    )
}

private fun DrawScope.drawUkFlag(w: Float, h: Float) {
    val navy = Color(0xFF012169)
    val red = Color(0xFFC8102E)
    drawRect(color = navy, size = Size(w, h))
    // Diagonales blancas
    drawLine(color = Color.White, start = Offset(0f, 0f), end = Offset(w, h), strokeWidth = h * 0.24f)
    drawLine(color = Color.White, start = Offset(w, 0f), end = Offset(0f, h), strokeWidth = h * 0.24f)
    // Diagonales rojas
    drawLine(color = red, start = Offset(0f, 0f), end = Offset(w, h), strokeWidth = h * 0.10f)
    drawLine(color = red, start = Offset(w, 0f), end = Offset(0f, h), strokeWidth = h * 0.10f)
    // Cruz blanca de San Jorge
    drawRect(color = Color.White, topLeft = Offset(0f, h * 0.34f), size = Size(w, h * 0.32f))
    drawRect(color = Color.White, topLeft = Offset(w * 0.39f, 0f), size = Size(w * 0.22f, h))
    // Cruz roja de San Jorge
    drawRect(color = red, topLeft = Offset(0f, h * 0.40f), size = Size(w, h * 0.20f))
    drawRect(color = red, topLeft = Offset(w * 0.43f, 0f), size = Size(w * 0.14f, h))
}

private fun DrawScope.drawPortugalFlag(w: Float, h: Float) {
    val split = w * 0.40f
    drawRect(color = Color(0xFF006600), size = Size(split + 0.5f, h))
    drawRect(color = Color(0xFFFF0000), topLeft = Offset(split, 0f), size = Size(w - split, h))
    val center = Offset(split, h * 0.50f)
    drawCircle(
        color = Color(0xFFFFCC00),
        radius = h * 0.21f,
        center = center,
        style = Stroke(width = h * 0.05f)
    )
    drawOval(
        color = Color(0xFFDA291C),
        topLeft = Offset(center.x - h * 0.10f, center.y - h * 0.12f),
        size = Size(h * 0.20f, h * 0.24f)
    )
    drawOval(
        color = Color.White,
        topLeft = Offset(center.x - h * 0.065f, center.y - h * 0.08f),
        size = Size(h * 0.13f, h * 0.16f)
    )
    drawCircle(color = Color(0xFF003399), radius = h * 0.025f, center = center)
}

private fun DrawScope.drawJapanFlag(w: Float, h: Float) {
    drawRect(color = Color.White, size = Size(w, h))
    drawCircle(color = Color(0xFFBC002D), radius = h * 0.30f, center = Offset(w * 0.50f, h * 0.50f))
}

private fun DrawScope.drawChinaFlag(w: Float, h: Float) {
    drawRect(color = Color(0xFFDE2910), size = Size(w, h))
    val gold = Color(0xFFFFDE00)
    drawFivePointStar(w * 0.20f, h * 0.28f, h * 0.16f, h * 0.062f, gold, -90f)
    drawFivePointStar(w * 0.36f, h * 0.14f, h * 0.055f, h * 0.022f, gold, -70f)
    drawFivePointStar(w * 0.43f, h * 0.25f, h * 0.055f, h * 0.022f, gold, -45f)
    drawFivePointStar(w * 0.43f, h * 0.39f, h * 0.055f, h * 0.022f, gold, -110f)
    drawFivePointStar(w * 0.36f, h * 0.50f, h * 0.055f, h * 0.022f, gold, -80f)
}

private fun DrawScope.drawKoreaFlag(w: Float, h: Float) {
    drawRect(color = Color.White, size = Size(w, h))
    val center = Offset(w * 0.50f, h * 0.50f)
    val r = h * 0.25f
    // Taegeuk rojo y azul simplificado y nítido
    rotate(degrees = -33f, pivot = center) {
        drawArc(
            color = Color(0xFFCD2E3A),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(center.x - r, center.y - r),
            size = Size(r * 2f, r * 2f)
        )
        drawArc(
            color = Color(0xFF0047A0),
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(center.x - r, center.y - r),
            size = Size(r * 2f, r * 2f)
        )
        drawCircle(color = Color(0xFFCD2E3A), radius = r * 0.5f, center = Offset(center.x - r * 0.5f, center.y))
        drawCircle(color = Color(0xFF0047A0), radius = r * 0.5f, center = Offset(center.x + r * 0.5f, center.y))
    }
    // Cuatro trigramas discretos en las esquinas
    val ink = Color(0xFF111827)
    val barStroke = h * 0.045f
    drawTrigram(Offset(w * 0.21f, h * 0.26f), h * 0.16f, barStroke, -55f, ink)
    drawTrigram(Offset(w * 0.79f, h * 0.26f), h * 0.16f, barStroke, 55f, ink)
    drawTrigram(Offset(w * 0.21f, h * 0.74f), h * 0.16f, barStroke, 55f, ink)
    drawTrigram(Offset(w * 0.79f, h * 0.74f), h * 0.16f, barStroke, -55f, ink)
}

private fun DrawScope.drawTrigram(
    center: Offset,
    len: Float,
    strokeW: Float,
    angleDeg: Float,
    color: Color
) {
    rotate(degrees = angleDeg, pivot = center) {
        val gap = strokeW * 1.45f
        for (i in -1..1) {
            val y = center.y + i * gap
            drawLine(
                color = color,
                start = Offset(center.x - len * 0.5f, y),
                end = Offset(center.x + len * 0.5f, y),
                strokeWidth = strokeW,
                cap = StrokeCap.Butt
            )
        }
    }
}

private fun DrawScope.drawFivePointStar(
    cx: Float,
    cy: Float,
    outerR: Float,
    innerR: Float,
    color: Color,
    startAngleDeg: Float
) {
    val path = Path()
    for (i in 0 until 10) {
        val angleRad = (startAngleDeg + i * 36.0) * (PI / 180.0)
        val radius = if (i % 2 == 0) outerR else innerR
        val x = cx + (radius * cos(angleRad)).toFloat()
        val y = cy + (radius * sin(angleRad)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color)
}
