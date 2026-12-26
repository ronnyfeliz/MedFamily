package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.InventoryMedicationOption
import com.feliz.medfamilia.data.model.InventoryStockStatus
import com.feliz.medfamilia.data.model.ShoppingItemCategory
import com.feliz.medfamilia.data.model.ShoppingListItem
import org.junit.Assert.*
import org.junit.Test

class ShoppingListValidatorTest {

    @Test
    fun `name validates length 2 to 120 and trims whitespace`() {
        assertNotNull(ShoppingListValidator.validateName(" "))
        assertNotNull(ShoppingListValidator.validateName("A"))
        assertNotNull(ShoppingListValidator.validateName("A".repeat(121)))
        assertNull(ShoppingListValidator.validateName("  Ibuprofeno 400 mg  "))
        assertEquals("Ibuprofeno 400 mg", ShoppingListValidator.sanitizeText("  Ibuprofeno 400 mg  "))
    }

    @Test
    fun `quantity rejects zero, negative, invalid, and over max`() {
        assertNotNull(ShoppingListValidator.validateQuantity("", false).second)
        assertNotNull(ShoppingListValidator.validateQuantity("0", false).second)
        assertNotNull(ShoppingListValidator.validateQuantity("-3", false).second)
        assertNotNull(ShoppingListValidator.validateQuantity("abc", false).second)
        assertNotNull(ShoppingListValidator.validateQuantity("1000000", false).second)

        val (okQty, okErr) = ShoppingListValidator.validateQuantity(" 15 ", false)
        assertNull(okErr)
        assertEquals(15.0, okQty!!, 0.001)
    }

    @Test
    fun `quantity allows fractional only when presentation allows it`() {
        val intOnly = ShoppingListValidator.validateQuantity("2.5", allowFractional = false)
        assertNotNull(intOnly.second)

        val liquid = ShoppingListValidator.validateQuantity("2.5", allowFractional = true)
        assertNull(liquid.second)
        assertEquals(2.5, liquid.first!!, 0.001)
    }

    @Test
    fun `unit price allows empty or positive with max 2 decimals`() {
        val (emptyPrice, emptyErr) = ShoppingListValidator.validateUnitPrice("")
        assertNull(emptyErr)
        assertNull(emptyPrice)

        assertNotNull(ShoppingListValidator.validateUnitPrice("0").second)
        assertNotNull(ShoppingListValidator.validateUnitPrice("-10").second)
        assertNotNull(ShoppingListValidator.validateUnitPrice("12.345").second)

        val (validPrice, validErr) = ShoppingListValidator.validateUnitPrice("125.50")
        assertNull(validErr)
        assertEquals(125.50, validPrice!!, 0.001)
    }

    @Test
    fun `unsafe script or html input is rejected`() {
        assertNotNull(ShoppingListValidator.validateName("<script>alert(1)</script>"))
        assertNotNull(ShoppingListValidator.validateDescription("<img src=x>"))
    }

    @Test
    fun `duplicate detection prevents adding same linked med or same name and brand`() {
        val existing = listOf(
            ShoppingListItem(
                itemId = "i1",
                linkedMedicationId = "m10",
                nombre = "Paracetamol",
                marcaComercial = "Genfar",
                cantidad = 2.0
            )
        )
        assertNotNull(
            ShoppingListValidator.checkDuplicate("Otro", "", "m10", existing)
        )
        assertNotNull(
            ShoppingListValidator.checkDuplicate("paracetamol", "GENFAR", "", existing)
        )
        assertNull(
            ShoppingListValidator.checkDuplicate("Paracetamol", "Genfar", "m10", existing, editingItemId = "i1")
        )
    }

    @Test
    fun `subtotal and estimated total ignore items without price`() {
        val items = listOf(
            ShoppingListItem(itemId = "1", nombre = "A", cantidad = 3.0, precioUnitario = 10.50),
            ShoppingListItem(itemId = "2", nombre = "B", cantidad = 5.0, precioUnitario = null),
            ShoppingListItem(itemId = "3", nombre = "C", cantidad = 2.0, precioUnitario = 4.25)
        )
        assertEquals(31.50, ShoppingListValidator.calculateSubtotal(3.0, 10.50)!!, 0.001)
        assertNull(ShoppingListValidator.calculateSubtotal(5.0, null))
        assertEquals(40.00, ShoppingListValidator.calculateEstimatedTotal(items), 0.001)
    }

    @Test
    fun `inventory option calculates stock status and suggested purchase quantity`() {
        val out = InventoryMedicationOption("m1", "MEDICATION", nombre = "Med A", tipo = "pastilla", stockActual = 0.0, stockMinimo = 5.0, stockDisponible = false, unitsPerPurchase = 10.0)
        assertEquals(InventoryStockStatus.OUT_OF_STOCK, out.stockStatus)
        assertTrue(out.suggestedPurchaseQuantity >= 1.0)

        val low = InventoryMedicationOption("m2", "TREATMENT_MEDICATION", nombre = "Med B", tipo = "pastilla", stockActual = 2.0, stockMinimo = 5.0, stockDisponible = true, unitsPerPurchase = 10.0)
        assertEquals(InventoryStockStatus.LOW_STOCK, low.stockStatus)
        assertTrue(low.suggestedPurchaseQuantity >= 1.0)
    }

    @Test
    fun `category and presentation differentiate medications from general products cleanly`() {
        val medItem = ShoppingListItem(
            itemId = "s1",
            categoria = ShoppingItemCategory.MEDICAMENTO.name,
            presentacion = "Caja x 20 tabletas",
            nombre = "Amoxicilina",
            cantidad = 2.0,
            descripcion = "Tomar con receta"
        )
        val genItem = ShoppingListItem(
            itemId = "s2",
            categoria = ShoppingItemCategory.GENERAL.name,
            presentacion = "Paquete x 10",
            medicationTipo = "producto",
            nombre = "Gasas estériles",
            cantidad = 3.0,
            descripcion = "Para curaciones"
        )
        assertTrue(medItem.isMedicationItem)
        assertFalse(genItem.isMedicationItem)

        val validGen = ShoppingListValidator.validateForm(
            name = "  Alcohol 70%  ",
            brand = "",
            quantityRaw = "2",
            priceRaw = "45.50",
            description = "Uso diario",
            linkedMedicationId = "",
            existingItems = listOf(medItem, genItem),
            allowFractionalQuantity = true,
            presentationRaw = "  Botella 500 ml  ",
            isMedication = false
        )
        assertTrue(validGen.isValid)
        assertEquals("Alcohol 70%", validGen.sanitizedName)
        assertEquals("Botella 500 ml", validGen.sanitizedPresentation)
        assertEquals("Uso diario", validGen.sanitizedDescription)

        assertNotNull(ShoppingListValidator.validatePresentation("X".repeat(81)))
        assertNotNull(ShoppingListValidator.validatePresentation("<script>x</script>"))
        assertNull(
            ShoppingListValidator.checkDuplicate(
                candidateName = "Amoxicilina",
                candidateBrand = "",
                linkedMedicationId = "",
                existingItems = listOf(medItem),
                candidatePresentation = "Frasco suspensión 60 ml",
                candidateCategory = ShoppingItemCategory.MEDICAMENTO.name
            )
        )
        assertNotNull(
            ShoppingListValidator.checkDuplicate(
                candidateName = "Amoxicilina",
                candidateBrand = "",
                linkedMedicationId = "",
                existingItems = listOf(medItem),
                candidatePresentation = "Caja x 20 tabletas",
                candidateCategory = ShoppingItemCategory.MEDICAMENTO.name
            )
        )
    }
}
