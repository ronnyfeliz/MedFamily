package com.feliz.medfamilia.util

/**
 * Reglas puras de coherencia de ámbito (personal vs familiar) para Lista de compras.
 *
 * Principio:
 * - Un artículo de compra vinculado a un medicamento pertenece SIEMPRE al ámbito del
 *   inventario que posee las existencias (`medications.familyId`, o `treatment_medications.familyId`
 *   únicamente para enlaces legados sin `inventoryItemId`).
 * - Nunca se debe sustituir silenciosamente `""` (personal) por la familia del usuario.
 */
object ShoppingScopePolicy {

    /**
     * Determina el `familyId` destino al crear o editar un artículo en Lista de compras.
     * En edición conserva siempre el ámbito existente (`initialFamilyId`).
     */
    fun resolveTargetFamilyIdForNewItem(
        isEditing: Boolean,
        initialFamilyId: String,
        defaultFamilyId: String,
        linkedMedFamilyId: String,
        hasLinkedMedication: Boolean
    ): String {
        if (isEditing) return initialFamilyId.trim()
        return if (hasLinkedMedication) linkedMedFamilyId.trim() else defaultFamilyId.trim()
    }

    /**
     * Verifica que el `familyId` de la compra coincida exactamente con el ámbito real del
     * inventario o medicamento vinculado (personal == "", o exactamente la misma familia).
     */
    fun validateLinkedScope(
        shoppingFamilyId: String,
        resolvedInventoryFamilyId: String?,
        resolvedTreatmentMedFamilyId: String? = null
    ): Result<Unit> {
        val shopScope = shoppingFamilyId.trim()
        val authoritativeScope = resolvedInventoryFamilyId?.trim()
            ?: resolvedTreatmentMedFamilyId?.trim()
            ?: return Result.failure(
                IllegalStateException("No se pudo verificar el ámbito del medicamento vinculado.")
            )
        if (shopScope != authoritativeScope) {
            val shopLabel = if (shopScope.isEmpty()) "personal" else "familiar"
            val medLabel = if (authoritativeScope.isEmpty()) "personal" else "otra familia"
            return Result.failure(
                SecurityException(
                    "Inconsistencia de ámbito: una compra $shopLabel no puede vincularse a un medicamento de inventario $medLabel."
                )
            )
        }
        return Result.success(Unit)
    }

    /**
     * Rechaza crear una sugerencia/agregado rápido de inventario en un ámbito distinto al del medicamento.
     */
    fun validateAddOptionScope(
        optionFamilyId: String,
        requestedFamilyId: String
    ): Result<String> {
        val optScope = optionFamilyId.trim()
        val reqScope = requestedFamilyId.trim()
        if (optScope != reqScope) {
            return Result.failure(
                SecurityException("El medicamento pertenece a otro ámbito (personal/familiar) y no puede agregarse a esa lista de compras.")
            )
        }
        return Result.success(optScope)
    }
}
