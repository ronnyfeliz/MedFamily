package com.feliz.medfamilia.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.CatalogSortOption
import com.feliz.medfamilia.util.CatalogViewMode
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.TherapyFilterState
import com.feliz.medfamilia.util.TreatmentFilterState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun CatalogOrganizationToolbar(
    query: String,
    searchPlaceholder: String,
    onQueryChange: (String) -> Unit,
    viewMode: CatalogViewMode,
    onViewModeChange: (CatalogViewMode) -> Unit,
    sortOption: CatalogSortOption,
    onSortChange: (CatalogSortOption) -> Unit,
    filtersExpanded: Boolean,
    onToggleFiltersExpanded: () -> Unit,
    activeFilterCount: Int,
    hasAnyFilter: Boolean,
    onClearAllFilters: () -> Unit,
    displayedCount: Int,
    filteredTotalCount: Int,
    catalogTotalCount: Int,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    var showSortDialog by remember { mutableStateOf(false) }

    if (showSortDialog) {
        SortOptionsDialog(
            selected = sortOption,
            accentColor = accentColor,
            onSelect = { opt ->
                onSortChange(opt)
                showSortDialog = false
            },
            onDismiss = { showSortDialog = false }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Instant search input
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(searchPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotBlank()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear_search))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        // Sort + View Mode (List / Grid) + Filters toggle row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = { showSortDialog = true },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(16.dp), tint = accentColor)
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.cat_sort_by_fmt, sortOption.label),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Segmented View Mode Selector
            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onViewModeChange(CatalogViewMode.LIST) },
                        modifier = Modifier.size(38.dp),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = if (viewMode == CatalogViewMode.LIST) accentColor.copy(alpha = 0.16f) else Color.Transparent,
                            contentColor = if (viewMode == CatalogViewMode.LIST) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ViewList, contentDescription = stringResource(R.string.cat_view_list_cd), modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { onViewModeChange(CatalogViewMode.GRID) },
                        modifier = Modifier.size(38.dp),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = if (viewMode == CatalogViewMode.GRID) accentColor.copy(alpha = 0.16f) else Color.Transparent,
                            contentColor = if (viewMode == CatalogViewMode.GRID) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(Icons.Default.GridView, contentDescription = stringResource(R.string.cat_view_grid_cd), modifier = Modifier.size(19.dp))
                    }
                }
            }

            // Collapsible Filters Button
            FilledTonalButton(
                onClick = onToggleFiltersExpanded,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (activeFilterCount > 0 || filtersExpanded) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (activeFilterCount > 0 || filtersExpanded) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Icon(Icons.Default.FilterList, contentDescription = stringResource(R.string.cat_filters), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(R.string.cat_filters),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (activeFilterCount > 0) {
                    Spacer(Modifier.width(6.dp))
                    CircularCounterBadge(
                        count = activeFilterCount,
                        tone = CounterBadgeTone.PRIMARY,
                        size = CounterBadgeSize.COMPACT
                    )
                }
            }
        }

        // Results count + Active Filter indicator + Clear All
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                LabelWithCounterBadge(
                    label = if (displayedCount < filteredTotalCount) stringResource(R.string.cat_showing_of_fmt, displayedCount) else stringResource(R.string.cat_results),
                    count = filteredTotalCount,
                    tone = CounterBadgeTone.PRIMARY,
                    size = CounterBadgeSize.COMPACT,
                    showZero = true,
                    textStyle = MaterialTheme.typography.labelSmall,
                    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
                if (filteredTotalCount != catalogTotalCount) {
                    LabelWithCounterBadge(
                        label = stringResource(R.string.cat_total),
                        count = catalogTotalCount,
                        tone = CounterBadgeTone.NEUTRAL,
                        size = CounterBadgeSize.COMPACT,
                        showZero = true,
                        textStyle = MaterialTheme.typography.labelSmall,
                        textColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (hasAnyFilter) {
                TextButton(
                    onClick = onClearAllFilters,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.ClearAll, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.cat_clear_filters), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun SortOptionsDialog(
    selected: CatalogSortOption,
    accentColor: Color,
    onSelect: (CatalogSortOption) -> Unit,
    onDismiss: () -> Unit
) {
    val grouped = remember { CatalogSortOption.entries.groupBy { it.group } }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.cat_sort_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                grouped.forEach { (groupName, options) ->
                    Text(
                        groupName.uppercase(AppLocaleManager.activeLocale()),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    options.forEach { opt ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(opt) }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = selected == opt,
                                onClick = { onSelect(opt) }
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(opt.label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreatmentAdvancedFilterPanel(
    visible: Boolean,
    filter: TreatmentFilterState,
    availablePatients: List<String>,
    availableMedications: List<String>,
    onFilterChange: (TreatmentFilterState) -> Unit
) {
    var dateTarget by remember { mutableStateOf<String?>(null) } // startFrom | startTo | endFrom | endTo

    if (dateTarget != null) {
        val currentIso = when (dateTarget) {
            "startFrom" -> filter.startDateFrom
            "startTo" -> filter.startDateTo
            "endFrom" -> filter.endDateFrom
            else -> filter.endDateTo
        }
        val initMillis = runCatching {
            if (currentIso.isNotBlank()) LocalDate.parse(currentIso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            else null
        }.getOrNull()
        val state = rememberDatePickerState(initialSelectedDateMillis = initMillis)
        DatePickerDialog(
            onDismissRequest = { dateTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { m ->
                        val iso = Instant.ofEpochMilli(m).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        onFilterChange(
                            when (dateTarget) {
                                "startFrom" -> filter.copy(startDateFrom = iso)
                                "startTo" -> filter.copy(startDateTo = iso)
                                "endFrom" -> filter.copy(endDateFrom = iso)
                                else -> filter.copy(endDateTo = iso)
                            }
                        )
                    }
                    dateTarget = null
                }) { ActionButtonLabel(stringResource(R.string.action_accept), Icons.Default.Check) }
            },
            dismissButton = { TextButton(onClick = { dateTarget = null }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
        ) { DatePicker(state = state) }
    }

    AnimatedVisibility(visible = visible) {
        Card(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.cat_tr_adv_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                // Estado & Sin fecha fin
                Text(stringResource(R.string.cat_status_dur), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                val trStatuses = listOf(
                    "" to stringResource(R.string.cat_all_m),
                    "ACTIVO" to stringResource(R.string.cat_tr_active),
                    "PAUSADO" to stringResource(R.string.cat_tr_paused),
                    "FINALIZADO" to stringResource(R.string.cat_tr_finished),
                    "CANCELADO" to stringResource(R.string.cat_tr_cancelled),
                    "ARCHIVADO" to stringResource(R.string.cat_tr_archived)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(trStatuses) { (key, label) ->
                        FilterChip(
                            selected = filter.statusCategory == key,
                            onClick = { onFilterChange(filter.copy(statusCategory = key)) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = filter.onlyWithoutEndDate,
                        onClick = { onFilterChange(filter.copy(onlyWithoutEndDate = !filter.onlyWithoutEndDate)) },
                        label = { Text(stringResource(R.string.cat_no_end_date), style = MaterialTheme.typography.labelSmall) }
                    )
                }

                // Paciente
                if (availablePatients.isNotEmpty()) {
                    FilterDropdownSelector(
                        label = stringResource(R.string.cat_patient),
                        selectedValue = filter.patientName,
                        allLabel = stringResource(R.string.cat_all_patients),
                        allCount = availablePatients.size,
                        options = availablePatients,
                        onSelect = { onFilterChange(filter.copy(patientName = it)) }
                    )
                }

                // Nombre específico y medicamento
                OutlinedTextField(
                    value = filter.treatmentName,
                    onValueChange = { onFilterChange(filter.copy(treatmentName = it)) },
                    label = { Text(stringResource(R.string.cat_tr_name_filter)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (availableMedications.isNotEmpty()) {
                    FilterDropdownSelector(
                        label = stringResource(R.string.cat_med_related),
                        selectedValue = filter.medicationName,
                        allLabel = stringResource(R.string.cat_all_meds),
                        allCount = availableMedications.size,
                        options = availableMedications,
                        onSelect = { onFilterChange(filter.copy(medicationName = it)) }
                    )
                }

                // Fechas de inicio
                Text(stringResource(R.string.cat_start_range), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                DateRangeButtonRow(
                    fromIso = filter.startDateFrom,
                    toIso = filter.startDateTo,
                    onPickFrom = { dateTarget = "startFrom" },
                    onPickTo = { dateTarget = "startTo" },
                    onClear = { onFilterChange(filter.copy(startDateFrom = "", startDateTo = "")) }
                )

                // Fechas de finalización
                Text(stringResource(R.string.cat_end_range), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                DateRangeButtonRow(
                    fromIso = filter.endDateFrom,
                    toIso = filter.endDateTo,
                    onPickFrom = { dateTarget = "endFrom" },
                    onPickTo = { dateTarget = "endTo" },
                    onClear = { onFilterChange(filter.copy(endDateFrom = "", endDateTo = "")) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TherapyAdvancedFilterPanel(
    visible: Boolean,
    filter: TherapyFilterState,
    availablePatients: List<String>,
    availableSpecialties: List<String>,
    availableTherapists: List<String>,
    availableCenters: List<String>,
    canViewCosts: Boolean,
    onFilterChange: (TherapyFilterState) -> Unit
) {
    var dateTarget by remember { mutableStateOf<String?>(null) }

    if (dateTarget != null) {
        val currentIso = when (dateTarget) {
            "startFrom" -> filter.startDateFrom
            "startTo" -> filter.startDateTo
            "endFrom" -> filter.endDateFrom
            else -> filter.endDateTo
        }
        val initMillis = runCatching {
            if (currentIso.isNotBlank()) LocalDate.parse(currentIso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            else null
        }.getOrNull()
        val state = rememberDatePickerState(initialSelectedDateMillis = initMillis)
        DatePickerDialog(
            onDismissRequest = { dateTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { m ->
                        val iso = Instant.ofEpochMilli(m).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        onFilterChange(
                            when (dateTarget) {
                                "startFrom" -> filter.copy(startDateFrom = iso)
                                "startTo" -> filter.copy(startDateTo = iso)
                                "endFrom" -> filter.copy(endDateFrom = iso)
                                else -> filter.copy(endDateTo = iso)
                            }
                        )
                    }
                    dateTarget = null
                }) { ActionButtonLabel(stringResource(R.string.action_accept), Icons.Default.Check) }
            },
            dismissButton = { TextButton(onClick = { dateTarget = null }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
        ) { DatePicker(state = state) }
    }

    AnimatedVisibility(visible = visible) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.cat_th_adv_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                // Estado
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.smov_lbl_status), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    val statuses = listOf(
                        "" to stringResource(R.string.cat_all_f),
                        "ACTIVE" to stringResource(R.string.cat_th_active),
                        "PAUSED" to stringResource(R.string.cat_th_paused),
                        "FINISHED" to stringResource(R.string.cat_th_finished),
                        "CANCELLED" to stringResource(R.string.cat_th_cancelled),
                        "ARCHIVED" to stringResource(R.string.cat_th_archived)
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        statuses.forEach { (key, label) ->
                            FilterChip(
                                selected = filter.statusCategory == key,
                                onClick = { onFilterChange(filter.copy(statusCategory = key)) },
                                modifier = Modifier.heightIn(min = 32.dp),
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 2,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                // Modalidad económica
                if (canViewCosts) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.cat_cost_mode), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf(
                                "" to stringResource(R.string.cat_all_f),
                                "FREE" to stringResource(R.string.cat_cost_free),
                                "PAID" to stringResource(R.string.cat_cost_paid),
                                "PENDING_PAYMENTS" to stringResource(R.string.cat_cost_pending)
                            ).forEach { (k, lbl) ->
                                FilterChip(
                                    selected = filter.costFilter == k,
                                    onClick = { onFilterChange(filter.copy(costFilter = k)) },
                                    modifier = Modifier.heightIn(min = 32.dp),
                                    label = {
                                        Text(
                                            text = lbl,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 2,
                                            modifier = Modifier.padding(vertical = 4.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // Estado de sesiones
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.cat_session_status), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        listOf(
                            "" to stringResource(R.string.cat_session_any),
                            "HAS_PENDING" to stringResource(R.string.cat_session_pending),
                            "HAS_COMPLETED" to stringResource(R.string.cat_session_completed)
                        ).forEach { (k, lbl) ->
                            FilterChip(
                                selected = filter.sessionFilter == k,
                                onClick = { onFilterChange(filter.copy(sessionFilter = k)) },
                                modifier = Modifier.heightIn(min = 32.dp),
                                label = {
                                    Text(
                                        text = lbl,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 2,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                // Dropdowns combinables
                if (availablePatients.isNotEmpty()) {
                    FilterDropdownSelector(
                        label = stringResource(R.string.cat_patient),
                        selectedValue = filter.patientName,
                        allLabel = stringResource(R.string.cat_all_patients),
                        allCount = availablePatients.size,
                        options = availablePatients,
                        onSelect = { onFilterChange(filter.copy(patientName = it)) }
                    )
                }
                OutlinedTextField(
                    value = filter.therapyName,
                    onValueChange = { onFilterChange(filter.copy(therapyName = it)) },
                    label = { Text(stringResource(R.string.cat_th_name_filter), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                )
                if (availableSpecialties.isNotEmpty()) {
                    FilterDropdownSelector(
                        label = stringResource(R.string.cat_specialty_label),
                        selectedValue = filter.specialty,
                        allLabel = stringResource(R.string.cat_all_specialties),
                        allCount = availableSpecialties.size,
                        options = availableSpecialties,
                        onSelect = { onFilterChange(filter.copy(specialty = it)) }
                    )
                }
                if (availableTherapists.isNotEmpty()) {
                    FilterDropdownSelector(
                        label = stringResource(R.string.cat_professional),
                        selectedValue = filter.therapistName,
                        allLabel = stringResource(R.string.cat_all_profs),
                        allCount = availableTherapists.size,
                        options = availableTherapists,
                        onSelect = { onFilterChange(filter.copy(therapistName = it)) }
                    )
                }
                if (availableCenters.isNotEmpty()) {
                    FilterDropdownSelector(
                        label = stringResource(R.string.cat_center_label),
                        selectedValue = filter.centerName,
                        allLabel = stringResource(R.string.cat_all_centers),
                        allCount = availableCenters.size,
                        options = availableCenters,
                        onSelect = { onFilterChange(filter.copy(centerName = it)) }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.cat_start_range), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    DateRangeButtonRow(
                        fromIso = filter.startDateFrom,
                        toIso = filter.startDateTo,
                        onPickFrom = { dateTarget = "startFrom" },
                        onPickTo = { dateTarget = "startTo" },
                        onClear = { onFilterChange(filter.copy(startDateFrom = "", startDateTo = "")) }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.cat_end_range), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    DateRangeButtonRow(
                        fromIso = filter.endDateFrom,
                        toIso = filter.endDateTo,
                        onPickFrom = { dateTarget = "endFrom" },
                        onPickTo = { dateTarget = "endTo" },
                        onClear = { onFilterChange(filter.copy(endDateFrom = "", endDateTo = "")) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterDropdownSelector(
    label: String,
    selectedValue: String,
    allLabel: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    allCount: Int = options.size
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selectedValue.ifBlank { allLabel },
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (selectedValue.isBlank() && allCount > 0) {
                        CircularCounterBadge(
                            count = allCount,
                            tone = CounterBadgeTone.NEUTRAL,
                            size = CounterBadgeSize.COMPACT
                        )
                    }
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                }
            },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = {
                    LabelWithCounterBadge(
                        label = allLabel,
                        count = allCount,
                        tone = CounterBadgeTone.NEUTRAL,
                        size = CounterBadgeSize.COMPACT
                    )
                },
                onClick = { onSelect(""); expanded = false }
            )
            options.forEach { opt ->
                DropdownMenuItem(text = { Text(opt) }, onClick = { onSelect(opt); expanded = false })
            }
        }
    }
}

@Composable
private fun DateRangeButtonRow(
    fromIso: String,
    toIso: String,
    onPickFrom: () -> Unit,
    onPickTo: () -> Unit,
    onClear: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    val hasDates = fromIso.isNotBlank() || toIso.isNotBlank()
    val fromLabel = stringResource(R.string.smov_date_from)
    val toLabel = stringResource(R.string.smov_date_to)
    val clearDatesLabel = stringResource(R.string.cat_clear_dates)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackDates = maxWidth < 330.dp || fontScale >= 1.2f
        if (stackDates) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onPickFrom,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    ActionButtonLabel(
                        text = if (fromIso.isBlank()) fromLabel else DateTimeUtils.formatDateDisplay(fromIso),
                        icon = Icons.Default.DateRange,
                        iconSize = 16.dp,
                        spacing = 6.dp,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                OutlinedButton(
                    onClick = onPickTo,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    ActionButtonLabel(
                        text = if (toIso.isBlank()) toLabel else DateTimeUtils.formatDateDisplay(toIso),
                        icon = Icons.Default.DateRange,
                        iconSize = 16.dp,
                        spacing = 6.dp,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                if (hasDates) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onClear,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 38.dp)
                        ) {
                            ActionButtonLabel(
                                text = clearDatesLabel,
                                icon = Icons.Default.Close,
                                iconSize = 15.dp,
                                spacing = 4.dp,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPickFrom,
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    ActionButtonLabel(
                        text = if (fromIso.isBlank()) fromLabel else DateTimeUtils.formatDateDisplay(fromIso),
                        icon = Icons.Default.DateRange,
                        iconSize = 16.dp,
                        spacing = 6.dp,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                OutlinedButton(
                    onClick = onPickTo,
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    ActionButtonLabel(
                        text = if (toIso.isBlank()) toLabel else DateTimeUtils.formatDateDisplay(toIso),
                        icon = Icons.Default.DateRange,
                        iconSize = 16.dp,
                        spacing = 6.dp,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                if (hasDates) {
                    IconButton(onClick = onClear, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = clearDatesLabel, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
