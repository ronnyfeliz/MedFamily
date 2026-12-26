package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.DoctorContact
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentProfessionalAssignment
import java.util.UUID

data class ProfessionalSelectionInput(
    val doctorId: String = "",
    val displayName: String = "",
    val specialty: String = "",
    val role: String = TreatmentProfessionalHelper.ROLE_COLLABORATOR,
    val associatedAt: Long = 0L
)

data class AssignmentPolicyResult(
    val assignments: List<TreatmentProfessionalAssignment>,
    val primaryProfessionalManuallySet: Boolean
)

data class ProjectedProfessionalFields(
    val responsibleSummary: String = "",
    val activeDoctorIds: List<String> = emptyList(),
    val primaryDoctorId: String = ""
)

data class ResolvedProfessionals(
    val found: List<DoctorContact> = emptyList(),
    val missingIds: List<String> = emptyList()
) {
    val hasMissing: Boolean get() = missingIds.isNotEmpty()
    val totalLinkedCount: Int get() = found.size + missingIds.size
}

/**
 * Utilidades puras (JVM) para asociar profesionales del Directorio Médico
 * a un tratamiento sin duplicar sus fichas ni modificar registros del directorio.
 */
object TreatmentProfessionalHelper {

    const val ROLE_RESPONSIBLE = "RESPONSIBLE"
    const val ROLE_COLLABORATOR = "COLLABORATOR"

    private val TITLE_PREFIXES = setOf(
        "dr", "dra", "doc", "lic", "licda", "prof", "profa", "ing", "med", "méd", "msc", "phd"
    )

    /** Normaliza identificadores de profesionales: elimina espacios, vacíos y duplicados preservando orden. */
    fun normalizeIds(ids: List<String>): List<String> =
        ids.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    /** Alterna la selección de un profesional en modo múltiple ignorando IDs vacíos. */
    fun toggleSelection(currentIds: Set<String>, doctorId: String): Set<String> {
        val clean = doctorId.trim()
        if (clean.isBlank()) return currentIds
        return if (clean in currentIds) currentIds - clean else currentIds + clean
    }

    /** Quita una asociación del tratamiento sin afectar el registro del Directorio Médico. */
    fun removeAssociation(currentIds: List<String>, doctorId: String): List<String> {
        val clean = doctorId.trim()
        return normalizeIds(currentIds).filterNot { it == clean }
    }

    /**
     * Filtra profesionales por nombre, especialidad, subespecialidad, centro médico,
     * dirección profesional, teléfono o correo (insensible a mayúsculas y tildes).
     */
    fun filterDoctors(doctors: List<DoctorContact>, query: String): List<DoctorContact> {
        val q = ListOrganizationEngine.normalizeText(query)
        val filtered = if (q.isBlank()) {
            doctors
        } else {
            doctors.filter { doctor ->
                val haystack = buildList {
                    add(doctor.fullName)
                    add(doctor.specialty)
                    add(doctor.subspecialty)
                    add(doctor.professionalAddress)
                    add(doctor.primaryPhone)
                    add(doctor.email)
                    doctor.workplaces.forEach { add(it.facilityName) }
                    doctor.additionalPhones.forEach { add(it.number) }
                }
                haystack.any { field ->
                    ListOrganizationEngine.normalizeText(field).contains(q)
                }
            }
        }
        return filtered.sortedWith(
            compareByDescending<DoctorContact> { it.isFavorite }
                .thenBy { ListOrganizationEngine.normalizeText(it.fullName) }
        )
    }

    /** Resuelve los IDs vinculados contra el mapa del directorio separando encontrados y no disponibles. */
    fun resolveAssociations(
        professionalIds: List<String>,
        doctorsById: Map<String, DoctorContact>
    ): ResolvedProfessionals {
        val cleanIds = normalizeIds(professionalIds)
        val found = mutableListOf<DoctorContact>()
        val missing = mutableListOf<String>()
        for (id in cleanIds) {
            val doc = doctorsById[id]
            if (doc != null) found.add(doc) else missing.add(id)
        }
        return ResolvedProfessionals(found = found, missingIds = missing)
    }

    fun formatSpecialty(doctor: DoctorContact): String =
        listOf(doctor.specialty.trim(), doctor.subspecialty.trim())
            .filter { it.isNotBlank() }
            .joinToString(" · ")

    fun formatWorkplaces(doctor: DoctorContact): String {
        val centers = doctor.workplaces
            .map { it.facilityName.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        return if (centers.isNotEmpty()) {
            centers.joinToString(", ")
        } else {
            doctor.professionalAddress.trim()
        }
    }

    fun formatContactInfo(doctor: DoctorContact): String =
        listOf(doctor.primaryPhone.trim(), doctor.email.trim())
            .filter { it.isNotBlank() }
            .joinToString(" · ")

    /**
     * Separa nombres resumidos almacenados en Treatment.responsibleProfessional
     * para mostrar un respaldo legible cuando una ficha no esté accesible o fue eliminada.
     */
    fun parseSummaryNames(raw: String): List<String> =
        raw.split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    /**
     * Determina los nombres de respaldo que probablemente corresponden a IDs no disponibles
     * (por ejemplo, médico eliminado o ficha privada de otro integrante familiar).
     */
    fun extractUnresolvedFallbackNames(
        responsibleSummary: String,
        resolvedDoctors: List<DoctorContact>,
        allKnownDoctors: List<DoctorContact>
    ): List<String> {
        val knownNamesNormalized = allKnownDoctors
            .map { ListOrganizationEngine.normalizeText(it.fullName) }
            .filter { it.isNotBlank() }
            .toSet()
        val resolvedNamesNormalized = resolvedDoctors
            .map { ListOrganizationEngine.normalizeText(it.fullName) }
            .filter { it.isNotBlank() }
            .toSet()
        return parseSummaryNames(responsibleSummary).filter { candidate ->
            val norm = ListOrganizationEngine.normalizeText(candidate)
            norm.isNotBlank() && norm !in resolvedNamesNormalized && norm !in knownNamesNormalized
        }
    }

    /**
     * Mantiene Treatment.responsibleProfessional sincronizado como resumen de lectura
     * compatible con reportes, exportaciones y miembros familiares que no pueden leer
     * fichas privadas del Directorio Médico del propietario.
     */
    fun buildResponsibleSummary(
        selectedDoctors: List<DoctorContact>,
        unresolvedFallbackNames: List<String> = emptyList(),
        manualText: String = ""
    ): String {
        val combined = (selectedDoctors.map { it.fullName.trim() } +
            unresolvedFallbackNames.map { it.trim() })
            .filter { it.isNotBlank() }
            .distinct()
        return if (combined.isNotEmpty()) {
            combined.joinToString(", ")
        } else {
            manualText.trim()
        }
    }

    /** Iniciales del profesional ignorando títulos honoríficos (Dr., Dra., Lic., etc.). */
    fun doctorInitials(fullName: String): String {
        val tokens = fullName.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        val meaningful = tokens.filterNot { token ->
            val clean = ListOrganizationEngine.normalizeText(token).trimEnd('.')
            clean in TITLE_PREFIXES
        }.ifEmpty { tokens }
        return when {
            meaningful.isEmpty() -> "PR"
            meaningful.size == 1 -> meaningful.first().first().uppercaseChar().toString()
            else -> buildString {
                append(meaningful.first().first().uppercaseChar())
                append(meaningful.last().first().uppercaseChar())
            }
        }
    }

    fun describeAssociationChange(
        previousIds: List<String>,
        newIds: List<String>,
        previousSummary: String,
        newSummary: String
    ): String {
        val prev = normalizeIds(previousIds)
        val next = normalizeIds(newIds)
        if (prev == next && previousSummary.trim() == newSummary.trim()) return ""
        val added = next.size - prev.intersect(next.toSet()).size
        val removed = prev.size - prev.intersect(next.toSet()).size
        val label = newSummary.trim().ifBlank { "sin especificar" }
        return when {
            prev.isEmpty() && next.isNotEmpty() ->
                "Profesionales vinculados del Directorio Médico (${next.size}): $label."
            prev.isNotEmpty() && next.isEmpty() ->
                "Se quitaron las asociaciones con profesionales del Directorio Médico (las fichas permanecen intactas)."
            added > 0 || removed > 0 ->
                "Profesionales asociados actualizados (${next.size}): $label."
            else ->
                "Profesional responsable actualizado: $label."
        }
    }

    fun assignmentKey(doctorId: String, displayName: String): String =
        if (doctorId.isNotBlank()) "id:${doctorId.trim()}"
        else "name:${ListOrganizationEngine.normalizeText(displayName)}"

    fun roleDisplayLabel(role: String): String =
        if (role.equals(ROLE_RESPONSIBLE, ignoreCase = true)) "Principal" else "Colaborador"

    /** Ordena asignaciones activas mostrando siempre primero al profesional Principal y luego por antigüedad. */
    fun sortActiveWithPrimaryFirst(
        assignments: List<TreatmentProfessionalAssignment>
    ): List<TreatmentProfessionalAssignment> =
        assignments
            .filter { it.active }
            .sortedWith(
                compareByDescending<TreatmentProfessionalAssignment> {
                    it.role.equals(ROLE_RESPONSIBLE, ignoreCase = true)
                }.thenBy { effectiveAssociationEpoch(it) }
                    .thenBy { ListOrganizationEngine.normalizeText(it.displayName) }
            )

    fun effectiveAssociationEpoch(entry: TreatmentProfessionalAssignment): Long =
        entry.associatedAt.takeIf { it > 0L } ?: entry.startedAt.takeIf { it > 0L } ?: Long.MAX_VALUE

    /**
     * Reconstruye asignaciones activas virtuales para tratamientos heredados sin perder
     * compatibilidad ni mutar los documentos guardados.
     */
    fun hydrateAssignments(
        treatment: Treatment,
        doctorsById: Map<String, DoctorContact> = emptyMap()
    ): List<TreatmentProfessionalAssignment> {
        if (treatment.professionalAssignments.isNotEmpty()) {
            return treatment.professionalAssignments.map { entry ->
                val preservedAssoc = entry.associatedAt.takeIf { it > 0L }
                    ?: entry.startedAt.takeIf { it > 0L }
                    ?: 0L
                entry.copy(associatedAt = preservedAssoc)
            }
        }
        val normalizedIds = normalizeIds(treatment.professionalIds)
        val fallbackNames = extractUnresolvedFallbackNames(
            responsibleSummary = treatment.responsibleProfessional,
            resolvedDoctors = normalizedIds.mapNotNull { doctorsById[it] },
            allKnownDoctors = doctorsById.values.toList()
        )
        val result = mutableListOf<TreatmentProfessionalAssignment>()
        // Conserva 0L cuando el documento heredado no tiene fecha de asociación real.
        val startedAt = treatment.createdAt.takeIf { it > 0L } ?: 0L
        val primaryId = treatment.primaryProfessionalId.ifBlank { normalizedIds.firstOrNull().orEmpty() }
        normalizedIds.forEachIndexed { idx, id ->
            val doc = doctorsById[id]
            val guessedName = doc?.fullName ?: fallbackNames.getOrNull(idx).orEmpty().ifBlank { "Profesional no disponible" }
            val role = if (id == primaryId || (primaryId.isBlank() && idx == 0)) ROLE_RESPONSIBLE else ROLE_COLLABORATOR
            result += TreatmentProfessionalAssignment(
                assignmentId = "legacy_$id",
                doctorId = id,
                displayName = guessedName,
                specialty = doc?.let { formatSpecialty(it) }.orEmpty(),
                role = role,
                active = true,
                associatedAt = 0L,
                startedAt = startedAt
            )
        }
        if (normalizedIds.isEmpty()) {
            parseSummaryNames(treatment.responsibleProfessional).forEachIndexed { idx, name ->
                result += TreatmentProfessionalAssignment(
                    assignmentId = "legacy_name_$idx",
                    doctorId = "",
                    displayName = name,
                    role = if (idx == 0) ROLE_RESPONSIBLE else ROLE_COLLABORATOR,
                    active = true,
                    associatedAt = 0L,
                    startedAt = startedAt
                )
            }
        }
        return result
    }

    /**
     * Aplica cambios de profesionales cerrando (nunca borrando) las asignaciones retiradas o
     * cuyo rol cambió, conservando trazabilidad y fecha original de asociación.
     */
    fun applyAssignmentChanges(
        existingAssignments: List<TreatmentProfessionalAssignment>,
        nextSelections: List<ProfessionalSelectionInput>,
        actorUid: String,
        actorName: String,
        reason: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): List<TreatmentProfessionalAssignment> = applyAssignmentChangesWithPolicy(
        existingAssignments = existingAssignments,
        nextSelections = nextSelections,
        actorUid = actorUid,
        actorName = actorName,
        reason = reason,
        nowMillis = nowMillis,
        manualPrimaryOverride = nextSelections.any { it.role.equals(ROLE_RESPONSIBLE, ignoreCase = true) },
        previousManualOverride = false
    ).assignments

    /**
     * Regla de Principal:
     * - Si el usuario eligió manualmente un Principal, esa elección se guarda y prevalece sobre la antigüedad.
     * - Si no hay elección manual vigente (o se desvinculó al Principal), asume el profesional más antiguo
     *   según su fecha original de asociación (`associatedAt`).
     * - En datos heredados sin fecha de asociación (`associatedAt == 0L`), conserva al responsable actual.
     * - Siempre existe exactamente un Principal cuando la lista activa no está vacía.
     */
    fun applyAssignmentChangesWithPolicy(
        existingAssignments: List<TreatmentProfessionalAssignment>,
        nextSelections: List<ProfessionalSelectionInput>,
        actorUid: String,
        actorName: String,
        reason: String = "",
        nowMillis: Long = System.currentTimeMillis(),
        manualPrimaryOverride: Boolean = false,
        previousManualOverride: Boolean = false
    ): AssignmentPolicyResult {
        val cleanReason = reason.trim()
        val existingActiveByKey = existingAssignments
            .filter { it.active }
            .associateBy { assignmentKey(it.doctorId, it.displayName) }
        val prevPrimaryKey = existingAssignments
            .firstOrNull { it.active && it.role.equals(ROLE_RESPONSIBLE, ignoreCase = true) }
            ?.let { assignmentKey(it.doctorId, it.displayName) }

        val dedupedNext = mutableListOf<ProfessionalSelectionInput>()
        val seenKeys = mutableSetOf<String>()
        for (item in nextSelections) {
            val cleanId = item.doctorId.trim()
            val cleanName = item.displayName.trim()
            if (cleanId.isBlank() && cleanName.isBlank()) continue
            val k = assignmentKey(cleanId, cleanName)
            if (seenKeys.add(k)) {
                val existingEntry = existingActiveByKey[k]
                val preservedAssociatedAt = when {
                    existingEntry != null -> existingEntry.associatedAt.takeIf { it > 0L }
                        ?: item.associatedAt.takeIf { it > 0L }
                        ?: existingEntry.startedAt.takeIf { it > 0L }
                        ?: 0L
                    item.associatedAt > 0L -> item.associatedAt
                    else -> nowMillis
                }
                dedupedNext += item.copy(
                    doctorId = cleanId,
                    displayName = cleanName.ifBlank { "Profesional" },
                    specialty = item.specialty.trim(),
                    role = if (item.role.equals(ROLE_RESPONSIBLE, ignoreCase = true)) ROLE_RESPONSIBLE else ROLE_COLLABORATOR,
                    associatedAt = preservedAssociatedAt
                )
            }
        }

        val effectiveManualFlag: Boolean
        val normalizedNext = if (dedupedNext.isEmpty()) {
            effectiveManualFlag = false
            emptyList()
        } else {
            val explicitPrimaryIdx = if (manualPrimaryOverride) {
                dedupedNext.indexOfFirst { it.role.equals(ROLE_RESPONSIBLE, ignoreCase = true) }
            } else -1
            val keptManualIdx = if (explicitPrimaryIdx < 0 && previousManualOverride && prevPrimaryKey != null) {
                dedupedNext.indexOfFirst { assignmentKey(it.doctorId, it.displayName) == prevPrimaryKey }
            } else -1

            val chosenIdx = when {
                explicitPrimaryIdx >= 0 -> {
                    effectiveManualFlag = true
                    explicitPrimaryIdx
                }
                keptManualIdx >= 0 -> {
                    effectiveManualFlag = true
                    keptManualIdx
                }
                else -> {
                    effectiveManualFlag = false
                    val allLackAssocDate = dedupedNext.all { it.associatedAt <= 0L }
                    val legacyPrimaryIdx = if (allLackAssocDate && prevPrimaryKey != null) {
                        dedupedNext.indexOfFirst { assignmentKey(it.doctorId, it.displayName) == prevPrimaryKey }
                    } else -1
                    if (legacyPrimaryIdx >= 0) {
                        legacyPrimaryIdx
                    } else {
                        // Por defecto: el profesional más antiguo según su fecha de asociación.
                        dedupedNext.withIndex()
                            .minWithOrNull(
                                compareBy<IndexedValue<ProfessionalSelectionInput>> {
                                    it.value.associatedAt.takeIf { ts -> ts > 0L } ?: 0L
                                }.thenBy {
                                    if (prevPrimaryKey != null && assignmentKey(it.value.doctorId, it.value.displayName) == prevPrimaryKey) 0 else 1
                                }.thenBy { it.index }
                            )?.index ?: 0
                    }
                }
            }
            dedupedNext.mapIndexed { idx, sel ->
                sel.copy(role = if (idx == chosenIdx) ROLE_RESPONSIBLE else ROLE_COLLABORATOR)
            }
        }

        val nextByKey = normalizedNext.associateBy { assignmentKey(it.doctorId, it.displayName) }
        val updatedHistory = mutableListOf<TreatmentProfessionalAssignment>()
        val stillActiveKeys = mutableSetOf<String>()

        for (entry in existingAssignments) {
            if (!entry.active) {
                updatedHistory += entry
                continue
            }
            val key = assignmentKey(entry.doctorId, entry.displayName)
            val target = nextByKey[key]
            if (target == null) {
                updatedHistory += entry.copy(
                    active = false,
                    endedAt = nowMillis,
                    endedByUid = actorUid,
                    endedByName = actorName,
                    reason = cleanReason.ifBlank { entry.reason }
                )
            } else if (!entry.role.equals(target.role, ignoreCase = true)) {
                updatedHistory += entry.copy(
                    active = false,
                    endedAt = nowMillis,
                    endedByUid = actorUid,
                    endedByName = actorName,
                    reason = cleanReason.ifBlank { "Cambio de rol a ${roleDisplayLabel(target.role)}" }
                )
            } else {
                stillActiveKeys += key
                updatedHistory += entry.copy(
                    displayName = target.displayName.ifBlank { entry.displayName },
                    specialty = target.specialty.ifBlank { entry.specialty },
                    associatedAt = target.associatedAt
                )
            }
        }

        for (target in normalizedNext) {
            val key = assignmentKey(target.doctorId, target.displayName)
            if (key !in stillActiveKeys) {
                updatedHistory += TreatmentProfessionalAssignment(
                    assignmentId = UUID.randomUUID().toString(),
                    doctorId = target.doctorId,
                    displayName = target.displayName,
                    specialty = target.specialty,
                    role = target.role,
                    active = true,
                    associatedAt = target.associatedAt,
                    startedAt = nowMillis,
                    endedAt = null,
                    assignedByUid = actorUid,
                    assignedByName = actorName,
                    reason = cleanReason
                )
            }
        }
        return AssignmentPolicyResult(
            assignments = updatedHistory,
            primaryProfessionalManuallySet = effectiveManualFlag
        )
    }

    /** Proyecta campos heredados desde las asignaciones activas (Principal primero). */
    fun projectLegacyFields(assignments: List<TreatmentProfessionalAssignment>): ProjectedProfessionalFields {
        val active = sortActiveWithPrimaryFirst(assignments)
        val summary = active.map { it.displayName.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
        val activeIds = active.map { it.doctorId.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val primaryId = active.firstOrNull { it.role.equals(ROLE_RESPONSIBLE, ignoreCase = true) }?.doctorId?.trim().orEmpty()
        return ProjectedProfessionalFields(
            responsibleSummary = summary,
            activeDoctorIds = activeIds,
            primaryDoctorId = primaryId
        )
    }

    /** Devuelve los profesionales asignados en un instante temporal específico. */
    fun activeProfessionalsAt(
        assignments: List<TreatmentProfessionalAssignment>,
        timestampMillis: Long
    ): List<TreatmentProfessionalAssignment> = assignments.filter { a ->
        val started = a.startedAt <= 0L || a.startedAt <= timestampMillis
        val notEnded = a.endedAt == null || a.endedAt >= timestampMillis
        started && notEnded
    }

    fun describeAssignmentDiff(
        previous: List<TreatmentProfessionalAssignment>,
        next: List<TreatmentProfessionalAssignment>
    ): String {
        val prevActive = previous.filter { it.active }
        val nextActive = next.filter { it.active }
        val prevResp = prevActive.firstOrNull { it.role == ROLE_RESPONSIBLE }
        val nextResp = nextActive.firstOrNull { it.role == ROLE_RESPONSIBLE }
        val prevKeys = prevActive.map { assignmentKey(it.doctorId, it.displayName) }.toSet()
        val nextKeys = nextActive.map { assignmentKey(it.doctorId, it.displayName) }.toSet()
        val parts = mutableListOf<String>()
        if (prevResp?.displayName != nextResp?.displayName || prevResp?.doctorId != nextResp?.doctorId) {
            parts += "Responsable: ${prevResp?.displayName ?: "ninguno"} -> ${nextResp?.displayName ?: "ninguno"}."
        }
        val added = nextActive.filter { assignmentKey(it.doctorId, it.displayName) !in prevKeys }
        val removed = prevActive.filter { assignmentKey(it.doctorId, it.displayName) !in nextKeys }
        if (added.isNotEmpty()) {
            parts += "Agregados: ${added.joinToString(", ") { "${it.displayName} (${roleDisplayLabel(it.role)})" }}."
        }
        if (removed.isNotEmpty()) {
            parts += "Pasaron a historial: ${removed.joinToString(", ") { it.displayName }}."
        }
        return parts.joinToString(" ")
    }
}
