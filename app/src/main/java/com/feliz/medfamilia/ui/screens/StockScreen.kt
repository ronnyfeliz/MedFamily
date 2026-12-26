package com.feliz.medfamilia.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.MedicalSupply
import com.feliz.medfamilia.data.model.SupplyFamilyUndoAccess
import com.feliz.medfamilia.data.model.SupplyLiveFamilyState
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.model.InventoryMedicationOption
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.util.InventoryAvailabilityFilter
import com.feliz.medfamilia.util.InventoryFilterCriteria
import com.feliz.medfamilia.util.InventoryFilterItem
import com.feliz.medfamilia.util.InventoryFilterPolicy
import com.feliz.medfamilia.util.InventoryVisibilityFilter
import com.feliz.medfamilia.util.MedicalSupplyPolicy
import com.feliz.medfamilia.util.MedicationCatalog
import com.feliz.medfamilia.util.MedicationFormSpec
import com.feliz.medfamilia.util.MedicationIconCatalog
import com.feliz.medfamilia.util.MedicationIconSpec
import com.feliz.medfamilia.util.MedicationRestockPolicy
import com.feliz.medfamilia.util.MedicationRestockTarget
import com.feliz.medfamilia.util.NetworkUtils
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.repository.MedicalSupplyRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CircularCounterBadge
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.ConfirmOutOfStockDialog
import com.feliz.medfamilia.ui.components.ConfirmUndoSupplyUseDialog
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.MedicalSuppliesTabContent
import com.feliz.medfamilia.ui.components.MedicalSupplyFormDialog
import com.feliz.medfamilia.ui.components.MedicationTypeIcon
import com.feliz.medfamilia.ui.components.RestockMedicationDialog
import com.feliz.medfamilia.ui.components.RestockSupplyDialog
import com.feliz.medfamilia.ui.components.StockMovementHistorySection
import com.feliz.medfamilia.ui.components.UseSupplyCustomQtyDialog
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.ui.viewmodel.HomeViewModel
import com.feliz.medfamilia.ui.viewmodel.HomeViewModelFactory
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModel
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModelFactory
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class SupplyUndoSnackbarVisuals(
    override val message: String,
    val movement: StockMovement,
    override val actionLabel: String = "DESHACER",
    override val withDismissAction: Boolean = true,
    override val duration: SnackbarDuration = SnackbarDuration.Long
) : SnackbarVisuals

private data class DeleteTreatmentInfo(
    val treatmentId: String,
    val medicationId: String,
    val medicationName: String,
    val treatmentName: String,
    val familyId: String
)

private data class OutOfStockConfirmTarget(
    val medicationId: String,
    val medicationName: String,
    val currentStockLabel: String,
    val treatmentName: String = "",
    val familyId: String = "",
    val isTreatmentMedication: Boolean
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StockScreen(
    patientId: String,
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onCreateInventoryMedication: () -> Unit = {},
    onAddMedication: (treatmentId: String) -> Unit,
    onEditMedication: (medicationId: String) -> Unit,
    onEditTreatmentMedication: (treatmentId: String, medicationId: String) -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModelFactory(LocalContext.current)),
    treatmentViewModel: TreatmentViewModel = viewModel(factory = TreatmentViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val scope = rememberCoroutineScope()
    val repository = remember { FirebaseRepository() }
    val supplyRepo = remember { MedicalSupplyRepository(repository) }
    val snackbarHostState = remember { SnackbarHostState() }
    val networkStateOnline by NetworkUtils.isConnected.collectAsState()
    val isOnline = networkStateOnline && MedicalSupplyRepository.hasActiveNetwork(context)

    var deleteConfirmMedicationId by remember { mutableStateOf<String?>(null) }
    var deleteConfirmTreatmentInfo by remember { mutableStateOf<DeleteTreatmentInfo?>(null) }
    var outOfStockTarget by remember { mutableStateOf<OutOfStockConfirmTarget?>(null) }
    var restockMedTarget by remember { mutableStateOf<MedicationRestockTarget?>(null) }
    var isRestockingMed by remember { mutableStateOf(false) }
    var treatmentMeds by remember { mutableStateOf<Map<String, List<TreatmentMedication>>>(emptyMap()) }
    var treatments by remember { mutableStateOf<List<Treatment>>(emptyList()) }
    var showAddTreatmentDialog by remember { mutableStateOf(false) }
    var familyId by remember { mutableStateOf("") }
    var userFamilies by remember { mutableStateOf<List<Family>>(emptyList()) }
    var currentUid by remember { mutableStateOf("") }
    var pendingShoppingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var addToShoppingTarget by remember { mutableStateOf<com.feliz.medfamilia.data.model.InventoryMedicationOption?>(null) }
    var addQtyText by remember { mutableStateOf("1") }
    var archivedMedications by remember { mutableStateOf<List<com.feliz.medfamilia.data.model.Medication>>(emptyList()) }
    var archivedTreatmentMeds by remember { mutableStateOf<List<TreatmentMedication>>(emptyList()) }
    var permsMap by remember { mutableStateOf<Map<String, EffectiveFamilyPermissionContext>>(emptyMap()) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Medicamentos, 1 = Insumos, 2 = Historial
    var inventoryFilter by remember { mutableStateOf(InventoryFilterCriteria()) }
    var inventoryFiltersExpanded by remember { mutableStateOf(false) }
    var externalMedHistoryFilter by remember { mutableStateOf<String?>(null) }
    var stockMovements by remember { mutableStateOf<List<StockMovement>>(emptyList()) }
    var movementsLoading by remember { mutableStateOf(false) }
    var familyNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var supplies by remember { mutableStateOf<List<MedicalSupply>>(emptyList()) }
    var suppliesLoading by remember { mutableStateOf(false) }
    var suppliesError by remember { mutableStateOf<String?>(null) }
    var showSupplyForm by remember { mutableStateOf(false) }
    var editingSupply by remember { mutableStateOf<MedicalSupply?>(null) }
    var customUseSupplyTarget by remember { mutableStateOf<MedicalSupply?>(null) }
    var restockSupplyTarget by remember { mutableStateOf<MedicalSupply?>(null) }
    var archiveSupplyTarget by remember { mutableStateOf<MedicalSupply?>(null) }
    var confirmUndoTarget by remember { mutableStateOf<StockMovement?>(null) }
    var isUsingSupply by remember { mutableStateOf(false) }
    var inFlightUndoIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var liveFamilyStates by remember { mutableStateOf<Map<String, SupplyLiveFamilyState>>(emptyMap()) }
    var nowTickMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var hasLoadedOnce by remember { mutableStateOf(false) }
    var isStockLoading by remember { mutableStateOf(true) }
    var stockError by remember { mutableStateOf<String?>(null) }

    val trackedFamilyIds = remember(userFamilies, familyId, supplies, stockMovements) {
        (userFamilies.map { it.familyId } +
            listOfNotNull(familyId.takeIf { it.isNotBlank() }) +
            supplies.map { it.familyId } +
            stockMovements.map { it.familyId })
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowTickMillis = System.currentTimeMillis()
        }
    }

    DisposableEffect(currentUid, trackedFamilyIds) {
        if (currentUid.isBlank() || trackedFamilyIds.isEmpty()) {
            onDispose { }
        } else {
            val removers = trackedFamilyIds.map { fid ->
                supplyRepo.observeFamilySupplyState(fid, currentUid) { liveState ->
                    liveFamilyStates = liveFamilyStates + (fid to liveState)
                }
            }
            onDispose {
                removers.forEach { it() }
            }
        }
    }

    fun familyCtx(fid: String): EffectiveFamilyPermissionContext? =
        if (fid.isBlank()) null
        else liveFamilyStates[fid]?.permContext ?: permsMap[fid] ?: uiState.familyPermissionsMap[fid]

    fun familyUndoAccess(fid: String): SupplyFamilyUndoAccess? {
        if (fid.isBlank()) return null
        liveFamilyStates[fid]?.let { return it.undoAccess }
        val ctx = permsMap[fid] ?: uiState.familyPermissionsMap[fid] ?: return null
        val fam = userFamilies.firstOrNull { it.familyId == fid }
        return SupplyFamilyUndoAccess(
            isFamilyLoaded = true,
            isFamilyDeleted = fam?.deleted == true,
            isMember = true,
            isOwner = ctx.isOwner,
            isRawAdmin = ctx.effectiveRole == "admin",
            isSuspended = ctx.isSuspended,
            hasStockWritePermission = MedicalSupplyPolicy.hasAnyStockWritePermission(ctx.permissions)
        )
    }

    fun hasStockPerm(fid: String, check: (FamilyPermissions) -> Boolean): Boolean {
        if (fid.isBlank()) return true
        val ctx = familyCtx(fid) ?: return false
        if (ctx.isPrimaryAdmin) return true
        return !ctx.isSuspended && check(ctx.permissions)
    }

    fun hasSupplyPerm(fid: String, check: (FamilyPermissions) -> Boolean): Boolean {
        if (fid.isBlank()) return true
        val access = familyUndoAccess(fid) ?: return false
        if (!access.isFamilyLoaded || access.isFamilyDeleted) return false
        if (access.isOwner) return true
        if (!access.isMember || access.isSuspended) return false
        val ctx = familyCtx(fid) ?: return false
        return check(ctx.permissions)
    }

    LaunchedEffect(uiState.error) {
        uiState.error?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    suspend fun refreshMovementsInternal(
        families: List<com.feliz.medfamilia.data.model.Family>? = null,
        loadedTreatments: List<Treatment>? = null
    ) {
        movementsLoading = true
        try {
            val fams = families ?: repository.getUserFamilies()
            familyNames = fams.associate { it.familyId to it.name }
            val allTreatments = loadedTreatments ?: treatments
            val famIds = (fams.map { it.familyId } + listOfNotNull(familyId.takeIf { it.isNotBlank() })).distinct()
            val personalTreatIds = allTreatments.filter { it.familyId.isBlank() }.map { it.treatmentId }
            stockMovements = repository.getStockMovementsForInventory(
                familyIds = famIds,
                personalTreatmentIds = personalTreatIds
            )
        } catch (e: Exception) {
            Log.e("StockScreen", "refreshMovementsInternal failed", e)
        } finally {
            movementsLoading = false
        }
    }

    suspend fun refreshSuppliesInternal(
        families: List<Family>? = null
    ) {
        suppliesLoading = true
        suppliesError = null
        try {
            val fams = families ?: userFamilies.ifEmpty { repository.getUserFamilies() }
            val famIds = (fams.map { it.familyId } + listOfNotNull(familyId.takeIf { it.isNotBlank() })).distinct()
            supplyRepo.getSupplies(famIds)
                .onSuccess { supplies = it }
                .onFailure { err -> suppliesError = err.message ?: context.getString(R.string.stk_supplies_load_err) }
        } catch (e: Exception) {
            Log.e("StockScreen", "refreshSuppliesInternal failed", e)
            suppliesError = e.message ?: context.getString(R.string.stk_supplies_load_err)
        } finally {
            suppliesLoading = false
        }
    }

    fun requestUndoSupplyMovement(movement: StockMovement) {
        val movId = movement.movementId.trim()
        if (movId.isBlank()) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(context.getString(R.string.stk_undo_invalid))
            }
            return
        }
        if (movId in inFlightUndoIds) return
        val liveNow = System.currentTimeMillis()
        nowTickMillis = liveNow
        val latestMovement = stockMovements.firstOrNull { it.movementId == movId } ?: movement
        val onlineNow = MedicalSupplyRepository.hasActiveNetwork(context)
        val availability = MedicalSupplyPolicy.evaluateUndoAvailability(
            movement = latestMovement,
            currentUid = currentUid,
            familyAccess = familyUndoAccess(latestMovement.familyId),
            isOnline = onlineNow,
            nowMillis = liveNow,
            includeExpiredAsDisabled = true
        )
        if (!availability.enabled) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(availability.reason ?: context.getString(R.string.stk_undo_failed))
            }
            return
        }
        confirmUndoTarget = latestMovement
    }

    fun executeUndoSupplyMovement(movement: StockMovement) {
        val movId = movement.movementId.trim()
        if (movId.isBlank()) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(context.getString(R.string.stk_undo_invalid))
            }
            return
        }
        if (movId in inFlightUndoIds) return
        val liveNow = System.currentTimeMillis()
        nowTickMillis = liveNow
        val latestMovement = stockMovements.firstOrNull { it.movementId == movId } ?: movement
        val onlineNow = MedicalSupplyRepository.hasActiveNetwork(context)
        val availability = MedicalSupplyPolicy.evaluateUndoAvailability(
            movement = latestMovement,
            currentUid = currentUid,
            familyAccess = familyUndoAccess(latestMovement.familyId),
            isOnline = onlineNow,
            nowMillis = liveNow,
            includeExpiredAsDisabled = true
        )
        if (!availability.enabled) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(availability.reason ?: context.getString(R.string.stk_undo_failed))
            }
            return
        }
        inFlightUndoIds = inFlightUndoIds + movId
        scope.launch {
            try {
                supplyRepo.undoSupplyUse(context, movId)
                    .onSuccess { outcome ->
                        SoundManager.playClick(context)
                        val restored = MedicalSupplyPolicy.formatQtyWithUnit(outcome.quantityRestored, outcome.undoMovement.unit)
                        val total = MedicalSupplyPolicy.formatQtyWithUnit(outcome.supply.stockActual, outcome.supply.inventoryUnit)
                        snackbarHostState.currentSnackbarData?.dismiss()
                        launch { refreshSuppliesInternal() }
                        launch { refreshMovementsInternal() }
                        snackbarHostState.showSnackbar(context.getString(R.string.stk_undo_success, restored, total))
                    }
                    .onFailure { err ->
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(err.message ?: context.getString(R.string.stk_undo_failed))
                    }
            } finally {
                inFlightUndoIds = inFlightUndoIds - movId
            }
        }
    }

    fun executeUseSupply(supply: MedicalSupply, quantity: Double, note: String = "") {
        if (isUsingSupply) {
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.stk_use_wait))
            }
            return
        }
        if (!MedicalSupplyRepository.hasActiveNetwork(context)) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(context.getString(R.string.stk_use_offline))
            }
            return
        }
        if (!hasSupplyPerm(supply.familyId) { p -> p.stockDecrease || p.stockRegisterOut || p.stockAdjustQuantities }) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(context.getString(R.string.stk_use_no_perm))
            }
            return
        }
        scope.launch {
            MedicalSupplyPolicy.executeUseWithUndoPrompt(
                setUseBusy = { isUsingSupply = it },
                useAction = { supplyRepo.useSupply(context, supply.supplyId, quantity, note) },
                onUseSuccessBeforePrompt = {
                    SoundManager.playClick(context)
                    launch { refreshSuppliesInternal() }
                    launch { refreshMovementsInternal() }
                },
                showPromptAndAwaitUndo = { outcome ->
                    val used = MedicalSupplyPolicy.formatQtyWithUnit(outcome.quantityUsed, outcome.supply.inventoryUnit)
                    val left = MedicalSupplyPolicy.formatQtyWithUnit(outcome.supply.stockActual, outcome.supply.inventoryUnit)
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val res = snackbarHostState.showSnackbar(
                        SupplyUndoSnackbarVisuals(
                            message = context.getString(R.string.stk_used_msg, used, outcome.supply.nombre, left),
                            movement = outcome.movement,
                            actionLabel = context.getString(R.string.stk_undo_upper)
                        )
                    )
                    res == SnackbarResult.ActionPerformed
                },
                onUseFailure = { err ->
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(err.message ?: context.getString(R.string.stk_use_failed))
                },
                undoAction = { outcome ->
                    requestUndoSupplyMovement(outcome.movement)
                }
            )
        }
    }

    fun loadStockData() {
        scope.launch {
            if (!hasLoadedOnce) isStockLoading = true
            stockError = null
            try {
                currentUid = repository.getCurrentUserId().orEmpty()
                familyId = repository.getUserFamilyId()
                permsMap = repository.getAllMyFamilyPermissions()
                val fams = repository.getUserFamilies()
                userFamilies = fams
                familyNames = fams.associate { it.familyId to it.name }
                treatments = repository.getAllTreatments()
                val famIds = (fams.map { it.familyId } + listOfNotNull(familyId.takeIf { it.isNotBlank() })).distinct()
                val errors = mutableListOf<String>()

                val loadedTmResults = coroutineScope {
                    treatments.map { t ->
                        async {
                            t.treatmentId to repository.getTreatmentMedicationsIncludingArchivedDetailed(
                                treatmentId = t.treatmentId,
                                familyId = t.familyId
                            )
                        }
                    }.awaitAll()
                }
                val medMap = mutableMapOf<String, List<TreatmentMedication>>()
                val arch = mutableListOf<TreatmentMedication>()
                loadedTmResults.forEach { (tid, result) ->
                    result.onSuccess { allTms ->
                        medMap[tid] = allTms.filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
                        arch += allTms.filter { !com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
                    }.onFailure { err ->
                        err.message?.takeIf { it.isNotBlank() }?.let { errors += it }
                    }
                }
                treatmentMeds = medMap
                archivedTreatmentMeds = arch
                archivedMedications = repository.getAllArchivedMedications(patientId, famIds)
                repository.getShoppingListDetailed(familyId)
                    .onSuccess { list ->
                        pendingShoppingIds = list
                            .filter { !it.comprado && !it.stockConfirmado && it.linkedMedicationId.isNotBlank() }
                            .map { it.linkedMedicationId }
                            .toSet()
                    }
                    .onFailure { err ->
                        Log.w("StockScreen", "getShoppingListDetailed failed: ${err.message}")
                    }
                refreshSuppliesInternal(families = fams)
                refreshMovementsInternal(families = fams, loadedTreatments = treatments)
                if (errors.isNotEmpty()) {
                    stockError = errors.distinct().first()
                }
                hasLoadedOnce = true
            } catch (e: Exception) {
                Log.e("StockScreen", "loadStockData failed", e)
                stockError = e.message ?: context.getString(R.string.stk_load_meds_err)
                hasLoadedOnce = true
            } finally {
                isStockLoading = false
            }
        }
    }

    LaunchedEffect(patientId) {
        Log.d("StockScreen", "LaunchedEffect: loading stock data")
        if (uiState.medications.isEmpty() && !uiState.isLoading) {
            viewModel.loadData(patientId)
        }
        loadStockData()
    }

    LaunchedEffect(selectedTab) {
        if (hasLoadedOnce && selectedTab == 1) {
            refreshSuppliesInternal()
        } else if (hasLoadedOnce && selectedTab == 2) {
            refreshMovementsInternal()
        }
    }

    LaunchedEffect(uiState.medications.size, uiState.medicationCantidades, uiState.medicationStock) {
        if (hasLoadedOnce && !uiState.isLoading) {
            loadStockData()
        }
    }

    val creatableTreatments = remember(treatments, permsMap, uiState.familyPermissionsMap, liveFamilyStates) {
        treatments.filter { hasStockPerm(it.familyId) { p -> p.stockCreateProduct || p.treatEdit } }
    }

    if (showAddTreatmentDialog) {
        AlertDialog(
            onDismissRequest = { showAddTreatmentDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.stk_select_treatment_title), fontWeight = FontWeight.SemiBold) },
            text = {
                if (creatableTreatments.isEmpty()) {
                    Text(
                        stringResource(
                            if (treatments.isEmpty()) R.string.stk_no_treatments
                            else R.string.stk_no_add_med_perm
                        )
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        creatableTreatments.forEach { t ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showAddTreatmentDialog = false
                                        onAddMedication(t.treatmentId)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MedicalServices,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = t.nombre.ifBlank { stringResource(R.string.stk_treatment_default) },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = t.patientName.ifBlank { stringResource(R.string.stk_patient_default) },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddTreatmentDialog = false }) {
                    ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close)
                }
            }
        )
    }

    restockMedTarget?.let { target ->
        val suggestion = remember(target, stockMovements) {
            MedicationRestockPolicy.resolveSuggestion(target, stockMovements)
        }
        RestockMedicationDialog(
            target = target,
            suggestion = suggestion,
            isOnline = isOnline,
            busy = isRestockingMed,
            onDismiss = { if (!isRestockingMed) restockMedTarget = null },
            onConfirmRestock = { addedQty, note, requestId ->
                if (isRestockingMed) return@RestockMedicationDialog
                if (!isOnline) {
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.stk_restock_offline)) }
                    return@RestockMedicationDialog
                }
                isRestockingMed = true
                scope.launch {
                    try {
                        val outcome = if (target.isTreatmentMedication) {
                            repository.restockTreatmentMedicationAtomic(
                                treatmentMedicationId = target.medicationId,
                                addedQuantity = addedQty,
                                note = note,
                                requestId = requestId
                            )
                        } else {
                            repository.restockMedicationAtomic(
                                medicationId = target.medicationId,
                                addedQuantity = addedQty,
                                note = note,
                                requestId = requestId
                            )
                        }
                        SoundManager.playStockRepuesto(context)
                        val currentUserId = repository.getCurrentUserId() ?: ""
                        val hora = DateTimeUtils.getCurrentTimeString()
                        if (outcome.familyId.isNotBlank()) {
                            val userName = repository.getUserName(currentUserId)
                            val mensaje = context.getString(R.string.stk_notif_restock_by, userName, outcome.medicationName, hora)
                            runCatching {
                                val nowMs = System.currentTimeMillis()
                                repository.getFamilyMembers(outcome.familyId)
                                    .filter { it.uid != currentUserId }
                                    .forEach { member ->
                                        repository.saveNotification(
                                            com.feliz.medfamilia.data.model.AppNotification(
                                                id = java.util.UUID.randomUUID().toString(),
                                                userId = member.uid,
                                                familyId = outcome.familyId,
                                                medicationId = outcome.medicationId,
                                                type = "stock",
                                                targetRoute = "stock",
                                                mensaje = mensaje,
                                                fecha = DateTimeUtils.getTodayString(),
                                                hora = hora,
                                                leido = false,
                                                createdAt = nowMs
                                            )
                                        )
                                    }
                            }
                        } else if (currentUserId.isNotBlank()) {
                            runCatching {
                                val nid = java.util.UUID.randomUUID().toString()
                                com.feliz.medfamilia.util.FamilyMedicationNotifier.markLocallyHandled(nid)
                                repository.saveNotification(
                                    com.feliz.medfamilia.data.model.AppNotification(
                                        id = nid,
                                        userId = currentUserId,
                                        familyId = "",
                                        medicationId = outcome.medicationId,
                                        type = "stock",
                                        targetRoute = "stock",
                                        mensaje = context.getString(R.string.stk_notif_restock, outcome.medicationName),
                                        fecha = DateTimeUtils.getTodayString(),
                                        hora = hora,
                                        leido = false,
                                        createdAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                        NotificationHelper.showStockNotification(
                            context = context,
                            mensaje = context.getString(R.string.stk_notif_restock, outcome.medicationName),
                            familyId = outcome.familyId,
                            medicationId = outcome.medicationId
                        )
                        val addedLabel = MedicationFormSpec.formatStockWithUnit(outcome.addedQuantity, outcome.inventoryUnit, target.tipo)
                        val totalLabel = MedicationFormSpec.formatStockWithUnit(outcome.newStock, outcome.inventoryUnit, target.tipo)
                        restockMedTarget = null
                        viewModel.loadData(patientId)
                        loadStockData()
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.med_restock_success_fmt, addedLabel, outcome.medicationName, totalLabel)
                        )
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.med_restock_err))
                    } finally {
                        isRestockingMed = false
                    }
                }
            }
        )
    }

    outOfStockTarget?.let { target ->
        ConfirmOutOfStockDialog(
            visible = true,
            medicationName = target.medicationName,
            currentStockLabel = target.currentStockLabel,
            treatmentName = target.treatmentName,
            onDismiss = { outOfStockTarget = null },
            onConfirm = {
                val confirmed = target
                outOfStockTarget = null
                SoundManager.playStockAgotado(context)
                scope.launch {
                    try {
                        if (confirmed.isTreatmentMedication) {
                            repository.updateTreatmentMedicationStock(
                                medicationId = confirmed.medicationId,
                                stockActual = 0.0,
                                sourceAction = "out_of_stock"
                            )
                            val currentUserId = repository.getCurrentUserId() ?: ""
                            val hora = DateTimeUtils.getCurrentTimeString()
                            if (confirmed.familyId.isNotBlank()) {
                                val userName = repository.getUserName(currentUserId)
                                val mensaje = context.getString(R.string.stk_notif_oos_by, confirmed.medicationName, userName, hora)
                                val members = repository.getFamilyMembers(confirmed.familyId)
                                val nowMs = System.currentTimeMillis()
                                members.filter { it.uid != currentUserId }.forEach { member ->
                                    repository.saveNotification(
                                        com.feliz.medfamilia.data.model.AppNotification(
                                            id = java.util.UUID.randomUUID().toString(),
                                            userId = member.uid,
                                            familyId = confirmed.familyId,
                                            medicationId = confirmed.medicationId,
                                            type = "stock",
                                            targetRoute = "stock",
                                            mensaje = mensaje,
                                            fecha = DateTimeUtils.getTodayString(),
                                            hora = hora,
                                            leido = false,
                                            createdAt = nowMs
                                        )
                                    )
                                }
                            } else {
                                val mensaje = context.getString(R.string.stk_notif_oos, confirmed.medicationName)
                                val nid = java.util.UUID.randomUUID().toString()
                                com.feliz.medfamilia.util.FamilyMedicationNotifier.markLocallyHandled(nid)
                                repository.saveNotification(
                                    com.feliz.medfamilia.data.model.AppNotification(
                                        id = nid,
                                        userId = currentUserId,
                                        familyId = "",
                                        medicationId = confirmed.medicationId,
                                        type = "stock",
                                        targetRoute = "stock",
                                        mensaje = mensaje,
                                        fecha = DateTimeUtils.getTodayString(),
                                        hora = hora,
                                        leido = false,
                                        createdAt = System.currentTimeMillis()
                                    )
                                )
                            }
                            NotificationHelper.showStockNotification(
                                context = context,
                                mensaje = context.getString(R.string.stk_notif_oos, confirmed.medicationName),
                                familyId = confirmed.familyId,
                                medicationId = confirmed.medicationId
                            )
                        } else {
                            repository.markMedicationOutOfStock(confirmed.medicationId)
                            NotificationHelper.showStockNotification(
                                context = context,
                                mensaje = context.getString(R.string.stk_notif_oos, confirmed.medicationName),
                                familyId = confirmed.familyId,
                                medicationId = confirmed.medicationId
                            )
                            viewModel.loadData(patientId)
                        }
                        Toast.makeText(context, context.getString(R.string.stk_toast_oos_kept, confirmed.medicationName), Toast.LENGTH_SHORT).show()
                        loadStockData()
                    } catch (e: Exception) {
                        Toast.makeText(context, e.message ?: context.getString(R.string.stk_no_perm_mod), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    if (deleteConfirmMedicationId != null) {
        val medName = uiState.medications
            .find { it.medicationId == deleteConfirmMedicationId }?.nombre
            ?: deleteConfirmMedicationId ?: ""
        val linkedTreatmentsCount = com.feliz.medfamilia.util.CentralInventoryPolicy.countActiveTreatmentsUsing(
            inventoryId = deleteConfirmMedicationId.orEmpty(),
            allLinks = treatmentMeds.values.flatten()
        )
        val deleteConsequences = if (linkedTreatmentsCount > 0) {
            stringResource(R.string.cinv_delete_linked_warn, linkedTreatmentsCount) + "\n" +
                stringResource(R.string.stk_del_med_cons)
        } else {
            stringResource(R.string.stk_del_med_cons)
        }
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.stk_del_med_title),
            itemDescription = medName,
            message = stringResource(R.string.stk_del_med_msg),
            consequences = deleteConsequences,
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                SoundManager.playClick(context)
                val id = deleteConfirmMedicationId
                deleteConfirmMedicationId = null
                if (id != null) viewModel.deleteMedication(id, patientId)
            },
            onDismiss = { deleteConfirmMedicationId = null }
        )
    }

    if (addToShoppingTarget != null) {
        val opt = addToShoppingTarget!!
        AlertDialog(
            onDismissRequest = { addToShoppingTarget = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.stk_add_shop_title), fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = opt.nombre,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.stk_current_stock_fmt,
                                    MedicationFormSpec.formatQuantity(opt.stockActual),
                                    MedicationFormSpec.pluralizeUnit(opt.stockActual, opt.inventoryUnit)
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = stringResource(
                                    R.string.stk_suggested_fmt,
                                    MedicationFormSpec.formatQuantity(opt.suggestedPurchaseQuantity),
                                    MedicationFormSpec.pluralizeUnit(opt.suggestedPurchaseQuantity, opt.purchaseUnit)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    OutlinedTextField(
                        value = addQtyText,
                        onValueChange = { addQtyText = it },
                        label = { Text(stringResource(R.string.shop_qty_buy_req, opt.purchaseUnit).removeSuffix(" *")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(
                            R.string.stk_convert_hint,
                            opt.purchaseUnit,
                            MedicationFormSpec.formatQuantity(opt.unitsPerPurchase),
                            MedicationFormSpec.pluralizeUnit(opt.unitsPerPurchase, opt.inventoryUnit)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val qty = addQtyText.replace(',', '.').toDoubleOrNull()
                    if (qty == null || qty <= 0.0) {
                        android.widget.Toast.makeText(context, context.getString(R.string.stk_invalid_qty), android.widget.Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    scope.launch {
                        val targetFamilyId = com.feliz.medfamilia.util.ShoppingScopePolicy.resolveTargetFamilyIdForNewItem(
                            isEditing = false,
                            initialFamilyId = "",
                            defaultFamilyId = familyId,
                            linkedMedFamilyId = opt.familyId,
                            hasLinkedMedication = true
                        )
                        val res = repository.addInventoryItemToShoppingList(opt, targetFamilyId, qty)
                        if (res.isSuccess) {
                            android.widget.Toast.makeText(context, context.getString(R.string.stk_added_updated_shop), android.widget.Toast.LENGTH_SHORT).show()
                            addToShoppingTarget = null
                            loadStockData()
                        } else {
                            android.widget.Toast.makeText(context, res.exceptionOrNull()?.message ?: context.getString(R.string.stk_add_shop_err), android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }) { ActionButtonLabel(stringResource(R.string.shop_add_short), Icons.Default.Add, iconSize = 16.dp) }
            },
            dismissButton = { TextButton(onClick = { addToShoppingTarget = null }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
        )
    }

    if (deleteConfirmTreatmentInfo != null) {
        val info = deleteConfirmTreatmentInfo!!
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.stk_unlink_med_title),
            itemDescription = info.medicationName,
            message = stringResource(R.string.stk_unlink_med_msg, info.treatmentName),
            consequences = stringResource(R.string.stk_unlink_med_cons),
            confirmLabel = stringResource(R.string.stk_unlink_btn),
            onConfirm = {
                SoundManager.playClick(context)
                scope.launch {
                    try {
                        repository.deleteTreatmentMedication(info.medicationId, info.familyId.ifBlank { null }, preserveInInventory = true)
                        if (info.familyId.isNotBlank()) {
                            val userName = repository.getUserName(repository.getCurrentUserId() ?: "")
                            val hora = DateTimeUtils.getCurrentTimeString()
                            val mensaje = context.getString(R.string.stk_notif_removed_med, userName, info.medicationName, info.treatmentName)
                            val members = repository.getFamilyMembers(info.familyId)
                            members.filter { it.uid != repository.getCurrentUserId() }.forEach { member ->
                                repository.saveNotification(
                                    com.feliz.medfamilia.data.model.AppNotification(
                                        id = java.util.UUID.randomUUID().toString(),
                                        userId = member.uid,
                                        familyId = info.familyId,
                                        treatmentId = info.treatmentId,
                                        medicationId = info.medicationId,
                                        type = "treatment_update",
                                        targetRoute = "treatment_detail/${info.treatmentId}",
                                        mensaje = mensaje,
                                        fecha = DateTimeUtils.getTodayString(),
                                        hora = hora,
                                        leido = false,
                                        createdAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                        deleteConfirmTreatmentInfo = null
                        loadStockData()
                        viewModel.loadData(patientId)
                    } catch (e: Exception) {
                        deleteConfirmTreatmentInfo = null
                        Toast.makeText(context, e.message ?: context.getString(R.string.stk_no_perm_unlink), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { deleteConfirmTreatmentInfo = null }
        )
    }

    AppBackground {
    val creatableSupplyFamilies = remember(userFamilies, permsMap, uiState.familyPermissionsMap, liveFamilyStates) {
        userFamilies.filter { hasSupplyPerm(it.familyId) { p -> p.stockCreateProduct } }
    }

    if (showSupplyForm) {
        MedicalSupplyFormDialog(
            existingSupply = editingSupply,
            creatableFamilies = creatableSupplyFamilies,
            canCreatePersonal = currentUid.isNotBlank(),
            defaultFamilyId = familyId,
            onDismiss = {
                showSupplyForm = false
                editingSupply = null
            },
            onSave = { draft ->
                scope.launch {
                    val call = if (editingSupply == null) {
                        supplyRepo.createSupply(draft)
                    } else {
                        supplyRepo.updateSupplyMetadata(draft)
                    }
                    call.onSuccess {
                        showSupplyForm = false
                        editingSupply = null
                        refreshSuppliesInternal()
                        refreshMovementsInternal()
                        snackbarHostState.showSnackbar(
                            context.getString(if (draft.supplyId.isBlank()) R.string.stk_supply_created else R.string.stk_supply_updated)
                        )
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: context.getString(R.string.stk_supply_save_err), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    customUseSupplyTarget?.let { target ->
        UseSupplyCustomQtyDialog(
            supply = target,
            isOnline = isOnline,
            onDismiss = { customUseSupplyTarget = null },
            onConfirmUse = { qty, note ->
                customUseSupplyTarget = null
                executeUseSupply(target, qty, note)
            }
        )
    }

    restockSupplyTarget?.let { target ->
        RestockSupplyDialog(
            supply = target,
            isOnline = isOnline,
            onDismiss = { restockSupplyTarget = null },
            onConfirmRestock = { addedInvUnits, note ->
                restockSupplyTarget = null
                if (!MedicalSupplyRepository.hasActiveNetwork(context)) {
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(context.getString(R.string.stk_restock_offline))
                    }
                    return@RestockSupplyDialog
                }
                scope.launch {
                    supplyRepo.restockSupply(context, target.supplyId, addedInvUnits, note)
                        .onSuccess { outcome ->
                            val added = MedicalSupplyPolicy.formatQtyWithUnit(outcome.quantityAdded, outcome.supply.inventoryUnit)
                            val total = MedicalSupplyPolicy.formatQtyWithUnit(outcome.supply.stockActual, outcome.supply.inventoryUnit)
                            refreshSuppliesInternal()
                            refreshMovementsInternal()
                            snackbarHostState.showSnackbar(context.getString(R.string.stk_restock_success, added, outcome.supply.nombre, total))
                        }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.message ?: context.getString(R.string.stk_restock_err))
                        }
                }
            }
        )
    }

    archiveSupplyTarget?.let { target ->
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.stk_archive_title),
            itemDescription = target.nombre,
            message = stringResource(R.string.stk_archive_msg),
            consequences = stringResource(R.string.stk_archive_cons),
            confirmLabel = stringResource(R.string.stk_archive_btn),
            cancelLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                archiveSupplyTarget = null
                scope.launch {
                    supplyRepo.archiveSupply(target.supplyId)
                        .onSuccess {
                            refreshSuppliesInternal()
                            snackbarHostState.showSnackbar(context.getString(R.string.stk_archive_ok))
                        }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.message ?: context.getString(R.string.stk_archive_err))
                        }
                }
            },
            onDismiss = { archiveSupplyTarget = null }
        )
    }

    confirmUndoTarget?.let { target ->
        val latestTarget = stockMovements.firstOrNull { it.movementId == target.movementId } ?: target
        val liveAvailability = MedicalSupplyPolicy.evaluateUndoAvailability(
            movement = latestTarget,
            currentUid = currentUid,
            familyAccess = familyUndoAccess(latestTarget.familyId),
            isOnline = isOnline,
            nowMillis = nowTickMillis,
            includeExpiredAsDisabled = true
        )
        ConfirmUndoSupplyUseDialog(
            movement = latestTarget,
            undoAvailability = liveAvailability,
            isBusy = latestTarget.movementId in inFlightUndoIds,
            onConfirmUndo = {
                confirmUndoTarget = null
                executeUndoSupplyMovement(latestTarget)
            },
            onDismiss = { confirmUndoTarget = null }
        )
    }

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    val undoVisuals = data.visuals as? SupplyUndoSnackbarVisuals
                    if (undoVisuals != null) {
                        val liveMov = stockMovements.firstOrNull { it.movementId == undoVisuals.movement.movementId }
                            ?: undoVisuals.movement
                        val liveUndo = MedicalSupplyPolicy.evaluateUndoAvailability(
                            movement = liveMov,
                            currentUid = currentUid,
                            familyAccess = familyUndoAccess(liveMov.familyId),
                            isOnline = isOnline,
                            nowMillis = nowTickMillis,
                            includeExpiredAsDisabled = true
                        )
                        val isUndoingThis = liveMov.movementId in inFlightUndoIds
                        val actionEnabled = liveUndo.enabled && !isUndoingThis
                        Surface(
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = SnackbarDefaults.color,
                            contentColor = SnackbarDefaults.contentColor,
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = undoVisuals.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SnackbarDefaults.contentColor
                                    )
                                    if (!liveUndo.enabled && !liveUndo.reason.isNullOrBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (liveUndo.shortReason == "Sin conexión") Icons.Default.WifiOff else Icons.Default.Lock,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp),
                                                tint = SnackbarDefaults.contentColor.copy(alpha = 0.82f)
                                            )
                                            Text(
                                                text = liveUndo.shortReason ?: liveUndo.reason,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SnackbarDefaults.contentColor.copy(alpha = 0.82f)
                                            )
                                        }
                                    }
                                }
                                TextButton(
                                    onClick = { data.performAction() },
                                    enabled = actionEnabled,
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = SnackbarDefaults.actionColor,
                                        disabledContentColor = SnackbarDefaults.contentColor.copy(alpha = 0.38f)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = if (isUndoingThis) "..." else undoVisuals.actionLabel,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                IconButton(
                                    onClick = { data.dismiss() },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.stk_close_notice_cd),
                                        tint = SnackbarDefaults.contentColor.copy(alpha = 0.78f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Snackbar(snackbarData = data)
                    }
                }
            },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = {
                            SoundManager.playClick(context)
                            onOpenDrawer()
                        }) {
                            Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.shop_menu_cd))
                        }
                    },
                    title = { Text(stringResource(R.string.stk_title), fontWeight = FontWeight.SemiBold) },
                    actions = {
                        ContextualHelpIcon(topic = HelpTopic.STOCK_INVENTORY)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            floatingActionButton = {
                if (selectedTab == 0) {
                    FloatingActionButton(
                        onClick = {
                            SoundManager.playClick(context)
                            onCreateInventoryMedication()
                        },
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.stk_add_med_cd))
                    }
                } else if (selectedTab == 1 && (currentUid.isNotBlank() || creatableSupplyFamilies.isNotEmpty())) {
                    FloatingActionButton(
                        onClick = {
                            SoundManager.playClick(context)
                            editingSupply = null
                            showSupplyForm = true
                        },
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.stk_add_supply_cd))
                    }
                }
            }
        ) { padding ->
            val visibleMedications = uiState.medications.filter { hasStockPerm(it.familyId) { p -> p.stockView } }
            val activeStandaloneIds = visibleMedications.map { it.medicationId }.toSet()
            val visibleTreatments = treatments.filter { hasStockPerm(it.familyId) { p -> p.stockView } }
            val visibleArchivedMedications = archivedMedications.filter { hasStockPerm(it.familyId) { p -> p.stockView } }
            val visibleArchivedTreatmentMeds = archivedTreatmentMeds.filter { tm ->
                if (tm.medicationId in activeStandaloneIds) return@filter false
                if (tm.inventoryItemId.isNotBlank() && tm.inventoryItemId in activeStandaloneIds) return@filter false
                val parentFid = treatments.firstOrNull { it.treatmentId == tm.treatmentId }?.familyId ?: ""
                hasStockPerm(parentFid) { p -> p.stockView }
            }
            val allActiveTreatmentLinks = remember(treatmentMeds) { treatmentMeds.values.flatten() }
            val legacyTreatmentMedsByTreatment = remember(visibleTreatments, treatmentMeds) {
                visibleTreatments.associate { tr ->
                    tr.treatmentId to treatmentMeds[tr.treatmentId].orEmpty().filter { it.inventoryItemId.isBlank() }
                }
            }
            val visibleTreatmentMedsCount = legacyTreatmentMedsByTreatment.values.sumOf { it.size }
            val canViewActiveFamilyStock = familyId.isBlank() || hasStockPerm(familyId) { p -> p.stockView }
            val canViewMovements = remember(familyNames, permsMap, uiState.familyPermissionsMap, liveFamilyStates, familyId, stockMovements) {
                val fids = (familyNames.keys + listOfNotNull(familyId.takeIf { it.isNotBlank() })).distinct()
                fids.isEmpty() ||
                    fids.any { fid -> hasStockPerm(fid) { p -> p.stockViewMovements || p.treatViewHistory } } ||
                    stockMovements.any { it.familyId.isBlank() }
            }
            val treatmentNamesMap = remember(treatments) {
                treatments.associate { it.treatmentId to it.nombre }
            }

            val fontScale = LocalDensity.current.fontScale
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val useScrollableTabs = maxWidth < 360.dp || fontScale >= 1.2f
                    val tabItems = @Composable {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { SoundManager.playClick(context); selectedTab = 0 },
                            text = {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.stk_tab_meds),
                                    count = visibleMedications.size + visibleTreatmentMedsCount,
                                    tone = CounterBadgeTone.PRIMARY,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = false
                                )
                            }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { SoundManager.playClick(context); selectedTab = 1 },
                            text = {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.stk_tab_supplies),
                                    count = supplies.size,
                                    tone = CounterBadgeTone.CHAT,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = false
                                )
                            }
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { SoundManager.playClick(context); selectedTab = 2 },
                            text = {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.stk_tab_history),
                                    count = stockMovements.size,
                                    tone = CounterBadgeTone.TEAL,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = false
                                )
                            }
                        )
                    }
                    if (useScrollableTabs) {
                        ScrollableTabRow(
                            selectedTabIndex = selectedTab,
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary,
                            edgePadding = 8.dp
                        ) { tabItems() }
                    } else {
                        TabRow(
                            selectedTabIndex = selectedTab,
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary
                        ) { tabItems() }
                    }
                }

                if (selectedTab == 1) {
                    MedicalSuppliesTabContent(
                        supplies = supplies,
                        isLoading = suppliesLoading,
                        isOnline = isOnline,
                        errorMessage = suppliesError,
                        familyNames = familyNames,
                        canUseSupply = { s -> hasSupplyPerm(s.familyId) { p -> p.stockDecrease || p.stockRegisterOut || p.stockAdjustQuantities } },
                        canRestockSupply = { s -> hasSupplyPerm(s.familyId) { p -> p.stockIncrease || p.stockRegisterIn || p.stockAdjustQuantities } },
                        canEditSupply = { s -> hasSupplyPerm(s.familyId) { p -> p.stockEditProduct } },
                        canDeleteSupply = { s -> hasSupplyPerm(s.familyId) { p -> p.stockDeleteProduct } },
                        canCreateAny = currentUid.isNotBlank() || creatableSupplyFamilies.isNotEmpty(),
                        onCreateClick = {
                            editingSupply = null
                            showSupplyForm = true
                        },
                        onUseDefault = { s -> executeUseSupply(s, s.quantityPerUse) },
                        onUseCustom = { s -> customUseSupplyTarget = s },
                        onRestock = { s -> restockSupplyTarget = s },
                        onEdit = { s ->
                            editingSupply = s
                            showSupplyForm = true
                        },
                        onArchive = { s -> archiveSupplyTarget = s },
                        onRetry = { scope.launch { refreshSuppliesInternal() } },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                } else if (selectedTab == 2) {
                    val liveUndoAccessMap = remember(trackedFamilyIds, liveFamilyStates, permsMap, uiState.familyPermissionsMap, userFamilies) {
                        trackedFamilyIds.mapNotNull { fid ->
                            familyUndoAccess(fid)?.let { fid to it }
                        }.toMap()
                    }
                    StockMovementHistorySection(
                        movements = stockMovements,
                        isLoading = movementsLoading,
                        hasReadPermission = canViewMovements,
                        familyNames = familyNames,
                        treatmentNames = treatmentNamesMap,
                        currentUid = currentUid,
                        familyUndoAccessMap = liveUndoAccessMap,
                        nowMillis = nowTickMillis,
                        isOnline = isOnline,
                        inFlightUndoIds = inFlightUndoIds,
                        externalMedicationFilter = externalMedHistoryFilter,
                        onExternalFilterConsumed = { externalMedHistoryFilter = null },
                        onUndoSupplyUse = { mov -> requestUndoSupplyMovement(mov) },
                        onRefresh = {
                            scope.launch {
                                refreshMovementsInternal()
                                refreshSuppliesInternal()
                            }
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                } else {
                    when {
                        uiState.isLoading || (isStockLoading && !hasLoadedOnce) -> {
                            Log.d("StockRender", "branch=loading isLoading=${uiState.isLoading} isStockLoading=$isStockLoading meds=${uiState.medications.size} treatments=${treatments.size}")
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }

                        (stockError != null || uiState.error != null) &&
                            visibleMedications.isEmpty() && visibleTreatmentMedsCount == 0 &&
                            visibleArchivedMedications.isEmpty() && visibleArchivedTreatmentMeds.isEmpty() -> {
                            val errText = stockError ?: uiState.error ?: stringResource(R.string.stk_load_meds_err)
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.stk_err_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = errText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Button(onClick = {
                                        viewModel.loadData(patientId)
                                        loadStockData()
                                    }) {
                                        ActionButtonLabel(stringResource(R.string.action_retry), Icons.Default.Restore, iconSize = 16.dp)
                                    }
                                }
                            }
                        }

                        visibleMedications.isEmpty() && visibleTreatmentMedsCount == 0 && visibleArchivedMedications.isEmpty() && visibleArchivedTreatmentMeds.isEmpty() -> {
                            Log.d("StockRender", "branch=empty meds=${visibleMedications.size} treatments=${visibleTreatments.size} treatmentMeds=$visibleTreatmentMedsCount")
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Inventory2,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Text(
                                        text = stringResource(if (!canViewActiveFamilyStock) R.string.stk_restricted_title else R.string.stk_no_meds_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = stringResource(
                                            if (!canViewActiveFamilyStock) R.string.stk_restricted_body
                                            else R.string.stk_no_meds_body
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        else -> {
                            Log.d("StockRender", "branch=content meds=${uiState.medications.size} treatments=${treatments.size} treatmentMeds=${treatmentMeds.size}")
                            val visibleTreatmentIds = remember(visibleTreatments) {
                                visibleTreatments.map { it.treatmentId }.toSet()
                            }
                            val associatedTreatmentIdsByMed = remember(treatmentMeds, visibleTreatmentIds) {
                                InventoryFilterPolicy.buildAssociatedTreatmentIdsByMed(
                                    activeLinksByTreatment = treatmentMeds,
                                    visibleTreatmentIds = visibleTreatmentIds
                                )
                            }
                            val allMedFilterItems = remember(
                                visibleMedications,
                                visibleTreatments,
                                legacyTreatmentMedsByTreatment,
                                associatedTreatmentIdsByMed,
                                uiState.medicationStock,
                                uiState.medicationCantidades,
                                uiState.medicationTipos
                            ) {
                                buildList {
                                    visibleMedications.forEach { med ->
                                        add(
                                            InventoryFilterItem(
                                                id = med.medicationId,
                                                nombre = med.nombre,
                                                tipo = uiState.medicationTipos[med.medicationId] ?: med.tipo,
                                                concentracion = med.concentracion,
                                                familyId = med.familyId,
                                                disponible = uiState.medicationStock[med.medicationId] != false,
                                                stockActual = uiState.medicationCantidades[med.medicationId] ?: 0.0,
                                                stockMinimo = med.stockMinimo,
                                                associatedTreatmentIds = associatedTreatmentIdsByMed[med.medicationId].orEmpty()
                                            )
                                        )
                                    }
                                    visibleTreatments.forEach { t ->
                                        legacyTreatmentMedsByTreatment[t.treatmentId].orEmpty().forEach { med ->
                                            add(
                                                InventoryFilterItem(
                                                    id = med.medicationId,
                                                    nombre = med.nombre,
                                                    tipo = med.tipo,
                                                    concentracion = med.concentracion,
                                                    familyId = t.familyId,
                                                    disponible = med.stockActual > 0.0,
                                                    stockActual = med.stockActual,
                                                    stockMinimo = med.stockMinimo,
                                                    associatedTreatmentIds = setOf(t.treatmentId)
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            val availableCategories = remember(allMedFilterItems) {
                                InventoryFilterPolicy.availableCategories(allMedFilterItems)
                            }
                            val filterTreatments = remember(visibleTreatments) {
                                InventoryFilterPolicy.sortedTreatmentsForFilter(visibleTreatments)
                            }
                            val hasInventoryFilter = remember(inventoryFilter) {
                                InventoryFilterPolicy.hasAnyFilter(inventoryFilter)
                            }
                            val activeStructuredFilterCount = remember(inventoryFilter) {
                                InventoryFilterPolicy.activeStructuredFilterCount(inventoryFilter)
                            }
                            val filteredMedications = remember(
                                visibleMedications,
                                associatedTreatmentIdsByMed,
                                inventoryFilter,
                                uiState.medicationStock,
                                uiState.medicationCantidades,
                                uiState.medicationTipos
                            ) {
                                visibleMedications.filter { med ->
                                    InventoryFilterPolicy.matches(
                                        InventoryFilterItem(
                                            id = med.medicationId,
                                            nombre = med.nombre,
                                            tipo = uiState.medicationTipos[med.medicationId] ?: med.tipo,
                                            concentracion = med.concentracion,
                                            familyId = med.familyId,
                                            disponible = uiState.medicationStock[med.medicationId] != false,
                                            stockActual = uiState.medicationCantidades[med.medicationId] ?: 0.0,
                                            stockMinimo = med.stockMinimo,
                                            associatedTreatmentIds = associatedTreatmentIdsByMed[med.medicationId].orEmpty()
                                        ),
                                        inventoryFilter
                                    )
                                }
                            }
                            val filteredLegacyTreatmentMedsByTreatment = remember(
                                visibleTreatments,
                                legacyTreatmentMedsByTreatment,
                                inventoryFilter
                            ) {
                                visibleTreatments.associate { t ->
                                    t.treatmentId to legacyTreatmentMedsByTreatment[t.treatmentId].orEmpty().filter { med ->
                                        InventoryFilterPolicy.matches(
                                            InventoryFilterItem(
                                                id = med.medicationId,
                                                nombre = med.nombre,
                                                tipo = med.tipo,
                                                concentracion = med.concentracion,
                                                familyId = t.familyId,
                                                disponible = med.stockActual > 0.0,
                                                stockActual = med.stockActual,
                                                stockMinimo = med.stockMinimo,
                                                associatedTreatmentIds = setOf(t.treatmentId)
                                            ),
                                            inventoryFilter
                                        )
                                    }
                                }
                            }
                            val filteredLegacyCount = filteredLegacyTreatmentMedsByTreatment.values.sumOf { it.size }
                            val totalActiveCount = allMedFilterItems.size
                            val filteredActiveCount = filteredMedications.size + filteredLegacyCount
                            val filteredArchivedMedications = remember(visibleArchivedMedications, inventoryFilter) {
                                if (inventoryFilter.treatmentId != InventoryFilterPolicy.TREATMENT_ALL) emptyList()
                                else if (!hasInventoryFilter) visibleArchivedMedications
                                else visibleArchivedMedications.filter { med ->
                                    InventoryFilterPolicy.matches(
                                        InventoryFilterItem(
                                            id = med.medicationId,
                                            nombre = med.nombre,
                                            tipo = med.tipo,
                                            concentracion = med.concentracion,
                                            familyId = med.familyId,
                                            disponible = false,
                                            stockActual = med.stockCantidad,
                                            stockMinimo = med.stockMinimo,
                                            associatedTreatmentIds = emptySet()
                                        ),
                                        inventoryFilter.copy(availability = InventoryAvailabilityFilter.ALL)
                                    )
                                }
                            }
                            val filteredArchivedTreatmentMeds = remember(visibleArchivedTreatmentMeds, treatments, inventoryFilter) {
                                if (inventoryFilter.treatmentId != InventoryFilterPolicy.TREATMENT_ALL &&
                                    inventoryFilter.treatmentId != InventoryFilterPolicy.TREATMENT_UNASSIGNED
                                ) {
                                    visibleArchivedTreatmentMeds.filter { it.treatmentId == inventoryFilter.treatmentId }
                                } else if (!hasInventoryFilter) {
                                    visibleArchivedTreatmentMeds
                                } else {
                                    visibleArchivedTreatmentMeds.filter { med ->
                                        val parentFid = treatments.firstOrNull { it.treatmentId == med.treatmentId }?.familyId.orEmpty()
                                        InventoryFilterPolicy.matches(
                                            InventoryFilterItem(
                                                id = med.medicationId,
                                                nombre = med.nombre,
                                                tipo = med.tipo,
                                                concentracion = med.concentracion,
                                                familyId = parentFid,
                                                disponible = false,
                                                stockActual = med.stockActual,
                                                stockMinimo = med.stockMinimo,
                                                associatedTreatmentIds = if (med.treatmentId.isNotBlank()) setOf(med.treatmentId) else emptySet()
                                            ),
                                            inventoryFilter.copy(availability = InventoryAvailabilityFilter.ALL)
                                        )
                                    }
                                }
                            }

                            val allVisibleStatuses = remember(
                                filteredMedications,
                                visibleTreatments,
                                filteredLegacyTreatmentMedsByTreatment,
                                uiState.medicationStock,
                                uiState.medicationCantidades
                            ) {
                                buildList {
                                    filteredMedications.forEach { med ->
                                        add(
                                            resolveStockStatus(
                                                disponible = uiState.medicationStock[med.medicationId] != false,
                                                stockActual = uiState.medicationCantidades[med.medicationId] ?: 0.0,
                                                stockMinimo = med.stockMinimo
                                            )
                                        )
                                    }
                                    visibleTreatments.forEach { t ->
                                        filteredLegacyTreatmentMedsByTreatment[t.treatmentId].orEmpty().forEach { med ->
                                            add(
                                                resolveStockStatus(
                                                    disponible = med.stockActual > 0.0,
                                                    stockActual = med.stockActual,
                                                    stockMinimo = med.stockMinimo
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            val availableCount = allVisibleStatuses.count { it == StockStatusKind.AVAILABLE }
                            val lowStockCount = allVisibleStatuses.count { it == StockStatusKind.LOW_STOCK }
                            val outOfStockCount = allVisibleStatuses.count { it == StockStatusKind.OUT_OF_STOCK }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                        item(key = "inventory-header") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.stk_inventory_status_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                StockInventorySummaryStrip(
                                    showSummaryMetrics = totalActiveCount > 0,
                                    totalCount = allVisibleStatuses.size,
                                    availableCount = availableCount,
                                    lowStockCount = lowStockCount,
                                    outOfStockCount = outOfStockCount,
                                    filtersExpanded = inventoryFiltersExpanded,
                                    activeStructuredCount = activeStructuredFilterCount,
                                    onToggleFilters = { inventoryFiltersExpanded = !inventoryFiltersExpanded }
                                )
                                StockInventoryFilterBar(
                                    filter = inventoryFilter,
                                    onFilterChange = { inventoryFilter = it },
                                    expanded = inventoryFiltersExpanded,
                                    hasAnyFilter = hasInventoryFilter,
                                    filteredCount = filteredActiveCount,
                                    totalCount = totalActiveCount,
                                    categories = availableCategories,
                                    treatments = filterTreatments,
                                    familyNames = familyNames
                                )
                                if (!canViewActiveFamilyStock) {
                                    Card(
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = stringResource(R.string.stk_family_view_banner),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (filteredMedications.isEmpty() && filteredLegacyCount == 0 &&
                            filteredArchivedMedications.isEmpty() && filteredArchivedTreatmentMeds.isEmpty() &&
                            hasInventoryFilter
                        ) {
                            item(key = "inventory-filter-empty") {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MedTheme.colors.cardBorder)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.stk_filter_empty_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = stringResource(R.string.stk_filter_empty_body),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        OutlinedButton(
                                            onClick = { inventoryFilter = InventoryFilterCriteria() },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            ActionButtonLabel(
                                                stringResource(R.string.stk_filter_clear),
                                                Icons.Default.Close,
                                                iconSize = 16.dp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (filteredMedications.isNotEmpty()) {
                            item(key = "standalone-header") {
                                InventorySectionHeader(
                                    title = stringResource(R.string.cinv_title),
                                    subtitle = stringResource(R.string.cinv_subtitle),
                                    count = filteredMedications.size,
                                    icon = Icons.Default.Inventory2,
                                    isTreatment = false,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                )
                            }
                            items(filteredMedications, key = { it.medicationId }) { medication ->
                                val disponible = uiState.medicationStock[medication.medicationId] != false
                                val tipo = uiState.medicationTipos[medication.medicationId] ?: ""
                                val cantidad = uiState.medicationCantidades[medication.medicationId] ?: 0.0
                                var editCantidad by remember(medication.medicationId) { mutableStateOf(false) }
                                var editValue by remember(medication.medicationId) { mutableStateOf(MedicationFormSpec.formatQuantity(cantidad)) }
                                val activeUsageCount = remember(medication.medicationId, allActiveTreatmentLinks) {
                                    com.feliz.medfamilia.util.CentralInventoryPolicy.countActiveTreatmentsUsing(
                                        inventoryId = medication.medicationId,
                                        allLinks = allActiveTreatmentLinks
                                    )
                                }
                                val scopeBadge = if (medication.familyId.isBlank()) {
                                    stringResource(R.string.cinv_scope_personal)
                                } else {
                                    familyNames[medication.familyId].orEmpty().ifBlank { stringResource(R.string.cinv_scope_family) }
                                }

                                val medOpt = InventoryMedicationOption(
                                    medicationId = medication.medicationId,
                                    sourceType = "MEDICATION",
                                    familyId = medication.familyId,
                                    nombre = medication.nombre,
                                    tipo = tipo,
                                    stockActual = cantidad,
                                    stockMinimo = medication.stockMinimo,
                                    stockDisponible = disponible,
                                    purchaseUnit = medication.purchaseUnit.ifBlank { MedicationCatalog.byForm(tipo).purchaseUnit },
                                    inventoryUnit = medication.inventoryUnit.ifBlank { MedicationCatalog.byForm(tipo).inventoryUnit },
                                    dispenseUnit = medication.dispenseUnit.ifBlank { MedicationCatalog.byForm(tipo).dispenseUnit },
                                    unitsPerPurchase = medication.unitsPerPurchase.takeIf { it > 0.0 } ?: MedicationCatalog.byForm(tipo).unitsPerPurchase
                                )
                                val inShopping = pendingShoppingIds.contains(medication.medicationId)
                                val targetShopFid = medication.familyId.ifBlank { familyId }
                                val canAddToShopping = hasStockPerm(targetShopFid) { p -> p.shopAddItem || p.shopCreateList }
                                val canEditMed = hasStockPerm(medication.familyId) { p -> p.stockEditProduct || p.medEdit }
                                val canDeleteMed = hasStockPerm(medication.familyId) { p -> p.stockDeleteProduct || p.medDelete }
                                val canDecreaseStock = hasStockPerm(medication.familyId) { p -> p.stockDecrease || p.stockRegisterOut || p.stockAdjustQuantities }
                                val canIncreaseStock = hasStockPerm(medication.familyId) { p -> p.stockIncrease || p.stockRegisterIn || p.stockAdjustQuantities }
                                val canAdjustStock = hasStockPerm(medication.familyId) { p -> p.stockAdjustQuantities || p.stockIncrease || p.stockDecrease }

                                StockInventoryCard(
                                    name = medication.nombre,
                                    tipo = tipo,
                                    concentracion = medication.concentracion,
                                    dosisPorToma = medication.dosisPorToma,
                                    dosisUnidad = medication.dosisUnidad,
                                    stockActual = cantidad,
                                    stockMinimo = medication.stockMinimo,
                                    inventoryUnit = medication.inventoryUnit,
                                    disponible = disponible,
                                    inShopping = inShopping,
                                    usageCount = activeUsageCount,
                                    scopeLabel = scopeBadge,
                                    isPersonalScope = medication.familyId.isBlank(),
                                    onViewMovements = {
                                        SoundManager.playClick(context)
                                        externalMedHistoryFilter = medication.nombre
                                        selectedTab = 2
                                    },
                                    canAddToShopping = canAddToShopping,
                                    canEdit = canEditMed,
                                    canDelete = canDeleteMed,
                                    canAdjustStock = canAdjustStock,
                                    canDecreaseStock = canDecreaseStock,
                                    canIncreaseStock = canIncreaseStock,
                                    editMode = editCantidad,
                                    editValue = editValue,
                                    onEditValueChange = { editValue = it },
                                    onStartEditStock = {
                                        editValue = MedicationFormSpec.formatQuantity(cantidad)
                                        editCantidad = true
                                    },
                                    onSaveStock = {
                                        val parsed = MedicationFormSpec.parseDecimal(editValue) ?: cantidad
                                        if (parsed < 0.0) {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.cinv_negative_stock_err),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            return@StockInventoryCard
                                        }
                                        viewModel.updateStockCantidad(medication.medicationId, parsed)
                                        editCantidad = false
                                    },
                                    onCancelEditStock = { editCantidad = false },
                                    onAddToShopping = {
                                        SoundManager.playClick(context)
                                        addQtyText = MedicationFormSpec.formatQuantity(medOpt.suggestedPurchaseQuantity)
                                        addToShoppingTarget = medOpt
                                    },
                                    onEdit = {
                                        SoundManager.playClick(context)
                                        onEditMedication(medication.medicationId)
                                    },
                                    onDelete = {
                                        SoundManager.playClick(context)
                                        deleteConfirmMedicationId = medication.medicationId
                                    },
                                    onToggleOutOrRestock = {
                                        if (disponible) {
                                            SoundManager.playClick(context)
                                            outOfStockTarget = OutOfStockConfirmTarget(
                                                medicationId = medication.medicationId,
                                                medicationName = medication.nombre,
                                                currentStockLabel = MedicationFormSpec.formatStockWithUnit(
                                                    cantidad,
                                                    medication.inventoryUnit,
                                                    tipo
                                                ),
                                                familyId = medication.familyId,
                                                isTreatmentMedication = false
                                            )
                                        } else {
                                            SoundManager.playClick(context)
                                            restockMedTarget = MedicationRestockTarget(
                                                medicationId = medication.medicationId,
                                                name = medication.nombre,
                                                tipo = tipo,
                                                familyId = medication.familyId,
                                                currentStock = cantidad,
                                                inventoryUnit = medication.inventoryUnit,
                                                purchaseUnit = medication.purchaseUnit,
                                                unitsPerPurchase = medication.unitsPerPurchase,
                                                isTreatmentMedication = false
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        visibleTreatments.forEach { treatment ->
                            val meds = filteredLegacyTreatmentMedsByTreatment[treatment.treatmentId].orEmpty()
                            if (meds.isNotEmpty()) {
                                val groupAlertCount = meds.count {
                                    resolveStockStatus(it.stockActual > 0.0, it.stockActual, it.stockMinimo) != StockStatusKind.AVAILABLE
                                }
                                item(key = "treat-header-${treatment.treatmentId}") {
                                    InventorySectionHeader(
                                        title = treatment.nombre.ifBlank { stringResource(R.string.cinv_legacy_header) },
                                        subtitle = stringResource(R.string.cinv_legacy_sub),
                                        count = meds.size,
                                        alertCount = groupAlertCount,
                                        icon = Icons.Default.Favorite,
                                        isTreatment = true,
                                        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
                                    )
                                }
                                items(meds, key = { it.medicationId }) { med ->
                                    val disponible = med.stockActual > 0
                                    val cantidad = med.stockActual
                                    val tipo = med.tipo
                                    var editCantidad by remember(med.medicationId) { mutableStateOf(false) }
                                    var editValue by remember(med.medicationId) { mutableStateOf(MedicationFormSpec.formatQuantity(cantidad)) }

                                    val medOpt = InventoryMedicationOption(
                                        medicationId = med.medicationId,
                                        sourceType = "TREATMENT_MEDICATION",
                                        treatmentId = treatment.treatmentId,
                                        treatmentName = treatment.nombre,
                                        familyId = treatment.familyId,
                                        nombre = med.nombre,
                                        tipo = tipo,
                                        stockActual = cantidad,
                                        stockMinimo = med.stockMinimo,
                                        stockDisponible = disponible,
                                        purchaseUnit = med.purchaseUnit.ifBlank { MedicationCatalog.byForm(tipo).purchaseUnit },
                                        inventoryUnit = med.inventoryUnit.ifBlank { MedicationCatalog.byForm(tipo).inventoryUnit },
                                        dispenseUnit = med.dispenseUnit.ifBlank { MedicationCatalog.byForm(tipo).dispenseUnit },
                                        unitsPerPurchase = med.unitsPerPurchase.takeIf { it > 0.0 } ?: MedicationCatalog.byForm(tipo).unitsPerPurchase
                                    )
                                    val inShopping = pendingShoppingIds.contains(med.medicationId)
                                    val targetShopFid = treatment.familyId.ifBlank { familyId }
                                    val canAddToShopping = hasStockPerm(targetShopFid) { p -> p.shopAddItem || p.shopCreateList }
                                    val canEditTm = hasStockPerm(treatment.familyId) { p -> p.stockEditProduct || p.treatEdit }
                                    val canDeleteTm = hasStockPerm(treatment.familyId) { p -> p.stockDeleteProduct || p.treatEdit }
                                    val canDecreaseStock = hasStockPerm(treatment.familyId) { p -> p.stockDecrease || p.stockRegisterOut || p.stockAdjustQuantities }
                                    val canIncreaseStock = hasStockPerm(treatment.familyId) { p -> p.stockIncrease || p.stockRegisterIn || p.stockAdjustQuantities }
                                    val canAdjustStock = hasStockPerm(treatment.familyId) { p -> p.stockAdjustQuantities || p.stockIncrease || p.stockDecrease }

                                    StockInventoryCard(
                                        name = med.nombre,
                                        tipo = tipo,
                                        concentracion = med.concentracion,
                                        dosisPorToma = med.dosis,
                                        dosisUnidad = med.dosisUnidad,
                                        stockActual = cantidad,
                                        stockMinimo = med.stockMinimo,
                                        inventoryUnit = med.inventoryUnit,
                                        disponible = disponible,
                                        inShopping = inShopping,
                                        canAddToShopping = canAddToShopping,
                                        canEdit = canEditTm,
                                        canDelete = canDeleteTm,
                                        canAdjustStock = canAdjustStock,
                                        canDecreaseStock = canDecreaseStock,
                                        canIncreaseStock = canIncreaseStock,
                                        editMode = editCantidad,
                                        editValue = editValue,
                                        onEditValueChange = { editValue = it },
                                        onStartEditStock = {
                                            editValue = MedicationFormSpec.formatQuantity(cantidad)
                                            editCantidad = true
                                        },
                                        onSaveStock = {
                                            val nueva = MedicationFormSpec.parseDecimal(editValue) ?: cantidad
                                            if (nueva < 0.0) {
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.cinv_negative_stock_err),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                return@StockInventoryCard
                                            }
                                            scope.launch {
                                                try {
                                                    repository.updateTreatmentMedicationStock(med.medicationId, nueva)
                                                    loadStockData()
                                                } catch (e: Exception) {
                                                    Toast.makeText(context, e.message ?: context.getString(R.string.stk_no_perm_adjust), Toast.LENGTH_LONG).show()
                                                }
                                            }
                                            editCantidad = false
                                        },
                                        onCancelEditStock = { editCantidad = false },
                                        onAddToShopping = {
                                            SoundManager.playClick(context)
                                            addQtyText = MedicationFormSpec.formatQuantity(medOpt.suggestedPurchaseQuantity)
                                            addToShoppingTarget = medOpt
                                        },
                                        onEdit = {
                                            SoundManager.playClick(context)
                                            onEditTreatmentMedication(treatment.treatmentId, med.medicationId)
                                        },
                                        onDelete = {
                                            SoundManager.playClick(context)
                                            deleteConfirmTreatmentInfo = DeleteTreatmentInfo(
                                                treatmentId = treatment.treatmentId,
                                                medicationId = med.medicationId,
                                                medicationName = med.nombre,
                                                treatmentName = treatment.nombre,
                                                familyId = treatment.familyId
                                            )
                                        },
                                        onToggleOutOrRestock = {
                                            if (disponible) {
                                                SoundManager.playClick(context)
                                                outOfStockTarget = OutOfStockConfirmTarget(
                                                    medicationId = med.medicationId,
                                                    medicationName = med.nombre,
                                                    currentStockLabel = MedicationFormSpec.formatStockWithUnit(
                                                        cantidad,
                                                        med.inventoryUnit,
                                                        tipo
                                                    ),
                                                    treatmentName = treatment.nombre,
                                                    familyId = treatment.familyId,
                                                    isTreatmentMedication = true
                                                )
                                            } else {
                                                SoundManager.playClick(context)
                                                restockMedTarget = MedicationRestockTarget(
                                                    medicationId = med.medicationId,
                                                    name = med.nombre,
                                                    tipo = tipo,
                                                    familyId = treatment.familyId,
                                                    currentStock = cantidad,
                                                    inventoryUnit = med.inventoryUnit,
                                                    purchaseUnit = med.purchaseUnit,
                                                    unitsPerPurchase = med.unitsPerPurchase,
                                                    isTreatmentMedication = true,
                                                    treatmentName = treatment.nombre,
                                                    legacyInitialStock = med.stockInicial
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        if (filteredArchivedMedications.isNotEmpty() || filteredArchivedTreatmentMeds.isNotEmpty()) {
                            item(key = "archived-header") {
                                InventorySectionHeader(
                                    title = stringResource(R.string.stk_archived_title),
                                    subtitle = stringResource(R.string.stk_archived_sub),
                                    count = filteredArchivedMedications.size + filteredArchivedTreatmentMeds.size,
                                    icon = Icons.Default.Inventory2,
                                    isTreatment = false,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
                                )
                            }
                            items(filteredArchivedMedications, key = { "arch-med-" + it.medicationId }) { med ->
                                val canRestoreMed = hasStockPerm(med.familyId) { p -> p.stockCreateProduct || p.stockEditProduct || p.medEdit }
                                ArchivedStockRow(
                                    name = med.nombre,
                                    detail = stringResource(R.string.stk_archived_med_detail),
                                    canRestore = canRestoreMed,
                                    onRestore = {
                                        scope.launch {
                                            try {
                                                repository.restoreMedication(med.medicationId)
                                                viewModel.loadData(patientId)
                                                loadStockData()
                                            } catch (e: Exception) {
                                                Toast.makeText(context, e.message ?: context.getString(R.string.stk_no_perm_restore), Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
                                )
                            }
                            items(filteredArchivedTreatmentMeds, key = { "arch-tm-" + it.medicationId }) { med ->
                                val parentFid = treatments.firstOrNull { it.treatmentId == med.treatmentId }?.familyId ?: ""
                                val canRestoreTm = hasStockPerm(parentFid) { p -> p.stockCreateProduct || p.stockEditProduct || p.treatEdit }
                                ArchivedStockRow(
                                    name = med.nombre,
                                    detail = stringResource(R.string.stk_archived_tm_detail),
                                    canRestore = canRestoreTm,
                                    onRestore = {
                                        scope.launch {
                                            try {
                                                repository.restoreTreatmentMedication(med.medicationId)
                                                loadStockData()
                                            } catch (e: Exception) {
                                                Toast.makeText(context, e.message ?: context.getString(R.string.stk_no_perm_restore), Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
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

private enum class StockStatusKind(@param:StringRes val labelRes: Int) {
    AVAILABLE(R.string.stk_status_in_stock),
    LOW_STOCK(R.string.stk_status_low),
    OUT_OF_STOCK(R.string.stk_status_oos)
}

private fun resolveStockStatus(
    disponible: Boolean,
    stockActual: Double,
    stockMinimo: Double
): StockStatusKind = when {
    !disponible || stockActual <= 0.0 -> StockStatusKind.OUT_OF_STOCK
    stockMinimo > 0.0 && stockActual <= stockMinimo -> StockStatusKind.LOW_STOCK
    else -> StockStatusKind.AVAILABLE
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StockInventoryFilterBar(
    filter: InventoryFilterCriteria,
    onFilterChange: (InventoryFilterCriteria) -> Unit,
    expanded: Boolean,
    hasAnyFilter: Boolean,
    filteredCount: Int,
    totalCount: Int,
    categories: List<MedicationIconSpec>,
    treatments: List<Treatment>,
    familyNames: Map<String, String>
) {
    val sem = MedTheme.colors
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var treatmentMenuExpanded by remember { mutableStateOf(false) }

    val selectedCategoryLabel = categories.firstOrNull { it.categoryKey == filter.categoryKey }?.displayLabel
        ?: stringResource(R.string.stk_filter_all)

    val selectedTreatmentLabel = when (filter.treatmentId) {
        InventoryFilterPolicy.TREATMENT_ALL, "" -> stringResource(R.string.stk_filter_treatment_all)
        InventoryFilterPolicy.TREATMENT_UNASSIGNED -> stringResource(R.string.stk_filter_treatment_none)
        else -> {
            val tr = treatments.firstOrNull { it.treatmentId == filter.treatmentId }
            if (tr != null) {
                val scopeTag = if (tr.familyId.isBlank()) {
                    stringResource(R.string.tr_med_vis_personal)
                } else {
                    familyNames[tr.familyId].orEmpty().ifBlank { stringResource(R.string.tr_med_vis_family) }
                }
                "${tr.nombre.ifBlank { stringResource(R.string.stk_treatment_default) }} ($scopeTag)"
            } else {
                stringResource(R.string.stk_filter_treatment_all)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = filter.query,
            onValueChange = { onFilterChange(filter.copy(query = it)) },
            placeholder = {
                Text(
                    text = stringResource(R.string.stk_filter_search_ph),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = {
                if (filter.query.isNotEmpty()) {
                    IconButton(onClick = { onFilterChange(filter.copy(query = "")) }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.stk_filter_clear)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (hasAnyFilter) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.stk_filter_count_fmt, filteredCount, totalCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { onFilterChange(InventoryFilterCriteria()) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.stk_filter_clear),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        AnimatedVisibility(visible = expanded) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, sem.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Categoría / Tipo
                    if (categories.isNotEmpty()) {
                        ExposedDropdownMenuBox(
                            expanded = categoryMenuExpanded,
                            onExpandedChange = { categoryMenuExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = selectedCategoryLabel,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.stk_filter_category_label)) },
                                leadingIcon = if (filter.categoryKey.isNotBlank()) {
                                    { MedicationTypeIcon(tipo = filter.categoryKey, size = 20.dp) }
                                } else null,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryMenuExpanded) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                            )
                            ExposedDropdownMenu(
                                expanded = categoryMenuExpanded,
                                onDismissRequest = { categoryMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.stk_filter_all)) },
                                    onClick = {
                                        onFilterChange(filter.copy(categoryKey = ""))
                                        categoryMenuExpanded = false
                                    }
                                )
                                categories.forEach { spec ->
                                    DropdownMenuItem(
                                        leadingIcon = { MedicationTypeIcon(tipo = spec.categoryKey, size = 20.dp) },
                                        text = { Text(spec.displayLabel) },
                                        onClick = {
                                            onFilterChange(filter.copy(categoryKey = spec.categoryKey))
                                            categoryMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Tratamiento asociado
                    ExposedDropdownMenuBox(
                        expanded = treatmentMenuExpanded,
                        onExpandedChange = { treatmentMenuExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedTreatmentLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.stk_filter_treatment_label)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = treatmentMenuExpanded) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                        )
                        ExposedDropdownMenu(
                            expanded = treatmentMenuExpanded,
                            onDismissRequest = { treatmentMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.stk_filter_treatment_all)) },
                                onClick = {
                                    onFilterChange(filter.copy(treatmentId = InventoryFilterPolicy.TREATMENT_ALL))
                                    treatmentMenuExpanded = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.stk_filter_treatment_none)) },
                                onClick = {
                                    onFilterChange(filter.copy(treatmentId = InventoryFilterPolicy.TREATMENT_UNASSIGNED))
                                    treatmentMenuExpanded = false
                                }
                            )
                            treatments.forEach { tr ->
                                val scopeTag = if (tr.familyId.isBlank()) {
                                    stringResource(R.string.tr_med_vis_personal)
                                } else {
                                    familyNames[tr.familyId].orEmpty().ifBlank { stringResource(R.string.tr_med_vis_family) }
                                }
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (tr.familyId.isBlank()) Icons.Default.Lock else Icons.Default.Group,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    text = {
                                        Column {
                                            Text(
                                                text = tr.nombre.ifBlank { stringResource(R.string.stk_treatment_default) },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = scopeTag,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        onFilterChange(filter.copy(treatmentId = tr.treatmentId))
                                        treatmentMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // Disponibilidad / Estado
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.stk_filter_availability_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                InventoryAvailabilityFilter.ALL to R.string.stk_filter_all,
                                InventoryAvailabilityFilter.AVAILABLE to R.string.stk_status_in_stock,
                                InventoryAvailabilityFilter.LOW_STOCK to R.string.stk_status_low,
                                InventoryAvailabilityFilter.OUT_OF_STOCK to R.string.stk_status_oos
                            ).forEach { (option, labelRes) ->
                                FilterChip(
                                    selected = filter.availability == option,
                                    onClick = { onFilterChange(filter.copy(availability = option)) },
                                    label = { Text(stringResource(labelRes), maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }

                    // Visibilidad (Personal / Familiar)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.stk_filter_visibility_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                InventoryVisibilityFilter.ALL to R.string.stk_filter_all,
                                InventoryVisibilityFilter.PERSONAL to R.string.tr_med_vis_personal,
                                InventoryVisibilityFilter.FAMILY to R.string.tr_med_vis_family
                            ).forEach { (option, labelRes) ->
                                FilterChip(
                                    selected = filter.visibility == option,
                                    onClick = { onFilterChange(filter.copy(visibility = option)) },
                                    leadingIcon = when (option) {
                                        InventoryVisibilityFilter.PERSONAL -> {
                                            { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        }
                                        InventoryVisibilityFilter.FAMILY -> {
                                            { Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        }
                                        InventoryVisibilityFilter.ALL -> null
                                    },
                                    label = { Text(stringResource(labelRes), maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockInventorySummaryStrip(
    showSummaryMetrics: Boolean,
    totalCount: Int,
    availableCount: Int,
    lowStockCount: Int,
    outOfStockCount: Int,
    filtersExpanded: Boolean,
    activeStructuredCount: Int,
    onToggleFilters: () -> Unit
) {
    val sem = MedTheme.colors
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "inv-filter-toggle") {
            FilterChip(
                selected = filtersExpanded || activeStructuredCount > 0,
                onClick = onToggleFilters,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.FilterList,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.stk_filter_btn),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (activeStructuredCount > 0) {
                            CircularCounterBadge(
                                count = activeStructuredCount,
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.COMPACT,
                                showZero = false
                            )
                        }
                    }
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
        if (showSummaryMetrics) {
            item(key = "summary-total") {
                SummaryMetricChip(
                    label = stringResource(R.string.stk_summary_total),
                    count = totalCount,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            item(key = "summary-available") {
                SummaryMetricChip(
                    label = stringResource(R.string.stk_status_in_stock),
                    count = availableCount,
                    containerColor = sem.successContainer,
                    contentColor = sem.onSuccessContainer
                )
            }
            item(key = "summary-low") {
                SummaryMetricChip(
                    label = stringResource(R.string.stk_status_low),
                    count = lowStockCount,
                    containerColor = sem.warningContainer,
                    contentColor = sem.onWarningContainer
                )
            }
            item(key = "summary-oos") {
                SummaryMetricChip(
                    label = stringResource(R.string.stk_summary_oos_plural),
                    count = outOfStockCount,
                    containerColor = sem.dangerContainer,
                    contentColor = sem.onDangerContainer
                )
            }
        }
    }
}

@Composable
private fun SummaryMetricChip(
    label: String,
    count: Int,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                    .clip(CircleShape)
                    .background(contentColor.copy(alpha = 0.14f))
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun InventorySectionHeader(
    title: String,
    subtitle: String? = null,
    count: Int,
    alertCount: Int = 0,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isTreatment: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isTreatment) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f)
    }
    val iconBg = if (isTreatment) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val iconTint = if (isTreatment) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, MedTheme.colors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = iconTint
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (alertCount > 0) {
                    CircularCounterBadge(
                        count = alertCount,
                        tone = CounterBadgeTone.WARNING,
                        size = CounterBadgeSize.COMPACT,
                        showZero = false
                    )
                }
                CircularCounterBadge(
                    count = count,
                    tone = if (isTreatment) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                    size = CounterBadgeSize.STANDARD,
                    showZero = false
                )
            }
        }
    }
}

@Composable
private fun StockStatusPill(status: StockStatusKind) {
    val sem = MedTheme.colors
    val (bg, fg, icon) = when (status) {
        StockStatusKind.AVAILABLE -> Triple(sem.successContainer, sem.onSuccessContainer, Icons.Default.CheckCircle)
        StockStatusKind.LOW_STOCK -> Triple(sem.warningContainer, sem.onWarningContainer, Icons.Default.WarningAmber)
        StockStatusKind.OUT_OF_STOCK -> Triple(sem.dangerContainer, sem.onDangerContainer, MedIcons.Cancel)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = fg
            )
            Text(
                text = stringResource(status.labelRes),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StockInventoryCard(
    name: String,
    tipo: String,
    concentracion: String,
    dosisPorToma: Double,
    dosisUnidad: String,
    stockActual: Double,
    stockMinimo: Double,
    inventoryUnit: String,
    disponible: Boolean,
    inShopping: Boolean,
    usageCount: Int? = null,
    scopeLabel: String = "",
    isPersonalScope: Boolean = true,
    onViewMovements: (() -> Unit)? = null,
    canAddToShopping: Boolean,
    canEdit: Boolean,
    canDelete: Boolean,
    canAdjustStock: Boolean,
    canDecreaseStock: Boolean,
    canIncreaseStock: Boolean,
    editMode: Boolean,
    editValue: String,
    onEditValueChange: (String) -> Unit,
    onStartEditStock: () -> Unit,
    onSaveStock: () -> Unit,
    onCancelEditStock: () -> Unit,
    onAddToShopping: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleOutOrRestock: () -> Unit
) {
    val sem = MedTheme.colors
    val status = resolveStockStatus(disponible = disponible, stockActual = stockActual, stockMinimo = stockMinimo)
    val resolvedUnit = inventoryUnit.trim().ifBlank { MedicationFormSpec.profileFor(tipo).defaultInventoryUnit }
    val pluralUnit = MedicationFormSpec.pluralizeUnit(stockActual, resolvedUnit)
    val qtyFormatted = MedicationFormSpec.formatQuantity(stockActual)

    val cardBorderColor = when (status) {
        StockStatusKind.OUT_OF_STOCK -> sem.danger.copy(alpha = 0.42f)
        StockStatusKind.LOW_STOCK -> sem.warning.copy(alpha = 0.45f)
        StockStatusKind.AVAILABLE -> sem.cardBorder
    }
    val avatarBg = when (status) {
        StockStatusKind.OUT_OF_STOCK -> sem.dangerContainer
        StockStatusKind.LOW_STOCK -> sem.warningContainer
        StockStatusKind.AVAILABLE -> MaterialTheme.colorScheme.primaryContainer
    }
    val avatarTint = when (status) {
        StockStatusKind.OUT_OF_STOCK -> sem.danger
        StockStatusKind.LOW_STOCK -> sem.warning
        StockStatusKind.AVAILABLE -> MaterialTheme.colorScheme.primary
    }
    val qtyColor = when (status) {
        StockStatusKind.OUT_OF_STOCK -> sem.danger
        StockStatusKind.LOW_STOCK -> sem.warning
        StockStatusKind.AVAILABLE -> MaterialTheme.colorScheme.onSurface
    }

    val hasIconActions = canAddToShopping || canEdit || canDelete
    val showToggleButton = (disponible && canDecreaseStock) || (!disponible && canIncreaseStock)
    val fontScale = LocalDensity.current.fontScale

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, cardBorderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Parte superior: nombre, presentación y estado (sin botones compitiendo horizontalmente)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(avatarBg),
                    contentAlignment = Alignment.Center
                ) {
                    if (status == StockStatusKind.OUT_OF_STOCK) {
                        Icon(
                            imageVector = MedIcons.Cancel,
                            contentDescription = stringResource(R.string.stk_status_oos),
                            modifier = Modifier.size(20.dp),
                            tint = avatarTint
                        )
                    } else {
                        MedicationTypeIcon(
                            tipo = tipo,
                            size = 24.dp,
                            tint = avatarTint
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = name.ifBlank { stringResource(R.string.stk_med_default) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaSubtitle = buildList {
                        if (tipo.isNotBlank()) add(tipo.replaceFirstChar { it.uppercase() })
                        if (concentracion.isNotBlank()) add(concentracion)
                    }.joinToString(" · ")
                    if (metaSubtitle.isNotEmpty()) {
                        Text(
                            text = metaSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FlowRow(
                        modifier = Modifier.padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        StockStatusPill(status = status)
                        if (usageCount != null) {
                            val usageText = when (usageCount) {
                                0 -> stringResource(R.string.cinv_unassigned)
                                1 -> stringResource(R.string.cinv_used_in_one)
                                else -> stringResource(R.string.cinv_used_in_many, usageCount)
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                            ) {
                                Text(
                                    text = usageText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (scopeLabel.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isPersonalScope) {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPersonalScope) Icons.Default.Lock else Icons.Default.Group,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                        tint = if (isPersonalScope) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        }
                                    )
                                    Text(
                                        text = scopeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isPersonalScope) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (inShopping) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ShoppingCart,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = stringResource(R.string.stk_in_shopping),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                        if (dosisPorToma > 0.0 && dosisUnidad.isNotBlank()) {
                            Text(
                                text = stringResource(
                                    R.string.stk_dose_fmt,
                                    MedicationFormSpec.formatQuantity(dosisPorToma),
                                    MedicationFormSpec.pluralizeUnit(dosisPorToma, dosisUnidad)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = sem.subtleDivider)

            // Parte inferior A: existencias disponibles (cantidad + unidad destacadas + edición inline)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (editMode && canAdjustStock) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = editValue,
                            onValueChange = onEditValueChange,
                            label = {
                                Text(
                                    text = stringResource(R.string.stk_qty_field_fmt, resolvedUnit),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = MaterialTheme.typography.bodyMedium
                        )
                        FilledTonalIconButton(
                            onClick = onSaveStock,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = stringResource(R.string.stk_save_stock_cd),
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onCancelEditStock,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.stk_cancel_edit_cd),
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.stk_available_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                itemVerticalAlignment = Alignment.Bottom
                            ) {
                                Text(
                                    text = qtyFormatted,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = qtyColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = pluralUnit,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                if (stockMinimo > 0.0) {
                                    Text(
                                        text = stringResource(R.string.stk_min_fmt, MedicationFormSpec.formatQuantity(stockMinimo)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (status == StockStatusKind.LOW_STOCK) sem.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(bottom = 3.dp)
                                    )
                                }
                            }
                        }
                        if (canAdjustStock) {
                            IconButton(
                                onClick = onStartEditStock,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = MedIcons.Edit,
                                    contentDescription = stringResource(R.string.stk_edit_qty_cd),
                                    modifier = Modifier.size(19.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Parte inferior B: fila independiente y adaptable de botones de acción
            if (hasIconActions || showToggleButton) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackActions = maxWidth < 292.dp || fontScale >= 1.25f
                    if (stackActions && hasIconActions && showToggleButton) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StockCardIconActionsRow(
                                inShopping = inShopping,
                                canAddToShopping = canAddToShopping,
                                canEdit = canEdit,
                                canDelete = canDelete,
                                onViewMovements = onViewMovements,
                                onAddToShopping = onAddToShopping,
                                onEdit = onEdit,
                                onDelete = onDelete
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                StockToggleStatusButton(
                                    disponible = disponible,
                                    onClick = onToggleOutOrRestock
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (hasIconActions || onViewMovements != null) {
                                StockCardIconActionsRow(
                                    inShopping = inShopping,
                                    canAddToShopping = canAddToShopping,
                                    canEdit = canEdit,
                                    canDelete = canDelete,
                                    onViewMovements = onViewMovements,
                                    onAddToShopping = onAddToShopping,
                                    onEdit = onEdit,
                                    onDelete = onDelete
                                )
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }
                            if (showToggleButton) {
                                StockToggleStatusButton(
                                    disponible = disponible,
                                    onClick = onToggleOutOrRestock
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockCardIconActionsRow(
    inShopping: Boolean,
    canAddToShopping: Boolean,
    canEdit: Boolean,
    canDelete: Boolean,
    onViewMovements: (() -> Unit)? = null,
    onAddToShopping: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (onViewMovements != null) {
            StockTonalActionIcon(
                icon = Icons.Default.History,
                contentDescription = stringResource(R.string.cinv_view_movements),
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                onClick = onViewMovements
            )
        }
        if (canAddToShopping) {
            StockTonalActionIcon(
                icon = Icons.Default.ShoppingCart,
                contentDescription = stringResource(R.string.stk_add_to_shop_cd),
                containerColor = if (inShopping) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                },
                tint = if (inShopping) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                },
                onClick = onAddToShopping
            )
        }
        if (canEdit) {
            StockTonalActionIcon(
                icon = Icons.Default.Edit,
                contentDescription = stringResource(R.string.shop_edit_btn),
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                tint = MaterialTheme.colorScheme.primary,
                onClick = onEdit
            )
        }
        if (canDelete) {
            StockTonalActionIcon(
                icon = Icons.Default.Delete,
                contentDescription = stringResource(R.string.action_delete),
                containerColor = MedTheme.colors.dangerContainer.copy(alpha = 0.72f),
                tint = MedTheme.colors.danger,
                onClick = onDelete
            )
        }
    }
}

@Composable
private fun StockTonalActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    containerColor: Color,
    tint: Color,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun StockToggleStatusButton(
    disponible: Boolean,
    onClick: () -> Unit
) {
    val sem = MedTheme.colors
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (disponible) sem.danger else MaterialTheme.colorScheme.primary,
            contentColor = if (disponible) sem.onDanger else MaterialTheme.colorScheme.onPrimary
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.heightIn(min = 40.dp)
    ) {
        Icon(
            imageVector = if (disponible) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(if (disponible) R.string.stk_status_oos else R.string.stk_btn_restocked),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ArchivedStockRow(
    name: String,
    detail: String,
    canRestore: Boolean = true,
    onRestore: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Inventory2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name.ifBlank { stringResource(R.string.stk_med_default) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (canRestore) {
                TextButton(
                    onClick = onRestore,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.stk_restore_btn), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
