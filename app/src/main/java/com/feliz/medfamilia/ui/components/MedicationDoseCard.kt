package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedStatusBadge
import com.feliz.medfamilia.ui.screens.RazonDialog
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.DateTimeUtils

/**
 * Tarjeta reutilizable y adaptable para mostrar un medicamento programado del día
 * en cualquier estado (pendiente, stock bajo, agotado, tomado, fuera de horario, no tomado).
 *
 * Estructura sin alturas fijas ni rellenos invisibles:
 * 1. Encabezado común (icono de estado/tipo, nombre, dosis/presentación y hora programada).
 * 2. Etiquetas compactas de estado (wrapContentWidth en FlowRow).
 * 3. Metadatos consecutivos opcionales (hora real, usuario responsable, motivo/razón).
 * 4. Acciones inmediatas sin huecos de minimumInteractiveComponentSize (48.dp) innecesarios.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MedicationDoseCard(
    log: MedicationLog,
    medicationName: String,
    medicationDose: String,
    medicationTipo: String,
    stockDisponible: Boolean,
    stockCantidad: Double,
    markedByName: String?,
    inventoryPrivate: Boolean = false,
    canMarkTaken: Boolean = true,
    canMarkNotTaken: Boolean = true,
    canRevert: Boolean = true,
    offlineStatus: com.feliz.medfamilia.util.OfflineDoseStatus? = null,
    onMarkTaken: (customHoraReal: String?, offScheduleReason: String?) -> Unit,
    onMarkRazon: (String) -> Unit,
    onUndo: () -> Unit,
    onInspectMedication: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isTaken = log.estado == "tomado"
    val isAutoOverdueVisual = com.feliz.medfamilia.util.DoseAutoClosurePolicy.isAutoOverdueVisual(log)
    val isForgotten = log.estado == "olvidado" || isAutoOverdueVisual
    val isLocked24h = com.feliz.medfamilia.util.DoseAutoClosurePolicy.shouldLockActions(log)
    val canRevertDose = canRevert && !isLocked24h && !isAutoOverdueVisual &&
        DateTimeUtils.isWithin24Hours(log.fecha, log.horaReal, log.horaProgramada)
    // Reglas existentes de stock preservadas sin cambios (ocultas si el inventario vinculado es privado)
    val stockAgotado = !inventoryPrivate && stockCantidad <= 0.0 && medicationTipo == "pastilla"
    val stockBajo = !inventoryPrivate && !stockAgotado && stockCantidad <= 5.0 && medicationTipo == "pastilla"
    val isOutOfStock = !inventoryPrivate && (stockAgotado || !stockDisponible)

    var showRazonDialog by remember { mutableStateOf(false) }
    var showOutOfScheduleDialog by remember { mutableStateOf(false) }

    val semantic = MedTheme.colors
    val isDark = MedTheme.isDark
    val baseSurface = MaterialTheme.colorScheme.surface

    val containerColor = when {
        isTaken -> lerp(baseSurface, semantic.successContainer, if (isDark) 0.28f else 0.42f)
        isForgotten -> lerp(baseSurface, semantic.dangerContainer, if (isDark) 0.26f else 0.38f)
        isOutOfStock -> lerp(baseSurface, semantic.dangerContainer, if (isDark) 0.22f else 0.30f)
        else -> baseSurface
    }
    val borderColor = when {
        isTaken -> semantic.success.copy(alpha = 0.42f)
        isForgotten || isOutOfStock -> semantic.danger.copy(alpha = 0.42f)
        stockBajo -> semantic.warning.copy(alpha = 0.48f)
        else -> semantic.cardBorder
    }

    if (showRazonDialog) {
        RazonDialog(
            medicationName = medicationName,
            onConfirm = { razon ->
                onMarkRazon(razon)
                showRazonDialog = false
            },
            onDismiss = { showRazonDialog = false }
        )
    }

    if (showOutOfScheduleDialog) {
        OutOfScheduleDoseDialog(
            medicationName = medicationName,
            scheduledFecha = log.fecha,
            horaProgramada = log.horaProgramada,
            ventanaInicio = log.horaProgramada,
            ventanaFin = log.ventanaFin,
            onConfirmActualTime = { customHora, reason ->
                showOutOfScheduleDialog = false
                onMarkTaken(customHora, reason)
            },
            onDismiss = { showOutOfScheduleDialog = false }
        )
    }

    val presentationLine = remember(medicationDose, medicationTipo) {
        buildString {
            if (medicationDose.isNotBlank()) append(medicationDose.trim())
            if (medicationTipo.isNotBlank() &&
                !medicationDose.contains(medicationTipo, ignoreCase = true)
            ) {
                if (isNotEmpty()) append(" · ")
                append(medicationTipo.replaceFirstChar { it.uppercase() })
            }
        }
    }

    val scheduledDisplay = remember(log.horaProgramada) {
        DateTimeUtils.formatTimeForDisplay(log.horaProgramada)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .let { mod ->
                if (onInspectMedication != null) mod.clickable(onClick = onInspectMedication) else mod
            },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isTaken || isForgotten) 0.dp else 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            // 1. Encabezado común: icono, nombre + dosis/presentación y hora programada
            MedicationDoseCardHeader(
                medicationName = medicationName,
                presentationLine = presentationLine,
                medicationTipo = medicationTipo,
                scheduledDisplay = scheduledDisplay,
                isTaken = isTaken,
                isForgotten = isForgotten,
                isOutOfStock = isOutOfStock,
                canInspect = onInspectMedication != null
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                thickness = 0.6.dp,
                color = borderColor.copy(alpha = 0.35f)
            )

            // 2. Estado, metadatos y acciones organizados consecutivamente sin espacios vacíos
            if (offlineStatus != null) {
                val offTone = if (offlineStatus == com.feliz.medfamilia.util.OfflineDoseStatus.PENDING) MedBadgeTone.WARNING else MedBadgeTone.DANGER
                val offLabel = stringResource(
                    when (offlineStatus) {
                        com.feliz.medfamilia.util.OfflineDoseStatus.PENDING -> R.string.offline_status_pending
                        com.feliz.medfamilia.util.OfflineDoseStatus.FAILED_EXPIRED -> R.string.offline_status_expired
                        com.feliz.medfamilia.util.OfflineDoseStatus.CONFLICT -> R.string.offline_status_conflict
                        com.feliz.medfamilia.util.OfflineDoseStatus.FAILED -> R.string.offline_status_failed
                    }
                )
                MedStatusBadge(
                    label = offLabel,
                    icon = if (offlineStatus == com.feliz.medfamilia.util.OfflineDoseStatus.PENDING) MedIcons.Schedule else MedIcons.Warning,
                    tone = offTone
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            when {
                isTaken -> {
                    MedicationDoseTakenBody(
                        log = log,
                        markedByName = markedByName,
                        canRevertDose = canRevertDose,
                        isLocked24h = isLocked24h,
                        onUndo = onUndo
                    )
                }
                isForgotten -> {
                    MedicationDoseMissedBody(
                        log = log,
                        markedByName = markedByName,
                        canRevertDose = canRevertDose,
                        isLocked24h = isLocked24h,
                        isAutoOverdueVisual = isAutoOverdueVisual,
                        onUndo = onUndo
                    )
                }
                else -> {
                    MedicationDosePendingBody(
                        log = log,
                        medicationTipo = medicationTipo,
                        stockCantidad = stockCantidad,
                        stockDisponible = stockDisponible,
                        stockAgotado = stockAgotado,
                        stockBajo = stockBajo,
                        canMarkTaken = canMarkTaken && !isLocked24h,
                        canMarkNotTaken = canMarkNotTaken && !isLocked24h,
                        isLocked24h = isLocked24h,
                        onTriggerTaken = {
                            val currentHora = DateTimeUtils.getCurrentTimeString()
                            val outside = DateTimeUtils.isOutsideScheduleWindow(
                                fechaLog = log.fecha,
                                horaReal = currentHora,
                                horaProgramada = log.horaProgramada,
                                ventanaInicio = log.horaProgramada,
                                ventanaFin = log.ventanaFin
                            )
                            if (outside) {
                                showOutOfScheduleDialog = true
                            } else {
                                onMarkTaken(null, null)
                            }
                        },
                        onTriggerNotTaken = { showRazonDialog = true }
                    )
                }
            }
        }
    }
}

@Composable
private fun MedicationDoseCardHeader(
    medicationName: String,
    presentationLine: String,
    medicationTipo: String,
    scheduledDisplay: String,
    isTaken: Boolean,
    isForgotten: Boolean,
    isOutOfStock: Boolean,
    canInspect: Boolean
) {
    val semantic = MedTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isTaken -> semantic.success
                        isForgotten || isOutOfStock -> semantic.danger
                        else -> MaterialTheme.colorScheme.primaryContainer
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            when {
                isTaken -> Icon(
                    imageVector = MedIcons.CheckCircle,
                    contentDescription = stringResource(R.string.crev_status_taken),
                    tint = semantic.onSuccess,
                    modifier = Modifier.size(20.dp)
                )
                isForgotten -> Icon(
                    imageVector = MedIcons.Cancel,
                    contentDescription = stringResource(R.string.crev_status_missed),
                    tint = semantic.onDanger,
                    modifier = Modifier.size(20.dp)
                )
                isOutOfStock -> Icon(
                    imageVector = MedIcons.Warning,
                    contentDescription = stringResource(R.string.mdose_out_of_stock),
                    tint = semantic.onDanger,
                    modifier = Modifier.size(20.dp)
                )
                else -> MedicationTypeIcon(
                    tipo = medicationTipo,
                    size = 22.dp,
                    tint = MaterialTheme.colorScheme.primary,
                    contentDescription = medicationTipo
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = medicationName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (canInspect) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(
                        imageVector = MedIcons.Info,
                        contentDescription = stringResource(R.string.mdose_view_detail_cd),
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                    )
                }
            }
            if (presentationLine.isNotEmpty()) {
                Text(
                    text = presentationLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (scheduledDisplay.isNotBlank()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = MedIcons.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = scheduledDisplay,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicationDoseTakenBody(
    log: MedicationLog,
    markedByName: String?,
    canRevertDose: Boolean,
    isLocked24h: Boolean = false,
    onUndo: () -> Unit
) {
    val semantic = MedTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            MedStatusBadge(
                label = stringResource(R.string.crev_status_taken),
                icon = MedIcons.CheckCircle,
                tone = MedBadgeTone.SUCCESS
            )
            if (log.fueraDeHorario) {
                MedStatusBadge(
                    label = stringResource(R.string.mdose_off_schedule),
                    icon = MedIcons.Schedule,
                    tone = MedBadgeTone.WARNING
                )
            }
            when (log.stockUpdateStatus) {
                com.feliz.medfamilia.util.DoseStockPolicy.STOCK_STATUS_DEDUCTED -> {
                    val qtyStr = log.stockDeducted?.let {
                        com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(it)
                    } ?: "0"
                    MedStatusBadge(
                        label = stringResource(R.string.dose_stock_deducted_fmt, qtyStr),
                        icon = MedIcons.Stock,
                        tone = MedBadgeTone.INFO
                    )
                }
                com.feliz.medfamilia.util.DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_PRIVATE -> {
                    MedStatusBadge(
                        label = stringResource(R.string.dose_stock_not_updated_private),
                        icon = MedIcons.Lock,
                        tone = MedBadgeTone.WARNING
                    )
                }
                com.feliz.medfamilia.util.DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_NO_STOCK -> {
                    MedStatusBadge(
                        label = stringResource(R.string.dose_stock_not_updated_empty),
                        icon = MedIcons.Info,
                        tone = MedBadgeTone.NEUTRAL
                    )
                }
                com.feliz.medfamilia.util.DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_DISABLED -> {
                    MedStatusBadge(
                        label = stringResource(R.string.dose_stock_not_updated_disabled),
                        icon = MedIcons.Info,
                        tone = MedBadgeTone.NEUTRAL
                    )
                }
                else -> {
                    val d = log.stockDeducted
                    if (d != null && d > 1e-6) {
                        MedStatusBadge(
                            label = stringResource(
                                R.string.dose_stock_deducted_fmt,
                                com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(d)
                            ),
                            icon = MedIcons.Stock,
                            tone = MedBadgeTone.INFO
                        )
                    }
                }
            }
        }

        if (!log.horaReal.isNullOrBlank()) {
            MetadataLine(
                icon = MedIcons.Schedule,
                iconTint = if (log.fueraDeHorario) semantic.warning else semantic.success,
                text = stringResource(R.string.mdose_real_time_fmt, DateTimeUtils.formatTimeForDisplay(log.horaReal)),
                fontWeight = FontWeight.Medium,
                textColor = MaterialTheme.colorScheme.onSurface
            )
        }

        if (!markedByName.isNullOrBlank()) {
            MetadataLine(
                icon = MedIcons.Person,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                text = "${stringResource(R.string.crev_lbl_recorded_by)}: $markedByName"
            )
        }

        if (!log.razon.isNullOrBlank()) {
            ReasonAccentLine(
                text = stringResource(if (log.fueraDeHorario) R.string.mdose_reason_fmt else R.string.mdose_obs_fmt, log.razon),
                accentColor = if (log.fueraDeHorario) semantic.warning else semantic.success
            )
        }

        if (log.lastReversalReason.isNotBlank()) {
            ReasonAccentLine(
                text = stringResource(
                    R.string.mdose_last_reversal_fmt,
                    log.lastReversalReason,
                    log.lastReversalByName.ifBlank { markedByName.orEmpty() }
                ),
                accentColor = MaterialTheme.colorScheme.primary
            )
        }

        if (canRevertDose) {
            CompactRevertAction(onUndo = onUndo)
        } else if (isLocked24h) {
            MetadataLine(
                icon = MedIcons.Lock,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                text = stringResource(R.string.mdose_locked_24h)
            )
        }
    }
}

@Composable
fun PrivateInventoryDoseConfirmDialog(
    medicationName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        icon = {
            Icon(
                imageVector = MedIcons.Lock,
                contentDescription = null,
                tint = MedTheme.colors.warning
            )
        },
        title = {
            Text(
                text = stringResource(R.string.dose_priv_inv_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = stringResource(R.string.dose_priv_inv_body_fmt, medicationName),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(stringResource(R.string.dose_priv_inv_confirm_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicationDoseMissedBody(
    log: MedicationLog,
    markedByName: String?,
    canRevertDose: Boolean,
    isLocked24h: Boolean = false,
    isAutoOverdueVisual: Boolean = false,
    onUndo: () -> Unit
) {
    val semantic = MedTheme.colors
    val isAuto = com.feliz.medfamilia.util.DoseAutoClosurePolicy.isAutoMissed(log) || isAutoOverdueVisual
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            MedStatusBadge(
                label = stringResource(
                    when {
                        isAutoOverdueVisual -> R.string.dose_status_overdue_pending
                        isAuto -> R.string.dose_status_missed_auto
                        else -> R.string.crev_status_missed
                    }
                ),
                icon = if (isAuto) MedIcons.Schedule else MedIcons.Cancel,
                tone = MedBadgeTone.DANGER
            )
            if (log.fueraDeHorario) {
                MedStatusBadge(
                    label = stringResource(R.string.mdose_off_schedule),
                    icon = MedIcons.Schedule,
                    tone = MedBadgeTone.WARNING
                )
            }
        }

        if (!log.horaReal.isNullOrBlank()) {
            MetadataLine(
                icon = MedIcons.Schedule,
                iconTint = semantic.danger,
                text = stringResource(R.string.mdose_recorded_time_fmt, DateTimeUtils.formatTimeForDisplay(log.horaReal)),
                fontWeight = FontWeight.Medium,
                textColor = MaterialTheme.colorScheme.onSurface
            )
        }

        if (!isAuto && !markedByName.isNullOrBlank()) {
            MetadataLine(
                icon = MedIcons.Person,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                text = "${stringResource(R.string.crev_lbl_recorded_by)}: $markedByName"
            )
        }

        val displayReason = log.razon?.takeIf { it.isNotBlank() }
            ?: if (isAutoOverdueVisual) com.feliz.medfamilia.util.DoseAutoClosurePolicy.REASON_AUTO_NOT_RECORDED else null
        if (!displayReason.isNullOrBlank()) {
            ReasonAccentLine(
                text = stringResource(R.string.mdose_reason_fmt, displayReason),
                accentColor = semantic.danger
            )
        }

        if (log.lastReversalReason.isNotBlank() && log.lastReversalReason != displayReason) {
            ReasonAccentLine(
                text = stringResource(
                    R.string.mdose_last_reversal_fmt,
                    log.lastReversalReason,
                    log.lastReversalByName.ifBlank { markedByName.orEmpty() }
                ),
                accentColor = MaterialTheme.colorScheme.primary
            )
        }

        if (canRevertDose) {
            CompactRevertAction(onUndo = onUndo)
        } else if (isLocked24h || isAutoOverdueVisual) {
            MetadataLine(
                icon = MedIcons.Lock,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                text = stringResource(R.string.mdose_locked_24h)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun MedicationDosePendingBody(
    log: MedicationLog,
    medicationTipo: String,
    stockCantidad: Double,
    stockDisponible: Boolean,
    stockAgotado: Boolean,
    stockBajo: Boolean,
    canMarkTaken: Boolean,
    canMarkNotTaken: Boolean,
    isLocked24h: Boolean = false,
    onTriggerTaken: () -> Unit,
    onTriggerNotTaken: () -> Unit
) {
    val isOutOfStock = stockAgotado || !stockDisponible
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            when {
                isOutOfStock -> {
                    MedStatusBadge(
                        label = stringResource(R.string.mdose_out_of_stock),
                        icon = MedIcons.Warning,
                        tone = MedBadgeTone.DANGER
                    )
                }
                stockBajo -> {
                    MedStatusBadge(
                        label = stringResource(R.string.crev_status_pending),
                        icon = MedIcons.Schedule,
                        tone = MedBadgeTone.INFO
                    )
                    val qtyLabel = if (stockCantidad % 1.0 == 0.0) stockCantidad.toInt().toString() else stockCantidad.toString()
                    val unitLabel = medicationTipo.ifBlank { stringResource(R.string.mdose_unit_short) }
                    MedStatusBadge(
                        label = stringResource(R.string.mdose_low_stock_fmt, qtyLabel, unitLabel),
                        icon = MedIcons.Warning,
                        tone = MedBadgeTone.WARNING
                    )
                }
                else -> {
                    MedStatusBadge(
                        label = stringResource(R.string.crev_status_pending),
                        icon = MedIcons.Schedule,
                        tone = MedBadgeTone.INFO
                    )
                }
            }
        }

        if (log.lastReversalReason.isNotBlank()) {
            ReasonAccentLine(
                text = stringResource(
                    R.string.mdose_last_reversal_fmt,
                    log.lastReversalReason,
                    log.lastReversalByName
                ),
                accentColor = MaterialTheme.colorScheme.primary
            )
        }

        if (canMarkTaken || canMarkNotTaken) {
            val fontScale = LocalDensity.current.fontScale
            // Evita el relleno vertical invisible de 48.dp de Material 3 manteniendo altura táctil cómoda (38.dp)
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackButtons = maxWidth < 280.dp || fontScale >= 1.2f
                    val takenEnabled = canMarkTaken && stockDisponible && !stockAgotado
                    val takenLabel = stringResource(if (canMarkTaken) R.string.crev_status_taken else R.string.mdose_taken_blocked)
                    val notTakenLabel = stringResource(if (canMarkNotTaken) R.string.crev_status_missed else R.string.mdose_not_taken_blocked)

                    if (stackButtons) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = onTriggerTaken,
                                enabled = takenEnabled,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 38.dp),
                                shape = MaterialTheme.shapes.small
                            ) {
                                ActionButtonLabel(
                                    text = takenLabel,
                                    icon = MedIcons.CheckCircle,
                                    iconSize = 16.dp,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            OutlinedButton(
                                onClick = onTriggerNotTaken,
                                enabled = canMarkNotTaken,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 38.dp),
                                shape = MaterialTheme.shapes.small
                            ) {
                                ActionButtonLabel(
                                    text = notTakenLabel,
                                    icon = MedIcons.Cancel,
                                    iconSize = 16.dp,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onTriggerTaken,
                                enabled = takenEnabled,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp),
                                shape = MaterialTheme.shapes.small
                            ) {
                                ActionButtonLabel(
                                    text = takenLabel,
                                    icon = MedIcons.CheckCircle,
                                    iconSize = 16.dp,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            OutlinedButton(
                                onClick = onTriggerNotTaken,
                                enabled = canMarkNotTaken,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp),
                                shape = MaterialTheme.shapes.small
                            ) {
                                ActionButtonLabel(
                                    text = notTakenLabel,
                                    icon = MedIcons.Cancel,
                                    iconSize = 16.dp,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        } else if (isLocked24h) {
            MetadataLine(
                icon = MedIcons.Lock,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                text = stringResource(R.string.mdose_locked_24h)
            )
        } else {
            Text(
                text = stringResource(R.string.mdose_readonly_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MetadataLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    text: String,
    fontWeight: FontWeight = FontWeight.Normal,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = iconTint
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = fontWeight,
            color = textColor,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ReasonAccentLine(
    text: String,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(99.dp))
                .background(accentColor.copy(alpha = 0.8f))
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 1.dp)
        )
    }
}

/**
 * Botón «Revertir» compacto alineado inmediatamente debajo de la información de administración.
 * Anula el relleno invisible de 48.dp de Material 3 (LocalMinimumInteractiveComponentSize)
 * que generaba un espacio vacío entre el texto y el botón.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompactRevertAction(onUndo: () -> Unit) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onUndo,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.heightIn(min = 34.dp)
            ) {
                ActionButtonLabel(
                    text = stringResource(R.string.crev_btn_revert),
                    icon = MedIcons.Undo,
                    iconSize = 15.dp,
                    spacing = 5.dp,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
