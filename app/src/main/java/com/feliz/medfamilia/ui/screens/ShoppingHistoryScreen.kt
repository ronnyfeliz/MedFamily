package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.ShoppingItemCategory
import com.feliz.medfamilia.data.model.ShoppingListItem
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.MedDateSelectorField
import com.feliz.medfamilia.ui.components.MedicationTypeIcon
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.ShoppingCategoryFilter
import com.feliz.medfamilia.util.ShoppingDateFilterPreset
import com.feliz.medfamilia.util.ShoppingExportFormat
import com.feliz.medfamilia.util.ShoppingExportScope
import com.feliz.medfamilia.util.ShoppingHistoryExportEngine
import com.feliz.medfamilia.util.ShoppingHistoryExportResult
import com.feliz.medfamilia.util.ShoppingHistoryFilterState
import com.feliz.medfamilia.util.ShoppingHistoryPolicy
import com.feliz.medfamilia.util.ShoppingHistoryRecord
import com.feliz.medfamilia.util.ShoppingHistorySort
import com.feliz.medfamilia.util.ShoppingHistoryStatusFilter
import com.feliz.medfamilia.util.ShoppingPurchaseStatus
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

@StringRes
internal fun shoppingDatePresetLabelRes(preset: ShoppingDateFilterPreset): Int = when (preset) {
    ShoppingDateFilterPreset.ALL -> R.string.shist_date_preset_all
    ShoppingDateFilterPreset.DAY -> R.string.shist_date_preset_day
    ShoppingDateFilterPreset.WEEK -> R.string.shist_date_preset_week
    ShoppingDateFilterPreset.MONTH -> R.string.shist_date_preset_month
    ShoppingDateFilterPreset.YEAR -> R.string.shist_date_preset_year
    ShoppingDateFilterPreset.CUSTOM_RANGE -> R.string.shist_date_preset_custom
}

@StringRes
internal fun shoppingPurchaseStatusLabelRes(status: ShoppingPurchaseStatus): Int = when (status) {
    ShoppingPurchaseStatus.RECEIVED -> R.string.shist_purchase_status_received
    ShoppingPurchaseStatus.PURCHASED -> R.string.shist_purchase_status_purchased
    ShoppingPurchaseStatus.PENDING -> R.string.shist_purchase_status_pending
    ShoppingPurchaseStatus.CANCELLED -> R.string.shist_purchase_status_cancelled
    ShoppingPurchaseStatus.REFUNDED -> R.string.shist_purchase_status_refunded
}

@StringRes
internal fun shoppingHistoryStatusFilterLabelRes(filter: ShoppingHistoryStatusFilter): Int = when (filter) {
    ShoppingHistoryStatusFilter.ALL -> R.string.shist_status_filter_all
    ShoppingHistoryStatusFilter.RECEIVED -> R.string.shist_status_filter_received
    ShoppingHistoryStatusFilter.PURCHASED -> R.string.shist_status_filter_purchased
    ShoppingHistoryStatusFilter.PENDING -> R.string.shist_status_filter_pending
    ShoppingHistoryStatusFilter.CANCELLED -> R.string.shist_status_filter_cancelled
    ShoppingHistoryStatusFilter.REFUNDED -> R.string.shist_status_filter_refunded
}

@StringRes
internal fun shoppingCategoryFilterLabelRes(filter: ShoppingCategoryFilter): Int = when (filter) {
    ShoppingCategoryFilter.ALL -> R.string.shist_cat_filter_all
    ShoppingCategoryFilter.MEDICATION -> R.string.shist_cat_filter_medication
    ShoppingCategoryFilter.GENERAL -> R.string.shist_cat_filter_general
}

@StringRes
internal fun shoppingItemCategoryLabelRes(category: ShoppingItemCategory): Int = when (category) {
    ShoppingItemCategory.MEDICAMENTO -> R.string.shist_item_cat_medication
    ShoppingItemCategory.GENERAL -> R.string.shist_item_cat_general
}

@StringRes
internal fun shoppingHistorySortLabelRes(sort: ShoppingHistorySort): Int = when (sort) {
    ShoppingHistorySort.NEWEST -> R.string.shist_sort_newest
    ShoppingHistorySort.OLDEST -> R.string.shist_sort_oldest
    ShoppingHistorySort.AMOUNT_DESC -> R.string.shist_sort_amount_desc
    ShoppingHistorySort.AMOUNT_ASC -> R.string.shist_sort_amount_asc
}

@StringRes
private fun shoppingExportFormatDescRes(format: ShoppingExportFormat): Int = when (format) {
    ShoppingExportFormat.TXT -> R.string.shist_exp_fmt_txt_desc
    ShoppingExportFormat.JSON -> R.string.shist_exp_fmt_json_desc
    ShoppingExportFormat.PDF -> R.string.shist_exp_fmt_pdf_desc
}

@StringRes
private fun shoppingExportScopeLabelRes(scope: ShoppingExportScope): Int = when (scope) {
    ShoppingExportScope.ALL_HISTORY -> R.string.shist_exp_scope_all_label
    ShoppingExportScope.FILTERED_RESULTS -> R.string.shist_exp_scope_filtered_label
    ShoppingExportScope.DATE_RANGE -> R.string.shist_exp_scope_range_label
}

@StringRes
private fun shoppingExportScopeDescRes(scope: ShoppingExportScope): Int = when (scope) {
    ShoppingExportScope.ALL_HISTORY -> R.string.shist_exp_scope_all_desc
    ShoppingExportScope.FILTERED_RESULTS -> R.string.shist_exp_scope_filtered_desc
    ShoppingExportScope.DATE_RANGE -> R.string.shist_exp_scope_range_desc
}

private fun localizedDateRangeLabel(
    context: Context,
    preset: ShoppingDateFilterPreset,
    referenceDate: LocalDate,
    customFromIso: String = "",
    customToIso: String = ""
): String {
    val (from, to) = ShoppingHistoryPolicy.resolveDateBounds(preset, referenceDate, customFromIso, customToIso)
    return when (preset) {
        ShoppingDateFilterPreset.ALL -> context.getString(R.string.shist_date_preset_all)
        ShoppingDateFilterPreset.DAY -> context.getString(
            R.string.shist_date_range_day,
            ShoppingHistoryPolicy.formatDateShort(referenceDate)
        )
        ShoppingDateFilterPreset.WEEK -> context.getString(
            R.string.shist_date_range_week,
            from?.let(ShoppingHistoryPolicy::formatDateShort).orEmpty(),
            to?.let(ShoppingHistoryPolicy::formatDateShort).orEmpty()
        )
        ShoppingDateFilterPreset.MONTH -> {
            val activeLocale = AppLocaleManager.activeLocale()
            val monthName = referenceDate.month
                .getDisplayName(TextStyle.FULL, activeLocale)
                .replaceFirstChar { it.titlecase(activeLocale) }
            context.getString(R.string.shist_date_range_month, monthName, referenceDate.year)
        }
        ShoppingDateFilterPreset.YEAR -> context.getString(R.string.shist_date_range_year, referenceDate.year)
        ShoppingDateFilterPreset.CUSTOM_RANGE -> when {
            from != null && to != null -> "${ShoppingHistoryPolicy.formatDateShort(from)} – ${ShoppingHistoryPolicy.formatDateShort(to)}"
            from != null -> context.getString(R.string.shist_date_range_from, ShoppingHistoryPolicy.formatDateShort(from))
            to != null -> context.getString(R.string.shist_date_range_to, ShoppingHistoryPolicy.formatDateShort(to))
            else -> context.getString(R.string.shist_date_range_undefined)
        }
    }
}

private fun localizedPriceRangeError(context: Context, filter: ShoppingHistoryFilterState): String? {
    val minInvalid = filter.minPriceText.isNotBlank() && filter.parsedMinPrice() == null
    val maxInvalid = filter.maxPriceText.isNotBlank() && filter.parsedMaxPrice() == null
    if (minInvalid || maxInvalid) return context.getString(R.string.shist_err_invalid_price)
    val minVal = filter.parsedMinPrice()
    val maxVal = filter.parsedMaxPrice()
    if (minVal != null && maxVal != null && minVal > maxVal) {
        return context.getString(R.string.shist_err_min_gt_max)
    }
    return null
}

private fun localizedDateRangeError(context: Context, filter: ShoppingHistoryFilterState): String? {
    if (filter.datePreset != ShoppingDateFilterPreset.CUSTOM_RANGE) return null
    val from = ShoppingHistoryPolicy.parseIsoDateOrNull(filter.customFromIso)
    val to = ShoppingHistoryPolicy.parseIsoDateOrNull(filter.customToIso)
    if (from != null && to != null && from.isAfter(to)) {
        return context.getString(R.string.shist_err_from_gt_to)
    }
    return null
}

private fun localizedFilterSummary(
    context: Context,
    filter: ShoppingHistoryFilterState,
    today: LocalDate
): String {
    val parts = mutableListOf<String>()
    if (filter.query.isNotBlank()) {
        parts += context.getString(R.string.shist_filter_summary_search, filter.query.trim())
    }
    if (filter.datePreset != ShoppingDateFilterPreset.ALL) {
        val ref = ShoppingHistoryPolicy.parseIsoDateOrNull(filter.referenceDateIso) ?: today
        parts += localizedDateRangeLabel(context, filter.datePreset, ref, filter.customFromIso, filter.customToIso)
    }
    if (filter.statusFilter != ShoppingHistoryStatusFilter.ALL) {
        parts += context.getString(
            R.string.shist_filter_summary_status,
            context.getString(shoppingHistoryStatusFilterLabelRes(filter.statusFilter))
        )
    }
    if (filter.categoryFilter != ShoppingCategoryFilter.ALL) {
        parts += context.getString(
            R.string.shist_filter_summary_category,
            context.getString(shoppingCategoryFilterLabelRes(filter.categoryFilter))
        )
    }
    if (filter.paymentMethodFilter.isNotBlank()) {
        val lbl = if (filter.paymentMethodFilter == ShoppingHistoryPolicy.UNSPECIFIED_TOKEN) {
            context.getString(R.string.common_unspecified)
        } else filter.paymentMethodFilter
        parts += context.getString(R.string.shist_filter_summary_payment, lbl)
    }
    if (filter.providerFilter.isNotBlank()) {
        val lbl = if (filter.providerFilter == ShoppingHistoryPolicy.UNSPECIFIED_TOKEN) {
            context.getString(R.string.common_unspecified)
        } else filter.providerFilter
        parts += context.getString(R.string.shist_filter_summary_provider, lbl)
    }
    val minVal = filter.parsedMinPrice()
    val maxVal = filter.parsedMaxPrice()
    if (minVal != null || maxVal != null) {
        val range = when {
            minVal != null && maxVal != null -> "${ShoppingHistoryPolicy.formatMoney(minVal)} – ${ShoppingHistoryPolicy.formatMoney(maxVal)}"
            minVal != null -> "≥ ${ShoppingHistoryPolicy.formatMoney(minVal)}"
            else -> "≤ ${ShoppingHistoryPolicy.formatMoney(maxVal!!)}"
        }
        parts += context.getString(R.string.shist_filter_summary_amount, range)
    }
    parts += context.getString(
        R.string.shist_filter_summary_sort,
        context.getString(shoppingHistorySortLabelRes(filter.sort))
    )
    return if (parts.isEmpty()) context.getString(R.string.shist_filter_summary_empty) else parts.joinToString(" · ")
}

/**
 * Pantalla nativa de Historial de Compras conectada directamente con los registros reales
 * de `shopping_list`, con filtros combinables avanzados y exportación inteligente (TXT, JSON, PDF).
 * No duplica colecciones ni modifica registros originales.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShoppingHistoryScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val activeLocale = remember { AppLocaleManager.activeLocale() }
    val dateFmt = remember(activeLocale) { DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", activeLocale) }
    val zoneId = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zoneId) }

    var familyId by remember { mutableStateOf("") }
    var permsMap by remember { mutableStateOf<Map<String, EffectiveFamilyPermissionContext>>(emptyMap()) }
    var permsLoaded by remember { mutableStateOf(false) }

    var items by remember { mutableStateOf<List<ShoppingListItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var filterState by remember { mutableStateOf(ShoppingHistoryFilterState()) }
    var showFiltersSheet by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var selectedDetail by remember { mutableStateOf<ShoppingHistoryRecord?>(null) }

    var showExportDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var exportResultDialog by remember { mutableStateOf<ShoppingHistoryExportResult?>(null) }

    fun canViewHistoryFor(fid: String): Boolean {
        if (fid.isBlank()) return true
        val ctx = permsMap[fid] ?: return false
        return ctx.isPrimaryAdmin || (!ctx.isSuspended && (ctx.permissions.shopViewHistory || ctx.permissions.shopView))
    }

    fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return context.getString(R.string.shist_no_date)
        return runCatching {
            Instant.ofEpochMilli(millis).atZone(zoneId).format(dateFmt)
        }.getOrDefault(context.getString(R.string.shist_no_date))
    }

    LaunchedEffect(Unit) {
        familyId = runCatching { repository.getUserFamilyId() }.getOrDefault("")
        permsMap = runCatching { repository.getAllMyFamilyPermissions() }.getOrDefault(emptyMap())
        permsLoaded = true
    }

    val canViewCurrentFamily = remember(permsLoaded, familyId, permsMap) {
        permsLoaded && familyId.isNotBlank() && canViewHistoryFor(familyId)
    }

    DisposableEffect(permsLoaded, familyId, canViewCurrentFamily) {
        if (!permsLoaded) return@DisposableEffect onDispose {}
        val reg = repository.listenShoppingList(
            familyId = familyId,
            canViewFamilyShop = canViewCurrentFamily,
            onUpdate = { list ->
                items = list
                isLoading = false
                loadError = null
            },
            onError = { err ->
                loadError = err.message ?: context.getString(R.string.shist_load_error)
                isLoading = false
            }
        )
        onDispose { reg.remove() }
    }

    val allAuthorizedRecords = remember(items, permsMap, zoneId) {
        val records = ShoppingHistoryPolicy.toRecords(items, zoneId = zoneId)
        ShoppingHistoryPolicy.filterAuthorized(records) { fid -> canViewHistoryFor(fid) }
    }

    val allAuthorizedHistory = remember(allAuthorizedRecords) {
        allAuthorizedRecords.filter { ShoppingHistoryPolicy.isHistoricalStatus(it.status) }
    }

    val filteredRecords = remember(allAuthorizedRecords, filterState, today) {
        ShoppingHistoryPolicy.filterAndSort(allAuthorizedRecords, filterState, today)
    }

    val overallSummary = remember(allAuthorizedHistory) {
        ShoppingHistoryPolicy.summarize(allAuthorizedHistory)
    }

    val filteredSummary = remember(filteredRecords) {
        ShoppingHistoryPolicy.summarize(filteredRecords)
    }

    val availablePaymentMethods = remember(allAuthorizedRecords) {
        ShoppingHistoryPolicy.uniquePaymentMethods(allAuthorizedRecords)
    }
    val availableProviders = remember(allAuthorizedRecords) {
        ShoppingHistoryPolicy.uniqueProviders(allAuthorizedRecords)
    }

    val activeFilterCount = remember(filterState) { filterState.activeFilterCount() }
    val hasActiveCriteria = remember(filterState) { filterState.hasAnyCriteria() }

    // --- Dialog: Detalle de compra ---
    selectedDetail?.let { rec ->
        ShoppingHistoryDetailDialog(
            record = rec,
            formatTimestamp = ::formatTimestamp,
            onDismiss = { selectedDetail = null }
        )
    }

    // --- BottomSheet: Filtros avanzados combinables ---
    if (showFiltersSheet) {
        ShoppingHistoryFiltersSheet(
            filter = filterState,
            today = today,
            matchingCount = filteredRecords.size,
            availablePaymentMethods = availablePaymentMethods,
            availableProviders = availableProviders,
            onFilterChange = { filterState = it },
            onClearAll = { filterState = filterState.clearAllFilters() },
            onDismiss = { showFiltersSheet = false }
        )
    }

    // --- Dialog: Exportación inteligente ---
    if (showExportDialog) {
        ShoppingHistoryExportDialog(
            allAuthorizedRecords = allAuthorizedRecords,
            filteredRecords = filteredRecords,
            filterState = filterState,
            today = today,
            isExporting = isExporting,
            errorMessage = exportError,
            onDismiss = {
                if (!isExporting) {
                    showExportDialog = false
                    exportError = null
                }
            },
            onExport = { format, exportScope, fromIso, toIso ->
                exportError = null
                // Re-valida permisos antes de exportar
                val stillAuthorized = ShoppingHistoryPolicy.filterAuthorized(allAuthorizedRecords) { fid ->
                    canViewHistoryFor(fid)
                }
                val stillAuthorizedFiltered = ShoppingHistoryPolicy.filterAndSort(stillAuthorized, filterState, today)
                val selectionResult = ShoppingHistoryPolicy.selectForExport(
                    allAuthorizedRecords = stillAuthorized,
                    filteredRecords = stillAuthorizedFiltered,
                    scope = exportScope,
                    rangeFromIso = fromIso,
                    rangeToIso = toIso,
                    sort = filterState.sort
                )
                selectionResult.onFailure { err ->
                    exportError = if (fromIso.isNotBlank() && toIso.isNotBlank()) {
                        context.getString(R.string.shist_err_from_gt_to)
                    } else {
                        err.message ?: context.getString(R.string.shist_exp_err_invalid_range)
                    }
                    return@ShoppingHistoryExportDialog
                }
                val recordsToExport = selectionResult.getOrNull().orEmpty()
                if (recordsToExport.isEmpty()) {
                    exportError = context.getString(R.string.shist_exp_err_empty)
                    return@ShoppingHistoryExportDialog
                }
                val scopeLabel = when (exportScope) {
                    ShoppingExportScope.ALL_HISTORY -> context.getString(R.string.shist_exp_scope_all_label)
                    ShoppingExportScope.FILTERED_RESULTS -> context.getString(R.string.shist_exp_scope_filtered_label)
                    ShoppingExportScope.DATE_RANGE -> {
                        val rangeDesc = localizedDateRangeLabel(
                            context = context,
                            preset = ShoppingDateFilterPreset.CUSTOM_RANGE,
                            referenceDate = today,
                            customFromIso = fromIso,
                            customToIso = toIso
                        )
                        context.getString(R.string.shist_exp_scope_range_prefix, rangeDesc)
                    }
                }
                val filterSummary = when (exportScope) {
                    ShoppingExportScope.ALL_HISTORY -> context.getString(
                        R.string.shist_filter_summary_none,
                        context.getString(shoppingHistorySortLabelRes(filterState.sort))
                    )
                    ShoppingExportScope.FILTERED_RESULTS -> localizedFilterSummary(context, filterState, today)
                    ShoppingExportScope.DATE_RANGE -> {
                        val rangeDesc = localizedDateRangeLabel(
                            context = context,
                            preset = ShoppingDateFilterPreset.CUSTOM_RANGE,
                            referenceDate = today,
                            customFromIso = fromIso,
                            customToIso = toIso
                        )
                        context.getString(
                            R.string.shist_filter_summary_range,
                            rangeDesc,
                            context.getString(shoppingHistorySortLabelRes(filterState.sort))
                        )
                    }
                }
                scope.launch {
                    isExporting = true
                    val res = ShoppingHistoryExportEngine.exportAndSave(
                        context = context,
                        records = recordsToExport,
                        format = format,
                        scopeLabel = scopeLabel,
                        filterSummary = filterSummary
                    )
                    isExporting = false
                    res.onSuccess { exported ->
                        showExportDialog = false
                        exportError = null
                        exportResultDialog = exported
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.shist_exp_snackbar_saved, exported.fileName)
                        )
                    }.onFailure { err ->
                        exportError = err.message ?: context.getString(R.string.shist_exp_err_generic)
                    }
                }
            }
        )
    }

    // --- Dialog: Confirmación de exportación + Compartir ---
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
                    Text(stringResource(R.string.shist_exp_done_title), fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.shist_exp_done_body),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(2.dp))
                    DetailRow(stringResource(R.string.shist_exp_done_file), res.fileName)
                    DetailRow(stringResource(R.string.shist_exp_done_format), res.formatLabel)
                    DetailRow(stringResource(R.string.shist_exp_done_records), res.exportedCount.toString())
                    DetailRow(stringResource(R.string.shist_exp_done_total), ShoppingHistoryPolicy.formatMoney(res.totalAmount))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        SoundManager.playClick(context)
                        ShoppingHistoryExportEngine.shareExportedFile(context, res)
                    },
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

    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onBack() }) {
                            Icon(MedIcons.Back, contentDescription = stringResource(R.string.shist_back_cd))
                        }
                    },
                    title = {
                        Text(
                            stringResource(R.string.shist_title),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                SoundManager.playClick(context)
                                exportError = null
                                showExportDialog = true
                            },
                            enabled = !isLoading
                        ) {
                            Icon(
                                MedIcons.Download,
                                contentDescription = stringResource(R.string.shist_export_cd),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (permsLoaded && familyId.isNotBlank() && !canViewHistoryFor(familyId)) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.shist_no_family_perm),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Resumen dinámico (global o filtrado)
                val summaryToShow = if (hasActiveCriteria) filteredSummary else overallSummary
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(
                                        if (hasActiveCriteria) R.string.shist_total_filtered
                                        else R.string.shist_total_registered
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (hasActiveCriteria && overallSummary.totalCount > 0) {
                                    Text(
                                        stringResource(
                                            R.string.shist_filtered_of_total,
                                            filteredSummary.totalCount,
                                            overallSummary.totalCount,
                                            ShoppingHistoryPolicy.formatMoney(overallSummary.totalAmount)
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else if (summaryToShow.pricedCount > 0) {
                                    Text(
                                        stringResource(
                                            R.string.shist_avg_ticket,
                                            ShoppingHistoryPolicy.formatMoney(summaryToShow.averageTicket)
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = ShoppingHistoryPolicy.formatMoney(summaryToShow.totalAmount),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.shist_badge_received),
                                count = summaryToShow.receivedCount,
                                tone = CounterBadgeTone.TEAL,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.bodySmall
                            )
                            LabelWithCounterBadge(
                                label = stringResource(R.string.shist_badge_unreceived),
                                count = summaryToShow.purchasedPendingCount,
                                tone = CounterBadgeTone.WARNING,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.bodySmall
                            )
                            if (summaryToShow.pendingCount > 0) {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.shist_badge_pending),
                                    count = summaryToShow.pendingCount,
                                    tone = CounterBadgeTone.PRIMARY,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = false,
                                    textStyle = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (summaryToShow.unpricedCount > 0) {
                                Text(
                                    stringResource(R.string.shist_unpriced_count, summaryToShow.unpricedCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Buscador rápido compacto
                OutlinedTextField(
                    value = filterState.query,
                    onValueChange = { filterState = filterState.copy(query = it) },
                    placeholder = {
                        Text(
                            stringResource(R.string.shist_search_placeholder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(MedIcons.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                    },
                    trailingIcon = {
                        if (filterState.query.isNotEmpty()) {
                            IconButton(
                                onClick = { filterState = filterState.copy(query = "") },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(MedIcons.Close, contentDescription = stringResource(R.string.action_clear_search), modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                )

                // Barra de acciones: Filtros, Ordenar y Limpiar
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = activeFilterCount > 0,
                        onClick = {
                            SoundManager.playClick(context)
                            showFiltersSheet = true
                        },
                        leadingIcon = {
                            Icon(MedIcons.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            if (activeFilterCount > 0) {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.shist_filters_btn),
                                    count = activeFilterCount,
                                    tone = CounterBadgeTone.PRIMARY,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = false,
                                    textStyle = MaterialTheme.typography.labelMedium
                                )
                            } else {
                                Text(stringResource(R.string.shist_filters_btn), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    )

                    Box {
                        FilterChip(
                            selected = filterState.sort != ShoppingHistorySort.NEWEST,
                            onClick = {
                                SoundManager.playClick(context)
                                showSortMenu = true
                            },
                            leadingIcon = {
                                Icon(MedIcons.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(
                                    stringResource(shoppingHistorySortLabelRes(filterState.sort)),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }
                        )
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            ShoppingHistorySort.entries.forEach { sortOpt ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(shoppingHistorySortLabelRes(sortOpt))) },
                                    leadingIcon = {
                                        if (filterState.sort == sortOpt) {
                                            Icon(MedIcons.Confirm, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                    },
                                    onClick = {
                                        filterState = filterState.copy(sort = sortOpt)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    if (hasActiveCriteria) {
                        TextButton(
                            onClick = {
                                SoundManager.playClick(context)
                                filterState = filterState.clearAllFilters()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(MedIcons.FilterOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.shist_clear_filters), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }

                // Chips rápidos de filtro (acceso de 1 toque)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = filterState.statusFilter == ShoppingHistoryStatusFilter.ALL &&
                            filterState.categoryFilter == ShoppingCategoryFilter.ALL,
                        onClick = {
                            filterState = filterState.copy(
                                statusFilter = ShoppingHistoryStatusFilter.ALL,
                                categoryFilter = ShoppingCategoryFilter.ALL
                            )
                        },
                        label = { Text(stringResource(R.string.shist_quick_all), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                    FilterChip(
                        selected = filterState.statusFilter == ShoppingHistoryStatusFilter.RECEIVED,
                        onClick = {
                            val next = if (filterState.statusFilter == ShoppingHistoryStatusFilter.RECEIVED) {
                                ShoppingHistoryStatusFilter.ALL
                            } else ShoppingHistoryStatusFilter.RECEIVED
                            filterState = filterState.copy(statusFilter = next)
                        },
                        label = { Text(stringResource(R.string.shist_badge_received), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                    FilterChip(
                        selected = filterState.statusFilter == ShoppingHistoryStatusFilter.PURCHASED,
                        onClick = {
                            val next = if (filterState.statusFilter == ShoppingHistoryStatusFilter.PURCHASED) {
                                ShoppingHistoryStatusFilter.ALL
                            } else ShoppingHistoryStatusFilter.PURCHASED
                            filterState = filterState.copy(statusFilter = next)
                        },
                        label = { Text(stringResource(R.string.shist_badge_unreceived), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                    FilterChip(
                        selected = filterState.categoryFilter == ShoppingCategoryFilter.MEDICATION,
                        onClick = {
                            val next = if (filterState.categoryFilter == ShoppingCategoryFilter.MEDICATION) {
                                ShoppingCategoryFilter.ALL
                            } else ShoppingCategoryFilter.MEDICATION
                            filterState = filterState.copy(categoryFilter = next)
                        },
                        label = { Text(stringResource(R.string.shist_cat_filter_medication), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                    FilterChip(
                        selected = filterState.categoryFilter == ShoppingCategoryFilter.GENERAL,
                        onClick = {
                            val next = if (filterState.categoryFilter == ShoppingCategoryFilter.GENERAL) {
                                ShoppingCategoryFilter.ALL
                            } else ShoppingCategoryFilter.GENERAL
                            filterState = filterState.copy(categoryFilter = next)
                        },
                        label = { Text(stringResource(R.string.shist_quick_general), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                }

                // Indicadores visuales removibles de filtros avanzados activos
                if (activeFilterCount > 0) {
                    ActiveFilterChipsStrip(
                        filter = filterState,
                        today = today,
                        onFilterChange = { filterState = it }
                    )
                }

                when {
                    isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    loadError != null && filteredRecords.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(loadError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                    filteredRecords.isEmpty() -> Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 24.dp)
                        ) {
                            Icon(
                                if (hasActiveCriteria) MedIcons.FilterOff else MedIcons.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                stringResource(
                                    if (hasActiveCriteria) R.string.shist_empty_filtered_title
                                    else R.string.shist_empty_title
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                stringResource(
                                    if (hasActiveCriteria) R.string.shist_empty_filtered_body
                                    else R.string.shist_empty_body
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (hasActiveCriteria) {
                                OutlinedButton(
                                    onClick = { filterState = filterState.clearAllFilters() },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    ActionButtonLabel(stringResource(R.string.shist_clear_filters), MedIcons.FilterOff)
                                }
                            }
                        }
                    }
                    else -> LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredRecords, key = { it.item.itemId }) { rec ->
                            ShoppingHistoryCard(
                                record = rec,
                                formatTimestamp = ::formatTimestamp,
                                onClick = {
                                    SoundManager.playClick(context)
                                    selectedDetail = rec
                                }
                            )
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveFilterChipsStrip(
    filter: ShoppingHistoryFilterState,
    today: LocalDate,
    onFilterChange: (ShoppingHistoryFilterState) -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (filter.datePreset != ShoppingDateFilterPreset.ALL) {
            val ref = ShoppingHistoryPolicy.parseIsoDateOrNull(filter.referenceDateIso) ?: today
            val label = localizedDateRangeLabel(
                context,
                filter.datePreset,
                ref,
                filter.customFromIso,
                filter.customToIso
            )
            InputChip(
                selected = true,
                onClick = {
                    onFilterChange(
                        filter.copy(
                            datePreset = ShoppingDateFilterPreset.ALL,
                            referenceDateIso = "",
                            customFromIso = "",
                            customToIso = ""
                        )
                    )
                },
                label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                trailingIcon = { Icon(MedIcons.Close, contentDescription = stringResource(R.string.shist_remove_date_cd), modifier = Modifier.size(14.dp)) }
            )
        }
        if (filter.statusFilter != ShoppingHistoryStatusFilter.ALL) {
            InputChip(
                selected = true,
                onClick = { onFilterChange(filter.copy(statusFilter = ShoppingHistoryStatusFilter.ALL)) },
                label = { Text(stringResource(shoppingHistoryStatusFilterLabelRes(filter.statusFilter)), style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                trailingIcon = { Icon(MedIcons.Close, contentDescription = stringResource(R.string.shist_remove_status_cd), modifier = Modifier.size(14.dp)) }
            )
        }
        if (filter.categoryFilter != ShoppingCategoryFilter.ALL) {
            InputChip(
                selected = true,
                onClick = { onFilterChange(filter.copy(categoryFilter = ShoppingCategoryFilter.ALL)) },
                label = { Text(stringResource(shoppingCategoryFilterLabelRes(filter.categoryFilter)), style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                trailingIcon = { Icon(MedIcons.Close, contentDescription = stringResource(R.string.shist_remove_cat_cd), modifier = Modifier.size(14.dp)) }
            )
        }
        if (filter.hasPriceFilter()) {
            val minT = filter.minPriceText.trim()
            val maxT = filter.maxPriceText.trim()
            val priceLbl = when {
                minT.isNotEmpty() && maxT.isNotEmpty() -> "RD\$${minT} – RD\$${maxT}"
                minT.isNotEmpty() -> "≥ RD\$${minT}"
                else -> "≤ RD\$${maxT}"
            }
            InputChip(
                selected = true,
                onClick = { onFilterChange(filter.copy(minPriceText = "", maxPriceText = "")) },
                label = { Text(priceLbl, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                trailingIcon = { Icon(MedIcons.Close, contentDescription = stringResource(R.string.shist_remove_price_cd), modifier = Modifier.size(14.dp)) }
            )
        }
        if (filter.paymentMethodFilter.isNotBlank()) {
            val lbl = if (filter.paymentMethodFilter == ShoppingHistoryPolicy.UNSPECIFIED_TOKEN) {
                stringResource(R.string.shist_chip_payment_unreg)
            } else stringResource(R.string.shist_chip_payment, filter.paymentMethodFilter)
            InputChip(
                selected = true,
                onClick = { onFilterChange(filter.copy(paymentMethodFilter = "")) },
                label = { Text(lbl, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                trailingIcon = { Icon(MedIcons.Close, contentDescription = stringResource(R.string.shist_remove_payment_cd), modifier = Modifier.size(14.dp)) }
            )
        }
        if (filter.providerFilter.isNotBlank()) {
            val lbl = if (filter.providerFilter == ShoppingHistoryPolicy.UNSPECIFIED_TOKEN) {
                stringResource(R.string.shist_chip_provider_unreg)
            } else stringResource(R.string.shist_chip_provider, filter.providerFilter)
            InputChip(
                selected = true,
                onClick = { onFilterChange(filter.copy(providerFilter = "")) },
                label = { Text(lbl, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                trailingIcon = { Icon(MedIcons.Close, contentDescription = stringResource(R.string.shist_remove_provider_cd), modifier = Modifier.size(14.dp)) }
            )
        }
    }
}

@Composable
private fun ShoppingHistoryCard(
    record: ShoppingHistoryRecord,
    formatTimestamp: (Long) -> String,
    onClick: () -> Unit
) {
    val item = record.item
    val unitLabel = item.purchaseUnit.ifBlank { stringResource(R.string.shist_unit_default) }
    val (statusBg, statusFg, statusIcon) = when (record.status) {
        ShoppingPurchaseStatus.RECEIVED -> Triple(
            MedTheme.colors.success.copy(alpha = 0.14f),
            MedTheme.colors.success,
            MedIcons.CheckCircle
        )
        ShoppingPurchaseStatus.PURCHASED -> Triple(
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
            MaterialTheme.colorScheme.onSecondaryContainer,
            MedIcons.History
        )
        ShoppingPurchaseStatus.PENDING -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
            MaterialTheme.colorScheme.onTertiaryContainer,
            MedIcons.Schedule
        )
        ShoppingPurchaseStatus.CANCELLED -> Triple(
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
            MaterialTheme.colorScheme.error,
            MedIcons.Cancel
        )
        ShoppingPurchaseStatus.REFUNDED -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MedIcons.Undo
        )
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (item.isMedicationItem) {
                MedicationTypeIcon(tipo = item.medicationTipo, size = 28.dp)
            } else {
                Icon(
                    MedIcons.ShoppingCart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    item.nombre.ifBlank { stringResource(R.string.shist_product_default) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitleParts = buildList {
                    add("${ShoppingHistoryPolicy.formatQty(item.cantidad)} $unitLabel")
                    add(formatTimestamp(record.effectiveTimestamp))
                }
                Text(
                    subtitleParts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val extraMeta = buildList {
                    if (item.marcaComercial.isNotBlank()) add(item.marcaComercial)
                    if (record.provider.isNotBlank()) add(record.provider)
                    if (record.paymentMethod.isNotBlank()) add(record.paymentMethod)
                }
                if (extraMeta.isNotEmpty()) {
                    Text(
                        extraMeta.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(1.dp))
                Surface(shape = RoundedCornerShape(8.dp), color = statusBg) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            statusIcon,
                            contentDescription = null,
                            tint = statusFg,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(shoppingPurchaseStatusLabelRes(record.status)),
                            style = MaterialTheme.typography.labelSmall,
                            color = statusFg,
                            maxLines = 1
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (record.subtotal != null && record.subtotal > 0.0) {
                    Text(
                        ShoppingHistoryPolicy.formatMoney(record.subtotal),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                } else {
                    Text(
                        stringResource(R.string.shist_no_price),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ShoppingHistoryDetailDialog(
    record: ShoppingHistoryRecord,
    formatTimestamp: (Long) -> String,
    onDismiss: () -> Unit
) {
    val item = record.item
    val unitLabel = item.purchaseUnit.ifBlank { stringResource(R.string.shist_unit_default) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (item.isMedicationItem) {
                    MedicationTypeIcon(tipo = item.medicationTipo, size = 24.dp)
                } else {
                    Icon(MedIcons.ShoppingCart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Text(
                    item.nombre.ifBlank { stringResource(R.string.shist_product_default) },
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailRow(stringResource(R.string.shist_detail_status), stringResource(shoppingPurchaseStatusLabelRes(record.status)))
                DetailRow(stringResource(R.string.shist_detail_category), stringResource(shoppingItemCategoryLabelRes(item.categoryEnum)))
                DetailRow(
                    stringResource(R.string.shist_detail_scope),
                    stringResource(if (item.familyId.isBlank()) R.string.shist_scope_personal else R.string.shist_scope_family)
                )
                if (item.marcaComercial.isNotBlank()) DetailRow(stringResource(R.string.shist_detail_brand), item.marcaComercial)
                if (item.presentacion.isNotBlank()) DetailRow(stringResource(R.string.shist_detail_presentation), item.presentacion)
                DetailRow(stringResource(R.string.shist_detail_qty), "${ShoppingHistoryPolicy.formatQty(item.cantidad)} $unitLabel")
                if (item.quantityToReceiveInventoryUnits > 0.0 && item.inventoryUnit.isNotBlank()) {
                    DetailRow(
                        stringResource(R.string.shist_detail_stock_equiv),
                        "${ShoppingHistoryPolicy.formatQty(item.quantityToReceiveInventoryUnits)} ${item.inventoryUnit}"
                    )
                }
                item.precioUnitario?.let { unitPrice ->
                    DetailRow(stringResource(R.string.shist_detail_unit_price), ShoppingHistoryPolicy.formatMoney(unitPrice))
                }
                if (record.subtotal != null && record.subtotal > 0.0) {
                    DetailRow(stringResource(R.string.shist_detail_est_amount), ShoppingHistoryPolicy.formatMoney(record.subtotal))
                }
                if (record.paymentMethod.isNotBlank()) {
                    DetailRow(stringResource(R.string.shist_detail_payment), record.paymentMethod)
                }
                if (record.provider.isNotBlank()) {
                    DetailRow(stringResource(R.string.shist_detail_provider), record.provider)
                }
                DetailRow(stringResource(R.string.shist_detail_created), formatTimestamp(item.createdAt))
                DetailRow(stringResource(R.string.shist_detail_updated), formatTimestamp(item.updatedAt))
                if (item.descripcion.isNotBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text(stringResource(R.string.shist_detail_notes, item.descripcion), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                ActionButtonLabel(stringResource(R.string.action_close), MedIcons.Close)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ShoppingHistoryFiltersSheet(
    filter: ShoppingHistoryFilterState,
    today: LocalDate,
    matchingCount: Int,
    availablePaymentMethods: List<String>,
    availableProviders: List<String>,
    onFilterChange: (ShoppingHistoryFilterState) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val priceError = localizedPriceRangeError(context, filter)
    val dateError = localizedDateRangeError(context, filter)
    val refIso = filter.referenceDateIso.ifBlank { today.toString() }
    val refDate = ShoppingHistoryPolicy.parseIsoDateOrNull(refIso) ?: today

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.shist_filters_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = onClearAll,
                    enabled = filter.hasAnyCriteria()
                ) {
                    Text(stringResource(R.string.shist_clear_all))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Fecha
                FilterSection(stringResource(R.string.shist_section_date)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ShoppingDateFilterPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = filter.datePreset == preset,
                                onClick = {
                                    onFilterChange(
                                        filter.copy(
                                            datePreset = preset,
                                            referenceDateIso = if (preset in listOf(
                                                    ShoppingDateFilterPreset.DAY,
                                                    ShoppingDateFilterPreset.WEEK,
                                                    ShoppingDateFilterPreset.MONTH,
                                                    ShoppingDateFilterPreset.YEAR
                                                )
                                            ) refIso else filter.referenceDateIso
                                        )
                                    )
                                },
                                label = { Text(stringResource(shoppingDatePresetLabelRes(preset)), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                        }
                    }

                    when (filter.datePreset) {
                        ShoppingDateFilterPreset.DAY,
                        ShoppingDateFilterPreset.WEEK,
                        ShoppingDateFilterPreset.MONTH,
                        ShoppingDateFilterPreset.YEAR -> {
                            Spacer(Modifier.height(6.dp))
                            MedDateSelectorField(
                                label = stringResource(R.string.shist_ref_date_label),
                                isoDate = refIso,
                                onDateSelected = { onFilterChange(filter.copy(referenceDateIso = it)) },
                                supportingText = localizedDateRangeLabel(context, filter.datePreset, refDate)
                            )
                        }
                        ShoppingDateFilterPreset.CUSTOM_RANGE -> {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MedDateSelectorField(
                                    label = stringResource(R.string.shist_date_from),
                                    isoDate = filter.customFromIso,
                                    onDateSelected = { onFilterChange(filter.copy(customFromIso = it)) },
                                    allowClear = true,
                                    isError = dateError != null,
                                    modifier = Modifier.weight(1f)
                                )
                                MedDateSelectorField(
                                    label = stringResource(R.string.shist_date_to),
                                    isoDate = filter.customToIso,
                                    onDateSelected = { onFilterChange(filter.copy(customToIso = it)) },
                                    allowClear = true,
                                    isError = dateError != null,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (dateError != null) {
                                Text(
                                    dateError,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                        ShoppingDateFilterPreset.ALL -> Unit
                    }
                }

                // Estado de compra
                FilterSection(stringResource(R.string.shist_section_status)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ShoppingHistoryStatusFilter.entries.forEach { st ->
                            FilterChip(
                                selected = filter.statusFilter == st,
                                onClick = { onFilterChange(filter.copy(statusFilter = st)) },
                                label = { Text(stringResource(shoppingHistoryStatusFilterLabelRes(st)), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.shist_status_schema_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                // Categoría
                FilterSection(stringResource(R.string.shist_section_category)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ShoppingCategoryFilter.entries.forEach { cat ->
                            FilterChip(
                                selected = filter.categoryFilter == cat,
                                onClick = { onFilterChange(filter.copy(categoryFilter = cat)) },
                                label = { Text(stringResource(shoppingCategoryFilterLabelRes(cat)), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                        }
                    }
                }

                // Rango de precios
                FilterSection(stringResource(R.string.shist_section_price_range)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = filter.minPriceText,
                            onValueChange = { onFilterChange(filter.copy(minPriceText = it)) },
                            label = { Text(stringResource(R.string.shist_price_min)) },
                            prefix = { Text("RD$") },
                            singleLine = true,
                            isError = priceError != null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = filter.maxPriceText,
                            onValueChange = { onFilterChange(filter.copy(maxPriceText = it)) },
                            label = { Text(stringResource(R.string.shist_price_max)) },
                            prefix = { Text("RD$") },
                            singleLine = true,
                            isError = priceError != null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (priceError != null) {
                        Text(
                            priceError,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                // Método de pago
                FilterSection(stringResource(R.string.shist_section_payment)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = filter.paymentMethodFilter.isBlank(),
                            onClick = { onFilterChange(filter.copy(paymentMethodFilter = "")) },
                            label = { Text(stringResource(R.string.shist_payment_all), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                        )
                        FilterChip(
                            selected = filter.paymentMethodFilter == ShoppingHistoryPolicy.UNSPECIFIED_TOKEN,
                            onClick = {
                                onFilterChange(filter.copy(paymentMethodFilter = ShoppingHistoryPolicy.UNSPECIFIED_TOKEN))
                            },
                            label = { Text(stringResource(R.string.shist_unregistered), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                        )
                        availablePaymentMethods.forEach { method ->
                            FilterChip(
                                selected = filter.paymentMethodFilter.equals(method, ignoreCase = true),
                                onClick = { onFilterChange(filter.copy(paymentMethodFilter = method)) },
                                label = { Text(method, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                        }
                    }
                    if (availablePaymentMethods.isEmpty()) {
                        Text(
                            stringResource(R.string.shist_payment_empty_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                // Proveedor o comercio
                FilterSection(stringResource(R.string.shist_section_provider)) {
                    OutlinedTextField(
                        value = if (filter.providerFilter == ShoppingHistoryPolicy.UNSPECIFIED_TOKEN) "" else filter.providerFilter,
                        onValueChange = { onFilterChange(filter.copy(providerFilter = it)) },
                        placeholder = { Text(stringResource(R.string.shist_provider_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        leadingIcon = { Icon(MedIcons.Business, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (filter.providerFilter.isNotBlank()) {
                                IconButton(
                                    onClick = { onFilterChange(filter.copy(providerFilter = "")) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(MedIcons.Close, contentDescription = stringResource(R.string.shist_clear_provider_cd), modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = filter.providerFilter == ShoppingHistoryPolicy.UNSPECIFIED_TOKEN,
                            onClick = {
                                val next = if (filter.providerFilter == ShoppingHistoryPolicy.UNSPECIFIED_TOKEN) "" else ShoppingHistoryPolicy.UNSPECIFIED_TOKEN
                                onFilterChange(filter.copy(providerFilter = next))
                            },
                            label = { Text(stringResource(R.string.shist_unregistered), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                        )
                        availableProviders.forEach { prov ->
                            FilterChip(
                                selected = filter.providerFilter.equals(prov, ignoreCase = true),
                                onClick = { onFilterChange(filter.copy(providerFilter = prov)) },
                                label = { Text(prov, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                        }
                    }
                    if (availableProviders.isEmpty()) {
                        Text(
                            stringResource(R.string.shist_provider_empty_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                // Ordenamiento
                FilterSection(stringResource(R.string.shist_section_sort)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ShoppingHistorySort.entries.forEach { sortOpt ->
                            FilterChip(
                                selected = filter.sort == sortOpt,
                                onClick = { onFilterChange(filter.copy(sort = sortOpt)) },
                                label = { Text(stringResource(shoppingHistorySortLabelRes(sortOpt)), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onDismiss,
                enabled = priceError == null && dateError == null,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(pluralStringResource(R.plurals.shist_results_btn, matchingCount, matchingCount))
            }
        }
    }
}

@Composable
private fun FilterSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        content()
    }
}

@Composable
private fun ShoppingHistoryExportDialog(
    allAuthorizedRecords: List<ShoppingHistoryRecord>,
    filteredRecords: List<ShoppingHistoryRecord>,
    filterState: ShoppingHistoryFilterState,
    today: LocalDate,
    isExporting: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onExport: (ShoppingExportFormat, ShoppingExportScope, String, String) -> Unit
) {
    var selectedFormat by remember { mutableStateOf(ShoppingExportFormat.PDF) }
    var selectedScope by remember {
        mutableStateOf(
            if (filterState.hasAnyCriteria()) ShoppingExportScope.FILTERED_RESULTS
            else ShoppingExportScope.ALL_HISTORY
        )
    }
    var rangeFromIso by remember { mutableStateOf(filterState.customFromIso.ifBlank { today.minusMonths(1).toString() }) }
    var rangeToIso by remember { mutableStateOf(filterState.customToIso.ifBlank { today.toString() }) }

    val previewSelection = remember(allAuthorizedRecords, filteredRecords, selectedScope, rangeFromIso, rangeToIso, filterState.sort) {
        ShoppingHistoryPolicy.selectForExport(
            allAuthorizedRecords = allAuthorizedRecords,
            filteredRecords = filteredRecords,
            scope = selectedScope,
            rangeFromIso = rangeFromIso,
            rangeToIso = rangeToIso,
            sort = filterState.sort
        )
    }
    val previewCount = previewSelection.getOrNull()?.size ?: 0
    val previewSummary = remember(previewSelection) {
        previewSelection.getOrNull()?.let { ShoppingHistoryPolicy.summarize(it) }
    }
    val previewRangeError = if (selectedScope == ShoppingExportScope.DATE_RANGE) {
        val from = ShoppingHistoryPolicy.parseIsoDateOrNull(rangeFromIso)
        val to = ShoppingHistoryPolicy.parseIsoDateOrNull(rangeToIso)
        if (from != null && to != null && from.isAfter(to)) {
            stringResource(R.string.shist_err_from_gt_to)
        } else previewSelection.exceptionOrNull()?.message
    } else previewSelection.exceptionOrNull()?.message

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(MedIcons.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.shist_exp_dialog_title), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    stringResource(R.string.shist_exp_format_header),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShoppingExportFormat.entries.forEach { fmt ->
                        val icon: ImageVector = when (fmt) {
                            ShoppingExportFormat.TXT -> MedIcons.Document
                            ShoppingExportFormat.JSON -> MedIcons.Code
                            ShoppingExportFormat.PDF -> MedIcons.Receipt
                        }
                        val selected = selectedFormat == fmt
                        OutlinedCard(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isExporting) { selectedFormat = fmt }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    icon,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(fmt.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        stringResource(shoppingExportFormatDescRes(fmt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        MedIcons.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    stringResource(R.string.shist_exp_scope_header),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShoppingExportScope.entries.forEach { scp ->
                        val selected = selectedScope == scp
                        OutlinedCard(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                else MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isExporting) { selectedScope = scp }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(stringResource(shoppingExportScopeLabelRes(scp)), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    if (selected) {
                                        Icon(
                                            MedIcons.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    stringResource(shoppingExportScopeDescRes(scp)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (selectedScope == ShoppingExportScope.DATE_RANGE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MedDateSelectorField(
                            label = stringResource(R.string.shist_date_from),
                            isoDate = rangeFromIso,
                            onDateSelected = { rangeFromIso = it },
                            allowClear = true,
                            isError = previewRangeError != null,
                            modifier = Modifier.weight(1f)
                        )
                        MedDateSelectorField(
                            label = stringResource(R.string.shist_date_to),
                            isoDate = rangeToIso,
                            onDateSelected = { rangeToIso = it },
                            allowClear = true,
                            isError = previewRangeError != null,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (previewRangeError != null) {
                        Text(
                            previewRangeError,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            pluralStringResource(R.plurals.shist_export_count, previewCount, previewCount),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        previewSummary?.let { sum ->
                            Text(
                                ShoppingHistoryPolicy.formatMoney(sum.totalAmount),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (isExporting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.shist_exp_generating, selectedFormat.label), style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onExport(selectedFormat, selectedScope, rangeFromIso, rangeToIso) },
                enabled = !isExporting && previewRangeError == null && previewCount > 0,
                shape = RoundedCornerShape(10.dp)
            ) {
                ActionButtonLabel(stringResource(R.string.shist_exp_confirm_btn, selectedFormat.label), MedIcons.Download)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isExporting) {
                ActionButtonLabel(stringResource(R.string.action_cancel), MedIcons.Close)
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 10.dp)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}
