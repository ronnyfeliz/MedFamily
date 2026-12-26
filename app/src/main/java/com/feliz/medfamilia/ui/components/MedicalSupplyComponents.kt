package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Sanitizer
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.annotation.StringRes
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.MedicalSupply
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.SupplyCategory
import com.feliz.medfamilia.data.model.SupplyExpiryStatus
import com.feliz.medfamilia.data.model.SupplyStockStatus
import com.feliz.medfamilia.data.model.SupplyUndoAvailability
import com.feliz.medfamilia.ui.components.designsystem.MedEmptyState
import com.feliz.medfamilia.ui.components.designsystem.MedOutlinedButton
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.MedicalSupplyPolicy
import com.feliz.medfamilia.util.MedicationFormSpec
import com.feliz.medfamilia.util.StockMovementPolicy
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private fun supplyCategoryIcon(category: SupplyCategory): ImageVector = when (category) {
    SupplyCategory.PROTECCION -> Icons.Default.MedicalServices
    SupplyCategory.CURACION -> Icons.Default.Inventory2
    SupplyCategory.INYECCION -> Icons.Default.Vaccines
    SupplyCategory.ANTISEPTICO -> Icons.Default.Sanitizer
    SupplyCategory.HIGIENE -> Icons.Default.Sanitizer
    SupplyCategory.OTRO -> Icons.Default.Inventory2
}

@StringRes
private fun supplyCategoryLabelRes(category: SupplyCategory): Int = when (category) {
    SupplyCategory.PROTECCION -> R.string.sup_cat_protection
    SupplyCategory.CURACION -> R.string.sup_cat_dressing
    SupplyCategory.INYECCION -> R.string.sup_cat_injection
    SupplyCategory.ANTISEPTICO -> R.string.sup_cat_antiseptic
    SupplyCategory.HIGIENE -> R.string.sup_cat_hygiene
    SupplyCategory.OTRO -> R.string.sup_cat_other
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicalSuppliesTabContent(
    supplies: List<MedicalSupply>,
    isLoading: Boolean,
    isOnline: Boolean,
    errorMessage: String?,
    familyNames: Map<String, String>,
    canUseSupply: (MedicalSupply) -> Boolean,
    canRestockSupply: (MedicalSupply) -> Boolean,
    canEditSupply: (MedicalSupply) -> Boolean,
    canDeleteSupply: (MedicalSupply) -> Boolean,
    canCreateAny: Boolean,
    onCreateClick: () -> Unit,
    onUseDefault: (MedicalSupply) -> Unit,
    onUseCustom: (MedicalSupply) -> Unit,
    onRestock: (MedicalSupply) -> Unit,
    onEdit: (MedicalSupply) -> Unit,
    onArchive: (MedicalSupply) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<SupplyCategory?>(null) }
    var selectedScope by remember { mutableStateOf<String?>(null) } // null = todos, "" = personal, fid = familia

    val filtered = remember(supplies, searchQuery, selectedCategory, selectedScope) {
        MedicalSupplyPolicy.filterAndSortSupplies(
            supplies = supplies,
            query = searchQuery,
            category = selectedCategory,
            scopeFilterFamilyId = selectedScope
        )
    }

    val familyFallback = stringResource(R.string.sup_family_fallback)
    val scopeFamilies = remember(supplies, familyNames, familyFallback) {
        supplies.map { it.familyId }.filter { it.isNotBlank() }.distinct()
            .map { fid -> fid to (familyNames[fid]?.ifBlank { familyFallback } ?: familyFallback) }
            .sortedBy { it.second.lowercase() }
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (!isOnline) {
            Surface(
                color = MedTheme.colors.warningContainer,
                border = BorderStroke(1.dp, MedTheme.colors.warning.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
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
                        text = stringResource(R.string.sup_offline_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = MedTheme.colors.onWarningContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Surface(
                color = MedTheme.colors.dangerContainer,
                contentColor = MedTheme.colors.onDangerContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MedTheme.colors.onDangerContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRetry) {
                        Text(stringResource(R.string.action_retry), maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Buscador compacto de una sola línea
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    stringResource(R.string.sup_search_ph),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear_search), modifier = Modifier.size(16.dp))
                    }
                }
            },
            singleLine = true,
            maxLines = 1,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .heightIn(min = 48.dp, max = 56.dp)
        )

        // Filtros por ámbito (si hay personal y familias)
        if (scopeFamilies.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedScope == null,
                        onClick = { selectedScope = null },
                        label = { Text(stringResource(R.string.sup_filter_all_masc), maxLines = 1, softWrap = false) }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedScope == "",
                        onClick = { selectedScope = "" },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = { Text(stringResource(R.string.sup_scope_personal), maxLines = 1, softWrap = false) }
                    )
                }
                items(scopeFamilies, key = { it.first }) { (fid, fname) ->
                    FilterChip(
                        selected = selectedScope == fid,
                        onClick = { selectedScope = fid },
                        leadingIcon = { Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = { Text(fname, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }

        // Filtros por categoría
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text(stringResource(R.string.sup_filter_all_fem), maxLines = 1, softWrap = false) }
                )
            }
            items(SupplyCategory.entries) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                    label = { Text(stringResource(supplyCategoryLabelRes(cat)), maxLines = 1, softWrap = false) }
                )
            }
        }

        when {
            isLoading && supplies.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            filtered.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    MedEmptyState(
                        icon = Icons.Default.Inventory2,
                        title = stringResource(if (supplies.isEmpty()) R.string.sup_empty_title else R.string.sup_no_results_title),
                        subtitle = stringResource(if (supplies.isEmpty()) R.string.sup_empty_sub else R.string.sup_no_results_sub),
                        actionLabel = when {
                            supplies.isEmpty() && canCreateAny -> stringResource(R.string.sup_add_btn)
                            supplies.isNotEmpty() -> stringResource(R.string.sup_clear_filters)
                            else -> null
                        },
                        actionIcon = if (supplies.isEmpty() && canCreateAny) Icons.Default.Add else Icons.Default.Close,
                        onAction = {
                            if (supplies.isEmpty() && canCreateAny) onCreateClick()
                            else {
                                searchQuery = ""
                                selectedCategory = null
                                selectedScope = null
                            }
                        }
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.supplyId }) { supply ->
                        MedicalSupplyCard(
                            supply = supply,
                            scopeLabel = if (supply.familyId.isBlank()) stringResource(R.string.sup_scope_personal) else (familyNames[supply.familyId] ?: familyFallback),
                            isOnline = isOnline,
                            canUse = canUseSupply(supply),
                            canRestock = canRestockSupply(supply),
                            canEdit = canEditSupply(supply),
                            canDelete = canDeleteSupply(supply),
                            onUseDefault = { onUseDefault(supply) },
                            onUseCustom = { onUseCustom(supply) },
                            onRestock = { onRestock(supply) },
                            onEdit = { onEdit(supply) },
                            onArchive = { onArchive(supply) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicalSupplyCard(
    supply: MedicalSupply,
    scopeLabel: String,
    isOnline: Boolean,
    canUse: Boolean,
    canRestock: Boolean,
    canEdit: Boolean,
    canDelete: Boolean,
    onUseDefault: () -> Unit,
    onUseCustom: () -> Unit,
    onRestock: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit
) {
    val semantic = MedTheme.colors
    val category = MedicalSupplyPolicy.parseCategory(supply.category)
    val stockStatus = MedicalSupplyPolicy.stockStatus(supply)
    val expiryStatus = MedicalSupplyPolicy.expiryStatus(supply.expiryDate, supply.expiryAlertDaysBefore)
    val daysLeft = MedicalSupplyPolicy.daysUntilExpiry(supply.expiryDate)
    val usesRemaining = MedicalSupplyPolicy.estimateUsesRemaining(supply.stockActual, supply.quantityPerUse)
    val canFitDefaultUse = supply.stockActual >= supply.quantityPerUse - 1e-6
    var menuExpanded by remember { mutableStateOf(false) }

    val borderColor = when {
        expiryStatus == SupplyExpiryStatus.EXPIRED || stockStatus == SupplyStockStatus.OUT_OF_STOCK ->
            semantic.danger.copy(alpha = 0.45f)
        expiryStatus == SupplyExpiryStatus.EXPIRING_SOON || stockStatus == SupplyStockStatus.LOW_STOCK ->
            semantic.warning.copy(alpha = 0.45f)
        else -> semantic.cardBorder
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Encabezado: icono + nombre + menú contextual
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = supplyCategoryIcon(category),
                        contentDescription = stringResource(supplyCategoryLabelRes(category)),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = supply.nombre,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SmallSupplyPill(
                            text = stringResource(supplyCategoryLabelRes(category)),
                            bg = MaterialTheme.colorScheme.secondaryContainer,
                            fg = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        SmallSupplyPill(
                            text = scopeLabel,
                            bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            fg = MaterialTheme.colorScheme.onPrimaryContainer,
                            icon = if (supply.familyId.isBlank()) Icons.Default.Person else Icons.Default.Group
                        )
                    }
                }
                if (canEdit || canDelete || (canUse && supply.stockActual > 0.0)) {
                    Box {
                        IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.sup_options_cd))
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            if (canUse && supply.stockActual > 0.0) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (isOnline) R.string.sup_use_custom else R.string.sup_use_custom_offline)) },
                                    leadingIcon = {
                                        Icon(
                                            if (isOnline) Icons.Default.RemoveCircleOutline else Icons.Default.WifiOff,
                                            contentDescription = null
                                        )
                                    },
                                    enabled = isOnline,
                                    onClick = { menuExpanded = false; onUseCustom() }
                                )
                            }
                            if (canEdit) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sup_edit_card)) },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = { menuExpanded = false; onEdit() }
                                )
                            }
                            if (canDelete) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sup_archive_item), color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { menuExpanded = false; onArchive() }
                                )
                            }
                        }
                    }
                }
            }

            // Bloque de existencias y estados
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = MedicalSupplyPolicy.formatQtyWithUnit(supply.stockActual, supply.inventoryUnit),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (supply.stockActual > 0.0 && supply.quantityPerUse > 0.0) {
                            Text(
                                text = stringResource(R.string.sup_approx_uses_fmt, usesRemaining, MedicalSupplyPolicy.formatUnit("uso", usesRemaining.toDouble())),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        when (stockStatus) {
                            SupplyStockStatus.OUT_OF_STOCK -> SmallSupplyPill(
                                text = stringResource(R.string.sup_status_out),
                                bg = semantic.dangerContainer,
                                fg = semantic.onDangerContainer,
                                icon = Icons.Default.Warning
                            )
                            SupplyStockStatus.LOW_STOCK -> SmallSupplyPill(
                                text = stringResource(R.string.sup_status_low),
                                bg = semantic.warningContainer,
                                fg = semantic.onWarningContainer,
                                icon = Icons.Default.Warning
                            )
                            SupplyStockStatus.SUFFICIENT -> Unit
                        }
                        when (expiryStatus) {
                            SupplyExpiryStatus.EXPIRED -> SmallSupplyPill(
                                text = stringResource(R.string.sup_status_expired),
                                bg = semantic.dangerContainer,
                                fg = semantic.onDangerContainer,
                                icon = Icons.Default.EventBusy
                            )
                            SupplyExpiryStatus.EXPIRING_SOON -> SmallSupplyPill(
                                text = if (daysLeft == 0L) stringResource(R.string.sup_expires_today) else stringResource(R.string.sup_expires_in_days, daysLeft ?: 0L),
                                bg = semantic.warningContainer,
                                fg = semantic.onWarningContainer,
                                icon = Icons.Default.Schedule
                            )
                            else -> Unit
                        }
                    }
                    Text(
                        text = stringResource(
                            R.string.sup_per_use_fmt,
                            MedicalSupplyPolicy.formatQtyWithUnit(supply.quantityPerUse, supply.inventoryUnit),
                            MedicalSupplyPolicy.formatQtyWithUnit(supply.stockMinimo, supply.inventoryUnit)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (supply.expiryDate.isNotBlank() || supply.storageLocation.isNotBlank()) {
                        val extras = buildList {
                            if (supply.expiryDate.isNotBlank()) add(stringResource(R.string.sup_expires_fmt, DateTimeUtils.formatDateDisplay(supply.expiryDate)))
                            if (supply.storageLocation.isNotBlank()) add(supply.storageLocation)
                        }.joinToString(" · ")
                        Text(
                            text = extras,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Botones de acción: Usar (principal) y Reponer
            if (canUse || canRestock) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canUse) {
                        Button(
                            onClick = if (canFitDefaultUse) onUseDefault else onUseCustom,
                            enabled = isOnline && supply.stockActual > 0.0,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            val btnIcon = when {
                                !isOnline && supply.stockActual > 0.0 -> Icons.Default.WifiOff
                                else -> Icons.Default.RemoveCircleOutline
                            }
                            Icon(btnIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            val label = when {
                                supply.stockActual <= 0.0 -> stringResource(R.string.sup_btn_out)
                                !isOnline -> stringResource(R.string.sup_btn_offline)
                                canFitDefaultUse -> stringResource(R.string.sup_btn_use_fmt, MedicalSupplyPolicy.formatQtyWithUnit(supply.quantityPerUse, supply.inventoryUnit))
                                else -> stringResource(R.string.sup_btn_use_remaining)
                            }
                            Text(label, maxLines = 1, softWrap = false)
                        }
                    }
                    if (canRestock) {
                        OutlinedButton(
                            onClick = onRestock,
                            enabled = isOnline,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(if (isOnline) Icons.Default.Add else Icons.Default.WifiOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(if (isOnline) R.string.sup_btn_restock else R.string.sup_btn_offline), maxLines = 1, softWrap = false)
                        }
                    }
                }
                if (!isOnline) {
                    Text(
                        text = stringResource(R.string.sup_offline_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.warning
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallSupplyPill(
    text: String,
    bg: Color,
    fg: Color,
    icon: ImageVector? = null
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(12.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MedicalSupplyFormDialog(
    existingSupply: MedicalSupply?,
    creatableFamilies: List<Family>,
    canCreatePersonal: Boolean,
    defaultFamilyId: String,
    onDismiss: () -> Unit,
    onSave: (MedicalSupply) -> Unit
) {
    val isCreate = existingSupply == null
    var nombre by remember(existingSupply) { mutableStateOf(existingSupply?.nombre.orEmpty()) }
    var descripcion by remember(existingSupply) { mutableStateOf(existingSupply?.descripcion.orEmpty()) }
    var category by remember(existingSupply) {
        mutableStateOf(MedicalSupplyPolicy.parseCategory(existingSupply?.category ?: SupplyCategory.OTRO.name))
    }
    var selectedFamilyId by remember(existingSupply) {
        mutableStateOf(
            when {
                existingSupply != null -> existingSupply.familyId
                defaultFamilyId.isNotBlank() && creatableFamilies.any { it.familyId == defaultFamilyId } -> defaultFamilyId
                canCreatePersonal -> ""
                else -> creatableFamilies.firstOrNull()?.familyId.orEmpty()
            }
        )
    }
    var purchaseUnit by remember(existingSupply) { mutableStateOf(existingSupply?.purchaseUnit ?: "caja") }
    var inventoryUnit by remember(existingSupply) { mutableStateOf(existingSupply?.inventoryUnit ?: "unidad") }
    var unitsPerPurchaseText by remember(existingSupply) {
        mutableStateOf(MedicationFormSpec.formatQuantity(existingSupply?.unitsPerPurchase ?: 1.0))
    }
    var stockActualText by remember(existingSupply) {
        mutableStateOf(MedicationFormSpec.formatQuantity(existingSupply?.stockActual ?: 0.0))
    }
    var stockMinimoText by remember(existingSupply) {
        mutableStateOf(MedicationFormSpec.formatQuantity(existingSupply?.stockMinimo ?: 5.0))
    }
    var quantityPerUseText by remember(existingSupply) {
        mutableStateOf(MedicationFormSpec.formatQuantity(existingSupply?.quantityPerUse ?: 1.0))
    }
    var expiryDate by remember(existingSupply) { mutableStateOf(existingSupply?.expiryDate.orEmpty()) }
    var lotNumber by remember(existingSupply) { mutableStateOf(existingSupply?.lotNumber.orEmpty()) }
    var storageLocation by remember(existingSupply) { mutableStateOf(existingSupply?.storageLocation.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        val initMillis = runCatching {
            if (expiryDate.isNotBlank()) LocalDate.parse(expiryDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            else null
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        expiryDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()
                    }
                    showDatePicker = false
                }) { ActionButtonLabel(stringResource(R.string.action_accept), Icons.Default.Check) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = 720.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(if (isCreate) R.string.sup_form_new_title else R.string.sup_form_edit_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
                HorizontalDivider()

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isCreate && (canCreatePersonal && creatableFamilies.isNotEmpty() || creatableFamilies.size > 1)) {
                        Text(stringResource(R.string.sup_scope_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (canCreatePersonal) {
                                FilterChip(
                                    selected = selectedFamilyId == "",
                                    onClick = { selectedFamilyId = "" },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text(stringResource(R.string.sup_scope_personal), maxLines = 1, softWrap = false) }
                                )
                            }
                            creatableFamilies.forEach { fam ->
                                FilterChip(
                                    selected = selectedFamilyId == fam.familyId,
                                    onClick = { selectedFamilyId = fam.familyId },
                                    leadingIcon = { Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text(fam.name.ifBlank { stringResource(R.string.sup_family_fallback) }, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = nombre,
                        onValueChange = { nombre = it; validationError = null },
                        label = { Text(stringResource(R.string.sup_name_label)) },
                        placeholder = { Text(stringResource(R.string.sup_name_ph)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(stringResource(R.string.sup_category_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SupplyCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(stringResource(supplyCategoryLabelRes(cat)), maxLines = 1, softWrap = false) }
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = purchaseUnit,
                            onValueChange = { purchaseUnit = it },
                            label = { Text(stringResource(R.string.sup_purchase_unit_label)) },
                            placeholder = { Text(stringResource(R.string.sup_purchase_unit_ph)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = inventoryUnit,
                            onValueChange = { inventoryUnit = it },
                            label = { Text(stringResource(R.string.sup_inv_unit_label)) },
                            placeholder = { Text(stringResource(R.string.sup_inv_unit_ph)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MedicalSupplyPolicy.COMMON_INVENTORY_UNITS.forEach { u ->
                            FilterChip(
                                selected = inventoryUnit.equals(u, ignoreCase = true),
                                onClick = { inventoryUnit = u },
                                label = { Text(u, maxLines = 1, softWrap = false) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = unitsPerPurchaseText,
                        onValueChange = { unitsPerPurchaseText = it },
                        label = { Text(stringResource(R.string.sup_units_per_purchase_fmt, purchaseUnit)) },
                        placeholder = { Text(stringResource(R.string.sup_units_per_purchase_ph)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    val convPreview = MedicationFormSpec.parseDecimal(unitsPerPurchaseText) ?: 0.0
                    if (convPreview > 0.0) {
                        Text(
                            text = stringResource(
                                R.string.sup_equiv_fmt,
                                purchaseUnit.ifBlank { stringResource(R.string.sup_purchase_fallback) },
                                MedicalSupplyPolicy.formatQtyWithUnit(convPreview, inventoryUnit)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isCreate) {
                            OutlinedTextField(
                                value = stockActualText,
                                onValueChange = { stockActualText = it },
                                label = { Text(stringResource(R.string.sup_init_stock_fmt, inventoryUnit.ifBlank { "u" })) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = stockMinimoText,
                            onValueChange = { stockMinimoText = it },
                            label = { Text(stringResource(R.string.sup_min_stock_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = quantityPerUseText,
                        onValueChange = { quantityPerUseText = it },
                        label = { Text(stringResource(R.string.sup_qty_per_use_fmt, inventoryUnit.ifBlank { "u" })) },
                        placeholder = { Text(stringResource(R.string.sup_qty_per_use_ph)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    val initStockNum = if (isCreate) (MedicationFormSpec.parseDecimal(stockActualText) ?: 0.0) else existingSupply!!.stockActual
                    val perUseNum = MedicationFormSpec.parseDecimal(quantityPerUseText) ?: 0.0
                    if (initStockNum > 0.0 && perUseNum > 0.0) {
                        val approx = MedicalSupplyPolicy.estimateUsesRemaining(initStockNum, perUseNum)
                        Text(
                            text = stringResource(R.string.sup_yield_fmt, approx, MedicalSupplyPolicy.formatUnit("uso", approx.toDouble())),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = if (expiryDate.isBlank()) stringResource(R.string.sup_no_expiry) else DateTimeUtils.formatDateDisplay(expiryDate),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.sup_expiry_label)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        MedOutlinedButton(
                            text = stringResource(R.string.sup_date_btn),
                            icon = Icons.Default.CalendarMonth,
                            onClick = { showDatePicker = true }
                        )
                        if (expiryDate.isNotBlank()) {
                            IconButton(onClick = { expiryDate = "" }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.sup_clear_date_cd))
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = lotNumber,
                            onValueChange = { lotNumber = it },
                            label = { Text(stringResource(R.string.sup_lot_label)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = storageLocation,
                            onValueChange = { storageLocation = it },
                            label = { Text(stringResource(R.string.sup_location_label)) },
                            placeholder = { Text(stringResource(R.string.sup_location_ph)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = descripcion,
                        onValueChange = { descripcion = it },
                        label = { Text(stringResource(R.string.sup_notes_label)) },
                        maxLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!isCreate) {
                        Text(
                            text = stringResource(R.string.sup_edit_stock_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    validationError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MedTextButton(text = stringResource(R.string.action_cancel), icon = Icons.Default.Close, onClick = onDismiss)
                    MedPrimaryButton(
                        text = stringResource(if (isCreate) R.string.sup_btn_save else R.string.sup_btn_update),
                        icon = Icons.Default.Check,
                        onClick = {
                            val conv = MedicationFormSpec.parseDecimal(unitsPerPurchaseText) ?: -1.0
                            val initStock = if (isCreate) (MedicationFormSpec.parseDecimal(stockActualText) ?: -1.0) else existingSupply!!.stockActual
                            val minStock = MedicationFormSpec.parseDecimal(stockMinimoText) ?: -1.0
                            val perUse = MedicationFormSpec.parseDecimal(quantityPerUseText) ?: -1.0
                            val err = MedicalSupplyPolicy.validateSupplyDraft(
                                nombre = nombre,
                                descripcion = descripcion,
                                category = category,
                                purchaseUnit = purchaseUnit,
                                inventoryUnit = inventoryUnit,
                                unitsPerPurchase = conv,
                                stockActual = initStock,
                                stockMinimo = minStock,
                                quantityPerUse = perUse,
                                expiryDateIso = expiryDate,
                                lotNumber = lotNumber,
                                storageLocation = storageLocation,
                                isCreate = isCreate
                            )
                            if (err != null) {
                                validationError = err
                                return@MedPrimaryButton
                            }
                            val result = (existingSupply ?: MedicalSupply()).copy(
                                familyId = selectedFamilyId,
                                nombre = nombre.trim(),
                                descripcion = descripcion.trim(),
                                category = category.name,
                                purchaseUnit = purchaseUnit.trim(),
                                inventoryUnit = inventoryUnit.trim(),
                                unitsPerPurchase = conv,
                                stockActual = initStock,
                                stockMinimo = minStock,
                                quantityPerUse = perUse,
                                expiryDate = expiryDate.trim(),
                                lotNumber = lotNumber.trim(),
                                storageLocation = storageLocation.trim()
                            )
                            onSave(result)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun UseSupplyCustomQtyDialog(
    supply: MedicalSupply,
    isOnline: Boolean = true,
    onDismiss: () -> Unit,
    onConfirmUse: (quantity: Double, note: String) -> Unit
) {
    val defaultQty = supply.quantityPerUse.coerceAtMost(supply.stockActual).coerceAtLeast(0.0)
    var qtyText by remember(supply.supplyId) { mutableStateOf(MedicationFormSpec.formatQuantity(defaultQty)) }
    var noteText by remember(supply.supplyId) { mutableStateOf("") }
    var errorText by remember(supply.supplyId) { mutableStateOf<String?>(null) }
    val parsedQty = MedicationFormSpec.parseDecimal(qtyText) ?: 0.0
    val remainingPreview = MedicalSupplyPolicy.round2((supply.stockActual - parsedQty).coerceAtLeast(0.0))

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.sup_use_title_fmt, supply.nombre), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!isOnline) {
                    Surface(
                        color = MedTheme.colors.warningContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.WifiOff, contentDescription = null, tint = MedTheme.colors.warning, modifier = Modifier.size(16.dp))
                            Text(
                                text = stringResource(R.string.sup_use_offline_msg),
                                style = MaterialTheme.typography.labelSmall,
                                color = MedTheme.colors.onWarningContainer
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.sup_available_fmt, MedicalSupplyPolicy.formatQtyWithUnit(supply.stockActual, supply.inventoryUnit)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it; errorText = null },
                    label = { Text(stringResource(R.string.sup_qty_unit_fmt, supply.inventoryUnit)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(stringResource(R.string.sup_note_optional)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (parsedQty > 0.0 && parsedQty <= supply.stockActual + 1e-6) {
                    Text(
                        text = stringResource(R.string.sup_remaining_fmt, MedicalSupplyPolicy.formatQtyWithUnit(remainingPreview, supply.inventoryUnit)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            MedPrimaryButton(
                text = stringResource(if (isOnline) R.string.sup_btn_deduct else R.string.sup_btn_offline),
                icon = if (isOnline) Icons.Default.RemoveCircleOutline else Icons.Default.WifiOff,
                enabled = isOnline,
                onClick = {
                    val qty = MedicationFormSpec.parseDecimal(qtyText) ?: -1.0
                    val err = MedicalSupplyPolicy.validateUseQuantity(supply.stockActual, qty, supply.inventoryUnit)
                    if (err != null) {
                        errorText = err
                    } else {
                        onConfirmUse(MedicalSupplyPolicy.round2(qty), noteText.trim())
                    }
                }
            )
        },
        dismissButton = {
            MedTextButton(text = stringResource(R.string.action_cancel), icon = Icons.Default.Close, onClick = onDismiss)
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RestockSupplyDialog(
    supply: MedicalSupply,
    isOnline: Boolean = true,
    onDismiss: () -> Unit,
    onConfirmRestock: (addedInventoryUnits: Double, note: String) -> Unit
) {
    val context = LocalContext.current
    var inPurchaseUnits by remember(supply.supplyId) { mutableStateOf(supply.unitsPerPurchase > 1.0) }
    var amountText by remember(supply.supplyId) { mutableStateOf("1") }
    var noteText by remember(supply.supplyId) { mutableStateOf("") }
    var errorText by remember(supply.supplyId) { mutableStateOf<String?>(null) }

    val parsedAmount = MedicationFormSpec.parseDecimal(amountText) ?: 0.0
    val addedInvUnits = MedicalSupplyPolicy.computeRestockedQuantity(parsedAmount, inPurchaseUnits, supply.unitsPerPurchase)
    val nextStock = MedicalSupplyPolicy.round2(supply.stockActual + addedInvUnits)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.sup_restock_title_fmt, supply.nombre), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!isOnline) {
                    Surface(
                        color = MedTheme.colors.warningContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.WifiOff, contentDescription = null, tint = MedTheme.colors.warning, modifier = Modifier.size(16.dp))
                            Text(
                                text = stringResource(R.string.sup_restock_offline_msg),
                                style = MaterialTheme.typography.labelSmall,
                                color = MedTheme.colors.onWarningContainer
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.sup_current_stock_fmt, MedicalSupplyPolicy.formatQtyWithUnit(supply.stockActual, supply.inventoryUnit)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (supply.unitsPerPurchase > 1.0) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = inPurchaseUnits,
                            onClick = { inPurchaseUnits = true },
                            label = { Text("${supply.purchaseUnit} (×${StockMovementPolicy.formatNumber(supply.unitsPerPurchase)})", maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = !inPurchaseUnits,
                            onClick = { inPurchaseUnits = false },
                            label = { Text(supply.inventoryUnit, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorText = null },
                    label = { Text(stringResource(R.string.sup_qty_unit_fmt, if (inPurchaseUnits) supply.purchaseUnit else supply.inventoryUnit)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(stringResource(R.string.sup_note_optional)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (addedInvUnits > 0.0) {
                    Text(
                        text = stringResource(
                            R.string.sup_total_preview_fmt,
                            MedicalSupplyPolicy.formatQtyWithUnit(addedInvUnits, supply.inventoryUnit),
                            MedicalSupplyPolicy.formatQtyWithUnit(nextStock, supply.inventoryUnit)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MedTheme.colors.success,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            MedPrimaryButton(
                text = stringResource(if (isOnline) R.string.sup_btn_add_stock else R.string.sup_btn_offline),
                icon = if (isOnline) Icons.Default.Add else Icons.Default.WifiOff,
                enabled = isOnline,
                onClick = {
                    val amt = MedicationFormSpec.parseDecimal(amountText) ?: -1.0
                    val inv = MedicalSupplyPolicy.computeRestockedQuantity(amt, inPurchaseUnits, supply.unitsPerPurchase)
                    if (inv <= 0.0) {
                        errorText = context.getString(R.string.sup_invalid_qty_err)
                    } else {
                        onConfirmRestock(inv, noteText.trim())
                    }
                }
            )
        },
        dismissButton = {
            MedTextButton(text = stringResource(R.string.action_cancel), icon = Icons.Default.Close, onClick = onDismiss)
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmUndoSupplyUseDialog(
    movement: StockMovement,
    undoAvailability: SupplyUndoAvailability,
    isBusy: Boolean = false,
    onConfirmUndo: () -> Unit,
    onDismiss: () -> Unit
) {
    var submitted by remember(movement.movementId) { mutableStateOf(false) }
    val canConfirm = undoAvailability.enabled && !isBusy && !submitted
    val qtyLabel = MedicalSupplyPolicy.formatQtyWithUnit(
        movement.cantidadModificada,
        movement.unit.ifBlank { "unidad" }
    )
    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
            tonalElevation = 4.dp,
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MedTheme.colors.warningContainer,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = null,
                            tint = MedTheme.colors.warning,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.sup_undo_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.sup_undo_msg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = movement.medicationName.ifBlank { stringResource(R.string.sup_supply_fallback) },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.sup_undo_restore_fmt, qtyLabel),
                            style = MaterialTheme.typography.bodySmall,
                            color = MedTheme.colors.success,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.sup_undo_recorded_fmt, StockMovementPolicy.formatDateTimeLabel(movement)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!undoAvailability.enabled && !undoAvailability.reason.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MedTheme.colors.warningContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (undoAvailability.shortReason == "Sin conexión") Icons.Default.WifiOff else Icons.Default.Warning,
                                contentDescription = null,
                                tint = MedTheme.colors.warning,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = undoAvailability.reason,
                                style = MaterialTheme.typography.labelSmall,
                                color = MedTheme.colors.onWarningContainer
                            )
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.action_cancel), maxLines = 1, softWrap = false)
                    }
                    Button(
                        enabled = canConfirm,
                        onClick = {
                            if (canConfirm) {
                                submitted = true
                                onConfirmUndo()
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isBusy || submitted) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.sup_undo_confirm_btn), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
