package com.feliz.medfamilia.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.NetworkUtils
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.NotificationHistory
import com.feliz.medfamilia.util.SettingsManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class TreatmentUiState(
    val isLoading: Boolean = false,
    val treatments: List<Treatment> = emptyList(),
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
    val stockMovements: List<StockMovement> = emptyList(),
    val userNames: Map<String, String> = emptyMap(),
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
    val userNames: Map<String, String>
)

class TreatmentViewModel(private val context: Context) : ViewModel() {

    private val repository = FirebaseRepository()

    private val _uiState = MutableStateFlow(TreatmentUiState())
    val uiState: StateFlow<TreatmentUiState> = _uiState

    private var currentFamilyId: String = ""
    private var loadDataJob: Job? = null
    private val stockChangeTracker = mutableMapOf<String, Double>()
    private var processingLogId: String? = null

    fun loadTreatments() {
        viewModelScope.launch {
            if (!NetworkUtils.checkConnection(context)) return@launch
            val alreadyLoaded = _uiState.value.treatments.isNotEmpty()
            if (!alreadyLoaded) {
                _uiState.value = _uiState.value.copy(isLoading = true)
            }
            try {
                val data = withContext(Dispatchers.IO) {
                    val userId = repository.getCurrentUserId() ?: ""
                    val familyId = repository.getUserFamilyId()
                    val personal = repository.getPersonalTreatments(userId)
                    val family = if (familyId.isNotBlank()) repository.getTreatments(familyId) else emptyList()
                    val treatments = (personal + family).distinctBy { it.treatmentId }
                    val names = treatments.associate { it.treatmentId to it.nombre }
                    Triple(familyId, treatments, names)
                }
                currentFamilyId = data.first
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    treatments = data.second,
                    treatmentNames = data.third
                )
            } catch (e: CancellationException) {
                _uiState.value = _uiState.value.copy(isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, error = e.message)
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

                    val medications = repository.getTreatmentMedications(treatmentId)
                    val logs = repository.getOrCreateDailyTreatmentLogs(treatmentId, treatment.familyId)

                    val medNames = medications.associate { it.medicationId to it.nombre }
                    val medTipos = medications.associate { it.medicationId to it.tipo }
                    val medDoses = medications.associate { it.medicationId to it.cantidadPorToma }
                    val medCants = medications.associate { it.medicationId to it.stockActual }

                    val userIds = logs.mapNotNull { it.userId }.filter { it.isNotEmpty() }.distinct()
                    val userNames = repository.getUserNames(userIds)

                    TreatmentLoadResult(treatment.familyId, treatment, medications, logs, medNames, medTipos, medDoses, medCants, userNames)
                }

                if (result == null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = "Tratamiento no encontrado"
                    )
                    return@launch
                }
                currentFamilyId = result.familyId
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    currentTreatment = result.treatment,
                    medications = result.medications,
                    logs = result.logs,
                    medicationNames = result.medNames,
                    medicationTipos = result.medTipos,
                    medicationDoseAmounts = result.medDoses,
                    medicationCantidades = result.medCants,
                    userNames = result.userNames,
                    error = null
                )
                loadHistoricalLogs(treatmentId, DateTimeUtils.getTodayString())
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
                val logs = repository.getOrCreateDailyTreatmentLogs(treatmentId, familyId)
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
                if (treatment.familyId.isNotBlank()) {
                    val userName = repository.getUserName(repository.getCurrentUserId() ?: "")
                    val action = if (isNew) "creó" else "editó"
                    addNotification("$userName $action el tratamiento ${treatment.nombre}", treatment.treatmentId)
                    val members = repository.getFamilyMembers(treatment.familyId)
                    members.filter { it.uid != repository.getCurrentUserId() }.forEach { member ->
                        val notif = com.feliz.medfamilia.data.model.AppNotification(
                            id = java.util.UUID.randomUUID().toString(),
                            userId = member.uid,
                            familyId = treatment.familyId,
                            treatmentId = treatment.treatmentId,
                            mensaje = "$userName $action el tratamiento ${treatment.nombre}",
                            fecha = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
                            hora = com.feliz.medfamilia.util.DateTimeUtils.getCurrentTimeString(),
                            leido = false
                        )
                        repository.saveNotification(notif)
                    }
                }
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
                    val userName = repository.getUserName(repository.getCurrentUserId() ?: "")
                    val members = repository.getFamilyMembers(treatment!!.familyId)
                    members.filter { it.uid != repository.getCurrentUserId() }.forEach { member ->
                        val notif = com.feliz.medfamilia.data.model.AppNotification(
                            id = java.util.UUID.randomUUID().toString(),
                            userId = member.uid,
                            familyId = treatment.familyId,
                            treatmentId = treatmentId,
                            mensaje = "$userName eliminó el tratamiento ${treatment.nombre}",
                            fecha = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
                            hora = com.feliz.medfamilia.util.DateTimeUtils.getCurrentTimeString(),
                            leido = false
                        )
                        repository.saveNotification(notif)
                    }
                }
                loadTreatments()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    // ─── MEDICATION CRUD ────────────────────────────────
    fun saveMedication(medication: TreatmentMedication, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                repository.saveTreatmentMedication(medication)
                if (_uiState.value.currentTreatment?.familyId?.isNotBlank() == true) {
                    val userName = repository.getUserName(repository.getCurrentUserId() ?: "")
                    val members = repository.getFamilyMembers(_uiState.value.currentTreatment!!.familyId)
                    members.filter { it.uid != repository.getCurrentUserId() }.forEach { member ->
                        val notif = com.feliz.medfamilia.data.model.AppNotification(
                            id = java.util.UUID.randomUUID().toString(),
                            userId = member.uid,
                            familyId = _uiState.value.currentTreatment!!.familyId,
                            treatmentId = medication.treatmentId,
                            mensaje = "$userName añadió el medicamento ${medication.nombre} al tratamiento ${_uiState.value.currentTreatment?.nombre ?: ""}",
                            fecha = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
                            hora = com.feliz.medfamilia.util.DateTimeUtils.getCurrentTimeString(),
                            leido = false
                        )
                        repository.saveNotification(notif)
                    }
                }
                loadTreatment(medication.treatmentId)?.join()
                onDone()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun deleteMedication(medicationId: String, treatmentId: String) {
        viewModelScope.launch {
            try {
                val medName = _uiState.value.medicationNames[medicationId] ?: ""
                val deleteFamilyId = _uiState.value.currentTreatment?.familyId?.ifBlank { null }
                repository.deleteTreatmentMedication(medicationId, deleteFamilyId)
                if (_uiState.value.currentTreatment?.familyId?.isNotBlank() == true) {
                    val userName = repository.getUserName(repository.getCurrentUserId() ?: "")
                    val members = repository.getFamilyMembers(_uiState.value.currentTreatment!!.familyId)
                    members.filter { it.uid != repository.getCurrentUserId() }.forEach { member ->
                        val notif = com.feliz.medfamilia.data.model.AppNotification(
                            id = java.util.UUID.randomUUID().toString(),
                            userId = member.uid,
                            familyId = _uiState.value.currentTreatment!!.familyId,
                            treatmentId = treatmentId,
                            mensaje = "$userName eliminó el medicamento $medName del tratamiento ${_uiState.value.currentTreatment?.nombre ?: ""}",
                            fecha = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
                            hora = com.feliz.medfamilia.util.DateTimeUtils.getCurrentTimeString(),
                            leido = false
                        )
                        repository.saveNotification(notif)
                    }
                }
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
                val nombre = _uiState.value.medicationNames[medicationId] ?: medicationId
                val userName = repository.getUserName(repository.getCurrentUserId() ?: "")
                val msg = "$userName ajustó stock de $nombre en ${_uiState.value.currentTreatment?.nombre ?: treatmentId}"
                addNotification(msg, treatmentId)
                if (currentFamilyId.isNotBlank()) notifyFamilyMembers(msg, treatmentId)
                checkLowStock(medicationId, nombre, treatmentId)
                val newCant = _uiState.value.medicationCantidades[medicationId] ?: 0.0
                if (currentFamilyId.isNotBlank() && newCant <= 5.0) {
                    notifyFamilyMembers("$nombre tiene stock bajo ($newCant restantes)", treatmentId)
                }
                recordMovement(
                    treatmentId = treatmentId,
                    medicationId = medicationId,
                    accion = "ajuste_manual",
                    cantidad = cantidad
                )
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
                val mensaje = "$userName gestiono stock de $medicationName en ${_uiState.value.currentTreatment?.nombre ?: treatmentId} a las $hora"
                addNotification(mensaje, treatmentId)
                if (currentFamilyId.isNotBlank()) notifyFamilyMembers(mensaje, treatmentId)
            } catch (e: Exception) {
                Log.e("TreatmentVM", "toggleStock failed for $medicationId", e)
            }
        }
    }

    private fun checkLowStock(medicationId: String, nombre: String, treatmentId: String) {
        val cantidad = _uiState.value.medicationCantidades[medicationId] ?: return
        val treatmentName = _uiState.value.currentTreatment?.nombre ?: ""
        if (cantidad <= 5.0 && cantidad > 0.0) {
            val cantStr = if (cantidad % 1.0 == 0.0) cantidad.toInt().toString() else cantidad.toString()
            val msg = "$nombre en $treatmentName tiene stock bajo ($cantStr restantes)"
            addNotification(msg, treatmentId)
            NotificationHelper.showStockNotification(context, msg)
        } else if (cantidad <= 0.0) {
            val msg = "$nombre en $treatmentName se ha agotado"
            addNotification(msg, treatmentId)
            NotificationHelper.showStockNotification(context, msg)
        }
    }

    // ─── DAILY LOGS ─────────────────────────────────────
    fun markAsTaken(log: MedicationLog, treatmentId: String) {
        if (processingLogId == log.logId) return
        processingLogId = log.logId
        viewModelScope.launch {
            val isFamily = log.familyId.isNotBlank()
            val updatesStock = (_uiState.value.medicationDoseAmounts[log.medicationId] ?: 0.0) > 0 && (_uiState.value.medicationCantidades[log.medicationId] ?: 0.0) > 0
            val requiresInternet = isFamily || updatesStock
            if (requiresInternet && !NetworkUtils.checkConnection(context)) {
                processingLogId = null
                _uiState.value = _uiState.value.copy(error = "Sin conexión. Se requiere internet para actualizar el stock o tratamientos grupales.")
                return@launch
            }
            try {
                val userId = repository.getCurrentUserId() ?: run { processingLogId = null; return@launch }

                try {
                    val currentLog = repository.getLogById(log.logId)
                    if (currentLog?.horaReal != null && currentLog.horaReal.isNotEmpty()) {
                        processingLogId = null
                        _uiState.value = _uiState.value.copy(
                            error = "Ya fue marcado por ${_uiState.value.userNames[currentLog.userId] ?: "otro"}"
                        )
                        reloadLogs(treatmentId)
                        return@launch
                    }
                } catch (e: Exception) {
                    Log.e("TreatmentVM", "getLogById failed for ${log.logId}", e)
                }

                val horaReal = DateTimeUtils.getCurrentTimeString()
                val fueraDeHorario = if (log.ventanaFin.isNotEmpty())
                    DateTimeUtils.isAfterWindow(log.fecha, horaReal, log.ventanaFin, log.horaProgramada)
                else
                    DateTimeUtils.isAfterWindow(log.fecha, horaReal, log.horaProgramada, log.horaProgramada)

                repository.markAsTaken(log.logId, horaReal, userId, fueraDeHorario)

                try {
                    val currentCantidad = _uiState.value.medicationCantidades[log.medicationId] ?: 0.0
                    val dosis = _uiState.value.medicationDoseAmounts[log.medicationId] ?: 0.0
                    if (dosis > 0 && currentCantidad > 0) {
                        val resta = minOf(dosis, currentCantidad)
                        val nuevaCantidad = currentCantidad - resta
                        repository.updateTreatmentMedicationStock(log.medicationId, nuevaCantidad)
                        val updatedCant = _uiState.value.medicationCantidades.toMutableMap()
                        updatedCant[log.medicationId] = nuevaCantidad
                        _uiState.value = _uiState.value.copy(medicationCantidades = updatedCant)
                        stockChangeTracker[log.logId] = -resta
                        val nombre = _uiState.value.medicationNames[log.medicationId] ?: log.medicationId.take(8)
                        checkLowStock(log.medicationId, nombre, treatmentId)
                        val afterCant = _uiState.value.medicationCantidades[log.medicationId] ?: 0.0
                        if (currentFamilyId.isNotBlank() && afterCant <= 5.0) {
                            notifyFamilyMembers("$nombre tiene stock bajo ($afterCant restantes)", treatmentId)
                        }
                        recordMovement(treatmentId, log.medicationId, "consumo", -resta, log.logId)
                    }
                } catch (e: Exception) {
                    Log.e("TreatmentVM", "Stock update failed after markAsTaken", e)
                }

                val updatedLogs = _uiState.value.logs.map {
                    if (it.logId == log.logId) it.copy(estado = "tomado", horaReal = horaReal, userId = userId, fueraDeHorario = fueraDeHorario) else it
                }
                val currentUserName = _uiState.value.userNames[userId] ?: repository.getUserName(userId)
                val updatedNames = _uiState.value.userNames.toMutableMap()
                updatedNames[userId] = currentUserName
                _uiState.value = _uiState.value.copy(logs = updatedLogs, userNames = updatedNames)

                NotificationHelper.cancelAllAlarms(context, log.medicationId)
                val medName = _uiState.value.medicationNames[log.medicationId] ?: log.medicationId.take(8)
                val notif = if (currentFamilyId.isNotBlank()) "$currentUserName administró $medName a las $horaReal" else "Se administró $medName"
                addNotification(notif, treatmentId)
                notifyFamilyMembers(notif, treatmentId)
                if (SettingsManager.areNotificationsEnabled()) {
                    NotificationHelper.showTakenNotification(
                        context, currentUserName, medName, horaReal, currentFamilyId
                    )
                }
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
            val isFamily = log.familyId.isNotBlank()
            if (isFamily && !NetworkUtils.checkConnection(context)) {
                processingLogId = null
                _uiState.value = _uiState.value.copy(error = "Sin conexión. Se requiere internet para tratamientos grupales.")
                return@launch
            }
            try {
                val userId = repository.getCurrentUserId() ?: run { processingLogId = null; return@launch }
                repository.updateLogRazon(log.logId, razon)
                val updatedLogs = _uiState.value.logs.map {
                    if (it.logId == log.logId) it.copy(estado = "olvidado", razon = razon, userId = userId) else it
                }
                _uiState.value = _uiState.value.copy(logs = updatedLogs)

                recordMovement(treatmentId, log.medicationId, "no_tomado", 0.0, log.logId)
                loadStockMovements(treatmentId)

                val userName = repository.getUserName(userId)
                val medName = _uiState.value.medicationNames[log.medicationId] ?: log.medicationId.take(8)
                val noTomadoMsg = if (currentFamilyId.isNotBlank()) "$userName reportó que $medName no fue tomado. Razón: $razon" else "Se marcó como no administrado $medName - $razon"
                addNotification(noTomadoMsg, treatmentId)
                notifyFamilyMembers(noTomadoMsg, treatmentId)
                if (SettingsManager.areNotificationsEnabled()) {
                    NotificationHelper.showNotTakenNotification(context, userName, medName, razon, currentFamilyId)
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
            processingLogId = null
        }
    }

    fun undoMark(log: MedicationLog, treatmentId: String) {
        if (processingLogId == log.logId) return
        if (!DateTimeUtils.isWithin24Hours(log.fecha, log.horaReal, log.horaProgramada)) {
            _uiState.value = _uiState.value.copy(error = "La ventana de reversión ha expirado (máximo 24 horas desde la administración).")
            return
        }
        processingLogId = log.logId
        viewModelScope.launch {
            val isFamily = log.familyId.isNotBlank()
            val restoresStock = stockChangeTracker.containsKey(log.logId)
            val requiresInternet = isFamily || restoresStock
            if (requiresInternet && !NetworkUtils.checkConnection(context)) {
                processingLogId = null
                _uiState.value = _uiState.value.copy(error = "Sin conexión. Se requiere internet para revertir el stock o tratamientos grupales.")
                return@launch
            }
            try {
                val cambio = stockChangeTracker.remove(log.logId) ?: 0.0
                if (cambio < 0.0) {
                    val cantidadARestaurar = -cambio
                    val currentCantidad = _uiState.value.medicationCantidades[log.medicationId] ?: 0.0
                    val nuevaCantidad = currentCantidad + cantidadARestaurar
                    repository.updateTreatmentMedicationStock(log.medicationId, nuevaCantidad)
                    val updatedCant = _uiState.value.medicationCantidades.toMutableMap()
                    updatedCant[log.medicationId] = nuevaCantidad
                    _uiState.value = _uiState.value.copy(medicationCantidades = updatedCant)
                    recordMovement(treatmentId, log.medicationId, "reversion", cantidadARestaurar, log.logId)
                } else {
                    recordMovement(treatmentId, log.medicationId, "reversion", 0.0, log.logId)
                }
                val undoUserName = repository.getUserName(repository.getCurrentUserId() ?: "")
                val medName = _uiState.value.medicationNames[log.medicationId] ?: log.medicationId.take(8)
                val undoMsg = if (currentFamilyId.isNotBlank()) "$undoUserName desmarcó $medName" else "$medName revertido"
                addNotification(undoMsg, treatmentId)
                notifyFamilyMembers(undoMsg, treatmentId)
                repository.resetLog(log.logId)
                reloadLogs(treatmentId)
                loadStockMovements(treatmentId)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
            processingLogId = null
        }
    }

    private suspend fun notifyFamilyMembers(mensaje: String, treatmentId: String) {
        val familyId = currentFamilyId
        val currentUserId = repository.getCurrentUserId() ?: return
        if (familyId.isBlank()) return
        try {
            val members = repository.getFamilyMembers(familyId)
            members.filter { it.uid != currentUserId }.forEach { member ->
                val notif = com.feliz.medfamilia.data.model.AppNotification(
                    id = java.util.UUID.randomUUID().toString(),
                    userId = member.uid,
                    familyId = familyId,
                    treatmentId = treatmentId,
                    mensaje = mensaje,
                    fecha = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
                    hora = com.feliz.medfamilia.util.DateTimeUtils.getCurrentTimeString(),
                    leido = false
                )
                repository.saveNotification(notif)
            }
        } catch (e: Exception) {
            Log.e("TreatmentVM", "notifyFamilyMembers failed for familyId=$familyId", e)
        }
    }

    private fun addNotification(mensaje: String, treatmentId: String = "") {
        val userId = repository.getCurrentUserId() ?: ""
        val familyId = currentFamilyId
        NotificationHistory.add(mensaje, userId, familyId, treatmentId)
        val notification = com.feliz.medfamilia.data.model.AppNotification(
            id = java.util.UUID.randomUUID().toString(),
            userId = userId,
            familyId = familyId,
            treatmentId = treatmentId,
            mensaje = mensaje,
            fecha = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
            hora = com.feliz.medfamilia.util.DateTimeUtils.getCurrentTimeString(),
            leido = false
        )
        viewModelScope.launch { repository.saveNotification(notification) }
    }

    // ─── HISTORICAL LOGS ──────────────────────────────
    fun loadHistoricalLogs(treatmentId: String, date: String) {
        viewModelScope.launch {
            try {
                val logs = repository.getTreatmentLogsForDate(treatmentId, date, currentFamilyId)
                val medNames = mutableMapOf<String, String>()
                for (log in logs) {
                    val med = _uiState.value.medications.find { it.medicationId == log.medicationId }
                    medNames[log.medicationId] = med?.nombre ?: log.medicationId.take(8)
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
            val movement = StockMovement(
                movementId = UUID.randomUUID().toString(),
                treatmentId = treatmentId,
                medicationId = medicationId,
                medicationName = _uiState.value.medicationNames[medicationId] ?: medicationId,
                fecha = DateTimeUtils.getTodayString(),
                hora = DateTimeUtils.getCurrentTimeString(),
                accion = accion,
                cantidadModificada = cantidad,
                usuarioResponsable = userName,
                logId = logId
            )
            repository.addStockMovement(movement)
        } catch (e: Exception) {
            Log.e("TreatmentVM", "recordMovement failed for $treatmentId/$medicationId", e)
        }
    }


}
