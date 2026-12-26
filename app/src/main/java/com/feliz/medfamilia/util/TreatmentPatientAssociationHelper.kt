package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.Treatment

/**
 * Modo de identificación del paciente dentro del formulario de tratamientos.
 */
enum class PatientAssociationMode {
    REGISTERED,
    MANUAL
}

/**
 * Tipo de relación entre un tratamiento y un perfil de paciente registrado.
 */
enum class PatientTreatmentLinkType {
    /** Asociado explícitamente mediante patientId único. */
    LINKED_BY_ID,
    /** Tratamiento anterior/manual sin patientId que coincide por nombre normalizado. */
    MATCHED_BY_NAME_LEGACY
}

/**
 * Resultado limpio listo para persistir en Treatment.patientId y Treatment.patientName.
 */
data class ResolvedPatientAssociation(
    val patientId: String,
    val patientName: String
)

/**
 * Reglas puras y reutilizables para asociar pacientes registrados a tratamientos
 * conservando compatibilidad total con la entrada manual y tratamientos existentes.
 */
object TreatmentPatientAssociationHelper {

    /**
     * Filtra los pacientes seleccionables para un tratamiento respetando el ámbito familiar:
     * - Oculta archivados salvo que sean el paciente actualmente vinculado al tratamiento editado.
     * - Si el tratamiento pertenece a una familia, excluye pacientes de OTRAS familias
     *   (conserva pacientes de esa misma familia, pacientes personales y el vínculo ya existente).
     * - Ordena priorizando misma familia → personales → alfabéticamente por nombre.
     */
    fun eligiblePatientsForTreatment(
        patients: List<Patient>,
        treatmentFamilyId: String,
        currentLinkedPatientId: String = ""
    ): List<Patient> {
        val famId = treatmentFamilyId.trim()
        val linkedId = currentLinkedPatientId.trim()
        return patients
            .distinctBy { it.patientId }
            .filter { p ->
                val isCurrentLinked = linkedId.isNotBlank() && p.patientId == linkedId
                if (p.archivado && !isCurrentLinked) return@filter false
                if (famId.isNotBlank() && p.familyId.isNotBlank() && p.familyId != famId && !isCurrentLinked) {
                    return@filter false
                }
                true
            }
            .sortedWith(
                compareBy<Patient>(
                    { p ->
                        when {
                            linkedId.isNotBlank() && p.patientId == linkedId -> 0
                            famId.isNotBlank() && p.familyId == famId -> 1
                            p.familyId.isBlank() -> 2
                            else -> 3
                        }
                    },
                    { ListOrganizationEngine.normalizeText(it.nombre) }
                )
            )
    }

    /**
     * Búsqueda tolerante a acentos y mayúsculas por nombre, parentesco,
     * grupo sanguíneo, alergias y condiciones médicas.
     */
    fun filterPatientsByQuery(patients: List<Patient>, query: String): List<Patient> {
        val normQuery = ListOrganizationEngine.normalizeText(query)
        if (normQuery.isBlank()) return patients
        return patients.filter { p ->
            val fields = listOf(
                p.nombre,
                p.parentesco,
                p.parentescoOtro,
                p.grupoSanguineo,
                p.alergias,
                p.condicionesMedicas
            )
            fields.any { ListOrganizationEngine.normalizeText(it).contains(normQuery) }
        }
    }

    /**
     * Detecta si se intenta vincular un paciente perteneciente a una familia distinta
     * a la del tratamiento (permite conservar un vínculo preexistente hasta que el usuario lo cambie).
     */
    fun hasCrossFamilyConflict(
        selectedPatient: Patient?,
        treatmentFamilyId: String,
        existingPatientId: String = ""
    ): Boolean {
        val pat = selectedPatient ?: return false
        val treatFam = treatmentFamilyId.trim()
        if (treatFam.isBlank() || pat.familyId.isBlank()) return false
        if (pat.familyId == treatFam) return false
        return existingPatientId.isBlank() || pat.patientId != existingPatientId
    }

    /**
     * Resuelve los campos patientId y patientName a guardar sin borrar datos manuales
     * ni crear asociaciones duplicadas o inconsistentes.
     */
    fun resolveAssociation(
        mode: PatientAssociationMode,
        selectedPatient: Patient?,
        fallbackLinkedPatientId: String,
        fallbackLinkedPatientName: String,
        manualPatientName: String
    ): ResolvedPatientAssociation {
        return when (mode) {
            PatientAssociationMode.REGISTERED -> {
                if (selectedPatient != null) {
                    ResolvedPatientAssociation(
                        patientId = selectedPatient.patientId.trim(),
                        patientName = selectedPatient.nombre.trim()
                    )
                } else {
                    val preservedId = fallbackLinkedPatientId.trim()
                    ResolvedPatientAssociation(
                        patientId = preservedId,
                        patientName = if (preservedId.isNotBlank()) fallbackLinkedPatientName.trim() else ""
                    )
                }
            }
            PatientAssociationMode.MANUAL -> ResolvedPatientAssociation(
                patientId = "",
                patientName = manualPatientName.trim()
            )
        }
    }

    /**
     * Valida si el bloque de paciente permite guardar el tratamiento.
     */
    fun canSavePatientSelection(
        mode: PatientAssociationMode,
        selectedPatient: Patient?,
        fallbackLinkedPatientId: String,
        fallbackLinkedPatientName: String,
        manualPatientName: String,
        treatmentFamilyId: String,
        existingPatientId: String = ""
    ): Boolean {
        return when (mode) {
            PatientAssociationMode.REGISTERED -> {
                if (hasCrossFamilyConflict(selectedPatient, treatmentFamilyId, existingPatientId)) {
                    false
                } else {
                    val resolved = resolveAssociation(
                        mode = mode,
                        selectedPatient = selectedPatient,
                        fallbackLinkedPatientId = fallbackLinkedPatientId,
                        fallbackLinkedPatientName = fallbackLinkedPatientName,
                        manualPatientName = manualPatientName
                    )
                    resolved.patientId.isNotBlank() && resolved.patientName.isNotBlank()
                }
            }
            PatientAssociationMode.MANUAL -> manualPatientName.trim().isNotBlank()
        }
    }

    /**
     * Clasifica si un tratamiento corresponde a un paciente registrado:
     * - Exact match por patientId → LINKED_BY_ID
     * - Tratamiento sin patientId con nombre normalizado coincidente → MATCHED_BY_NAME_LEGACY
     * - Tratamiento vinculado a OTRO patientId → null (aunque coincida el nombre).
     */
    fun classifyPatientTreatmentLink(
        treatment: Treatment,
        targetPatientId: String,
        targetPatientName: String
    ): PatientTreatmentLinkType? {
        val treatPid = treatment.patientId.trim()
        val targetPid = targetPatientId.trim()
        if (targetPid.isNotBlank() && treatPid == targetPid) {
            return PatientTreatmentLinkType.LINKED_BY_ID
        }
        if (treatPid.isNotBlank() && targetPid.isNotBlank() && treatPid != targetPid) {
            return null
        }
        val normTarget = ListOrganizationEngine.normalizeText(targetPatientName)
        val normTreat = ListOrganizationEngine.normalizeText(treatment.patientName)
        if (treatPid.isBlank() && normTarget.isNotBlank() && normTreat == normTarget) {
            return PatientTreatmentLinkType.MATCHED_BY_NAME_LEGACY
        }
        return null
    }

    fun filterAndDeduplicateTreatmentsForPatient(
        treatments: List<Treatment>,
        patient: Patient
    ): List<Pair<Treatment, PatientTreatmentLinkType>> {
        return treatments
            .distinctBy { it.treatmentId }
            .mapNotNull { treatment ->
                val linkType = classifyPatientTreatmentLink(treatment, patient.patientId, patient.nombre)
                    ?: return@mapNotNull null
                treatment to linkType
            }
            .sortedWith(
                compareBy<Pair<Treatment, PatientTreatmentLinkType>>(
                    { if (it.second == PatientTreatmentLinkType.LINKED_BY_ID) 0 else 1 },
                    { if (TreatmentPolicies.isCompleted(it.first)) 1 else 0 },
                    { it.first.nombre.lowercase() }
                )
            )
    }

    /**
     * Construye una descripción legible de los cambios de asociación de paciente para auditoría.
     */
    fun describeAssociationChange(
        previousPatientId: String,
        previousPatientName: String,
        newPatientId: String,
        newPatientName: String
    ): String {
        val prevId = previousPatientId.trim()
        val nextId = newPatientId.trim()
        return when {
            prevId.isBlank() && nextId.isNotBlank() -> "Paciente registrado vinculado: $newPatientName ($nextId)."
            prevId.isNotBlank() && nextId.isBlank() -> "Paciente desvinculado ($previousPatientName); nombre manual: $newPatientName."
            prevId.isNotBlank() && nextId.isNotBlank() && prevId != nextId -> "Paciente cambiado de $previousPatientName ($prevId) a $newPatientName ($nextId)."
            else -> ""
        }
    }
}
