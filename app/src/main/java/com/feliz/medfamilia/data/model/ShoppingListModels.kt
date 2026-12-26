package com.feliz.medfamilia.data.model

import com.feliz.medfamilia.util.MedicationCatalog
import com.google.firebase.firestore.Exclude

enum class InventoryStockStatus(val label: String) {
    OUT_OF_STOCK("Agotado"),
    LOW_STOCK("Stock bajo"),
    SUFFICIENT("Stock suficiente")
}

enum class ShoppingItemCategory(val label: String) {
    MEDICAMENTO("Medicamento"),
    GENERAL("Producto habitual")
}

data class ShoppingListItem(
    val itemId: String = "",
    val userId: String = "",
    val familyId: String = "",
    val categoria: String = ShoppingItemCategory.MEDICAMENTO.name, // MEDICAMENTO | GENERAL
    val presentacion: String = "",
    val linkedMedicationId: String = "",
    val linkedSourceType: String = "", // MEDICATION | TREATMENT_MEDICATION | ""
    val linkedTreatmentId: String = "",
    val medicationTipo: String = "pastilla",
    val nombre: String = "",
    val marcaComercial: String = "",
    // Cantidad a comprar (en unidad de compra/presentación)
    val cantidad: Double = 1.0,
    val purchaseUnit: String = "unidad",      // ej. caja, frasco, tubo
    val inventoryUnit: String = "unidad",      // ej. tableta, ml, g
    val unitsPerPurchase: Double = 1.0,       // factor de conversión: 1 compra -> N inventario
    val quantityToReceiveInventoryUnits: Double = 0.0, // cantidad realmente recibida (en unidad de inventario)
    val precioUnitario: Double? = null,
    val descripcion: String = "",
    val comprado: Boolean = false,
    val stockConfirmado: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    @get:Exclude
    val pendingInventoryUnits: Double
        get() = (cantidad * unitsPerPurchase - quantityToReceiveInventoryUnits).coerceAtLeast(0.0)

    @get:Exclude
    val categoryEnum: ShoppingItemCategory
        get() = ShoppingItemCategory.entries.firstOrNull {
            it.name.equals(categoria, ignoreCase = true)
        } ?: if (linkedMedicationId.isNotBlank()) ShoppingItemCategory.MEDICAMENTO else ShoppingItemCategory.MEDICAMENTO

    @get:Exclude
    val isMedicationItem: Boolean
        get() = categoryEnum == ShoppingItemCategory.MEDICAMENTO || linkedMedicationId.isNotBlank()
}

data class InventoryMedicationOption(
    val medicationId: String,
    val sourceType: String,
    val treatmentId: String = "",
    val treatmentName: String = "",
    val familyId: String = "",
    val nombre: String,
    val marcaComercial: String = "",
    val descripcion: String = "",
    val tipo: String,
    val stockActual: Double,
    val stockMinimo: Double,
    val stockDisponible: Boolean,
    val purchaseUnit: String = "unidad",
    val inventoryUnit: String = "unidad",
    val dispenseUnit: String = "unidad",
    val unitsPerPurchase: Double = 1.0
) {
    val stockStatus: InventoryStockStatus
        get() = when {
            !stockDisponible || stockActual <= 0.0 -> InventoryStockStatus.OUT_OF_STOCK
            stockActual <= stockMinimo -> InventoryStockStatus.LOW_STOCK
            else -> InventoryStockStatus.SUFFICIENT
        }

    val suggestedPurchaseQuantity: Double
        get() = com.feliz.medfamilia.util.MedicationCatalog.suggestedPurchaseQuantity(stockActual, stockMinimo, tipo)
}
