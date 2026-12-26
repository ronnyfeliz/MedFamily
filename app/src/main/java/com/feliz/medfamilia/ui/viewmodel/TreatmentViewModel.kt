package com.feliz.medfamilia.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.MedicationSharePlanItem
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.model.TreatmentShareRequest
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.repository.TreatmentSharePrep
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.CatalogSortOption
import com.feliz.medfamilia.util.CatalogViewMode
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.ListOrganizationEngine
import com.feliz.medfamilia.util.NetworkUtils
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.NotificationHistory
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.TreatmentDisplayItem
import com.feliz.medfamilia.util.TreatmentFilterState
import com.feliz.medfamilia.util.TreatmentComplianceInput
import com.feliz.medfamilia.util.TreatmentComplianceSummary
import com.feliz.medfamilia.util.TreatmentProgressCalculator
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class PendingPrivateInventoryDoseConfirm(
    val log: MedicationLog,
    val treatmentId: String,
    val medicationName: String,
    val customHoraReal: String?,
    val offScheduleReason: String?
)

data class TreatmentUiState(
    val isLoading: Boolean = false,
    val isProgressLoading: Boolean = false,
    val treatments: List<Treatment> = emptyList(),
    val archivedTreatments: List<Treatment> = emptyList(),
    val allTreatmentDisplayItems: List<TreatmentDisplayItem> = emptyList(),
    val filteredTreatments: List<TreatmentDisplayItem> = emptyList(),
    val viewMode: CatalogViewMode = ListOrganizationEngine.parseViewMode(SettingsManager.getTreatmentViewMode()),
    val sortOption: CatalogSortOption = ListOrganizationEngine.parseSortOption(SettingsManager.getTreatmentSortOption()),
    val filterState: TreatmentFilterState = TreatmentFilterState(),
    val visibleCount: Int = 30,
    val treatmentSnapshots: Map<String, FirebaseRepository.TreatmentCatalogSnapshot> = emptyMap(),
    val currentTreatment: Treatment? = null,
    val medications: List<TreatmentMedication> = emptyList(),
    val logs: List<MedicationLog> = emptyList(),
    val historicalDate: String = "",
    val historicalLogs: List<MedicationLog> = emptyList(),
    val treatmentNames: Map<String, String> = emptyMap(),
    val medicationNames: Map<String, String> = emptyMap(),
    val medicationTipos: Map<String, String> = emptyMap(),
    val medicationDoseAmounts: Map<String, Double> = emptyMap(),
    val medicationCantidades: Map<String, Double> = emptyMap(),
    val medicationInventoryIds: Map<String, String> = emptyMap(),
    val medicationInventoryAccessible: Map<String, Boolean> = emptyMap(),
    val medicationSchedules: Map<String, List<MedicationSchedule>> = emptyMap(),
    val administrationPlans: Map<String, List<AdministrationPlan>> = emptyMap(),
    val stockMovements: List<StockMovement> = emptyList(),
    val userNames: Map<String, String> = emptyMap(),
    val treatmentProgressMap: Map<String, com.feliz.medfamilia.util.TreatmentProgress> = emptyMap(),
    val homeComplianceSummary: TreatmentComplianceSummary? = null,
    val homeTodayComplianceSummary: TreatmentComplianceSummary? = null,
    val homeTreatmentMedsCount: Int = 0,
    val homeActiveTreatmentMedsCount: Int = 0,
    val currentProgress: com.feliz.medfamilia.util.TreatmentProgress? = null,
    val completedTreatmentEvent: Treatment? = null,
    val familyPermissionsMap: Map<String, EffectiveFamilyPermissionContext> = emptyMap(),
    val familiesMap: Map<String, Family> = emptyMap(),
    val shareRequests: List<TreatmentShareRequest> = emptyList(),
    val pendingIncomingShareRequests: List<TreatmentShareRequest> = emptyList(),
    val shareRequestsHistory: List<TreatmentShareRequest> = emptyList(),
    val offlineDoseActions: List<com.feliz.medfamilia.util.PendingDoseAction> = emptyList(),
    val pendingPrivateInventoryConfirm: PendingPrivateInventoryDoseConfirm? = null,
    val error: String? = null
)

private data class TreatmentLoadResult(
    val familyId: String,
    val treatment: Treatment,
    val medications: List<TreatmentMedication>,
    val logs: List<MedicationLog>,
    val medNames: Map<String, String>,
    val medTipos: Map<String, String>,
    val medDoses: Map<String, Double>,
    val medCants: Map<String, Double>,
    val medInventoryIds: Map<String, String>,
    val medInventoryAccessible: Map<String, Boolean>,
    val medSchedules: Map<String, List<MedicationSchedule>>,
    val adminPlans: Map<String, List<AdministrationPlan>>,
    val userNames: Map<String, String>,
    val progress: com.feliz.medfamilia.util.TreatmentProgress
)

class TreatmentViewModel(private val context: Context) : ViewModel() {

    private val repository = FirebaseRepository()

    private val _uiState = MutableStateFlow(TreatmentUiState())
    val uiState: StateFlow<TreatmentUiState> = _uiState

    private var currentFamilyId: String = ""
    private var loadDataJob: Job? = null
    private var loadTreatmentsJob: Job? = null
    private var realtimeRegistration: ListenerRegistration? = null
    private var realtimeDebounceJob: Job? = null
    private var lastRealtimeSignature: String = ""
    private var cachedComplianceInputs: Map<String, TreatmentComplianceInput> = emptyMap()
    private var processingLogId: String? = null
    private var processingStatusOperation = false
    private var lastConnectedState: Boolean = true
    private var syncingOfflineQueue = false

    private fun lctx(): Context = AppLocaleManager.localizedContext(context)
    private fun str(id: Int, vararg args: Any): String = lctx().getString(id, *args)

    init {
        viewModelScope.launch {
            NetworkUtils.isConnected.collect { connected ->
                val reconnected = connected && !lastConnectedState
                lastConnectedState = connected
                if (reconnected) {
                    syncOfflineDoseQueue()
                    val tid = _uiState.value.currentTreatment?.treatmentId.orEmpty()
                    if (tid.isNotBlank()) {
                        reloadLogs(tid)
                        val hDate = _uiState.value.historicalDate
                        if (hDate.isNotBlank()) loadHistoricalLogs(tid, hDate)
                    }
                }
            }
        }
    }

    private fun refreshOfflineQueueState(uid: String = repository.getCurrentUserId().orEmpty()) {
        if (uid.isBlank()) return
        val items = com.feliz.medfamilia.util.OfflineDoseQueueStore.listForUser(context, uid)
        _uiState.value = _uiState.value.copy(offlineDoseActions = items)
    }

    fun dismissOfflineAction(actionId: String) {
        val uid = repository.getCurrentUserId().orEmpty()
        if (uid.isBlank()) return
        val remaining = com.feliz.medfamilia.util.OfflineDoseQueueStore.dismiss(context, uid, actionId)
        _uiState.value = _uiState.value.copy(offlineDoseActions = remaining)
    }

    fun retryOfflineAction(actionId: String) {
        val uid = repository.getCurrentUserId().orEmpty()
        if (uid.isBlank()) return
        com.feliz.medfamilia.util.OfflineDoseQueueStore.markStatus(
            context, uid, actionId, com.feliz.medfamilia.util.OfflineDoseStatus.PENDING, ""
        )
        refreshOfflineQueueState(uid)
        viewModelScope.launch { syncOfflineDoseQueue() }
    }

    fun syncOfflineDoseQueue() {
        if (syncingOfflineQueue) return
        val uid = repository.getCurrentUserId().orEmpty()
        if (uid.isBlank()) return
        if (!NetworkUtils.checkConnection(context)) {
            refreshOfflineQueueState(uid)
            return
        }
        syncingOfflineQueue = true
        viewModelScope.launch {
            try {
                val pending = com.feliz.medfamilia.util.OfflineDoseQueueStore.listForUser(context, uid)
                    .filter { it.status == com.feliz.medfamilia.util.OfflineDoseStatus.PENDING && it.isTreatmentMedication }
                for (item in pending) {
                    val isExpiredLocally = com.feliz.medfamilia.util.DoseAutoClosurePolicy.isPast24HoursFromScheduled(
                        fecha = item.fecha,
                        horaProgramada = item.horaProgramada,
                        scheduledAtMillis = item.scheduledAtMillis
                    )
                    if (isExpiredLocally) {
                        com.feliz.medfamilia.util.OfflineDoseQueueStore.markStatus(
                            context, uid, item.actionId,
                            com.feliz.medfamilia.util.OfflineDoseStatus.FAILED_EXPIRED,
                            str(R.string.offline_err_expired_24h)
                        )
                        continue
                    }
                    try {
                        when (item.actionType) {
                            com.feliz.medfamilia.util.OfflineDoseActionType.MARK_TAKEN -> {
                                repository.markAsTakenAtomic(
                                    logId = item.logId,
                                    horaReal = item.horaReal,
                                    userId = uid,
                                    fueraDeHorario = item.fueraDeHorario,
                                    razonFueraHorario = item.razon.takeIf { it.isNotBlank() },
                                    doseAmount = item.doseAmount,
                                    isTreatmentMedication = true
                                )
                            }
                            com.feliz.medfamilia.util.OfflineDoseActionType.MARK_NOT_TAKEN -> {
                                repository.updateLogRazon(item.logId, item.razon)
                            }
                            com.feliz.medfamilia.util.OfflineDoseActionType.UNDO -> {
                                repository.reverseMedicationLogAtomic(
                                    logId = item.logId,
                                    doseAmount = item.doseAmount,
                                    isTreatmentMedication = true,
                                    reason = item.razon
                                )
                            }
                        }
                        com.feliz.medfamilia.util.OfflineDoseQueueStore.removeSynced(context, uid, item.actionId)
                    } catch (e: FirebaseRepository.DoseExpiredException) {
                        com.feliz.medfamilia.util.OfflineDoseQueueStore.markStatus(
                            context, uid, item.actionId,
                            com.feliz.medfamilia.util.OfflineDoseStatus.FAILED_EXPIRED,
                            str(R.string.offline_err_expired_24h)
                        )
                    } catch (e: FirebaseRepository.PrivateInventoryConfirmationRequiredException) {
                        com.feliz.medfamilia.util.OfflineDoseQueueStore.markStatus(
                            context, uid, item.actionId,
                            com.feliz.medfamilia.util.OfflineDoseStatus.FAILED,
                            e.message ?: str(R.string.vm_dose_taken_private_inv)
                        )
                    } catch (e: FirebaseRepository.DoseAlreadyMarkedException) {
                        com.feliz.medfamilia.util.OfflineDoseQueueStore.markStatus(
                            context, uid, item.actionId,
                            com.feliz.medfamilia.util.OfflineDoseStatus.CONFLICT,
                            str(R.string.offline_err_conflict)
                        )
                    } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
                        val isPerm = e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
                        com.feliz.medfamilia.util.OfflineDoseQueueStore.markStatus(
                            context, uid, item.actionId,
                            if (isPerm) com.feliz.medfamilia.util.OfflineDoseStatus.FAILED_EXPIRED else com.feliz.medfamilia.util.OfflineDoseStatus.FAILED,
                            if (isPerm) str(R.string.offline_err_expired_24h) else (e.message ?: str(R.string.offline_status_failed))
                        )
                    } catch (e: Exception) {
                        com.feliz.medfamilia.util.OfflineDoseQueueStore.markStatus(
                            context, uid, item.actionId,
                            com.feliz.medfamilia.util.OfflineDoseStatus.FAILED,
                            e.message ?: str(R.string.offline_status_failed)
                        )
                    }
                }
                refreshOfflineQueueState(uid)
            } finally {
                syncingOfflineQueue = false
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        loadDataJob?.cancel()
        loadTreatmentsJob?.cancel()
        realtimeDebounceJob?.cancel()
        runCatching { realtimeRegistration?.remove() }
        realtimeRegistration = null
    }

    fun refreshFromHome() {
        val silent = _uiState.value.homeComplianceSummary != null
        loadTreatments(silent = silent)
    }

    private fun computeHomeTreatmentMedCounts(inputs: List<TreatmentComplianceInput>): Pair<Int, Int> {
        val eligibleInputs = inputs
            .distinctBy { it.treatment.treatmentId }
            .filter { input ->
                val tr = input.treatment
                com.feliz.medfamilia.util.RecordVisibility.isActive(tr) &&
                    !tr.estado.equals("Archivado", ignoreCase = true)
            }
        val total = eligibleInputs
            .flatMap { it.medications }
            .filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
            .distinctBy { it.medicationId }
            .size
        val active = eligibleInputs
            .filter { it.treatment.estado.equals("Activo", ignoreCase = true) }
            .flatMap { it.medications }
            .filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
            .distinctBy { it.medicationId }
            .size
        return total to active
    }

    fun recalculateComplianceNow() {
        val treatments = _uiState.value.treatments
        if (treatments.isEmpty() && _uiState.value.homeComplianceSummary == null) return
        val activeIds = treatments.map { it.treatmentId }.toSet()
        val orderedInputs = treatments.map { tr ->
            cachedComplianceInputs[tr.treatmentId]?.copy(treatment = tr)
                ?: TreatmentComplianceInput(treatment = tr)
        }
        val summary = TreatmentProgressCalculator.calculateCompliance(orderedInputs)
        val todaySummary = TreatmentProgressCalculator.calculateTodayCompliance(orderedInputs)
        val (trMedsTotal, trMedsActive) = computeHomeTreatmentMedCounts(orderedInputs)
        if (_uiState.value.homeComplianceSummary != summary ||
            _uiState.value.homeTodayComplianceSummary != todaySummary ||
            _uiState.value.homeTreatmentMedsCount != trMedsTotal ||
            _uiState.value.homeActiveTreatmentMedsCount != trMedsActive
        ) {
            cachedComplianceInputs = cachedComplianceInputs.filterKeys { it in activeIds }
            _uiState.value = _uiState.value.copy(
                homeComplianceSummary = summary,
                homeTodayComplianceSummary = todaySummary,
                homeTreatmentMedsCount = trMedsTotal,
                homeActiveTreatmentMedsCount = trMedsActive
            )
        }
    }

    private fun syncRealtimeObserver(
        treatments: List<Treatment>,
        permsMap: Map<String, EffectiveFamilyPermissionContext>,
        complianceInputs: List<TreatmentComplianceInput>
    ) {
        val uid = repository.getCurrentUserId().orEmpty()
        if (uid.isBlank()) return
        val allowedMedStockFamilies = permsMap.filterValues {
            it.isPrimaryAdmin || it.permissions.medView || it.permissions.stockView
        }.keys
        val observableTreatmentIds = treatments.filter { tr ->
            tr.familyId.isBlank() || tr.familyId in allowedMedStockFamilies ||
                com.feliz.medfamilia.util.TreatmentPolicies.canManage(tr, uid)
        }.map { it.treatmentId }.distinct().sorted()
        val observableMedIds = complianceInputs
            .filter { it.treatment.treatmentId in observableTreatmentIds }
            .flatMap { input ->
                (input.medications.map { it.medicationId } + input.logs.map { it.medicationId })
                    .filter { it.isNotBlank() }
            }
            .distinct()
            .sorted()
        val permKeys = permsMap.keys.sorted().joinToString(",") { fid ->
            val p = permsMap[fid]?.permissions
            "$fid:${permsMap[fid]?.isPrimaryAdmin}:${p?.treatView}:${p?.medView}:${p?.medViewHistory}:${p?.stockView}"
        }
        val signature = "$uid|$permKeys|${observableTreatmentIds.joinToString(",")}|${observableMedIds.joinToString(",")}"
        if (signature == lastRealtimeSignature && realtimeRegistration != null) return
        lastRealtimeSignature = signature
        runCatching { realtimeRegistration?.remove() }
        realtimeRegistration = repository.observeTreatmentDashboardChanges(
            familyPermissions = permsMap,
            treatmentIds = observableTreatmentIds,
            medicationIds = observableMedIds,
            onChanged = {
                realtimeDebounceJob?.cancel()
                realtimeDebounceJob = viewModelScope.launch {
                    delay(300)
                    loadTreatments(silent = true)
                }
            }
        )
    }

    fun setViewMode(mode: CatalogViewMode) {
        SettingsManager.setTreatmentViewMode(mode.name)
        _uiState.value = _uiState.value.copy(viewMode = mode)
    }

    fun setSortOption(option: CatalogSortOption) {
        SettingsManager.setTreatmentSortOption(option.name)
        val state = _uiState.value
        _uiState.value = state.copy(
            sortOption = option,
            filteredTreatments = ListOrganizationEngine.filterAndSortTreatments(
                state.allTreatmentDisplayItems,
                state.filterState,
                option
            )
        )
    }

    fun updateFilter(filter: TreatmentFilterState) {
        val state = _uiState.value
        _uiState.value = state.copy(
            filterState = filter,
            visibleCount = 30,
            filteredTreatments = ListOrganizationEngine.filterAndSortTreatments(
                state.allTreatmentDisplayItems,
                filter,
                state.sortOption
            )
        )
    }

    fun clearFilters() {
        updateFilter(TreatmentFilterState())
    }

    fun loadMoreCatalogItems(step: Int = 30) {
        val state = _uiState.value
        _uiState.value = state.copy(
            visibleCount = (state.visibleCount + step).coerceAtMost(state.filteredTreatments.size.coerceAtLeast(step))
        )
    }

    fun restoreTreatment(treatmentId: String) {
        viewModelScope.launch {
            try {
                repository.restoreTreatment(treatmentId)
                loadTreatments()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    private fun buildTreatmentDisplayItems(
        active: List<Treatment>,
        archived: List<Treatment>,
        progressMap: Map<String, com.feliz.medfamilia.util.TreatmentProgress>,
        snapshots: Map<String, FirebaseRepository.TreatmentCatalogSnapshot>
    ): List<TreatmentDisplayItem> {
        return (active + archived).distinctBy { it.treatmentId }.map { tr ->
            val prog = progressMap[tr.treatmentId]
                ?: TreatmentProgressCalculator.calculate(treatment = tr)
            val snap = snapshots[tr.treatmentId]
            TreatmentDisplayItem(
                treatment = tr,
                progress = prog,
                medicationNames = snap?.medicationNames.orEmpty(),
                medicationsCount = snap?.medicationNames?.size ?: 0,
                nextActivitySortKey = snap?.nextActivitySortKey.orEmpty(),
                nextActivityLabel = snap?.nextActivityLabel.orEmpty(),
                lastActivitySortKey = snap?.lastActivitySortKey
                    ?.ifBlank { tr.fechaInicio }
                    ?: tr.fechaInicio
            )
        }
    }

    fun loadTreatments(silent: Boolean = false) {
        loadTreatmentsJob?.cancel()
        loadTreatmentsJob = viewModelScope.launch {
            if (!NetworkUtils.checkConnection(context)) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isProgressLoading = false
                )
                return@launch
            }
            val alreadyLoaded = _uiState.value.treatments.isNotEmpty()
            val hasCompliance = _uiState.value.homeComplianceSummary != null
            if (!silent && !alreadyLoaded) {
                _uiState.value = _uiState.value.copy(isLoading = true, isProgressLoading = true)
            } else if (!hasCompliance) {
                _uiState.value = _uiState.value.copy(isProgressLoading = true)
            }
            try {
                val data = withContext(Dispatchers.IO) {
                    val userId = repository.getCurrentUserId() ?: ""
                    val familyId = repository.getUserFamilyId()
                    val treatments = repository.getAllTreatments()
                    val names = treatments.associate { it.treatmentId to it.nombre }
                    val permsMap = repository.getAllMyFamilyPermissions().toMutableMap()
                    if (familyId.isNotBlank() && familyId !in permsMap) {
                        permsMap[familyId] = repository.getEffectiveFamilyPermissions(familyId, userId)
                    }
                    val allFamIds = (permsMap.keys + listOfNotNull(familyId.takeIf { it.isNotBlank() })).distinct()
                    val archived = repository.getAllArchivedTreatmentsForUser(userId, allFamIds)
                    Triple(Pair(familyId, permsMap), Pair(treatments, archived), names)
                }
                currentFamilyId = data.first.first
                val activeList = data.second.first
                val archivedList = data.second.second
                val initialState = _uiState.value
                val initialDisplay = buildTreatmentDisplayItems(
                    activeList, archivedList, initialState.treatmentProgressMap, initialState.treatmentSnapshots
                )
                _uiState.value = initialState.copy(
                    isLoading = false,
                    isProgressLoading = initialState.homeComplianceSummary == null && activeList.isNotEmpty(),
                    treatments = activeList,
                    archivedTreatments = archivedList,
                    treatmentNames = data.third,
                    familyPermissionsMap = data.first.second,
                    allTreatmentDisplayItems = initialDisplay,
                    filteredTreatments = ListOrganizationEngine.filterAndSortTreatments(
                        initialDisplay,
                        initialState.filterState,
                        initialState.sortOption
                    )
                )
                viewModelScope.launch(Dispatchers.IO) {
                    repository.syncDeviceReminders(context)
                }
                val (dashboardMetrics, snapshots, reqHistoryBundle) = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val metricsDeferred = async { repository.loadTreatmentsProgressAndCompliance(activeList) }
                        val snapDeferred = async { repository.getTreatmentCatalogSnapshots(activeList + archivedList) }
                        val reqDeferred = async {
                            val loadedUid = repository.getCurrentUserId().orEmpty()
                            val fams = runCatching { repository.getUserFamilies() }.getOrDefault(emptyList())
                            val famMap = fams.associateBy { it.familyId }
                            val loadedPerms = data.first.second
                            val allFamIds = (loadedPerms.keys + fams.map { it.familyId }).distinct()
                            val history = repository.getTreatmentShareRequestsHistoryForFamilies(
                                familyIds = allFamIds,
                                includeUid = loadedUid
                            )
                            val incomingPending = history.filter { req ->
                                if (req.status != "PENDING") return@filter false
                                val ctx = loadedPerms[req.targetFamilyId]
                                val fam = famMap[req.targetFamilyId]
                                val canApprove = com.feliz.medfamilia.util.TreatmentSharePolicy.canApproveShareRequest(ctx) &&
                                    (req.requestedByUid != loadedUid || fam?.allowSelfTreatmentShareApproval == true)
                                val canReject = com.feliz.medfamilia.util.TreatmentSharePolicy.canRejectShareRequest(ctx)
                                canApprove || canReject
                            }
                            Triple(famMap, history, incomingPending)
                        }
                        Triple(metricsDeferred.await(), snapDeferred.await(), reqDeferred.await())
                    }
                }
                cachedComplianceInputs = dashboardMetrics.complianceInputs.associateBy { it.treatment.treatmentId }
                val todaySummary = TreatmentProgressCalculator.calculateTodayCompliance(dashboardMetrics.complianceInputs)
                val (trMedsTotal, trMedsActive) = computeHomeTreatmentMedCounts(dashboardMetrics.complianceInputs)
                val refreshed = _uiState.value
                val fullDisplay = buildTreatmentDisplayItems(
                    activeList, archivedList, dashboardMetrics.progressMap, snapshots
                )
                _uiState.value = refreshed.copy(
                    isProgressLoading = false,
                    treatmentProgressMap = dashboardMetrics.progressMap,
                    homeComplianceSummary = dashboardMetrics.complianceSummary,
                    homeTodayComplianceSummary = todaySummary,
                    homeTreatmentMedsCount = trMedsTotal,
                    homeActiveTreatmentMedsCount = trMedsActive,
                    treatmentSnapshots = snapshots,
                    familiesMap = reqHistoryBundle.first,
                    shareRequestsHistory = reqHistoryBundle.second,
                    pendingIncomingShareRequests = reqHistoryBundle.third,
                    allTreatmentDisplayItems = fullDisplay,
                    filteredTreatments = ListOrganizationEngine.filterAndSortTreatments(
                        fullDisplay,
                        refreshed.filterState,
                        refreshed.sortOption
                    )
                )
                syncRealtimeObserver(activeList, data.first.second, dashboardMetrics.complianceInputs)
            } catch (e: CancellationException) {
                _uiState.value = _uiState.value.copy(isLoading = false, isProgressLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, isProgressLoading = false, error = e.message)
            }
        }
    }

    fun loadTreatment(treatmentId: String): Job? {
        loadDataJob?.cancel()
        loadDataJob = viewModelScope.launch {
            try {
                val alreadyLoaded = _uiState.value.currentTreatment?.treatmentId == treatmentId && _uiState.value.medications.isNotEmpty()
                if (!alreadyLoaded) {
                    _uiState.value = _uiState.value.copy(isLoading = true)
                }

                val result = withContext(Dispatchers.IO) {
                    val treatment = repository.getTreatment(treatmentId) ?: return@withContext null

                    val medications = repository.getTreatmentMedications(treatmentId, treatment.familyId)
                    val rawLogs = repository.getOrCreateDailyTreatmentLogs(treatmentId, treatment.familyId)
                    val logs = repository.autoCloseOverdueLogs(rawLogs)

                    val linkedInvIds = medications.mapNotNull { it.inventoryItemId.takeIf { id -> id.isNotBlank() } }.distinct()
                    val inventoryById = if (linkedInvIds.isNotEmpty()) {
                        repository.getMedicationsByIds(linkedInvIds)
                    } else emptyMap()
                    val medNames = medications.associate { tm ->
                        val inv = tm.inventoryItemId.takeIf { it.isNotBlank() }?.let { inventoryById[it] }
                        tm.medicationId to (inv?.nombre?.ifBlank { tm.nombre } ?: tm.nombre)
                    }.toMutableMap()
                    logs.forEach { log ->
                        if (log.medicationName.isNotBlank() && log.medicationId !in medNames) {
                            medNames[log.medicationId] = log.medicationName
                        }
                    }
                    val missingMedIds = logs.map { it.medicationId }
                        .filter { it.isNotBlank() && it !in medNames }.distinct()
                    if (missingMedIds.isNotEmpty()) {
                        repository.getTreatmentMedicationsByIds(missingMedIds).forEach { (id, m) ->
                            medNames[id] = m.nombre
                        }
                    }
                    val medTipos = medications.associate { tm ->
                        val inv = tm.inventoryItemId.takeIf { it.isNotBlank() }?.let { inventoryById[it] }
                        tm.medicationId to (inv?.tipo?.ifBlank { tm.tipo } ?: tm.tipo)
                    }
                    val medDoses = medications.associate { it.medicationId to it.cantidadPorToma }
                    val medInvAccessible = medications.associate { tm ->
                        tm.medicationId to com.feliz.medfamilia.util.CentralInventoryPolicy.isInventoryAccessible(tm, inventoryById)
                    }
                    val medCants = medications.mapNotNull { tm ->
                        com.feliz.medfamilia.util.CentralInventoryPolicy.resolveVisibleStock(tm, inventoryById)
                            ?.let { tm.medicationId to it }
                    }.toMap()
                    val medInventoryIds = medications.associate { it.medicationId to it.inventoryItemId }
                    val allMedIds = (medications.map { it.medicationId } + logs.map { it.medicationId })
                        .filter { it.isNotBlank() }.distinct()
                    val medSchedules = if (allMedIds.isNotEmpty()) {
                        repository.getSchedulesForMedications(allMedIds, familyId = treatment.familyId)
                    } else emptyMap()
                    val adminPlans = repository.getAdministrationPlans(treatmentId = treatmentId)
                        .groupBy { it.medicationId }

                    val userIds = logs.mapNotNull { it.userId }.filter { it.isNotEmpty() }.distinct()
                    val userNames = repository.getUserNames(userIds)
                    val complianceInput = repository.loadTreatmentComplianceInput(treatment)
                    val progress = TreatmentProgressCalculator.calculate(
                        treatment = complianceInput.treatment,
                        medications = complianceInput.medications,
                        schedulesByMedication = complianceInput.schedulesByMedication,
                        plansByMedication = complianceInput.plansByMedication,
                        logs = complianceInput.logs,
                        adminLogs = complianceInput.adminLogs
                    )
                    Pair(
                        TreatmentLoadResult(treatment.familyId, treatment, medications, logs, medNames, medTipos, medDoses, medCants, medInventoryIds, medInvAccessible, medSchedules, adminPlans, userNames, progress),
                        complianceInput
                    )
                }

                if (result == null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = str(R.string.vm_tr_not_found)
                    )
                    return@launch
                }
                val loadResult = result.first
                val complianceInput = result.second
                currentFamilyId = loadResult.familyId
                cachedComplianceInputs = cachedComplianceInputs + (treatmentId to complianceInput)
                val updatedTreatmentsList = if (_uiState.value.treatments.any { it.treatmentId == treatmentId }) {
                    _uiState.value.treatments.map { existing ->
                        if (existing.treatmentId == treatmentId) loadResult.treatment else existing
                    }
                } else {
                    _uiState.value.treatments
                }
                val updatedPermsMap = if (loadResult.familyId.isNotBlank()) {
                    val fetchedCtx = withContext(Dispatchers.IO) {
                        repository.getEffectiveFamilyPermissions(loadResult.familyId)
                    }
                    _uiState.value.familyPermissionsMap + (loadResult.familyId to fetchedCtx)
                } else _uiState.value.familyPermissionsMap
                val updatedOrderedInputs = if (updatedTreatmentsList.isNotEmpty()) {
                    updatedTreatmentsList.map { tr ->
                        cachedComplianceInputs[tr.treatmentId]?.copy(treatment = tr)
                            ?: TreatmentComplianceInput(treatment = tr)
                    }
                } else emptyList()
                val updatedSummary = if (updatedOrderedInputs.isNotEmpty()) {
                    TreatmentProgressCalculator.calculateCompliance(updatedOrderedInputs)
                } else _uiState.value.homeComplianceSummary
                val updatedTodaySummary = if (updatedOrderedInputs.isNotEmpty()) {
                    TreatmentProgressCalculator.calculateTodayCompliance(updatedOrderedInputs)
                } else _uiState.value.homeTodayComplianceSummary
                val (trMedsTotal, trMedsActive) = if (updatedOrderedInputs.isNotEmpty()) {
                    computeHomeTreatmentMedCounts(updatedOrderedInputs)
                } else (_uiState.value.homeTreatmentMedsCount to _uiState.value.homeActiveTreatmentMedsCount)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    currentTreatment = loadResult.treatment,
                    treatments = updatedTreatmentsList,
                    medications = loadResult.medications,
                    logs = loadResult.logs,
                    medicationNames = loadResult.medNames,
                    medicationTipos = loadResult.medTipos,
                    medicationDoseAmounts = loadResult.medDoses,
                    medicationCantidades = loadResult.medCants,
                    medicationInventoryIds = loadResult.medInventoryIds,
                    medicationInventoryAccessible = loadResult.medInventoryAccessible,
                    medicationSchedules = loadResult.medSchedules,
                    administrationPlans = loadResult.adminPlans,
                    userNames = loadResult.userNames,
                    currentProgress = loadResult.progress,
                    treatmentProgressMap = _uiState.value.treatmentProgressMap + (treatmentId to loadResult.progress),
                    homeComplianceSummary = updatedSummary,
                    homeTodayComplianceSummary = updatedTodaySummary,
                    homeTreatmentMedsCount = trMedsTotal,
                    homeActiveTreatmentMedsCount = trMedsActive,
                    familyPermissionsMap = updatedPermsMap,
                    offlineDoseActions = com.feliz.medfamilia.util.OfflineDoseQueueStore.listForUser(context, repository.getCurrentUserId().orEmpty()),
                    error = null
                )
                syncOfflineDoseQueue()
                val shareReqsDeferred = viewModelScope.launch(Dispatchers.IO) {
                    val reqs = repository.getTreatmentShareRequestsForTreatment(treatmentId)
                    val userFams = runCatching { repository.getUserFamilies() }.getOrDefault(emptyList())
                        .associateBy { it.familyId }
                    _uiState.value = _uiState.value.copy(
                        shareRequests = reqs,
                        familiesMap = _uiState.value.familiesMap + userFams
                    )
                }
                shareReqsDeferred.start()
                loadHistoricalLogs(treatmentId, DateTimeUtils.getTodayString())
                if (loadResult.progress.hasReached100Percent) {
                    evaluateAutoCompletion(treatmentId)
                }
                viewModelScope.launch(Dispatchers.IO) {
                    repository.syncDeviceReminders(context)
                }
            } catch (e: CancellationException) {
                _uiState.value = _uiState.value.copy(isLoading = false)
            } catch (e: Exception) {
                Log.e("TreatmentVM", "loadTreatment failed", e)
                _uiState.value = _uiState.value.copy(isLoading = false, error = e.message)
            }
        }
        return loadDataJob
    }

    fun reloadLogs(treatmentId: String) {
        viewModelScope.launch {
            try {
                val familyId = resolveFamilyId()
                val rawLogs = repository.getOrCreateDailyTreatmentLogs(treatmentId, familyId)
                val logs = repository.autoCloseOverdueLogs(rawLogs)
                _uiState.value = _uiState.value.copy(logs = logs)
            } catch (e: Exception) {
                Log.e("TreatmentVM", "reloadLogs failed for $treatmentId", e)
            }
        }
    }

    private suspend fun resolveFamilyId(): String {
        if (currentFamilyId.isNotBlank()) return currentFamilyId
        val fromUser = repository.getUserFamilyId()
        if (fromUser.isNotBlank()) return fromUser
        val fromTreatment = _uiState.value.currentTreatment?.familyId
        if (fromTreatment.isNullOrBlank()) return ""
        return fromTreatment
    }

    // ─── TREATMENT CRUD ─────────────────────────────────
    fun saveTreatment(treatment: Treatment, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                val isNew = repository.getTreatment(treatment.treatmentId) == null
                repository.saveTreatment(treatment)
                val actorUid = repository.getCurrentUserId() ?: ""
                val userName = repository.getUserName(actorUid)
                val action = if (isNew) "creó" else "editó"
                val notifMsg = "$userName $action el tratamiento ${treatment.nombre}"
                val prevFamId = currentFamilyId
                currentFamilyId = treatment.familyId
                addNotification(
                    mensaje = notifMsg,
                    treatmentId = treatment.treatmentId,
                    type = "treatment_update",
                    targetRoute = "treatment_detail/${treatment.treatmentId}"
                )
                if (treatment.familyId.isNotBlank()) {
                    notifyFamilyMembers(
                        mensaje = notifMsg,
                        treatmentId = treatment.treatmentId,
                        type = "treatment_update",
                        targetRoute = "treatment_detail/${treatment.treatmentId}",
                        overrideFamilyId = treatment.familyId,
                        overrideTreatment = treatment
                    )
                }
                currentFamilyId = prevFamId
                if (_uiState.value.currentTreatment?.treatmentId == treatment.treatmentId) {
                    val refreshed = repository.getTreatment(treatment.treatmentId)
                    if (refreshed != null) {
                        _uiState.value = _uiState.value.copy(currentTreatment = refreshed)
                    }
                }
                viewModelScope.launch(Dispatchers.IO) { repository.syncDeviceReminders(context) }
                loadTreatments()
                onDone()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun deleteTreatment(treatmentId: String) {
        viewModelScope.launch {
            try {
                val treatment = _uiState.value.currentTreatment ?: repository.getTreatment(treatmentId)
                repository.deleteTreatment(treatmentId)
                if (treatment?.familyId?.isNotBlank() == true) {
                    val actorUid = repository.getCurrentUserId() ?: ""
                    val userName = repository.getUserName(actorUid)
                    notifyFamilyMembers(
                        mensaje = "$userName eliminó el tratamiento ${treatment.nombre}",
                        treatmentId = treatmentId,
                        type = "treatment_update",
                        targetRoute = "treatments",
                        overrideFamilyId = treatment.familyId,
                        overrideTreatment = treatment
                    )
                }
                loadTreatments()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    // ─── MEDICATION CRUD ────────────────────────────────
    // --- TREATMENT LIFECYCLE ---
    fun finalizeTreatment(
        treatmentId: String,
        effectiveDate: String,
        reason: String,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        runStatusOperation(onDone) {
            repository.finalizeTreatment(treatmentId, effectiveDate, reason)
        }
    }

    fun suspendTreatment(
        treatmentId: String,
        fromDate: String,
        untilDate: String,
        indefinite: Boolean,
        reason: String,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        runStatusOperation(onDone) {
            repository.suspendTreatment(treatmentId, fromDate, untilDate, indefinite, reason)
        }
    }

    fun reactivateTreatment(
        treatmentId: String,
        reactivationDate: String,
        reason: String = "",
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        runStatusOperation(onDone) {
            repository.reactivateTreatment(treatmentId, reactivationDate, reason)
        }
    }

    fun reopenTreatment(
        treatmentId: String,
        reopeningDate: String,
        reason: String,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        runStatusOperation(onDone) {
            repository.reopenTreatment(treatmentId, reopeningDate, reason)
        }
    }

    fun unlinkTreatmentFromFamily(
        treatmentId: String,
        reason: String = "",
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        runStatusOperation(onDone) {
            repository.unlinkTreatmentFromFamily(treatmentId, reason)
        }
    }

    fun loadTreatmentSharePrep(
        treatmentId: String,
        targetFamilyId: String,
        onDone: (Result<TreatmentSharePrep>) -> Unit
    ) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                repository.loadTreatmentSharePrep(treatmentId, targetFamilyId)
            }
            onDone(res)
        }
    }

    fun linkTreatmentToFamily(
        treatmentId: String,
        familyId: String,
        medicationSharePlan: List<MedicationSharePlanItem> = emptyList(),
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        runStatusOperation(onDone) {
            repository.linkTreatmentToFamily(treatmentId, familyId, medicationSharePlan)
        }
    }

    fun shareTreatmentWithFamily(
        treatmentId: String,
        targetFamily: Family,
        note: String = "",
        medicationSharePlan: List<MedicationSharePlanItem> = emptyList(),
        onDone: (Result<String>) -> Unit = {}
    ) {
        if (processingStatusOperation) return
        processingStatusOperation = true
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                repository.shareOrRequestTreatmentWithFamily(treatmentId, targetFamily, note, medicationSharePlan)
            }
            if (result.isSuccess) {
                val tid = _uiState.value.currentTreatment?.treatmentId
                if (!tid.isNullOrBlank()) loadTreatment(tid)?.join() else loadTreatments()
                _uiState.value = _uiState.value.copy(error = null)
            } else {
                _uiState.value = _uiState.value.copy(
                    error = result.exceptionOrNull()?.message ?: str(R.string.vm_tr_share_err)
                )
            }
            processingStatusOperation = false
            onDone(result)
        }
    }

    fun saveTreatmentWithOptionalShare(
        treatment: Treatment,
        targetFamily: Family?,
        shareNote: String = "",
        onDone: (String?) -> Unit = {}
    ) {
        saveTreatment(treatment) {
            if (targetFamily != null && treatment.familyId.isBlank()) {
                shareTreatmentWithFamily(
                    treatmentId = treatment.treatmentId,
                    targetFamily = targetFamily,
                    note = shareNote
                ) { shareRes ->
                    onDone(shareRes.getOrNull() ?: shareRes.exceptionOrNull()?.message)
                }
            } else {
                onDone(null)
            }
        }
    }

    fun respondToTreatmentShareRequest(
        request: TreatmentShareRequest,
        approve: Boolean,
        rejectionReason: String = "",
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        runStatusOperation(onDone) {
            repository.respondToTreatmentShareRequest(request, approve, rejectionReason)
        }
    }

    fun cancelTreatmentShareRequest(
        request: TreatmentShareRequest,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        runStatusOperation(onDone) {
            repository.cancelTreatmentShareRequest(request)
        }
    }

    private fun runStatusOperation(
        onDone: (Result<Unit>) -> Unit,
        operation: suspend () -> Result<Unit>
    ) {
        if (processingStatusOperation) return
        processingStatusOperation = true
        viewModelScope.launch {
            val result = try {
                operation()
            } catch (e: Exception) {
                Result.failure(e)
            }
            if (result.isSuccess) {
                val tid = _uiState.value.currentTreatment?.treatmentId
                if (!tid.isNullOrBlank()) {
                    loadTreatment(tid)?.join()
                } else {
                    loadTreatments()
                }
                _uiState.value = _uiState.value.copy(error = null)
            } else {
                _uiState.value = _uiState.value.copy(
                    error = result.exceptionOrNull()?.message ?: str(R.string.vm_tr_op_err)
                )
            }
            processingStatusOperation = false
            onDone(result)
        }
    }

    suspend fun saveMedicationResult(
        medication: TreatmentMedication,
        isNew: Boolean = false,
        reloadAfter: Boolean = true,
        sendNotifications: Boolean = true
    ): Result<Unit> {
        return try {
            val treatment = repository.getTreatment(medication.treatmentId)
            val currentUid = repository.getCurrentUserId() ?: ""
            if (treatment != null && treatment.familyId.isBlank() &&
                !com.feliz.medfamilia.util.TreatmentPolicies.canManage(treatment, currentUid)
            ) {
                val msg = str(R.string.vm_tr_only_owner_meds)
                _uiState.value = _uiState.value.copy(error = msg)
                return Result.failure(SecurityException(msg))
            }
            if (treatment != null &&
                !com.feliz.medfamilia.util.TreatmentPolicies.canEdit(treatment)
            ) {
                val msg = str(
                    R.string.vm_tr_locked_meds_fmt,
                    AppLocaleManager.localizedStatusLabel(lctx(), treatment.estado).lowercase(AppLocaleManager.activeLocale())
                )
                _uiState.value = _uiState.value.copy(error = msg)
                return Result.failure(IllegalStateException(msg))
            }
            repository.saveTreatmentMedication(medication, isNew = isNew)
            if (sendNotifications) {
                val targetTreatment = treatment ?: _uiState.value.currentTreatment
                val famId = targetTreatment?.familyId.orEmpty().ifBlank { medication.familyId }
                val actorUid = repository.getCurrentUserId() ?: ""
                val userName = repository.getUserName(actorUid)
                val medAddedMsg = "$userName añadió el medicamento ${medication.nombre} al tratamiento ${targetTreatment?.nombre ?: ""}"
                addNotification(
                    mensaje = medAddedMsg,
                    treatmentId = medication.treatmentId,
                    medicationId = medication.medicationId,
                    type = "treatment_update",
                    targetRoute = "treatment_detail/${medication.treatmentId}"
                )
                if (famId.isNotBlank()) {
                    notifyFamilyMembers(
                        mensaje = medAddedMsg,
                        treatmentId = medication.treatmentId,
                        medicationId = medication.medicationId,
                        type = "treatment_update",
                        targetRoute = "treatment_detail/${medication.treatmentId}",
                        overrideFamilyId = famId,
                        overrideTreatment = targetTreatment
                    )
                }
            }
            if (reloadAfter) {
                refreshTreatmentAfterMedicationSave(medication.treatmentId)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(error = e.message)
            Result.failure(e)
        }
    }

    /**
     * Recarga el tratamiento (medicamentos, horarios, registros de hoy y progreso) y sincroniza
     * recordatorios después de guardar tanto el enlace del medicamento como sus horarios.
     */
    suspend fun refreshTreatmentAfterMedicationSave(treatmentId: String) {
        loadTreatment(treatmentId)?.join()
        withContext(Dispatchers.IO) {
            runCatching { repository.syncDeviceReminders(context) }
        }
    }

    fun saveMedication(medication: TreatmentMedication, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            if (saveMedicationResult(medication).isSuccess) {
                onDone()
            }
        }
    }

    fun deleteMedication(medicationId: String, treatmentId: String) {
        viewModelScope.launch {
            try {
                val medName = _uiState.value.medicationNames[medicationId]
                    ?: _uiState.value.medications.find { it.medicationId == medicationId }?.nombre
                    ?: "Medicamento"
                val targetTreatment = _uiState.value.currentTreatment ?: repository.getTreatment(treatmentId)
                val famId = targetTreatment?.familyId.orEmpty()
                NotificationHelper.cancelAllAlarms(context, medicationId)
                repository.deleteTreatmentMedication(medicationId, famId.ifBlank { null }, preserveInInventory = true)
                if (famId.isNotBlank()) {
                    val userName = repository.getUserName(repository.getCurrentUserId() ?: "")
                    notifyFamilyMembers(
                        mensaje = "$userName quitó el medicamento $medName del tratamiento ${targetTreatment?.nombre ?: ""}",
                        treatmentId = treatmentId,
                        medicationId = medicationId,
                        type = "treatment_update",
                        targetRoute = "treatment_detail/$treatmentId",
                        overrideFamilyId = famId,
                        overrideTreatment = targetTreatment
                    )
                }
                viewModelScope.launch(Dispatchers.IO) { repository.syncDeviceReminders(context) }
                loadTreatment(treatmentId)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    // ─── STOCK ──────────────────────────────────────────
    fun updateStockCantidad(medicationId: String, cantidad: Double, treatmentId: String) {
        viewModelScope.launch {
            if (!NetworkUtils.checkConnection(context)) return@launch
            try {
                repository.updateTreatmentMedicationStock(medicationId, cantidad)
                val updated = _uiState.value.medicationCantidades.toMutableMap()
                updated[medicationId] = cantidad
                _uiState.value = _uiState.value.copy(medicationCantidades = updated)
                val nombre = com.feliz.medfamilia.util.MedicationDisplay.name(null, _uiState.value.medicationNames[medicationId])
                val userName = repository.getUserName(repository.getCurrentUserId() ?: "")
                val msg = "$userName ajustó stock de $nombre en ${_uiState.value.currentTreatment?.nombre ?: treatmentId}"
                addNotification(
                    mensaje = msg,
                    treatmentId = treatmentId,
                    medicationId = medicationId,
                    type = "stock",
                    targetRoute = "stock"
                )
                if (currentFamilyId.isNotBlank()) {
                    notifyFamilyMembers(
                        mensaje = msg,
                        treatmentId = treatmentId,
                        medicationId = medicationId,
                        type = "stock",
                        targetRoute = "stock"
                    )
                }
                checkLowStock(medicationId, nombre, treatmentId)
                loadStockMovements(treatmentId)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun toggleStock(medicationId: String, medicationName: String, treatmentId: String) {
        viewModelScope.launch {
            try {
                val userId = repository.getCurrentUserId() ?: return@launch
                val userName = repository.getUserName(userId)
                val hora = DateTimeUtils.getCurrentTimeString()
                val mensaje = "$userName gestionó stock de $medicationName en ${_uiState.value.currentTreatment?.nombre ?: treatmentId} a las $hora"
                addNotification(
                    mensaje = mensaje,
                    treatmentId = treatmentId,
                    medicationId = medicationId,
                    type = "stock",
                    targetRoute = "stock"
                )
                if (currentFamilyId.isNotBlank()) {
                    notifyFamilyMembers(
                        mensaje = mensaje,
                        treatmentId = treatmentId,
                        medicationId = medicationId,
                        type = "stock",
                        targetRoute = "stock"
                    )
                }
            } catch (e: Exception) {
                Log.e("TreatmentVM", "toggleStock failed for $medicationId", e)
            }
        }
    }

    private fun checkLowStock(medicationId: String, nombre: String, treatmentId: String) {
        val cantidad = _uiState.value.medicationCantidades[medicationId] ?: return
        val treatmentName = _uiState.value.currentTreatment?.nombre ?: ""
        val msg = when {
            cantidad <= 0.0 -> "$nombre en $treatmentName se ha agotado"
            cantidad <= 5.0 -> {
                val cantStr = if (cantidad % 1.0 == 0.0) cantidad.toInt().toString() else cantidad.toString()
                "$nombre en $treatmentName tiene stock bajo ($cantStr restantes)"
            }
            else -> return
        }
        addNotification(
            mensaje = msg,
            treatmentId = treatmentId,
            medicationId = medicationId,
            type = "stock",
            targetRoute = "stock"
        )
        if (currentFamilyId.isNotBlank()) {
            viewModelScope.launch {
                notifyFamilyMembers(
                    mensaje = msg,
                    treatmentId = treatmentId,
                    medicationId = medicationId,
                    type = "stock",
                    targetRoute = "stock"
                )
            }
        }
        NotificationHelper.showStockNotification(
            context = context,
            mensaje = msg,
            familyId = currentFamilyId,
            treatmentId = treatmentId,
            medicationId = medicationId
        )
    }

    // ─── DAILY LOGS ─────────────────────────────────────
    fun dismissPrivateInventoryConfirm() {
        _uiState.value = _uiState.value.copy(pendingPrivateInventoryConfirm = null)
    }

    fun confirmPrivateInventoryDose() {
        val pending = _uiState.value.pendingPrivateInventoryConfirm ?: return
        _uiState.value = _uiState.value.copy(pendingPrivateInventoryConfirm = null)
        markAsTaken(
            log = pending.log,
            treatmentId = pending.treatmentId,
            customHoraReal = pending.customHoraReal,
            offScheduleReason = pending.offScheduleReason,
            confirmWithoutStockUpdate = true
        )
    }

    fun markAsTaken(
        log: MedicationLog,
        treatmentId: String,
        customHoraReal: String? = null,
        offScheduleReason: String? = null,
        confirmWithoutStockUpdate: Boolean = false
    ) {
        if (processingLogId == log.logId) return
        processingLogId = log.logId
        viewModelScope.launch {
            if (com.feliz.medfamilia.util.DoseAutoClosurePolicy.shouldLockActions(log)) {
                processingLogId = null
                _uiState.value = _uiState.value.copy(error = str(R.string.vm_dose_expired_24h))
                return@launch
            }
            val userId = repository.getCurrentUserId() ?: run { processingLogId = null; return@launch }
            val horaReal = customHoraReal?.takeIf { it.isNotBlank() }
                ?.let { DateTimeUtils.normalizeHourMinute(it) ?: it.trim() }
                ?: (DateTimeUtils.normalizeHourMinute(DateTimeUtils.getCurrentTimeString())
                    ?: DateTimeUtils.getCurrentTimeString())
            val fueraDeHorario = DateTimeUtils.isOutsideScheduleWindow(
                fechaLog = log.fecha,
                horaReal = horaReal,
                horaProgramada = log.horaProgramada,
                ventanaInicio = log.horaProgramada,
                ventanaFin = log.ventanaFin
            )
            val cleanReason = if (fueraDeHorario) offScheduleReason?.trim()?.takeIf { it.isNotBlank() } else null
            if (fueraDeHorario && cleanReason == null) {
                processingLogId = null
                _uiState.value = _uiState.value.copy(
                    error = str(R.string.vm_home_off_sched_reason_req)
                )
                return@launch
            }
            val dosis = _uiState.value.medicationDoseAmounts[log.medicationId] ?: 0.0
            val medAccessible = _uiState.value.medicationInventoryAccessible[log.medicationId] != false
            if (!medAccessible && !confirmWithoutStockUpdate) {
                val medName = com.feliz.medfamilia.util.MedicationDisplay.name(
                    log.medicationName,
                    _uiState.value.medicationNames[log.medicationId]
                )
                processingLogId = null
                _uiState.value = _uiState.value.copy(
                    pendingPrivateInventoryConfirm = PendingPrivateInventoryDoseConfirm(
                        log = log,
                        treatmentId = treatmentId,
                        medicationName = medName,
                        customHoraReal = horaReal,
                        offScheduleReason = cleanReason
                    )
                )
                return@launch
            }
            if (!NetworkUtils.checkConnection(context)) {
                val queued = com.feliz.medfamilia.util.OfflineDoseQueueStore.enqueue(
                    context,
                    com.feliz.medfamilia.util.PendingDoseAction(
                        actionId = java.util.UUID.randomUUID().toString(),
                        ownerUid = userId,
                        logId = log.logId,
                        treatmentId = treatmentId,
                        medicationId = log.medicationId,
                        familyId = log.familyId,
                        medicationName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, _uiState.value.medicationNames[log.medicationId]),
                        fecha = log.fecha,
                        horaProgramada = log.horaProgramada,
                        scheduledAtMillis = com.feliz.medfamilia.util.DoseAutoClosurePolicy.effectiveScheduledAtMillis(log) ?: 0L,
                        actionType = com.feliz.medfamilia.util.OfflineDoseActionType.MARK_TAKEN,
                        horaReal = horaReal,
                        fueraDeHorario = fueraDeHorario,
                        razon = cleanReason.orEmpty(),
                        doseAmount = dosis,
                        isTreatmentMedication = true
                    )
                )
                processingLogId = null
                _uiState.value = _uiState.value.copy(
                    offlineDoseActions = queued,
                    error = str(R.string.vm_dose_queued_offline)
                )
                return@launch
            }
            try {
                val currentUserName = _uiState.value.userNames[userId] ?: repository.getUserName(userId)
                val takeResult = try {
                    repository.markAsTakenAtomic(
                        logId = log.logId,
                        horaReal = horaReal,
                        userId = userId,
                        fueraDeHorario = fueraDeHorario,
                        razonFueraHorario = cleanReason,
                        doseAmount = dosis,
                        isTreatmentMedication = true,
                        responsibleUserName = currentUserName,
                        confirmWithoutStockUpdate = confirmWithoutStockUpdate
                    )
                } catch (e: FirebaseRepository.PrivateInventoryConfirmationRequiredException) {
                    processingLogId = null
                    _uiState.value = _uiState.value.copy(
                        pendingPrivateInventoryConfirm = PendingPrivateInventoryDoseConfirm(
                            log = log,
                            treatmentId = treatmentId,
                            medicationName = e.medicationName,
                            customHoraReal = horaReal,
                            offScheduleReason = cleanReason
                        )
                    )
                    return@launch
                } catch (e: FirebaseRepository.DoseAlreadyMarkedException) {
                    processingLogId = null
                    _uiState.value = _uiState.value.copy(
                        error = str(
                            R.string.vm_home_already_marked_fmt,
                            _uiState.value.userNames[e.markedByUid] ?: str(R.string.vm_home_another_user)
                        )
                    )
                    reloadLogs(treatmentId)
                    return@launch
                }

                val updatedCant = _uiState.value.medicationCantidades.toMutableMap()
                if (takeResult.newStock != null) {
                    updatedCant[log.medicationId] = takeResult.newStock
                    if (takeResult.inventoryItemId.isNotBlank()) {
                        _uiState.value.medicationInventoryIds.forEach { (linkId, invId) ->
                            if (invId == takeResult.inventoryItemId) {
                                updatedCant[linkId] = takeResult.newStock
                            }
                        }
                    }
                }
                val updatedLogs = _uiState.value.logs.map {
                    if (it.logId == log.logId) takeResult.log else it
                }
                val updatedHistLogs = _uiState.value.historicalLogs.map {
                    if (it.logId == log.logId) takeResult.log else it
                }
                val updatedNames = _uiState.value.userNames.toMutableMap()
                updatedNames[userId] = currentUserName
                _uiState.value = _uiState.value.copy(
                    logs = updatedLogs,
                    historicalLogs = updatedHistLogs,
                    medicationCantidades = updatedCant,
                    userNames = updatedNames
                )

                if (takeResult.inventoryPrivate) {
                    _uiState.value = _uiState.value.copy(error = str(R.string.vm_dose_taken_private_inv))
                } else if (takeResult.actualDeducted > 1e-6) {
                    val nombre = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, _uiState.value.medicationNames[log.medicationId])
                    checkLowStock(log.medicationId, nombre, treatmentId)
                }

                NotificationHelper.cancelDoseAlarms(
                    context = context,
                    medicationId = log.medicationId,
                    treatmentId = treatmentId,
                    date = log.fecha,
                    scheduleId = log.scheduleId,
                    horaProgramada = log.horaProgramada
                )
                val medName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, _uiState.value.medicationNames[log.medicationId])
                val extraMotivo = cleanReason?.let { " · Fuera de horario ($it)" } ?: ""
                val notif = if (currentFamilyId.isNotBlank()) "$currentUserName administró $medName a las $horaReal$extraMotivo" else "Se administró $medName$extraMotivo"
                addNotification(
                    mensaje = notif,
                    treatmentId = treatmentId,
                    medicationId = log.medicationId,
                    patientId = "paciente_principal",
                    logId = log.logId,
                    type = "dose_taken",
                    targetRoute = "treatment_home/$treatmentId"
                )
                if (currentFamilyId.isNotBlank()) {
                    notifyFamilyMembers(
                        mensaje = notif,
                        treatmentId = treatmentId,
                        medicationId = log.medicationId,
                        patientId = "paciente_principal",
                        logId = log.logId,
                        type = "dose_taken",
                        targetRoute = "treatment_home/$treatmentId"
                    )
                }
                NotificationHelper.showTakenNotification(
                    context, currentUserName, medName, horaReal, currentFamilyId,
                    treatmentId, "paciente_principal", log.medicationId
                )
                refreshProgressAndCheckCompletion(treatmentId, allowAutoComplete = true)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
            processingLogId = null
        }
    }

    fun markRazon(log: MedicationLog, razon: String, treatmentId: String) {
        if (processingLogId == log.logId) return
        processingLogId = log.logId
        viewModelScope.launch {
            if (com.feliz.medfamilia.util.DoseAutoClosurePolicy.shouldLockActions(log)) {
                processingLogId = null
                _uiState.value = _uiState.value.copy(error = str(R.string.vm_dose_expired_24h))
                return@launch
            }
            val userId = repository.getCurrentUserId() ?: run { processingLogId = null; return@launch }
            if (!NetworkUtils.checkConnection(context)) {
                val queued = com.feliz.medfamilia.util.OfflineDoseQueueStore.enqueue(
                    context,
                    com.feliz.medfamilia.util.PendingDoseAction(
                        actionId = java.util.UUID.randomUUID().toString(),
                        ownerUid = userId,
                        logId = log.logId,
                        treatmentId = treatmentId,
                        medicationId = log.medicationId,
                        familyId = log.familyId,
                        medicationName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, _uiState.value.medicationNames[log.medicationId]),
                        fecha = log.fecha,
                        horaProgramada = log.horaProgramada,
                        scheduledAtMillis = com.feliz.medfamilia.util.DoseAutoClosurePolicy.effectiveScheduledAtMillis(log) ?: 0L,
                        actionType = com.feliz.medfamilia.util.OfflineDoseActionType.MARK_NOT_TAKEN,
                        razon = razon,
                        isTreatmentMedication = true
                    )
                )
                processingLogId = null
                _uiState.value = _uiState.value.copy(
                    offlineDoseActions = queued,
                    error = str(R.string.vm_dose_queued_offline)
                )
                return@launch
            }
            try {
                repository.updateLogRazon(log.logId, razon)
                val updatedLogs = _uiState.value.logs.map {
                    if (it.logId == log.logId) it.copy(estado = "olvidado", razon = razon, userId = userId, missedSource = com.feliz.medfamilia.util.DoseAutoClosurePolicy.MISSED_SOURCE_MANUAL) else it
                }
                val updatedHistLogs = _uiState.value.historicalLogs.map {
                    if (it.logId == log.logId) it.copy(estado = "olvidado", razon = razon, userId = userId, missedSource = com.feliz.medfamilia.util.DoseAutoClosurePolicy.MISSED_SOURCE_MANUAL) else it
                }
                _uiState.value = _uiState.value.copy(logs = updatedLogs, historicalLogs = updatedHistLogs)

                recordMovement(treatmentId, log.medicationId, "no_tomado", 0.0, log.logId)
                loadStockMovements(treatmentId)

                NotificationHelper.cancelDoseAlarms(
                    context = context,
                    medicationId = log.medicationId,
                    treatmentId = treatmentId,
                    date = log.fecha,
                    scheduleId = log.scheduleId,
                    horaProgramada = log.horaProgramada
                )

                val userName = repository.getUserName(userId)
                val medName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, _uiState.value.medicationNames[log.medicationId])
                val noTomadoMsg = if (currentFamilyId.isNotBlank()) "$userName reportó que $medName no fue tomado. Razón: $razon" else "Se marcó como no administrado $medName - $razon"
                addNotification(
                    mensaje = noTomadoMsg,
                    treatmentId = treatmentId,
                    medicationId = log.medicationId,
                    patientId = "paciente_principal",
                    logId = log.logId,
                    type = "dose_missed",
                    targetRoute = "treatment_home/$treatmentId"
                )
                if (currentFamilyId.isNotBlank()) {
                    notifyFamilyMembers(
                        mensaje = noTomadoMsg,
                        treatmentId = treatmentId,
                        medicationId = log.medicationId,
                        patientId = "paciente_principal",
                        logId = log.logId,
                        type = "dose_missed",
                        targetRoute = "treatment_home/$treatmentId"
                    )
                }
                NotificationHelper.showNotTakenNotification(
                    context, userName, medName, razon, currentFamilyId,
                    treatmentId, "paciente_principal", log.medicationId
                )
                refreshProgressAndCheckCompletion(treatmentId, allowAutoComplete = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
            processingLogId = null
        }
    }

    fun undoMark(log: MedicationLog, treatmentId: String, reason: String) {
        if (processingLogId == log.logId) return
        val currentState = log.estado.lowercase()
        if (currentState != "tomado" && currentState != "olvidado" && currentState != "no_tomado") {
            _uiState.value = _uiState.value.copy(error = str(R.string.vm_home_revert_only_marked))
            return
        }
        val cleanReason = com.feliz.medfamilia.util.DoseJustificationPolicy.validateMandatoryReason(reason)
            .getOrElse {
                _uiState.value = _uiState.value.copy(error = str(R.string.crev_reason_err_empty))
                return
            }
        if (com.feliz.medfamilia.util.DoseAutoClosurePolicy.shouldLockActions(log)) {
            _uiState.value = _uiState.value.copy(error = str(R.string.vm_dose_expired_24h))
            return
        }
        processingLogId = log.logId
        viewModelScope.launch {
            val dose = _uiState.value.medicationDoseAmounts[log.medicationId] ?: 0.0
            val userId = repository.getCurrentUserId() ?: run { processingLogId = null; return@launch }
            if (!NetworkUtils.checkConnection(context)) {
                val queued = com.feliz.medfamilia.util.OfflineDoseQueueStore.enqueue(
                    context,
                    com.feliz.medfamilia.util.PendingDoseAction(
                        actionId = java.util.UUID.randomUUID().toString(),
                        ownerUid = userId,
                        logId = log.logId,
                        treatmentId = treatmentId,
                        medicationId = log.medicationId,
                        familyId = log.familyId,
                        medicationName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, _uiState.value.medicationNames[log.medicationId]),
                        fecha = log.fecha,
                        horaProgramada = log.horaProgramada,
                        scheduledAtMillis = com.feliz.medfamilia.util.DoseAutoClosurePolicy.effectiveScheduledAtMillis(log) ?: 0L,
                        actionType = com.feliz.medfamilia.util.OfflineDoseActionType.UNDO,
                        razon = cleanReason,
                        doseAmount = dose,
                        isTreatmentMedication = true
                    )
                )
                processingLogId = null
                _uiState.value = _uiState.value.copy(
                    offlineDoseActions = queued,
                    error = str(R.string.vm_dose_queued_offline)
                )
                return@launch
            }
            try {
                val reversal = repository.reverseMedicationLogAtomic(
                    logId = log.logId,
                    doseAmount = dose,
                    isTreatmentMedication = true,
                    reason = cleanReason,
                    expectedPreviousEstado = currentState
                )

                if (reversal.newStock != null) {
                    val updatedCant = _uiState.value.medicationCantidades.toMutableMap()
                    updatedCant[log.medicationId] = reversal.newStock
                    if (reversal.inventoryItemId.isNotBlank()) {
                        _uiState.value.medicationInventoryIds.forEach { (linkId, invId) ->
                            if (invId == reversal.inventoryItemId) {
                                updatedCant[linkId] = reversal.newStock
                            }
                        }
                    }
                    _uiState.value = _uiState.value.copy(medicationCantidades = updatedCant)
                }
                if (reversal.legacyStockUnknown) {
                    _uiState.value = _uiState.value.copy(
                        error = str(R.string.vm_home_revert_legacy_no_stock)
                    )
                }

                val medName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, _uiState.value.medicationNames[log.medicationId])
                val reason = reversal.reason.takeIf { it.isNotBlank() }?.let { " Motivo: $it" } ?: ""
                val msg = "REVERSIÓN DE MEDICAMENTO\n${reversal.actorName} modificó el registro de administración de $medName para ${reversal.patientName}.\nEstado anterior: ${reversal.previousState}. Nuevo estado: ${reversal.newState}. Fecha: ${reversal.date}. Hora: ${reversal.time}.$reason"
                val targetRoute = "treatment_home/$treatmentId"

                addNotification(
                    mensaje = msg,
                    treatmentId = treatmentId,
                    medicationId = log.medicationId,
                    patientId = "paciente_principal",
                    logId = log.logId,
                    type = "dose_reversal",
                    targetRoute = targetRoute
                )
                if (currentFamilyId.isNotBlank()) {
                    notifyFamilyMembers(
                        mensaje = msg,
                        treatmentId = treatmentId,
                        medicationId = log.medicationId,
                        patientId = "paciente_principal",
                        logId = log.logId,
                        type = "dose_reversal",
                        targetRoute = targetRoute
                    )
                }

                NotificationHelper.showReversalNotification(
                    context = context,
                    patientName = reversal.patientName,
                    medicationName = medName,
                    previousState = reversal.previousState,
                    newState = reversal.newState,
                    actorName = reversal.actorName,
                    date = reversal.date,
                    time = reversal.time,
                    reason = reversal.reason,
                    familyId = currentFamilyId,
                    treatmentId = treatmentId,
                    medicationId = log.medicationId,
                    logId = log.logId
                )

                reloadLogs(treatmentId)
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { repository.syncDeviceReminders(context) }
                }
                if (_uiState.value.historicalDate.isNotBlank() && _uiState.value.historicalDate == log.fecha) {
                    loadHistoricalLogs(treatmentId, _uiState.value.historicalDate)
                }
                loadStockMovements(treatmentId)
                refreshProgressAndCheckCompletion(
                    treatmentId,
                    allowAutoComplete = reversal.newState == "TOMADO"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
            processingLogId = null
        }
    }

    private suspend fun notifyFamilyMembers(
        mensaje: String,
        treatmentId: String,
        medicationId: String = "",
        patientId: String = "paciente_principal",
        logId: String = "",
        type: String = "generic",
        targetRoute: String = "",
        overrideFamilyId: String? = null,
        overrideTreatment: Treatment? = null
    ) {
        val familyId = overrideFamilyId?.ifBlank { currentFamilyId } ?: currentFamilyId
        val currentUserId = repository.getCurrentUserId() ?: return
        if (familyId.isBlank()) return
        val resolvedRoute = targetRoute.ifBlank {
            if (treatmentId.isNotBlank()) "treatment_home/$treatmentId" else "notifications"
        }
        try {
            val family = repository.getFamily(familyId)
            val treatment = overrideTreatment
                ?: _uiState.value.currentTreatment?.takeIf { it.treatmentId == treatmentId }
                ?: if (treatmentId.isNotBlank()) repository.getTreatment(treatmentId) else null
            val members = repository.getFamilyMembers(familyId)
            val recipients = if (family != null) {
                com.feliz.medfamilia.util.FamilyPermissionsPolicy.filterAuthorizedNotificationRecipients(
                    family = family,
                    members = members,
                    treatment = treatment,
                    actorUid = currentUserId
                )
            } else {
                members.filter { it.uid != currentUserId }
            }
            recipients.forEach { member ->
                val notif = com.feliz.medfamilia.data.model.AppNotification(
                    id = java.util.UUID.randomUUID().toString(),
                    userId = member.uid,
                    familyId = familyId,
                    treatmentId = treatmentId,
                    medicationId = medicationId,
                    patientId = patientId,
                    logId = logId,
                    type = type,
                    targetRoute = resolvedRoute,
                    mensaje = mensaje,
                    fecha = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
                    hora = com.feliz.medfamilia.util.DateTimeUtils.getCurrentTimeString(),
                    leido = false,
                    createdAt = System.currentTimeMillis()
                )
                repository.saveNotification(notif)
            }
        } catch (e: Exception) {
            Log.e("TreatmentVM", "notifyFamilyMembers failed for familyId=$familyId", e)
        }
    }

    private fun addNotification(
        mensaje: String,
        treatmentId: String = "",
        medicationId: String = "",
        patientId: String = "paciente_principal",
        logId: String = "",
        type: String = "generic",
        targetRoute: String = ""
    ) {
        val userId = repository.getCurrentUserId() ?: ""
        val familyId = currentFamilyId
        val resolvedRoute = targetRoute.ifBlank {
            if (treatmentId.isNotBlank()) "treatment_home/$treatmentId" else "notifications"
        }
        val notifId = java.util.UUID.randomUUID().toString()
        NotificationHistory.add(mensaje, userId, familyId, treatmentId, type, resolvedRoute, medicationId, patientId, logId, id = notifId)
        com.feliz.medfamilia.util.FamilyMedicationNotifier.markLocallyHandled(notifId)
        val notification = com.feliz.medfamilia.data.model.AppNotification(
            id = notifId,
            userId = userId,
            familyId = familyId,
            treatmentId = treatmentId,
            medicationId = medicationId,
            patientId = patientId,
            logId = logId,
            type = type,
            targetRoute = resolvedRoute,
            mensaje = mensaje,
            fecha = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
            hora = com.feliz.medfamilia.util.DateTimeUtils.getCurrentTimeString(),
            leido = false,
            createdAt = System.currentTimeMillis()
        )
        viewModelScope.launch { repository.saveNotification(notification) }
    }

    // ─── HISTORICAL LOGS ──────────────────────────────
    fun loadHistoricalLogs(treatmentId: String, date: String) {
        viewModelScope.launch {
            try {
                val rawLogs = repository.getTreatmentLogsForDate(treatmentId, date, currentFamilyId)
                val logs = if (NetworkUtils.checkConnection(context)) {
                    repository.autoCloseOverdueLogs(rawLogs)
                } else rawLogs
                val medNames = mutableMapOf<String, String>()
                for (log in logs) {
                    val med = _uiState.value.medications.find { it.medicationId == log.medicationId }
                    medNames[log.medicationId] = log.medicationName.ifBlank { med?.nombre ?: "" }
                }
                val missingMedIds = logs.map { it.medicationId }
                    .filter { it.isNotBlank() && medNames[it].isNullOrBlank() }.distinct()
                if (missingMedIds.isNotEmpty()) {
                    repository.getTreatmentMedicationsByIds(missingMedIds).forEach { (id, m) ->
                        medNames[id] = m.nombre
                    }
                }
                _uiState.value = _uiState.value.copy(
                    historicalDate = date,
                    historicalLogs = logs,
                    medicationNames = medNames
                )
            } catch (e: Exception) {
                Log.e("TreatmentVM", "loadHistoricalLogs failed for $treatmentId/$date", e)
            }
        }
    }

    fun navigateHistoricalDate(treatmentId: String, direction: Int) {
        val current = _uiState.value.historicalDate
        if (current.isBlank()) return
        try {
            val date = java.time.LocalDate.parse(current)
            val newDate = date.plusDays(direction.toLong())
            loadHistoricalLogs(treatmentId, newDate.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd")))
        } catch (e: Exception) {
            Log.e("TreatmentVM", "navigateHistoricalDate failed for $current", e)
        }
    }

    // ─── STOCK MOVEMENTS ────────────────────────────────
    fun loadStockMovements(treatmentId: String) {
        viewModelScope.launch {
            try {
                val movements = repository.getStockMovements(treatmentId)
                _uiState.value = _uiState.value.copy(stockMovements = movements)
            } catch (e: Exception) {
                Log.e("TreatmentVM", "loadStockMovements failed for $treatmentId", e)
            }
        }
    }

    private suspend fun recordMovement(treatmentId: String, medicationId: String, accion: String, cantidad: Double, logId: String = "") {
        try {
            val userId = repository.getCurrentUserId() ?: return
            val userName = repository.getUserName(userId)
            val resolvedFamilyId = _uiState.value.currentTreatment?.familyId ?: currentFamilyId
            val movement = StockMovement(
                movementId = UUID.randomUUID().toString(),
                familyId = resolvedFamilyId,
                treatmentId = treatmentId,
                medicationId = medicationId,
                medicationName = com.feliz.medfamilia.util.MedicationDisplay.name(null, _uiState.value.medicationNames[medicationId]),
                fecha = DateTimeUtils.getTodayString(),
                hora = DateTimeUtils.getCurrentTimeString(),
                accion = accion,
                cantidadModificada = cantidad,
                usuarioResponsable = userName,
                logId = logId,
                userId = userId,
                tipoMovimiento = when (accion) {
                    "reversion" -> "ENTRADA"
                    else -> "SALIDA"
                },
                observaciones = when (accion) {
                    "no_tomado" -> "Marcado como no tomado (sin cambio en existencias)."
                    "reversion" -> "Reversión de administración registrada."
                    else -> ""
                },
                timestampMillis = System.currentTimeMillis()
            )
            repository.addStockMovement(movement)
        } catch (e: Exception) {
            Log.e("TreatmentVM", "recordMovement failed for $treatmentId/$medicationId", e)
        }
    }

    fun dismissCompletionCelebration() {
        _uiState.value = _uiState.value.copy(completedTreatmentEvent = null)
    }

    private suspend fun evaluateAutoCompletion(treatmentId: String) {
        val completion = withContext(Dispatchers.IO) {
            repository.checkAndCompleteTreatment(treatmentId)
        } ?: return

        _uiState.value.medications.forEach { med ->
            NotificationHelper.cancelAllAlarms(context, med.medicationId)
        }

        val updatedList = _uiState.value.treatments.map { existing ->
            if (existing.treatmentId == treatmentId) completion.treatment else existing
        }
        cachedComplianceInputs[treatmentId]?.let { prevInput ->
            cachedComplianceInputs = cachedComplianceInputs + (treatmentId to prevInput.copy(treatment = completion.treatment))
        }
        val updatedInputsForCompletion = if (updatedList.isNotEmpty()) {
            updatedList.map { tr ->
                cachedComplianceInputs[tr.treatmentId]?.copy(treatment = tr)
                    ?: TreatmentComplianceInput(treatment = tr)
            }
        } else emptyList()
        val updatedSummary = if (updatedInputsForCompletion.isNotEmpty()) {
            TreatmentProgressCalculator.calculateCompliance(updatedInputsForCompletion)
        } else _uiState.value.homeComplianceSummary
        val updatedTodaySummary = if (updatedInputsForCompletion.isNotEmpty()) {
            TreatmentProgressCalculator.calculateTodayCompliance(updatedInputsForCompletion)
        } else _uiState.value.homeTodayComplianceSummary
        val (trMedsTotal, trMedsActive) = if (updatedInputsForCompletion.isNotEmpty()) {
            computeHomeTreatmentMedCounts(updatedInputsForCompletion)
        } else (_uiState.value.homeTreatmentMedsCount to _uiState.value.homeActiveTreatmentMedsCount)
        _uiState.value = _uiState.value.copy(
            currentTreatment = completion.treatment,
            currentProgress = completion.progress,
            treatments = updatedList,
            treatmentProgressMap = _uiState.value.treatmentProgressMap + (treatmentId to completion.progress),
            homeComplianceSummary = updatedSummary,
            homeTodayComplianceSummary = updatedTodaySummary,
            homeTreatmentMedsCount = trMedsTotal,
            homeActiveTreatmentMedsCount = trMedsActive,
            completedTreatmentEvent = completion.treatment
        )
    }

    private suspend fun refreshProgressAndCheckCompletion(
        treatmentId: String,
        allowAutoComplete: Boolean
    ) {
        val treatment = _uiState.value.currentTreatment?.takeIf { it.treatmentId == treatmentId }
            ?: _uiState.value.treatments.firstOrNull { it.treatmentId == treatmentId }
            ?: repository.getTreatment(treatmentId)
            ?: return
        val complianceInput = withContext(Dispatchers.IO) {
            repository.loadTreatmentComplianceInput(treatment)
        }
        val progress = TreatmentProgressCalculator.calculate(
            treatment = complianceInput.treatment,
            medications = complianceInput.medications,
            schedulesByMedication = complianceInput.schedulesByMedication,
            plansByMedication = complianceInput.plansByMedication,
            logs = complianceInput.logs,
            adminLogs = complianceInput.adminLogs
        )
        cachedComplianceInputs = cachedComplianceInputs + (treatmentId to complianceInput)
        val treatmentsList = _uiState.value.treatments
        val orderedRefreshInputs = if (treatmentsList.isNotEmpty()) {
            treatmentsList.map { tr ->
                cachedComplianceInputs[tr.treatmentId]?.copy(treatment = tr)
                    ?: TreatmentComplianceInput(treatment = tr)
            }
        } else emptyList()
        val updatedSummary = if (orderedRefreshInputs.isNotEmpty()) {
            TreatmentProgressCalculator.calculateCompliance(orderedRefreshInputs)
        } else _uiState.value.homeComplianceSummary
        val updatedTodaySummary = if (orderedRefreshInputs.isNotEmpty()) {
            TreatmentProgressCalculator.calculateTodayCompliance(orderedRefreshInputs)
        } else _uiState.value.homeTodayComplianceSummary
        val (trMedsTotal, trMedsActive) = if (orderedRefreshInputs.isNotEmpty()) {
            computeHomeTreatmentMedCounts(orderedRefreshInputs)
        } else (_uiState.value.homeTreatmentMedsCount to _uiState.value.homeActiveTreatmentMedsCount)
        _uiState.value = _uiState.value.copy(
            currentProgress = progress,
            treatmentProgressMap = _uiState.value.treatmentProgressMap + (treatmentId to progress),
            homeComplianceSummary = updatedSummary,
            homeTodayComplianceSummary = updatedTodaySummary,
            homeTreatmentMedsCount = trMedsTotal,
            homeActiveTreatmentMedsCount = trMedsActive
        )
        if (allowAutoComplete && progress.hasReached100Percent) {
            evaluateAutoCompletion(treatmentId)
        }
    }
}
