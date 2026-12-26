package com.feliz.medfamilia.util

/**
 * Cálculo puro y determinístico para la recepción de artículos de Lista de compra.
 * Siempre se evalúa sobre la instantánea fresca leída dentro de la transacción de Firestore.
 */
object ShoppingReceiptPolicy {

    private const val EPS = 0.0001

    data class Snapshot(
        val cantidad: Double,
        val quantityToReceiveInventoryUnits: Double,
        val unitsPerPurchase: Double,
        val medicationTipo: String,
        val stockConfirmado: Boolean,
        val comprado: Boolean
    )

    data class Computation(
        val remainingPurchaseQty: Double,
        val toReceivePurchaseQty: Double,
        val inventoryUnitsToAdd: Double,
        val totalReceivedInventoryUnits: Double,
        val totalExpectedInventoryUnits: Double,
        val fullyReceived: Boolean
    )

    fun compute(snapshot: Snapshot, requestedPurchaseQty: Double? = null): Result<Computation> {
        if (snapshot.stockConfirmado) {
            return Result.failure(IllegalStateException("La recepción de este artículo ya fue confirmada"))
        }
        val factor = snapshot.unitsPerPurchase.coerceAtLeast(EPS)
        val remainingPurchaseQty = (snapshot.cantidad - (snapshot.quantityToReceiveInventoryUnits / factor)).coerceAtLeast(0.0)
        val toReceivePurchaseQty = (requestedPurchaseQty ?: remainingPurchaseQty).coerceAtLeast(0.0)
        if (toReceivePurchaseQty <= 0.0) {
            return Result.failure(IllegalArgumentException("La cantidad recibida debe ser mayor que 0"))
        }
        if ((toReceivePurchaseQty - remainingPurchaseQty) > EPS) {
            return Result.failure(IllegalArgumentException("La cantidad recibida no puede ser mayor que la pendiente"))
        }
        val inventoryUnitsToAdd = MedicationCatalog.toInventoryUnits(toReceivePurchaseQty, snapshot.medicationTipo, snapshot.unitsPerPurchase)
        val totalReceivedInventoryUnits = snapshot.quantityToReceiveInventoryUnits + inventoryUnitsToAdd
        val totalExpectedInventoryUnits = MedicationCatalog.toInventoryUnits(snapshot.cantidad, snapshot.medicationTipo, snapshot.unitsPerPurchase)
        val fullyReceived = (totalReceivedInventoryUnits + EPS) >= totalExpectedInventoryUnits
        return Result.success(
            Computation(
                remainingPurchaseQty = remainingPurchaseQty,
                toReceivePurchaseQty = toReceivePurchaseQty,
                inventoryUnitsToAdd = inventoryUnitsToAdd,
                totalReceivedInventoryUnits = totalReceivedInventoryUnits,
                totalExpectedInventoryUnits = totalExpectedInventoryUnits,
                fullyReceived = fullyReceived
            )
        )
    }
}
