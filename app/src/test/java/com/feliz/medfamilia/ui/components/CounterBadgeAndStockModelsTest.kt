package com.feliz.medfamilia.ui.components

import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.TreatmentMedication
import org.junit.Assert.assertEquals
import org.junit.Test

class CounterBadgeAndStockModelsTest {

    @Test
    fun `formatCounterBadgeText clamps negatives and formats overflow cleanly`() {
        assertEquals("0", formatCounterBadgeText(-3))
        assertEquals("0", formatCounterBadgeText(0))
        assertEquals("7", formatCounterBadgeText(7))
        assertEquals("99", formatCounterBadgeText(99))
        assertEquals("99+", formatCounterBadgeText(100))
        assertEquals("20+", formatCounterBadgeText(25, maxDisplayCount = 20))
    }

    @Test
    fun `StockMovement and TreatmentMedication preserve optional userId compatibility`() {
        val movement = StockMovement(
            movementId = "mov_1",
            familyId = "",
            medicationId = "med_1",
            userId = "uid_1"
        )
        val med = TreatmentMedication(
            medicationId = "tm_1",
            treatmentId = "tr_1",
            userId = "uid_1"
        )
        assertEquals("uid_1", movement.userId)
        assertEquals("", StockMovement().userId)
        assertEquals("uid_1", med.userId)
        assertEquals("", TreatmentMedication().userId)
    }
}
