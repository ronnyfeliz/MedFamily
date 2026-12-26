package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.MedicalSupply
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.SupplyCategory
import com.feliz.medfamilia.data.model.SupplyExpiryStatus
import com.feliz.medfamilia.data.model.SupplyFamilyUndoAccess
import com.feliz.medfamilia.data.model.SupplyStockStatus
import com.feliz.medfamilia.data.model.SupplyUndoAvailability
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.round

/**
 * Políticas puras JVM para gestión de insumos médicos (MVP Fase 1):
 * validaciones, unidades, vencimiento, stock no negativo y reglas de Deshacer.
 */
object MedicalSupplyPolicy {

    const val SUPPLY_UNDO_WINDOW_MILLIS = 24L * 60L * 60L * 1000L // 24 horas
    const val SUPPLY_SNACKBAR_UNDO_MS = 10_000L
    const val UNDO_EXPIRED_MESSAGE = "Este movimiento ya superó el límite de 24 horas y no puede deshacerse."
    const val MAX_NAME_LENGTH = 120
    const val MAX_DESCRIPTION_LENGTH = 300
    const val MAX_UNIT_LENGTH = 32
    const val MAX_LOT_LENGTH = 60
    const val MAX_LOCATION_LENGTH = 80
    const val ITEM_TYPE_SUPPLY = "SUPPLY"
    const val ITEM_TYPE_MEDICATION = "MEDICATION"

    const val ACTION_INITIAL_STOCK = "alta_insumo"
    const val ACTION_USE_SUPPLY = "uso_insumo"
    const val ACTION_RESTOCK_SUPPLY = "reposicion_insumo"
    const val ACTION_UNDO_USE = "reversion_uso"

    val COMMON_PURCHASE_UNITS = listOf("caja", "paquete", "frasco", "bolsa", "rollo", "tubo", "botella", "unidad")
    val COMMON_INVENTORY_UNITS = listOf("unidad", "par", "ml", "g", "tira", "rollo", "sobre", "apósito")

    private val isoDateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun round2(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return round(value * 100.0) / 100.0
    }

    fun parseCategory(raw: String): SupplyCategory =
        SupplyCategory.entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
            ?: SupplyCategory.OTRO

    fun stockStatus(supply: MedicalSupply): SupplyStockStatus = when {
        supply.stockActual <= 0.0 -> SupplyStockStatus.OUT_OF_STOCK
        supply.stockActual <= supply.stockMinimo -> SupplyStockStatus.LOW_STOCK
        else -> SupplyStockStatus.SUFFICIENT
    }

    fun parseExpiryDate(raw: String): LocalDate? {
        val clean = raw.trim()
        if (clean.isBlank()) return null
        return runCatching { LocalDate.parse(clean, isoDateFormatter) }.getOrNull()
    }

    fun daysUntilExpiry(expiryDateIso: String, today: LocalDate = LocalDate.now()): Long? {
        val date = parseExpiryDate(expiryDateIso) ?: return null
        return ChronoUnit.DAYS.between(today, date)
    }

    fun expiryStatus(
        expiryDateIso: String,
        alertDaysBefore: Int = 30,
        today: LocalDate = LocalDate.now()
    ): SupplyExpiryStatus {
        val days = daysUntilExpiry(expiryDateIso, today) ?: return SupplyExpiryStatus.NONE
        return when {
            days < 0L -> SupplyExpiryStatus.EXPIRED
            days <= alertDaysBefore.coerceAtLeast(0).toLong() -> SupplyExpiryStatus.EXPIRING_SOON
            else -> SupplyExpiryStatus.VALID
        }
    }

    fun estimateUsesRemaining(stockActual: Double, quantityPerUse: Double): Int {
        if (stockActual <= 0.0 || quantityPerUse <= 0.0) return 0
        return floor((stockActual + 1e-6) / quantityPerUse).toInt().coerceAtLeast(0)
    }

    fun formatUnit(unit: String, quantity: Double): String {
        val clean = unit.trim().ifBlank { "unidad" }
        val isOne = abs(quantity - 1.0) < 0.0001
        if (isOne) return clean
        return when (clean.lowercase(Locale.ROOT)) {
            "unidad" -> "unidades"
            "par" -> "pares"
            "tira" -> "tiras"
            "rollo" -> "rollos"
            "sobre" -> "sobres"
            "apósito" -> "apósitos"
            "caja" -> "cajas"
            "paquete" -> "paquetes"
            "frasco" -> "frascos"
            "bolsa" -> "bolsas"
            "tubo" -> "tubos"
            "botella" -> "botellas"
            "uso" -> "usos"
            "ml", "l", "g", "kg", "mg" -> clean
            else -> clean
        }
    }

    fun formatQtyWithUnit(quantity: Double, unit: String): String {
        val num = StockMovementPolicy.formatNumber(round2(quantity))
        return "$num ${formatUnit(unit, round2(quantity))}"
    }

    fun buildUndoMovementId(originalMovementId: String): String =
        "undo_${originalMovementId.trim()}"

    fun computeUndoneStock(currentStock: Double, originalQuantityUsed: Double): Double =
        round2(currentStock + originalQuantityUsed.coerceAtLeast(0.0))

    fun computeRestockedQuantity(amount: Double, inPurchaseUnits: Boolean, unitsPerPurchase: Double): Double {
        if (!amount.isFinite() || amount <= 0.0) return 0.0
        val factor = if (inPurchaseUnits) unitsPerPurchase.coerceAtLeast(1.0) else 1.0
        return round2(amount * factor)
    }

    fun validateSupplyDraft(
        nombre: String,
        descripcion: String,
        category: SupplyCategory,
        purchaseUnit: String,
        inventoryUnit: String,
        unitsPerPurchase: Double,
        stockActual: Double,
        stockMinimo: Double,
        quantityPerUse: Double,
        expiryDateIso: String,
        lotNumber: String,
        storageLocation: String,
        isCreate: Boolean
    ): String? {
        val cleanName = nombre.trim()
        if (cleanName.isEmpty()) return "El nombre del insumo es obligatorio."
        if (cleanName.length > MAX_NAME_LENGTH) return "El nombre no puede superar $MAX_NAME_LENGTH caracteres."
        if (descripcion.trim().length > MAX_DESCRIPTION_LENGTH) {
            return "La descripción no puede superar $MAX_DESCRIPTION_LENGTH caracteres."
        }
        val cleanPurchase = purchaseUnit.trim()
        val cleanInventory = inventoryUnit.trim()
        if (cleanPurchase.isEmpty() || cleanPurchase.length > MAX_UNIT_LENGTH) {
            return "Indica una unidad de compra válida."
        }
        if (cleanInventory.isEmpty() || cleanInventory.length > MAX_UNIT_LENGTH) {
            return "Indica una unidad de inventario válida."
        }
        if (!unitsPerPurchase.isFinite() || unitsPerPurchase <= 0.0 || unitsPerPurchase > 100_000.0) {
            return "La conversión por compra debe ser mayor a 0."
        }
        if (isCreate && (!stockActual.isFinite() || stockActual < 0.0 || stockActual > 10_000_000.0)) {
            return "El stock inicial no puede ser negativo."
        }
        if (!stockMinimo.isFinite() || stockMinimo < 0.0 || stockMinimo > 10_000_000.0) {
            return "El stock mínimo no puede ser negativo."
        }
        if (!quantityPerUse.isFinite() || quantityPerUse <= 0.0 || quantityPerUse > 100_000.0) {
            return "La cantidad por uso debe ser mayor a 0."
        }
        val cleanExpiry = expiryDateIso.trim()
        if (cleanExpiry.isNotEmpty() && parseExpiryDate(cleanExpiry) == null) {
            return "La fecha de vencimiento debe tener formato AAAA-MM-DD."
        }
        if (lotNumber.trim().length > MAX_LOT_LENGTH) {
            return "El número de lote es demasiado largo."
        }
        if (storageLocation.trim().length > MAX_LOCATION_LENGTH) {
            return "La ubicación es demasiado larga."
        }
        if (category !in SupplyCategory.entries) return "Categoría inválida."
        return null
    }

    fun validateUseQuantity(currentStock: Double, requestedQty: Double, unit: String): String? {
        if (!requestedQty.isFinite() || requestedQty <= 0.0) {
            return "La cantidad a usar debe ser mayor que 0."
        }
        if (currentStock <= 0.0) {
            return "Este insumo está agotado."
        }
        if (requestedQty > currentStock + 1e-6) {
            return "Stock insuficiente: quedan ${formatQtyWithUnit(currentStock, unit)}."
        }
        return null
    }

    fun hasAnyStockWritePermission(permissions: FamilyPermissions): Boolean =
        permissions.stockDecrease ||
            permissions.stockRegisterOut ||
            permissions.stockIncrease ||
            permissions.stockRegisterIn ||
            permissions.stockAdjustQuantities

    /**
     * Resuelve el acceso de Deshacer exactamente con el mismo criterio que `supIsPrimary`,
     * `supNotSusp`, `supPerm`, `supUndoMemOk` y `supUndoAuthorized` en firestore.rules.
     */
    fun resolveFamilyUndoAccess(
        family: Family?,
        member: FamilyMember?,
        uid: String,
        rawPermissionsMap: Map<*, *>? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): SupplyFamilyUndoAccess {
        if (family == null) {
            return SupplyFamilyUndoAccess(
                isFamilyLoaded = true,
                isFamilyDeleted = true,
                isMember = false,
                isOwner = false,
                isRawAdmin = false,
                isSuspended = false,
                hasStockWritePermission = false
            )
        }
        val isOwner = FamilySuccessionPolicy.isOwner(family, uid)
        val isMember = member != null
        val role = member?.role.orEmpty()
        val staff = role == "admin" || role == "cuidador"
        val suspended = if (member != null && !isOwner && member.permissionsSuspended) {
            val until = member.suspendedUntil
            until == null || until <= 0L || nowMillis < until
        } else {
            false
        }
        val hasWritePerm = if (member == null) {
            false
        } else if (rawPermissionsMap != null) {
            fun perm(key: String): Boolean =
                if (rawPermissionsMap.containsKey(key)) rawPermissionsMap[key] == true else staff
            perm("stockDecrease") ||
                perm("stockRegisterOut") ||
                perm("stockIncrease") ||
                perm("stockRegisterIn") ||
                perm("stockAdjustQuantities")
        } else {
            member.permissions?.let(::hasAnyStockWritePermission) ?: staff
        }
        return SupplyFamilyUndoAccess(
            isFamilyLoaded = true,
            isFamilyDeleted = family.deleted,
            isMember = isMember,
            isOwner = isOwner,
            isRawAdmin = role == "admin",
            isSuspended = suspended,
            hasStockWritePermission = hasWritePerm
        )
    }

    fun isUndoEligibleMovement(movement: StockMovement): Boolean =
        movement.itemType == ITEM_TYPE_SUPPLY &&
            movement.supplyId.isNotBlank() &&
            movement.accion == ACTION_USE_SUPPLY &&
            movement.cantidadModificada > 0.0 &&
            movement.revertsMovementId.isBlank()

    fun isUndoWindowExpired(
        movement: StockMovement,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val refMillis = movement.createdAtServer?.time ?: movement.timestampMillis
        return refMillis <= 0L || (nowMillis - refMillis) >= SUPPLY_UNDO_WINDOW_MILLIS
    }

    fun evaluateUndoAvailability(
        movement: StockMovement,
        currentUid: String,
        familyAccess: SupplyFamilyUndoAccess?,
        isOnline: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        includeExpiredAsDisabled: Boolean = false
    ): SupplyUndoAvailability {
        if (!isUndoEligibleMovement(movement)) {
            return SupplyUndoAvailability(showControl = false, enabled = false)
        }
        if (movement.undone) {
            return SupplyUndoAvailability(
                showControl = false,
                enabled = false,
                reason = "Este uso ya fue deshecho.",
                shortReason = "Deshecho"
            )
        }
        if (isUndoWindowExpired(movement, nowMillis)) {
            return SupplyUndoAvailability(
                showControl = includeExpiredAsDisabled,
                enabled = false,
                reason = UNDO_EXPIRED_MESSAGE,
                shortReason = "Plazo expirado"
            )
        }
        if (currentUid.isBlank()) {
            return SupplyUndoAvailability(
                showControl = true,
                enabled = false,
                reason = "Usuario no autenticado.",
                shortReason = "Sin sesión"
            )
        }
        val isPersonal = movement.familyId.isBlank()
        if (isPersonal) {
            if (movement.userId != currentUid) {
                return SupplyUndoAvailability(
                    showControl = true,
                    enabled = false,
                    reason = "Solo el propietario puede deshacer este uso.",
                    shortReason = "Sin permiso"
                )
            }
        } else {
            if (familyAccess == null || !familyAccess.isFamilyLoaded) {
                return SupplyUndoAvailability(
                    showControl = true,
                    enabled = false,
                    reason = "Verificando permisos actuales en la familia...",
                    shortReason = "Verificando..."
                )
            }
            if (familyAccess.isFamilyDeleted) {
                return SupplyUndoAvailability(
                    showControl = true,
                    enabled = false,
                    reason = "La familia fue eliminada; el historial es de solo lectura.",
                    shortReason = "Familia eliminada"
                )
            }
            if (!familyAccess.isOwner) {
                if (!familyAccess.isMember) {
                    return SupplyUndoAvailability(
                        showControl = true,
                        enabled = false,
                        reason = "Ya no perteneces a esta familia.",
                        shortReason = "Sin acceso"
                    )
                }
                if (familyAccess.isSuspended) {
                    return SupplyUndoAvailability(
                        showControl = true,
                        enabled = false,
                        reason = "Tus permisos están suspendidos temporalmente en esta familia.",
                        shortReason = "Permisos suspendidos"
                    )
                }
                if (!familyAccess.isRawAdmin) {
                    if (movement.userId != currentUid) {
                        return SupplyUndoAvailability(
                            showControl = true,
                            enabled = false,
                            reason = "Solo quien registró el uso o un administrador puede deshacerlo.",
                            shortReason = "Sin permiso"
                        )
                    }
                    if (!familyAccess.hasStockWritePermission) {
                        return SupplyUndoAvailability(
                            showControl = true,
                            enabled = false,
                            reason = "Tu rol actual es de solo lectura o no tienes permisos de stock para deshacer.",
                            shortReason = "Solo lectura"
                        )
                    }
                }
            }
        }
        if (!isOnline) {
            return SupplyUndoAvailability(
                showControl = true,
                enabled = false,
                reason = "Sin conexión a internet. Conéctate para deshacer este uso de forma segura.",
                shortReason = "Sin conexión"
            )
        }
        return SupplyUndoAvailability(showControl = true, enabled = true)
    }

    fun undoIneligibleReason(
        movement: StockMovement,
        currentUid: String,
        isAdminInFamily: Boolean,
        isSuspended: Boolean,
        hasStockWritePermission: Boolean = false,
        isMemberInFamily: Boolean = true,
        isFamilyDeleted: Boolean = false,
        isOwnerInFamily: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): String? {
        val access = if (movement.familyId.isBlank()) {
            null
        } else {
            SupplyFamilyUndoAccess(
                isFamilyLoaded = true,
                isFamilyDeleted = isFamilyDeleted,
                isMember = isMemberInFamily,
                isOwner = isOwnerInFamily,
                isRawAdmin = isAdminInFamily,
                isSuspended = isSuspended,
                hasStockWritePermission = hasStockWritePermission
            )
        }
        return evaluateUndoAvailability(
            movement = movement,
            currentUid = currentUid,
            familyAccess = access,
            isOnline = true,
            nowMillis = nowMillis,
            includeExpiredAsDisabled = true
        ).reason
    }

    fun canUndoSupplyMovement(
        movement: StockMovement,
        currentUid: String,
        isAdminInFamily: Boolean,
        isSuspended: Boolean,
        hasStockWritePermission: Boolean = false,
        isMemberInFamily: Boolean = true,
        isFamilyDeleted: Boolean = false,
        isOwnerInFamily: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = undoIneligibleReason(
        movement = movement,
        currentUid = currentUid,
        isAdminInFamily = isAdminInFamily,
        isSuspended = isSuspended,
        hasStockWritePermission = hasStockWritePermission,
        isMemberInFamily = isMemberInFamily,
        isFamilyDeleted = isFamilyDeleted,
        isOwnerInFamily = isOwnerInFamily,
        nowMillis = nowMillis
    ) == null

    /**
     * Ejecuta el flujo de usar -> liberar bloqueo de uso -> mostrar aviso con Deshacer
     * garantizando que el botón «DESHACER» del Snackbar nunca quede bloqueado por el
     * estado busy de la propia operación de uso y delegue exactamente a [undoAction].
     */
    suspend fun <T> executeUseWithUndoPrompt(
        setUseBusy: (Boolean) -> Unit,
        useAction: suspend () -> Result<T>,
        onUseSuccessBeforePrompt: suspend (T) -> Unit,
        showPromptAndAwaitUndo: suspend (T) -> Boolean,
        onUseFailure: suspend (Throwable) -> Unit,
        undoAction: suspend (T) -> Unit
    ) {
        setUseBusy(true)
        val result = try {
            useAction()
        } finally {
            setUseBusy(false)
        }
        result.onSuccess { outcome ->
            onUseSuccessBeforePrompt(outcome)
            val undoRequested = showPromptAndAwaitUndo(outcome)
            if (undoRequested) {
                undoAction(outcome)
            }
        }.onFailure { err ->
            onUseFailure(err)
        }
    }

    fun filterAndSortSupplies(
        supplies: List<MedicalSupply>,
        query: String,
        category: SupplyCategory? = null,
        scopeFilterFamilyId: String? = null, // null = todos, "" = personal, fid = familia
        today: LocalDate = LocalDate.now()
    ): List<MedicalSupply> {
        val normQuery = query.trim().lowercase(Locale.ROOT)
        return supplies
            .filter { !it.archived && it.deletedAt == null }
            .filter { category == null || parseCategory(it.category) == category }
            .filter { scopeFilterFamilyId == null || it.familyId == scopeFilterFamilyId }
            .filter { s ->
                if (normQuery.isBlank()) true
                else {
                    val hay = "${s.nombre} ${s.descripcion} ${parseCategory(s.category).label} ${s.storageLocation} ${s.lotNumber}"
                        .lowercase(Locale.ROOT)
                    hay.contains(normQuery)
                }
            }
            .sortedWith(
                compareBy<MedicalSupply> { s ->
                    when {
                        expiryStatus(s.expiryDate, s.expiryAlertDaysBefore, today) == SupplyExpiryStatus.EXPIRED -> 0
                        stockStatus(s) == SupplyStockStatus.OUT_OF_STOCK -> 1
                        expiryStatus(s.expiryDate, s.expiryAlertDaysBefore, today) == SupplyExpiryStatus.EXPIRING_SOON -> 2
                        stockStatus(s) == SupplyStockStatus.LOW_STOCK -> 3
                        else -> 4
                    }
                }.thenBy { it.nombre.lowercase(Locale.ROOT) }
            )
    }
}
