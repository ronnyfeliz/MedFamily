package com.feliz.medfamilia.data.model

enum class SupplyCategory(val label: String) {
    PROTECCION("Protección"),
    CURACION("Curación"),
    INYECCION("Inyección"),
    ANTISEPTICO("Antiséptico"),
    HIGIENE("Higiene"),
    OTRO("Otro")
}

enum class SupplyStockStatus(val label: String) {
    OUT_OF_STOCK("Agotado"),
    LOW_STOCK("Stock bajo"),
    SUFFICIENT("Disponible")
}

enum class SupplyExpiryStatus(val label: String) {
    NONE("Sin vencimiento"),
    VALID("Vigente"),
    EXPIRING_SOON("Por vencer"),
    EXPIRED("Vencido")
}

data class MedicalSupply(
    val supplyId: String = "",
    val familyId: String = "",
    val userId: String = "",
    val nombre: String = "",
    val descripcion: String = "",
    val category: String = SupplyCategory.OTRO.name,
    val purchaseUnit: String = "caja",
    val inventoryUnit: String = "unidad",
    val unitsPerPurchase: Double = 1.0,
    val stockActual: Double = 0.0,
    val stockMinimo: Double = 5.0,
    val quantityPerUse: Double = 1.0,
    val useLabel: String = "uso",
    val expiryDate: String = "",
    val lotNumber: String = "",
    val expiryAlertDaysBefore: Int = 30,
    val storageLocation: String = "",
    val lastMovementId: String = "",
    val archived: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val deletedBy: String = ""
)

data class SupplyUseOutcome(
    val supply: MedicalSupply,
    val movement: StockMovement,
    val quantityUsed: Double
)

data class SupplyRestockOutcome(
    val supply: MedicalSupply,
    val movement: StockMovement,
    val quantityAdded: Double
)

data class SupplyUndoOutcome(
    val supply: MedicalSupply,
    val originalMovementId: String,
    val undoMovement: StockMovement,
    val quantityRestored: Double
)

/**
 * Snapshot estructurado de permisos de insumos/deshacer para una familia,
 * alineado 1:1 con `supUndoAuthorized`, `supUndoMemOk` y `supFamOk` en firestore.rules.
 */
data class SupplyFamilyUndoAccess(
    val isFamilyLoaded: Boolean = false,
    val isFamilyDeleted: Boolean = false,
    val isMember: Boolean = false,
    val isOwner: Boolean = false,
    val isRawAdmin: Boolean = false,
    val isSuspended: Boolean = false,
    val hasStockWritePermission: Boolean = false
)

data class SupplyUndoAvailability(
    val showControl: Boolean,
    val enabled: Boolean,
    val reason: String? = null,
    val shortReason: String? = null
)

data class SupplyLiveFamilyState(
    val familyId: String,
    val permContext: EffectiveFamilyPermissionContext,
    val undoAccess: SupplyFamilyUndoAccess
)
