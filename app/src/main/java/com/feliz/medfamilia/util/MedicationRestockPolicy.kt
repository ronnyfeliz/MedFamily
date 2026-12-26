package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.StockMovement
import kotlin.math.roundToLong

enum class RestockSuggestionSource {
    UNITS_PER_PURCHASE,
    LAST_RESTOCK_MOVEMENT,
    LEGACY_INITIAL_STOCK,
    NONE
}

data class MedicationRestockTarget(
    val medicationId: String,
    val name: String,
    val tipo: String,
    val familyId: String,
    val currentStock: Double,
    val inventoryUnit: String,
    val purchaseUnit: String = "",
    val unitsPerPurchase: Double = 1.0,
    val isTreatmentMedication: Boolean = false,
    val treatmentName: String = "",
    val legacyInitialStock: Double = 0.0
)

data class MedicationRestockSuggestion(
    val suggestedQuantity: Double?,
    val source: RestockSuggestionSource,
    val inventoryUnit: String,
    val purchaseUnit: String,
    val unitsPerPurchase: Double,
    val hasPurchasePackConfig: Boolean
)

/**
 * Reglas puras para sugerir y validar unidades al marcar un medicamento como «Repuesto».
 * Nunca inventa cantidades predeterminadas ni confunde `stockMinimo` con cantidad de reposición.
 */
object MedicationRestockPolicy {

    private val RESTOCK_ACTIONS = setOf("reposicion", "compra_recibida", "entrada", "alta")

    fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun resolveSuggestion(
        target: MedicationRestockTarget,
        movements: List<StockMovement>
    ): MedicationRestockSuggestion {
        val cleanInvUnit = target.inventoryUnit.trim()
            .ifBlank { MedicationFormSpec.profileFor(target.tipo).defaultInventoryUnit }
        val cleanPurchaseUnit = target.purchaseUnit.trim()
        val factor = if (target.unitsPerPurchase.isFinite() && target.unitsPerPurchase > 1.0) {
            target.unitsPerPurchase
        } else {
            1.0
        }
        val hasPack = factor > 1.0 && cleanPurchaseUnit.isNotBlank()

        if (hasPack) {
            return MedicationRestockSuggestion(
                suggestedQuantity = round2(factor),
                source = RestockSuggestionSource.UNITS_PER_PURCHASE,
                inventoryUnit = cleanInvUnit,
                purchaseUnit = cleanPurchaseUnit,
                unitsPerPurchase = factor,
                hasPurchasePackConfig = true
            )
        }

        val lastEntryQty = movements
            .asSequence()
            .filter { mov ->
                mov.medicationId == target.medicationId &&
                    !mov.itemType.equals("SUPPLY", ignoreCase = true) &&
                    !mov.undone &&
                    mov.tipoMovimiento.equals("ENTRADA", ignoreCase = true) &&
                    mov.accion.trim().lowercase() in RESTOCK_ACTIONS &&
                    mov.cantidadModificada.isFinite() &&
                    mov.cantidadModificada > 0.0
            }
            .maxByOrNull { it.timestampMillis }
            ?.cantidadModificada

        if (lastEntryQty != null) {
            return MedicationRestockSuggestion(
                suggestedQuantity = round2(lastEntryQty),
                source = RestockSuggestionSource.LAST_RESTOCK_MOVEMENT,
                inventoryUnit = cleanInvUnit,
                purchaseUnit = cleanPurchaseUnit,
                unitsPerPurchase = factor,
                hasPurchasePackConfig = false
            )
        }

        if (target.isTreatmentMedication &&
            target.legacyInitialStock.isFinite() &&
            target.legacyInitialStock > 0.0
        ) {
            return MedicationRestockSuggestion(
                suggestedQuantity = round2(target.legacyInitialStock),
                source = RestockSuggestionSource.LEGACY_INITIAL_STOCK,
                inventoryUnit = cleanInvUnit,
                purchaseUnit = cleanPurchaseUnit,
                unitsPerPurchase = factor,
                hasPurchasePackConfig = false
            )
        }

        return MedicationRestockSuggestion(
            suggestedQuantity = null,
            source = RestockSuggestionSource.NONE,
            inventoryUnit = cleanInvUnit,
            purchaseUnit = cleanPurchaseUnit,
            unitsPerPurchase = factor,
            hasPurchasePackConfig = false
        )
    }

    fun computeAddedInventoryUnits(
        inputAmount: Double,
        inPurchaseUnits: Boolean,
        unitsPerPurchase: Double
    ): Double {
        if (!inputAmount.isFinite() || inputAmount <= 0.0) return 0.0
        val factor = if (inPurchaseUnits && unitsPerPurchase.isFinite() && unitsPerPurchase > 1.0) {
            unitsPerPurchase
        } else {
            1.0
        }
        return round2(inputAmount * factor)
    }

    fun isValidQuantity(quantity: Double): Boolean = quantity.isFinite() && quantity > 0.0
}
