package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationShareAction
import com.feliz.medfamilia.data.model.MedicationSharePlanItem
import com.feliz.medfamilia.data.model.TreatmentMedication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CentralInventoryPolicyTest {

    private val ibu400 = Medication(
        medicationId = "inv_ibu_400",
        familyId = "fam_A",
        userId = "u1",
        nombre = "Ibuprofeno",
        concentracion = "400 mg",
        tipo = "pastilla",
        stockCantidad = 20.0,
        stockDisponible = true,
        activo = true
    )

    @Test
    fun `1_deduplicacion_normaliza_acentos_espacios_y_respeta_concentracion_y_forma`() {
        val dup = CentralInventoryPolicy.findDuplicate(
            candidates = listOf(ibu400),
            familyId = "fam_A",
            nombre = "  ibuproféno ",
            concentracion = "400  MG",
            tipo = "pastilla"
        )
        assertNotNull(dup)
        assertEquals("inv_ibu_400", dup?.medicationId)

        // Distinta concentración o presentación NO es duplicado
        assertNull(
            CentralInventoryPolicy.findDuplicate(
                candidates = listOf(ibu400),
                familyId = "fam_A",
                nombre = "Ibuprofeno",
                concentracion = "600 mg",
                tipo = "pastilla"
            )
        )
        assertNull(
            CentralInventoryPolicy.findDuplicate(
                candidates = listOf(ibu400),
                familyId = "fam_A",
                nombre = "Ibuprofeno",
                concentracion = "400 mg",
                tipo = "jarabe"
            )
        )
        // Ámbito distinto (personal vs familia) NO es duplicado
        assertNull(
            CentralInventoryPolicy.findDuplicate(
                candidates = listOf(ibu400),
                familyId = "",
                nombre = "Ibuprofeno",
                concentracion = "400 mg",
                tipo = "pastilla",
                ownerUid = "u1"
            )
        )
        // Editar el mismo medicamento se excluye a sí mismo
        assertNull(
            CentralInventoryPolicy.findDuplicate(
                candidates = listOf(ibu400),
                familyId = "fam_A",
                nombre = "Ibuprofeno",
                concentracion = "400 mg",
                tipo = "pastilla",
                excludeMedicationId = "inv_ibu_400"
            )
        )
    }

    @Test
    fun `2_asociar_a_multiples_tratamientos_comparte_stock_unico_y_bloquea_duplicado_en_mismo_tratamiento`() {
        val linkTr1 = TreatmentMedication(
            medicationId = "link_1",
            inventoryItemId = "inv_ibu_400",
            treatmentId = "tr_1",
            familyId = "fam_A",
            nombre = "Ibuprofeno",
            stockActual = 999.0 // valor en caché viejo: debe ignorarse
        )
        val linkTr2 = TreatmentMedication(
            medicationId = "link_2",
            inventoryItemId = "inv_ibu_400",
            treatmentId = "tr_2",
            familyId = "fam_A",
            nombre = "Ibuprofeno",
            stockActual = 1.0 // valor en caché viejo: debe ignorarse
        )
        val invMap = mapOf("inv_ibu_400" to ibu400)

        assertEquals(20.0, CentralInventoryPolicy.resolveEffectiveStock(linkTr1, invMap), 1e-6)
        assertEquals(20.0, CentralInventoryPolicy.resolveEffectiveStock(linkTr2, invMap), 1e-6)
        assertEquals(2, CentralInventoryPolicy.countActiveTreatmentsUsing("inv_ibu_400", listOf(linkTr1, linkTr2)))

        // En el mismo tratamiento tr_1, no se permite duplicar el enlace
        val sameTrElig = CentralInventoryPolicy.evaluateLinkEligibility(ibu400, "fam_A", listOf(linkTr1))
        assertFalse(sameTrElig.allowed)
        assertEquals(CentralInventoryPolicy.LinkBlockReason.ALREADY_LINKED, sameTrElig.reason)

        // En un tratamiento distinto tr_3 del mismo ámbito, SÍ se permite
        val otherTrElig = CentralInventoryPolicy.evaluateLinkEligibility(ibu400, "fam_A", listOf(linkTr1))
        assertTrue(CentralInventoryPolicy.evaluateLinkEligibility(ibu400, "fam_A", emptyList()).allowed)
        assertFalse(sameTrElig.allowed)
        assertTrue(otherTrElig.reason == CentralInventoryPolicy.LinkBlockReason.ALREADY_LINKED)

        // En ámbito distinto (personal), NO se permite mezclar
        val crossScope = CentralInventoryPolicy.evaluateLinkEligibility(ibu400, "", emptyList())
        assertFalse(crossScope.allowed)
        assertEquals(CentralInventoryPolicy.LinkBlockReason.SCOPE_MISMATCH, crossScope.reason)
    }

    @Test
    fun `3_consumo_en_dos_tratamientos_y_reversion_a_pendiente_actualizan_saldo_unico_sin_duplicar`() {
        val take1 = DoseStockPolicy.computeDeduction(doseAmount = 1.0, currentStock = ibu400.stockCantidad)
        assertEquals(1.0, take1.actualDeducted, 1e-6)
        assertEquals(19.0, take1.newStock, 1e-6)

        val take2 = DoseStockPolicy.computeDeduction(doseAmount = 2.0, currentStock = take1.newStock)
        assertEquals(2.0, take2.actualDeducted, 1e-6)
        assertEquals(17.0, take2.newStock, 1e-6)

        val revert1 = DoseStockPolicy.computeReversal(
            previousState = "TOMADO",
            savedStockDeducted = take1.actualDeducted,
            doseAmount = 1.0,
            currentStock = take2.newStock
        )
        assertEquals(1.0, revert1.delta, 1e-6)
        assertEquals(18.0, revert1.newStock, 1e-6)
        assertEquals(0.0, revert1.stockDeductedAfter, 1e-6)
    }

    @Test
    fun `4_registro_legado_sin_inventoryItemId_mantiene_compatibilidad`() {
        val legacy = TreatmentMedication(
            medicationId = "legacy_1",
            inventoryItemId = "",
            treatmentId = "tr_leg",
            familyId = "fam_A",
            stockActual = 7.0
        )
        assertFalse(CentralInventoryPolicy.isLinked(legacy))
        assertEquals(7.0, CentralInventoryPolicy.resolveEffectiveStock(legacy, emptyMap()), 1e-6)
        assertTrue(CentralInventoryPolicy.resolveEffectiveAvailable(legacy, emptyMap()))
        assertEquals(1, CentralInventoryPolicy.countActiveTreatmentsUsing("legacy_1", listOf(legacy)))
    }

    @Test
    fun `5_multi_familia_al_crear_filtra_por_permiso_y_autoselecciona_solo_si_hay_una`() {
        val famAllowed1 = Family(familyId = "fam_1", name = "Familia Uno")
        val famAllowed2 = Family(familyId = "fam_2", name = "Familia Dos")
        val famReadOnly = Family(familyId = "fam_ro", name = "Familia Lectura")
        val famSuspended = Family(familyId = "fam_susp", name = "Familia Suspendida")
        val famDeleted = Family(familyId = "fam_del", name = "Familia Borrada", deleted = true)

        val perms = mapOf(
            "fam_1" to EffectiveFamilyPermissionContext(
                familyId = "fam_1",
                uid = "u1",
                profile = FamilyPermissionProfile.OPERATIONAL,
                effectiveRole = "cuidador",
                permissions = FamilyPermissions(medCreate = true)
            ),
            "fam_2" to EffectiveFamilyPermissionContext(
                familyId = "fam_2",
                uid = "u1",
                profile = FamilyPermissionProfile.CUSTOM,
                effectiveRole = "cuidador",
                permissions = FamilyPermissions(stockCreateProduct = true)
            ),
            "fam_ro" to EffectiveFamilyPermissionContext(
                familyId = "fam_ro",
                uid = "u1",
                profile = FamilyPermissionProfile.READ_ONLY,
                effectiveRole = "lectura",
                permissions = FamilyPermissions(medView = true)
            ),
            "fam_susp" to EffectiveFamilyPermissionContext(
                familyId = "fam_susp",
                uid = "u1",
                profile = FamilyPermissionProfile.PRIMARY_ADMIN,
                effectiveRole = "admin",
                permissions = FamilyPermissions.fullPersonal(),
                isPrimaryAdmin = true,
                isSuspended = true
            ),
            "fam_del" to EffectiveFamilyPermissionContext(
                familyId = "fam_del",
                uid = "u1",
                profile = FamilyPermissionProfile.PRIMARY_ADMIN,
                effectiveRole = "admin",
                permissions = FamilyPermissions.fullPersonal(),
                isPrimaryAdmin = true
            )
        )

        val eligibleMulti = CentralInventoryPolicy.eligibleFamiliesForMedicationCreate(
            listOf(famAllowed1, famAllowed2, famReadOnly, famSuspended, famDeleted),
            perms
        )
        assertEquals(listOf("fam_1", "fam_2"), eligibleMulti.map { it.familyId })
        assertEquals("", CentralInventoryPolicy.autoSelectedFamilyIdForMedicationCreate(eligibleMulti))
        assertTrue(
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = false,
                existingFamilyId = "",
                shareWithFamily = true,
                selectedFamilyId = "",
                eligibleFamilies = eligibleMulti
            ).isFailure
        )
        assertTrue(
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = false,
                existingFamilyId = "",
                shareWithFamily = true,
                selectedFamilyId = "fam_ro",
                eligibleFamilies = eligibleMulti
            ).isFailure
        )
        assertEquals(
            "fam_2",
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = false,
                existingFamilyId = "",
                shareWithFamily = true,
                selectedFamilyId = "fam_2",
                eligibleFamilies = eligibleMulti
            ).getOrThrow()
        )

        val eligibleSingle = CentralInventoryPolicy.eligibleFamiliesForMedicationCreate(
            listOf(famAllowed1, famReadOnly),
            perms
        )
        assertEquals("fam_1", CentralInventoryPolicy.autoSelectedFamilyIdForMedicationCreate(eligibleSingle))

        // En edición, mantener el mismo ámbito siempre es válido
        assertEquals(
            "",
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = true,
                existingFamilyId = "",
                shareWithFamily = false,
                selectedFamilyId = "",
                eligibleFamilies = eligibleMulti
            ).getOrThrow()
        )
        assertEquals(
            "fam_1",
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = true,
                existingFamilyId = "fam_1",
                shareWithFamily = true,
                selectedFamilyId = "fam_1",
                eligibleFamilies = eligibleMulti
            ).getOrThrow()
        )
        // Sin allowScopeChange en edición se rechaza cambiar ámbito
        assertTrue(
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = true,
                existingFamilyId = "",
                shareWithFamily = true,
                selectedFamilyId = "fam_1",
                eligibleFamilies = eligibleMulti
            ).isFailure
        )
        assertTrue(
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = true,
                existingFamilyId = "fam_1",
                shareWithFamily = false,
                selectedFamilyId = "",
                eligibleFamilies = eligibleMulti
            ).isFailure
        )

        // Con allowScopeChange, sin vínculos activos y siendo propietario autorizado:
        val editPermCtx = EffectiveFamilyPermissionContext(
            familyId = "fam_1",
            uid = "u1",
            profile = FamilyPermissionProfile.OPERATIONAL,
            effectiveRole = "cuidador",
            permissions = FamilyPermissions(medEdit = true, stockEditProduct = true)
        )
        val noEditPermCtx = EffectiveFamilyPermissionContext(
            familyId = "fam_1",
            uid = "u1",
            profile = FamilyPermissionProfile.READ_ONLY,
            effectiveRole = "lectura",
            permissions = FamilyPermissions(medView = true)
        )

        // Personal -> Familia autorizada (OK solo con scopePolicyVersion == 2 y sin candado del servidor)
        assertEquals(
            "fam_2",
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = true,
                existingFamilyId = "",
                shareWithFamily = true,
                selectedFamilyId = "fam_2",
                eligibleFamilies = eligibleMulti,
                allowScopeChange = true,
                activeTreatmentLinksCount = 0,
                existingOwnerUid = "u1",
                currentUid = "u1",
                sourcePermContext = null,
                existingScopePolicyVersion = CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION,
                isScopeLockedByServer = false
            ).getOrThrow()
        )
        // Bloqueado si el medicamento es legado (scopePolicyVersion == 0)
        assertEquals(
            CentralInventoryPolicy.MedicationScopeChangeBlockReason.LEGACY_SCOPE_LOCKED,
            CentralInventoryPolicy.evaluateMedicationScopeEdit(
                existingFamilyId = "",
                existingOwnerUid = "u1",
                currentUid = "u1",
                activeTreatmentLinksCount = 0,
                sourcePermContext = null,
                existingScopePolicyVersion = 0,
                isScopeLockedByServer = false
            ).reason
        )
        // Bloqueado si el servidor tiene candado permanente (medication_scope_locks)
        assertEquals(
            CentralInventoryPolicy.MedicationScopeChangeBlockReason.LOCKED_BY_TREATMENT_LOCK,
            CentralInventoryPolicy.evaluateMedicationScopeEdit(
                existingFamilyId = "",
                existingOwnerUid = "u1",
                currentUid = "u1",
                activeTreatmentLinksCount = 0,
                sourcePermContext = null,
                existingScopePolicyVersion = CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION,
                isScopeLockedByServer = true
            ).reason
        )
        // Familia A -> Personal (OK con permiso de edición en A y siendo propietario)
        assertEquals(
            "",
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = true,
                existingFamilyId = "fam_1",
                shareWithFamily = false,
                selectedFamilyId = "",
                eligibleFamilies = eligibleMulti,
                allowScopeChange = true,
                activeTreatmentLinksCount = 0,
                existingOwnerUid = "u1",
                currentUid = "u1",
                sourcePermContext = editPermCtx,
                existingScopePolicyVersion = CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION,
                isScopeLockedByServer = false
            ).getOrThrow()
        )
        // Familia A -> Familia B (OK con edición en A + creación en B)
        assertEquals(
            "fam_2",
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = true,
                existingFamilyId = "fam_1",
                shareWithFamily = true,
                selectedFamilyId = "fam_2",
                eligibleFamilies = eligibleMulti,
                allowScopeChange = true,
                activeTreatmentLinksCount = 0,
                existingOwnerUid = "u1",
                currentUid = "u1",
                sourcePermContext = editPermCtx,
                existingScopePolicyVersion = CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION,
                isScopeLockedByServer = false
            ).getOrThrow()
        )
        // Bloqueado si tiene tratamientos activos vinculados
        assertEquals(
            CentralInventoryPolicy.MedicationScopeChangeBlockReason.LINKED_TO_TREATMENTS,
            CentralInventoryPolicy.evaluateMedicationScopeEdit(
                "fam_1", "u1", "u1", 2, editPermCtx,
                existingScopePolicyVersion = CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION
            ).reason
        )
        assertTrue(
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = true,
                existingFamilyId = "fam_1",
                shareWithFamily = false,
                selectedFamilyId = "",
                eligibleFamilies = eligibleMulti,
                allowScopeChange = true,
                activeTreatmentLinksCount = 1,
                existingOwnerUid = "u1",
                currentUid = "u1",
                sourcePermContext = editPermCtx,
                existingScopePolicyVersion = CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION
            ).isFailure
        )
        // Bloqueado si no es el propietario
        assertEquals(
            CentralInventoryPolicy.MedicationScopeChangeBlockReason.NOT_OWNER,
            CentralInventoryPolicy.evaluateMedicationScopeEdit(
                "fam_1", "other", "u1", 0, editPermCtx,
                existingScopePolicyVersion = CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION
            ).reason
        )
        // Bloqueado si no tiene permiso de edición en familia origen
        assertEquals(
            CentralInventoryPolicy.MedicationScopeChangeBlockReason.NO_SOURCE_EDIT_PERMISSION,
            CentralInventoryPolicy.evaluateMedicationScopeEdit(
                "fam_1", "u1", "u1", 0, noEditPermCtx,
                existingScopePolicyVersion = CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION
            ).reason
        )
        // Bloqueado si la familia destino no está autorizada
        assertTrue(
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = true,
                existingFamilyId = "",
                shareWithFamily = true,
                selectedFamilyId = "fam_ro",
                eligibleFamilies = eligibleMulti,
                allowScopeChange = true,
                activeTreatmentLinksCount = 0,
                existingOwnerUid = "u1",
                currentUid = "u1",
                sourcePermContext = null,
                existingScopePolicyVersion = CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION
            ).isFailure
        )

        // Referencias activas, finalizadas y archivadas clasificadas correctamente
        val activeTr = com.feliz.medfamilia.data.model.Treatment(
            treatmentId = "tr_act", estado = "Activo", archived = false
        )
        val finalizedTr = com.feliz.medfamilia.data.model.Treatment(
            treatmentId = "tr_fin", estado = "Finalizado", archived = false
        )
        val completedTr = com.feliz.medfamilia.data.model.Treatment(
            treatmentId = "tr_comp", estado = "Completado", archived = false
        )
        val archivedTr = com.feliz.medfamilia.data.model.Treatment(
            treatmentId = "tr_arch", estado = "Activo", archived = true
        )
        val refs = CentralInventoryPolicy.classifyMedicationTreatmentReferences(
            inventoryId = "inv_x",
            allLinks = listOf(
                TreatmentMedication(medicationId = "tm_a", inventoryItemId = "inv_x", treatmentId = "tr_act", archived = false),
                TreatmentMedication(medicationId = "tm_f", inventoryItemId = "inv_x", treatmentId = "tr_fin", archived = false),
                TreatmentMedication(medicationId = "tm_c", inventoryItemId = "inv_x", treatmentId = "tr_comp", archived = false),
                TreatmentMedication(medicationId = "tm_ar", inventoryItemId = "inv_x", treatmentId = "tr_arch", archived = false),
                TreatmentMedication(medicationId = "tm_ar2", inventoryItemId = "inv_x", treatmentId = "tr_act_2", archived = true)
            ),
            treatmentsById = mapOf(
                "tr_act" to activeTr,
                "tr_fin" to finalizedTr,
                "tr_comp" to completedTr,
                "tr_arch" to archivedTr
            )
        )
        assertEquals(1, refs.activeCount)
        assertEquals(2, refs.finalizedCount)
        assertEquals(2, refs.archivedCount)
        assertEquals(5, refs.totalCount)

        // Bloqueado si tiene referencias en tratamientos finalizados o archivados (sin activos)
        assertEquals(
            CentralInventoryPolicy.MedicationScopeChangeBlockReason.LINKED_TO_HISTORICAL_TREATMENTS,
            CentralInventoryPolicy.evaluateMedicationScopeEdit(
                existingFamilyId = "",
                existingOwnerUid = "u1",
                currentUid = "u1",
                activeTreatmentLinksCount = 0,
                sourcePermContext = null,
                historicalTreatmentLinksCount = 1,
                existingScopePolicyVersion = CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION
            ).reason
        )
        assertTrue(
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = true,
                existingFamilyId = "",
                shareWithFamily = true,
                selectedFamilyId = "fam_1",
                eligibleFamilies = eligibleMulti,
                allowScopeChange = true,
                activeTreatmentLinksCount = 0,
                historicalTreatmentLinksCount = 2,
                existingOwnerUid = "u1",
                currentUid = "u1",
                sourcePermContext = null,
                existingScopePolicyVersion = CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION
            ).isFailure
        )
        // Cancelar / mantener el ámbito original siempre retorna el familyId original intacto
        assertEquals(
            "",
            CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                isEditing = true,
                existingFamilyId = "",
                shareWithFamily = false,
                selectedFamilyId = "",
                eligibleFamilies = eligibleMulti,
                allowScopeChange = true,
                activeTreatmentLinksCount = 0,
                historicalTreatmentLinksCount = 2,
                existingOwnerUid = "u1",
                currentUid = "u1",
                sourcePermContext = null
            ).getOrThrow()
        )
    }

    @Test
    fun `6_compartir_tratamiento_detecta_personales_valida_resolucion_y_copia_en_stock_cero`() {
        val personalMed = Medication(
            medicationId = "pers_1",
            familyId = "",
            userId = "u1",
            nombre = "La Verde",
            concentracion = "10 mg",
            tipo = "pastilla",
            stockCantidad = 29.0,
            stockMinimo = 5.0,
            stockDisponible = true,
            activo = true
        )
        val personalSyrup = Medication(
            medicationId = "pers_2",
            familyId = "",
            userId = "u1",
            nombre = "Jarabe Tos",
            concentracion = "5 ml",
            tipo = "jarabe",
            stockCantidad = 100.0,
            stockMinimo = 10.0,
            stockDisponible = true,
            activo = true
        )
        val famExact = Medication(
            medicationId = "fam_lv",
            familyId = "fam_A",
            userId = "admin",
            nombre = "la verde",
            concentracion = "10 mg",
            tipo = "pastilla",
            stockCantidad = 4.0,
            activo = true
        )
        val famOtherTab = Medication(
            medicationId = "fam_other_tab",
            familyId = "fam_A",
            userId = "admin",
            nombre = "Paracetamol",
            concentracion = "500 mg",
            tipo = "pastilla",
            stockCantidad = 12.0,
            activo = true
        )
        val tm1 = TreatmentMedication(
            medicationId = "tm_1",
            inventoryItemId = "pers_1",
            treatmentId = "tr_p",
            familyId = "",
            nombre = "La Verde",
            tipo = "pastilla",
            concentracion = "10 mg"
        )
        val tm2 = TreatmentMedication(
            medicationId = "tm_2",
            inventoryItemId = "pers_2",
            treatmentId = "tr_p",
            familyId = "",
            nombre = "Jarabe Tos",
            tipo = "jarabe",
            concentracion = "5 ml"
        )
        val srcMap = mapOf("pers_1" to personalMed, "pers_2" to personalSyrup)
        val famMeds = listOf(famExact, famOtherTab)

        val needing = CentralInventoryPolicy.detectPersonalOrIncompatibleTreatmentMeds(
            listOf(tm1, tm2), srcMap, "fam_A"
        )
        assertEquals(2, needing.size)

        val compat = CentralInventoryPolicy.compatibleFamilyMedicationsFor(tm1, personalMed, famMeds, "fam_A")
        assertEquals(2, compat.size)
        assertEquals("fam_lv", compat.first().medication.medicationId)
        assertTrue(compat.first().isExactMatch)

        // Falta plan -> rechazado
        assertTrue(
            CentralInventoryPolicy.validateMedicationSharePlan(
                listOf(tm1, tm2), srcMap, emptyList(), famMeds, "fam_A", canCreateInTarget = true
            ).isFailure
        )

        // Crear copia cuando ya existe duplicado exacto -> rechazado
        val dupCopyPlan = listOf(
            MedicationSharePlanItem(
                treatmentMedicationId = "tm_1",
                medicationName = "La Verde",
                medicationType = "pastilla",
                concentracion = "10 mg",
                action = MedicationShareAction.CREATE_FAMILY_COPY.name
            ),
            MedicationSharePlanItem(
                treatmentMedicationId = "tm_2",
                medicationName = "Jarabe Tos",
                medicationType = "jarabe",
                concentracion = "5 ml",
                action = MedicationShareAction.CREATE_FAMILY_COPY.name
            )
        )
        assertTrue(
            CentralInventoryPolicy.validateMedicationSharePlan(
                listOf(tm1, tm2), srcMap, dupCopyPlan, famMeds, "fam_A", canCreateInTarget = true
            ).isFailure
        )

        // Plan válido: vincular tm_1 al exacto + crear ficha independiente para tm_2
        val validPlan = listOf(
            MedicationSharePlanItem(
                treatmentMedicationId = "tm_1",
                medicationName = "La Verde",
                medicationType = "pastilla",
                concentracion = "10 mg",
                action = MedicationShareAction.LINK_EXISTING.name,
                targetInventoryItemId = "fam_lv",
                targetInventoryName = "la verde"
            ),
            MedicationSharePlanItem(
                treatmentMedicationId = "tm_2",
                medicationName = "Jarabe Tos",
                medicationType = "jarabe",
                concentracion = "5 ml",
                stockMinimo = 10.0,
                action = MedicationShareAction.CREATE_FAMILY_COPY.name
            )
        )
        assertTrue(
            CentralInventoryPolicy.validateMedicationSharePlan(
                listOf(tm1, tm2), srcMap, validPlan, famMeds, "fam_A", canCreateInTarget = true
            ).isSuccess
        )
        // Sin permiso para crear en la familia -> CREATE_FAMILY_COPY rechazado
        assertTrue(
            CentralInventoryPolicy.validateMedicationSharePlan(
                listOf(tm1, tm2), srcMap, validPlan, famMeds, "fam_A", canCreateInTarget = false
            ).isFailure
        )

        // La copia familiar independiente nace en stock 0 y NO toca el personal
        val copyMed = CentralInventoryPolicy.buildIndependentFamilyCopy(
            planItem = validPlan[1],
            targetFamilyId = "fam_A",
            actorUid = "u1",
            newMedicationId = "fam_copy_2",
            nowMillis = 123456789L
        )
        assertEquals("fam_A", copyMed.familyId)
        assertEquals(0.0, copyMed.stockCantidad, 1e-6)
        assertFalse(copyMed.stockDisponible)
        assertEquals(29.0, personalMed.stockCantidad, 1e-6)
        assertEquals(100.0, personalSyrup.stockCantidad, 1e-6)
    }

    @Test
    fun `7_herencia_de_visibilidad_no_filtra_stock_privado_cuando_ficha_de_inventario_no_es_accesible`() {
        val linkedPrivateTm = TreatmentMedication(
            medicationId = "tm_shared_priv",
            inventoryItemId = "inv_priv_1",
            treatmentId = "tr_shared",
            familyId = "fam_A",
            stockInicial = 20.0,
            stockActual = 20.0,
            stockMinimo = 5.0
        )
        // Sin acceso a inv_priv_1 (ej. otro miembro de la familia) -> no devuelve stockActual ni lo marca accesible
        assertFalse(CentralInventoryPolicy.isInventoryAccessible(linkedPrivateTm, emptyMap()))
        assertNull(CentralInventoryPolicy.resolveVisibleStock(linkedPrivateTm, emptyMap()))

        // Con acceso a inv_priv_1 (ej. propietario) -> sí devuelve el stock vivo del inventario centralizado
        val invMap = mapOf(
            "inv_priv_1" to Medication(
                medicationId = "inv_priv_1",
                familyId = "",
                stockCantidad = 17.0,
                stockDisponible = true
            )
        )
        assertTrue(CentralInventoryPolicy.isInventoryAccessible(linkedPrivateTm, invMap))
        assertEquals(17.0, CentralInventoryPolicy.resolveVisibleStock(linkedPrivateTm, invMap)!!, 1e-6)

        // Registro legado sin inventoryItemId sigue usando su propio stockActual
        val legacyTm = linkedPrivateTm.copy(inventoryItemId = "", stockActual = 8.0)
        assertTrue(CentralInventoryPolicy.isInventoryAccessible(legacyTm, emptyMap()))
        assertEquals(8.0, CentralInventoryPolicy.resolveVisibleStock(legacyTm, emptyMap())!!, 1e-6)
    }
}
