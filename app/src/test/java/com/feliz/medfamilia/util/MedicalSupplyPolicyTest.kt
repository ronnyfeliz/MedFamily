package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.MedicalSupply
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.SupplyCategory
import com.feliz.medfamilia.data.model.SupplyExpiryStatus
import com.feliz.medfamilia.data.model.SupplyStockStatus
import com.feliz.medfamilia.data.repository.MedicalSupplyRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MedicalSupplyPolicyTest {

    @Test
    fun `liquids boxes and pairs format and convert cleanly`() {
        assertEquals("250 ml", MedicalSupplyPolicy.formatQtyWithUnit(250.0, "ml"))
        assertEquals("1 unidad", MedicalSupplyPolicy.formatQtyWithUnit(1.0, "unidad"))
        assertEquals("50 unidades", MedicalSupplyPolicy.formatQtyWithUnit(50.0, "unidad"))
        assertEquals("1 par", MedicalSupplyPolicy.formatQtyWithUnit(1.0, "par"))
        assertEquals("12 pares", MedicalSupplyPolicy.formatQtyWithUnit(12.0, "par"))

        // 2 frascos de 250 ml -> 500 ml
        assertEquals(500.0, MedicalSupplyPolicy.computeRestockedQuantity(2.0, true, 250.0), 0.0001)
        // 35 ml directos
        assertEquals(35.0, MedicalSupplyPolicy.computeRestockedQuantity(35.0, false, 250.0), 0.0001)
        // 245 ml con 5 ml por uso -> 49 usos
        assertEquals(49, MedicalSupplyPolicy.estimateUsesRemaining(245.0, 5.0))
        assertEquals(0, MedicalSupplyPolicy.estimateUsesRemaining(4.0, 5.0))
    }

    @Test
    fun `validation prevents negative stock and invalid use quantities`() {
        val valid = MedicalSupplyPolicy.validateSupplyDraft(
            nombre = "Alcohol 70 %",
            descripcion = "Antiséptico",
            category = SupplyCategory.ANTISEPTICO,
            purchaseUnit = "frasco",
            inventoryUnit = "ml",
            unitsPerPurchase = 250.0,
            stockActual = 250.0,
            stockMinimo = 50.0,
            quantityPerUse = 5.0,
            expiryDateIso = "2027-06-30",
            lotNumber = "L-10",
            storageLocation = "Botiquín",
            isCreate = true
        )
        assertNull(valid)

        assertNotNull(
            MedicalSupplyPolicy.validateSupplyDraft(
                nombre = "Gasas", descripcion = "", category = SupplyCategory.CURACION,
                purchaseUnit = "paquete", inventoryUnit = "unidad", unitsPerPurchase = 10.0,
                stockActual = -1.0, stockMinimo = 5.0, quantityPerUse = 1.0,
                expiryDateIso = "", lotNumber = "", storageLocation = "", isCreate = true
            )
        )
        assertNotNull(
            MedicalSupplyPolicy.validateSupplyDraft(
                nombre = "Gasas", descripcion = "", category = SupplyCategory.CURACION,
                purchaseUnit = "paquete", inventoryUnit = "unidad", unitsPerPurchase = 10.0,
                stockActual = 10.0, stockMinimo = 5.0, quantityPerUse = 0.0,
                expiryDateIso = "", lotNumber = "", storageLocation = "", isCreate = true
            )
        )
        assertNotNull(MedicalSupplyPolicy.validateUseQuantity(3.0, 5.0, "ml"))
        assertNotNull(MedicalSupplyPolicy.validateUseQuantity(0.0, 1.0, "unidad"))
        assertNull(MedicalSupplyPolicy.validateUseQuantity(3.0, 3.0, "ml"))
    }

    @Test
    fun `expiry and stock status classify correctly`() {
        val today = LocalDate.of(2026, 12, 23)
        assertEquals(SupplyExpiryStatus.EXPIRED, MedicalSupplyPolicy.expiryStatus("2026-12-22", 30, today))
        assertEquals(SupplyExpiryStatus.EXPIRING_SOON, MedicalSupplyPolicy.expiryStatus("2027-01-10", 30, today))
        assertEquals(SupplyExpiryStatus.VALID, MedicalSupplyPolicy.expiryStatus("2027-06-01", 30, today))
        assertEquals(SupplyExpiryStatus.NONE, MedicalSupplyPolicy.expiryStatus("", 30, today))

        assertEquals(SupplyStockStatus.OUT_OF_STOCK, MedicalSupplyPolicy.stockStatus(MedicalSupply(stockActual = 0.0, stockMinimo = 5.0)))
        assertEquals(SupplyStockStatus.LOW_STOCK, MedicalSupplyPolicy.stockStatus(MedicalSupply(stockActual = 5.0, stockMinimo = 5.0)))
        assertEquals(SupplyStockStatus.SUFFICIENT, MedicalSupplyPolicy.stockStatus(MedicalSupply(stockActual = 6.0, stockMinimo = 5.0)))
    }

    @Test
    fun `undo adds original deducted quantity to current stock and enforces role and 24h rules`() {
        val now = 1_766_500_000_000L
        // Escenario: inicio 20 -> A usa 3 (17) -> B usa 5 (12) -> A deshace su uso de 3 -> 12 + 3 = 15 (NO 20)
        assertEquals(15.0, MedicalSupplyPolicy.computeUndoneStock(currentStock = 12.0, originalQuantityUsed = 3.0), 0.0001)
        assertEquals("undo_mov1", MedicalSupplyPolicy.buildUndoMovementId("mov1"))

        val mov = StockMovement(
            movementId = "mov1",
            familyId = "famA",
            supplyId = "sup1",
            itemType = MedicalSupplyPolicy.ITEM_TYPE_SUPPLY,
            accion = MedicalSupplyPolicy.ACTION_USE_SUPPLY,
            tipoMovimiento = "SALIDA",
            cantidadModificada = 3.0,
            stockBefore = 20.0,
            stockAfter = 17.0,
            userId = "userA",
            timestampMillis = now - 60_000L
        )
        assertTrue(
            MedicalSupplyPolicy.canUndoSupplyMovement(
                mov, "userA", isAdminInFamily = false, isSuspended = false,
                hasStockWritePermission = true, nowMillis = now
            )
        )
        assertTrue(
            MedicalSupplyPolicy.canUndoSupplyMovement(
                mov, "adminA", isAdminInFamily = true, isSuspended = false,
                hasStockWritePermission = false, nowMillis = now
            )
        )
        assertFalse(
            MedicalSupplyPolicy.canUndoSupplyMovement(
                mov, "userA", isAdminInFamily = false, isSuspended = false,
                hasStockWritePermission = false, nowMillis = now
            )
        )
        assertFalse(
            MedicalSupplyPolicy.canUndoSupplyMovement(
                mov, "userB", isAdminInFamily = false, isSuspended = false,
                hasStockWritePermission = true, nowMillis = now
            )
        )
        assertFalse(
            MedicalSupplyPolicy.canUndoSupplyMovement(
                mov, "userA", isAdminInFamily = false, isSuspended = true,
                hasStockWritePermission = true, nowMillis = now
            )
        )
        assertFalse(
            MedicalSupplyPolicy.canUndoSupplyMovement(
                mov.copy(undone = true), "userA", isAdminInFamily = true, isSuspended = false,
                hasStockWritePermission = true, nowMillis = now
            )
        )
        assertFalse(
            MedicalSupplyPolicy.canUndoSupplyMovement(
                mov.copy(timestampMillis = now - MedicalSupplyPolicy.SUPPLY_UNDO_WINDOW_MILLIS - 1L),
                "userA", isAdminInFamily = true, isSuspended = false,
                hasStockWritePermission = true, nowMillis = now
            )
        )

        val personalMov = mov.copy(familyId = "")
        assertTrue(MedicalSupplyPolicy.canUndoSupplyMovement(personalMov, "userA", isAdminInFamily = false, isSuspended = false, nowMillis = now))
        assertFalse(MedicalSupplyPolicy.canUndoSupplyMovement(personalMov, "adminA", isAdminInFamily = true, isSuspended = false, nowMillis = now))
    }

    @Test
    fun `evaluateUndoAvailability matches firestore rules for readonly live role changes ownership suspension and offline`() {
        val now = 1_766_500_000_000L
        val family = Family(familyId = "fam1", name = "Familia", createdBy = "creator1", ownerId = "owner1")
        val movByUserA = StockMovement(
            movementId = "mov_a",
            familyId = "fam1",
            supplyId = "sup1",
            itemType = MedicalSupplyPolicy.ITEM_TYPE_SUPPLY,
            accion = MedicalSupplyPolicy.ACTION_USE_SUPPLY,
            tipoMovimiento = "SALIDA",
            cantidadModificada = 1.0,
            userId = "userA",
            timestampMillis = now - 30_000L
        )

        // 1. Cuidador con permisos de stock: habilitado online, deshabilitado offline con motivo claro
        val caregiver = FamilyMember(uid = "userA", role = "cuidador", permissions = FamilyPermissions.operational())
        val caregiverAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(family, caregiver, "userA", nowMillis = now)
        val okOnline = MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "userA", caregiverAccess, isOnline = true, nowMillis = now)
        assertTrue(okOnline.showControl)
        assertTrue(okOnline.enabled)
        assertNull(okOnline.reason)

        val blockedOffline = MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "userA", caregiverAccess, isOnline = false, nowMillis = now)
        assertTrue(blockedOffline.showControl)
        assertFalse(blockedOffline.enabled)
        assertEquals("Sin conexión", blockedOffline.shortReason)

        // 2. Cambio en vivo a readonly: muestra «Deshacer uso» deshabilitado con «Solo lectura»
        val demotedReadonly = FamilyMember(uid = "userA", role = "readonly", permissions = FamilyPermissions.readOnly())
        val readonlyAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(family, demotedReadonly, "userA", nowMillis = now)
        val blockedReadonly = MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "userA", readonlyAccess, isOnline = true, nowMillis = now)
        assertTrue(blockedReadonly.showControl)
        assertFalse(blockedReadonly.enabled)
        assertEquals("Solo lectura", blockedReadonly.shortReason)

        // 2b. Readonly + sin conexión: prioriza el bloqueo de permisos
        val readonlyOffline = MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "userA", readonlyAccess, isOnline = false, nowMillis = now)
        assertFalse(readonlyOffline.enabled)
        assertEquals("Solo lectura", readonlyOffline.shortReason)

        // 3. Mapa parcial de permisos legacy: sin clave stockDecrease cae al fallback staff de supPerm
        val partialCaregiverAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(
            family = family,
            member = FamilyMember(uid = "userA", role = "cuidador"),
            uid = "userA",
            rawPermissionsMap = mapOf("stockView" to true),
            nowMillis = now
        )
        assertTrue(partialCaregiverAccess.hasStockWritePermission)
        assertTrue(MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "userA", partialCaregiverAccess, isOnline = true, nowMillis = now).enabled)

        // 4. Cuidador con los 5 permisos de escritura explícitamente en false: bloqueado
        val explicitNoWriteMap = mapOf(
            "stockDecrease" to false,
            "stockRegisterOut" to false,
            "stockIncrease" to false,
            "stockRegisterIn" to false,
            "stockAdjustQuantities" to false
        )
        val noWriteAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(
            family = family,
            member = FamilyMember(uid = "userA", role = "cuidador"),
            uid = "userA",
            rawPermissionsMap = explicitNoWriteMap,
            nowMillis = now
        )
        assertFalse(noWriteAccess.hasStockWritePermission)
        assertFalse(MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "userA", noWriteAccess, isOnline = true, nowMillis = now).enabled)

        // 5. Otro integrante cuidador no puede deshacer uso ajeno; admin designado sí (si no está suspendido)
        val otherCaregiver = FamilyMember(uid = "userB", role = "cuidador", permissions = FamilyPermissions.operational())
        val otherAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(family, otherCaregiver, "userB", nowMillis = now)
        val otherState = MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "userB", otherAccess, isOnline = true, nowMillis = now)
        assertTrue(otherState.showControl)
        assertFalse(otherState.enabled)
        assertEquals("Sin permiso", otherState.shortReason)

        val adminMember = FamilyMember(uid = "adminB", role = "admin", permissions = FamilyPermissions.readOnly())
        val adminAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(family, adminMember, "adminB", nowMillis = now)
        assertTrue(MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "adminB", adminAccess, isOnline = true, nowMillis = now).enabled)

        // 6. Suspensión activa bloquea; suspensión expirada rehabilita (igual que supNotSusp)
        val suspActive = adminMember.copy(permissionsSuspended = true, suspendedUntil = now + 60_000L)
        val suspActiveAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(family, suspActive, "adminB", nowMillis = now)
        val suspState = MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "adminB", suspActiveAccess, isOnline = true, nowMillis = now)
        assertFalse(suspState.enabled)
        assertEquals("Permisos suspendidos", suspState.shortReason)

        val suspExpired = adminMember.copy(permissionsSuspended = true, suspendedUntil = now - 1L)
        val suspExpiredAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(family, suspExpired, "adminB", nowMillis = now)
        assertTrue(MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "adminB", suspExpiredAccess, isOnline = true, nowMillis = now).enabled)

        // 7. Ex-creador que transfirió ownerId y quedó en readonly NO tiene privilegio de propietario
        val formerCreator = FamilyMember(uid = "creator1", role = "readonly", permissions = FamilyPermissions.readOnly())
        val formerCreatorAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(family, formerCreator, "creator1", nowMillis = now)
        assertFalse(formerCreatorAccess.isOwner)
        assertFalse(
            MedicalSupplyPolicy.evaluateUndoAvailability(
                movByUserA.copy(userId = "creator1"), "creator1", formerCreatorAccess, isOnline = true, nowMillis = now
            ).enabled
        )

        // 8. Propietario actual siempre puede (si familia activa), incluso si su doc de miembro fuera readonly
        val ownerMember = FamilyMember(uid = "owner1", role = "readonly", permissions = FamilyPermissions.readOnly())
        val ownerAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(family, ownerMember, "owner1", nowMillis = now)
        assertTrue(ownerAccess.isOwner)
        assertTrue(MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "owner1", ownerAccess, isOnline = true, nowMillis = now).enabled)

        // 9. Familia eliminada bloquea incluso al propietario; ex-miembro bloqueado
        val deletedAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(family.copy(deleted = true), ownerMember, "owner1", nowMillis = now)
        assertEquals(
            "Familia eliminada",
            MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "owner1", deletedAccess, isOnline = true, nowMillis = now).shortReason
        )
        val removedAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(family, null, "userA", nowMillis = now)
        assertEquals(
            "Sin acceso",
            MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "userA", removedAccess, isOnline = true, nowMillis = now).shortReason
        )

        // 10. Permisos aún sin cargar: fail-closed
        val loadingState = MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA, "userA", null, isOnline = true, nowMillis = now)
        assertTrue(loadingState.showControl)
        assertFalse(loadingState.enabled)
        assertEquals("Verificando...", loadingState.shortReason)

        // 11. Límite estricto de 24 h: 24h - 1ms permitido; exactamente 24h y >24h expirados con mensaje exacto
        val almostExpiredMov = movByUserA.copy(timestampMillis = now - MedicalSupplyPolicy.SUPPLY_UNDO_WINDOW_MILLIS + 1L)
        assertTrue(MedicalSupplyPolicy.evaluateUndoAvailability(almostExpiredMov, "owner1", ownerAccess, true, now).enabled)
        assertFalse(MedicalSupplyPolicy.isUndoWindowExpired(almostExpiredMov, now))

        val exactLimitMov = movByUserA.copy(timestampMillis = now - MedicalSupplyPolicy.SUPPLY_UNDO_WINDOW_MILLIS)
        assertTrue(MedicalSupplyPolicy.isUndoWindowExpired(exactLimitMov, now))
        val exactLimitCard = MedicalSupplyPolicy.evaluateUndoAvailability(exactLimitMov, "owner1", ownerAccess, true, now, includeExpiredAsDisabled = true)
        assertTrue(exactLimitCard.showControl)
        assertFalse(exactLimitCard.enabled)
        assertEquals("Plazo expirado", exactLimitCard.shortReason)
        assertEquals(MedicalSupplyPolicy.UNDO_EXPIRED_MESSAGE, exactLimitCard.reason)

        val expiredMov = movByUserA.copy(timestampMillis = now - MedicalSupplyPolicy.SUPPLY_UNDO_WINDOW_MILLIS - 1L)
        assertFalse(MedicalSupplyPolicy.evaluateUndoAvailability(expiredMov, "owner1", ownerAccess, true, now, includeExpiredAsDisabled = false).showControl)
        val expiredDetail = MedicalSupplyPolicy.evaluateUndoAvailability(expiredMov, "owner1", ownerAccess, true, now, includeExpiredAsDisabled = true)
        assertTrue(expiredDetail.showControl)
        assertFalse(expiredDetail.enabled)
        assertEquals("Plazo expirado", expiredDetail.shortReason)
        assertEquals(MedicalSupplyPolicy.UNDO_EXPIRED_MESSAGE, expiredDetail.reason)

        // 12. Ya deshecho: no muestra botón de deshacer
        val undoneState = MedicalSupplyPolicy.evaluateUndoAvailability(movByUserA.copy(undone = true), "owner1", ownerAccess, true, now)
        assertFalse(undoneState.showControl)
        assertEquals("Deshecho", undoneState.shortReason)
    }

    @Test
    fun `executeUseWithUndoPrompt releases use busy flag before snackbar and calls shared undo action`() = runBlocking {
        var useBusy = false
        var busyDuringPrompt: Boolean? = null
        var undoCalledWith: String? = null
        val events = mutableListOf<String>()

        MedicalSupplyPolicy.executeUseWithUndoPrompt(
            setUseBusy = {
                useBusy = it
                events += "busy=$it"
            },
            useAction = {
                events += "use:start"
                assertTrue(useBusy)
                Result.success("mov_snack_1")
            },
            onUseSuccessBeforePrompt = {
                events += "refresh"
            },
            showPromptAndAwaitUndo = {
                busyDuringPrompt = useBusy
                events += "snackbar:action"
                true
            },
            onUseFailure = {
                error("no debería fallar")
            },
            undoAction = { movId ->
                assertFalse("Undo no debe ser bloqueado por el flag de uso", useBusy)
                undoCalledWith = movId
                events += "undo:$movId"
            }
        )

        assertFalse(useBusy)
        assertEquals(false, busyDuringPrompt)
        assertEquals("mov_snack_1", undoCalledWith)
        assertEquals(
            listOf("busy=true", "use:start", "busy=false", "refresh", "snackbar:action", "undo:mov_snack_1"),
            events
        )

        // Si el uso falla, propaga el error real sin mostrar aviso de Deshacer
        var capturedError: String? = null
        var promptShown = false
        MedicalSupplyPolicy.executeUseWithUndoPrompt<String>(
            setUseBusy = { useBusy = it },
            useAction = { Result.failure(IllegalStateException("Error real de Firestore")) },
            onUseSuccessBeforePrompt = { error("no debe ejecutarse") },
            showPromptAndAwaitUndo = {
                promptShown = true
                true
            },
            onUseFailure = { err -> capturedError = err.message },
            undoAction = { error("no debe deshacer") }
        )
        assertFalse(useBusy)
        assertFalse(promptShown)
        assertEquals("Error real de Firestore", capturedError)
    }

    @Test
    fun `filter and sort prioritizes expired and out of stock items`() {
        val today = LocalDate.of(2026, 12, 23)
        val ok = MedicalSupply(supplyId = "1", nombre = "Vendas", stockActual = 10.0, stockMinimo = 2.0, category = SupplyCategory.CURACION.name)
        val out = MedicalSupply(supplyId = "2", nombre = "Guantes", stockActual = 0.0, stockMinimo = 5.0, category = SupplyCategory.PROTECCION.name)
        val exp = MedicalSupply(supplyId = "3", nombre = "Alcohol", stockActual = 100.0, stockMinimo = 20.0, expiryDate = "2026-12-01", category = SupplyCategory.ANTISEPTICO.name)
        val sorted = MedicalSupplyPolicy.filterAndSortSupplies(listOf(ok, out, exp), query = "", today = today)
        assertEquals(listOf("3", "2", "1"), sorted.map { it.supplyId })
        assertEquals(listOf("2"), MedicalSupplyPolicy.filterAndSortSupplies(listOf(ok, out, exp), query = "guant", today = today).map { it.supplyId })
    }

    @Test
    fun `retryOnPermissionDenied retries up to twice, avoids duplicates, and preserves real error`() = runBlocking {
        // 1. Transitorio: falla 2 veces con PERMISSION_DENIED y logra en el intento 3 reutilizando el mismo movId
        var attempts = 0
        var serverChecks = 0
        val fixedMovId = "mov_fixed_123"
        val usedIds = mutableListOf<String>()
        val okResult = MedicalSupplyRepository.retryOnPermissionDenied(
            maxRetries = 2,
            isRetryable = { it is SecurityException },
            delayFn = {},
            onBeforeRetry = {
                serverChecks += 1
                null
            }
        ) {
            attempts += 1
            usedIds += fixedMovId
            if (attempts < 3) throw SecurityException("PERMISSION_DENIED: race")
            "committed:$fixedMovId"
        }
        assertEquals("committed:mov_fixed_123", okResult)
        assertEquals(3, attempts)
        assertEquals(2, serverChecks)
        assertEquals(listOf(fixedMovId, fixedMovId, fixedMovId), usedIds)

        // 2. Ya confirmado en servidor: relectura lo detecta y NO repite la transacción
        var dupAttempts = 0
        val dedupResult = MedicalSupplyRepository.retryOnPermissionDenied(
            maxRetries = 2,
            isRetryable = { it is SecurityException },
            delayFn = {},
            onBeforeRetry = { "already_committed:$fixedMovId" }
        ) {
            dupAttempts += 1
            throw SecurityException("PERMISSION_DENIED: stale response")
        }
        assertEquals("already_committed:mov_fixed_123", dedupResult)
        assertEquals(1, dupAttempts)

        // 3. Persistente: agota 1 intento + 2 reintentos y propaga el error real
        var failAttempts = 0
        val realMsg = "PERMISSION_DENIED: Missing or insufficient permissions."
        val caught = runCatching {
            MedicalSupplyRepository.retryOnPermissionDenied(
                maxRetries = 2,
                isRetryable = { it is SecurityException },
                delayFn = {},
                onBeforeRetry = { null }
            ) {
                failAttempts += 1
                throw SecurityException(realMsg)
            }
        }.exceptionOrNull()
        assertEquals(3, failAttempts)
        assertNotNull(caught)
        assertEquals(realMsg, caught?.message)

        // 4. Error no reintentable (p. ej. stock insuficiente): falla de inmediato sin reintentos
        var nonRetryAttempts = 0
        val bizErr = runCatching {
            MedicalSupplyRepository.retryOnPermissionDenied(
                maxRetries = 2,
                isRetryable = { it is SecurityException },
                delayFn = {},
                onBeforeRetry = { error("no debe releer") }
            ) {
                nonRetryAttempts += 1
                throw IllegalStateException("Stock insuficiente.")
            }
        }.exceptionOrNull()
        assertEquals(1, nonRetryAttempts)
        assertEquals("Stock insuficiente.", bizErr?.message)
    }
}
