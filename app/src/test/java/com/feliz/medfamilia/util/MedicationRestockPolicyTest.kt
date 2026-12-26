package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.StockMovement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MedicationRestockPolicyTest {

    @Test
    fun `1_prioriza_factor_de_empaque_configurado_y_no_usa_default_1`() {
        val targetWithPack = MedicationRestockTarget(
            medicationId = "med_1",
            name = "Ibuprofeno",
            tipo = "pastilla",
            familyId = "fam_1",
            currentStock = 0.0,
            inventoryUnit = "tableta",
            purchaseUnit = "caja",
            unitsPerPurchase = 30.0
        )
        val sugPack = MedicationRestockPolicy.resolveSuggestion(targetWithPack, emptyList())
        assertEquals(RestockSuggestionSource.UNITS_PER_PURCHASE, sugPack.source)
        assertEquals(30.0, sugPack.suggestedQuantity!!, 1e-6)
        assertTrue(sugPack.hasPurchasePackConfig)

        // Default unitsPerPurchase = 1.0 NO debe tratarse como cantidad de reposición configurada
        val targetDefault = targetWithPack.copy(unitsPerPurchase = 1.0, purchaseUnit = "")
        val sugDefault = MedicationRestockPolicy.resolveSuggestion(targetDefault, emptyList())
        assertEquals(RestockSuggestionSource.NONE, sugDefault.source)
        assertNull(sugDefault.suggestedQuantity)
        assertFalse(sugDefault.hasPurchasePackConfig)
    }

    @Test
    fun `2_autocompleta_desde_ultima_entrada_real_ignorando_alta_cero_reversiones_salidas_y_supply`() {
        val target = MedicationRestockTarget(
            medicationId = "med_2",
            name = "Medicamento2",
            tipo = "pastilla",
            familyId = "fam_1",
            currentStock = 0.0,
            inventoryUnit = "unidad"
        )
        val movements = listOf(
            StockMovement(medicationId = "med_2", itemType = "MEDICATION", tipoMovimiento = "ENTRADA", accion = "alta", cantidadModificada = 0.0, timestampMillis = 100),
            StockMovement(medicationId = "med_2", itemType = "MEDICATION", tipoMovimiento = "ENTRADA", accion = "entrada", cantidadModificada = 30.0, timestampMillis = 200),
            StockMovement(medicationId = "med_2", itemType = "MEDICATION", tipoMovimiento = "ENTRADA", accion = "disponibilidad", cantidadModificada = 0.0, timestampMillis = 300),
            StockMovement(medicationId = "med_2", itemType = "MEDICATION", tipoMovimiento = "ENTRADA", accion = "reversion", cantidadModificada = 1.0, timestampMillis = 400),
            StockMovement(medicationId = "med_2", itemType = "MEDICATION", tipoMovimiento = "SALIDA", accion = "consumo", cantidadModificada = 2.0, timestampMillis = 500),
            StockMovement(medicationId = "med_2", itemType = "MEDICATION", tipoMovimiento = "ENTRADA", accion = "reposicion", cantidadModificada = 15.0, undone = true, timestampMillis = 600),
            StockMovement(medicationId = "med_2", itemType = "SUPPLY", tipoMovimiento = "ENTRADA", accion = "reposicion_insumo", cantidadModificada = 50.0, timestampMillis = 700),
            StockMovement(medicationId = "otro_med", itemType = "MEDICATION", tipoMovimiento = "ENTRADA", accion = "reposicion", cantidadModificada = 99.0, timestampMillis = 800)
        )
        val sug = MedicationRestockPolicy.resolveSuggestion(target, movements)
        assertEquals(RestockSuggestionSource.LAST_RESTOCK_MOVEMENT, sug.source)
        assertEquals(30.0, sug.suggestedQuantity!!, 1e-6)
        assertEquals("unidad", sug.inventoryUnit)
    }

    @Test
    fun `3_legado_usa_stockInicial_solo_si_es_positivo_y_sin_datos_queda_vacio`() {
        val legacyWithInit = MedicationRestockTarget(
            medicationId = "tm_1",
            name = "Vitamina C",
            tipo = "pastilla",
            familyId = "",
            currentStock = 0.0,
            inventoryUnit = "pastilla",
            isTreatmentMedication = true,
            legacyInitialStock = 20.0
        )
        val sug1 = MedicationRestockPolicy.resolveSuggestion(legacyWithInit, emptyList())
        assertEquals(RestockSuggestionSource.LEGACY_INITIAL_STOCK, sug1.source)
        assertEquals(20.0, sug1.suggestedQuantity!!, 1e-6)

        val legacyNoInit = legacyWithInit.copy(legacyInitialStock = 0.0)
        val sug2 = MedicationRestockPolicy.resolveSuggestion(legacyNoInit, emptyList())
        assertEquals(RestockSuggestionSource.NONE, sug2.source)
        assertNull(sug2.suggestedQuantity)
    }

    @Test
    fun `4_conversion_de_empaque_y_validacion_mayor_que_cero`() {
        assertEquals(60.0, MedicationRestockPolicy.computeAddedInventoryUnits(2.0, true, 30.0), 1e-6)
        assertEquals(12.0, MedicationRestockPolicy.computeAddedInventoryUnits(12.0, false, 30.0), 1e-6)
        assertEquals(0.0, MedicationRestockPolicy.computeAddedInventoryUnits(0.0, false, 30.0), 1e-6)
        assertEquals(0.0, MedicationRestockPolicy.computeAddedInventoryUnits(-5.0, false, 30.0), 1e-6)
        assertFalse(MedicationRestockPolicy.isValidQuantity(0.0))
        assertFalse(MedicationRestockPolicy.isValidQuantity(-1.0))
        assertFalse(MedicationRestockPolicy.isValidQuantity(Double.NaN))
        assertTrue(MedicationRestockPolicy.isValidQuantity(0.5))
    }
}
