package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ReportFrequency
import com.feliz.medfamilia.data.model.ReportHistoryEntry
import com.feliz.medfamilia.data.model.ReportScheduleConfig
import com.feliz.medfamilia.ui.components.designsystem.MedIconButton
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.ExportFormat
import com.feliz.medfamilia.util.ReportScheduleEvaluator
import java.time.ZoneId

/**
 * Sección unificada para activar/desactivar independientemente los reportes automáticos
 * diarios, semanales (últimos 7 días), mensuales (mes anterior completado) y anuales de tratamientos médicos.
 * Reutiliza la colección `report_schedules` y `ScheduledReportWorker`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoTreatmentReportsSection(
    schedules: List<ReportScheduleConfig>,
    currentUserId: String,
    activeTimeZoneId: String = ZoneId.systemDefault().id,
    onToggleFrequency: (ReportFrequency, Boolean) -> Unit,
    onChangeTime: (ReportFrequency, String) -> Unit,
    onChangeFormat: (ReportFrequency, ExportFormat) -> Unit,
    onRunNow: (ReportScheduleConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCount = ReportScheduleEvaluator.MANAGED_TREATMENT_FREQUENCIES.count { freq ->
        ReportScheduleEvaluator.findManagedSchedule(schedules, currentUserId, freq)?.enabled == true
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = MedIcons.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                LabelWithCounterBadge(
                    label = stringResource(R.string.atr_section_title),
                    count = activeCount,
                    tone = CounterBadgeTone.TEAL,
                    size = CounterBadgeSize.COMPACT,
                    showZero = true,
                    textStyle = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    fillTextWeight = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = stringResource(R.string.atr_section_sub),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = MedIcons.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(R.string.atr_timezone_fmt, activeTimeZoneId),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            ReportScheduleEvaluator.MANAGED_TREATMENT_FREQUENCIES.forEach { frequency ->
                val stored = ReportScheduleEvaluator.findManagedSchedule(schedules, currentUserId, frequency)
                val effective = stored ?: ReportScheduleEvaluator.defaultManagedSchedule(
                    userId = currentUserId,
                    frequency = frequency,
                    timeZoneId = activeTimeZoneId
                )
                val (title, subtitle) = when (frequency) {
                    ReportFrequency.DAILY ->
                        stringResource(R.string.atr_daily_title) to stringResource(R.string.atr_daily_sub)
                    ReportFrequency.WEEKLY ->
                        stringResource(R.string.atr_weekly_title) to stringResource(R.string.atr_weekly_sub)
                    ReportFrequency.YEARLY ->
                        stringResource(R.string.atr_yearly_title) to stringResource(R.string.atr_yearly_sub)
                    ReportFrequency.MONTHLY ->
                        stringResource(R.string.atr_monthly_title) to stringResource(R.string.atr_monthly_sub_fmt, effective.monthlyDayOfMonth)
                }
                val selectedFormat = ExportFormat.entries.firstOrNull {
                    it.name.equals(effective.exportFormat, ignoreCase = true)
                } ?: ExportFormat.PDF

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (effective.enabled) 1.5.dp else 1.dp,
                        color = if (effective.enabled) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = effective.enabled,
                                onCheckedChange = { enabled -> onToggleFrequency(frequency, enabled) }
                            )
                        }

                        if (effective.enabled) {
                            MedTimeSelectorField(
                                label = stringResource(R.string.atr_receive_time_label),
                                timeHhMm = effective.executionTime,
                                onTimeSelected = { hhmm -> onChangeTime(frequency, hhmm) },
                                dialogTitle = stringResource(R.string.atr_receive_time_title_fmt, title),
                                showCurrentTimeShortcut = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(R.string.atr_auto_format),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ExportFormat.entries.forEach { fmt ->
                                        FilterChip(
                                            selected = selectedFormat == fmt,
                                            onClick = { onChangeFormat(frequency, fmt) },
                                            label = { Text(fmt.name, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }

                            if (stored != null && stored.scheduleId.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (stored.lastRunMessage.isNotBlank()) {
                                            stringResource(R.string.atr_last_run_fmt, stored.lastRunStatus, stored.lastRunDate)
                                        } else {
                                            stringResource(R.string.atr_scheduled_fmt, stored.executionTime)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (stored.lastRunStatus) {
                                            "EXITOSO" -> MedTheme.colors.success
                                            "ERROR" -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MedTextButton(
                                        text = stringResource(R.string.atr_run_now),
                                        icon = MedIcons.Play,
                                        onClick = { onRunNow(stored) }
                                    )
                                }
                            }
                        } else if (stored != null && stored.lastRunDate.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.atr_disabled_last_fmt, stored.lastRunDate),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = MedIcons.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.atr_privacy_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Diálogo de detalle de un reporte almacenado en el historial (se abre al pulsar
 * una tarjeta del Historial o directamente desde una notificación de reporte listo).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportHistoryDetailDialog(
    entry: ReportHistoryEntry,
    onDismiss: () -> Unit,
    onOpenInGenerator: (ReportHistoryEntry) -> Unit
) {
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.85f).dp
    val semantic = MedTheme.colors
    val hasRichStats = entry.activeTreatmentsCount > 0 ||
        entry.finishedTreatmentsCount > 0 ||
        entry.completedDoses > 0 ||
        entry.missedDoses > 0 ||
        entry.pendingDoses > 0 ||
        entry.evolutionSummary.isNotBlank() ||
        entry.incidentsSummary.isNotBlank()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 560.dp)
                .heightIn(max = maxHeight),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = MedIcons.Reports,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = entry.title.ifBlank { stringResource(R.string.atr_detail_title_fallback) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    MedIconButton(
                        icon = MedIcons.Close,
                        contentDescription = stringResource(R.string.atr_close_detail_cd),
                        onClick = onDismiss
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = when (entry.status) {
                                "EXPORTADO", "EXITOSO", "GENERADO" -> semantic.successContainer
                                "ERROR" -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = when (entry.status) {
                                "EXPORTADO", "EXITOSO", "GENERADO" -> semantic.onSuccessContainer
                                "ERROR" -> MaterialTheme.colorScheme.onErrorContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        ) {
                            Text(
                                text = entry.status,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = stringResource(if (entry.isAutomatic) R.string.atr_mode_auto else R.string.atr_mode_manual),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (entry.exportFormat.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = entry.exportFormat,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    Text(
                        text = "${entry.module} · ${entry.periodLabel.ifBlank { entry.periodModality }}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.atr_compliance_records_fmt, entry.compliancePercent, entry.totalRecords),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (hasRichStats) {
                                if (entry.activeTreatmentsCount > 0 || entry.finishedTreatmentsCount > 0) {
                                    Text(
                                        text = stringResource(R.string.atr_treatments_stats_fmt, entry.activeTreatmentsCount, entry.finishedTreatmentsCount),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (entry.completedDoses > 0 || entry.missedDoses > 0 || entry.pendingDoses > 0) {
                                    val oosSuffix = if (entry.outOfScheduleDoses > 0) {
                                        stringResource(R.string.atr_doses_oos_suffix_fmt, entry.outOfScheduleDoses)
                                    } else ""
                                    Text(
                                        text = stringResource(
                                            R.string.atr_doses_stats_fmt,
                                            entry.completedDoses,
                                            entry.missedDoses,
                                            entry.pendingDoses,
                                            oosSuffix
                                        ),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (entry.evolutionSummary.isNotBlank()) {
                                    Text(
                                        text = stringResource(R.string.atr_evolution_fmt, entry.evolutionSummary),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (entry.incidentsSummary.isNotBlank()) {
                                    Text(
                                        text = stringResource(R.string.atr_incidents_fmt, entry.incidentsSummary),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (entry.fileName.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = MedIcons.Document,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.atr_file_saved_fmt, entry.fileName),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (entry.notes.isNotBlank()) {
                        Text(
                            text = entry.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            if (entry.generatedAtDisplay.isNotBlank()) append(entry.generatedAtDisplay)
                            if (entry.generatedBy.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(entry.generatedBy)
                            }
                            if (entry.timeZoneId.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(entry.timeZoneId)
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MedTextButton(
                        text = stringResource(R.string.action_close),
                        icon = MedIcons.Close,
                        onClick = onDismiss
                    )
                    MedPrimaryButton(
                        text = stringResource(R.string.atr_open_generator),
                        icon = MedIcons.OpenExternal,
                        onClick = { onOpenInGenerator(entry) }
                    )
                }
            }
        }
    }
}
