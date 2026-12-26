package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoseStockPolicyTest {

    @Test
    fun `1_distingue_toma_con_descuento_de_toma_sin_descuento`() {
        assertEquals(
            DoseStockPolicy.STOCK_STATUS_DEDUCTED,
            DoseStockPolicy.resolveTakenStockUpdateStatus(
                inventoryInaccessible = false,
                canDeduct = true,
                actualDeducted = 1.0
            )
        )
        assertEquals(
            DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_PRIVATE,
            DoseStockPolicy.resolveTakenStockUpdateStatus(
                inventoryInaccessible = true,
                canDeduct = false,
                actualDeducted = 0.0
            )
        )
        assertEquals(
            DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_NO_STOCK,
            DoseStockPolicy.resolveTakenStockUpdateStatus(
                inventoryInaccessible = false,
                canDeduct = true,
                actualDeducted = 0.0
            )
        )
        assertEquals(
            DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_DISABLED,
            DoseStockPolicy.resolveTakenStockUpdateStatus(
                inventoryInaccessible = false,
                canDeduct = false,
                actualDeducted = 0.0
            )
        )
    }

    @Test
    fun `2_reversion_solo_restaura_stock_cuando_hubo_descuento_real`() {
        assertTrue(DoseStockPolicy.didDeductStock(DoseStockPolicy.STOCK_STATUS_DEDUCTED, 2.0))
        assertTrue(DoseStockPolicy.didDeductStock("", 1.0)) // compatibilidad con registros previos
        assertFalse(DoseStockPolicy.didDeductStock(DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_PRIVATE, 0.0))
        assertFalse(DoseStockPolicy.didDeductStock(DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_PRIVATE, 2.0))
        assertFalse(DoseStockPolicy.didDeductStock(DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_NO_STOCK, 0.0))
        assertFalse(DoseStockPolicy.didDeductStock(DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_DISABLED, 0.0))
        assertFalse(DoseStockPolicy.didDeductStock("", null))

        // Reversión de toma sin descuento por inventario privado -> delta 0, nunca restaura ni inventa stock
        val revNoDeduct = DoseStockPolicy.computeReversal(
            previousState = "TOMADO",
            savedStockDeducted = 0.0,
            doseAmount = 2.0,
            currentStock = 20.0,
            stockUpdateStatus = DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_PRIVATE
        )
        assertEquals(0.0, revNoDeduct.delta, 1e-6)
        assertEquals(20.0, revNoDeduct.newStock, 1e-6)
        assertFalse(revNoDeduct.isLegacyUnknown)

        // Reversión de toma que SÍ descontó 1.5 -> restaura exactamente 1.5
        val revDeducted = DoseStockPolicy.computeReversal(
            previousState = "TOMADO",
            savedStockDeducted = 1.5,
            doseAmount = 2.0,
            currentStock = 18.5,
            stockUpdateStatus = DoseStockPolicy.STOCK_STATUS_DEDUCTED
        )
        assertEquals(1.5, revDeducted.delta, 1e-6)
        assertEquals(20.0, revDeducted.newStock, 1e-6)
        assertEquals(0.0, revDeducted.stockDeductedAfter, 1e-6)
    }
}
