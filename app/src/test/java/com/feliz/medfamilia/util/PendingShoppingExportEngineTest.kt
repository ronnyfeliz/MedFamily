package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ShoppingItemCategory
import com.feliz.medfamilia.data.model.ShoppingListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class PendingShoppingExportEngineTest {

    private fun medItem(
        id: String,
        nombre: String,
        presentacion: String = "",
        cantidad: Double = 1.0,
        purchaseUnit: String = "unidad",
        inventoryUnit: String = "unidad",
        unitsPerPurchase: Double = 1.0,
        receivedInv: Double = 0.0,
        comprado: Boolean = false,
        stockConfirmado: Boolean = false,
        categoria: ShoppingItemCategory = ShoppingItemCategory.MEDICAMENTO,
        descripcion: String = ""
    ) = ShoppingListItem(
        itemId = id,
        categoria = categoria.name,
        nombre = nombre,
        presentacion = presentacion,
        cantidad = cantidad,
        purchaseUnit = purchaseUnit,
        inventoryUnit = inventoryUnit,
        unitsPerPurchase = unitsPerPurchase,
        quantityToReceiveInventoryUnits = receivedInv,
        comprado = comprado,
        stockConfirmado = stockConfirmado,
        descripcion = descripcion
    )

    @Test
    fun `extractPendingMedications keeps only unpurchased medications and subtracts partial receipts`() {
        val list = listOf(
            // 2 comprados (deben excluirse)
            medItem("m_bought", "Loratadina 10 mg", cantidad = 10.0, comprado = true),
            medItem("m_stock", "Vitamina C", cantidad = 5.0, comprado = true, stockConfirmado = true),
            // 1 producto habitual pendiente (no es medicamento -> debe excluirse)
            medItem("g_soap", "Jabón neutro", cantidad = 2.0, categoria = ShoppingItemCategory.GENERAL),
            // 3 medicamentos pendientes (uno parcial: 3 cajas de 10 = 30 tabletas; recibidas 10 -> faltan 2 cajas!)
            medItem("m_para", "Paracetamol", presentacion = "500 mg", cantidad = 20.0, purchaseUnit = "tableta"),
            medItem("m_ibu", "Ibuprofeno", presentacion = "400 mg", cantidad = 15.0, purchaseUnit = "tableta"),
            medItem(
                id = "m_amox",
                nombre = "Amoxicilina",
                presentacion = "500 mg",
                cantidad = 3.0,
                purchaseUnit = "caja",
                inventoryUnit = "tableta",
                unitsPerPurchase = 10.0,
                receivedInv = 10.0
            ),
            // Parcialmente cubierto al 100% -> 0 restante -> debe excluirse
            medItem(
                id = "m_done_partial",
                nombre = "Aspirina",
                cantidad = 2.0,
                purchaseUnit = "caja",
                inventoryUnit = "tableta",
                unitsPerPurchase = 10.0,
                receivedInv = 20.0
            )
        )

        val entries = PendingShoppingExportEngine.extractPendingMedications(list)
        assertEquals(listOf("m_amox", "m_ibu", "m_para"), entries.map { it.itemId })

        val amox = entries.first { it.itemId == "m_amox" }
        assertTrue(amox.isPartial)
        assertEquals(2.0, amox.pendingQuantity, 1e-6)
        assertEquals("2 cajas", amox.quantityLabel)

        // Verificar que ningún item original fue mutado
        assertFalse(list.first { it.itemId == "m_para" }.comprado)
        assertTrue(list.first { it.itemId == "m_bought" }.comprado)
    }

    @Test
    fun `share message and txt contain exact same pending medications with UTF-8 accents`() {
        val list = listOf(
            medItem("1", "Ácido Fólico", presentacion = "5 mg", cantidad = 20.0, purchaseUnit = "tableta"),
            medItem("2", "Ibuprofeno 400 mg", presentacion = "400 mg", cantidad = 15.0, purchaseUnit = "tableta"),
            medItem("3", "Amoxicilina", presentacion = "500 mg", cantidad = 10.0, purchaseUnit = "cápsula"),
            medItem("4", "Ya comprado", cantidad = 5.0, comprado = true)
        )

        val entries = PendingShoppingExportEngine.extractPendingMedications(list, sortAlphabetically = false)
        assertEquals(3, entries.size)

        val shareMsg = PendingShoppingExportEngine.formatShareMessage(entries)
        assertTrue(shareMsg.contains("LISTA DE COMPRA DE MEDICAMENTOS"))
        assertTrue(shareMsg.contains("Medicamentos pendientes de compra: 3"))
        assertTrue(shareMsg.contains("Ácido Fólico 5 mg - Cantidad: 20 tabletas"))
        assertTrue(shareMsg.contains("Ibuprofeno 400 mg - Cantidad: 15 tabletas")) // sin duplicar "400 mg"
        assertTrue(shareMsg.contains("Amoxicilina 500 mg - Cantidad: 10 cápsulas"))
        assertTrue(shareMsg.contains("Total de medicamentos pendientes: 3."))
        assertFalse(shareMsg.contains("Ya comprado"))

        val txt = PendingShoppingExportEngine.formatAsTxt(
            entries = entries,
            generatedAtMillis = 1_798_000_000_000L,
            zoneId = ZoneOffset.UTC
        )
        assertTrue(txt.contains("LISTA DE COMPRA DE MEDICAMENTOS"))
        assertTrue(txt.contains("Total de medicamentos pendientes: 3"))
        assertTrue(txt.contains("Ácido Fólico"))
        assertTrue(txt.contains("Presentación / concentración: 5 mg"))
        assertTrue(txt.contains("Cantidad pendiente de compra: 10 cápsulas"))
        assertFalse(txt.contains("Ya comprado"))
    }

    @Test
    fun `returns empty list when all medications are purchased`() {
        val list = listOf(
            medItem("1", "Med 1", cantidad = 2.0, comprado = true),
            medItem("2", "Med 2", cantidad = 3.0, comprado = true, stockConfirmado = true)
        )
        assertTrue(PendingShoppingExportEngine.extractPendingMedications(list).isEmpty())
    }
}
