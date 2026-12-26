package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.InventoryMedicationOption
import com.feliz.medfamilia.data.model.InventoryStockStatus
import com.feliz.medfamilia.data.model.ShoppingItemCategory
import com.feliz.medfamilia.data.model.ShoppingListItem
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.MedicationTypeIcon
import com.feliz.medfamilia.ui.components.help.ContextualHelpHeaderRow
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.MedicationCatalog
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.ShoppingListValidator
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

private fun formatQty(v: Double): String = if (abs(v - round(v)) < 0.0001) round(v).toLong().toString() else String.format(Locale.US, "%.3f", v).trimEnd('0').trimEnd('.')
private fun trimStock(v: Double): String = formatQty(v)
private fun formatShoppingMoney(v: Double): String = String.format(Locale.US, "RD$%.2f", v)

@StringRes
internal fun inventoryStockStatusLabelRes(status: InventoryStockStatus): Int = when (status) {
    InventoryStockStatus.OUT_OF_STOCK -> R.string.inv_stock_out
    InventoryStockStatus.LOW_STOCK -> R.string.inv_stock_low
    InventoryStockStatus.SUFFICIENT -> R.string.inv_stock_sufficient
}

@StringRes
private fun shoppingFilterChipLabelRes(canonical: String): Int = when (canonical) {
    "Medicamentos" -> R.string.shop_filter_meds
    "Productos" -> R.string.shop_filter_products
    "Pendientes" -> R.string.shop_filter_pending
    "Comprados" -> R.string.shop_filter_purchased
    "Stock bajo" -> R.string.shop_filter_low_stock
    else -> R.string.shop_filter_all
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShoppingListScreen(
    patientId: String,
    onOpenDrawer: () -> Unit,
    onOpenHistory: () -> Unit = {}
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()

    var items by remember { mutableStateOf<List<ShoppingListItem>>(emptyList()) }
    var inventoryOptions by remember { mutableStateOf<List<InventoryMedicationOption>>(emptyList()) }
    var familyId by remember { mutableStateOf("") }
    var userName by remember { mutableStateOf("") }
    var permsMap by remember { mutableStateOf<Map<String, EffectiveFamilyPermissionContext>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    fun hasShopPerm(fid: String, check: (FamilyPermissions) -> Boolean): Boolean {
        if (fid.isBlank()) return true
        val ctx = permsMap[fid] ?: return false
        if (ctx.isPrimaryAdmin) return true
        return !ctx.isSuspended && check(ctx.permissions)
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("Todos") }
    var sortAlphabetically by remember { mutableStateOf(true) }

    var showFormDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ShoppingListItem?>(null) }
    var itemToDelete by remember { mutableStateOf<ShoppingListItem?>(null) }
    var itemToConfirmReceipt by remember { mutableStateOf<ShoppingListItem?>(null) }
    var pendingExportFormat by remember { mutableStateOf<com.feliz.medfamilia.util.PendingShoppingExportFormat?>(null) }
    var pendingExportResult by remember { mutableStateOf<com.feliz.medfamilia.util.PendingShoppingExportResult?>(null) }
    var pendingExportNotice by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun loadAll() {
        scope.launch {
            isLoading = true
            loadError = null
            try {
                val fid = repository.getUserFamilyId()
                familyId = fid
                permsMap = repository.getAllMyFamilyPermissions()
                val uid = repository.getCurrentUserId()
                if (uid != null) {
                    userName = repository.getUser(uid)?.nombre.orEmpty()
                }
                repository.getShoppingListDetailed(fid)
                    .onSuccess { list ->
                        items = list
                    }
                    .onFailure { err ->
                        loadError = err.message ?: context.getString(R.string.shop_load_error)
                    }
                inventoryOptions = repository.getInventoryMedicationOptions(patientId, fid)
            } catch (e: Exception) {
                loadError = e.message ?: context.getString(R.string.shop_load_error_generic)
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) { loadAll() }

    val canViewActiveFamilyShop = hasShopPerm(familyId) { p -> p.shopView || p.shopViewHistory }
    DisposableEffect(familyId, canViewActiveFamilyShop) {
        val reg = repository.listenShoppingList(
            familyId = familyId,
            canViewFamilyShop = canViewActiveFamilyShop,
            onUpdate = { syncedItems ->
                items = syncedItems
                loadError = null
                isLoading = false
            },
            onError = { err ->
                loadError = err.message ?: context.getString(R.string.shop_sync_error)
                isLoading = false
            }
        )
        onDispose { reg.remove() }
    }

    if (showFormDialog || editingItem != null) {
        ShoppingItemFormDialog(
            initial = editingItem,
            familyId = familyId,
            existingItems = items,
            inventoryOptions = inventoryOptions,
            onDismiss = {
                showFormDialog = false
                editingItem = null
            },
            onSave = { item ->
                scope.launch {
                    val res = repository.saveShoppingListItem(item)
                    if (res.isSuccess) {
                        Toast.makeText(context, context.getString(R.string.shop_saved_toast), Toast.LENGTH_SHORT).show()
                        showFormDialog = false
                        editingItem = null
                        loadAll()
                    } else {
                        Toast.makeText(
                            context,
                            res.exceptionOrNull()?.message ?: context.getString(R.string.shop_save_error),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    if (itemToDelete != null) {
        val target = itemToDelete!!
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.shop_del_title),
            itemDescription = target.nombre,
            message = stringResource(R.string.shop_del_msg),
            consequences = stringResource(R.string.shop_del_cons),
            confirmLabel = stringResource(R.string.action_confirm_upper),
            onConfirm = {
                SoundManager.playClick(context)
                scope.launch {
                    val res = repository.deleteShoppingListItem(target.itemId)
                    itemToDelete = null
                    if (res.isFailure) {
                        Toast.makeText(
                            context,
                            res.exceptionOrNull()?.message ?: context.getString(R.string.shop_del_no_perm),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    loadAll()
                }
            },
            onDismiss = { itemToDelete = null }
        )
    }

    if (itemToConfirmReceipt != null) {
        val target = itemToConfirmReceipt!!
        val hasLinkedStock = target.linkedMedicationId.isNotBlank()
        AlertDialog(
            onDismissRequest = { itemToConfirmReceipt = null },
            shape = RoundedCornerShape(20.dp),
            title = {
                ContextualHelpHeaderRow(
                    title = stringResource(R.string.shop_confirm_receipt_title),
                    topic = HelpTopic.SHOPPING_LIST
                )
            },
            text = {
                Text(
                    if (hasLinkedStock) {
                        stringResource(R.string.shop_confirm_receipt_linked, target.cantidad.toString(), target.nombre)
                    } else {
                        stringResource(R.string.shop_confirm_receipt_plain, target.nombre, target.cantidad.toString())
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val res = repository.confirmShoppingItemReceived(target, userName, null)
                        itemToConfirmReceipt = null
                        if (res.isSuccess) {
                            SoundManager.playStockRepuesto(context)
                            Toast.makeText(
                                context,
                                context.getString(if (hasLinkedStock) R.string.shop_receipt_ok_stock else R.string.shop_receipt_ok_buy),
                                Toast.LENGTH_SHORT
                            ).show()
                            loadAll()
                        } else {
                            Toast.makeText(
                                context,
                                res.exceptionOrNull()?.message ?: context.getString(R.string.shop_confirm_failed),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }) { ActionButtonLabel(stringResource(R.string.action_confirm_upper), Icons.Default.Check) }
            },
            dismissButton = {
                TextButton(onClick = { itemToConfirmReceipt = null }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
            }
        )
    }

    val inventoryById = remember(inventoryOptions) {
        inventoryOptions.associateBy { it.medicationId }
    }

    val filteredItems = remember(items, searchQuery, selectedFilter, sortAlphabetically, inventoryById) {
        val q = searchQuery.trim()
        val base = items.filter { item ->
            val matchesQuery = q.isEmpty() ||
                item.nombre.contains(q, ignoreCase = true) ||
                item.marcaComercial.contains(q, ignoreCase = true) ||
                item.presentacion.contains(q, ignoreCase = true) ||
                item.descripcion.contains(q, ignoreCase = true)
            val linkedOpt = inventoryById[item.linkedMedicationId]
            val matchesFilter = when (selectedFilter) {
                "Medicamentos" -> item.isMedicationItem
                "Productos" -> !item.isMedicationItem
                "Pendientes" -> !item.comprado
                "Comprados", "Recibidos" -> item.comprado
                "Stock bajo" -> linkedOpt != null && linkedOpt.stockStatus != InventoryStockStatus.SUFFICIENT
                else -> true
            }
            matchesQuery && matchesFilter
        }
        if (sortAlphabetically) {
            base.sortedWith(compareBy<ShoppingListItem> { it.comprado }.thenBy { it.nombre.lowercase() })
        } else {
            base.sortedWith(compareBy<ShoppingListItem> { it.comprado }.thenByDescending { it.updatedAt })
        }
    }

    val pendingItems = items.filter { !it.comprado }
    val authorizedItemsForExport = remember(items, permsMap) {
        items.filter { hasShopPerm(it.familyId) { p -> p.shopView } }
    }
    val pendingMedicationEntries = remember(authorizedItemsForExport, sortAlphabetically) {
        com.feliz.medfamilia.util.PendingShoppingExportEngine.extractPendingMedications(
            items = authorizedItemsForExport,
            sortAlphabetically = sortAlphabetically
        )
    }
    val purchasedCount = items.count { it.comprado }
    val pendingMedsCount = pendingItems.count { it.isMedicationItem }
    val pendingGeneralCount = pendingItems.size - pendingMedsCount
    val estimatedTotal = ShoppingListValidator.calculateEstimatedTotal(pendingItems)
    val itemsWithPrice = pendingItems.count { it.precioUnitario != null }
    val lowStockSuggestions = remember(inventoryOptions, items) {
        val alreadyInListIds = items.filter { !it.comprado }.map { it.linkedMedicationId }.toSet()
        inventoryOptions.filter {
            it.stockStatus != InventoryStockStatus.SUFFICIENT && it.medicationId !in alreadyInListIds
        }
    }

    pendingExportResult?.let { res ->
        AlertDialog(
            onDismissRequest = { pendingExportResult = null },
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(MedIcons.CheckCircle, contentDescription = null, tint = MedTheme.colors.success)
                    Text(stringResource(R.string.shop_export_done_title), fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.shop_export_done_body),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(stringResource(R.string.shop_export_done_file, res.fileName), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.shop_export_done_format, res.formatLabel), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.shop_export_done_count, res.exportedCount), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        com.feliz.medfamilia.util.PendingShoppingExportEngine.shareExportedFile(context, res)
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    ActionButtonLabel(stringResource(R.string.shop_share_file_btn), MedIcons.Share)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingExportResult = null }) {
                    ActionButtonLabel(stringResource(R.string.action_close), MedIcons.Close)
                }
            }
        )
    }

    pendingExportNotice?.let { (title, message) ->
        AlertDialog(
            onDismissRequest = { pendingExportNotice = null },
            shape = RoundedCornerShape(20.dp),
            icon = { Icon(MedIcons.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(title, fontWeight = FontWeight.Bold) },
            text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { pendingExportNotice = null }) {
                    ActionButtonLabel(stringResource(R.string.action_understood), MedIcons.Confirm)
                }
            }
        )
    }

    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.shop_title), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onOpenDrawer() }) {
                            Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.shop_menu_cd))
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            SoundManager.playClick(context)
                            sortAlphabetically = !sortAlphabetically
                        }) {
                            Icon(Icons.Default.SortByAlpha, contentDescription = stringResource(R.string.shop_sort_alpha_cd))
                        }
                        ContextualHelpIcon(topic = HelpTopic.SHOPPING_LIST)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            floatingActionButton = {
                val canAddShopping = hasShopPerm(familyId) { p -> p.shopAddItem || p.shopCreateList }
                if (canAddShopping) {
                    FloatingActionButton(onClick = {
                        SoundManager.playClick(context)
                        showFormDialog = true
                    }) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.shop_add_cd))
                    }
                }
            }
        ) { padding ->
            val canViewActiveFamilyList = hasShopPerm(familyId) { p -> p.shopView }
            val canViewShoppingHistory = hasShopPerm(familyId) { p -> p.shopViewHistory || p.shopView }
            val visibleItems = filteredItems.filter { hasShopPerm(it.familyId) { p -> p.shopView } }
            val canAddLowStock = hasShopPerm(familyId) { p -> p.shopAddItem || p.shopCreateList }
            val fontScale = LocalDensity.current.fontScale
            val searchFieldShape = RoundedCornerShape(12.dp)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (familyId.isNotBlank() && !canViewActiveFamilyList) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.shop_no_view_perm),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                // Resumen compacto de compra
                val isDark = MedTheme.isDark
                val summaryCardBg = lerp(
                    MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.primaryContainer,
                    if (isDark) 0.34f else 0.45f
                )
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = summaryCardBg,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val stackTotal = maxWidth < 250.dp || fontScale >= 1.35f
                            if (stackTotal) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.shop_estimated_total),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = formatShoppingMoney(estimatedTotal),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.shop_estimated_total),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatShoppingMoney(estimatedTotal),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.shop_badge_pending),
                                count = pendingItems.size,
                                tone = CounterBadgeTone.WARNING,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelSmall,
                                textColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LabelWithCounterBadge(
                                label = stringResource(R.string.shop_badge_meds_short),
                                count = pendingMedsCount,
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelSmall,
                                textColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LabelWithCounterBadge(
                                label = stringResource(R.string.shop_badge_prod_short),
                                count = pendingGeneralCount,
                                tone = CounterBadgeTone.NEUTRAL,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelSmall,
                                textColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LabelWithCounterBadge(
                                label = stringResource(R.string.shop_badge_purchased),
                                count = purchasedCount,
                                tone = CounterBadgeTone.CHAT,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelSmall,
                                textColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LabelWithCounterBadge(
                                label = stringResource(R.string.shop_badge_with_price),
                                count = itemsWithPrice,
                                tone = CounterBadgeTone.TEAL,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelSmall,
                                textColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(color = MedTheme.colors.subtleDivider)

                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val stackHeader = maxWidth < 290.dp || fontScale >= 1.25f
                                    if (stackHeader || !canViewShoppingHistory) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            LabelWithCounterBadge(
                                                label = stringResource(R.string.shop_pending_meds_label),
                                                count = pendingMedicationEntries.size,
                                                tone = CounterBadgeTone.PRIMARY,
                                                size = CounterBadgeSize.COMPACT,
                                                showZero = true,
                                                fillTextWeight = true,
                                                textStyle = MaterialTheme.typography.labelLarge,
                                                textColor = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            if (canViewShoppingHistory) {
                                                TextButton(
                                                    onClick = {
                                                        SoundManager.playClick(context)
                                                        onOpenHistory()
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                    modifier = Modifier.heightIn(min = 32.dp)
                                                ) {
                                                    ActionButtonLabel(
                                                        text = stringResource(R.string.shist_title),
                                                        icon = MedIcons.History,
                                                        iconSize = 15.dp,
                                                        spacing = 4.dp,
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            LabelWithCounterBadge(
                                                label = stringResource(R.string.shop_pending_meds_label),
                                                count = pendingMedicationEntries.size,
                                                tone = CounterBadgeTone.PRIMARY,
                                                size = CounterBadgeSize.COMPACT,
                                                showZero = true,
                                                fillTextWeight = true,
                                                textStyle = MaterialTheme.typography.labelLarge,
                                                textColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 6.dp)
                                            )
                                            TextButton(
                                                onClick = {
                                                    SoundManager.playClick(context)
                                                    onOpenHistory()
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier.heightIn(min = 30.dp)
                                            ) {
                                                ActionButtonLabel(
                                                    text = stringResource(R.string.shop_history_short),
                                                    icon = MedIcons.History,
                                                    iconSize = 15.dp,
                                                    spacing = 4.dp,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                        }
                                    }
                                }

                                val onSharePendingClick: () -> Unit = {
                                    SoundManager.playClick(context)
                                    if (pendingMedicationEntries.isEmpty()) {
                                        pendingExportNotice = context.getString(R.string.shop_no_pending_title) to
                                            context.getString(R.string.shop_no_pending_share)
                                    } else {
                                        com.feliz.medfamilia.util.PendingShoppingExportEngine
                                            .sharePendingTextMessage(context, pendingMedicationEntries)
                                            .onFailure { err ->
                                                pendingExportNotice = context.getString(R.string.shop_share_err_title) to
                                                    (err.message ?: context.getString(R.string.shop_share_err_body))
                                            }
                                    }
                                }
                                val onExportTxtClick: () -> Unit = {
                                    SoundManager.playClick(context)
                                    if (pendingMedicationEntries.isEmpty()) {
                                        pendingExportNotice = context.getString(R.string.shop_no_pending_title) to
                                            context.getString(R.string.shop_no_pending_txt)
                                    } else {
                                        scope.launch {
                                            pendingExportFormat = com.feliz.medfamilia.util.PendingShoppingExportFormat.TXT
                                            val res = com.feliz.medfamilia.util.PendingShoppingExportEngine.exportAndSave(
                                                context = context,
                                                entries = pendingMedicationEntries,
                                                format = com.feliz.medfamilia.util.PendingShoppingExportFormat.TXT
                                            )
                                            pendingExportFormat = null
                                            res.onSuccess { pendingExportResult = it }
                                                .onFailure { err ->
                                                    pendingExportNotice = context.getString(R.string.shop_err_txt_title) to
                                                        (err.message ?: context.getString(R.string.shop_err_txt_body))
                                                }
                                        }
                                    }
                                }
                                val onExportPdfClick: () -> Unit = {
                                    SoundManager.playClick(context)
                                    if (pendingMedicationEntries.isEmpty()) {
                                        pendingExportNotice = context.getString(R.string.shop_no_pending_title) to
                                            context.getString(R.string.shop_no_pending_pdf)
                                    } else {
                                        scope.launch {
                                            pendingExportFormat = com.feliz.medfamilia.util.PendingShoppingExportFormat.PDF
                                            val res = com.feliz.medfamilia.util.PendingShoppingExportEngine.exportAndSave(
                                                context = context,
                                                entries = pendingMedicationEntries,
                                                format = com.feliz.medfamilia.util.PendingShoppingExportFormat.PDF
                                            )
                                            pendingExportFormat = null
                                            res.onSuccess { pendingExportResult = it }
                                                .onFailure { err ->
                                                    pendingExportNotice = context.getString(R.string.shop_err_pdf_title) to
                                                        (err.message ?: context.getString(R.string.shop_err_pdf_body))
                                                }
                                        }
                                    }
                                }

                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val singleActionRow = maxWidth >= 260.dp && fontScale < 1.3f
                                    if (singleActionRow) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Button(
                                                onClick = onSharePendingClick,
                                                enabled = pendingExportFormat == null,
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .weight(1.35f)
                                                    .heightIn(min = 36.dp)
                                            ) {
                                                ActionButtonLabel(
                                                    text = stringResource(R.string.shop_share_btn),
                                                    icon = MedIcons.Share,
                                                    iconSize = 15.dp,
                                                    spacing = 5.dp,
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = onExportTxtClick,
                                                enabled = pendingExportFormat == null,
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .weight(0.85f)
                                                    .heightIn(min = 36.dp)
                                            ) {
                                                if (pendingExportFormat == com.feliz.medfamilia.util.PendingShoppingExportFormat.TXT) {
                                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("TXT...", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge)
                                                } else {
                                                    ActionButtonLabel(
                                                        text = "TXT",
                                                        icon = MedIcons.Document,
                                                        iconSize = 15.dp,
                                                        spacing = 4.dp,
                                                        style = MaterialTheme.typography.labelLarge
                                                    )
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = onExportPdfClick,
                                                enabled = pendingExportFormat == null,
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .weight(0.85f)
                                                    .heightIn(min = 36.dp)
                                            ) {
                                                if (pendingExportFormat == com.feliz.medfamilia.util.PendingShoppingExportFormat.PDF) {
                                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("PDF...", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge)
                                                } else {
                                                    ActionButtonLabel(
                                                        text = "PDF",
                                                        icon = MedIcons.Download,
                                                        iconSize = 15.dp,
                                                        spacing = 4.dp,
                                                        style = MaterialTheme.typography.labelLarge
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Button(
                                                onClick = onSharePendingClick,
                                                enabled = pendingExportFormat == null,
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier.heightIn(min = 36.dp)
                                            ) {
                                                ActionButtonLabel(stringResource(R.string.shop_share_btn), MedIcons.Share, iconSize = 15.dp, spacing = 5.dp)
                                            }
                                            OutlinedButton(
                                                onClick = onExportTxtClick,
                                                enabled = pendingExportFormat == null,
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier.heightIn(min = 36.dp)
                                            ) {
                                                if (pendingExportFormat == com.feliz.medfamilia.util.PendingShoppingExportFormat.TXT) {
                                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("TXT...", maxLines = 1, softWrap = false)
                                                } else {
                                                    ActionButtonLabel("TXT", MedIcons.Document, iconSize = 15.dp, spacing = 4.dp)
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = onExportPdfClick,
                                                enabled = pendingExportFormat == null,
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier.heightIn(min = 36.dp)
                                            ) {
                                                if (pendingExportFormat == com.feliz.medfamilia.util.PendingShoppingExportFormat.PDF) {
                                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("PDF...", maxLines = 1, softWrap = false)
                                                } else {
                                                    ActionButtonLabel("PDF", MedIcons.Download, iconSize = 15.dp, spacing = 4.dp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Sugerencias de reposición por stock bajo o agotado
                if (lowStockSuggestions.isNotEmpty() && canAddLowStock) {
                    val suggestionsShown = lowStockSuggestions.take(3)
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        ),
                        border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.shop_restock_suggestions),
                                count = lowStockSuggestions.size,
                                tone = CounterBadgeTone.WARNING,
                                size = CounterBadgeSize.STANDARD,
                                textStyle = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                fillTextWeight = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            suggestionsShown.forEachIndexed { index, opt ->
                                if (index > 0) {
                                    HorizontalDivider(color = MedTheme.colors.subtleDivider)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = opt.nombre,
                                            fontWeight = FontWeight.Medium,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                            itemVerticalAlignment = Alignment.CenterVertically
                                        ) {
                                            LabelWithCounterBadge(
                                                label = stringResource(R.string.shop_avail_fmt, stringResource(inventoryStockStatusLabelRes(opt.stockStatus))),
                                                count = opt.stockActual.toInt(),
                                                tone = if (opt.stockStatus == InventoryStockStatus.OUT_OF_STOCK) CounterBadgeTone.ALERT else CounterBadgeTone.WARNING,
                                                size = CounterBadgeSize.COMPACT,
                                                showZero = true,
                                                textStyle = MaterialTheme.typography.labelSmall,
                                                textColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = stringResource(R.string.shop_suggested_plus, opt.suggestedPurchaseQuantity.toString()),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    TextButton(onClick = {
                                        SoundManager.playClick(context)
                                        scope.launch {
                                            val targetFid = com.feliz.medfamilia.util.ShoppingScopePolicy.resolveTargetFamilyIdForNewItem(
                                                isEditing = false,
                                                initialFamilyId = "",
                                                defaultFamilyId = familyId,
                                                linkedMedFamilyId = opt.familyId,
                                                hasLinkedMedication = true
                                            )
                                            val res = repository.addInventoryItemToShoppingList(
                                                option = opt,
                                                familyId = targetFid
                                            )
                                            if (res.isSuccess) {
                                                Toast.makeText(context, context.getString(R.string.shop_added_toast), Toast.LENGTH_SHORT).show()
                                                loadAll()
                                            } else {
                                                Toast.makeText(
                                                    context,
                                                    res.exceptionOrNull()?.message ?: context.getString(R.string.shop_add_no_perm),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    }) { ActionButtonLabel(stringResource(R.string.shop_add_short), Icons.Default.Add, iconSize = 15.dp, spacing = 4.dp) }
                                }
                            }
                        }
                    }
                }

                // Buscador compacto y filtros
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.shop_search_ph),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.action_clear_search),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        textStyle = MaterialTheme.typography.bodyMedium,
                        singleLine = true,
                        maxLines = 1,
                        shape = searchFieldShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MedTheme.colors.inputBackground,
                            unfocusedContainerColor = MedTheme.colors.inputBackground
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { base ->
                                if (fontScale <= 1.2f) base.heightIn(min = 48.dp, max = 56.dp)
                                else base.heightIn(min = 52.dp)
                            }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Todos", "Medicamentos", "Productos", "Pendientes", "Comprados", "Stock bajo").forEach { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = {
                                    Text(
                                        text = stringResource(shoppingFilterChipLabelRes(filter)),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }

                if (loadError != null && visibleItems.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                            Text(
                                text = loadError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { loadAll() }) {
                                ActionButtonLabel(stringResource(R.string.action_retry), Icons.Default.Refresh, iconSize = 14.dp, spacing = 4.dp)
                            }
                        }
                    }
                }

                if (isLoading) {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (loadError != null && visibleItems.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.error)
                            Text(stringResource(R.string.shop_error_card_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                            Text(
                                text = loadError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            TextButton(onClick = { loadAll() }) {
                                ActionButtonLabel(stringResource(R.string.action_retry), Icons.Default.Refresh, iconSize = 16.dp)
                            }
                        }
                    }
                } else if (visibleItems.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.ShoppingCart, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.shop_empty_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = stringResource(R.string.shop_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    visibleItems.forEach { item ->
                        val linkedInv = inventoryById[item.linkedMedicationId]
                        val subtotal = ShoppingListValidator.calculateSubtotal(item.cantidad, item.precioUnitario)
                        val isMed = item.isMedicationItem

                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (item.comprado) {
                                    MedTheme.colors.surfaceElevated
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Encabezado: icono, nombre del producto y etiquetas de tipo y estado
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isMed) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (isMed) {
                                                MedicationTypeIcon(tipo = item.medicationTipo, size = 26.dp)
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.ShoppingBag,
                                                    contentDescription = stringResource(R.string.shop_type_prod_cd),
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = item.nombre,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            textDecoration = if (item.comprado) TextDecoration.LineThrough else TextDecoration.None
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (isMed) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                }
                                            ) {
                                                Text(
                                                    text = stringResource(if (isMed) R.string.shop_type_med else R.string.shop_type_prod),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    color = if (isMed) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    },
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = when {
                                                    item.stockConfirmado -> MedTheme.colors.successContainer
                                                    item.comprado -> MaterialTheme.colorScheme.tertiaryContainer
                                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                                }
                                            ) {
                                                Text(
                                                    text = stringResource(
                                                        when {
                                                            item.stockConfirmado -> R.string.shop_status_in_stock
                                                            item.comprado -> R.string.shop_status_purchased
                                                            else -> R.string.shop_status_pending
                                                        }
                                                    ),
                                                    color = when {
                                                        item.stockConfirmado -> MedTheme.colors.onSuccessContainer
                                                        item.comprado -> MaterialTheme.colorScheme.onTertiaryContainer
                                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        if (item.marcaComercial.isNotBlank()) {
                                            Text(
                                                text = stringResource(R.string.shop_brand_fmt, item.marcaComercial),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Presentación
                                val presentationDisplay = item.presentacion.ifBlank {
                                    if (isMed && item.medicationTipo.isNotBlank()) {
                                        "${item.medicationTipo.replace('_', ' ')} • ${item.purchaseUnit}"
                                    } else ""
                                }
                                if (presentationDisplay.isNotBlank()) {
                                    Text(
                                        text = stringResource(R.string.shop_presentation_fmt, presentationDisplay),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Cantidad, precio unitario y subtotal claramente separados
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val qtyLabel = "${formatQty(item.cantidad)} ${item.purchaseUnit}"
                                        if (item.precioUnitario != null && subtotal != null) {
                                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                                val stackMetrics = maxWidth < 245.dp || fontScale >= 1.25f
                                                if (stackMetrics) {
                                                    Column(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                            Text(
                                                                text = stringResource(R.string.shop_qty_label),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            Text(
                                                                text = qtyLabel,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                            Text(
                                                                text = stringResource(R.string.shop_unit_price_label),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            Text(
                                                                text = formatShoppingMoney(item.precioUnitario),
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                fontWeight = FontWeight.Medium,
                                                                maxLines = 1,
                                                                softWrap = false
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                        verticalAlignment = Alignment.Top
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.weight(1f),
                                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                                        ) {
                                                            Text(
                                                                text = stringResource(R.string.shop_qty_label),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            Text(
                                                                text = qtyLabel,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Column(
                                                            horizontalAlignment = Alignment.End,
                                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                                        ) {
                                                            Text(
                                                                text = stringResource(R.string.shop_unit_price_label),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            Text(
                                                                text = formatShoppingMoney(item.precioUnitario),
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                fontWeight = FontWeight.Medium,
                                                                maxLines = 1,
                                                                softWrap = false
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            HorizontalDivider(color = MedTheme.colors.subtleDivider)
                                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                                val stackSubtotal = maxWidth < 230.dp || fontScale >= 1.25f
                                                if (stackSubtotal) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                        Text(
                                                            text = stringResource(R.string.shop_subtotal_est),
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        Text(
                                                            text = formatShoppingMoney(subtotal),
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                } else {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.shop_subtotal_est),
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Text(
                                                            text = formatShoppingMoney(subtotal),
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                                val stackNoPrice = maxWidth < 250.dp || fontScale >= 1.25f
                                                if (stackNoPrice) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                            Text(
                                                                text = stringResource(R.string.shop_qty_label),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            Text(
                                                                text = qtyLabel,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Text(
                                                            text = stringResource(R.string.shop_no_price_recorded),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                } else {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.weight(1f),
                                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                                        ) {
                                                            Text(
                                                                text = stringResource(R.string.shop_qty_label),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            Text(
                                                                text = qtyLabel,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Text(
                                                            text = stringResource(R.string.shop_no_price_recorded),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Estado de inventario
                                if (linkedInv != null) {
                                    val (invBg, invFg, invIcon) = when (linkedInv.stockStatus) {
                                        InventoryStockStatus.OUT_OF_STOCK -> Triple(
                                            MedTheme.colors.dangerContainer,
                                            MedTheme.colors.onDangerContainer,
                                            Icons.Default.ErrorOutline
                                        )
                                        InventoryStockStatus.LOW_STOCK -> Triple(
                                            MedTheme.colors.warningContainer,
                                            MedTheme.colors.onWarningContainer,
                                            Icons.Default.WarningAmber
                                        )
                                        InventoryStockStatus.SUFFICIENT -> Triple(
                                            MedTheme.colors.successContainer,
                                            MedTheme.colors.onSuccessContainer,
                                            Icons.Default.Inventory2
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = invBg,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = invIcon,
                                                contentDescription = null,
                                                tint = invFg,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = stringResource(
                                                    R.string.shop_inv_status_line,
                                                    stringResource(inventoryStockStatusLabelRes(linkedInv.stockStatus)),
                                                    trimStock(linkedInv.stockActual),
                                                    linkedInv.inventoryUnit
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = invFg,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                if (item.descripcion.isNotBlank()) {
                                    Text(
                                        text = stringResource(R.string.shop_notes_fmt, item.descripcion),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // Acciones en sección independiente
                                val canConfirmReceipt = hasShopPerm(item.familyId) { p -> p.shopMarkPurchased }
                                val canEditItem = hasShopPerm(item.familyId) { p -> p.shopEditItem || p.shopEditQuantities }
                                val canDeleteItem = hasShopPerm(item.familyId) { p -> p.shopDeleteItem || p.shopDeleteList }
                                val showTogglePurchased = !item.stockConfirmado && canConfirmReceipt
                                val showReceiveStock = !item.stockConfirmado && canConfirmReceipt && item.linkedMedicationId.isNotBlank()
                                val showEdit = !item.stockConfirmado && canEditItem
                                val showDelete = canDeleteItem

                                if (showTogglePurchased || showReceiveStock || showEdit || showDelete) {
                                    HorizontalDivider(color = MedTheme.colors.subtleDivider)
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (showTogglePurchased || showReceiveStock) {
                                            val onTogglePurchased: () -> Unit = {
                                                SoundManager.playClick(context)
                                                scope.launch {
                                                    val res = repository.toggleShoppingItemPurchased(item, !item.comprado)
                                                    if (res.isFailure) {
                                                        Toast.makeText(
                                                            context,
                                                            res.exceptionOrNull()?.message ?: context.getString(R.string.shop_status_update_err),
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    } else {
                                                        loadAll()
                                                    }
                                                }
                                            }
                                            val toggleLabel = stringResource(if (item.comprado) R.string.shop_mark_pending else R.string.shop_mark_purchased)
                                            val toggleIcon = if (item.comprado) MedIcons.Undo else MedIcons.CheckCircle

                                            if (showTogglePurchased && showReceiveStock) {
                                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                                    val stackPrimary = maxWidth < 360.dp || fontScale >= 1.1f
                                                    if (stackPrimary) {
                                                        Column(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            FilledTonalButton(
                                                                onClick = onTogglePurchased,
                                                                shape = RoundedCornerShape(10.dp),
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .heightIn(min = 42.dp)
                                                            ) {
                                                                ActionButtonLabel(
                                                                    text = toggleLabel,
                                                                    icon = toggleIcon,
                                                                    iconSize = 16.dp,
                                                                    spacing = 6.dp
                                                                )
                                                            }
                                                            OutlinedButton(
                                                                onClick = { itemToConfirmReceipt = item },
                                                                shape = RoundedCornerShape(10.dp),
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .heightIn(min = 42.dp)
                                                            ) {
                                                                ActionButtonLabel(
                                                                    text = stringResource(R.string.shop_receive_in_stock),
                                                                    icon = Icons.Default.Inventory2,
                                                                    iconSize = 16.dp,
                                                                    spacing = 6.dp
                                                                )
                                                            }
                                                        }
                                                    } else {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            FilledTonalButton(
                                                                onClick = onTogglePurchased,
                                                                shape = RoundedCornerShape(10.dp),
                                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .heightIn(min = 42.dp)
                                                            ) {
                                                                ActionButtonLabel(
                                                                    text = toggleLabel,
                                                                    icon = toggleIcon,
                                                                    iconSize = 16.dp,
                                                                    spacing = 6.dp
                                                                )
                                                            }
                                                            OutlinedButton(
                                                                onClick = { itemToConfirmReceipt = item },
                                                                shape = RoundedCornerShape(10.dp),
                                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .heightIn(min = 42.dp)
                                                            ) {
                                                                ActionButtonLabel(
                                                                    text = stringResource(R.string.shop_receive_in_stock),
                                                                    icon = Icons.Default.Inventory2,
                                                                    iconSize = 16.dp,
                                                                    spacing = 6.dp
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            } else if (showTogglePurchased) {
                                                FilledTonalButton(
                                                    onClick = onTogglePurchased,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 42.dp)
                                                ) {
                                                    ActionButtonLabel(
                                                        text = toggleLabel,
                                                        icon = toggleIcon,
                                                        iconSize = 16.dp,
                                                        spacing = 6.dp
                                                    )
                                                }
                                            }
                                        }
                                        if (showEdit || showDelete) {
                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                if (showEdit) {
                                                    TextButton(onClick = { editingItem = item }) {
                                                        ActionButtonLabel(stringResource(R.string.shop_edit_btn), Icons.Default.Edit, iconSize = 15.dp, spacing = 4.dp)
                                                    }
                                                }
                                                if (showDelete) {
                                                    TextButton(onClick = { itemToDelete = item }) {
                                                        ActionButtonLabel(
                                                            text = stringResource(R.string.action_delete),
                                                            icon = Icons.Default.DeleteOutline,
                                                            iconSize = 15.dp,
                                                            spacing = 4.dp,
                                                            color = MaterialTheme.colorScheme.error
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(84.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShoppingItemFormDialog(
    initial: ShoppingListItem?,
    familyId: String,
    existingItems: List<ShoppingListItem>,
    inventoryOptions: List<InventoryMedicationOption>,
    onDismiss: () -> Unit,
    onSave: (ShoppingListItem) -> Unit
) {
    var categoria by remember { mutableStateOf(initial?.categoryEnum ?: ShoppingItemCategory.MEDICAMENTO) }
    var inventorySearch by remember { mutableStateOf("") }
    var linkedMedId by remember { mutableStateOf(initial?.linkedMedicationId.orEmpty()) }
    var linkedSourceType by remember { mutableStateOf(initial?.linkedSourceType.orEmpty()) }
    var linkedTreatmentId by remember { mutableStateOf(initial?.linkedTreatmentId.orEmpty()) }
    var linkedFamilyId by remember { mutableStateOf(initial?.familyId ?: familyId) }
    var medicationTipo by remember { mutableStateOf(initial?.medicationTipo ?: "pastilla") }

    var nombre by remember { mutableStateOf(initial?.nombre.orEmpty()) }
    var marca by remember { mutableStateOf(initial?.marcaComercial.orEmpty()) }
    var presentacion by remember { mutableStateOf(initial?.presentacion.orEmpty()) }
    var cantidadText by remember { mutableStateOf(if (initial != null) formatQty(initial.cantidad) else "1") }
    var purchaseUnit by remember { mutableStateOf(initial?.purchaseUnit ?: "unidad") }
    var inventoryUnit by remember { mutableStateOf(initial?.inventoryUnit ?: "unidad") }
    var unitsPerPurchase by remember { mutableStateOf(initial?.unitsPerPurchase ?: 1.0) }
    var precioText by remember { mutableStateOf(initial?.precioUnitario?.toString().orEmpty()) }
    var descripcion by remember { mutableStateOf(initial?.descripcion.orEmpty()) }

    var nameErr by remember { mutableStateOf<String?>(null) }
    var brandErr by remember { mutableStateOf<String?>(null) }
    var presErr by remember { mutableStateOf<String?>(null) }
    var qtyErr by remember { mutableStateOf<String?>(null) }
    var priceErr by remember { mutableStateOf<String?>(null) }
    var descErr by remember { mutableStateOf<String?>(null) }
    var dupErr by remember { mutableStateOf<String?>(null) }

    val matchingInventory = remember(inventorySearch, inventoryOptions) {
        val q = inventorySearch.trim()
        if (q.isEmpty()) emptyList()
        else inventoryOptions.filter { it.nombre.contains(q, ignoreCase = true) }.take(5)
    }

    val isMedication = categoria == ShoppingItemCategory.MEDICAMENTO || linkedMedId.isNotBlank()
    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.88f).dp
    val fontScale = LocalDensity.current.fontScale
    val fieldShape = RoundedCornerShape(12.dp)
    val scrollState = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                tonalElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .heightIn(max = maxDialogHeight)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Encabezado fijo
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(
                                when {
                                    initial == null -> R.string.shop_form_title_add
                                    isMedication -> R.string.shop_form_title_edit_med
                                    else -> R.string.shop_form_title_edit_prod
                                }
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }

                    HorizontalDivider(color = MedTheme.colors.subtleDivider)

                    // Contenido desplazable (fill = false evita espacios vacíos innecesarios)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (linkedMedId.isBlank()) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.shop_item_type_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    FilterChip(
                                        selected = categoria == ShoppingItemCategory.MEDICAMENTO,
                                        onClick = {
                                            categoria = ShoppingItemCategory.MEDICAMENTO
                                            if (medicationTipo == "producto" || medicationTipo.isBlank()) {
                                                medicationTipo = "pastilla"
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.LocalPharmacy,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(R.string.shop_type_med),
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                    FilterChip(
                                        selected = categoria == ShoppingItemCategory.GENERAL,
                                        onClick = {
                                            categoria = ShoppingItemCategory.GENERAL
                                            if (initial == null) {
                                                linkedMedId = ""
                                                linkedSourceType = ""
                                                linkedTreatmentId = ""
                                                linkedFamilyId = familyId
                                            }
                                            medicationTipo = "producto"
                                            purchaseUnit = purchaseUnit.ifBlank { "unidad" }
                                            inventoryUnit = "unidad"
                                            unitsPerPurchase = 1.0
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.ShoppingBag,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(R.string.shop_type_general_full),
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        if (initial == null && inventoryOptions.isNotEmpty() && categoria == ShoppingItemCategory.MEDICAMENTO) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.shop_search_inv_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = inventorySearch,
                                    onValueChange = { inventorySearch = it },
                                    placeholder = {
                                        Text(
                                            text = stringResource(R.string.shop_search_inv_ph),
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = if (inventorySearch.isNotEmpty()) {
                                        {
                                            IconButton(
                                                onClick = { inventorySearch = "" },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = stringResource(R.string.action_clear_search),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    textStyle = MaterialTheme.typography.bodyMedium,
                                    singleLine = true,
                                    maxLines = 1,
                                    shape = fieldShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .let { base ->
                                            if (fontScale <= 1.2f) base.heightIn(min = 48.dp, max = 56.dp)
                                            else base.heightIn(min = 52.dp)
                                        }
                                )
                                matchingInventory.forEach { opt ->
                                    Card(
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                categoria = ShoppingItemCategory.MEDICAMENTO
                                                linkedMedId = opt.medicationId
                                                linkedSourceType = opt.sourceType
                                                linkedTreatmentId = opt.treatmentId
                                                linkedFamilyId = opt.familyId.trim()
                                                medicationTipo = opt.tipo
                                                nombre = opt.nombre
                                                if (opt.marcaComercial.isNotBlank()) marca = opt.marcaComercial
                                                if (opt.descripcion.isNotBlank()) descripcion = opt.descripcion
                                                purchaseUnit = opt.purchaseUnit
                                                inventoryUnit = opt.inventoryUnit
                                                unitsPerPurchase = opt.unitsPerPurchase
                                                if (presentacion.isBlank()) {
                                                    presentacion = "${opt.tipo.replace('_', ' ')} (${opt.purchaseUnit})"
                                                }
                                                cantidadText = formatQty(opt.suggestedPurchaseQuantity)
                                                inventorySearch = ""
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            MedicationTypeIcon(tipo = opt.tipo, size = 20.dp)
                                            Spacer(Modifier.width(8.dp))
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = opt.nombre,
                                                    fontWeight = FontWeight.SemiBold,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                    itemVerticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    LabelWithCounterBadge(
                                                        label = stringResource(R.string.shop_avail_fmt, stringResource(inventoryStockStatusLabelRes(opt.stockStatus))),
                                                        count = opt.stockActual.toInt(),
                                                        tone = if (opt.stockStatus == InventoryStockStatus.OUT_OF_STOCK) {
                                                            CounterBadgeTone.ALERT
                                                        } else {
                                                            CounterBadgeTone.PRIMARY
                                                        },
                                                        size = CounterBadgeSize.COMPACT,
                                                        showZero = true,
                                                        textStyle = MaterialTheme.typography.labelSmall
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.shop_suggested_colon, opt.suggestedPurchaseQuantity.toString()),
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (linkedMedId.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${stringResource(R.string.shop_linked_to_inv)} · ${
                                        stringResource(
                                            if (linkedFamilyId.isBlank()) R.string.cinv_scope_personal
                                            else R.string.cinv_scope_family
                                        )
                                    }",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        OutlinedTextField(
                            value = nombre,
                            onValueChange = { if (it.length <= ShoppingListValidator.NAME_MAX) nombre = it; nameErr = null; dupErr = null },
                            label = {
                                Text(
                                    text = stringResource(if (isMedication) R.string.shop_name_med_req else R.string.shop_name_prod_req),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            isError = nameErr != null,
                            supportingText = { Text(nameErr ?: "${nombre.length}/${ShoppingListValidator.NAME_MAX}") },
                            singleLine = true,
                            maxLines = 1,
                            shape = fieldShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (isMedication) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.shop_dosage_form_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    com.feliz.medfamilia.util.MedicationIconCatalog.shoppingFormOptions.forEach { (formKey, label) ->
                                        FilterChip(
                                            selected = medicationTipo.equals(formKey, ignoreCase = true),
                                            onClick = {
                                                medicationTipo = formKey
                                                val cat = MedicationCatalog.byForm(formKey)
                                                if (linkedMedId.isBlank()) {
                                                    purchaseUnit = cat.purchaseUnit
                                                    inventoryUnit = cat.inventoryUnit
                                                    unitsPerPurchase = cat.unitsPerPurchase
                                                }
                                                if (presentacion.isBlank()) {
                                                    presentacion = label
                                                }
                                            },
                                            leadingIcon = { MedicationTypeIcon(tipo = formKey, size = 18.dp) },
                                            label = {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = presentacion,
                            onValueChange = { if (it.length <= ShoppingListValidator.PRESENTATION_MAX) presentacion = it; presErr = null; dupErr = null },
                            label = {
                                Text(
                                    text = stringResource(if (isMedication) R.string.shop_pres_med_label else R.string.shop_pres_prod_label),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            placeholder = {
                                Text(
                                    text = stringResource(if (isMedication) R.string.shop_pres_med_ph else R.string.shop_pres_prod_ph),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            isError = presErr != null,
                            supportingText = { Text(presErr ?: "${presentacion.length}/${ShoppingListValidator.PRESENTATION_MAX}") },
                            singleLine = true,
                            maxLines = 1,
                            shape = fieldShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = marca,
                            onValueChange = { if (it.length <= ShoppingListValidator.BRAND_MAX) marca = it; brandErr = null; dupErr = null },
                            label = {
                                Text(
                                    text = stringResource(if (isMedication) R.string.shop_brand_med_label else R.string.shop_brand_prod_label),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            isError = brandErr != null,
                            supportingText = { Text(brandErr ?: "${marca.length}/${ShoppingListValidator.BRAND_MAX}") },
                            singleLine = true,
                            maxLines = 1,
                            shape = fieldShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = cantidadText,
                            onValueChange = { cantidadText = it; qtyErr = null },
                            label = {
                                Text(
                                    text = stringResource(R.string.shop_qty_buy_req, purchaseUnit.ifBlank { stringResource(R.string.shop_unit_default) }),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            isError = qtyErr != null,
                            supportingText = qtyErr?.let { err -> { Text(err) } },
                            singleLine = true,
                            maxLines = 1,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = fieldShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (linkedMedId.isBlank()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val unitOptions = if (isMedication) {
                                    listOf("caja", "frasco", "blíster", "sobre", "ampolla", "tubo", "unidad")
                                } else {
                                    listOf("unidad", "paquete", "caja", "bolsa", "botella")
                                }
                                unitOptions.forEach { u ->
                                    FilterChip(
                                        selected = purchaseUnit.equals(u, ignoreCase = true),
                                        onClick = { purchaseUnit = u },
                                        label = {
                                            Text(
                                                text = u,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = precioText,
                            onValueChange = { precioText = it; priceErr = null },
                            label = {
                                Text(
                                    text = stringResource(R.string.shop_est_unit_price_opt),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            isError = priceErr != null,
                            supportingText = priceErr?.let { err -> { Text(err) } },
                            singleLine = true,
                            maxLines = 1,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = fieldShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        val previewQty = cantidadText.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
                        val (previewPrice, _) = ShoppingListValidator.validateUnitPrice(precioText)
                        val previewSub = ShoppingListValidator.calculateSubtotal(previewQty, previewPrice)
                        val invUnits = previewQty * unitsPerPurchase
                        if (previewSub != null) {
                            Text(
                                text = stringResource(R.string.shop_subtotal_preview, formatShoppingMoney(previewSub)),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (isMedication && previewQty > 0 && linkedMedId.isNotBlank()) {
                            Text(
                                text = stringResource(
                                    R.string.shop_inv_equiv_preview,
                                    formatQty(invUnits),
                                    inventoryUnit,
                                    purchaseUnit,
                                    formatQty(unitsPerPurchase)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        OutlinedTextField(
                            value = descripcion,
                            onValueChange = { if (it.length <= ShoppingListValidator.DESCRIPTION_MAX) descripcion = it; descErr = null },
                            label = {
                                Text(
                                    text = stringResource(R.string.shop_notes_opt),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            placeholder = {
                                Text(stringResource(if (isMedication) R.string.shop_notes_med_ph else R.string.shop_notes_prod_ph))
                            },
                            isError = descErr != null,
                            supportingText = { Text(descErr ?: "${descripcion.length}/${ShoppingListValidator.DESCRIPTION_MAX}") },
                            minLines = 2,
                            maxLines = 4,
                            shape = fieldShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        dupErr?.let {
                            Text(
                                text = it,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    HorizontalDivider(color = MedTheme.colors.subtleDivider)

                    // Botones inferiores fijos y siempre accesibles
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextButton(onClick = onDismiss) {
                            ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close)
                        }
                        Button(
                            onClick = {
                                val catalog = MedicationCatalog.byForm(medicationTipo)
                                val allowFractional = !isMedication || catalog.allowsFractional || purchaseUnit.equals("ml", true) || purchaseUnit.equals("g", true)
                                val res = ShoppingListValidator.validateForm(
                                    name = nombre,
                                    brand = marca,
                                    quantityRaw = cantidadText,
                                    priceRaw = precioText,
                                    description = descripcion,
                                    linkedMedicationId = linkedMedId,
                                    existingItems = existingItems,
                                    editingItemId = initial?.itemId.orEmpty(),
                                    allowFractionalQuantity = allowFractional,
                                    unitsPerPurchase = unitsPerPurchase,
                                    presentationRaw = presentacion,
                                    isMedication = isMedication
                                )
                                nameErr = res.nameError
                                brandErr = res.brandError
                                presErr = res.presentationError
                                qtyErr = res.quantityError
                                priceErr = res.priceError
                                descErr = res.descriptionError
                                dupErr = res.duplicateError

                                if (res.isValid) {
                                    onSave(
                                        (initial ?: ShoppingListItem()).copy(
                                            familyId = com.feliz.medfamilia.util.ShoppingScopePolicy.resolveTargetFamilyIdForNewItem(
                                                isEditing = initial != null,
                                                initialFamilyId = initial?.familyId.orEmpty(),
                                                defaultFamilyId = familyId,
                                                linkedMedFamilyId = linkedFamilyId,
                                                hasLinkedMedication = linkedMedId.isNotBlank()
                                            ),
                                            categoria = if (isMedication) ShoppingItemCategory.MEDICAMENTO.name else ShoppingItemCategory.GENERAL.name,
                                            presentacion = res.sanitizedPresentation,
                                            linkedMedicationId = linkedMedId,
                                            linkedSourceType = linkedSourceType,
                                            linkedTreatmentId = linkedTreatmentId,
                                            medicationTipo = if (isMedication) medicationTipo else "producto",
                                            nombre = res.sanitizedName,
                                            marcaComercial = res.sanitizedBrand,
                                            cantidad = res.parsedQuantity,
                                            precioUnitario = res.parsedPrice,
                                            descripcion = res.sanitizedDescription,
                                            purchaseUnit = purchaseUnit.ifBlank { "unidad" },
                                            inventoryUnit = inventoryUnit.ifBlank { "unidad" },
                                            unitsPerPurchase = unitsPerPurchase
                                        )
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            ActionButtonLabel(stringResource(R.string.shop_save_btn), Icons.Default.Check)
                        }
                    }
                }
            }
        }
    }
}
