package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size

enum class CounterBadgeTone {
    PRIMARY,
    ALERT,
    CHAT,
    WARNING,
    TEAL,
    NEUTRAL
}

enum class CounterBadgeSize {
    COMPACT,
    STANDARD
}

@Composable
fun counterBadgeColors(tone: CounterBadgeTone): Pair<Color, Color> {
    val palette = com.feliz.medfamilia.ui.theme.MedTheme.colors
    return when (tone) {
        CounterBadgeTone.PRIMARY -> palette.badgePrimaryBg to palette.badgePrimaryFg
        CounterBadgeTone.ALERT -> palette.badgeAlertBg to palette.badgeAlertFg
        CounterBadgeTone.CHAT -> palette.badgeChatBg to palette.badgeChatFg
        CounterBadgeTone.WARNING -> palette.badgeWarningBg to palette.badgeWarningFg
        CounterBadgeTone.TEAL -> palette.badgeTealBg to palette.badgeTealFg
        CounterBadgeTone.NEUTRAL -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
}

fun formatCounterBadgeText(count: Int, maxDisplayCount: Int = 99): String {
    val safeCount = count.coerceAtLeast(0)
    return if (safeCount > maxDisplayCount) "${maxDisplayCount}+" else safeCount.toString()
}

@Composable
fun CircularCounterBadge(
    count: Int,
    modifier: Modifier = Modifier,
    tone: CounterBadgeTone = CounterBadgeTone.PRIMARY,
    size: CounterBadgeSize = CounterBadgeSize.STANDARD,
    maxDisplayCount: Int = 99,
    showZero: Boolean = false,
    borderColor: Color? = null
) {
    if (count <= 0 && !showZero) return
    val displayText = formatCounterBadgeText(count, maxDisplayCount)
    val (bgColor, fgColor) = counterBadgeColors(tone)

    val minCircle: Dp = when (size) {
        CounterBadgeSize.COMPACT -> 18.dp
        CounterBadgeSize.STANDARD -> 22.dp
    }
    val fontSize = when (size) {
        CounterBadgeSize.COMPACT -> if (displayText.length >= 3) 9.sp else 10.sp
        CounterBadgeSize.STANDARD -> if (displayText.length >= 3) 10.sp else 11.sp
    }
    val horizontalPad = when {
        displayText.length <= 1 -> 0.dp
        size == CounterBadgeSize.COMPACT -> 4.dp
        else -> 5.dp
    }

    val shapeModifier = modifier
        .defaultMinSize(minWidth = minCircle, minHeight = minCircle)
        .clip(CircleShape)
        .background(bgColor, CircleShape)
        .let { base ->
            if (borderColor != null) base.border(BorderStroke(1.5.dp, borderColor), CircleShape)
            else base
        }
        .padding(horizontal = horizontalPad)

    Box(
        modifier = shapeModifier,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = displayText,
            color = fgColor,
            fontSize = fontSize,
            lineHeight = fontSize,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            style = LocalTextStyle.current.copy(
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            )
        )
    }
}

@Composable
fun BadgedNavIcon(
    count: Int,
    tone: CounterBadgeTone = CounterBadgeTone.ALERT,
    badgeBorderColor: Color = MaterialTheme.colorScheme.surface,
    icon: @Composable () -> Unit
) {
    Box(contentAlignment = Alignment.Center) {
        icon()
        if (count > 0) {
            CircularCounterBadge(
                count = count,
                tone = tone,
                size = CounterBadgeSize.COMPACT,
                borderColor = badgeBorderColor,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 7.dp, y = (-5).dp)
            )
        }
    }
}

@Composable
fun ActionButtonLabel(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    iconSize: Dp = 17.dp,
    spacing: Dp = 6.dp,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified,
    maxLines: Int = 1
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize)
        )
        Text(
            text = text,
            style = style,
            fontWeight = fontWeight ?: style.fontWeight,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun LabelWithCounterBadge(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
    tone: CounterBadgeTone = CounterBadgeTone.PRIMARY,
    size: CounterBadgeSize = CounterBadgeSize.STANDARD,
    showZero: Boolean = false,
    leadingIcon: ImageVector? = null,
    leadingIconSize: Dp = 16.dp,
    textStyle: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    textColor: Color = Color.Unspecified,
    maxLines: Int = 1,
    fillTextWeight: Boolean = false
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(leadingIconSize)
            )
        }
        Text(
            text = label,
            style = textStyle,
            fontWeight = fontWeight ?: textStyle.fontWeight,
            color = textColor,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = if (fillTextWeight) Modifier.weight(1f, fill = false) else Modifier
        )
        CircularCounterBadge(
            count = count,
            tone = tone,
            size = size,
            showZero = showZero
        )
    }
}
