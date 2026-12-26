package com.feliz.medfamilia.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.SupplyFamilyUndoAccess
import com.feliz.medfamilia.data.model.SupplyUndoAvailability
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.MedicalSupplyPolicy
import com.feliz.medfamilia.util.StockMovementCategory
import com.feliz.medfamilia.util.StockMovementDatePreset
import com.feliz.medfamilia.util.StockMovementExportEngine
import com.feliz.medfamilia.util.StockMovementExportFormat
import com.feliz.medfamilia.util.StockMovementExportResult
import com.feliz.medfamilia.util.StockMovementFilter
import com.feliz.medfamilia.util.StockMovementPolicy
import com.feliz.medfamilia.util.StockMovementTypeFilter
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private data class CategoryVisualStyle(
    val color: Color,
    val containerColor: Color,
    val tone: CounterBadgeTone,
    val icon: ImageVector
)

@StringRes
private fun stockMovementCategoryLabelRes(category: StockMovementCategory): Int = when (category) {
    StockMovementCategory.ENTRADA -> R.string.smov_cat_in
    StockMovementCategory.SALIDA -> R.string.smov_cat_out
    StockMovementCategory.ELIMINACION -> R.string.smov_cat_del
}

@StringRes
private fun stockMovementTypeFilterLabelRes(typeFilter: StockMovementTypeFilter): Int = when (typeFilter) {
    StockMovementTypeFilter.ALL -> R.string.smov_type_all
    StockMovementTypeFilter.ENTRADA -> R.string.smov_type_in
    StockMovementTypeFilter.SALIDA -> R.string.smov_type_out
    StockMovementTypeFilter.AJUSTE -> R.string.smov_type_adj
    StockMovementTypeFilter.TRANSFERENCIA -> R.string.smov_type_transfer
    StockMovementTypeFilter.DEVOLUCION -> R.string.smov_type_return
    StockMovementTypeFilter.ELIMINACION -> R.string.smov_type_del
}

@Composable
private fun categoryStyle(category: StockMovementCategory): CategoryVisualStyle {
    val sem = MedTheme.colors
    return when (category) {
        StockMovementCategory.ENTRADA -> CategoryVisualStyle(
            color = sem.success,
            containerColor = sem.successContainer,
            tone = CounterBadgeTone.CHAT,
            icon = Icons.Default.Add
        )
        StockMovementCategory.SALIDA -> CategoryVisualStyle(
            color = sem.warning,
            containerColor = sem.warningContainer,
            tone = CounterBadgeTone.WARNING,
            icon = Icons.Default.Remove
        )
        StockMovementCategory.ELIMINACION -> CategoryVisualStyle(
            color = sem.danger,
            containerColor = sem.dangerContainer,
            tone = CounterBadgeTone.ALERT,
            icon = Icons.Default.Delete
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StockMovementHistorySection(
    movements: List<StockMovement>,
    isLoading: Boolean,
    hasReadPermission: Boolean,
    familyNames: Map<String, String> = emptyMap(),
    treatmentNames: Map<String, String> = emptyMap(),
    currentUid: String = "",
    familyUndoAccessMap: Map<String, SupplyFamilyUndoAccess> = emptyMap(),
    nowMillis: Long = System.currentTimeMillis(),
    isOnline: Boolean = true,
    inFlightUndoIds: Set<String> = emptySet(),
    externalMedicationFilter: String? = null,
    onExternalFilterConsumed: () -> Unit = {},
    onUndoSupplyUse: ((StockMovement) -> Unit)? = null,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }

    var filter by remember { mutableStateOf(StockMovementFilter()) }
    LaunchedEffect(externalMedicationFilter) {
        val ext = externalMedicationFilter?.trim().orEmpty()
        if (ext.isNotEmpty()) {
            filter = StockMovementFilter(medicationName = ext)
            onExternalFilterConsumed()
        }
    }
    var filtersExpanded by remember { mutableStateOf(false) }
    var selectedMovement by remember { mutableStateOf<StockMovement?>(null) }
    var dateTarget by remember { mutableStateOf<String?>(null) }

    var exportingFormat by remember { mutableStateOf<StockMovementExportFormat?>(null) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var exportResultDialog by remember { mutableStateOf<StockMovementExportResult?>(null) }

    val summary = remember(movements) { StockMovementPolicy.summarize(movements) }
    val medOptions = remember(movements) { StockMovementPolicy.uniqueMedicationNames(movements) }
    val userOptions = remember(movements) { StockMovementPolicy.uniqueUserNames(movements) }
    val scopeOptions = remember(movements, familyNames) { StockMovementPolicy.uniqueScopes(movements, familyNames) }
    val reasonOptions = remember(movements) { StockMovementPolicy.uniqueReasons(movements) }
    val filteredMovements = remember(movements, filter, today, familyNames) {
        StockMovementPolicy.filterAndSort(movements, filter, today, familyNames)
    }
    val dateError = remember(filter) { StockMovementPolicy.dateRangeError(filter) }

    val advancedFilterCount = remember(filter) { StockMovementPolicy.activeAdvancedFilterCount(filter) }
    val hasAnyFilter = remember(filter) { StockMovementPolicy.hasAnyFilter(filter) }

    fun triggerExport(format: StockMovementExportFormat) {
        if (exportingFormat != null) return
        if (filteredMovements.isEmpty()) {
            exportError = context.getString(R.string.smov_export_empty_err)
            return
        }
        exportError = null
        val filterDesc = StockMovementPolicy.describeFilters(filter, familyNames, today)
        scope.launch {
            exportingFormat = format
            val res = StockMovementExportEngine.exportAndSave(
                context = context,
                movements = filteredMovements,
                format = format,
                filterDescription = filterDesc,
                familyNames = familyNames,
                treatmentNames = treatmentNames
            )
            exportingFormat = null
            res.onSuccess { exported ->
                exportResultDialog = exported
            }.onFailure { err ->
                exportError = err.message ?: context.getString(R.string.smov_export_err_fmt, format.label)
            }
        }
    }

    exportResultDialog?.let { res ->
        AlertDialog(
            onDismissRequest = { exportResultDialog = null },
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(MedIcons.CheckCircle, contentDescription = null, tint = MedTheme.colors.success)
                    Text(stringResource(R.string.smov_exported_title), fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.smov_exported_path),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    DetailFieldRow(stringResource(R.string.smov_exported_file), res.fileName)
                    DetailFieldRow(stringResource(R.string.smov_exported_format), res.formatLabel)
                    DetailFieldRow(stringResource(R.string.smov_exported_count), res.exportedCount.toString())
                    DetailFieldRow(stringResource(R.string.smov_exported_criteria), res.filterDescription)
                }
            },
            confirmButton = {
                Button(
                    onClick = { StockMovementExportEngine.shareExportedFile(context, res) },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    ActionButtonLabel(stringResource(R.string.shist_share_btn), MedIcons.Share)
                }
            },
            dismissButton = {
                TextButton(onClick = { exportResultDialog = null }) {
                    ActionButtonLabel(stringResource(R.string.action_close), MedIcons.Close)
                }
            }
        )
    }

    exportError?.let { errMsg ->
        AlertDialog(
            onDismissRequest = { exportError = null },
            shape = RoundedCornerShape(20.dp),
            icon = { Icon(MedIcons.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.smov_export_failed_title), fontWeight = FontWeight.Bold) },
            text = { Text(errMsg, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { exportError = null }) {
                    ActionButtonLabel(stringResource(R.string.action_close), MedIcons.Close)
                }
            }
        )
    }

    if (dateTarget != null) {
        val currentIso = if (dateTarget == "start") filter.startDate.orEmpty() else filter.endDate.orEmpty()
        val initMillis = runCatching {
            if (currentIso.isNotBlank()) LocalDate.parse(currentIso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            else null
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initMillis)
        DatePickerDialog(
            onDismissRequest = { dateTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val iso = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        filter = if (dateTarget == "start") {
                            filter.copy(startDate = iso, datePreset = StockMovementDatePreset.CUSTOM)
                        } else {
                            filter.copy(endDate = iso, datePreset = StockMovementDatePreset.CUSTOM)
                        }
                    }
                    dateTarget = null
                }) { ActionButtonLabel(stringResource(R.string.action_accept), Icons.Default.Check) }
            },
            dismissButton = {
                TextButton(onClick = { dateTarget = null }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    selectedMovement?.let { mov ->
        val latestMov = movements.firstOrNull { it.movementId == mov.movementId } ?: mov
        val undoAvailability = if (onUndoSupplyUse != null) {
            MedicalSupplyPolicy.evaluateUndoAvailability(
                movement = latestMov,
                currentUid = currentUid,
                familyAccess = familyUndoAccessMap[latestMov.familyId],
                isOnline = isOnline,
                nowMillis = nowMillis,
                includeExpiredAsDisabled = true
            )
        } else {
            SupplyUndoAvailability(showControl = false, enabled = false)
        }
        StockMovementDetailDialog(
            movement = latestMov,
            familyNames = familyNames,
            treatmentNames = treatmentNames,
            undoAvailability = undoAvailability,
            isUndoing = latestMov.movementId in inFlightUndoIds,
            onUndo = if (onUndoSupplyUse != null && undoAvailability.showControl) {
                {
                    onUndoSupplyUse(latestMov)
                    selectedMovement = null
                }
            } else null,
            onDismiss = { selectedMovement = null }
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 1200.dp -> 3
            maxWidth >= 680.dp -> 2
            else -> 1
        }
        val isWide = maxWidth >= 680.dp
        val rows = remember(filteredMovements, columns) { filteredMovements.chunked(columns) }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.smov_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.smov_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.smov_refresh_cd))
                    }
                }
            }

            if (!isOnline) {
                item {
                    Surface(
                        color = MedTheme.colors.warningContainer,
                        border = BorderStroke(1.dp, MedTheme.colors.warning.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WifiOff,
                                contentDescription = null,
                                tint = MedTheme.colors.warning,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.smov_offline_banner),
                                style = MaterialTheme.typography.bodySmall,
                                color = MedTheme.colors.onWarningContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (!hasReadPermission) {
                item {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.smov_no_read_perm),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Summary & quick filter chips (todos, fechas rápidas, entradas, salidas, ajustes, eliminaciones)
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        SummaryCategoryChip(
                            label = stringResource(R.string.smov_type_all),
                            count = summary.total,
                            tone = CounterBadgeTone.PRIMARY,
                            selected = filter.category == null &&
                                filter.typeFilter == StockMovementTypeFilter.ALL &&
                                filter.datePreset == StockMovementDatePreset.ALL &&
                                filter.startDate.isNullOrBlank() &&
                                filter.endDate.isNullOrBlank(),
                            onClick = {
                                filter = filter.copy(
                                    category = null,
                                    typeFilter = StockMovementTypeFilter.ALL,
                                    datePreset = StockMovementDatePreset.ALL,
                                    startDate = null,
                                    endDate = null
                                )
                            }
                        )
                    }
                    item {
                        FilterChip(
                            selected = filter.datePreset == StockMovementDatePreset.TODAY,
                            onClick = {
                                val next = if (filter.datePreset == StockMovementDatePreset.TODAY) {
                                    StockMovementDatePreset.ALL
                                } else StockMovementDatePreset.TODAY
                                filter = filter.copy(datePreset = next, startDate = null, endDate = null)
                            },
                            label = { Text(stringResource(R.string.smov_filter_today), maxLines = 1, softWrap = false) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = filter.datePreset == StockMovementDatePreset.LAST_7_DAYS,
                            onClick = {
                                val next = if (filter.datePreset == StockMovementDatePreset.LAST_7_DAYS) {
                                    StockMovementDatePreset.ALL
                                } else StockMovementDatePreset.LAST_7_DAYS
                                filter = filter.copy(datePreset = next, startDate = null, endDate = null)
                            },
                            label = { Text(stringResource(R.string.smov_filter_7d), maxLines = 1, softWrap = false) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = filtersExpanded || advancedFilterCount > 0,
                            onClick = { filtersExpanded = !filtersExpanded },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = stringResource(R.string.smov_filters_btn),
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.smov_filters_btn),
                                    count = advancedFilterCount,
                                    tone = CounterBadgeTone.PRIMARY,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = false,
                                    textStyle = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                    item {
                        FilterChip(
                            selected = filter.datePreset == StockMovementDatePreset.LAST_30_DAYS,
                            onClick = {
                                val next = if (filter.datePreset == StockMovementDatePreset.LAST_30_DAYS) {
                                    StockMovementDatePreset.ALL
                                } else StockMovementDatePreset.LAST_30_DAYS
                                filter = filter.copy(datePreset = next, startDate = null, endDate = null)
                            },
                            label = { Text(stringResource(R.string.smov_filter_30d), maxLines = 1, softWrap = false) }
                        )
                    }
                    item {
                        SummaryCategoryChip(
                            label = stringResource(R.string.smov_type_in),
                            count = summary.entradas,
                            tone = CounterBadgeTone.CHAT,
                            selected = filter.category == StockMovementCategory.ENTRADA ||
                                filter.typeFilter == StockMovementTypeFilter.ENTRADA,
                            onClick = {
                                val active = filter.category == StockMovementCategory.ENTRADA ||
                                    filter.typeFilter == StockMovementTypeFilter.ENTRADA
                                filter = filter.copy(
                                    category = if (active) null else StockMovementCategory.ENTRADA,
                                    typeFilter = StockMovementTypeFilter.ALL
                                )
                            }
                        )
                    }
                    item {
                        SummaryCategoryChip(
                            label = stringResource(R.string.smov_type_out),
                            count = summary.salidas,
                            tone = CounterBadgeTone.WARNING,
                            selected = filter.category == StockMovementCategory.SALIDA ||
                                filter.typeFilter == StockMovementTypeFilter.SALIDA,
                            onClick = {
                                val active = filter.category == StockMovementCategory.SALIDA ||
                                    filter.typeFilter == StockMovementTypeFilter.SALIDA
                                filter = filter.copy(
                                    category = if (active) null else StockMovementCategory.SALIDA,
                                    typeFilter = StockMovementTypeFilter.ALL
                                )
                            }
                        )
                    }
                    item {
                        FilterChip(
                            selected = filter.typeFilter == StockMovementTypeFilter.AJUSTE,
                            onClick = {
                                val next = if (filter.typeFilter == StockMovementTypeFilter.AJUSTE) {
                                    StockMovementTypeFilter.ALL
                                } else StockMovementTypeFilter.AJUSTE
                                filter = filter.copy(typeFilter = next, category = null)
                            },
                            label = { Text(stringResource(R.string.smov_type_adj), maxLines = 1, softWrap = false) }
                        )
                    }
                    item {
                        SummaryCategoryChip(
                            label = stringResource(R.string.smov_type_del),
                            count = summary.eliminaciones,
                            tone = CounterBadgeTone.ALERT,
                            selected = filter.category == StockMovementCategory.ELIMINACION ||
                                filter.typeFilter == StockMovementTypeFilter.ELIMINACION,
                            onClick = {
                                val active = filter.category == StockMovementCategory.ELIMINACION ||
                                    filter.typeFilter == StockMovementTypeFilter.ELIMINACION
                                filter = filter.copy(
                                    category = if (active) null else StockMovementCategory.ELIMINACION,
                                    typeFilter = StockMovementTypeFilter.ALL
                                )
                            }
                        )
                    }
                    if (movements.any { it.itemType == MedicalSupplyPolicy.ITEM_TYPE_SUPPLY }) {
                        item {
                            FilterChip(
                                selected = filter.itemType == MedicalSupplyPolicy.ITEM_TYPE_SUPPLY,
                                onClick = {
                                    filter = filter.copy(
                                        itemType = if (filter.itemType == MedicalSupplyPolicy.ITEM_TYPE_SUPPLY) null else MedicalSupplyPolicy.ITEM_TYPE_SUPPLY
                                    )
                                },
                                label = { Text(stringResource(R.string.smov_filter_supplies), maxLines = 1, softWrap = false) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = filter.itemType == MedicalSupplyPolicy.ITEM_TYPE_MEDICATION,
                                onClick = {
                                    filter = filter.copy(
                                        itemType = if (filter.itemType == MedicalSupplyPolicy.ITEM_TYPE_MEDICATION) null else MedicalSupplyPolicy.ITEM_TYPE_MEDICATION
                                    )
                                },
                                label = { Text(stringResource(R.string.smov_filter_meds), maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }

            // Visible export buttons respecting exact active filters (TXT & PDF)
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { triggerExport(StockMovementExportFormat.TXT) },
                        enabled = filteredMovements.isNotEmpty() && exportingFormat == null && dateError == null,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        if (exportingFormat == StockMovementExportFormat.TXT) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                        } else {
                            Icon(MedIcons.Document, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(stringResource(R.string.smov_export_txt), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                    }
                    FilledTonalButton(
                        onClick = { triggerExport(StockMovementExportFormat.PDF) },
                        enabled = filteredMovements.isNotEmpty() && exportingFormat == null && dateError == null,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        if (exportingFormat == StockMovementExportFormat.PDF) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                        } else {
                            Icon(MedIcons.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(stringResource(R.string.smov_export_pdf), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                    }
                    if (hasAnyFilter && filteredMovements.isNotEmpty()) {
                        Text(
                            text = pluralStringResource(R.plurals.smov_export_filtered_count, filteredMovements.size, filteredMovements.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Expandable filter panel directly beneath the top controls
            item {
                AnimatedVisibility(visible = filtersExpanded || isWide) {
                    MovementFilterPanel(
                        filter = filter,
                        medicationOptions = medOptions,
                        userOptions = userOptions,
                        scopeOptions = scopeOptions,
                        reasonOptions = reasonOptions,
                        dateError = dateError,
                        hasAnyFilter = hasAnyFilter,
                        isWide = isWide,
                        onFilterChange = { filter = it },
                        onPickStartDate = { dateTarget = "start" },
                        onPickEndDate = { dateTarget = "end" },
                        onResetFilters = { filter = StockMovementFilter() }
                    )
                }
            }

            // Compact full-width search bar
            item {
                OutlinedTextField(
                    value = filter.query,
                    onValueChange = { filter = filter.copy(query = it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp, max = 56.dp),
                    singleLine = true,
                    maxLines = 1,
                    shape = RoundedCornerShape(12.dp),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (filter.query.isNotBlank()) {
                            IconButton(
                                onClick = { filter = filter.copy(query = "") },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear_search), modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    placeholder = {
                        Text(
                            stringResource(R.string.smov_search_ph),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }

            // Active result counter
            if (movements.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LabelWithCounterBadge(
                            label = stringResource(R.string.smov_shown_count),
                            count = filteredMovements.size,
                            tone = CounterBadgeTone.TEAL,
                            size = CounterBadgeSize.COMPACT,
                            showZero = true,
                            textStyle = MaterialTheme.typography.labelMedium,
                            textColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hasAnyFilter) {
                            TextButton(
                                onClick = { filter = StockMovementFilter() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.ClearAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.sup_clear_filters), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            when {
                isLoading && movements.isEmpty() -> {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                filteredMovements.isEmpty() -> {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(if (movements.isEmpty()) R.string.smov_empty_title else R.string.smov_no_match_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(if (movements.isEmpty()) R.string.smov_empty_body else R.string.smov_no_match_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (hasAnyFilter) {
                                    TextButton(onClick = { filter = StockMovementFilter() }) {
                                        ActionButtonLabel(stringResource(R.string.action_reset_filters), Icons.Default.ClearAll)
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    items(rows, key = { row -> row.joinToString("-") { it.movementId } }) { rowMovements ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowMovements.forEach { mov ->
                                val undoAvailability = if (onUndoSupplyUse != null) {
                                    MedicalSupplyPolicy.evaluateUndoAvailability(
                                        movement = mov,
                                        currentUid = currentUid,
                                        familyAccess = familyUndoAccessMap[mov.familyId],
                                        isOnline = isOnline,
                                        nowMillis = nowMillis,
                                        includeExpiredAsDisabled = true
                                    )
                                } else {
                                    SupplyUndoAvailability(showControl = false, enabled = false)
                                }
                                StockMovementCard(
                                    movement = mov,
                                    undoAvailability = undoAvailability,
                                    isOnline = isOnline,
                                    isUndoing = mov.movementId in inFlightUndoIds,
                                    onUndo = if (onUndoSupplyUse != null && undoAvailability.showControl) {
                                        { onUndoSupplyUse(mov) }
                                    } else null,
                                    onClick = { selectedMovement = mov },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(columns - rowMovements.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCategoryChip(
    label: String,
    count: Int,
    tone: CounterBadgeTone,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            LabelWithCounterBadge(
                label = label,
                count = count,
                tone = tone,
                size = CounterBadgeSize.COMPACT,
                showZero = true,
                textStyle = MaterialTheme.typography.labelMedium
            )
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MovementFilterPanel(
    filter: StockMovementFilter,
    medicationOptions: List<String>,
    userOptions: List<String>,
    scopeOptions: List<Pair<String, String>>,
    reasonOptions: List<String>,
    dateError: String?,
    hasAnyFilter: Boolean,
    isWide: Boolean,
    onFilterChange: (StockMovementFilter) -> Unit,
    onPickStartDate: () -> Unit,
    onPickEndDate: () -> Unit,
    onResetFilters: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Tipo de movimiento (Entradas, Salidas, Ajustes, Transferencias, Devoluciones, Eliminaciones)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.smov_panel_type_label), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StockMovementTypeFilter.entries.forEach { tf ->
                        FilterChip(
                            selected = filter.typeFilter == tf,
                            onClick = {
                                onFilterChange(filter.copy(typeFilter = tf, category = null))
                            },
                            label = { Text(stringResource(stockMovementTypeFilterLabelRes(tf)), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }

            // Dropdowns for Product & User
            if (isWide) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MovementDropdownSelector(
                        label = stringResource(R.string.smov_panel_product_label),
                        selectedValue = filter.medicationName,
                        allLabel = stringResource(R.string.smov_panel_all_products),
                        options = medicationOptions,
                        onSelect = { onFilterChange(filter.copy(medicationName = it)) },
                        modifier = Modifier.weight(1f)
                    )
                    MovementDropdownSelector(
                        label = stringResource(R.string.smov_panel_user_label),
                        selectedValue = filter.userName,
                        allLabel = stringResource(R.string.smov_panel_all_users),
                        options = userOptions,
                        onSelect = { onFilterChange(filter.copy(userName = it)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                MovementDropdownSelector(
                    label = stringResource(R.string.smov_panel_product_label),
                    selectedValue = filter.medicationName,
                    allLabel = stringResource(R.string.smov_panel_all_products),
                    options = medicationOptions,
                    onSelect = { onFilterChange(filter.copy(medicationName = it)) },
                    modifier = Modifier.fillMaxWidth()
                )
                MovementDropdownSelector(
                    label = stringResource(R.string.smov_panel_user_label),
                    selectedValue = filter.userName,
                    allLabel = stringResource(R.string.smov_panel_all_users),
                    options = userOptions,
                    onSelect = { onFilterChange(filter.copy(userName = it)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Ámbito / Almacén (Personal / Familias) & Motivo
            val scopeLabelSelected = scopeOptions.firstOrNull { it.first == filter.scopeFilter }?.second.orEmpty()
            val scopeSelector: @Composable (Modifier) -> Unit = { mod ->
                MovementDropdownSelector(
                    label = stringResource(R.string.smov_panel_scope_label),
                    selectedValue = scopeLabelSelected,
                    allLabel = stringResource(R.string.smov_panel_all_scopes),
                    options = scopeOptions.map { it.second },
                    onSelect = { chosenLabel ->
                        val chosenKey = scopeOptions.firstOrNull { it.second == chosenLabel }?.first.orEmpty()
                        onFilterChange(filter.copy(scopeFilter = chosenKey))
                    },
                    modifier = mod
                )
            }
            val reasonSelector: @Composable (Modifier) -> Unit = { mod ->
                MovementDropdownSelector(
                    label = stringResource(R.string.smov_panel_reason_label),
                    selectedValue = filter.reasonFilter,
                    allLabel = stringResource(R.string.smov_panel_all_reasons),
                    options = reasonOptions,
                    onSelect = { onFilterChange(filter.copy(reasonFilter = it)) },
                    modifier = mod
                )
            }
            if (isWide) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    scopeSelector(Modifier.weight(1f))
                    reasonSelector(Modifier.weight(1f))
                }
            } else {
                scopeSelector(Modifier.fillMaxWidth())
                reasonSelector(Modifier.fillMaxWidth())
            }

            // Date presets + Date range row (stacks cleanly on narrow screens or large font scales)
            val fontScale = LocalDensity.current.fontScale
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackDates = maxWidth < 340.dp || fontScale >= 1.2f
                if (stackDates) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DateFilterButton(
                            label = stringResource(R.string.smov_date_from),
                            isoDate = filter.startDate,
                            onPick = onPickStartDate,
                            onClear = { onFilterChange(filter.copy(startDate = null, datePreset = StockMovementDatePreset.ALL)) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DateFilterButton(
                            label = stringResource(R.string.smov_date_to),
                            isoDate = filter.endDate,
                            onPick = onPickEndDate,
                            onClear = { onFilterChange(filter.copy(endDate = null, datePreset = StockMovementDatePreset.ALL)) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DateFilterButton(
                            label = stringResource(R.string.smov_date_from),
                            isoDate = filter.startDate,
                            onPick = onPickStartDate,
                            onClear = { onFilterChange(filter.copy(startDate = null, datePreset = StockMovementDatePreset.ALL)) },
                            modifier = Modifier.weight(1f)
                        )
                        DateFilterButton(
                            label = stringResource(R.string.smov_date_to),
                            isoDate = filter.endDate,
                            onPick = onPickEndDate,
                            onClear = { onFilterChange(filter.copy(endDate = null, datePreset = StockMovementDatePreset.ALL)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (dateError != null) {
                Text(
                    text = dateError,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (hasAnyFilter) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onResetFilters) {
                        Icon(Icons.Default.ClearAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.smov_clear_all_filters))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MovementDropdownSelector(
    label: String,
    selectedValue: String,
    allLabel: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedValue.ifBlank { allLabel },
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text(allLabel) },
                onClick = {
                    onSelect("")
                    expanded = false
                }
            )
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        onSelect(opt)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun DateFilterButton(
    label: String,
    isoDate: String?,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val display = isoDate?.takeIf { it.isNotBlank() }?.let { DateTimeUtils.formatDateDisplay(it) } ?: stringResource(R.string.smov_date_any)
    OutlinedCard(
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.clickable(onClick = onPick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(display, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!isoDate.isNullOrBlank()) {
                IconButton(onClick = onClear, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.sup_clear_date_cd), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StockMovementCard(
    movement: StockMovement,
    undoAvailability: SupplyUndoAvailability = SupplyUndoAvailability(showControl = false, enabled = false),
    isOnline: Boolean = true,
    isUndoing: Boolean = false,
    onUndo: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val category = StockMovementPolicy.resolveCategory(movement)
    val categoryLabel = stringResource(stockMovementCategoryLabelRes(category))
    val style = categoryStyle(category)
    val deltaText = StockMovementPolicy.formatQuantityDelta(movement)
    val actionTitle = StockMovementPolicy.actionDisplayTitle(movement)

    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, style.color.copy(alpha = 0.28f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(style.containerColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(style.icon, contentDescription = categoryLabel, tint = style.color, modifier = Modifier.size(20.dp))
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = movement.medicationName.ifBlank { stringResource(R.string.smov_med_fallback) },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = actionTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = style.color,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        modifier = Modifier.padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = style.containerColor
                        ) {
                            Text(
                                text = if (deltaText == "0") categoryLabel else "$categoryLabel $deltaText",
                                color = style.color,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (movement.itemType == MedicalSupplyPolicy.ITEM_TYPE_SUPPLY) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.smov_badge_supply),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (movement.undone) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = stringResource(R.string.smov_badge_undone),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = StockMovementPolicy.formatDateTimeLabel(movement),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = MedTheme.colors.subtleDivider)

            val prevText = movement.estadoAnterior.ifBlank { "—" }
            val nextText = if (category == StockMovementCategory.ELIMINACION && movement.estadoNuevo.isBlank()) {
                stringResource(R.string.smov_state_deleted)
            } else {
                movement.estadoNuevo.ifBlank { "—" }
            }
            Text(
                text = stringResource(R.string.smov_stock_transition_fmt, prevText, nextText),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        R.string.smov_user_fmt,
                        com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(movement.usuarioResponsable, movement.userId)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Icon(
                    Icons.Default.Info,
                    contentDescription = stringResource(R.string.smov_view_detail_cd),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            if (movement.observaciones.isNotBlank()) {
                Text(
                    text = movement.observaciones,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (undoAvailability.showControl && onUndo != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val buttonEnabled = undoAvailability.enabled && !isUndoing
                    OutlinedButton(
                        onClick = onUndo,
                        enabled = buttonEnabled,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        if (isUndoing) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = when {
                                    !undoAvailability.enabled && !isOnline -> Icons.Default.WifiOff
                                    !undoAvailability.enabled -> Icons.Default.Lock
                                    else -> Icons.AutoMirrored.Filled.Undo
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = stringResource(if (isUndoing) R.string.smov_undoing else R.string.smov_undo_use_btn),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (!undoAvailability.enabled && !undoAvailability.shortReason.isNullOrBlank()) {
                        val isExpired = undoAvailability.shortReason == "Plazo expirado"
                        Text(
                            text = if (isExpired) {
                                undoAvailability.reason ?: MedicalSupplyPolicy.UNDO_EXPIRED_MESSAGE
                            } else {
                                undoAvailability.shortReason
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!isOnline && undoAvailability.shortReason == "Sin conexión") {
                                MedTheme.colors.warning
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = if (isExpired) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StockMovementDetailDialog(
    movement: StockMovement,
    familyNames: Map<String, String>,
    treatmentNames: Map<String, String>,
    undoAvailability: SupplyUndoAvailability = SupplyUndoAvailability(showControl = false, enabled = false),
    isUndoing: Boolean = false,
    onUndo: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val category = StockMovementPolicy.resolveCategory(movement)
    val categoryLabel = stringResource(stockMovementCategoryLabelRes(category))
    val style = categoryStyle(category)
    val actionLower = movement.accion.trim().lowercase(java.util.Locale.ROOT)
    val isAdjustment = actionLower.contains("ajuste") || actionLower == "disponibilidad"
    val isReversion = actionLower in setOf("reversion", "reversion_uso") || movement.revertsMovementId.isNotBlank()
    val headerAccent = if (isAdjustment) MaterialTheme.colorScheme.primary else style.color
    val headerContainer = if (isAdjustment) MaterialTheme.colorScheme.primaryContainer else style.containerColor
    val deltaRaw = StockMovementPolicy.formatQuantityDelta(movement)
    val noNumChange = stringResource(R.string.smov_no_num_change)
    val variationText = when {
        movement.cantidadModificada == 0.0 -> noNumChange
        movement.itemType == MedicalSupplyPolicy.ITEM_TYPE_SUPPLY && movement.unit.isNotBlank() -> {
            val sign = if (category == StockMovementCategory.ENTRADA) "+" else "-"
            "$sign${MedicalSupplyPolicy.formatQtyWithUnit(kotlin.math.abs(movement.cantidadModificada), movement.unit)}"
        }
        else -> deltaRaw
    }
    val qtyValueText = if (movement.cantidadModificada != 0.0) {
        if (movement.itemType == MedicalSupplyPolicy.ITEM_TYPE_SUPPLY && movement.unit.isNotBlank()) {
            MedicalSupplyPolicy.formatQtyWithUnit(kotlin.math.abs(movement.cantidadModificada), movement.unit)
        } else {
            StockMovementPolicy.formatNumber(kotlin.math.abs(movement.cantidadModificada))
        }
    } else {
        noNumChange
    }
    val prevText = movement.estadoAnterior.ifBlank { stringResource(R.string.common_not_registered) }
    val nextText = movement.estadoNuevo.ifBlank {
        if (category == StockMovementCategory.ELIMINACION) stringResource(R.string.smov_zero_deleted) else stringResource(R.string.common_not_registered)
    }
    val productCode = StockMovementPolicy.resolveProductCode(movement)
    val productTypeLabel = stringResource(if (movement.itemType == MedicalSupplyPolicy.ITEM_TYPE_SUPPLY) R.string.smov_badge_supply else R.string.smov_med_fallback)
    val scopeText = if (movement.familyId.isNotBlank()) {
        stringResource(R.string.smov_scope_family_fmt, familyNames[movement.familyId] ?: movement.familyId)
    } else {
        stringResource(R.string.sup_scope_personal)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
            tonalElevation = 2.dp,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .heightIn(max = 700.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(headerContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isReversion -> Icons.AutoMirrored.Filled.Undo
                                isAdjustment -> Icons.Default.SwapHoriz
                                else -> style.icon
                            },
                            contentDescription = categoryLabel,
                            tint = headerAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.smov_detail_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DetailStatusChip(
                                text = categoryLabel,
                                containerColor = style.containerColor,
                                contentColor = style.color
                            )
                            if (isAdjustment) {
                                DetailStatusChip(
                                    text = stringResource(R.string.smov_chip_adjustment),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            if (isReversion) {
                                DetailStatusChip(
                                    text = stringResource(R.string.smov_chip_reversion),
                                    containerColor = style.containerColor,
                                    contentColor = style.color
                                )
                            }
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                HorizontalDivider(color = MedTheme.colors.subtleDivider)

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // A. Información del producto
                    DetailSectionCard(
                        title = stringResource(R.string.smov_sec_product),
                        icon = Icons.Default.Inventory2
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = movement.medicationName.ifBlank { stringResource(R.string.common_unspecified) },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            DetailStatusChip(
                                text = productTypeLabel,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        if (productCode.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.smov_code_label),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = productCode,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(productCode))
                                            Toast.makeText(context, context.getString(R.string.smov_code_copied), Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = stringResource(R.string.smov_copy_code_cd),
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // B. Información del movimiento
                    DetailSectionCard(
                        title = stringResource(R.string.smov_sec_movement),
                        icon = Icons.Default.SwapHoriz
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = headerContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, headerAccent.copy(alpha = 0.30f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    itemVerticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = prevText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = headerAccent
                                    )
                                    Text(
                                        text = nextText,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                DetailStatusChip(
                                    text = stringResource(R.string.smov_variation_fmt, variationText),
                                    containerColor = headerContainer,
                                    contentColor = headerAccent
                                )
                            }
                        }
                        DetailCompactRow(stringResource(R.string.smov_lbl_operation), StockMovementPolicy.actionDisplayTitle(movement))
                        DetailCompactRow(stringResource(R.string.smov_lbl_qty), qtyValueText)
                        DetailCompactRow(stringResource(R.string.smov_lbl_prev_stock), prevText)
                        DetailCompactRow(stringResource(R.string.smov_lbl_next_stock), nextText, showDivider = false)
                    }

                    // C. Información del registro
                    DetailSectionCard(
                        title = stringResource(R.string.smov_sec_record),
                        icon = Icons.Default.EventNote
                    ) {
                        val hasTreatment = movement.treatmentId.isNotBlank()
                        val hasUndone = movement.undone
                        DetailCompactRow(stringResource(R.string.smov_lbl_datetime), StockMovementPolicy.formatDateTimeLabel(movement))
                        DetailCompactRow(
                            stringResource(R.string.smov_panel_user_label),
                            com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                movement.usuarioResponsable,
                                movement.userId
                            )
                        )
                        DetailCompactRow(
                            stringResource(R.string.sup_scope_label),
                            scopeText,
                            showDivider = hasTreatment || hasUndone
                        )
                        if (hasTreatment) {
                            DetailCompactRow(
                                stringResource(R.string.smov_lbl_treatment),
                                treatmentNames[movement.treatmentId] ?: movement.treatmentId,
                                showDivider = hasUndone || movement.revertsMovementId.isNotBlank()
                            )
                        }
                        if (movement.revertsMovementId.isNotBlank()) {
                            DetailCompactRow(
                                stringResource(R.string.smov_lbl_reverts_mov),
                                movement.revertsMovementId.take(18),
                                showDivider = hasUndone
                            )
                        }
                        if (hasUndone) {
                            val undoneBy = movement.undoneByName.ifBlank { movement.undoneByUid }
                            DetailCompactRow(
                                stringResource(R.string.smov_lbl_status),
                                if (undoneBy.isNotBlank()) stringResource(R.string.smov_undone_by_fmt, undoneBy) else stringResource(R.string.smov_badge_undone),
                                showDivider = false
                            )
                        }
                    }

                    // D. Observaciones (solo si existen)
                    if (movement.observaciones.isNotBlank()) {
                        DetailSectionCard(
                            title = stringResource(R.string.smov_sec_notes),
                            icon = Icons.Default.Description
                        ) {
                            Text(
                                text = movement.observaciones,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Aviso de permiso / conexión para Deshacer uso
                    if (undoAvailability.showControl && !undoAvailability.enabled && !undoAvailability.reason.isNullOrBlank()) {
                        Surface(
                            color = if (undoAvailability.shortReason == "Sin conexión") {
                                MedTheme.colors.warningContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (undoAvailability.shortReason == "Sin conexión") Icons.Default.WifiOff else Icons.Default.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (undoAvailability.shortReason == "Sin conexión") {
                                        MedTheme.colors.warning
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Text(
                                    text = undoAvailability.reason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (undoAvailability.shortReason == "Sin conexión") {
                                        MedTheme.colors.onWarningContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }

                // Footer actions
                HorizontalDivider(color = MedTheme.colors.subtleDivider)
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    if (undoAvailability.showControl && onUndo != null) {
                        OutlinedButton(
                            onClick = onUndo,
                            enabled = undoAvailability.enabled && !isUndoing,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            ActionButtonLabel(
                                stringResource(if (isUndoing) R.string.smov_undoing else R.string.smov_undo_use_btn),
                                if (!undoAvailability.enabled && undoAvailability.shortReason == "Sin conexión") {
                                    Icons.Default.WifiOff
                                } else if (!undoAvailability.enabled) {
                                    Icons.Default.Lock
                                } else {
                                    Icons.AutoMirrored.Filled.Undo
                                }
                            )
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
        border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            content()
        }
    }
}

@Composable
private fun DetailStatusChip(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun DetailCompactRow(
    label: String,
    value: String,
    showDivider: Boolean = true
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(0.42f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(0.58f)
            )
        }
        if (showDivider) {
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = MedTheme.colors.subtleDivider)
        }
    }
}

@Composable
private fun DetailFieldRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
    }
}
