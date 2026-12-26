package com.feliz.medfamilia.util

/**
 * Reglas puras para descuento y reversión atómica de stock al registrar o deshacer una dosis.
 * Nunca inventa stock para registros antiguos sin `stockDeducted` persistido.
 */
object DoseStockPolicy {

    const val STOCK_STATUS_DEDUCTED = "DEDUCTED"
    const val STOCK_STATUS_NOT_UPDATED_PRIVATE = "NOT_UPDATED_PRIVATE_INVENTORY"
    const val STOCK_STATUS_NOT_UPDATED_NO_STOCK = "NOT_UPDATED_NO_STOCK"
    const val STOCK_STATUS_NOT_UPDATED_DISABLED = "NOT_UPDATED_DISABLED"

    private val NON_DEDUCTED_STATUSES = setOf(
        STOCK_STATUS_NOT_UPDATED_PRIVATE,
        STOCK_STATUS_NOT_UPDATED_NO_STOCK,
        STOCK_STATUS_NOT_UPDATED_DISABLED
    )

    data class DeductionResult(
        val actualDeducted: Double,
        val newStock: Double
    )

    data class ReversalResult(
        val delta: Double,
        val newStock: Double,
        val stockDeductedAfter: Double,
        val isLegacyUnknown: Boolean
    )

    fun resolveTakenStockUpdateStatus(
        inventoryInaccessible: Boolean,
        canDeduct: Boolean,
        actualDeducted: Double
    ): String = when {
        inventoryInaccessible -> STOCK_STATUS_NOT_UPDATED_PRIVATE
        actualDeducted > 1e-6 -> STOCK_STATUS_DEDUCTED
        !canDeduct -> STOCK_STATUS_NOT_UPDATED_DISABLED
        else -> STOCK_STATUS_NOT_UPDATED_NO_STOCK
    }

    fun didDeductStock(
        stockUpdateStatus: String,
        savedStockDeducted: Double?
    ): Boolean {
        if (stockUpdateStatus.trim() in NON_DEDUCTED_STATUSES) return false
        return savedStockDeducted != null && savedStockDeducted > 1e-6
    }

    fun computeDeduction(doseAmount: Double, currentStock: Double): DeductionResult {
        val safeDose = doseAmount.coerceAtLeast(0.0)
        val safeStock = currentStock.coerceAtLeast(0.0)
        val actual = if (safeDose > 0.0 && safeStock > 0.0) minOf(safeDose, safeStock) else 0.0
        val next = (safeStock - actual).coerceAtLeast(0.0)
        return DeductionResult(actualDeducted = actual, newStock = next)
    }

    /**
     * Calcula el ajuste de inventario al revertir una administración a su estado original `PENDIENTE`.
     * - `TOMADO -> PENDIENTE`: restaura exactamente `savedStockDeducted` (nunca inventa stock si es `null`,
     *   ni restaura nada si `stockUpdateStatus` indica que no hubo descuento).
     * - `NO TOMADO -> PENDIENTE`: no modifica el stock porque no hubo descuento previo.
     */
    fun computeReversal(
        previousState: String,
        savedStockDeducted: Double?,
        doseAmount: Double,
        currentStock: Double,
        stockUpdateStatus: String = ""
    ): ReversalResult {
        val safeStock = currentStock.coerceAtLeast(0.0)
        return if (previousState == "TOMADO") {
            if (stockUpdateStatus.trim() in NON_DEDUCTED_STATUSES) {
                ReversalResult(
                    delta = 0.0,
                    newStock = safeStock,
                    stockDeductedAfter = 0.0,
                    isLegacyUnknown = false
                )
            } else if (savedStockDeducted == null) {
                ReversalResult(
                    delta = 0.0,
                    newStock = safeStock,
                    stockDeductedAfter = 0.0,
                    isLegacyUnknown = true
                )
            } else {
                val restore = savedStockDeducted.coerceAtLeast(0.0)
                ReversalResult(
                    delta = restore,
                    newStock = safeStock + restore,
                    stockDeductedAfter = 0.0,
                    isLegacyUnknown = false
                )
            }
        } else {
            ReversalResult(
                delta = 0.0,
                newStock = safeStock,
                stockDeductedAfter = 0.0,
                isLegacyUnknown = false
            )
        }
    }
}
