package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AdministrationLog
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.repository.FirebaseRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class MedicationQuickHistoryBundle(
    val historyLogs: List<MedicationLog> = emptyList(),
    val administrationLogs: List<AdministrationLog> = emptyList(),
    val stockMovements: List<StockMovement> = emptyList(),
    val userNames: Map<String, String> = emptyMap(),
    val archivedTreatmentMedication: TreatmentMedication? = null,
    val archivedStandaloneMedication: Medication? = null,
    val canViewHistory: Boolean = true
)

/**
 * Cargador de solo lectura para enriquecer la ventana modal de información del medicamento
 * desde pantallas de administración (Home, Inicio de tratamiento y Detalle de tratamiento).
 * Nunca modifica registros en Firestore y respeta permisos familiares.
 */
object MedicationDetailLoader {

    suspend fun loadTreatmentMedicationHistory(
        repository: FirebaseRepository,
        treatmentId: String,
        familyId: String,
        medicationId: String,
        permsMap: Map<String, EffectiveFamilyPermissionContext>
    ): MedicationQuickHistoryBundle = withContext(Dispatchers.IO) {
        val canViewHistory = ExportPermissionGuard.canViewFamilyHistoryLogs(familyId, permsMap)
        val archivedMed = runCatching {
            repository.getTreatmentMedicationsIncludingArchived(treatmentId, familyId)
                .firstOrNull { it.medicationId == medicationId }
        }.getOrNull()

        if (!canViewHistory) {
            return@withContext MedicationQuickHistoryBundle(
                archivedTreatmentMedication = archivedMed,
                canViewHistory = false
            )
        }

        val medLogs = runCatching {
            repository.getMedicationLogsForPeriodOptimized(
                treatmentId = treatmentId,
                familyId = familyId,
                startDate = "",
                endDate = ""
            ).filter { it.medicationId == medicationId }
        }.getOrDefault(emptyList())

        val adminLogs = runCatching {
            repository.getAdministrationLogs(
                treatmentId = treatmentId,
                treatmentFamilyId = familyId
            ).filter { it.medicationId == medicationId }
        }.getOrDefault(emptyList())

        val movements = runCatching {
            val famList = if (familyId.isNotBlank()) listOf(familyId) else emptyList()
            val personalList = if (familyId.isBlank()) listOf(treatmentId) else emptyList()
            repository.getStockMovementsForReportPaged(famList, personalList)
                .filter { it.treatmentId == treatmentId && it.medicationId == medicationId }
        }.getOrDefault(emptyList())

        val uids = buildSet {
            medLogs.forEach { if (it.userId.isNotBlank()) add(it.userId) }
            adminLogs.forEach {
                if (it.recordedByUid.isNotBlank()) add(it.recordedByUid)
                if (it.userId.isNotBlank()) add(it.userId)
            }
            movements.forEach { if (it.userId.isNotBlank()) add(it.userId) }
        }.toList()

        val userNames = if (uids.isNotEmpty()) {
            runCatching { repository.getUserNames(uids) }.getOrDefault(emptyMap())
        } else emptyMap()

        MedicationQuickHistoryBundle(
            historyLogs = medLogs,
            administrationLogs = adminLogs,
            stockMovements = movements,
            userNames = userNames,
            archivedTreatmentMedication = archivedMed,
            canViewHistory = true
        )
    }

    suspend fun loadStandaloneMedicationHistory(
        repository: FirebaseRepository,
        familyId: String,
        medicationId: String,
        permsMap: Map<String, EffectiveFamilyPermissionContext>
    ): MedicationQuickHistoryBundle = withContext(Dispatchers.IO) {
        val canViewHistory = familyId.isBlank() || permsMap[familyId]?.let { ctx ->
            ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.medViewHistory)
        } ?: false

        val archivedMed = runCatching {
            repository.getMedicationsByIds(listOf(medicationId))[medicationId]
        }.getOrNull()

        if (!canViewHistory) {
            return@withContext MedicationQuickHistoryBundle(
                archivedStandaloneMedication = archivedMed,
                canViewHistory = false
            )
        }

        val famList = if (familyId.isNotBlank()) listOf(familyId) else emptyList()
        val medLogs = runCatching {
            repository.getStandaloneMedicationLogsPaged(
                familyIds = famList,
                startDate = "",
                endDate = ""
            ).filter { it.medicationId == medicationId }
        }.getOrDefault(emptyList())

        val movements = runCatching {
            repository.getStockMovementsForReportPaged(famList, emptyList())
                .filter { it.medicationId == medicationId }
        }.getOrDefault(emptyList())

        val uids = buildSet {
            medLogs.forEach { if (it.userId.isNotBlank()) add(it.userId) }
            movements.forEach { if (it.userId.isNotBlank()) add(it.userId) }
        }.toList()

        val userNames = if (uids.isNotEmpty()) {
            runCatching { repository.getUserNames(uids) }.getOrDefault(emptyMap())
        } else emptyMap()

        MedicationQuickHistoryBundle(
            historyLogs = medLogs,
            stockMovements = movements,
            userNames = userNames,
            archivedStandaloneMedication = archivedMed,
            canViewHistory = true
        )
    }
}
