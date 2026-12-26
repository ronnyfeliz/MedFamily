package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.StockMovement
import org.junit.Assert.assertEquals
import org.junit.Test

class StockMovementPolicyTest {

    @Test
    fun `resolveCategory classifies explicit and legacy stock movements accurately`() {
        val explicitIn = StockMovement(movementId = "1", tipoMovimiento = "ENTRADA", accion = "entrada")
        val explicitOut = StockMovement(movementId = "2", tipoMovimiento = "SALIDA", accion = "consumo")
        val explicitDel = StockMovement(movementId = "3", tipoMovimiento = "ELIMINACION", accion = "eliminacion")
        val legacyConsumo = StockMovement(movementId = "4", accion = "consumo", cantidadModificada = -2.0)
        val legacyReversion = StockMovement(movementId = "5", accion = "reversion", cantidadModificada = 2.0)
        val legacyAjusteNeg = StockMovement(
            movementId = "6",
            accion = "ajuste_manual",
            estadoAnterior = "20",
            estadoNuevo = "12",
            cantidadModificada = 8.0
        )
        val legacyAjustePos = StockMovement(
            movementId = "7",
            accion = "ajuste_manual",
            estadoAnterior = "12",
            estadoNuevo = "30",
            cantidadModificada = 18.0
        )
        val legacyUnlink = StockMovement(movementId = "8", accion = "unlink_treatment_medication")

        assertEquals(StockMovementCategory.ENTRADA, StockMovementPolicy.resolveCategory(explicitIn))
        assertEquals(StockMovementCategory.SALIDA, StockMovementPolicy.resolveCategory(explicitOut))
        assertEquals(StockMovementCategory.ELIMINACION, StockMovementPolicy.resolveCategory(explicitDel))
        assertEquals(StockMovementCategory.SALIDA, StockMovementPolicy.resolveCategory(legacyConsumo))
        assertEquals(StockMovementCategory.ENTRADA, StockMovementPolicy.resolveCategory(legacyReversion))
        assertEquals(StockMovementCategory.SALIDA, StockMovementPolicy.resolveCategory(legacyAjusteNeg))
        assertEquals(StockMovementCategory.ENTRADA, StockMovementPolicy.resolveCategory(legacyAjustePos))
        assertEquals(StockMovementCategory.ELIMINACION, StockMovementPolicy.resolveCategory(legacyUnlink))
    }

    @Test
    fun `sortNewestFirst orders by timestampMillis and handles single-digit hour fallback`() {
        val mMorning = StockMovement(movementId = "m1", fecha = "2026-12-15", hora = "8:05")
        val mMidday = StockMovement(movementId = "m2", fecha = "2026-12-15", hora = "10:15")
        val mExplicitLatest = StockMovement(
            movementId = "m3",
            fecha = "2026-12-15",
            hora = "10:15",
            timestampMillis = 9_999_999_999_999L
        )
        val mOlderDay = StockMovement(movementId = "m0", fecha = "2026-12-14", hora = "23:50")

        val sorted = StockMovementPolicy.sortNewestFirst(listOf(mOlderDay, mMorning, mExplicitLatest, mMidday))
        assertEquals(listOf("m3", "m2", "m1", "m0"), sorted.map { it.movementId })
    }

    @Test
    fun `filterAndSort filters by category medication user date range and query`() {
        val movements = listOf(
            StockMovement(
                movementId = "a",
                medicationName = "Paracetamol 500mg",
                tipoMovimiento = "ENTRADA",
                accion = "alta",
                cantidadModificada = 20.0,
                usuarioResponsable = "Ana Lopez",
                fecha = "2026-12-10",
                hora = "09:00",
                timestampMillis = 1000L,
                observaciones = "Registro inicial en farmacia"
            ),
            StockMovement(
                movementId = "b",
                medicationName = "Paracetamol 500mg",
                tipoMovimiento = "SALIDA",
                accion = "consumo",
                cantidadModificada = 2.0,
                usuarioResponsable = "Carlos Ruiz",
                fecha = "2026-12-12",
                hora = "08:30",
                timestampMillis = 2000L,
                observaciones = "Dosis tomada"
            ),
            StockMovement(
                movementId = "c",
                medicationName = "Vitamina B12",
                tipoMovimiento = "ELIMINACION",
                accion = "eliminacion",
                cantidadModificada = 10.0,
                usuarioResponsable = "Ana Lopez",
                fecha = "2026-12-15",
                hora = "18:00",
                timestampMillis = 3000L,
                observaciones = "Eliminado por cambio médico"
            )
        )

        val summary = StockMovementPolicy.summarize(movements)
        assertEquals(StockMovementSummary(total = 3, entradas = 1, salidas = 1, eliminaciones = 1), summary)

        val byCategory = StockMovementPolicy.filterAndSort(
            movements,
            StockMovementFilter(category = StockMovementCategory.ELIMINACION)
        )
        assertEquals(listOf("c"), byCategory.map { it.movementId })

        val byDateAndMed = StockMovementPolicy.filterAndSort(
            movements,
            StockMovementFilter(
                medicationName = "Paracetamol 500mg",
                startDate = "2026-12-11",
                endDate = "2026-12-15"
            )
        )
        assertEquals(listOf("b"), byDateAndMed.map { it.movementId })

        val byUserAndQuery = StockMovementPolicy.filterAndSort(
            movements,
            StockMovementFilter(userName = "Ana Lopez", query = "farmacia")
        )
        assertEquals(listOf("a"), byUserAndQuery.map { it.movementId })

        assertEquals(listOf("Paracetamol 500mg", "Vitamina B12"), StockMovementPolicy.uniqueMedicationNames(movements))
        assertEquals(listOf("Ana Lopez", "Carlos Ruiz"), StockMovementPolicy.uniqueUserNames(movements))
    }

    @Test
    fun `formatQuantityDelta formats positive entries negative exits deletions and zero`() {
        assertEquals("+10", StockMovementPolicy.formatQuantityDelta(StockMovement(tipoMovimiento = "ENTRADA", cantidadModificada = 10.0)))
        assertEquals("-2.5", StockMovementPolicy.formatQuantityDelta(StockMovement(tipoMovimiento = "SALIDA", cantidadModificada = 2.5)))
        assertEquals("-15", StockMovementPolicy.formatQuantityDelta(StockMovement(tipoMovimiento = "ELIMINACION", cantidadModificada = 15.0)))
        assertEquals("0", StockMovementPolicy.formatQuantityDelta(StockMovement(tipoMovimiento = "SALIDA", cantidadModificada = 0.0)))
    }

    @Test
    fun `advanced filters combine date presets type scope reason and code search`() {
        val today = java.time.LocalDate.of(2026, 12, 23)
        val movements = listOf(
            StockMovement(
                movementId = "mv1",
                familyId = "fam_a",
                medicationId = "MED-001",
                medicationName = "Ácido Fólico",
                tipoMovimiento = "ENTRADA",
                accion = "ajuste_manual",
                cantidadModificada = 5.0,
                estadoAnterior = "10",
                estadoNuevo = "15",
                usuarioResponsable = "Ronny Feliz",
                fecha = "2026-12-23",
                hora = "09:00",
                observaciones = "Ajuste por conteo físico"
            ),
            StockMovement(
                movementId = "mv2",
                familyId = "",
                medicationId = "MED-002",
                medicationName = "Omeprazol",
                tipoMovimiento = "ENTRADA",
                accion = "reversion_uso",
                itemType = "SUPPLY",
                supplyId = "SUP-900",
                unit = "unidad",
                cantidadModificada = 1.0,
                estadoAnterior = "3",
                estadoNuevo = "4",
                usuarioResponsable = "María Pérez",
                fecha = "2026-12-18", // 5 días atrás
                hora = "11:00",
                observaciones = "Devolución por error"
            ),
            StockMovement(
                movementId = "mv3",
                familyId = "fam_a",
                medicationId = "MED-003",
                medicationName = "Losartán",
                tipoMovimiento = "ELIMINACION",
                accion = "unlink_treatment_medication",
                cantidadModificada = 0.0,
                usuarioResponsable = "Ronny Feliz",
                fecha = "2026-12-01", // 22 días atrás
                hora = "16:30",
                observaciones = "Desvinculado del tratamiento"
            ),
            StockMovement(
                movementId = "mv4",
                familyId = "fam_b",
                medicationId = "MED-004",
                medicationName = "Ibuprofeno",
                tipoMovimiento = "SALIDA",
                accion = "consumo",
                cantidadModificada = 2.0,
                usuarioResponsable = "Carlos Gómez",
                fecha = "2026-10-15", // > 30 días
                hora = "08:00",
                observaciones = "Dosis tomada"
            )
        )
        val famNames = mapOf("fam_a" to "Familia Feliz", "fam_b" to "Familia Norte")

        assertEquals(
            listOf("mv1"),
            StockMovementPolicy.filterAndSort(
                movements,
                StockMovementFilter(datePreset = StockMovementDatePreset.TODAY),
                today = today,
                familyNames = famNames
            ).map { it.movementId }
        )
        assertEquals(
            listOf("mv1", "mv2"),
            StockMovementPolicy.filterAndSort(
                movements,
                StockMovementFilter(datePreset = StockMovementDatePreset.LAST_7_DAYS),
                today = today,
                familyNames = famNames
            ).map { it.movementId }
        )
        assertEquals(
            listOf("mv1", "mv2", "mv3"),
            StockMovementPolicy.filterAndSort(
                movements,
                StockMovementFilter(datePreset = StockMovementDatePreset.LAST_30_DAYS),
                today = today,
                familyNames = famNames
            ).map { it.movementId }
        )
        assertEquals(
            listOf("mv1"),
            StockMovementPolicy.filterAndSort(
                movements,
                StockMovementFilter(
                    typeFilter = StockMovementTypeFilter.AJUSTE,
                    scopeFilter = "fam_a",
                    reasonFilter = "conteo fisico",
                    query = "MED-001"
                ),
                today = today,
                familyNames = famNames
            ).map { it.movementId }
        )
        assertEquals(
            listOf("mv2"),
            StockMovementPolicy.filterAndSort(
                movements,
                StockMovementFilter(
                    typeFilter = StockMovementTypeFilter.DEVOLUCION,
                    scopeFilter = StockMovementPolicy.SCOPE_PERSONAL,
                    query = "sup-900"
                ),
                today = today,
                familyNames = famNames
            ).map { it.movementId }
        )
        assertEquals(
            listOf("mv3"),
            StockMovementPolicy.filterAndSort(
                movements,
                StockMovementFilter(typeFilter = StockMovementTypeFilter.TRANSFERENCIA),
                today = today,
                familyNames = famNames
            ).map { it.movementId }
        )

        // Rango de fechas invertido devuelve vacío y reporta error
        val badRange = StockMovementFilter(
            datePreset = StockMovementDatePreset.CUSTOM,
            startDate = "2026-12-20",
            endDate = "2026-12-10"
        )
        assertEquals(true, StockMovementPolicy.dateRangeError(badRange) != null)
        assertEquals(emptyList<String>(), StockMovementPolicy.filterAndSort(movements, badRange, today).map { it.movementId })

        // Export TXT respeta exactamente los movimientos filtrados y conserva todos los campos
        val filteredForExport = StockMovementPolicy.filterAndSort(
            movements,
            StockMovementFilter(scopeFilter = "fam_a", typeFilter = StockMovementTypeFilter.AJUSTE),
            today = today,
            familyNames = famNames
        )
        val filterDesc = StockMovementPolicy.describeFilters(
            StockMovementFilter(scopeFilter = "fam_a", typeFilter = StockMovementTypeFilter.AJUSTE),
            familyNames = famNames,
            today = today
        )
        val txt = StockMovementExportEngine.formatAsTxt(
            movements = filteredForExport,
            filterDescription = filterDesc,
            familyNames = famNames,
            exportedAtMillis = 1_798_000_000_000L,
            zoneId = java.time.ZoneOffset.UTC
        )
        assertEquals(true, txt.contains("HISTORIAL DE MOVIMIENTOS DE INVENTARIO"))
        assertEquals(true, txt.contains("Total de movimientos exportados: 1"))
        assertEquals(true, txt.contains("Ácido Fólico"))
        assertEquals(true, txt.contains("MED-001"))
        assertEquals(true, txt.contains("Familia Feliz"))
        assertEquals(true, txt.contains("Ajuste por conteo físico"))
        assertEquals(false, txt.contains("Omeprazol"))
        assertEquals(false, txt.contains("Ibuprofeno"))

        // Sin filtros exporta el historial completo recibido (escenario B)
        val txtAll = StockMovementExportEngine.formatAsTxt(
            movements = StockMovementPolicy.filterAndSort(movements, StockMovementFilter(), today, famNames),
            filterDescription = StockMovementPolicy.describeFilters(StockMovementFilter(), famNames, today),
            familyNames = famNames,
            exportedAtMillis = 1_798_000_000_000L,
            zoneId = java.time.ZoneOffset.UTC
        )
        assertEquals(true, txtAll.contains("Total de movimientos exportados: 4"))
        assertEquals(true, txtAll.contains("Sin filtros (historial completo autorizado)"))
    }
}
