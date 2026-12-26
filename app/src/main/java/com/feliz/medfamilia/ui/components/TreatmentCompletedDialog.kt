package com.feliz.medfamilia.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.TreatmentProgress
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TreatmentCompletedDialog(
    treatment: Treatment,
    progress: TreatmentProgress? = null,
    onDismiss: () -> Unit
) {
    val semantic = MedTheme.colors
    val celebrationGreen = semantic.success
    val celebrationGold = semantic.warning
    val celebrationBlue = semantic.brandBlue

    val badgeScale = remember(treatment.treatmentId) { Animatable(0.4f) }
    val confettiProgress = remember(treatment.treatmentId) { Animatable(0f) }

    LaunchedEffect(treatment.treatmentId) {
        badgeScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    LaunchedEffect(treatment.treatmentId) {
        confettiProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing)
        )
    }

    val totalSessions = treatment.completionTotalSessions.takeIf { it > 0 }
        ?: progress?.totalSessions
        ?: 0
    val completedSessions = treatment.completionCompletedSessions.takeIf { it > 0 }
        ?: progress?.completedSessions
        ?: totalSessions
    val completionDateDisplay = treatment.completedDate.ifBlank { treatment.fechaFin }
        .takeIf { it.isNotBlank() }
        ?.let { DateTimeUtils.formatDateDisplay(it) }
        ?: stringResource(R.string.tcomp_today)
    val startDateDisplay = treatment.fechaInicio.takeIf { it.isNotBlank() }
        ?.let { DateTimeUtils.formatDateDisplay(it) }
        ?: stringResource(R.string.common_not_registered)
    val exactTimeDisplay = treatment.completedTime.ifBlank { DateTimeUtils.getCurrentTimeString() }
    val durationDisplay = treatment.completionDurationText
        .ifBlank { progress?.durationText.orEmpty() }
        .ifBlank { stringResource(R.string.tcomp_default_dur) }
    val descriptionDisplay = treatment.notas.ifBlank { treatment.tipoTratamiento.ifBlank { stringResource(R.string.tcomp_default_desc) } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val animVal = confettiProgress.value
                    val particleColors = listOf(
                        celebrationGreen,
                        celebrationGold,
                        celebrationBlue,
                        semantic.brandTurquoise
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val alpha = (1f - animVal).coerceIn(0f, 1f)
                        if (alpha > 0.02f) {
                            val count = 14
                            for (i in 0 until count) {
                                val angle = (2.0 * PI * i) / count
                                val radius = 36f + animVal * 82f
                                val px = center.x + (cos(angle) * radius).toFloat()
                                val py = center.y + (sin(angle) * radius * 0.65f).toFloat()
                                drawCircle(
                                    color = particleColors[i % particleColors.size].copy(alpha = alpha),
                                    radius = if (i % 2 == 0) 6f else 4f,
                                    center = Offset(px, py)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .scale(badgeScale.value)
                            .clip(CircleShape)
                            .background(celebrationGreen.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = MedIcons.CheckCircle,
                            contentDescription = stringResource(R.string.tcomp_cd),
                            tint = celebrationGreen,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.tcomp_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = celebrationGreen,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = stringResource(R.string.tcomp_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = CircleShape,
                    color = celebrationGreen.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = stringResource(R.string.tcomp_badge),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = celebrationGreen
                    )
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompletionDetailRow(stringResource(R.string.crev_lbl_patient), treatment.patientName.ifBlank { stringResource(R.string.crev_lbl_patient) })
                        CompletionDetailRow(stringResource(R.string.tcomp_lbl_treatment), treatment.nombre.ifBlank { stringResource(R.string.tcomp_lbl_treatment) })
                        CompletionDetailRow(stringResource(R.string.tcomp_lbl_desc), descriptionDisplay)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        CompletionDetailRow(stringResource(R.string.tcomp_lbl_start), startDateDisplay)
                        CompletionDetailRow(stringResource(R.string.tcomp_lbl_end), completionDateDisplay)
                        CompletionDetailRow(stringResource(R.string.tcomp_lbl_time), exactTimeDisplay)
                        CompletionDetailRow(stringResource(R.string.tcomp_lbl_dur), durationDisplay)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        CompletionDetailRow(stringResource(R.string.tcomp_lbl_scheduled), "$totalSessions")
                        CompletionDetailRow(stringResource(R.string.tcomp_lbl_completed), "$completedSessions")
                        CompletionDetailRow(stringResource(R.string.tcomp_lbl_compliance), "100 %", valueColor = celebrationGreen)
                        if (treatment.responsibleProfessional.isNotBlank()) {
                            CompletionDetailRow(stringResource(R.string.tcomp_lbl_prof), treatment.responsibleProfessional)
                        }
                        if (treatment.completedByName.isNotBlank()) {
                            CompletionDetailRow(stringResource(R.string.crev_lbl_recorded_by), treatment.completedByName)
                        }
                    }
                }

                MedPrimaryButton(
                    text = stringResource(R.string.action_close),
                    icon = MedIcons.Close,
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = celebrationGreen,
                        contentColor = semantic.onSuccess
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun CompletionDetailRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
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
            modifier = Modifier.weight(0.45f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.55f)
        )
    }
}
