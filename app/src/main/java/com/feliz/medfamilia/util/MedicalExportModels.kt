package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.CompletedTreatmentRecord
import com.feliz.medfamilia.data.model.DoseUnit
import com.feliz.medfamilia.data.model.DosingModality
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.Treatment
import java.util.Locale

enum class MedicalExportKind {
    TREATMENTS,
    MEDICAL_HISTORY
}

enum class TreatmentExportScope(val label: String, val description: String) {
    SINGLE_TREATMENT(
        "Tratamiento individual",
        "Exporta únicamente el tratamiento seleccionado con sus medicamentos, dosis, fases y horarios."
    ),
    MULTIPLE_TREATMENTS(
        "Varios tratamientos seleccionados",
        "Permite elegir manualmente uno o varios tratamientos autorizados para exportarlos juntos."
    ),
    BY_PATIENT(
        "Tratamientos de un paciente",
        "Incluye todos los tratamientos autorizados asociados al paciente seleccionado."
    ),
    ALL_ACCESSIBLE(
        "Todos los tratamientos de la cuenta",
        "Incluye todos tus tratamientos personales y los tratamientos familiares autorizados."
    )
}

enum class MedicalHistoryExportScope(val label: String, val description: String) {
    FULL_PATIENT(
        "Historial médico completo del paciente",
        "Incluye datos personales, alergias, condiciones, tratamientos, medicamentos y todas las administraciones."
    ),
    BY_DATE_RANGE(
        "Historial por período determinado",
        "Filtra tratamientos y registros cronológicos dentro del intervalo de fechas seleccionado."
    ),
    SPECIFIC_TREATMENT(
        "Historial de un tratamiento específico",
        "Incluye ficha del paciente, detalle completo del tratamiento elegido y su trazabilidad de tomas."
    ),
    MEDICATION_ADMINISTRATIONS(
        "Historial de administraciones de medicamentos",
        "Centrado en el registro cronológico de dosis prescritas, administradas, desviaciones y omisiones."
    ),
    MULTIPLE_PATIENTS(
        "Historial de varios pacientes",
        "Combina el historial médico de múltiples pacientes seleccionados (solo con permisos vigentes)."
    )
}

enum class MedicalExportFormat(val toExportFormat: ExportFormat) {
    PDF(ExportFormat.PDF),
    PNG(ExportFormat.PNG),
    XLSX(ExportFormat.EXCEL),
    CSV(ExportFormat.CSV),
    JSON(ExportFormat.JSON),
    TXT(ExportFormat.TXT);

    val ext: String get() = toExportFormat.ext
    val mimeType: String get() = toExportFormat.mimeType
    val label: String get() = toExportFormat.label
}

data class TreatmentExportOptions(
    val summaryOnly: Boolean = false,
    val includeAdministrationHistory: Boolean = true,
    val includeReversions: Boolean = true,
    val includeObservations: Boolean = true,
    val includeProfessionalInfo: Boolean = true,
    val includeFinancialInfo: Boolean = false
)

data class ExportedTreatmentEvolutionEvent(
    val eventId: String,
    val treatmentId: String,
    val treatmentName: String,
    val date: String,
    val time: String,
    val category: String,
    val entityName: String,
    val previousState: String,
    val newState: String,
    val reason: String,
    val responsibleName: String,
    val source: String
)

data class ExportedScheduleSlot(
    val scheduleId: String,
    val hora: String,
    val ventanaFin: String,
    val dosis: Double,
    val diasSemana: List<String>
)

data class ExportedDosePhase(
    val phaseId: String,
    val name: String,
    val startDate: String,
    val endDate: String?,
    val quantity: Double,
    val unitLabel: String,
    val schedules: List<String>,
    val daysOfWeekLabels: List<String>
)

data class ExportedCustomCalendarEntry(
    val entryId: String,
    val date: String,
    val time: String,
    val quantity: Double,
    val unitLabel: String,
    val notes: String
)

data class ExportedPrnDetails(
    val indication: String,
    val minIntervalMinutes: Int?,
    val maxDailyQuantity: Double?
)

data class ExportedPlanVersion(
    val planId: String,
    val version: Int,
    val modalityCode: String,
    val modalityLabel: String,
    val effectiveFromDate: String,
    val effectiveUntilDate: String?,
    val unitLabel: String,
    val defaultQuantity: Double?,
    val changeReason: String,
    val createdByUid: String,
    val createdAt: Long,
    val needsReview: Boolean
)

data class ExportedTreatmentMedication(
    val medicationId: String,
    val nombre: String,
    val tipo: String,
    val presentacion: String,
    val unidadMedida: String,
    val dosisPrescrita: Double,
    val cantidadPorToma: Double,
    val frecuencia: String,
    val stockActual: Double,
    val stockMinimo: Double,
    val archived: Boolean,
    val modalityCode: String,
    val modalityLabel: String,
    val planVersion: Int,
    val effectiveFromDate: String,
    val effectiveUntilDate: String?,
    val daysOfWeekLabels: List<String>,
    val schedules: List<ExportedScheduleSlot>,
    val phases: List<ExportedDosePhase>,
    val customEntries: List<ExportedCustomCalendarEntry>,
    val prnDetails: ExportedPrnDetails?,
    val planVersions: List<ExportedPlanVersion>,
    val concentracion: String = "",
    val viaAdministracion: String = "",
    val fechaInicio: String = "",
    val fechaFin: String = "",
    val indicaciones: String = "",
    val observaciones: String = "",
    val estadoMedicamento: String = if (archived) "Archivado" else "Activo",
    val deletedAtMillis: Long? = null
)

data class ExportedTreatmentRecord(
    val treatmentId: String,
    val familyId: String,
    val userId: String,
    val ownerId: String,
    val patientId: String,
    val patientName: String,
    val nombre: String,
    val tipoTratamiento: String,
    val description: String,
    val estado: String,
    val fechaInicio: String,
    val fechaFin: String,
    val completedDate: String,
    val completedTime: String,
    val completionDurationText: String,
    val completionPercentage: Int,
    val responsibleProfessional: String,
    val assignedMemberNames: List<String>,
    val notas: String,
    val suspendReason: String,
    val archived: Boolean,
    val medications: List<ExportedTreatmentMedication>,
    val patientBirthDate: String = "",
    val familyName: String = "",
    val creatorName: String = "",
    val createdAtMillis: Long = 0L,
    val createdAtDisplay: String = "",
    val duracionCalendario: String = "",
    val duracionEfectiva: String = "",
    val tiempoSuspensionAcumulado: String = "",
    val suspensionsCount: Int = 0,
    val finalizedAt: String = "",
    val finalizedByName: String = "",
    val finalizationReason: String = "",
    val reopenedAt: String = "",
    val reopenedByName: String = "",
    val financialSummary: String = ""
)

data class ExportedPatientRecord(
    val patientId: String,
    val familyId: String,
    val userId: String,
    val nombre: String,
    val fechaNacimiento: String,
    val sexo: String,
    val parentesco: String,
    val grupoSanguineo: String,
    val telefono: String,
    val email: String,
    val alergias: String,
    val condicionesMedicas: String,
    val observaciones: String,
    val completedTreatments: List<CompletedTreatmentRecord>
)

data class ExportedAdministrationRecord(
    val logId: String,
    val sourceSystem: String,
    val treatmentId: String,
    val treatmentName: String,
    val patientId: String,
    val patientName: String,
    val medicationId: String,
    val medicationName: String,
    val scheduledDate: String,
    val scheduledTime: String,
    val actualTime: String,
    val administeredAtMillis: Long,
    val estado: String,
    val prescribedQuantity: Double?,
    val administeredQuantity: Double?,
    val unitLabel: String,
    val isDifferentDose: Boolean,
    val isNotTaken: Boolean,
    val fueraDeHorario: Boolean,
    val motivoORazon: String,
    val observaciones: String,
    val responsibleName: String,
    val responsibleUid: String,
    val planId: String,
    val planVersion: Int?,
    val correctsLogId: String?,
    val supersededByLogId: String?,
    val missedSource: String = "",
    val isAutoMissed: Boolean = false
)

data class ExportedCorrectionRecord(
    val recordId: String,
    val date: String,
    val time: String,
    val category: String,
    val entityName: String,
    val previousState: String,
    val newState: String,
    val reason: String,
    val responsibleName: String,
    val source: String
)

data class ExportedTherapySummaryItem(
    val therapyId: String,
    val patientId: String,
    val patientName: String,
    val name: String,
    val type: String,
    val statusLabel: String,
    val startDate: String,
    val endDateOrStatus: String,
    val professional: String,
    val progressPercent: Double,
    val completedSessions: Int,
    val plannedSessions: Int,
    val objectives: String
)

data class TreatmentExportDocument(
    val documentId: String,
    val title: String,
    val subtitle: String,
    val scope: TreatmentExportScope,
    val scopeLabel: String,
    val patientFilterSummary: String,
    val generatedAtDisplay: String,
    val generatedAtIso: String,
    val generatedByName: String,
    val generatedByUid: String,
    val appVersion: String,
    val treatments: List<ExportedTreatmentRecord>,
    val options: TreatmentExportOptions = TreatmentExportOptions(),
    val administrations: List<ExportedAdministrationRecord> = emptyList(),
    val reversionsAndEvolution: List<ExportedTreatmentEvolutionEvent> = emptyList(),
    val financialNote: String = ""
)

data class MedicalHistoryExportDocument(
    val documentId: String,
    val title: String,
    val subtitle: String,
    val scope: MedicalHistoryExportScope,
    val scopeLabel: String,
    val periodLabel: String,
    val startDateIso: String,
    val endDateIso: String,
    val generatedAtDisplay: String,
    val generatedAtIso: String,
    val generatedByName: String,
    val generatedByUid: String,
    val appVersion: String,
    val patients: List<ExportedPatientRecord>,
    val treatments: List<ExportedTreatmentRecord>,
    val administrations: List<ExportedAdministrationRecord>,
    val corrections: List<ExportedCorrectionRecord>,
    val therapies: List<ExportedTherapySummaryItem>
)

object ExportPermissionGuard {

    fun canExportTreatment(
        treatment: Treatment,
        permsMap: Map<String, EffectiveFamilyPermissionContext>,
        currentUid: String
    ): Boolean {
        if (currentUid.isBlank()) return false
        if (treatment.familyId.isBlank()) {
            return treatment.userId == currentUid ||
                treatment.ownerId == currentUid ||
                treatment.createdBy == currentUid
        }
        val ctx = permsMap[treatment.familyId] ?: return false
        if (ctx.isSuspended) return false
        return ctx.isPrimaryAdmin || (ctx.permissions.treatView && ctx.permissions.reportsExportAndSchedule)
    }

    fun canExportPatientHistory(
        patient: Patient,
        permsMap: Map<String, EffectiveFamilyPermissionContext>,
        currentUid: String
    ): Boolean {
        if (currentUid.isBlank()) return false
        if (patient.familyId.isBlank()) {
            return patient.userId == currentUid || patient.userId.isBlank()
        }
        val ctx = permsMap[patient.familyId] ?: return false
        if (ctx.isSuspended) return false
        return ctx.isPrimaryAdmin || (ctx.permissions.patientsView && ctx.permissions.reportsExportAndSchedule)
    }

    fun canViewFamilyHistoryLogs(
        familyId: String,
        permsMap: Map<String, EffectiveFamilyPermissionContext>
    ): Boolean {
        if (familyId.isBlank()) return true
        val ctx = permsMap[familyId] ?: return false
        if (ctx.isSuspended) return false
        return ctx.isPrimaryAdmin || (ctx.permissions.medViewHistory && ctx.permissions.treatViewHistory)
    }

    fun canViewPatientBirthDate(
        patient: Patient?,
        permsMap: Map<String, EffectiveFamilyPermissionContext>,
        currentUid: String
    ): Boolean {
        if (patient == null || patient.fechaNacimiento.isBlank() || currentUid.isBlank()) return false
        if (patient.familyId.isBlank()) {
            return patient.userId == currentUid || patient.userId.isBlank()
        }
        val ctx = permsMap[patient.familyId] ?: return false
        if (ctx.isSuspended) return false
        return ctx.isPrimaryAdmin || ctx.permissions.patientsView
    }

    fun filterAuthorizedTreatments(
        treatments: List<Treatment>,
        permsMap: Map<String, EffectiveFamilyPermissionContext>,
        currentUid: String
    ): List<Treatment> = treatments.filter { canExportTreatment(it, permsMap, currentUid) }

    fun filterAuthorizedPatients(
        patients: List<Patient>,
        permsMap: Map<String, EffectiveFamilyPermissionContext>,
        currentUid: String
    ): List<Patient> = patients.filter { canExportPatientHistory(it, permsMap, currentUid) }

    fun modalityLabel(modality: DosingModality): String = when (modality) {
        DosingModality.FIXED -> "Dosis fija"
        DosingModality.PROGRESSIVE -> "Dosis progresiva"
        DosingModality.INTERMITTENT -> "Dosis intermitente"
        DosingModality.CUSTOM_CALENDAR -> "Calendario personalizado"
        DosingModality.PRN -> "Según necesidad (PRN)"
        DosingModality.PHASED -> "Tratamiento por fases"
    }

    fun unitDisplay(unit: DoseUnit, customUnit: String = ""): String =
        if (unit == DoseUnit.OTHER && customUnit.isNotBlank()) customUnit.trim()
        else unit.label

    fun formatQuantity(value: Double?): String {
        if (value == null) return "—"
        return if (value % 1.0 == 0.0) value.toLong().toString()
        else String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }

    fun isoDayNumbersToLabels(days: List<Int>): List<String> = days.distinct().sorted().map { d ->
        when (d) {
            1 -> "Lunes"
            2 -> "Martes"
            3 -> "Miércoles"
            4 -> "Jueves"
            5 -> "Viernes"
            6 -> "Sábado"
            7 -> "Domingo"
            else -> "Día $d"
        }
    }
}
