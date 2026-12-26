package com.feliz.medfamilia.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.NetworkUtils
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.NotificationHistory
import com.feliz.medfamilia.util.SettingsManager
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

data class HomeUiState(
    val isConnected: Boolean = true,
    val isLoading: Boolean = false,
    val user: User? = null,
    val logs: List<MedicationLog> = emptyList(),
    val medications: List<Medication> = emptyList(),
    val medicationNames: Map<String, String> = emptyMap(),
    val medicationDoses: Map<String, String> = emptyMap(),
    val medicationDoseAmounts: Map<String, Double> = emptyMap(),
    val medicationStock: Map<String, Boolean> = emptyMap(),
    val medicationTipos: Map<String, String> = emptyMap(),
    val medicationCantidades: Map<String, Double> = emptyMap(),
    val medicationSchedules: Map<String, List<MedicationSchedule>> = emptyMap(),
    val userNames: Map<String, String> = emptyMap(),
    val hasFamily: Boolean = false,
    val personalLogs: List<MedicationLog> = emptyList(),
    val familyLogs: List<MedicationLog> = emptyList(),
    val familyPermissionsMap: Map<String, EffectiveFamilyPermissionContext> = emptyMap(),
    val completedTreatmentEvent: com.feliz.medfamilia.data.model.Treatment? = null,
    val offlineDoseActions: List<com.feliz.medfamilia.util.PendingDoseAction> = emptyList(),
    val error: String? = null
)

private data class LoadResult(
    val familyId: String,
    val hasFamily: Boolean,
    val user: User?,
    val medications: List<Medication>,
    val logs: List<MedicationLog>,
    val personalLogs: List<MedicationLog>,
    val familyLogs: List<MedicationLog>,
    val names: Map<String, String>,
    val stock: Map<String, Boolean>,
    val tipos: Map<String, String>,
    val cantidades: Map<String, Double>,
    val doses: Map<String, String>,
    val doseAmounts: Map<String, Double>,
    val schedules: Map<String, List<MedicationSchedule>>,
    val userNames: Map<String, String>,
    val familyPermissionsMap: Map<String, EffectiveFamilyPermissionContext>
)

class HomeViewModel(private val context: Context) : ViewModel() {

    private val repository = FirebaseRepository()

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState

    private var currentPatientId: String = ""
    private var currentFamilyId: String = ""
    private var loadDataJob: Job? = null
    private var realtimeRegistration: ListenerRegistration? = null
    private var realtimeDebounceJob: Job? = null
    private var lastRealtimeSignature: String = ""
    private var processingLogId: String? = null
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
                    if (currentPatientId.isNotBlank()) {
                        loadData(currentPatientId, silent = true)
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
                    .filter { it.status == com.feliz.medfamilia.util.OfflineDoseStatus.PENDING && !it.isTreatmentMedication }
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
                                    isTreatmentMedication = false
                                )
                            }
                            com.feliz.medfamilia.util.OfflineDoseActionType.MARK_NOT_TAKEN -> {
                                repository.updateLogRazon(item.logId, item.razon)
                            }
                            com.feliz.medfamilia.util.OfflineDoseActionType.UNDO -> {
                                repository.reverseMedicationLogAtomic(
                                    logId = item.logId,
                                    doseAmount = item.doseAmount,
                                    isTreatmentMedication = false,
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
        realtimeDebounceJob?.cancel()
        runCatching { realtimeRegistration?.remove() }
        realtimeRegistration = null
    }

    private fun syncHomeRealtimeObserver(
        permsMap: Map<String, EffectiveFamilyPermissionContext>,
        medIds: List<String>
    ) {
        val uid = repository.getCurrentUserId().orEmpty()
        if (uid.isBlank()) return
        val permKeys = permsMap.keys.sorted().joinToString(",") { fid ->
            val p = permsMap[fid]?.permissions
            "$fid:${permsMap[fid]?.isPrimaryAdmin}:${p?.medView}:${p?.stockView}:${p?.medViewHistory}:${p?.treatView}"
        }
        val medSignature = medIds.filter { it.isNotBlank() }.distinct().sorted().joinToString(",")
        val sig = "$uid|$permKeys|$medSignature"
        if (sig == lastRealtimeSignature && realtimeRegistration != null) return
        lastRealtimeSignature = sig
        runCatching { realtimeRegistration?.remove() }
        realtimeRegistration = repository.observeHomeMedicationChanges(
            familyPermissions = permsMap,
            medicationIds = medIds.distinct().sorted(),
            onChanged = {
                val targetPatient = currentPatientId
                if (targetPatient.isNotBlank()) {
                    realtimeDebounceJob?.cancel()
                    realtimeDebounceJob = viewModelScope.launch {
                        delay(300)
                        loadData(targetPatient, silent = true)
                    }
                }
            }
        )
    }

    fun loadData(patientId: String, silent: Boolean = false) {
        currentPatientId = patientId
        val alreadyLoaded = _uiState.value.user != null && _uiState.value.medications.isNotEmpty()
        loadDataJob?.cancel()
        loadDataJob = viewModelScope.launch {
            val connected = NetworkUtils.checkConnection(context)
            if (!connected) {
                refreshOfflineQueueState()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isConnected = false
                )
                return@launch
            }
            if (!silent && !alreadyLoaded) {
                _uiState.value = _uiState.value.copy(isLoading = true, isConnected = true)
            }
            try {
                val userId = repository.getCurrentUserId()
                if (userId == null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = str(R.string.vm_err_unauthenticated)
                    )
                    return@launch
                }

                val data = withContext(Dispatchers.IO) {
                    val familyId = repository.getUserFamilyId()
                    val families = runCatching { repository.getUserFamilies() }.getOrDefault(emptyList())
                    val hasFamily = familyId.isNotBlank() || families.isNotEmpty()
                    val user = repository.getUser(userId)
                    val personalMeds = repository.getMedications(patientId, "")
                    val familyIdsToLoad = (listOf(familyId) + families.map { it.familyId })
                        .filter { it.isNotBlank() }
                        .distinct()
                    val familyMeds = familyIdsToLoad.flatMap { fid ->
                        repository.getMedications(patientId, fid)
                    }
                    val medications = (personalMeds + familyMeds).distinctBy { it.medicationId }
                    val personalDailyLogs = repository.getOrCreateDailyLogs(patientId, "")
                    val familyDailyLogs = familyIdsToLoad.flatMap { fid ->
                        repository.getOrCreateDailyLogs(patientId, fid)
                    }
                    val rawLogs = (personalDailyLogs + familyDailyLogs)
                        .distinctBy { it.logId }
                        .sortedBy { it.horaProgramada }
                    val logs = repository.autoCloseOverdueLogs(rawLogs)
                    val personalLogs = logs.filter { it.familyId.isBlank() }
                    val familyLogs = logs.filter { it.familyId.isNotBlank() }

                    val names = medications.associate { it.medicationId to it.nombre }.toMutableMap()
                    // Resolver nombres de registros historicos aunque el medicamento ya este archivado.
                    logs.forEach { log ->
                        if (log.medicationName.isNotBlank() && log.medicationId !in names) {
                            names[log.medicationId] = log.medicationName
                        }
                    }
                    val missingMedIds = logs.map { it.medicationId }
                        .filter { it.isNotBlank() && it !in names }.distinct()
                    if (missingMedIds.isNotEmpty()) {
                        repository.getMedicationsByIds(missingMedIds).forEach { (id, m) ->
                            names[id] = m.nombre
                        }
                    }
                    val stock = medications.associate { it.medicationId to it.stockDisponible }
                    val tipos = medications.associate { it.medicationId to it.tipo }
                    val cantidades = medications.associate { it.medicationId to it.stockCantidad }

                    val medIds = medications.map { it.medicationId }
                    val allSchedules = repository.getSchedulesForMedications(
                        medicationIds = medIds,
                        familyIdByMedId = medications.associate { it.medicationId to it.familyId }
                    )

                    val doses = medications.associate { med ->
                        val schedule = allSchedules[med.medicationId]?.firstOrNull()
                        med.medicationId to if (schedule != null) {
                            val dosisText = if (schedule.dosis % 1.0 == 0.0)
                                schedule.dosis.toInt().toString()
                            else
                                schedule.dosis.toString()
                            "$dosisText ${med.tipo}"
                        } else ""
                    }
                    val doseAmounts = medications.associate { med ->
                        val schedule = allSchedules[med.medicationId]?.firstOrNull()
                        med.medicationId to (schedule?.dosis ?: 0.0)
                    }

                    val userIds = logs.mapNotNull { it.userId }.filter { it.isNotEmpty() }.distinct()
                    val userNames = repository.getUserNames(userIds)
                    val permsMap = repository.getAllMyFamilyPermissions().toMutableMap()
                    if (familyId.isNotBlank() && familyId !in permsMap) {
                        permsMap[familyId] = repository.getEffectiveFamilyPermissions(familyId, userId)
                    }

                    LoadResult(familyId, hasFamily, user, medications, logs, personalLogs, familyLogs,
                        names, stock, tipos, cantidades, doses, doseAmounts, allSchedules, userNames, permsMap)
                }

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isConnected = connected,
                    user = data.user,
                    logs = data.logs,
                    medications = data.medications,
                    medicationNames = data.names,
                    medicationDoses = data.doses,
                    medicationDoseAmounts = data.doseAmounts,
                    medicationStock = data.stock,
                    medicationTipos = data.tipos,
                    medicationCantidades = data.cantidades,
                    medicationSchedules = data.schedules,
                    userNames = data.userNames,
                    hasFamily = data.hasFamily,
                    personalLogs = data.personalLogs,
                    familyLogs = data.familyLogs,
                    familyPermissionsMap = data.familyPermissionsMap,
                    offlineDoseActions = com.feliz.medfamilia.util.OfflineDoseQueueStore.listForUser(context, userId),
                    error = null
                )
                syncOfflineDoseQueue()
                currentFamilyId = data.familyId
                syncHomeRealtimeObserver(
                    permsMap = data.familyPermissionsMap,
                    medIds = data.medications.map { it.medicationId }
                )
                viewModelScope.launch(Dispatchers.IO) {
                    repository.syncDeviceReminders(context)
                }
            } catch (e: CancellationException) {
                _uiState.value = _uiState.value.copy(isLoading = false)
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error loading data", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message
                )
            }
        }
    }

    fun markAsTaken(log: MedicationLog, customHoraReal: String? = null, offScheduleReason: String? = null) {
        if (processingLogId == log.logId) return
        processingLogId = log.logId
        Log.d("HomeViewModel", "markAsTaken: ${log.medicationId}")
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
            if (!NetworkUtils.checkConnection(context)) {
                val queued = com.feliz.medfamilia.util.OfflineDoseQueueStore.enqueue(
                    context,
                    com.feliz.medfamilia.util.PendingDoseAction(
                        actionId = java.util.UUID.randomUUID().toString(),
                        ownerUid = userId,
                        logId = log.logId,
                        treatmentId = log.treatmentId,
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
                        isTreatmentMedication = false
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
                        isTreatmentMedication = false,
                        responsibleUserName = currentUserName
                    )
                } catch (e: FirebaseRepository.DoseAlreadyMarkedException) {
                    processingLogId = null
                    val freshLog = runCatching { repository.getLogById(log.logId) }.getOrNull()
                    _uiState.value = _uiState.value.copy(
                        logs = if (freshLog != null) _uiState.value.logs.map { if (it.logId == log.logId) freshLog else it } else _uiState.value.logs,
                        error = str(
                            R.string.vm_home_already_marked_fmt,
                            _uiState.value.userNames[e.markedByUid] ?: str(R.string.vm_home_another_user)
                        )
                    )
                    return@launch
                }

                val updatedCant = _uiState.value.medicationCantidades.toMutableMap()
                if (takeResult.newStock != null) {
                    updatedCant[log.medicationId] = takeResult.newStock
                }
                val updatedLogs = _uiState.value.logs.map {
                    if (it.logId == log.logId) takeResult.log else it
                }
                val updatedUserNames = _uiState.value.userNames.toMutableMap()
                updatedUserNames[userId] = currentUserName

                _uiState.value = _uiState.value.copy(
                    logs = updatedLogs,
                    medicationCantidades = updatedCant,
                    userNames = updatedUserNames
                )
                if (takeResult.actualDeducted > 1e-6) {
                    checkLowStock(log.medicationId, com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, _uiState.value.medicationNames[log.medicationId]))
                }

                NotificationHelper.cancelDoseAlarms(
                    context = context,
                    medicationId = log.medicationId,
                    treatmentId = log.treatmentId,
                    date = log.fecha,
                    scheduleId = log.scheduleId,
                    horaProgramada = log.horaProgramada
                )

                val medName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, _uiState.value.medicationNames[log.medicationId])
                val extraMotivo = cleanReason?.let { " · Fuera de horario ($it)" } ?: ""
                val notifMensaje = if (log.familyId.isNotBlank()) "$currentUserName administró $medName a las $horaReal$extraMotivo" else "Se administró $medName$extraMotivo"
                addNotification(
                    notifMensaje,
                    log.familyId,
                    log.treatmentId,
                    log.medicationId,
                    "paciente_principal",
                    log.logId,
                    "dose_taken"
                )

                if (log.familyId.isNotBlank()) {
                    notifyFamilyMembers(notifMensaje, log.familyId, log.treatmentId, log.medicationId, "paciente_principal", log.logId, "dose_taken")
                }

                NotificationHelper.showTakenNotification(
                    context = context,
                    userName = currentUserName,
                    medicationName = medName,
                    hora = horaReal,
                    familyId = log.familyId,
                    treatmentId = log.treatmentId,
                    patientId = "paciente_principal",
                    medicationId = log.medicationId
                )

                if (log.treatmentId.isNotBlank()) {
                    val completion = withContext(Dispatchers.IO) {
                        repository.checkAndCompleteTreatment(log.treatmentId)
                    }
                    if (completion != null) {
                        _uiState.value = _uiState.value.copy(
                            completedTreatmentEvent = completion.treatment
                        )
                    }
                }

            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
            processingLogId = null
        }
    }

    fun markRazon(log: MedicationLog, razon: String) {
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
                        treatmentId = log.treatmentId,
                        medicationId = log.medicationId,
                        familyId = log.familyId,
                        medicationName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, _uiState.value.medicationNames[log.medicationId]),
                        fecha = log.fecha,
                        horaProgramada = log.horaProgramada,
                        scheduledAtMillis = com.feliz.medfamilia.util.DoseAutoClosurePolicy.effectiveScheduledAtMillis(log) ?: 0L,
                        actionType = com.feliz.medfamilia.util.OfflineDoseActionType.MARK_NOT_TAKEN,
                        razon = razon,
                        isTreatmentMedication = false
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
                    if (it.logId == log.logId) it.copy(
                        estado = "olvidado",
                        razon = razon,
                        userId = userId
                    ) else it
                }
                _uiState.value = _uiState.value.copy(logs = updatedLogs)

                NotificationHelper.cancelDoseAlarms(
                    context = context,
                    medicationId = log.medicationId,
                    treatmentId = log.treatmentId,
                    date = log.fecha,
                    scheduleId = log.scheduleId,
                    horaProgramada = log.horaProgramada
                )

                val currentUserName = _uiState.value.userNames[userId] ?: repository.getUserName(userId)
                val medicationName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, _uiState.value.medicationNames[log.medicationId])
                val notifMensaje = if (log.familyId.isNotBlank()) "$currentUserName reportó que $medicationName no fue tomado. Razón: $razon" else "Se marcó como no administrado $medicationName - $razon"
                addNotification(
                    notifMensaje,
                    log.familyId,
                    log.treatmentId,
                    log.medicationId,
                    "paciente_principal",
                    log.logId,
                    "dose_missed"
                )
                if (log.familyId.isNotBlank()) {
                    notifyFamilyMembers(notifMensaje, log.familyId, log.treatmentId, log.medicationId, "paciente_principal", log.logId, "dose_missed")
                }
                NotificationHelper.showNotTakenNotification(
                    context, currentUserName, medicationName, razon, log.familyId,
                    log.treatmentId, "paciente_principal", log.medicationId
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
            processingLogId = null
        }
    }

    fun undoMark(log: MedicationLog, patientId: String, reason: String) {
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
            _uiState.value = _uiState.value.copy(
                error = str(R.string.vm_dose_expired_24h)
            )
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
                        treatmentId = log.treatmentId,
                        medicationId = log.medicationId,
                        familyId = log.familyId,
                        medicationName = com.feliz.medfamilia.util.MedicationDisplay.name(log.medicationName, _uiState.value.medicationNames[log.medicationId]),
                        fecha = log.fecha,
                        horaProgramada = log.horaProgramada,
                        scheduledAtMillis = com.feliz.medfamilia.util.DoseAutoClosurePolicy.effectiveScheduledAtMillis(log) ?: 0L,
                        actionType = com.feliz.medfamilia.util.OfflineDoseActionType.UNDO,
                        razon = cleanReason,
                        doseAmount = dose,
                        isTreatmentMedication = false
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
                    isTreatmentMedication = false,
                    reason = cleanReason,
                    expectedPreviousEstado = currentState
                )

                if (reversal.newStock != null) {
                    val updatedCant = _uiState.value.medicationCantidades.toMutableMap()
                    updatedCant[log.medicationId] = reversal.newStock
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
                val targetRoute = if (log.treatmentId.isNotBlank()) "treatment_home/${log.treatmentId}" else "home"

                addNotification(
                    msg,
                    log.familyId,
                    log.treatmentId,
                    log.medicationId,
                    "paciente_principal",
                    log.logId,
                    "dose_reversal",
                    targetRoute
                )
                if (log.familyId.isNotBlank()) {
                    notifyFamilyMembers(
                        msg,
                        log.familyId,
                        log.treatmentId,
                        log.medicationId,
                        "paciente_principal",
                        log.logId,
                        "dose_reversal",
                        targetRoute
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
                    familyId = log.familyId,
                    treatmentId = log.treatmentId,
                    medicationId = log.medicationId,
                    logId = log.logId
                )

                loadData(patientId)
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { repository.syncDeviceReminders(context) }
                }
                if (reversal.newState == "TOMADO" && log.treatmentId.isNotBlank()) {
                    val completion = withContext(Dispatchers.IO) {
                        repository.checkAndCompleteTreatment(log.treatmentId)
                    }
                    if (completion != null) {
                        _uiState.value = _uiState.value.copy(
                            completedTreatmentEvent = completion.treatment
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
            processingLogId = null
        }
    }

    fun updateStockCantidad(medicationId: String, cantidad: Double) {
        Log.d("HomeViewModel", "updateStockCantidad: $medicationId cantidad=$cantidad")
        viewModelScope.launch {
            if (!NetworkUtils.checkConnection(context)) {
                _uiState.value = _uiState.value.copy(
                    error = str(R.string.vm_home_offline_stock)
                )
                return@launch
            }
            try {
                repository.updateStockCantidad(medicationId, cantidad)
                val updated = _uiState.value.medicationCantidades.toMutableMap()
                updated[medicationId] = cantidad
                _uiState.value = _uiState.value.copy(medicationCantidades = updated)
                checkLowStock(medicationId, com.feliz.medfamilia.util.MedicationDisplay.name(null, _uiState.value.medicationNames[medicationId]))
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun deleteMedication(medicationId: String, patientId: String) {
        Log.d("HomeViewModel", "deleteMedication: $medicationId")
        viewModelScope.launch {
            if (!NetworkUtils.checkConnection(context)) {
                _uiState.value = _uiState.value.copy(
                    error = str(R.string.vm_home_offline_delete_med)
                )
                return@launch
            }
            try {
                NotificationHelper.cancelAllAlarms(context, medicationId)
                repository.deleteMedication(medicationId)
                // Se retira de la vista operativa; el historial permanece en Firestore.
                val updatedMeds = _uiState.value.medications.filter { it.medicationId != medicationId }
                val updatedLogs = _uiState.value.logs.filter { it.medicationId != medicationId }
                _uiState.value = _uiState.value.copy(
                    medications = updatedMeds,
                    logs = updatedLogs
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun toggleStock(medicationId: String, disponible: Boolean) {
        Log.d("HomeViewModel", "toggleStock: $medicationId disponible=$disponible")
        viewModelScope.launch {
            if (!NetworkUtils.checkConnection(context)) {
                _uiState.value = _uiState.value.copy(
                    error = str(R.string.vm_home_offline_stock)
                )
                return@launch
            }
            try {
                repository.updateStock(medicationId, disponible)
                val updatedStock = _uiState.value.medicationStock.toMutableMap()
                updatedStock[medicationId] = disponible
                _uiState.value = _uiState.value.copy(medicationStock = updatedStock)

                val userId = repository.getCurrentUserId() ?: return@launch
                val userName = _uiState.value.userNames[userId] ?: repository.getUserName(userId)
                val medicationName = com.feliz.medfamilia.util.MedicationDisplay.name(null, _uiState.value.medicationNames[medicationId])
                val hora = DateTimeUtils.getCurrentTimeString()

                val mensaje = if (disponible) {
                    checkLowStock(medicationId, medicationName)
                    "$userName marcó como repuesto $medicationName a las $hora"
                } else {
                    "$medicationName fue marcado como agotado por $userName a las $hora"
                }
                addNotification(
                    mensaje = mensaje,
                    medicationId = medicationId,
                    type = "stock",
                    targetRoute = "stock"
                )
                NotificationHelper.showStockNotification(
                    context = context,
                    mensaje = mensaje,
                    medicationId = medicationId
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun dismissCompletionCelebration() {
        _uiState.value = _uiState.value.copy(completedTreatmentEvent = null)
    }

    private fun addNotification(
        mensaje: String,
        familyId: String = "",
        treatmentId: String = "",
        medicationId: String = "",
        patientId: String = "paciente_principal",
        logId: String = "",
        type: String = "generic",
        targetRoute: String = ""
    ) {
        viewModelScope.launch {
            val userId = repository.getCurrentUserId() ?: ""
            val effectiveFamilyId = if (familyId.isNotBlank()) familyId else ""
            val resolvedRoute = targetRoute.ifBlank {
                when {
                    treatmentId.isNotBlank() -> "treatment_home/$treatmentId"
                    else -> "notifications"
                }
            }
            val notifId = java.util.UUID.randomUUID().toString()
            NotificationHistory.add(mensaje, userId, effectiveFamilyId, treatmentId, type, resolvedRoute, medicationId, patientId, logId, id = notifId)
            com.feliz.medfamilia.util.FamilyMedicationNotifier.markLocallyHandled(notifId)
            val notif = com.feliz.medfamilia.data.model.AppNotification(
                id = notifId,
                userId = userId,
                familyId = effectiveFamilyId,
                treatmentId = treatmentId,
                medicationId = medicationId,
                patientId = patientId,
                logId = logId,
                type = type,
                targetRoute = resolvedRoute,
                mensaje = mensaje,
                fecha = DateTimeUtils.getTodayString(),
                hora = DateTimeUtils.getCurrentTimeString(),
                leido = false,
                createdAt = System.currentTimeMillis()
            )
            repository.saveNotification(notif)
        }
    }

    private suspend fun notifyFamilyMembers(
        mensaje: String,
        familyId: String,
        treatmentId: String = "",
        medicationId: String = "",
        patientId: String = "paciente_principal",
        logId: String = "",
        type: String = "generic",
        targetRoute: String = ""
    ) {
        if (familyId.isBlank()) return
        val currentUserId = repository.getCurrentUserId() ?: return
        val resolvedRoute = targetRoute.ifBlank {
            when {
                treatmentId.isNotBlank() -> "treatment_home/$treatmentId"
                else -> "notifications"
            }
        }
        try {
            val family = repository.getFamily(familyId)
            val treatment = if (treatmentId.isNotBlank()) repository.getTreatment(treatmentId) else null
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
                    fecha = DateTimeUtils.getTodayString(),
                    hora = DateTimeUtils.getCurrentTimeString(),
                    leido = false,
                    createdAt = System.currentTimeMillis()
                )
                repository.saveNotification(notif)
            }
        } catch (e: Exception) {
            Log.e("HomeViewModel", "notifyFamilyMembers failed for familyId=$familyId", e)
        }
    }

    private fun checkLowStock(medicationId: String, nombre: String) {
        val cantidad = _uiState.value.medicationCantidades[medicationId] ?: return
        val tipo = _uiState.value.medicationTipos[medicationId] ?: ""
        if (tipo == "pastilla" && cantidad <= 5.0 && cantidad > 0.0) {
            val cantInt = if (cantidad % 1.0 == 0.0) cantidad.toInt().toString() else cantidad.toString()
            addNotification(
                mensaje = "Stock bajo: $nombre ($cantInt $tipo restantes)",
                medicationId = medicationId,
                type = "stock",
                targetRoute = "stock"
            )
        }
    }
}