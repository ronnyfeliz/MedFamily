package com.feliz.medfamilia.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.MedicalSupply
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.SupplyLiveFamilyState
import com.feliz.medfamilia.data.model.SupplyRestockOutcome
import com.feliz.medfamilia.data.model.SupplyUndoOutcome
import com.feliz.medfamilia.data.model.SupplyUseOutcome
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.FamilyPermissionsPolicy
import com.feliz.medfamilia.util.MedicalSupplyPolicy
import com.feliz.medfamilia.util.UserDisplayNameResolver
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Repositorio para insumos médicos (Fase 1 / MVP).
 * Todas las variaciones de stockActual ocurren dentro de runTransaction junto con
 * su movimiento en stock_movements (con validación estricta de servidor en firestore.rules).
 * No modifica el flujo existente de stock de medicamentos.
 */
class MedicalSupplyRepository(
    private val mainRepo: FirebaseRepository = FirebaseRepository()
) {
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private fun suppliesCol() = db.collection("medical_supplies")
    private fun movementsCol() = db.collection("stock_movements")

    companion object {
        private const val TAG = "MedicalSupplyRepo"

        fun hasActiveNetwork(context: Context): Boolean {
            return runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val net = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(net) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && (
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                    )
            }.getOrDefault(false)
        }

        const val MAX_PERMISSION_DENIED_RETRIES = 2

        fun isPermissionDeniedError(error: Throwable): Boolean =
            error is FirebaseFirestoreException &&
                error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED

        internal suspend fun <T> retryOnPermissionDenied(
            maxRetries: Int = MAX_PERMISSION_DENIED_RETRIES,
            backoffBaseMs: Long = 120L,
            isRetryable: (Throwable) -> Boolean = ::isPermissionDeniedError,
            onBeforeRetry: suspend (attempt: Int) -> T? = { null },
            delayFn: suspend (Long) -> Unit = { delay(it) },
            block: suspend () -> T
        ): T {
            var attempt = 0
            while (true) {
                try {
                    return block()
                } catch (e: Exception) {
                    if (!isRetryable(e) || attempt >= maxRetries) {
                        throw e
                    }
                    attempt += 1
                    delayFn(backoffBaseMs * attempt)
                    val alreadyCommitted = onBeforeRetry(attempt)
                    if (alreadyCommitted != null) {
                        return alreadyCommitted
                    }
                }
            }
        }

        fun mapFirestoreError(error: Throwable, fallback: String): String {
            val code = (error as? FirebaseFirestoreException)?.code
            return when (code) {
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                    "Sin conexión a internet. Conéctate para completar esta acción de forma segura."
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> {
                    val detail = error.message?.trim()?.takeIf { it.isNotBlank() }
                    if (detail != null) {
                        "No tienes permisos en Firestore para $fallback. ($detail)"
                    } else {
                        "No tienes permisos en Firestore para $fallback."
                    }
                }
                FirebaseFirestoreException.Code.ABORTED ->
                    "Otro integrante actualizó este insumo al mismo tiempo. Intenta de nuevo."
                FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                    "Tu sesión expiró. Inicia sesión nuevamente."
                else -> error.message?.takeIf { it.isNotBlank() } ?: "No se pudo $fallback."
            }
        }
    }

    suspend fun getSupplies(familyIds: List<String>): Result<List<MedicalSupply>> {
        val uid = mainRepo.getCurrentUserId()
            ?: return Result.failure(IllegalStateException("Usuario no autenticado."))
        return try {
            val distinctFamIds = familyIds.filter { it.isNotBlank() }.distinct()
            val perms = runCatching { mainRepo.getAllMyFamilyPermissions() }.getOrDefault(emptyMap())
            val readableFamIds = distinctFamIds.filter { fid ->
                val ctx = perms[fid] ?: return@filter false
                ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.stockView)
            }
            val allDocs = coroutineScope {
                val personalDeferred = async {
                    suppliesCol()
                        .whereEqualTo("familyId", "")
                        .whereEqualTo("userId", uid)
                        .get()
                        .await()
                        .documents
                }
                val familyDeferreds = readableFamIds.map { fid ->
                    async {
                        runCatching {
                            suppliesCol()
                                .whereEqualTo("familyId", fid)
                                .get()
                                .await()
                                .documents
                        }.onFailure { err ->
                            Log.w(TAG, "Error loading supplies for family=$fid: ${err.message}")
                        }.getOrDefault(emptyList())
                    }
                }
                val personal = personalDeferred.await()
                val familyDocs = familyDeferreds.awaitAll().flatten()
                personal + familyDocs
            }
            val supplies = allDocs
                .mapNotNull { doc ->
                    doc.toObject(MedicalSupply::class.java)?.copy(supplyId = doc.id)
                }
                .distinctBy { it.supplyId }
                .filter { !it.archived && it.deletedAt == null }
            Result.success(supplies)
        } catch (e: Exception) {
            Log.e(TAG, "getSupplies failed", e)
            Result.failure(IllegalStateException(mapFirestoreError(e, "cargar los insumos"), e))
        }
    }

    suspend fun createSupply(draft: MedicalSupply): Result<MedicalSupply> {
        val uid = mainRepo.getCurrentUserId()
            ?: return Result.failure(IllegalStateException("Usuario no autenticado."))
        val category = MedicalSupplyPolicy.parseCategory(draft.category)
        val initialStock = MedicalSupplyPolicy.round2(draft.stockActual)
        val minStock = MedicalSupplyPolicy.round2(draft.stockMinimo)
        val perUse = MedicalSupplyPolicy.round2(draft.quantityPerUse)
        val conversion = MedicalSupplyPolicy.round2(draft.unitsPerPurchase)

        MedicalSupplyPolicy.validateSupplyDraft(
            nombre = draft.nombre,
            descripcion = draft.descripcion,
            category = category,
            purchaseUnit = draft.purchaseUnit,
            inventoryUnit = draft.inventoryUnit,
            unitsPerPurchase = conversion,
            stockActual = initialStock,
            stockMinimo = minStock,
            quantityPerUse = perUse,
            expiryDateIso = draft.expiryDate,
            lotNumber = draft.lotNumber,
            storageLocation = draft.storageLocation,
            isCreate = true
        )?.let { return Result.failure(IllegalArgumentException(it)) }

        val userName = resolveActorName(uid)
        val now = System.currentTimeMillis()
        val supplyRef = suppliesCol().document()
        val supplyId = supplyRef.id
        val initMovId = if (initialStock > 0.0) UUID.randomUUID().toString() else ""

        val toSave = draft.copy(
            supplyId = supplyId,
            familyId = draft.familyId.trim(),
            userId = uid,
            nombre = draft.nombre.trim(),
            descripcion = draft.descripcion.trim(),
            category = category.name,
            purchaseUnit = draft.purchaseUnit.trim(),
            inventoryUnit = draft.inventoryUnit.trim(),
            unitsPerPurchase = conversion,
            stockActual = initialStock,
            stockMinimo = minStock,
            quantityPerUse = perUse,
            useLabel = draft.useLabel.trim().ifBlank { "uso" },
            expiryDate = draft.expiryDate.trim(),
            lotNumber = draft.lotNumber.trim(),
            storageLocation = draft.storageLocation.trim(),
            lastMovementId = initMovId,
            archived = false,
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            deletedBy = ""
        )

        return try {
            db.runTransaction { tx ->
                tx.set(supplyRef, toSave)
                if (initialStock > 0.0) {
                    val mov = StockMovement(
                        movementId = initMovId,
                        familyId = toSave.familyId,
                        treatmentId = "",
                        medicationId = "",
                        medicationName = toSave.nombre,
                        fecha = DateTimeUtils.getTodayString(),
                        hora = DateTimeUtils.getCurrentTimeString(),
                        accion = MedicalSupplyPolicy.ACTION_INITIAL_STOCK,
                        cantidadModificada = initialStock,
                        usuarioResponsable = userName,
                        estadoAnterior = MedicalSupplyPolicy.formatQtyWithUnit(0.0, toSave.inventoryUnit),
                        estadoNuevo = MedicalSupplyPolicy.formatQtyWithUnit(initialStock, toSave.inventoryUnit),
                        logId = "",
                        userId = uid,
                        tipoMovimiento = "ENTRADA",
                        observaciones = "Alta inicial de insumo en inventario.",
                        timestampMillis = now,
                        itemType = MedicalSupplyPolicy.ITEM_TYPE_SUPPLY,
                        supplyId = supplyId,
                        unit = toSave.inventoryUnit,
                        stockBefore = 0.0,
                        stockAfter = initialStock,
                        undone = false,
                        undoneAt = 0L,
                        undoneByUid = "",
                        undoneByName = "",
                        revertsMovementId = "",
                        createdAtServer = null
                    )
                    tx.set(movementsCol().document(initMovId), mov)
                }
            }.await()

            runCatching {
                mainRepo.saveAuditLog(
                    action = "create_supply",
                    entityType = "stock",
                    entityId = supplyId,
                    entityName = toSave.nombre,
                    familyId = toSave.familyId,
                    afterState = "stock=${toSave.stockActual} ${toSave.inventoryUnit}",
                    details = "Creó insumo médico ${toSave.nombre}."
                )
            }
            Result.success(toSave)
        } catch (e: Exception) {
            Log.e(TAG, "createSupply failed", e)
            Result.failure(IllegalStateException(mapFirestoreError(e, "crear el insumo"), e))
        }
    }

    suspend fun updateSupplyMetadata(draft: MedicalSupply): Result<MedicalSupply> {
        val uid = mainRepo.getCurrentUserId()
            ?: return Result.failure(IllegalStateException("Usuario no autenticado."))
        val category = MedicalSupplyPolicy.parseCategory(draft.category)
        val minStock = MedicalSupplyPolicy.round2(draft.stockMinimo)
        val perUse = MedicalSupplyPolicy.round2(draft.quantityPerUse)
        val conversion = MedicalSupplyPolicy.round2(draft.unitsPerPurchase)

        MedicalSupplyPolicy.validateSupplyDraft(
            nombre = draft.nombre,
            descripcion = draft.descripcion,
            category = category,
            purchaseUnit = draft.purchaseUnit,
            inventoryUnit = draft.inventoryUnit,
            unitsPerPurchase = conversion,
            stockActual = draft.stockActual,
            stockMinimo = minStock,
            quantityPerUse = perUse,
            expiryDateIso = draft.expiryDate,
            lotNumber = draft.lotNumber,
            storageLocation = draft.storageLocation,
            isCreate = false
        )?.let { return Result.failure(IllegalArgumentException(it)) }

        val supplyRef = suppliesCol().document(draft.supplyId)
        val now = System.currentTimeMillis()
        return try {
            val updated = db.runTransaction { tx ->
                val snap = tx.get(supplyRef)
                val current = snap.toObject(MedicalSupply::class.java)?.copy(supplyId = snap.id)
                    ?: throw IllegalStateException("El insumo no existe.")
                val updates = mapOf(
                    "nombre" to draft.nombre.trim(),
                    "descripcion" to draft.descripcion.trim(),
                    "category" to category.name,
                    "purchaseUnit" to draft.purchaseUnit.trim(),
                    "inventoryUnit" to draft.inventoryUnit.trim(),
                    "unitsPerPurchase" to conversion,
                    "stockMinimo" to minStock,
                    "quantityPerUse" to perUse,
                    "useLabel" to draft.useLabel.trim().ifBlank { "uso" },
                    "expiryDate" to draft.expiryDate.trim(),
                    "lotNumber" to draft.lotNumber.trim(),
                    "expiryAlertDaysBefore" to draft.expiryAlertDaysBefore.coerceIn(0, 365),
                    "storageLocation" to draft.storageLocation.trim(),
                    "updatedAt" to now
                )
                tx.update(supplyRef, updates)
                current.copy(
                    nombre = draft.nombre.trim(),
                    descripcion = draft.descripcion.trim(),
                    category = category.name,
                    purchaseUnit = draft.purchaseUnit.trim(),
                    inventoryUnit = draft.inventoryUnit.trim(),
                    unitsPerPurchase = conversion,
                    stockMinimo = minStock,
                    quantityPerUse = perUse,
                    useLabel = draft.useLabel.trim().ifBlank { "uso" },
                    expiryDate = draft.expiryDate.trim(),
                    lotNumber = draft.lotNumber.trim(),
                    expiryAlertDaysBefore = draft.expiryAlertDaysBefore.coerceIn(0, 365),
                    storageLocation = draft.storageLocation.trim(),
                    updatedAt = now
                )
            }.await()

            runCatching {
                mainRepo.saveAuditLog(
                    action = "update_supply",
                    entityType = "stock",
                    entityId = updated.supplyId,
                    entityName = updated.nombre,
                    familyId = updated.familyId,
                    details = "Actualizó ficha del insumo ${updated.nombre} (usuario=$uid)."
                )
            }
            Result.success(updated)
        } catch (e: Exception) {
            Log.e(TAG, "updateSupplyMetadata failed", e)
            Result.failure(IllegalStateException(mapFirestoreError(e, "actualizar el insumo"), e))
        }
    }

    suspend fun archiveSupply(supplyId: String): Result<Unit> {
        val uid = mainRepo.getCurrentUserId()
            ?: return Result.failure(IllegalStateException("Usuario no autenticado."))
        val now = System.currentTimeMillis()
        val ref = suppliesCol().document(supplyId)
        return try {
            val archived = db.runTransaction { tx ->
                val snap = tx.get(ref)
                val current = snap.toObject(MedicalSupply::class.java)?.copy(supplyId = snap.id)
                    ?: throw IllegalStateException("El insumo no existe.")
                tx.update(
                    ref,
                    mapOf(
                        "archived" to true,
                        "deletedAt" to now,
                        "deletedBy" to uid,
                        "updatedAt" to now
                    )
                )
                current
            }.await()
            runCatching {
                mainRepo.saveAuditLog(
                    action = "archive_supply",
                    entityType = "stock",
                    entityId = supplyId,
                    entityName = archived.nombre,
                    familyId = archived.familyId,
                    details = "Archivó el insumo ${archived.nombre} conservando su historial."
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "archiveSupply failed", e)
            Result.failure(IllegalStateException(mapFirestoreError(e, "eliminar el insumo"), e))
        }
    }

    suspend fun useSupply(
        context: Context?,
        supplyId: String,
        requestedQuantity: Double,
        note: String = ""
    ): Result<SupplyUseOutcome> {
        if (context != null && !hasActiveNetwork(context)) {
            return Result.failure(
                IllegalStateException("Sin conexión a internet. Conéctate para registrar el uso del insumo.")
            )
        }
        val uid = mainRepo.getCurrentUserId()
            ?: return Result.failure(IllegalStateException("Usuario no autenticado."))
        val qty = MedicalSupplyPolicy.round2(requestedQuantity)
        if (!qty.isFinite() || qty <= 0.0) {
            return Result.failure(IllegalArgumentException("La cantidad a usar debe ser mayor que 0."))
        }
        val userName = resolveActorName(uid)
        val supplyRef = suppliesCol().document(supplyId)
        val movId = UUID.randomUUID().toString()
        val movRef = movementsCol().document(movId)

        return try {
            val outcome = retryOnPermissionDenied(
                onBeforeRetry = { attempt ->
                    val serverSupply = runCatching {
                        supplyRef.get(Source.SERVER).await()
                            .toObject(MedicalSupply::class.java)?.copy(supplyId = supplyId)
                    }.getOrNull()
                    if (serverSupply != null && (serverSupply.archived || serverSupply.deletedAt != null)) {
                        throw IllegalStateException("Este insumo fue archivado y no admite nuevos usos.")
                    }
                    if (serverSupply != null && serverSupply.lastMovementId == movId) {
                        val existingMov = runCatching {
                            movRef.get(Source.SERVER).await()
                                .toObject(StockMovement::class.java)?.copy(movementId = movId)
                        }.getOrNull()
                        if (existingMov != null) {
                            return@retryOnPermissionDenied SupplyUseOutcome(
                                supply = serverSupply,
                                movement = existingMov,
                                quantityUsed = MedicalSupplyPolicy.round2(existingMov.cantidadModificada)
                            )
                        }
                    }
                    if (attempt >= 2) {
                        val existingMov = runCatching {
                            movRef.get(Source.SERVER).await()
                                .toObject(StockMovement::class.java)?.copy(movementId = movId)
                        }.getOrNull()
                        if (existingMov != null && serverSupply != null) {
                            return@retryOnPermissionDenied SupplyUseOutcome(
                                supply = serverSupply,
                                movement = existingMov,
                                quantityUsed = MedicalSupplyPolicy.round2(existingMov.cantidadModificada)
                            )
                        }
                    }
                    if (serverSupply != null) {
                        MedicalSupplyPolicy.validateUseQuantity(
                            MedicalSupplyPolicy.round2(serverSupply.stockActual),
                            qty,
                            serverSupply.inventoryUnit
                        )?.let { throw IllegalStateException(it) }
                    }
                    null
                }
            ) {
                db.runTransaction { tx ->
                    val snap = tx.get(supplyRef)
                    val current = snap.toObject(MedicalSupply::class.java)?.copy(supplyId = snap.id)
                        ?: throw IllegalStateException("El insumo no existe.")
                    if (current.archived || current.deletedAt != null) {
                        throw IllegalStateException("Este insumo fue archivado y no admite nuevos usos.")
                    }
                    val prevStock = MedicalSupplyPolicy.round2(current.stockActual)
                    MedicalSupplyPolicy.validateUseQuantity(prevStock, qty, current.inventoryUnit)?.let {
                        throw IllegalStateException(it)
                    }
                    val newStock = MedicalSupplyPolicy.round2(prevStock - qty)
                    if (newStock < 0.0) {
                        throw IllegalStateException("Stock insuficiente: quedan ${MedicalSupplyPolicy.formatQtyWithUnit(prevStock, current.inventoryUnit)}.")
                    }

                    val now = System.currentTimeMillis()
                    val obs = note.trim().ifBlank {
                        "Uso de ${MedicalSupplyPolicy.formatQtyWithUnit(qty, current.inventoryUnit)} de ${current.nombre}."
                    }
                    val mov = StockMovement(
                        movementId = movId,
                        familyId = current.familyId,
                        treatmentId = "",
                        medicationId = "",
                        medicationName = current.nombre,
                        fecha = DateTimeUtils.getTodayString(),
                        hora = DateTimeUtils.getCurrentTimeString(),
                        accion = MedicalSupplyPolicy.ACTION_USE_SUPPLY,
                        cantidadModificada = qty,
                        usuarioResponsable = userName,
                        estadoAnterior = MedicalSupplyPolicy.formatQtyWithUnit(prevStock, current.inventoryUnit),
                        estadoNuevo = MedicalSupplyPolicy.formatQtyWithUnit(newStock, current.inventoryUnit),
                        logId = "",
                        userId = uid,
                        tipoMovimiento = "SALIDA",
                        observaciones = obs,
                        timestampMillis = now,
                        itemType = MedicalSupplyPolicy.ITEM_TYPE_SUPPLY,
                        supplyId = supplyId,
                        unit = current.inventoryUnit,
                        stockBefore = prevStock,
                        stockAfter = newStock,
                        undone = false,
                        undoneAt = 0L,
                        undoneByUid = "",
                        undoneByName = "",
                        revertsMovementId = "",
                        createdAtServer = null
                    )

                    tx.update(
                        supplyRef,
                        mapOf(
                            "stockActual" to newStock,
                            "lastMovementId" to movId,
                            "updatedAt" to now
                        )
                    )
                    tx.set(movRef, mov)
                    SupplyUseOutcome(
                        supply = current.copy(stockActual = newStock, lastMovementId = movId, updatedAt = now),
                        movement = mov,
                        quantityUsed = qty
                    )
                }.await()
            }
            Result.success(outcome)
        } catch (e: Exception) {
            Log.e(TAG, "useSupply failed", e)
            Result.failure(IllegalStateException(mapFirestoreError(e, "usar el insumo"), e))
        }
    }

    suspend fun restockSupply(
        context: Context?,
        supplyId: String,
        addedInventoryUnits: Double,
        note: String = ""
    ): Result<SupplyRestockOutcome> {
        if (context != null && !hasActiveNetwork(context)) {
            return Result.failure(
                IllegalStateException("Sin conexión a internet. Conéctate para reponer el insumo.")
            )
        }
        val uid = mainRepo.getCurrentUserId()
            ?: return Result.failure(IllegalStateException("Usuario no autenticado."))
        val qty = MedicalSupplyPolicy.round2(addedInventoryUnits)
        if (!qty.isFinite() || qty <= 0.0) {
            return Result.failure(IllegalArgumentException("La cantidad a agregar debe ser mayor que 0."))
        }
        val userName = resolveActorName(uid)
        val supplyRef = suppliesCol().document(supplyId)
        val movId = UUID.randomUUID().toString()
        val movRef = movementsCol().document(movId)

        return try {
            val outcome = retryOnPermissionDenied(
                onBeforeRetry = { attempt ->
                    val serverSupply = runCatching {
                        supplyRef.get(Source.SERVER).await()
                            .toObject(MedicalSupply::class.java)?.copy(supplyId = supplyId)
                    }.getOrNull()
                    if (serverSupply != null && (serverSupply.archived || serverSupply.deletedAt != null)) {
                        throw IllegalStateException("Este insumo fue archivado.")
                    }
                    if (serverSupply != null && serverSupply.lastMovementId == movId) {
                        val existingMov = runCatching {
                            movRef.get(Source.SERVER).await()
                                .toObject(StockMovement::class.java)?.copy(movementId = movId)
                        }.getOrNull()
                        if (existingMov != null) {
                            return@retryOnPermissionDenied SupplyRestockOutcome(
                                supply = serverSupply,
                                movement = existingMov,
                                quantityAdded = MedicalSupplyPolicy.round2(existingMov.cantidadModificada)
                            )
                        }
                    }
                    if (attempt >= 2) {
                        val existingMov = runCatching {
                            movRef.get(Source.SERVER).await()
                                .toObject(StockMovement::class.java)?.copy(movementId = movId)
                        }.getOrNull()
                        if (existingMov != null && serverSupply != null) {
                            return@retryOnPermissionDenied SupplyRestockOutcome(
                                supply = serverSupply,
                                movement = existingMov,
                                quantityAdded = MedicalSupplyPolicy.round2(existingMov.cantidadModificada)
                            )
                        }
                    }
                    null
                }
            ) {
                db.runTransaction { tx ->
                    val snap = tx.get(supplyRef)
                    val current = snap.toObject(MedicalSupply::class.java)?.copy(supplyId = snap.id)
                        ?: throw IllegalStateException("El insumo no existe.")
                    if (current.archived || current.deletedAt != null) {
                        throw IllegalStateException("Este insumo fue archivado.")
                    }
                    val prevStock = MedicalSupplyPolicy.round2(current.stockActual)
                    val newStock = MedicalSupplyPolicy.round2(prevStock + qty)
                    val now = System.currentTimeMillis()
                    val obs = note.trim().ifBlank {
                        "Reposición de ${MedicalSupplyPolicy.formatQtyWithUnit(qty, current.inventoryUnit)}."
                    }
                    val mov = StockMovement(
                        movementId = movId,
                        familyId = current.familyId,
                        treatmentId = "",
                        medicationId = "",
                        medicationName = current.nombre,
                        fecha = DateTimeUtils.getTodayString(),
                        hora = DateTimeUtils.getCurrentTimeString(),
                        accion = MedicalSupplyPolicy.ACTION_RESTOCK_SUPPLY,
                        cantidadModificada = qty,
                        usuarioResponsable = userName,
                        estadoAnterior = MedicalSupplyPolicy.formatQtyWithUnit(prevStock, current.inventoryUnit),
                        estadoNuevo = MedicalSupplyPolicy.formatQtyWithUnit(newStock, current.inventoryUnit),
                        logId = "",
                        userId = uid,
                        tipoMovimiento = "ENTRADA",
                        observaciones = obs,
                        timestampMillis = now,
                        itemType = MedicalSupplyPolicy.ITEM_TYPE_SUPPLY,
                        supplyId = supplyId,
                        unit = current.inventoryUnit,
                        stockBefore = prevStock,
                        stockAfter = newStock,
                        undone = false,
                        undoneAt = 0L,
                        undoneByUid = "",
                        undoneByName = "",
                        revertsMovementId = "",
                        createdAtServer = null
                    )

                    tx.update(
                        supplyRef,
                        mapOf(
                            "stockActual" to newStock,
                            "lastMovementId" to movId,
                            "updatedAt" to now
                        )
                    )
                    tx.set(movRef, mov)
                    SupplyRestockOutcome(
                        supply = current.copy(stockActual = newStock, lastMovementId = movId, updatedAt = now),
                        movement = mov,
                        quantityAdded = qty
                    )
                }.await()
            }
            Result.success(outcome)
        } catch (e: Exception) {
            Log.e(TAG, "restockSupply failed", e)
            Result.failure(IllegalStateException(mapFirestoreError(e, "reponer el insumo"), e))
        }
    }

    /**
     * Deshace un uso de insumo de forma estrictamente atómica e idempotente:
     * - Suma la cantidad exacta del movimiento original al stockActual vigente (NUNCA restaura estadoAnterior).
     * - Crea un movimiento compensatorio con ID determinista `undo_<originalMovementId>`.
     * - Marca `undone = true` en el movimiento original dentro de la misma transacción.
     */
    suspend fun undoSupplyUse(
        context: Context?,
        originalMovementId: String
    ): Result<SupplyUndoOutcome> {
        if (context != null && !hasActiveNetwork(context)) {
            return Result.failure(
                IllegalStateException("Sin conexión a internet. Conéctate para deshacer este uso de forma segura.")
            )
        }
        val uid = mainRepo.getCurrentUserId()
            ?: return Result.failure(IllegalStateException("Usuario no autenticado."))
        val cleanOrigId = originalMovementId.trim()
        if (cleanOrigId.isBlank()) {
            return Result.failure(IllegalArgumentException("Movimiento inválido."))
        }
        val undoMovId = MedicalSupplyPolicy.buildUndoMovementId(cleanOrigId)
        val userName = resolveActorName(uid)
        val origRef = movementsCol().document(cleanOrigId)
        val undoRef = movementsCol().document(undoMovId)

        return try {
            val outcome = retryOnPermissionDenied(
                onBeforeRetry = {
                    val serverOrig = runCatching {
                        origRef.get(Source.SERVER).await()
                            .toObject(StockMovement::class.java)?.copy(movementId = cleanOrigId)
                    }.getOrNull()
                    val serverUndo = runCatching {
                        val uSnap = undoRef.get(Source.SERVER).await()
                        if (uSnap.exists()) {
                            uSnap.toObject(StockMovement::class.java)?.copy(movementId = undoMovId)
                        } else null
                    }.getOrNull()
                    if (serverUndo != null) {
                        if (serverUndo.userId == uid) {
                            val serverSupply = serverOrig?.supplyId?.takeIf { it.isNotBlank() }?.let { sid ->
                                runCatching {
                                    suppliesCol().document(sid).get(Source.SERVER).await()
                                        .toObject(MedicalSupply::class.java)?.copy(supplyId = sid)
                                }.getOrNull()
                            }
                            if (serverSupply != null) {
                                return@retryOnPermissionDenied SupplyUndoOutcome(
                                    supply = serverSupply,
                                    originalMovementId = cleanOrigId,
                                    undoMovement = serverUndo,
                                    quantityRestored = MedicalSupplyPolicy.round2(serverUndo.cantidadModificada)
                                )
                            }
                        }
                        throw IllegalStateException("Este uso ya fue deshecho anteriormente.")
                    }
                    if (serverOrig != null && serverOrig.undone) {
                        throw IllegalStateException("Este uso ya fue deshecho anteriormente.")
                    }
                    if (serverOrig != null) {
                        if (MedicalSupplyPolicy.isUndoWindowExpired(serverOrig)) {
                            throw IllegalStateException(MedicalSupplyPolicy.UNDO_EXPIRED_MESSAGE)
                        }
                        // Relee también el insumo desde servidor para refrescar antes del reintento.
                        runCatching { suppliesCol().document(serverOrig.supplyId).get(Source.SERVER).await() }
                    }
                    null
                }
            ) {
                db.runTransaction { tx ->
                    val origSnap = tx.get(origRef)
                    val orig = origSnap.toObject(StockMovement::class.java)?.copy(movementId = origSnap.id)
                        ?: throw IllegalStateException("No se encontró el movimiento original.")
                    if (orig.itemType != MedicalSupplyPolicy.ITEM_TYPE_SUPPLY || orig.accion != MedicalSupplyPolicy.ACTION_USE_SUPPLY) {
                        throw IllegalStateException("Este movimiento no es un uso de insumo reversible.")
                    }
                    if (orig.undone) {
                        throw IllegalStateException("Este uso ya fue deshecho anteriormente.")
                    }
                    val existingUndoSnap = tx.get(undoRef)
                    if (existingUndoSnap.exists()) {
                        throw IllegalStateException("Este uso ya fue deshecho anteriormente.")
                    }
                    val now = System.currentTimeMillis()
                    if (MedicalSupplyPolicy.isUndoWindowExpired(orig, now)) {
                        throw IllegalStateException(MedicalSupplyPolicy.UNDO_EXPIRED_MESSAGE)
                    }
                    val supplyRef = suppliesCol().document(orig.supplyId)
                    val supplySnap = tx.get(supplyRef)
                    val currentSupply = supplySnap.toObject(MedicalSupply::class.java)?.copy(supplyId = supplySnap.id)
                        ?: throw IllegalStateException("El insumo asociado ya no existe.")

                    val qtyToRestore = MedicalSupplyPolicy.round2(orig.cantidadModificada)
                    val currentStock = MedicalSupplyPolicy.round2(currentSupply.stockActual)
                    // Corrección obligatoria #3: suma cantidad original al stockActual vigente (NUNCA estadoAnterior)
                    val newStock = MedicalSupplyPolicy.computeUndoneStock(currentStock, qtyToRestore)
                    val unit = orig.unit.ifBlank { currentSupply.inventoryUnit }

                    val undoMov = StockMovement(
                        movementId = undoMovId,
                        familyId = currentSupply.familyId,
                        treatmentId = "",
                        medicationId = "",
                        medicationName = currentSupply.nombre,
                        fecha = DateTimeUtils.getTodayString(),
                        hora = DateTimeUtils.getCurrentTimeString(),
                        accion = MedicalSupplyPolicy.ACTION_UNDO_USE,
                        cantidadModificada = qtyToRestore,
                        usuarioResponsable = userName,
                        estadoAnterior = MedicalSupplyPolicy.formatQtyWithUnit(currentStock, unit),
                        estadoNuevo = MedicalSupplyPolicy.formatQtyWithUnit(newStock, unit),
                        logId = "",
                        userId = uid,
                        tipoMovimiento = "ENTRADA",
                        observaciones = "Reversión de uso (${MedicalSupplyPolicy.formatQtyWithUnit(qtyToRestore, unit)} devueltos al stock actual).",
                        timestampMillis = now,
                        itemType = MedicalSupplyPolicy.ITEM_TYPE_SUPPLY,
                        supplyId = currentSupply.supplyId,
                        unit = unit,
                        stockBefore = currentStock,
                        stockAfter = newStock,
                        undone = false,
                        undoneAt = 0L,
                        undoneByUid = "",
                        undoneByName = "",
                        revertsMovementId = cleanOrigId,
                        createdAtServer = null
                    )

                    tx.update(
                        supplyRef,
                        mapOf(
                            "stockActual" to newStock,
                            "lastMovementId" to undoMovId,
                            "updatedAt" to now
                        )
                    )
                    tx.update(
                        origRef,
                        mapOf(
                            "undone" to true,
                            "undoneAt" to now,
                            "undoneByUid" to uid,
                            "undoneByName" to userName
                        )
                    )
                    tx.set(undoRef, undoMov)

                    SupplyUndoOutcome(
                        supply = currentSupply.copy(stockActual = newStock, lastMovementId = undoMovId, updatedAt = now),
                        originalMovementId = cleanOrigId,
                        undoMovement = undoMov,
                        quantityRestored = qtyToRestore
                    )
                }.await()
            }
            Result.success(outcome)
        } catch (e: Exception) {
            Log.e(TAG, "undoSupplyUse failed", e)
            Result.failure(IllegalStateException(mapFirestoreError(e, "deshacer el uso"), e))
        }
    }

    /**
     * Observa en tiempo real los documentos `families/{fid}` y `families/{fid}/members/{uid}`
     * para que cambios de rol, suspensión, expulsión o eliminación de familia se reflejen
     * inmediatamente en la tarjeta, el detalle y el aviso (Snackbar) de Deshacer.
     */
    fun observeFamilySupplyState(
        familyId: String,
        uid: String,
        onUpdate: (SupplyLiveFamilyState) -> Unit
    ): () -> Unit {
        if (familyId.isBlank() || uid.isBlank()) return {}
        var latestFamily: Family? = null
        var familyLoaded = false
        var latestMember: FamilyMember? = null
        var memberLoaded = false
        var rawPermsMap: Map<*, *>? = null

        fun emit() {
            if (!familyLoaded || !memberLoaded) return
            val permCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(latestFamily, latestMember)
            val undoAccess = MedicalSupplyPolicy.resolveFamilyUndoAccess(
                family = latestFamily,
                member = latestMember,
                uid = uid,
                rawPermissionsMap = rawPermsMap
            )
            onUpdate(
                SupplyLiveFamilyState(
                    familyId = familyId,
                    permContext = permCtx,
                    undoAccess = undoAccess
                )
            )
        }

        val famRef = db.collection("families").document(familyId)
        val famReg: ListenerRegistration = famRef.addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w(TAG, "observeFamilySupplyState family=$familyId error=${err.message}")
                if (isPermissionDeniedError(err)) {
                    latestFamily = null
                    latestMember = null
                    rawPermsMap = null
                    familyLoaded = true
                    memberLoaded = true
                    emit()
                }
                return@addSnapshotListener
            }
            latestFamily = if (snap != null && snap.exists()) {
                snap.toObject(Family::class.java)?.copy(familyId = snap.id)
            } else {
                null
            }
            familyLoaded = true
            emit()
        }

        val memReg: ListenerRegistration = famRef.collection("members").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeFamilySupplyState member=$familyId/$uid error=${err.message}")
                    if (isPermissionDeniedError(err)) {
                        latestMember = null
                        rawPermsMap = null
                        memberLoaded = true
                        emit()
                    }
                    return@addSnapshotListener
                }
                if (snap != null && snap.exists()) {
                    latestMember = snap.toObject(FamilyMember::class.java)?.copy(uid = snap.id)
                    rawPermsMap = snap.get("permissions") as? Map<*, *>
                } else {
                    latestMember = null
                    rawPermsMap = null
                }
                memberLoaded = true
                emit()
            }

        return {
            famReg.remove()
            memReg.remove()
        }
    }

    private suspend fun resolveActorName(uid: String): String =
        UserDisplayNameResolver.resolveDisplayName(runCatching { mainRepo.getUserName(uid) }.getOrNull(), uid)
}
