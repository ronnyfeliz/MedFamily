package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationShareAction
import com.feliz.medfamilia.data.model.MedicationSharePlanItem
import com.feliz.medfamilia.data.model.TreatmentMedication
import java.text.Normalizer
import java.util.Locale

/**
 * Reglas puras del inventario centralizado de medicamentos (Modelo C-Centralizado):
 * - `medications` es la única fuente de verdad de productos y existencias físicas.
 * - `treatment_medications` referencia un producto existente mediante `inventoryItemId`.
 * - Retrocompatible con enlaces legados (`inventoryItemId == ""`).
 */
object CentralInventoryPolicy {

    enum class LinkBlockReason {
        NONE,
        SCOPE_MISMATCH,
        ALREADY_LINKED,
        ARCHIVED
    }

    data class LinkEligibility(
        val allowed: Boolean,
        val reason: LinkBlockReason = LinkBlockReason.NONE
    )

    data class CompatibleFamilyMedMatch(
        val medication: Medication,
        val isExactMatch: Boolean
    )

    private fun normalizeToken(raw: String): String {
        val trimmed = raw.trim().lowercase(Locale.ROOT)
        if (trimmed.isEmpty()) return ""
        val decomposed = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
        val noDiacritics = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return noDiacritics.replace(Regex("\\s+"), " ")
    }

    const val MUTABLE_SCOPE_POLICY_VERSION = 2

    enum class MedicationScopeChangeBlockReason {
        NONE,
        LEGACY_SCOPE_LOCKED,
        LOCKED_BY_TREATMENT_LOCK,
        LINKED_TO_TREATMENTS,
        LINKED_TO_HISTORICAL_TREATMENTS,
        NOT_OWNER,
        NO_SOURCE_EDIT_PERMISSION
    }

    data class MedicationTreatmentReferences(
        val activeTreatmentIds: Set<String> = emptySet(),
        val finalizedTreatmentIds: Set<String> = emptySet(),
        val archivedTreatmentIds: Set<String> = emptySet()
    ) {
        val activeCount: Int get() = activeTreatmentIds.size
        val finalizedCount: Int get() = finalizedTreatmentIds.size
        val archivedCount: Int get() = archivedTreatmentIds.size
        val totalCount: Int get() = (activeTreatmentIds + finalizedTreatmentIds + archivedTreatmentIds).size
        val hasAnyReference: Boolean get() = totalCount > 0
    }

    data class AssociatedTreatmentInfo(
        val treatmentId: String,
        val treatmentName: String,
        val patientName: String = "",
        val familyId: String = "",
        val familyName: String = "",
        val estado: String = "",
        val treatmentArchived: Boolean = false,
        val linkArchived: Boolean = false,
        val linkId: String = "",
        val dosisSummary: String = ""
    ) {
        val isPersonal: Boolean get() = familyId.isBlank()
        val isFinalized: Boolean
            get() = estado.trim().lowercase(Locale.ROOT) in setOf("finalizado", "completado", "cancelado")
        val statusOrder: Int
            get() = when {
                !treatmentArchived && !linkArchived && !isFinalized -> 0
                !treatmentArchived && !linkArchived && isFinalized -> 1
                else -> 2
            }
    }

    data class MedicationScopeEditState(
        val canChangeScope: Boolean,
        val reason: MedicationScopeChangeBlockReason = MedicationScopeChangeBlockReason.NONE
    )

    fun buildAssociatedTreatments(
        inventoryId: String,
        allLinks: List<TreatmentMedication>,
        treatmentsById: Map<String, com.feliz.medfamilia.data.model.Treatment>,
        familyNamesById: Map<String, String> = emptyMap(),
        onlyReadableTreatments: Boolean = false
    ): List<AssociatedTreatmentInfo> {
        val cleanId = inventoryId.trim()
        if (cleanId.isEmpty()) return emptyList()
        val byTreatment = linkedMapOf<String, AssociatedTreatmentInfo>()
        allLinks.forEach { tm ->
            val matches = tm.inventoryItemId.trim() == cleanId ||
                (tm.inventoryItemId.isBlank() && tm.medicationId.trim() == cleanId)
            val tid = tm.treatmentId.trim()
            if (!matches || tid.isEmpty()) return@forEach
            val tr = treatmentsById[tid]
            if (onlyReadableTreatments && tr == null) return@forEach
            val resolvedFamilyId = (tr?.familyId ?: tm.familyId).trim()
            val linkArchived = !RecordVisibility.isActive(tm)
            val trArchived = tr != null && !RecordVisibility.isActive(tr)
            val dosisLabel = if (tm.dosis > 0.0 && tm.dosisUnidad.isNotBlank()) {
                "${MedicationFormSpec.formatQuantity(tm.dosis)} ${MedicationFormSpec.pluralizeUnit(tm.dosis, tm.dosisUnidad)}"
            } else ""
            val candidate = AssociatedTreatmentInfo(
                treatmentId = tid,
                treatmentName = tr?.nombre?.ifBlank { tid } ?: tid,
                patientName = tr?.patientName.orEmpty(),
                familyId = resolvedFamilyId,
                familyName = if (resolvedFamilyId.isNotEmpty()) familyNamesById[resolvedFamilyId].orEmpty() else "",
                estado = tr?.estado.orEmpty(),
                treatmentArchived = trArchived,
                linkArchived = linkArchived,
                linkId = tm.medicationId,
                dosisSummary = dosisLabel
            )
            val existing = byTreatment[tid]
            // Si un tratamiento tiene tanto un vínculo activo como uno archivado, prioriza el activo.
            if (existing == null || candidate.statusOrder < existing.statusOrder) {
                byTreatment[tid] = candidate
            }
        }
        return byTreatment.values.sortedWith(
            compareBy<AssociatedTreatmentInfo> { it.statusOrder }
                .thenBy { it.isPersonal.not() }
                .thenBy { normalizeToken(it.treatmentName) }
        )
    }

    fun classifyMedicationTreatmentReferences(
        inventoryId: String,
        allLinks: List<TreatmentMedication>,
        treatmentsById: Map<String, com.feliz.medfamilia.data.model.Treatment>
    ): MedicationTreatmentReferences {
        val cleanId = inventoryId.trim()
        if (cleanId.isEmpty()) return MedicationTreatmentReferences()
        val activeIds = mutableSetOf<String>()
        val finalizedIds = mutableSetOf<String>()
        val archivedIds = mutableSetOf<String>()
        allLinks.forEach { tm ->
            val matches = tm.inventoryItemId == cleanId ||
                (tm.inventoryItemId.isBlank() && tm.medicationId == cleanId)
            if (!matches || tm.treatmentId.isBlank()) return@forEach
            val tr = treatmentsById[tm.treatmentId]
            val tmArchived = !RecordVisibility.isActive(tm)
            val trArchived = tr != null && !RecordVisibility.isActive(tr)
            val stateNorm = tr?.estado.orEmpty().trim().lowercase(Locale.ROOT)
            val trFinalized = stateNorm in setOf("finalizado", "completado", "cancelado")
            when {
                tmArchived || trArchived -> archivedIds += tm.treatmentId
                trFinalized -> finalizedIds += tm.treatmentId
                else -> activeIds += tm.treatmentId
            }
        }
        // Prioridad: activo > finalizado > archivado (sin contar dos veces el mismo tratamiento)
        finalizedIds.removeAll(activeIds)
        archivedIds.removeAll(activeIds)
        archivedIds.removeAll(finalizedIds)
        return MedicationTreatmentReferences(
            activeTreatmentIds = activeIds,
            finalizedTreatmentIds = finalizedIds,
            archivedTreatmentIds = archivedIds
        )
    }

    fun canCreateMedicationInFamily(ctx: EffectiveFamilyPermissionContext?): Boolean {
        if (ctx == null || ctx.isSuspended) return false
        return ctx.isPrimaryAdmin || ctx.permissions.medCreate || ctx.permissions.stockCreateProduct
    }

    fun canEditMedicationInFamily(ctx: EffectiveFamilyPermissionContext?): Boolean {
        if (ctx == null || ctx.isSuspended) return false
        return ctx.isPrimaryAdmin || ctx.permissions.medEdit || ctx.permissions.stockEditProduct
    }

    /**
     * Evalúa si un usuario puede modificar la visibilidad (personal <-> familia o entre familias)
     * de un medicamento ya creado, sin romper vínculos activos, finalizados ni archivados
     * y respetando el candado permanente del servidor (`scopePolicyVersion` + `medication_scope_locks`).
     */
    fun evaluateMedicationScopeEdit(
        existingFamilyId: String,
        existingOwnerUid: String,
        currentUid: String,
        activeTreatmentLinksCount: Int,
        sourcePermContext: EffectiveFamilyPermissionContext?,
        historicalTreatmentLinksCount: Int = 0,
        existingScopePolicyVersion: Int = 0,
        isScopeLockedByServer: Boolean = false
    ): MedicationScopeEditState {
        if (existingScopePolicyVersion != MUTABLE_SCOPE_POLICY_VERSION) {
            return MedicationScopeEditState(false, MedicationScopeChangeBlockReason.LEGACY_SCOPE_LOCKED)
        }
        if (isScopeLockedByServer) {
            return MedicationScopeEditState(false, MedicationScopeChangeBlockReason.LOCKED_BY_TREATMENT_LOCK)
        }
        if (activeTreatmentLinksCount > 0) {
            return MedicationScopeEditState(false, MedicationScopeChangeBlockReason.LINKED_TO_TREATMENTS)
        }
        if (historicalTreatmentLinksCount > 0) {
            return MedicationScopeEditState(false, MedicationScopeChangeBlockReason.LINKED_TO_HISTORICAL_TREATMENTS)
        }
        val cleanOwner = existingOwnerUid.trim()
        val cleanCaller = currentUid.trim()
        if (cleanOwner.isEmpty() || cleanCaller.isEmpty() || cleanOwner != cleanCaller) {
            return MedicationScopeEditState(false, MedicationScopeChangeBlockReason.NOT_OWNER)
        }
        if (existingFamilyId.trim().isNotEmpty() && !canEditMedicationInFamily(sourcePermContext)) {
            return MedicationScopeEditState(false, MedicationScopeChangeBlockReason.NO_SOURCE_EDIT_PERMISSION)
        }
        return MedicationScopeEditState(true, MedicationScopeChangeBlockReason.NONE)
    }

    /**
     * Filtra únicamente las familias activas donde el usuario tiene permiso real para crear medicamentos.
     */
    fun eligibleFamiliesForMedicationCreate(
        families: List<Family>,
        permissionsByFamilyId: Map<String, EffectiveFamilyPermissionContext>
    ): List<Family> = families
        .filter { fam ->
            fam.familyId.isNotBlank() &&
                !fam.deleted &&
                canCreateMedicationInFamily(permissionsByFamilyId[fam.familyId])
        }
        .distinctBy { it.familyId }

    /**
     * Si el usuario tiene una sola familia autorizada, se selecciona automáticamente;
     * con múltiples familias se exige selección explícita.
     */
    fun autoSelectedFamilyIdForMedicationCreate(eligibleFamilies: List<Family>): String =
        if (eligibleFamilies.size == 1) eligibleFamilies.first().familyId else ""

    /**
     * Resuelve el `familyId` seguro al guardar un medicamento desde Stock → Agregar/Editar.
     * En edición permite cambiar visibilidad únicamente si no hay tratamientos activos vinculados,
     * el usuario es el propietario y cumple los permisos de origen y destino.
     */
    fun resolveMedicationFamilyIdForSave(
        isEditing: Boolean,
        existingFamilyId: String,
        shareWithFamily: Boolean,
        selectedFamilyId: String,
        eligibleFamilies: List<Family>,
        allowScopeChange: Boolean = false,
        activeTreatmentLinksCount: Int = 0,
        historicalTreatmentLinksCount: Int = 0,
        existingOwnerUid: String = "",
        currentUid: String = "",
        sourcePermContext: EffectiveFamilyPermissionContext? = null,
        existingScopePolicyVersion: Int = 0,
        isScopeLockedByServer: Boolean = false
    ): Result<String> {
        val cleanExisting = existingFamilyId.trim()
        if (isEditing) {
            val desiredFamilyId = if (shareWithFamily) selectedFamilyId.trim() else ""
            if (desiredFamilyId == cleanExisting) {
                return Result.success(cleanExisting)
            }
            if (!allowScopeChange) {
                return Result.failure(
                    SecurityException("No es posible cambiar la visibilidad de este medicamento en este momento.")
                )
            }
            val editState = evaluateMedicationScopeEdit(
                existingFamilyId = cleanExisting,
                existingOwnerUid = existingOwnerUid,
                currentUid = currentUid,
                activeTreatmentLinksCount = activeTreatmentLinksCount,
                sourcePermContext = sourcePermContext,
                historicalTreatmentLinksCount = historicalTreatmentLinksCount,
                existingScopePolicyVersion = existingScopePolicyVersion,
                isScopeLockedByServer = isScopeLockedByServer
            )
            if (!editState.canChangeScope) {
                return when (editState.reason) {
                    MedicationScopeChangeBlockReason.LEGACY_SCOPE_LOCKED -> Result.failure(
                        SecurityException("Por seguridad, los medicamentos creados antes de la política de candado del servidor mantienen su ámbito fijo.")
                    )
                    MedicationScopeChangeBlockReason.LOCKED_BY_TREATMENT_LOCK -> Result.failure(
                        IllegalStateException("Este medicamento ya estuvo vinculado a un tratamiento y su ámbito quedó bloqueado permanentemente en el servidor.")
                    )
                    MedicationScopeChangeBlockReason.LINKED_TO_TREATMENTS -> Result.failure(
                        IllegalStateException(
                            "Este medicamento está vinculado a $activeTreatmentLinksCount tratamiento(s) activo(s). Desvincúlalo primero para cambiar su visibilidad."
                        )
                    )
                    MedicationScopeChangeBlockReason.LINKED_TO_HISTORICAL_TREATMENTS -> Result.failure(
                        IllegalStateException(
                            "Este medicamento tiene referencias en $historicalTreatmentLinksCount tratamiento(s) finalizado(s) o archivado(s). Para preservar el historial y las relaciones, no se cambia su ámbito."
                        )
                    )
                    MedicationScopeChangeBlockReason.NOT_OWNER -> Result.failure(
                        SecurityException("Solo quien creó el medicamento puede cambiar su visibilidad.")
                    )
                    MedicationScopeChangeBlockReason.NO_SOURCE_EDIT_PERMISSION -> Result.failure(
                        SecurityException("No tienes permiso para cambiar la visibilidad en la familia actual.")
                    )
                    MedicationScopeChangeBlockReason.NONE -> Result.success(cleanExisting)
                }
            }
            if (desiredFamilyId.isNotEmpty() && eligibleFamilies.none { it.familyId == desiredFamilyId }) {
                return Result.failure(
                    SecurityException("No tienes permiso para compartir medicamentos en la familia seleccionada.")
                )
            }
            return Result.success(desiredFamilyId)
        }
        if (!shareWithFamily) {
            return Result.success("")
        }
        val cleanSelected = selectedFamilyId.trim()
        if (cleanSelected.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selecciona la familia a la que pertenecerá el medicamento."))
        }
        if (eligibleFamilies.none { it.familyId == cleanSelected }) {
            return Result.failure(SecurityException("No tienes permiso para crear medicamentos en la familia seleccionada."))
        }
        return Result.success(cleanSelected)
    }

    /**
     * Detecta medicamentos activos del tratamiento que no apuntan a un medicamento activo
     * dentro de `targetFamilyId` (personales, legados sin `inventoryItemId`, archivados o de otra familia).
     */
    fun detectPersonalOrIncompatibleTreatmentMeds(
        activeTreatmentMeds: List<TreatmentMedication>,
        inventoryById: Map<String, Medication>,
        targetFamilyId: String
    ): List<TreatmentMedication> {
        val cleanTarget = targetFamilyId.trim()
        return activeTreatmentMeds.filter { tm ->
            if (!RecordVisibility.isActive(tm)) return@filter false
            val invId = tm.inventoryItemId.trim()
            if (invId.isEmpty()) return@filter true
            val inv = inventoryById[invId] ?: return@filter true
            !RecordVisibility.isActive(inv) || inv.familyId.trim() != cleanTarget
        }
    }

    /**
     * Busca medicamentos familiares activos compatibles con el medicamento del tratamiento.
     * Coincidencias exactas (mismo nombre/concentración/presentación) aparecen primero.
     */
    fun compatibleFamilyMedicationsFor(
        tm: TreatmentMedication,
        sourceInventoryMed: Medication?,
        targetFamilyMeds: List<Medication>,
        targetFamilyId: String
    ): List<CompatibleFamilyMedMatch> {
        val cleanTarget = targetFamilyId.trim()
        if (cleanTarget.isEmpty()) return emptyList()
        val srcName = sourceInventoryMed?.nombre?.ifBlank { tm.nombre } ?: tm.nombre
        val srcConc = sourceInventoryMed?.concentracion?.ifBlank { tm.concentracion } ?: tm.concentracion
        val srcType = sourceInventoryMed?.tipo?.ifBlank { tm.tipo } ?: tm.tipo
        val srcTypeNorm = normalizeToken(srcType)
        val exactKey = buildDedupKey(cleanTarget, srcName, srcConc, srcType)

        return targetFamilyMeds
            .filter { RecordVisibility.isActive(it) && it.familyId.trim() == cleanTarget }
            .filter { cand ->
                srcTypeNorm.isEmpty() || normalizeToken(cand.tipo) == srcTypeNorm
            }
            .map { cand ->
                val candKey = cand.dedupKey.takeIf { it.isNotBlank() }
                    ?: buildDedupKey(cand.familyId, cand.nombre, cand.concentracion, cand.tipo)
                CompatibleFamilyMedMatch(
                    medication = cand,
                    isExactMatch = normalizeToken(srcName).isNotEmpty() && candKey == exactKey
                )
            }
            .sortedWith(
                compareByDescending<CompatibleFamilyMedMatch> { it.isExactMatch }
                    .thenBy { normalizeToken(it.medication.nombre) }
                    .thenBy { normalizeToken(it.medication.concentracion) }
            )
    }

    /**
     * Valida que cada medicamento personal/incompatible tenga una resolución válida antes de compartir,
     * sin duplicar enlaces ni duplicar fichas en el inventario de la familia destino.
     */
    fun validateMedicationSharePlan(
        activeTreatmentMeds: List<TreatmentMedication>,
        sourceInventoryById: Map<String, Medication>,
        planItems: List<MedicationSharePlanItem>,
        targetFamilyMeds: List<Medication>,
        targetFamilyId: String,
        canCreateInTarget: Boolean
    ): Result<Unit> {
        val cleanTarget = targetFamilyId.trim()
        if (cleanTarget.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selecciona una familia válida."))
        }
        val needingPlan = detectPersonalOrIncompatibleTreatmentMeds(
            activeTreatmentMeds = activeTreatmentMeds,
            inventoryById = sourceInventoryById,
            targetFamilyId = cleanTarget
        )
        val activeNeedIds = needingPlan.map { it.medicationId }.toSet()
        val planByTmId = planItems.associateBy { it.treatmentMedicationId }

        val targetActiveById = targetFamilyMeds
            .filter { RecordVisibility.isActive(it) && it.familyId.trim() == cleanTarget }
            .associateBy { it.medicationId }

        // IDs familiares ya usados por enlaces compatibles del mismo tratamiento
        val reservedFamilyInvIds = activeTreatmentMeds
            .filter { RecordVisibility.isActive(it) && it.medicationId !in activeNeedIds }
            .map { it.inventoryItemId.trim() }
            .filter { it.isNotEmpty() }
            .toMutableSet()

        val reservedCopyKeys = mutableSetOf<String>()

        for (tm in needingPlan) {
            val item = planByTmId[tm.medicationId]
                ?: return Result.failure(
                    IllegalStateException("Debes elegir cómo gestionar «${tm.nombre}» antes de compartir el tratamiento.")
                )
            val action = runCatching { MedicationShareAction.valueOf(item.action) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("Acción inválida para «${tm.nombre}»."))

            when (action) {
                MedicationShareAction.KEEP_COMPATIBLE -> {
                    return Result.failure(
                        IllegalStateException("«${tm.nombre}» es personal o de otro ámbito; debes vincularlo a un medicamento familiar o crear una ficha familiar independiente.")
                    )
                }
                MedicationShareAction.LINK_EXISTING -> {
                    val chosenId = item.targetInventoryItemId.trim()
                    val chosen = targetActiveById[chosenId]
                        ?: return Result.failure(
                            IllegalStateException("El medicamento familiar seleccionado para «${tm.nombre}» no existe o está archivado en la familia destino.")
                        )
                    if (!reservedFamilyInvIds.add(chosen.medicationId)) {
                        return Result.failure(
                            IllegalStateException("«${chosen.nombre}» ya está asignado a otro medicamento de este mismo tratamiento.")
                        )
                    }
                }
                MedicationShareAction.CREATE_FAMILY_COPY -> {
                    if (!canCreateInTarget) {
                        return Result.failure(
                            SecurityException("No tienes permiso para crear medicamentos nuevos en la familia destino.")
                        )
                    }
                    val srcInv = sourceInventoryById[tm.inventoryItemId.trim()]
                    val copyName = item.medicationName.ifBlank { srcInv?.nombre ?: tm.nombre }
                    val copyConc = item.concentracion.ifBlank { srcInv?.concentracion ?: tm.concentracion }
                    val copyType = item.medicationType.ifBlank { srcInv?.tipo ?: tm.tipo }
                    val existingDup = findDuplicate(
                        candidates = targetFamilyMeds,
                        familyId = cleanTarget,
                        nombre = copyName,
                        concentracion = copyConc,
                        tipo = copyType
                    )
                    if (existingDup != null) {
                        return Result.failure(
                            IllegalStateException("Ya existe «${existingDup.nombre}» en el inventario familiar. Vincúlalo a ese registro en lugar de duplicarlo.")
                        )
                    }
                    val key = buildDedupKey(cleanTarget, copyName, copyConc, copyType)
                    if (!reservedCopyKeys.add(key)) {
                        return Result.failure(
                            IllegalStateException("No se pueden crear dos fichas familiares idénticas para «$copyName».")
                        )
                    }
                }
            }
        }
        return Result.success(Unit)
    }

    /**
     * Construye una ficha familiar independiente con existencias en 0.
     * Nunca transfiere ni altera las existencias del inventario personal.
     */
    fun buildIndependentFamilyCopy(
        planItem: MedicationSharePlanItem,
        targetFamilyId: String,
        actorUid: String,
        newMedicationId: String,
        nowMillis: Long
    ): Medication {
        val cleanFam = targetFamilyId.trim()
        val profile = MedicationFormSpec.profileFor(planItem.medicationType.ifBlank { "pastilla" })
        val cleanName = planItem.medicationName.trim()
        val cleanConc = planItem.concentracion.trim()
        val cleanType = planItem.medicationType.ifBlank { "pastilla" }
        return Medication(
            medicationId = newMedicationId,
            patientId = "paciente_principal",
            familyId = cleanFam,
            userId = actorUid,
            nombre = cleanName,
            activo = true,
            stockDisponible = false,
            tipo = cleanType,
            stockCantidad = 0.0,
            stockMinimo = planItem.stockMinimo.coerceAtLeast(0.0),
            purchaseUnit = planItem.purchaseUnit,
            inventoryUnit = planItem.inventoryUnit.ifBlank { profile.defaultInventoryUnit },
            dispenseUnit = planItem.dispenseUnit.ifBlank { profile.defaultConsumptionUnit },
            unitsPerPurchase = planItem.unitsPerPurchase.takeIf { it > 0.0 } ?: 1.0,
            concentracion = cleanConc,
            viaAdministracion = planItem.viaAdministracion.ifBlank { profile.defaultRoute },
            dosisPorToma = planItem.dosisPorToma.coerceAtLeast(0.0),
            dosisUnidad = planItem.dosisUnidad.ifBlank { profile.defaultDoseUnit },
            cantidadPorToma = planItem.cantidadPorToma.coerceAtLeast(0.0),
            instruccionesEspeciales = planItem.instruccionesEspeciales.trim(),
            sinFrecuenciaPeriodica = true,
            trackStock = true,
            dedupKey = buildDedupKey(cleanFam, cleanName, cleanConc, cleanType),
            createdAt = nowMillis,
            updatedAt = nowMillis
        )
    }

    /**
     * Clave determinística de deduplicación dentro de un ámbito (familia o personal).
     * Distingue concentración y presentación: Ibuprofeno 400 mg pastilla != 600 mg pastilla != jarabe.
     */
    fun buildDedupKey(
        familyId: String,
        nombre: String,
        concentracion: String,
        tipo: String
    ): String {
        val scope = familyId.trim().ifBlank { "PERSONAL" }
        return listOf(
            scope,
            normalizeToken(nombre),
            normalizeToken(concentracion),
            normalizeToken(tipo)
        ).joinToString("|")
    }

    /**
     * Busca un medicamento activo duplicado en el mismo ámbito (`familyId` y, si es personal, `userId`).
     */
    fun findDuplicate(
        candidates: List<Medication>,
        familyId: String,
        nombre: String,
        concentracion: String,
        tipo: String,
        ownerUid: String = "",
        excludeMedicationId: String = ""
    ): Medication? {
        val targetName = normalizeToken(nombre)
        if (targetName.isEmpty()) return null
        val targetKey = buildDedupKey(familyId, nombre, concentracion, tipo)
        val cleanFam = familyId.trim()
        val cleanExclude = excludeMedicationId.trim()
        val cleanUid = ownerUid.trim()
        return candidates.firstOrNull { med ->
            if (!RecordVisibility.isActive(med)) return@firstOrNull false
            if (cleanExclude.isNotBlank() && med.medicationId == cleanExclude) return@firstOrNull false
            if (med.familyId.trim() != cleanFam) return@firstOrNull false
            if (cleanFam.isEmpty() && cleanUid.isNotBlank() && med.userId.isNotBlank() && med.userId != cleanUid) {
                return@firstOrNull false
            }
            val key = med.dedupKey.takeIf { it.isNotBlank() }
                ?: buildDedupKey(med.familyId, med.nombre, med.concentracion, med.tipo)
            key == targetKey
        }
    }

    fun isLinked(link: TreatmentMedication): Boolean = link.inventoryItemId.isNotBlank()

    fun resolveEffectiveStock(
        link: TreatmentMedication,
        inventoryById: Map<String, Medication>
    ): Double {
        if (link.inventoryItemId.isNotBlank()) {
            inventoryById[link.inventoryItemId]?.let { return it.stockCantidad.coerceAtLeast(0.0) }
        }
        return link.stockActual.coerceAtLeast(0.0)
    }

    /**
     * Devuelve el stock visible para el usuario actual sin filtrar `link.stockActual`
     * cuando el enlace apunta a una ficha de inventario en otro ámbito (privada/inaccesible).
     */
    fun resolveVisibleStock(
        link: TreatmentMedication,
        inventoryById: Map<String, Medication>
    ): Double? {
        if (link.inventoryItemId.isNotBlank()) {
            val inv = inventoryById[link.inventoryItemId] ?: return null
            return inv.stockCantidad.coerceAtLeast(0.0)
        }
        return link.stockActual.coerceAtLeast(0.0)
    }

    fun isInventoryAccessible(
        link: TreatmentMedication,
        inventoryById: Map<String, Medication>
    ): Boolean = link.inventoryItemId.isBlank() || link.inventoryItemId in inventoryById

    fun resolveEffectiveAvailable(
        link: TreatmentMedication,
        inventoryById: Map<String, Medication>
    ): Boolean {
        if (link.inventoryItemId.isNotBlank()) {
            inventoryById[link.inventoryItemId]?.let { return it.stockDisponible && it.stockCantidad > 0.0 }
        }
        return link.stockActual > 0.0
    }

    fun evaluateLinkEligibility(
        inventoryMed: Medication,
        treatmentFamilyId: String,
        existingLinksInTreatment: List<TreatmentMedication>
    ): LinkEligibility {
        if (!RecordVisibility.isActive(inventoryMed)) {
            return LinkEligibility(allowed = false, reason = LinkBlockReason.ARCHIVED)
        }
        if (inventoryMed.familyId.trim() != treatmentFamilyId.trim()) {
            return LinkEligibility(allowed = false, reason = LinkBlockReason.SCOPE_MISMATCH)
        }
        val alreadyLinked = existingLinksInTreatment.any { link ->
            RecordVisibility.isActive(link) && (
                link.inventoryItemId == inventoryMed.medicationId ||
                    (link.inventoryItemId.isBlank() && link.medicationId == inventoryMed.medicationId)
                )
        }
        if (alreadyLinked) {
            return LinkEligibility(allowed = false, reason = LinkBlockReason.ALREADY_LINKED)
        }
        return LinkEligibility(allowed = true, reason = LinkBlockReason.NONE)
    }

    fun countActiveTreatmentsUsing(
        inventoryId: String,
        allLinks: List<TreatmentMedication>
    ): Int {
        if (inventoryId.isBlank()) return 0
        return allLinks
            .filter { link ->
                RecordVisibility.isActive(link) &&
                    link.treatmentId.isNotBlank() &&
                    (link.inventoryItemId == inventoryId ||
                        (link.inventoryItemId.isBlank() && link.medicationId == inventoryId))
            }
            .map { it.treatmentId }
            .distinct()
            .size
    }

    fun filterEligibleForTreatment(
        inventoryMeds: List<Medication>,
        treatmentFamilyId: String,
        query: String = ""
    ): List<Medication> {
        val normQ = normalizeToken(query)
        val cleanFam = treatmentFamilyId.trim()
        return inventoryMeds
            .filter { RecordVisibility.isActive(it) && it.familyId.trim() == cleanFam }
            .filter { med ->
                normQ.isEmpty() ||
                    normalizeToken(med.nombre).contains(normQ) ||
                    normalizeToken(med.concentracion).contains(normQ) ||
                    normalizeToken(med.tipo).contains(normQ)
            }
            .sortedBy { it.nombre.lowercase(Locale.ROOT) }
    }
}
