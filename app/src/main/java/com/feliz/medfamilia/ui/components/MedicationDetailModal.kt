package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.components.designsystem.MedIconButton
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.MedicationHistoryEntry
import com.feliz.medfamilia.util.MedicationQuickInfo

/**
 * Ventana modal moderna y de solo lectura con la ficha completa del medicamento.
 * Nunca modifica el estado de administración ni los datos almacenados.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicationDetailModal(
    info: MedicationQuickInfo,
    onDismiss: () -> Unit
) {
    val semantic = MedTheme.colors
    var showAllHistory by remember(info.medicationId) { mutableStateOf(false) }

    val (badgeBg, badgeFg) = when (info.statusTone) {
        "SUCCESS" -> semantic.successContainer to semantic.success
        "WARNING" -> semantic.warningContainer to semantic.warning
        "ERROR" -> semantic.dangerContainer to semantic.danger
        "MUTED" -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(max = 760.dp),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Encabezado moderno con nombre, icono y estado visual
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        MedicationTypeIcon(
                            tipo = info.medicationTipo,
                            size = 32.dp,
                            tint = MaterialTheme.colorScheme.primary,
                            contentDescription = info.medicationTipo
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = info.medicationName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeBg
                            ) {
                                Text(
                                    text = info.statusBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                            if (!info.tratamientoNombre.isNullOrBlank()) {
                                Text(
                                    text = info.tratamientoNombre,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    MedIconButton(
                        icon = MedIcons.Close,
                        contentDescription = stringResource(R.string.mdet_close_cd),
                        onClick = onDismiss
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Contenido desplazable organizado en secciones A–E
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // A. Información general
                    DetailSectionCard(
                        icon = Icons.Default.LocalHospital,
                        title = stringResource(R.string.mdet_sec_a)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (info.concentracion.isNotBlank()) {
                                InfoKeyValueRow(stringResource(R.string.mdet_lbl_conc), info.concentracion)
                            }
                            if (info.formaFarmaceutica.isNotBlank()) {
                                InfoKeyValueRow(stringResource(R.string.mdet_lbl_form), info.formaFarmaceutica)
                            }
                            if (info.descripcion.isNotBlank()) {
                                InfoKeyValueRow(stringResource(R.string.tcomp_lbl_desc), info.descripcion)
                            }
                            if (info.indicaciones.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.mdet_lbl_indications),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                info.indicaciones.forEach { line ->
                                    Text(
                                        text = "• $line",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.mdet_no_indications),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontStyle = FontStyle.Italic,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (info.observaciones.isNotEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.mdet_lbl_obs),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                info.observaciones.forEach { obs ->
                                    Text(
                                        text = "• $obs",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // B. Información del tratamiento
                    info.treatmentSummary?.let { tr ->
                        DetailSectionCard(
                            icon = Icons.Default.DateRange,
                            title = stringResource(R.string.mdet_sec_b)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                InfoKeyValueRow(stringResource(R.string.tcomp_lbl_treatment), tr.nombre)
                                InfoKeyValueRow(stringResource(R.string.crev_lbl_patient), tr.paciente)
                                InfoKeyValueRow(stringResource(R.string.smov_lbl_status), tr.estado)
                                InfoKeyValueRow(stringResource(R.string.tcomp_lbl_start), tr.fechaInicio)
                                InfoKeyValueRow(stringResource(R.string.mdet_lbl_end_date), tr.fechaFin)
                                InfoKeyValueRow(stringResource(R.string.mdet_lbl_tr_dur), tr.duracionCalendario)
                                InfoKeyValueRow(stringResource(R.string.mdet_lbl_elapsed), tr.tiempoTranscurrido)
                                InfoKeyValueRow(stringResource(R.string.mdet_lbl_effective), tr.tiempoEfectivo)
                                if (tr.tiempoSuspension != "0 días" && tr.tiempoSuspension.isNotBlank()) {
                                    InfoKeyValueRow(stringResource(R.string.mdet_lbl_suspended), tr.tiempoSuspension)
                                }
                                if (tr.motivoSuspension.isNotBlank()) {
                                    InfoKeyValueRow(stringResource(R.string.mdet_lbl_suspend_reason), tr.motivoSuspension)
                                }
                                tr.porcentajeProgreso?.let { pct ->
                                    Spacer(Modifier.height(2.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            stringResource(R.string.mdet_lbl_progress),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            "${pct.coerceIn(0, 100)} %",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (pct.coerceIn(0, 100)) / 100f },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                }
                            }
                        }
                    } ?: run {
                        if (!info.duracionTratamiento.isNullOrBlank()) {
                            DetailSectionCard(
                                icon = Icons.Default.DateRange,
                                title = stringResource(R.string.mdet_sec_b_alt)
                            ) {
                                Text(
                                    text = info.duracionTratamiento,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // C. Dosificación y horarios
                    DetailSectionCard(
                        icon = Icons.Default.Schedule,
                        title = stringResource(R.string.mdet_sec_c)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            InfoKeyValueRow(stringResource(R.string.mdet_lbl_prescribed), info.dosisYCantidad)
                            if (info.unidadMedida.isNotBlank()) {
                                InfoKeyValueRow(stringResource(R.string.mdet_lbl_unit), info.unidadMedida)
                            }
                            InfoKeyValueRow(stringResource(R.string.mdet_lbl_freq), info.frecuencia)
                            if (info.viaAdministracion.isNotBlank()) {
                                InfoKeyValueRow(stringResource(R.string.mdet_lbl_route), info.viaAdministracion)
                            }
                            if (info.duracionPrevista.isNotBlank()) {
                                InfoKeyValueRow(stringResource(R.string.mdet_lbl_planned_dur), info.duracionPrevista)
                            }
                            if (info.proximaAdministracion.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = semantic.successContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.MedicalServices,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = semantic.success
                                        )
                                        Text(
                                            text = stringResource(R.string.mdet_next_admin_fmt, info.proximaAdministracion),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            Text(
                                text = stringResource(R.string.mdet_lbl_schedules),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (info.horariosProgramados.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.mdet_no_schedules),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontStyle = FontStyle.Italic,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    info.horariosProgramados.forEach { slot ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                text = slot,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // D. Historial de administración
                    DetailSectionCard(
                        icon = Icons.Default.History,
                        title = stringResource(R.string.mdet_sec_d)
                    ) {
                        when {
                            info.isHistoryRestricted -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.mdet_hist_restricted),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            info.isHistoryLoading -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                    Text(
                                        text = stringResource(R.string.mdet_hist_loading),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            info.administrationHistory.isEmpty() -> {
                                Text(
                                    text = stringResource(R.string.mdet_hist_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontStyle = FontStyle.Italic,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            else -> {
                                val takenCount = info.administrationHistory.count { !it.isReversion && it.estado.startsWith("TOMADO") }
                                val missedCount = info.administrationHistory.count { !it.isReversion && (it.estado == "NO TOMADO" || it.estado == "OMITIDO" || it.estado == "CANCELADO") }
                                val pendingCount = info.administrationHistory.count { !it.isReversion && it.estado == "PENDIENTE" }
                                val revCount = info.administrationHistory.count { it.isReversion }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    LabelWithCounterBadge(
                                        label = stringResource(R.string.mdet_cnt_taken),
                                        count = takenCount,
                                        tone = CounterBadgeTone.CHAT,
                                        size = CounterBadgeSize.COMPACT,
                                        showZero = true
                                    )
                                    LabelWithCounterBadge(
                                        label = stringResource(R.string.mdet_cnt_missed),
                                        count = missedCount,
                                        tone = CounterBadgeTone.ALERT,
                                        size = CounterBadgeSize.COMPACT,
                                        showZero = true
                                    )
                                    LabelWithCounterBadge(
                                        label = stringResource(R.string.mdet_cnt_pending),
                                        count = pendingCount,
                                        tone = CounterBadgeTone.PRIMARY,
                                        size = CounterBadgeSize.COMPACT,
                                        showZero = true
                                    )
                                    if (revCount > 0) {
                                        LabelWithCounterBadge(
                                            label = stringResource(R.string.mdet_cnt_reversions),
                                            count = revCount,
                                            tone = CounterBadgeTone.WARNING,
                                            size = CounterBadgeSize.COMPACT,
                                            showZero = false
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))

                                val limit = if (showAllHistory) info.administrationHistory.size else 20
                                val visibleEntries = info.administrationHistory.take(limit)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    visibleEntries.forEach { entry ->
                                        HistoryEntryRow(entry)
                                    }
                                }
                                if (info.administrationHistory.size > 20) {
                                    TextButton(
                                        onClick = { showAllHistory = !showAllHistory },
                                        modifier = Modifier.align(Alignment.CenterHorizontally)
                                    ) {
                                        ActionButtonLabel(
                                            text = stringResource(if (showAllHistory) R.string.mdet_show_recent else R.string.mdet_show_full),
                                            icon = Icons.Default.History,
                                            iconSize = 15.dp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // E. Información adicional
                    val hasAdditionalSection = info.profesionalResponsable.isNotBlank() ||
                        info.fechaRegistro.isNotBlank() ||
                        info.ultimaModificacion.isNotBlank() ||
                        info.detallesAdicionales.isNotEmpty()
                    if (hasAdditionalSection) {
                        DetailSectionCard(
                            icon = Icons.Default.Info,
                            title = stringResource(R.string.mdet_sec_e)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (info.profesionalResponsable.isNotBlank()) {
                                    InfoKeyValueRow(stringResource(R.string.mdet_lbl_doctor), info.profesionalResponsable)
                                }
                                if (info.fechaRegistro.isNotBlank()) {
                                    InfoKeyValueRow(stringResource(R.string.mdet_lbl_reg_date), info.fechaRegistro)
                                }
                                if (info.ultimaModificacion.isNotBlank()) {
                                    InfoKeyValueRow(stringResource(R.string.mdet_lbl_last_mod), info.ultimaModificacion)
                                }
                                info.detallesAdicionales
                                    .filterNot { (k, _) ->
                                        k == "Profesional responsable" && info.profesionalResponsable.isNotBlank()
                                    }
                                    .forEach { (label, value) ->
                                        InfoKeyValueRow(label, value)
                                    }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Pie con botón visible para cerrar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    MedPrimaryButton(
                        text = stringResource(R.string.action_close),
                        icon = MedIcons.Close,
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryEntryRow(entry: MedicationHistoryEntry) {
    val semantic = MedTheme.colors
    val isOutOfSchedule = entry.estado.contains("fuera de horario", ignoreCase = true)
    val isTaken = entry.estado.startsWith("TOMADO", ignoreCase = true)
    val isAutoMissed = entry.isAutoMissed || entry.estado.contains("automático 24 h", ignoreCase = true)
    val isManualMissed = entry.isManualMissed || (!isAutoMissed && entry.estado.startsWith("NO TOMADO", ignoreCase = true))
    val isMissed = isAutoMissed || isManualMissed || entry.estado == "OMITIDO" || entry.estado == "CANCELADO"
    val (bgColor, accentColor, badgeBg, badgeFg, badgeLabel) = when {
        entry.isReversion -> listOf(
            semantic.warningContainer.copy(alpha = 0.35f),
            semantic.warning,
            semantic.warningContainer,
            semantic.onWarningContainer,
            entry.estado
        )
        isTaken && isOutOfSchedule -> listOf(
            semantic.warningContainer.copy(alpha = 0.30f),
            semantic.warning,
            semantic.warningContainer,
            semantic.onWarningContainer,
            stringResource(R.string.mdet_taken_off_schedule)
        )
        isTaken -> listOf(
            semantic.successContainer.copy(alpha = 0.32f),
            semantic.success,
            semantic.successContainer,
            semantic.onSuccessContainer,
            entry.estado
        )
        isAutoMissed -> listOf(
            semantic.warningContainer.copy(alpha = 0.28f),
            semantic.warning,
            semantic.warningContainer,
            semantic.onWarningContainer,
            stringResource(R.string.mdet_missed_auto)
        )
        isManualMissed -> listOf(
            semantic.dangerContainer.copy(alpha = 0.32f),
            semantic.danger,
            semantic.dangerContainer,
            semantic.onDangerContainer,
            stringResource(R.string.mdet_missed_manual)
        )
        isMissed -> listOf(
            semantic.dangerContainer.copy(alpha = 0.32f),
            semantic.danger,
            semantic.dangerContainer,
            semantic.onDangerContainer,
            entry.estado
        )
        else -> listOf(
            MaterialTheme.colorScheme.surface,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            entry.estado
        )
    }
    val cardBg = bgColor as Color
    val accent = accentColor as Color
    val pillBg = badgeBg as Color
    val pillFg = badgeFg as Color
    val pillText = badgeLabel as String
    val shortDate = if (entry.fecha.isNotBlank()) DateTimeUtils.formatShortDateDisplay(entry.fecha) else ""

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // 1. Etiqueta de estado independiente arriba (nunca compite con las fechas)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = pillBg
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = when {
                            entry.isReversion -> Icons.Default.History
                            isTaken && isOutOfSchedule -> Icons.Default.Schedule
                            isTaken -> Icons.Default.CheckCircle
                            isAutoMissed -> Icons.Default.Schedule
                            isMissed -> Icons.Default.Cancel
                            else -> Icons.Default.Schedule
                        },
                        contentDescription = null,
                        tint = pillFg,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = pillText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = pillFg,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 2. Fechas y horas en líneas separadas
            if (entry.horaProgramada.isNotBlank()) {
                val progTime = DateTimeUtils.formatTimeForDisplay(entry.horaProgramada)
                Text(
                    text = if (shortDate.isNotBlank()) stringResource(R.string.mdet_prog_dt_fmt, shortDate, progTime)
                    else stringResource(R.string.mdet_prog_t_fmt, progTime),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (entry.horaReal.isNotBlank()) {
                val realTime = DateTimeUtils.formatTimeForDisplay(entry.horaReal)
                val realPrefix = stringResource(if (isTaken) R.string.crev_status_taken else R.string.mdet_recorded_prefix)
                Text(
                    text = if (shortDate.isNotBlank()) stringResource(R.string.mdet_real_dt_fmt, realPrefix, shortDate, realTime)
                    else stringResource(R.string.mdet_real_t_fmt, realPrefix, realTime),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else if (entry.horaProgramada.isBlank() && shortDate.isNotBlank()) {
                Text(
                    text = stringResource(R.string.mdet_date_fmt, shortDate),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (entry.isReversion && (entry.estadoAnterior.isNotBlank() || entry.estadoNuevo.isNotBlank())) {
                Text(
                    text = "${entry.estadoAnterior.ifBlank { stringResource(R.string.mdet_prev_state) }} → ${entry.estadoNuevo.ifBlank { stringResource(R.string.mdet_next_state) }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // 3. Unidad / dosis y responsable al final
            if (entry.detalleDosis.isNotBlank()) {
                Text(
                    text = entry.detalleDosis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (entry.responsable.isNotBlank() && entry.responsable != "—") {
                Text(
                    text = if (isAutoMissed) stringResource(R.string.tr_det_missed_auto_actor)
                    else stringResource(R.string.mdet_responsible_fmt, entry.responsable),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (entry.observaciones.isNotBlank()) {
                Text(
                    text = entry.observaciones,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun InfoKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(0.42f)
                .padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
private fun DetailSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            content()
        }
    }
}
