package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ShoppingItemCategory
import com.feliz.medfamilia.data.model.ShoppingListItem
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

data class ShoppingItemValidationResult(
    val isValid: Boolean,
    val nameError: String? = null,
    val brandError: String? = null,
    val presentationError: String? = null,
    val quantityError: String? = null,
    val priceError: String? = null,
    val descriptionError: String? = null,
    val duplicateError: String? = null,
    val conversionError: String? = null,
    val sanitizedName: String = "",
    val sanitizedBrand: String = "",
    val sanitizedPresentation: String = "",
    val parsedQuantity: Double = 0.0,
    val parsedPrice: Double? = null,
    val sanitizedDescription: String = ""
)

object ShoppingListValidator {
    const val NAME_MIN = 2
    const val NAME_MAX = 120
    const val BRAND_MAX = 80
    const val PRESENTATION_MAX = 80
    const val QUANTITY_MIN = 0.001
    const val QUANTITY_MAX = 999_999.0
    const val DESCRIPTION_MAX = 250

    private val PRICE_REGEX = Regex("^\\d+(?:[.,]\\d{1,2})?$")
    private val QTY_REGEX = Regex("^\\d+(?:[.,]\\d{1,3})?$")
    private val UNSAFE_PATTERN = Regex("[<>]|javascript:|script:", RegexOption.IGNORE_CASE)
    private val CONTROL_CHARS = Regex("[\\p{Cntrl}&&[^\n\t]]")

    fun sanitizeText(raw: String): String = CONTROL_CHARS.replace(raw, "").trim()
    fun hasUnsafeContent(text: String): Boolean = UNSAFE_PATTERN.containsMatchIn(text)

    fun validateName(raw: String, isMedication: Boolean = true): String? {
        val clean = sanitizeText(raw)
        if (clean.isEmpty()) {
            return if (isMedication) "El nombre del medicamento es obligatorio" else "El nombre del producto es obligatorio"
        }
        if (hasUnsafeContent(clean)) return "Contiene caracteres no permitidos"
        if (clean.length < NAME_MIN) return "Debe tener al menos $NAME_MIN caracteres"
        if (clean.length > NAME_MAX) return "No puede superar los $NAME_MAX caracteres"
        return null
    }

    fun validateBrand(raw: String): String? {
        val clean = sanitizeText(raw)
        if (clean.isEmpty()) return null
        if (hasUnsafeContent(clean)) return "Contiene caracteres no permitidos"
        if (clean.length > BRAND_MAX) return "No puede superar los $BRAND_MAX caracteres"
        return null
    }

    fun validatePresentation(raw: String): String? {
        val clean = sanitizeText(raw)
        if (clean.isEmpty()) return null
        if (hasUnsafeContent(clean)) return "Contiene caracteres no permitidos"
        if (clean.length > PRESENTATION_MAX) return "No puede superar los $PRESENTATION_MAX caracteres"
        return null
    }

    fun validateQuantity(raw: String, allowFractional: Boolean): Pair<Double?, String?> {
        val clean = raw.trim()
        if (clean.isEmpty()) return null to "La cantidad es obligatoria"
        if (!QTY_REGEX.matches(clean)) return null to "Ingresa una cantidad válida"
        val parsed = clean.replace(",", ".").toDoubleOrNull() ?: return null to "Cantidad inválida"
        if (parsed < QUANTITY_MIN) return null to "La cantidad debe ser mayor que 0"
        if (parsed > QUANTITY_MAX) return null to "La cantidad máxima permitida es 999,999"
        if (!allowFractional && abs(parsed - kotlin.math.round(parsed)) > 0.0001) {
            return null to "Este tipo/presentación usa unidades enteras"
        }
        val rounded = BigDecimal.valueOf(parsed).setScale(3, RoundingMode.HALF_UP).toDouble()
        return rounded to null
    }

    fun validateUnitPrice(raw: String): Pair<Double?, String?> {
        val clean = raw.trim()
        if (clean.isEmpty()) return null to null
        if (!PRICE_REGEX.matches(clean)) return null to "Ingresa un precio positivo con máximo 2 decimales"
        val parsed = clean.replace(",", ".").toDoubleOrNull() ?: return null to "Precio unitario inválido"
        if (parsed <= 0.0) return null to "El precio unitario debe ser mayor que 0"
        val rounded = BigDecimal.valueOf(parsed).setScale(2, RoundingMode.HALF_UP).toDouble()
        return rounded to null
    }

    fun validateDescription(raw: String): String? {
        val clean = sanitizeText(raw)
        if (clean.isEmpty()) return null
        if (hasUnsafeContent(clean)) return "Contiene caracteres no permitidos"
        if (clean.length > DESCRIPTION_MAX) return "No puede superar los $DESCRIPTION_MAX caracteres"
        return null
    }

    fun checkDuplicate(
        candidateName: String,
        candidateBrand: String,
        linkedMedicationId: String,
        existingItems: List<ShoppingListItem>,
        editingItemId: String = "",
        candidatePresentation: String = "",
        candidateCategory: String = ShoppingItemCategory.MEDICAMENTO.name
    ): String? {
        val normName = sanitizeText(candidateName).lowercase()
        val normBrand = sanitizeText(candidateBrand).lowercase()
        val normPres = sanitizeText(candidatePresentation).lowercase()
        val conflict = existingItems.firstOrNull { item ->
            if (item.itemId.isNotBlank() && item.itemId == editingItemId) return@firstOrNull false
            if (item.comprado && item.stockConfirmado) return@firstOrNull false
            val sameLinked = linkedMedicationId.isNotBlank() && item.linkedMedicationId == linkedMedicationId
            val sameCategory = item.categoryEnum.name.equals(candidateCategory, ignoreCase = true)
            val samePres = normPres.isEmpty() || sanitizeText(item.presentacion).lowercase() == normPres
            val sameText = normName.isNotEmpty() &&
                sameCategory &&
                sanitizeText(item.nombre).lowercase() == normName &&
                sanitizeText(item.marcaComercial).lowercase() == normBrand &&
                samePres
            sameLinked || sameText
        }
        return if (conflict != null) "“${conflict.nombre}” ya está pendiente en tu lista de compra" else null
    }

    fun validateForm(
        name: String,
        brand: String,
        quantityRaw: String,
        priceRaw: String,
        description: String,
        linkedMedicationId: String,
        existingItems: List<ShoppingListItem>,
        editingItemId: String = "",
        allowFractionalQuantity: Boolean = false,
        unitsPerPurchase: Double = 1.0,
        presentationRaw: String = "",
        isMedication: Boolean = true
    ): ShoppingItemValidationResult {
        val cleanName = sanitizeText(name)
        val cleanBrand = sanitizeText(brand)
        val cleanPres = sanitizeText(presentationRaw)
        val cleanDesc = sanitizeText(description)
        val category = if (isMedication || linkedMedicationId.isNotBlank()) {
            ShoppingItemCategory.MEDICAMENTO.name
        } else {
            ShoppingItemCategory.GENERAL.name
        }
        val nameErr = validateName(cleanName, isMedication = isMedication || linkedMedicationId.isNotBlank())
        val brandErr = validateBrand(cleanBrand)
        val presErr = validatePresentation(cleanPres)
        val (qty, qtyErr) = validateQuantity(quantityRaw, allowFractionalQuantity)
        val (price, priceErr) = validateUnitPrice(priceRaw)
        val descErr = validateDescription(cleanDesc)
        val dupErr = if (nameErr == null) {
            checkDuplicate(
                candidateName = cleanName,
                candidateBrand = cleanBrand,
                linkedMedicationId = linkedMedicationId,
                existingItems = existingItems,
                editingItemId = editingItemId,
                candidatePresentation = cleanPres,
                candidateCategory = category
            )
        } else null
        val convErr = when {
            unitsPerPurchase <= 0.0 -> "El factor de conversión debe ser mayor que 0"
            unitsPerPurchase > 1_000_000 -> "El factor de conversión es demasiado grande"
            else -> null
        }
        val isValid = listOf(nameErr, brandErr, presErr, qtyErr, priceErr, descErr, dupErr, convErr).all { it == null } && qty != null
        return ShoppingItemValidationResult(
            isValid = isValid,
            nameError = nameErr,
            brandError = brandErr,
            presentationError = presErr,
            quantityError = qtyErr,
            priceError = priceErr,
            descriptionError = descErr,
            duplicateError = dupErr,
            conversionError = convErr,
            sanitizedName = cleanName,
            sanitizedBrand = cleanBrand,
            sanitizedPresentation = cleanPres,
            parsedQuantity = qty ?: 0.0,
            parsedPrice = price,
            sanitizedDescription = cleanDesc
        )
    }

    fun calculateSubtotal(cantidad: Double, precioUnitario: Double?): Double? {
        if (precioUnitario == null || cantidad <= 0.0) return null
        return BigDecimal.valueOf(cantidad)
            .multiply(BigDecimal.valueOf(precioUnitario))
            .setScale(2, RoundingMode.HALF_UP)
            .toDouble()
    }

    fun calculateEstimatedTotal(items: List<ShoppingListItem>): Double {
        var sum = BigDecimal.ZERO
        items.forEach { item ->
            val sub = calculateSubtotal(item.cantidad, item.precioUnitario)
            if (sub != null) sum = sum.add(BigDecimal.valueOf(sub))
        }
        return sum.setScale(2, RoundingMode.HALF_UP).toDouble()
    }
}
