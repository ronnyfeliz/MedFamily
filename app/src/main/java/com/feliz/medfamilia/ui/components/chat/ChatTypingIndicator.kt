package com.feliz.medfamilia.ui.components.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.feliz.medfamilia.data.model.FamilyTypingSummary

/**
 * Lightweight GPU-accelerated animated dots for typing indicators.
 * Avoids layout shift and recomposition per frame by animating via graphicsLayer.
 */
@Composable
fun TypingAnimatedDots(
    color: Color = MaterialTheme.colorScheme.secondary,
    dotSize: Dp = 6.dp,
    spacing: Dp = 4.dp,
    bounceDp: Dp = 3.5.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "typing_dots_transition")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "typing_dots_phase"
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until 3) {
            val dist = kotlin.math.abs(phase - (i + 0.5f))
            val normalized = (1f - (dist / 0.85f)).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        alpha = 0.35f + (0.65f * normalized)
                        translationY = -bounceDp.toPx() * normalized
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/**
 * Inline animated ellipsis ("...") for conversation directory preview rows.
 */
@Composable
fun DirectoryTypingIndicatorText(
    typingSummary: FamilyTypingSummary,
    maxLines: Int = 1,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.secondary
    val transition = rememberInfiniteTransition(label = "dir_typing_ellipsis")
    val step by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dir_ellipsis_step"
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = typingSummary.baseLabel,
            style = MaterialTheme.typography.bodySmall,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(1.5.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.padding(start = 2.dp, top = 4.dp)
        ) {
            for (i in 0 until 3) {
                val visible = step >= i.toFloat()
                Text(
                    text = ".",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        lineHeight = 13.sp
                    ),
                    color = accent,
                    modifier = Modifier.graphicsLayer {
                        alpha = if (visible) 1f else 0.2f
                    }
                )
            }
        }
    }
}

/**
 * WhatsApp-style floating typing bubble placed directly above the message composer.
 * Never rendered inside LazyColumn message history.
 */
@Composable
fun ChatTypingBubble(
    typingSummary: FamilyTypingSummary,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = typingSummary.isAnyoneTyping,
        enter = fadeIn(animationSpec = tween(180)) + expandVertically(
            animationSpec = tween(200),
            expandFrom = Alignment.Bottom
        ),
        exit = fadeOut(animationSpec = tween(160)) + shrinkVertically(
            animationSpec = tween(180),
            shrinkTowards = Alignment.Bottom
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (typingSummary.fullLabel.isNotBlank()) {
                Text(
                    text = typingSummary.fullLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(
                    topStart = 4.dp,
                    topEnd = 16.dp,
                    bottomEnd = 16.dp,
                    bottomStart = 16.dp
                ),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 1.dp,
                border = BorderStroke(
                    width = 0.8.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                )
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TypingAnimatedDots(
                        color = MaterialTheme.colorScheme.secondary,
                        dotSize = 6.5.dp,
                        spacing = 5.dp,
                        bounceDp = 3.5.dp
                    )
                }
            }
        }
    }
}
