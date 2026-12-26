package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Tanda0APoliciesTest {

    @Test
    fun shoppingReceiptPolicy_rejectsAlreadyConfirmedToPreventDoubleCredit() {
        val snap = ShoppingReceiptPolicy.Snapshot(
            cantidad = 2.0,
            quantityToReceiveInventoryUnits = 2.0,
            unitsPerPurchase = 1.0,
            medicationTipo = "pastilla",
            stockConfirmado = true,
            comprado = true
        )
        val res = ShoppingReceiptPolicy.compute(snap)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun shoppingReceiptPolicy_handlesPartialAndFullReceiptsWithConversion() {
        val firstSnap = ShoppingReceiptPolicy.Snapshot(
            cantidad = 2.0,
            quantityToReceiveInventoryUnits = 0.0,
            unitsPerPurchase = 10.0,
            medicationTipo = "pastilla",
            stockConfirmado = false,
            comprado = false
        )
        val first = ShoppingReceiptPolicy.compute(firstSnap, requestedPurchaseQty = 1.0).getOrThrow()
        assertEquals(2.0, first.remainingPurchaseQty, 0.0001)
        assertEquals(10.0, first.inventoryUnitsToAdd, 0.0001)
        assertEquals(10.0, first.totalReceivedInventoryUnits, 0.0001)
        assertFalse(first.fullyReceived)

        val secondSnap = firstSnap.copy(quantityToReceiveInventoryUnits = first.totalReceivedInventoryUnits)
        val second = ShoppingReceiptPolicy.compute(secondSnap, requestedPurchaseQty = null).getOrThrow()
        assertEquals(1.0, second.remainingPurchaseQty, 0.0001)
        assertEquals(10.0, second.inventoryUnitsToAdd, 0.0001)
        assertEquals(20.0, second.totalReceivedInventoryUnits, 0.0001)
        assertTrue(second.fullyReceived)

        // Over-receiving rejected
        assertTrue(ShoppingReceiptPolicy.compute(secondSnap, requestedPurchaseQty = 1.5).isFailure)
        // Zero / negative rejected
        assertTrue(ShoppingReceiptPolicy.compute(secondSnap, requestedPurchaseQty = 0.0).isFailure)
    }

    @Test
    fun doseStockPolicy_clampsDeductionAndRestoresExactSavedAmount() {
        val d = DoseStockPolicy.computeDeduction(doseAmount = 2.0, currentStock = 0.5)
        assertEquals(0.5, d.actualDeducted, 0.0001)
        assertEquals(0.0, d.newStock, 0.0001)

        // Reversing restores exactly 0.5 (never invents full 2.0 dose)
        val rev = DoseStockPolicy.computeReversal(
            previousState = "TOMADO",
            savedStockDeducted = d.actualDeducted,
            doseAmount = 2.0,
            currentStock = d.newStock
        )
        assertEquals(0.5, rev.delta, 0.0001)
        assertEquals(0.5, rev.newStock, 0.0001)
        assertEquals(0.0, rev.stockDeductedAfter, 0.0001)
        assertFalse(rev.isLegacyUnknown)
    }

    @Test
    fun doseStockPolicy_zeroDeductedRestoresZeroWithoutWarning() {
        val d = DoseStockPolicy.computeDeduction(doseAmount = 2.0, currentStock = 0.0)
        assertEquals(0.0, d.actualDeducted, 0.0001)
        assertEquals(0.0, d.newStock, 0.0001)

        val rev = DoseStockPolicy.computeReversal(
            previousState = "TOMADO",
            savedStockDeducted = 0.0,
            doseAmount = 2.0,
            currentStock = 0.0
        )
        assertEquals(0.0, rev.delta, 0.0001)
        assertEquals(0.0, rev.newStock, 0.0001)
        assertFalse(rev.isLegacyUnknown)
    }

    @Test
    fun doseStockPolicy_legacyNullDeductedDoesNotInventPhantomStock() {
        val rev = DoseStockPolicy.computeReversal(
            previousState = "TOMADO",
            savedStockDeducted = null,
            doseAmount = 2.0,
            currentStock = 3.0
        )
        assertEquals(0.0, rev.delta, 0.0001)
        assertEquals(3.0, rev.newStock, 0.0001)
        assertEquals(0.0, rev.stockDeductedAfter, 0.0001)
        assertTrue(rev.isLegacyUnknown)
    }

    @Test
    fun doseStockPolicy_reversingNotTakenToPendingDoesNotChangeStock() {
        val rev = DoseStockPolicy.computeReversal(
            previousState = "NO TOMADO",
            savedStockDeducted = 0.0,
            doseAmount = 2.0,
            currentStock = 1.0
        )
        assertEquals(0.0, rev.delta, 0.0001)
        assertEquals(1.0, rev.newStock, 0.0001)
        assertEquals(0.0, rev.stockDeductedAfter, 0.0001)
        assertFalse(rev.isLegacyUnknown)
    }
}
