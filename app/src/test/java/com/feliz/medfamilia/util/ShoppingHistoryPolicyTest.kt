package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ShoppingItemCategory
import com.feliz.medfamilia.data.model.ShoppingListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class ShoppingHistoryPolicyTest {

    private val utc = ZoneOffset.UTC
    private val refToday = LocalDate.of(2026, 12, 23) // Wednesday

    private fun epochOf(year: Int, month: Int, day: Int, hour: Int = 12, min: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, min).toInstant(utc).toEpochMilli()

    private fun sampleItem(
        id: String,
        nombre: String,
        categoria: ShoppingItemCategory = ShoppingItemCategory.MEDICAMENTO,
        cantidad: Double = 1.0,
        precioUnitario: Double? = null,
        comprado: Boolean = true,
        stockConfirmado: Boolean = false,
        familyId: String = "fam1",
        updatedAt: Long,
        marca: String = "",
        descripcion: String = "",
        linkedMedId: String = "",
        linkedSource: String = "",
        linkedTreatmentId: String = ""
    ) = ShoppingListItem(
        itemId = id,
        userId = "user1",
        familyId = familyId,
        categoria = categoria.name,
        presentacion = if (categoria == ShoppingItemCategory.MEDICAMENTO) "Caja 20 tabletas" else "Paquete",
        linkedMedicationId = linkedMedId,
        linkedSourceType = linkedSource,
        linkedTreatmentId = linkedTreatmentId,
        nombre = nombre,
        marcaComercial = marca,
        cantidad = cantidad,
        purchaseUnit = if (categoria == ShoppingItemCategory.MEDICAMENTO) "caja" else "paquete",
        inventoryUnit = if (categoria == ShoppingItemCategory.MEDICAMENTO) "tableta" else "unidad",
        unitsPerPurchase = if (categoria == ShoppingItemCategory.MEDICAMENTO) 20.0 else 1.0,
        quantityToReceiveInventoryUnits = if (stockConfirmado) cantidad * 20.0 else 0.0,
        precioUnitario = precioUnitario,
        descripcion = descripcion,
        comprado = comprado,
        stockConfirmado = stockConfirmado,
        createdAt = updatedAt - 60_000L,
        updatedAt = updatedAt
    )

    private fun fixtureRecords(): List<ShoppingHistoryRecord> {
        val items = listOf(
            sampleItem(
                id = "i_today_med",
                nombre = "Ácido Acetilsalicílico",
                categoria = ShoppingItemCategory.MEDICAMENTO,
                cantidad = 2.0,
                precioUnitario = 150.0,
                comprado = true,
                stockConfirmado = true,
                updatedAt = epochOf(2026, 12, 23, 10, 0),
                marca = "Bayer",
                descripcion = "Dolor y prevención",
                linkedMedId = "med1",
                linkedSource = "MEDICATION"
            ),
            sampleItem(
                id = "i_week_gen",
                nombre = "Toallas húmedas",
                categoria = ShoppingItemCategory.GENERAL,
                cantidad = 1.0,
                precioUnitario = 220.50,
                comprado = true,
                stockConfirmado = false,
                updatedAt = epochOf(2026, 12, 21, 9, 0), // Monday same ISO week
                descripcion = "Higiene diaria"
            ),
            sampleItem(
                id = "i_month_med",
                nombre = "Losartán 50mg",
                categoria = ShoppingItemCategory.MEDICAMENTO,
                cantidad = 3.0,
                precioUnitario = 400.0,
                comprado = true,
                stockConfirmado = true,
                updatedAt = epochOf(2026, 12, 5, 16, 30),
                linkedMedId = "med2",
                linkedSource = "TREATMENT_MEDICATION",
                linkedTreatmentId = "tr1"
            ),
            sampleItem(
                id = "i_year_gen",
                nombre = "Termómetro digital",
                categoria = ShoppingItemCategory.GENERAL,
                cantidad = 1.0,
                precioUnitario = null,
                comprado = true,
                stockConfirmado = true,
                updatedAt = epochOf(2026, 3, 14, 14, 0)
            ),
            sampleItem(
                id = "i_prev_year",
                nombre = "Jarabe antiguo",
                categoria = ShoppingItemCategory.MEDICAMENTO,
                cantidad = 1.0,
                precioUnitario = 85.0,
                comprado = true,
                stockConfirmado = false,
                updatedAt = epochOf(2025, 11, 20, 8, 0)
            ),
            sampleItem(
                id = "i_pending",
                nombre = "Gasas estériles",
                categoria = ShoppingItemCategory.GENERAL,
                cantidad = 2.0,
                precioUnitario = 75.0,
                comprado = false,
                stockConfirmado = false,
                updatedAt = epochOf(2026, 12, 23, 11, 0)
            )
        )
        val metadata = mapOf(
            "i_today_med" to ShoppingPurchaseMetadata(paymentMethod = "Tarjeta", provider = "Farmacia Carol"),
            "i_week_gen" to ShoppingPurchaseMetadata(paymentMethod = "Efectivo", provider = "Supermercado Nacional"),
            "i_month_med" to ShoppingPurchaseMetadata(
                statusOverride = ShoppingPurchaseStatus.REFUNDED,
                paymentMethod = "Transferencia",
                provider = "Farmacia Carol"
            )
        )
        return ShoppingHistoryPolicy.toRecords(items, metadataByItemId = metadata, zoneId = utc)
    }

    @Test
    fun defaultAllHistoryExcludesUnpurchasedPendingItemsAndSortsNewestFirst() {
        val recs = fixtureRecords()
        val res = ShoppingHistoryPolicy.filterAndSort(recs, ShoppingHistoryFilterState(), today = refToday)
        assertEquals(
            listOf("i_today_med", "i_week_gen", "i_month_med", "i_year_gen", "i_prev_year"),
            res.map { it.item.itemId }
        )
    }

    @Test
    fun datePresetsFilterDayWeekMonthYearAndCustomRangeAccurately() {
        val recs = fixtureRecords()

        val dayRes = ShoppingHistoryPolicy.filterAndSort(
            recs,
            ShoppingHistoryFilterState(datePreset = ShoppingDateFilterPreset.DAY, referenceDateIso = "2026-12-23"),
            today = refToday
        )
        assertEquals(listOf("i_today_med"), dayRes.map { it.item.itemId })

        val weekRes = ShoppingHistoryPolicy.filterAndSort(
            recs,
            ShoppingHistoryFilterState(datePreset = ShoppingDateFilterPreset.WEEK, referenceDateIso = "2026-12-23"),
            today = refToday
        )
        assertEquals(listOf("i_today_med", "i_week_gen"), weekRes.map { it.item.itemId })

        val monthRes = ShoppingHistoryPolicy.filterAndSort(
            recs,
            ShoppingHistoryFilterState(datePreset = ShoppingDateFilterPreset.MONTH, referenceDateIso = "2026-12-23"),
            today = refToday
        )
        assertEquals(listOf("i_today_med", "i_week_gen", "i_month_med"), monthRes.map { it.item.itemId })

        val yearRes = ShoppingHistoryPolicy.filterAndSort(
            recs,
            ShoppingHistoryFilterState(datePreset = ShoppingDateFilterPreset.YEAR, referenceDateIso = "2026-12-23"),
            today = refToday
        )
        assertEquals(listOf("i_today_med", "i_week_gen", "i_month_med", "i_year_gen"), yearRes.map { it.item.itemId })

        val customRes = ShoppingHistoryPolicy.filterAndSort(
            recs,
            ShoppingHistoryFilterState(
                datePreset = ShoppingDateFilterPreset.CUSTOM_RANGE,
                customFromIso = "2026-03-01",
                customToIso = "2026-12-10"
            ),
            today = refToday
        )
        assertEquals(listOf("i_month_med", "i_year_gen"), customRes.map { it.item.itemId })
    }

    @Test
    fun combinableFiltersAndAccentInsensitiveSearchWorkTogether() {
        val recs = fixtureRecords()
        val filter = ShoppingHistoryFilterState(
            query = "acido bayer",
            categoryFilter = ShoppingCategoryFilter.MEDICATION,
            statusFilter = ShoppingHistoryStatusFilter.RECEIVED,
            paymentMethodFilter = "Tarjeta",
            providerFilter = "Carol",
            minPriceText = "250",
            maxPriceText = "350"
        )
        val res = ShoppingHistoryPolicy.filterAndSort(recs, filter, today = refToday)
        assertEquals(listOf("i_today_med"), res.map { it.item.itemId })
        assertEquals(5, filter.activeFilterCount())

        // Unspecified payment method catches legacy items without payment metadata
        val unspecRes = ShoppingHistoryPolicy.filterAndSort(
            recs,
            ShoppingHistoryFilterState(paymentMethodFilter = ShoppingHistoryPolicy.UNSPECIFIED_TOKEN),
            today = refToday
        )
        assertEquals(listOf("i_year_gen", "i_prev_year"), unspecRes.map { it.item.itemId })
    }

    @Test
    fun pendingAndRefundedStatusFiltersAndInvalidBoundsAreHandledSafely() {
        val recs = fixtureRecords()

        val pendingRes = ShoppingHistoryPolicy.filterAndSort(
            recs,
            ShoppingHistoryFilterState(statusFilter = ShoppingHistoryStatusFilter.PENDING),
            today = refToday
        )
        assertEquals(listOf("i_pending"), pendingRes.map { it.item.itemId })

        val refundedRes = ShoppingHistoryPolicy.filterAndSort(
            recs,
            ShoppingHistoryFilterState(statusFilter = ShoppingHistoryStatusFilter.REFUNDED),
            today = refToday
        )
        assertEquals(listOf("i_month_med"), refundedRes.map { it.item.itemId })

        val badPrice = ShoppingHistoryFilterState(minPriceText = "500", maxPriceText = "100")
        assertNotNull(badPrice.priceRangeError())

        val badDate = ShoppingHistoryFilterState(
            datePreset = ShoppingDateFilterPreset.CUSTOM_RANGE,
            customFromIso = "2026-12-25",
            customToIso = "2026-12-10"
        )
        assertNotNull(badDate.dateRangeError())
        assertTrue(ShoppingHistoryPolicy.filterAndSort(recs, badDate, today = refToday).isEmpty())
    }

    @Test
    fun sortingByOldestAndAmountsOrdersRecordsProperly() {
        val recs = fixtureRecords()
        val oldest = ShoppingHistoryPolicy.filterAndSort(
            recs,
            ShoppingHistoryFilterState(sort = ShoppingHistorySort.OLDEST),
            today = refToday
        )
        assertEquals("i_prev_year", oldest.first().item.itemId)

        val highest = ShoppingHistoryPolicy.filterAndSort(
            recs,
            ShoppingHistoryFilterState(sort = ShoppingHistorySort.AMOUNT_DESC),
            today = refToday
        )
        assertEquals("i_month_med", highest.first().item.itemId) // 3 * 400 = 1200
        assertEquals("i_year_gen", highest.last().item.itemId) // null subtotal sinks to bottom

        val lowest = ShoppingHistoryPolicy.filterAndSort(
            recs,
            ShoppingHistoryFilterState(sort = ShoppingHistorySort.AMOUNT_ASC),
            today = refToday
        )
        assertEquals("i_prev_year", lowest.first().item.itemId) // 85.0
        assertEquals("i_year_gen", lowest.last().item.itemId) // null subtotal sinks to bottom
    }

    @Test
    fun exportSelectionRespectsAllThreeScopesAndAuthorizations() {
        val recs = fixtureRecords()
        val authorizedOnly = ShoppingHistoryPolicy.filterAuthorized(recs) { it == "fam1" }
        val filtered = ShoppingHistoryPolicy.filterAndSort(
            authorizedOnly,
            ShoppingHistoryFilterState(categoryFilter = ShoppingCategoryFilter.MEDICATION),
            today = refToday
        )

        val allScope = ShoppingHistoryPolicy.selectForExport(
            allAuthorizedRecords = authorizedOnly,
            filteredRecords = filtered,
            scope = ShoppingExportScope.ALL_HISTORY
        ).getOrThrow()
        assertEquals(5, allScope.size)

        val filteredScope = ShoppingHistoryPolicy.selectForExport(
            allAuthorizedRecords = authorizedOnly,
            filteredRecords = filtered,
            scope = ShoppingExportScope.FILTERED_RESULTS
        ).getOrThrow()
        assertEquals(listOf("i_today_med", "i_month_med", "i_prev_year"), filteredScope.map { it.item.itemId })

        val rangeScope = ShoppingHistoryPolicy.selectForExport(
            allAuthorizedRecords = authorizedOnly,
            filteredRecords = filtered,
            scope = ShoppingExportScope.DATE_RANGE,
            rangeFromIso = "2026-12-01",
            rangeToIso = "2026-12-22"
        ).getOrThrow()
        assertEquals(listOf("i_week_gen", "i_month_med"), rangeScope.map { it.item.itemId })

        val invalidRange = ShoppingHistoryPolicy.selectForExport(
            allAuthorizedRecords = authorizedOnly,
            filteredRecords = filtered,
            scope = ShoppingExportScope.DATE_RANGE,
            rangeFromIso = "2026-12-22",
            rangeToIso = "2026-12-01"
        )
        assertTrue(invalidRange.isFailure)
    }

    @Test
    fun txtAndJsonExportersProduceAccurateSummaryAndEscapedRelations() {
        val tricky = sampleItem(
            id = "i_esc",
            nombre = "Crema \"Extra\"\nSuave",
            categoria = ShoppingItemCategory.MEDICAMENTO,
            cantidad = 2.0,
            precioUnitario = 125.5,
            comprado = true,
            stockConfirmado = true,
            updatedAt = epochOf(2026, 12, 23, 15, 0),
            descripcion = "Usar en\\zona seca\t2 veces",
            linkedMedId = "med_99",
            linkedSource = "TREATMENT_MEDICATION",
            linkedTreatmentId = "treat_77"
        )
        val recs = ShoppingHistoryPolicy.toRecords(
            listOf(tricky),
            mapOf("i_esc" to ShoppingPurchaseMetadata(paymentMethod = "Tarjeta", provider = "Farmacia \"Central\"")),
            zoneId = utc
        )
        val summary = ShoppingHistoryPolicy.summarize(recs)
        assertEquals(251.0, summary.totalAmount, 0.001)
        assertEquals(251.0, summary.averageTicket, 0.001)

        val txt = ShoppingHistoryExportEngine.formatAsTxt(
            records = recs,
            summary = summary,
            scopeLabel = "Resultados filtrados",
            filterSummary = "Categoría: Medicamentos",
            exportedAtMillis = epochOf(2026, 12, 23, 16, 0),
            zoneId = utc
        )
        assertTrue(txt.contains("MEDFAMILY - HISTORIAL DE COMPRAS"))
        assertTrue(txt.contains("RD$251.00"))
        assertTrue(txt.contains("Tarjeta"))
        assertTrue(txt.contains("Farmacia \"Central\""))

        val json = ShoppingHistoryExportEngine.formatAsJson(
            records = recs,
            summary = summary,
            scopeLabel = "Resultados filtrados",
            filterSummary = "Categoría: Medicamentos",
            exportedAtMillis = epochOf(2026, 12, 23, 16, 0),
            zoneId = utc
        )
        assertTrue(json.contains("\"schema\": \"medfamily.shopping_history.v1\""))
        assertTrue(json.contains("\"nombre\": \"Crema \\\"Extra\\\"\\nSuave\""))
        assertTrue(json.contains("\"descripcion\": \"Usar en\\\\zona seca\\t2 veces\""))
        assertTrue(json.contains("\"linkedMedicationId\": \"med_99\""))
        assertTrue(json.contains("\"linkedTreatmentId\": \"treat_77\""))
        assertTrue(json.contains("\"metodoPago\": \"Tarjeta\""))
        assertTrue(json.contains("\"proveedor\": \"Farmacia \\\"Central\\\"\""))
        assertTrue(json.contains("\"subtotal\": 251.00"))
    }
}
