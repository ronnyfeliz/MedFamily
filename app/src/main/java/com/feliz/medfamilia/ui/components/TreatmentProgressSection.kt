package com.feliz.medfamilia.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.TreatmentProgress

/**
 * Mapeo visual estándar para los estados reales de un tratamiento:
 * Activo / Completado -> verde (SUCCESS), Suspendido -> ámbar/naranja (WARNING),
 * Finalizado -> azul (INFO), Cancelado -> rojo (DANGER).
 */
fun treatmentStatusBadgeSpec(estado: String): Pair<MedBadgeTone, ImageVector> = when {
    estado.equals("Activo", ignoreCase = true) -> MedBadgeTone.SUCCESS to MedIcons.CheckCircle
    estado.equals("Completado", ignoreCase = true) -> MedBadgeTone.SUCCESS to MedIcons.CheckCircle
    estado.equals("Suspendido", ignoreCase = true) -> MedBadgeTone.WARNING to MedIcons.NotificationsPaused
    estado.equals("Finalizado", ignoreCase = true) -> MedBadgeTone.INFO to MedIcons.DoneAll
    estado.equals("Cancelado", ignoreCase = true) -> MedBadgeTone.DANGER to MedIcons.Cancel
    else -> MedBadgeTone.NEUTRAL to MedIcons.Info
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TreatmentProgressBarBlock(
    treatment: Treatment,
    progress: TreatmentProgress,
    compact: Boolean = false,
    onShowCompletionSummary: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isCompleted = treatment.estado.equals("Completado", ignoreCase = true) ||
        progress.isAlreadyCompleted ||
        (progress.isBoundedPlan && progress.percentage == 100 && progress.totalSessions > 0 && progress.pendingSessions == 0 && progress.omittedSessions == 0)

    val animatedFraction by animateFloatAsState(
        targetValue = if (progress.isPrnOnly) 0f else (progress.percentage / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450),
        label = "treatment_progress"
    )

    val isTodayCompleted = !progress.isPrnOnly &&
        !progress.isTodaySuspended &&
        progress.todayTotalSessions > 0 &&
        progress.todayPercentage == 100 &&
        progress.todayPendingSessions == 0 &&
        progress.todayOmittedSessions == 0

    val animatedTodayFraction by animateFloatAsState(
        targetValue = when {
            progress.isPrnOnly -> 0f
            progress.isTodaySuspended -> 0f
            else -> (progress.todayPercentage / 100f).coerceIn(0f, 1f)
        },
        animationSpec = tween(durationMillis = 450),
        label = "treatment_today_progress"
    )

    val successColor = MedTheme.colors.success
    val dangerColor = MedTheme.colors.danger
    val barColor = if (isCompleted) successColor else MaterialTheme.colorScheme.primary
    val trackColor = barColor.copy(alpha = 0.16f)
    val todayBarColor = when {
        isTodayCompleted -> successColor
        progress.isTodaySuspended -> MaterialTheme.colorScheme.error
        progress.todayTotalSessions == 0 -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.tertiary
    }
    val todayTrackColor = todayBarColor.copy(alpha = 0.16f)
    val sectionGap = if (compact) 6.dp else 8.dp
    val barHeight = if (compact) 7.dp else 9.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
    ) {
        // Progreso total del tratamiento
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(sectionGap)
        ) {
            ProgressSectionHeaderRow(
                icon = if (isCompleted) MedIcons.CheckCircle else Icons.Default.Timeline,
                title = stringResource(R.string.tprog_total_title),
                valueText = when {
                    progress.isPrnOnly -> "PRN"
                    compact -> "${progress.percentage} %"
                    else -> stringResource(R.string.tprog_pct_completed_fmt, progress.percentage)
                },
                accentColor = barColor,
                compact = compact
            )

            if (!progress.isPrnOnly) {
                LinearProgressIndicator(
                    progress = { animatedFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(RoundedCornerShape(6.dp)),
                    color = barColor,
                    trackColor = trackColor
                )
            }

            ProgressSectionStats(
                primaryText = when {
                    progress.isPrnOnly -> pluralStringResource(R.plurals.tprog_prn_total, progress.completedSessions, progress.completedSessions)
                    progress.totalSessions == 0 -> stringResource(R.string.tprog_no_sessions)
                    else -> stringResource(R.string.tprog_sessions_done_fmt, progress.completedSessions, progress.totalSessions)
                },
                pendingText = if (!progress.isPrnOnly && progress.totalSessions > 0) {
                    pluralStringResource(R.plurals.tprog_pending_count, progress.pendingSessions, progress.pendingSessions)
                } else null,
                omittedText = if (!progress.isPrnOnly && progress.totalSessions > 0 && progress.omittedSessions > 0) {
                    pluralStringResource(R.plurals.tprog_omitted_count, progress.omittedSessions, progress.omittedSessions)
                } else null,
                highlightComplete = progress.pendingSessions == 0 && isCompleted,
                successColor = successColor,
                dangerColor = dangerColor
            )

            if (!compact && !progress.isPrnOnly && !progress.isBoundedPlan && !isCompleted && progress.totalSessions > 0) {
                Text(
                    text = stringResource(R.string.tprog_continuous_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalDivider(color = MedTheme.colors.subtleDivider)

        // Progreso exclusivo del día de hoy
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(sectionGap)
        ) {
            ProgressSectionHeaderRow(
                icon = when {
                    progress.isTodaySuspended -> Icons.Default.PauseCircle
                    isTodayCompleted -> MedIcons.CheckCircle
                    else -> Icons.Default.Today
                },
                title = stringResource(R.string.tprog_today_title),
                valueText = when {
                    progress.isPrnOnly -> stringResource(R.string.tprog_prn_today)
                    progress.isTodaySuspended -> stringResource(R.string.tprog_suspended_today)
                    progress.todayTotalSessions == 0 -> if (compact) "0 %" else stringResource(R.string.tprog_zero_pct_today)
                    compact -> "${progress.todayPercentage} %"
                    else -> stringResource(R.string.tprog_pct_today_fmt, progress.todayPercentage)
                },
                accentColor = todayBarColor,
                compact = compact
            )

            if (!progress.isPrnOnly) {
                LinearProgressIndicator(
                    progress = { animatedTodayFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(RoundedCornerShape(6.dp)),
                    color = todayBarColor,
                    trackColor = todayTrackColor
                )
            }

            ProgressSectionStats(
                primaryText = when {
                    progress.isPrnOnly -> pluralStringResource(R.plurals.tprog_prn_today_body, progress.todayCompletedSessions, progress.todayCompletedSessions)
                    progress.isTodaySuspended -> stringResource(R.string.tprog_paused_today_body)
                    progress.todayTotalSessions == 0 -> stringResource(R.string.tprog_no_today_body)
                    else -> stringResource(R.string.tprog_today_done_fmt, progress.todayCompletedSessions, progress.todayTotalSessions)
                },
                pendingText = if (!progress.isPrnOnly && !progress.isTodaySuspended && progress.todayTotalSessions > 0) {
                    pluralStringResource(R.plurals.tprog_pending_count, progress.todayPendingSessions, progress.todayPendingSessions)
                } else null,
                omittedText = if (!progress.isPrnOnly && !progress.isTodaySuspended && progress.todayTotalSessions > 0 && progress.todayOmittedSessions > 0) {
                    pluralStringResource(R.plurals.tprog_omitted_count, progress.todayOmittedSessions, progress.todayOmittedSessions)
                } else null,
                highlightComplete = isTodayCompleted,
                successColor = successColor,
                dangerColor = dangerColor
            )
        }

        if (isCompleted && onShowCompletionSummary != null) {
            TextButton(
                onClick = onShowCompletionSummary,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
            ) {
                ActionButtonLabel(
                    text = stringResource(R.string.tprog_view_completion),
                    icon = MedIcons.CheckCircle,
                    iconSize = 15.dp,
                    spacing = 5.dp,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = successColor
                )
            }
        }
    }
}

@Composable
internal fun ProgressSectionHeaderRow(
    icon: ImageVector,
    title: String,
    valueText: String,
    accentColor: Color,
    compact: Boolean
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackValue = if (compact) {
            maxWidth < 260.dp || fontScale >= 1.25f
        } else {
            maxWidth < 360.dp || fontScale >= 1.15f
        }
        val titleRow: @Composable (Modifier) -> Unit = { mod ->
            Row(
                modifier = mod,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(if (compact) 16.dp else 18.dp)
                )
                Text(
                    text = title,
                    style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2
                )
            }
        }
        val valuePill: @Composable () -> Unit = {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accentColor.copy(alpha = 0.12f)
            ) {
                Text(
                    text = valueText,
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        if (stackValue) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                titleRow(Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    valuePill()
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                titleRow(Modifier.weight(1f))
                valuePill()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgressSectionStats(
    primaryText: String,
    pendingText: String?,
    omittedText: String?,
    highlightComplete: Boolean,
    successColor: Color,
    dangerColor: Color
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = primaryText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (pendingText != null || omittedText != null) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (pendingText != null) {
                    Text(
                        text = pendingText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (highlightComplete) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (highlightComplete) successColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (omittedText != null) {
                    Text(
                        text = omittedText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = dangerColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
