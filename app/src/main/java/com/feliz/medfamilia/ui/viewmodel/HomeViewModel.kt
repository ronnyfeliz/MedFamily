package com.feliz.medfamilia.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.NetworkUtils
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.NotificationHistory
import com.feliz.medfamilia.util.SettingsManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
    val userNames: Map<String, String> = emptyMap(),
    val hasFamily: Boolean = false,
    val personalLogs: List<MedicationLog> = emptyList(),
    val familyLogs: List<MedicationLog> = emptyList(),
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
    val userNames: Map<String, String>
)

class HomeViewModel(private val context: Context) : ViewModel() {

    private val repository = FirebaseRepository()

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState

    private var currentPatientId: String = ""
    private var currentFamilyId: String = ""
    private var loadDataJob: Job? = null
    private val stockChangeTracker = mutableMapOf<String, Double>()
    private var processingLogId: String? = null

    fun loadData(patientId: String) {
        currentPatientId = patientId
        val alreadyLoaded = _uiState.value.user != null && _uiState.value.medications.isNotEmpty()
        loadDataJob?.cancel()
        loadDataJob = viewModelScope.launch {
            val connected = NetworkUtils.checkConnection(context)
            if (!connected) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isConnected = false
                )
                return@launch
            }
            if (!alreadyLoaded) {
                _uiState.value = _uiState.value.copy(isLoading = true, isConnected = true)
            }
            try {
                val userId = repository.getCurrentUserId()
                if (userId == null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = "Usuario no autenticado"
                    )
                    return@launch
                }

                val data = withContext(Dispatchers.IO) {
                    val familyId = repository.getUserFamilyId()
                    val hasFamily = familyId.isNotBlank()
                    val user = repository.getUser(userId)
                    val personalMeds = repository.getMedications(patientId, "")
                    val familyMeds = if (hasFamily) repository.getMedications(patientId, familyId) else emptyList()
                    val medications = personalMeds + familyMeds
                    val logs = repository.getOrCreateDailyLogs(patientId, "")
                    val personalLogs = logs.filter { it.familyId.isBlank() }
                    val familyLogs = logs.filter { it.familyId.isNotBlank() && it.familyId == familyId }

                    val names = medications.associate { it.medicationId to it.nombre }
                    val stock = medications.associate { it.medicationId to it.stockDisponible }
                    val tipos = medications.associate { it.medicationId to it.tipo }
                    val cantidades = medications.associate { it.medicationId to it.stockCantidad }

                    val medIds = medications.map { it.medicationId }
                    val allSchedules = repository.getSchedulesForMedications(medIds)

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

                    LoadResult(familyId, hasFamily, user, medications, logs, personalLogs, familyLogs,
                        names, stock, tipos, cantidades, doses, doseAmounts, userNames)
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
                    userNames = data.userNames,
                    hasFamily = data.hasFamily,
                    personalLogs = data.personalLogs,
                    familyLogs = data.familyLogs,
                    error = null
                )
                currentFamilyId = data.familyId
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

    fun markAsTaken(log: MedicationLog) {
        if (processingLogId == log.logId) return
        processingLogId = log.logId
        Log.d("HomeViewModel", "markAsTaken: ${log.medicationId}")
        viewModelScope.launch {
            val isFamily = log.familyId.isNotBlank()
            val updatesStock = (_uiState.value.medicationDoseAmounts[log.medicationId] ?: 0.0) > 0 && (_uiState.value.medicationCantidades[log.medicationId] ?: 0.0) > 0
            val requiresInternet = isFamily || updatesStock
            if (requiresInternet && !NetworkUtils.checkConnection(context)) {
                processingLogId = null
                _uiState.value = _uiState.value.copy(
                    error = "Sin conexión. Se requiere internet para actualizar el stock o tratamientos grupales."
                )
                return@launch
            }
            try {
                val userId = repository.getCurrentUserId() ?: run { processingLogId = null; return@launch }

                try {
                    val currentLog = repository.getLogById(log.logId)
                    if (currentLog?.horaReal != null && currentLog.horaReal.isNotEmpty()) {
                        processingLogId = null
                        val updatedLogs = _uiState.value.logs.map {
                            if (it.logId == log.logId) currentLog else it
                        }
                        _uiState.value = _uiState.value.copy(
                            logs = updatedLogs,
                            error = "Este medicamento ya fue marcado por ${uiState.value.userNames[currentLog.userId] ?: "otro usuario"}"
                        )
                        return@launch
                    }
                } catch (e: Exception) {
                    Log.e("HomeViewModel", "getLogById failed for ${log.logId}", e)
                }

                val horaReal = DateTimeUtils.getCurrentTimeString()
                val fueraDeHorario = if (log.ventanaFin.isNotEmpty())
                    DateTimeUtils.isAfterWindow(log.fecha, horaReal, log.ventanaFin, log.horaProgramada)
                else
                    DateTimeUtils.isAfterWindow(log.fecha, horaReal, log.horaProgramada, log.horaProgramada)

                repository.markAsTaken(
                    logId = log.logId,
                    horaReal = horaReal,
                    userId = userId,
                    fueraDeHorario = fueraDeHorario
                )

                try {
                    val currentCantidad = _uiState.value.medicationCantidades[log.medicationId] ?: 0.0
                    val dosis = _uiState.value.medicationDoseAmounts[log.medicationId] ?: 0.0
                    if (dosis > 0 && currentCantidad > 0) {
                        val resta = minOf(dosis, currentCantidad)
                        val nuevaCantidad = currentCantidad - resta
                        repository.updateStockCantidad(log.medicationId, nuevaCantidad)
                        val updatedCant = _uiState.value.medicationCantidades.toMutableMap()
                        updatedCant[log.medicationId] = nuevaCantidad
                        _uiState.value = _uiState.value.copy(medicationCantidades = updatedCant)
                        stockChangeTracker[log.logId] = -resta
                        checkLowStock(log.medicationId, _uiState.value.medicationNames[log.medicationId] ?: log.medicationId.take(8))
                    }
                } catch (e: Exception) {
                    Log.e("HomeViewModel", "Stock update failed after markAsTaken", e)
                }

                val updatedLogs = _uiState.value.logs.map {
                    if (it.logId == log.logId) it.copy(
                        estado = "tomado",
                        horaReal = horaReal,
                        userId = userId,
                        fueraDeHorario = fueraDeHorario
                    ) else it
                }

                val currentUserName = _uiState.value.userNames[userId] ?: repository.getUserName(userId)
                val updatedUserNames = _uiState.value.userNames.toMutableMap()
                updatedUserNames[userId] = currentUserName

                _uiState.value = _uiState.value.copy(
                    logs = updatedLogs,
                    userNames = updatedUserNames
                )

                NotificationHelper.cancelAllAlarms(context, log.medicationId)

                val medName = _uiState.value.medicationNames[log.medicationId] ?: log.medicationId.take(8)
                val notifMensaje = if (log.familyId.isNotBlank()) "$currentUserName administró $medName a las $horaReal" else "Se administró $medName"
                addNotification(notifMensaje, log.familyId)

                if (log.familyId.isNotBlank()) {
                    notifyFamilyMembers(notifMensaje, log.familyId, log.treatmentId)
                }

                if (SettingsManager.areNotificationsEnabled()) {
                    NotificationHelper.showTakenNotification(
                        context = context,
                        userName = currentUserName,
                        medicationName = medName,
                        hora = horaReal,
                        familyId = log.familyId
                    )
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
            val isFamily = log.familyId.isNotBlank()
            if (isFamily && !NetworkUtils.checkConnection(context)) {
                processingLogId = null
                _uiState.value = _uiState.value.copy(
                    error = "Sin conexión. Se requiere internet para tratamientos grupales."
                )
                return@launch
            }
            try {
                val userId = repository.getCurrentUserId() ?: run { processingLogId = null; return@launch }
                repository.updateLogRazon(log.logId, razon)
                val updatedLogs = _uiState.value.logs.map {
                    if (it.logId == log.logId) it.copy(
                        estado = "olvidado",
                        razon = razon,
                        userId = userId
                    ) else it
                }
                _uiState.value = _uiState.value.copy(logs = updatedLogs)

                val currentUserName = _uiState.value.userNames[userId] ?: repository.getUserName(userId)
                val medicationName = _uiState.value.medicationNames[log.medicationId] ?: log.medicationId.take(8)
                val notifMensaje = if (log.familyId.isNotBlank()) "$currentUserName reportó que $medicationName no fue tomado. Razón: $razon" else "Se marcó como no administrado $medicationName - $razon"
                addNotification(notifMensaje, log.familyId)
                if (log.familyId.isNotBlank()) {
                    notifyFamilyMembers(notifMensaje, log.familyId, log.treatmentId)
                }
                if (SettingsManager.areNotificationsEnabled()) {
                    NotificationHelper.showNotTakenNotification(context, currentUserName, medicationName, razon, log.familyId)
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
            processingLogId = null
        }
    }

    fun undoMark(log: MedicationLog, patientId: String) {
        if (processingLogId == log.logId) return
        if (!DateTimeUtils.isWithin24Hours(log.fecha, log.horaReal, log.horaProgramada)) {
            _uiState.value = _uiState.value.copy(
                error = "La ventana de reversión ha expirado (máximo 24 horas desde la administración)."
            )
            return
        }
        processingLogId = log.logId
        Log.d("HomeViewModel", "undoMark: ${log.logId}")
        viewModelScope.launch {
            val isFamily = log.familyId.isNotBlank()
            val restoresStock = stockChangeTracker.containsKey(log.logId)
            val requiresInternet = isFamily || restoresStock
            if (requiresInternet && !NetworkUtils.checkConnection(context)) {
                processingLogId = null
                _uiState.value = _uiState.value.copy(
                    error = "Sin conexión. Se requiere internet para revertir stock o tratamientos grupales."
                )
                return@launch
            }
            try {
                val cambio = stockChangeTracker.remove(log.logId) ?: 0.0
                if (cambio < 0.0) {
                    val cantidadARestaurar = -cambio
                    val currentCantidad = _uiState.value.medicationCantidades[log.medicationId] ?: 0.0
                    val nuevaCantidad = currentCantidad + cantidadARestaurar
                    repository.updateStockCantidad(log.medicationId, nuevaCantidad)
                    val updatedCant = _uiState.value.medicationCantidades.toMutableMap()
                    updatedCant[log.medicationId] = nuevaCantidad
                    _uiState.value = _uiState.value.copy(medicationCantidades = updatedCant)
                }
                repository.resetLog(log.logId)
                val updatedLogs = _uiState.value.logs.map {
                    if (it.logId == log.logId) it.copy(horaReal = null, userId = "", estado = "pendiente") else it
                }
                _uiState.value = _uiState.value.copy(logs = updatedLogs)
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
                    error = "Sin conexión. No se puede actualizar el stock."
                )
                return@launch
            }
            try {
                repository.updateStockCantidad(medicationId, cantidad)
                val updated = _uiState.value.medicationCantidades.toMutableMap()
                updated[medicationId] = cantidad
                _uiState.value = _uiState.value.copy(medicationCantidades = updated)
                checkLowStock(medicationId, _uiState.value.medicationNames[medicationId] ?: medicationId)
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
                    error = "Sin conexión. No se puede eliminar el medicamento."
                )
                return@launch
            }
            try {
                repository.deleteMedication(medicationId)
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
                    error = "Sin conexión. No se puede actualizar el stock."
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
                val medicationName = _uiState.value.medicationNames[medicationId] ?: medicationId
                val hora = DateTimeUtils.getCurrentTimeString()

                val mensaje = if (disponible) {
                    checkLowStock(medicationId, medicationName)
                    "$userName marcó como repuesto $medicationName a las $hora"
                } else {
                    "$medicationName fue marcado como agotado por $userName a las $hora"
                }
                addNotification(mensaje)
                NotificationHelper.showStockNotification(context, mensaje)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    private fun addNotification(mensaje: String, familyId: String = "") {
        viewModelScope.launch {
            val userId = repository.getCurrentUserId() ?: ""
            val effectiveFamilyId = if (familyId.isNotBlank()) familyId else ""
            NotificationHistory.add(mensaje, userId, effectiveFamilyId)
            val notif = com.feliz.medfamilia.data.model.AppNotification(
                id = java.util.UUID.randomUUID().toString(),
                userId = userId,
                familyId = effectiveFamilyId,
                mensaje = mensaje,
                fecha = DateTimeUtils.getTodayString(),
                hora = DateTimeUtils.getCurrentTimeString(),
                leido = false
            )
            repository.saveNotification(notif)
        }
    }

    private suspend fun notifyFamilyMembers(mensaje: String, familyId: String, treatmentId: String = "") {
        if (familyId.isBlank()) return
        val currentUserId = repository.getCurrentUserId() ?: return
        try {
            val members = repository.getFamilyMembers(familyId)
            members.filter { it.uid != currentUserId }.forEach { member ->
                val notif = com.feliz.medfamilia.data.model.AppNotification(
                    id = java.util.UUID.randomUUID().toString(),
                    userId = member.uid,
                    familyId = familyId,
                    treatmentId = treatmentId,
                    mensaje = mensaje,
                    fecha = DateTimeUtils.getTodayString(),
                    hora = DateTimeUtils.getCurrentTimeString(),
                    leido = false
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
            addNotification("Stock bajo: $nombre ($cantInt $tipo restantes)")
        }
    }
}