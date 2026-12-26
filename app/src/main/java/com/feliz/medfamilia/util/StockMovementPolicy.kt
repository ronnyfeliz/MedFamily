package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.StockMovement
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

enum class StockMovementCategory(
    val key: String,
    val label: String
) {
    ENTRADA("ENTRADA", "Entrada"),
    SALIDA("SALIDA", "Salida"),
    ELIMINACION("ELIMINACION", "Eliminación")
}

enum class StockMovementTypeFilter(val label: String) {
    ALL("Todos"),
    ENTRADA("Entradas"),
    SALIDA("Salidas"),
    AJUSTE("Ajustes"),
    TRANSFERENCIA("Transferencias"),
    DEVOLUCION("Devoluciones"),
    ELIMINACION("Eliminaciones")
}

enum class StockMovementDatePreset(val label: String) {
    ALL("Todas las fechas"),
    TODAY("Hoy"),
    LAST_7_DAYS("Últimos 7 días"),
    LAST_30_DAYS("Últimos 30 días"),
    CUSTOM("Rango personalizado")
}

data class StockMovementFilter(
    val query: String = "",
    val category: StockMovementCategory? = null,
    val typeFilter: StockMovementTypeFilter = StockMovementTypeFilter.ALL,
    val datePreset: StockMovementDatePreset = StockMovementDatePreset.ALL,
    val itemType: String? = null, // null = todos, "MEDICATION", "SUPPLY"
    val medicationName: String = "",
    val userName: String = "",
    val scopeFilter: String = "", // "" = todos, "__PERSONAL__" = personal, o familyId
    val reasonFilter: String = "",
    val startDate: String? = null,
    val endDate: String? = null
)

data class StockMovementSummary(
    val total: Int = 0,
    val entradas: Int = 0,
    val salidas: Int = 0,
    val eliminaciones: Int = 0
)

/**
 * Políticas puras JVM para clasificación, ordenamiento cronológico,
 * filtrado y formato legible del historial de movimientos de Stock.
 */
object StockMovementPolicy {

    const val SCOPE_PERSONAL = "__PERSONAL__"
    private val isoDateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val displayDateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun resolveProductCode(movement: StockMovement): String = when {
        movement.supplyId.isNotBlank() -> movement.supplyId
        movement.medicationId.isNotBlank() -> movement.medicationId
        else -> movement.movementId
    }

    fun matchesTypeFilter(movement: StockMovement, typeFilter: StockMovementTypeFilter): Boolean {
        if (typeFilter == StockMovementTypeFilter.ALL) return true
        val cat = resolveCategory(movement)
        val action = movement.accion.trim().lowercase(Locale.ROOT)
        return when (typeFilter) {
            StockMovementTypeFilter.ALL -> true
            StockMovementTypeFilter.ENTRADA -> cat == StockMovementCategory.ENTRADA
            StockMovementTypeFilter.SALIDA -> cat == StockMovementCategory.SALIDA
            StockMovementTypeFilter.ELIMINACION -> cat == StockMovementCategory.ELIMINACION
            StockMovementTypeFilter.AJUSTE ->
                action.contains("ajuste") || action == "disponibilidad"
            StockMovementTypeFilter.TRANSFERENCIA ->
                action.contains("transfer") ||
                    action.contains("desvincul") ||
                    action.contains("unlink")
            StockMovementTypeFilter.DEVOLUCION ->
                action in setOf("reversion", "reversion_uso", "restauracion") ||
                    action.contains("devol") ||
                    movement.revertsMovementId.isNotBlank()
        }
    }

    fun resolveDateBounds(
        filter: StockMovementFilter,
        today: LocalDate = LocalDate.now()
    ): Pair<String?, String?> = when (filter.datePreset) {
        StockMovementDatePreset.TODAY -> {
            val iso = today.format(isoDateFormatter)
            iso to iso
        }
        StockMovementDatePreset.LAST_7_DAYS -> {
            today.minusDays(6).format(isoDateFormatter) to today.format(isoDateFormatter)
        }
        StockMovementDatePreset.LAST_30_DAYS -> {
            today.minusDays(29).format(isoDateFormatter) to today.format(isoDateFormatter)
        }
        StockMovementDatePreset.ALL,
        StockMovementDatePreset.CUSTOM -> {
            val s = filter.startDate?.trim()?.takeIf { it.isNotBlank() }?.let(::normalizeIsoDate)
            val e = filter.endDate?.trim()?.takeIf { it.isNotBlank() }?.let(::normalizeIsoDate)
            s to e
        }
    }

    fun dateRangeError(filter: StockMovementFilter): String? {
        if (filter.datePreset == StockMovementDatePreset.TODAY ||
            filter.datePreset == StockMovementDatePreset.LAST_7_DAYS ||
            filter.datePreset == StockMovementDatePreset.LAST_30_DAYS
        ) return null
        val s = filter.startDate?.trim()?.takeIf { it.isNotBlank() }?.let(::normalizeIsoDate)
        val e = filter.endDate?.trim()?.takeIf { it.isNotBlank() }?.let(::normalizeIsoDate)
        if (s != null && e != null && s > e) {
            return "La fecha inicial no puede ser posterior a la fecha final."
        }
        return null
    }

    fun activeAdvancedFilterCount(filter: StockMovementFilter): Int {
        var count = 0
        if (filter.typeFilter != StockMovementTypeFilter.ALL) count++
        if (filter.medicationName.isNotBlank()) count++
        if (filter.userName.isNotBlank()) count++
        if (filter.scopeFilter.isNotBlank()) count++
        if (filter.reasonFilter.isNotBlank()) count++
        if (filter.datePreset in setOf(
                StockMovementDatePreset.TODAY,
                StockMovementDatePreset.LAST_7_DAYS,
                StockMovementDatePreset.LAST_30_DAYS
            ) || !filter.startDate.isNullOrBlank() || !filter.endDate.isNullOrBlank()
        ) count++
        return count
    }

    fun hasAnyFilter(filter: StockMovementFilter): Boolean = filter != StockMovementFilter()

    fun resolveScopeLabel(
        familyId: String,
        familyNames: Map<String, String> = emptyMap()
    ): String = if (familyId.isBlank()) {
        "Personal"
    } else {
        "Familia: ${familyNames[familyId]?.takeIf { it.isNotBlank() } ?: familyId}"
    }

    fun uniqueScopes(
        movements: List<StockMovement>,
        familyNames: Map<String, String> = emptyMap()
    ): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        if (movements.any { it.familyId.isBlank() }) {
            out += SCOPE_PERSONAL to "Personal"
        }
        movements.map { it.familyId }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedBy { (familyNames[it] ?: it).lowercase(Locale.ROOT) }
            .forEach { fid ->
                out += fid to resolveScopeLabel(fid, familyNames)
            }
        return out
    }

    fun uniqueReasons(movements: List<StockMovement>): List<String> =
        movements.map { actionDisplayTitle(it) }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sortedBy { it.lowercase(Locale.ROOT) }

    fun describeFilters(
        filter: StockMovementFilter,
        familyNames: Map<String, String> = emptyMap(),
        today: LocalDate = LocalDate.now()
    ): String {
        val parts = mutableListOf<String>()
        if (filter.query.isNotBlank()) {
            parts += "Búsqueda: \"${filter.query.trim()}\""
        }
        if (filter.category != null) {
            parts += "Categoría: ${filter.category.label}"
        }
        if (filter.typeFilter != StockMovementTypeFilter.ALL) {
            parts += "Tipo: ${filter.typeFilter.label}"
        }
        if (!filter.itemType.isNullOrBlank()) {
            parts += if (filter.itemType.equals(MedicalSupplyPolicy.ITEM_TYPE_SUPPLY, true)) {
                "Elemento: Insumos"
            } else {
                "Elemento: Medicamentos"
            }
        }
        val (fromIso, toIso) = resolveDateBounds(filter, today)
        if (filter.datePreset in setOf(
                StockMovementDatePreset.TODAY,
                StockMovementDatePreset.LAST_7_DAYS,
                StockMovementDatePreset.LAST_30_DAYS
            )
        ) {
            val fromDisp = fromIso?.let { LocalDate.parse(it, isoDateFormatter).format(displayDateFormatter) }
            val toDisp = toIso?.let { LocalDate.parse(it, isoDateFormatter).format(displayDateFormatter) }
            parts += if (fromDisp == toDisp) "Fecha: ${filter.datePreset.label} ($fromDisp)"
            else "Fecha: ${filter.datePreset.label} ($fromDisp – $toDisp)"
        } else if (fromIso != null || toIso != null) {
            val fromDisp = fromIso?.let { LocalDate.parse(it, isoDateFormatter).format(displayDateFormatter) }
            val toDisp = toIso?.let { LocalDate.parse(it, isoDateFormatter).format(displayDateFormatter) }
            parts += when {
                fromDisp != null && toDisp != null -> "Fechas: $fromDisp – $toDisp"
                fromDisp != null -> "Desde: $fromDisp"
                else -> "Hasta: $toDisp"
            }
        }
        if (filter.medicationName.isNotBlank()) parts += "Producto: ${filter.medicationName}"
        if (filter.userName.isNotBlank()) parts += "Usuario: ${filter.userName}"
        if (filter.scopeFilter.isNotBlank()) {
            val scopeText = if (filter.scopeFilter == SCOPE_PERSONAL) "Personal"
            else resolveScopeLabel(filter.scopeFilter, familyNames)
            parts += "Ámbito: $scopeText"
        }
        if (filter.reasonFilter.isNotBlank()) parts += "Motivo: ${filter.reasonFilter}"
        return if (parts.isEmpty()) "Sin filtros (historial completo autorizado)" else parts.joinToString(" · ")
    }

    fun resolveCategory(movement: StockMovement): StockMovementCategory {
        val explicit = movement.tipoMovimiento.trim().uppercase(Locale.ROOT)
        when (explicit) {
            "ENTRADA" -> return StockMovementCategory.ENTRADA
            "SALIDA" -> return StockMovementCategory.SALIDA
            "ELIMINACION", "ELIMINACIÓN" -> return StockMovementCategory.ELIMINACION
        }

        val action = movement.accion.trim().lowercase(Locale.ROOT)
        if (
            action.contains("elimin") ||
            action.contains("archiv") ||
            action.contains("delete") ||
            action.contains("unlink") ||
            action.contains("desvinc") ||
            action == "baja"
        ) {
            return StockMovementCategory.ELIMINACION
        }

        val prevNumeric = movement.estadoAnterior.trim().replace(",", ".").toDoubleOrNull()
        val nextNumeric = movement.estadoNuevo.trim().replace(",", ".").toDoubleOrNull()
        if (prevNumeric != null && nextNumeric != null) {
            if (nextNumeric > prevNumeric + 1e-6) return StockMovementCategory.ENTRADA
            if (nextNumeric < prevNumeric - 1e-6) return StockMovementCategory.SALIDA
        }

        if (
            action in setOf(
                "entrada",
                "alta",
                "alta_insumo",
                "creacion",
                "reposicion",
                "reposicion_insumo",
                "compra_recibida",
                "restauracion",
                "reversion",
                "reversion_uso"
            )
        ) {
            return StockMovementCategory.ENTRADA
        }

        if (
            action in setOf(
                "salida",
                "consumo",
                "uso_insumo",
                "descuento",
                "marcado_no_tomado",
                "no_tomado"
            ) || action.startsWith("consumo")
        ) {
            return StockMovementCategory.SALIDA
        }

        if (movement.cantidadModificada < 0.0) {
            return StockMovementCategory.SALIDA
        }
        return StockMovementCategory.ENTRADA
    }

    fun movementEpochMillis(movement: StockMovement): Long {
        if (movement.timestampMillis > 0L) return movement.timestampMillis
        val dateStr = movement.fecha.trim()
        val date = runCatching { LocalDate.parse(dateStr, isoDateFormatter) }.getOrNull() ?: return 0L
        val time = parseFlexibleTime(movement.hora.trim()) ?: LocalTime.MIDNIGHT
        return runCatching {
            LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrDefault(0L)
    }

    private fun parseFlexibleTime(raw: String): LocalTime? {
        if (raw.isBlank()) return null
        val normalized = raw.trim()
        val patterns = listOf("H:mm", "HH:mm", "H:mm:ss", "HH:mm:ss")
        for (pattern in patterns) {
            val parsed = runCatching { LocalTime.parse(normalized, DateTimeFormatter.ofPattern(pattern)) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    fun sortNewestFirst(movements: List<StockMovement>): List<StockMovement> {
        return movements.sortedWith(
            compareByDescending<StockMovement> { movementEpochMillis(it) }
                .thenByDescending { it.fecha }
                .thenByDescending { it.hora }
                .thenByDescending { it.movementId }
        )
    }

    fun filterAndSort(
        movements: List<StockMovement>,
        filter: StockMovementFilter,
        today: LocalDate = LocalDate.now(),
        familyNames: Map<String, String> = emptyMap()
    ): List<StockMovement> {
        if (dateRangeError(filter) != null) return emptyList()
        val query = ListOrganizationEngine.normalizeText(filter.query)
        val queryTokens = if (query.isBlank()) emptyList() else query.split(Regex("\\s+")).filter { it.isNotBlank() }
        val medFilter = filter.medicationName.trim().lowercase(Locale.ROOT)
        val userFilter = filter.userName.trim().lowercase(Locale.ROOT)
        val reasonFilter = ListOrganizationEngine.normalizeText(filter.reasonFilter)
        val (startDate, endDate) = resolveDateBounds(filter, today)

        val filtered = movements.filter { mov ->
            if (filter.category != null && resolveCategory(mov) != filter.category) {
                return@filter false
            }
            if (!matchesTypeFilter(mov, filter.typeFilter)) {
                return@filter false
            }
            if (!filter.itemType.isNullOrBlank()) {
                val effectiveType = mov.itemType.ifBlank { MedicalSupplyPolicy.ITEM_TYPE_MEDICATION }
                if (!effectiveType.equals(filter.itemType, ignoreCase = true)) {
                    return@filter false
                }
            }
            if (medFilter.isNotBlank() && mov.medicationName.trim().lowercase(Locale.ROOT) != medFilter) {
                return@filter false
            }
            if (userFilter.isNotBlank()) {
                val displayUser = UserDisplayNameResolver.resolveDisplayName(mov.usuarioResponsable, mov.userId)
                val matchRaw = mov.usuarioResponsable.trim().lowercase(Locale.ROOT) == userFilter
                val matchDisplay = displayUser.trim().lowercase(Locale.ROOT) == userFilter
                if (!matchRaw && !matchDisplay) return@filter false
            }
            if (filter.scopeFilter.isNotBlank()) {
                val matchScope = if (filter.scopeFilter == SCOPE_PERSONAL) {
                    mov.familyId.isBlank()
                } else {
                    mov.familyId == filter.scopeFilter
                }
                if (!matchScope) return@filter false
            }
            if (reasonFilter.isNotBlank()) {
                val reasonHay = ListOrganizationEngine.normalizeText(
                    "${actionDisplayTitle(mov)} ${mov.observaciones}"
                )
                if (!reasonHay.contains(reasonFilter)) return@filter false
            }
            val fechaNorm = normalizeIsoDate(mov.fecha)
            if (startDate != null && (fechaNorm == null || fechaNorm < startDate)) {
                return@filter false
            }
            if (endDate != null && (fechaNorm == null || fechaNorm > endDate)) {
                return@filter false
            }
            if (queryTokens.isNotEmpty()) {
                val scopeLabel = resolveScopeLabel(mov.familyId, familyNames)
                val code = resolveProductCode(mov)
                val haystack = ListOrganizationEngine.normalizeText(
                    buildString {
                        append(mov.medicationName).append(' ')
                        append(code).append(' ')
                        append(mov.movementId).append(' ')
                        append(mov.observaciones).append(' ')
                        append(mov.usuarioResponsable).append(' ')
                        append(scopeLabel).append(' ')
                        append(actionDisplayTitle(mov))
                    }
                )
                if (!queryTokens.all { haystack.contains(it) }) return@filter false
            }
            true
        }
        return sortNewestFirst(filtered)
    }

    fun normalizeIsoDate(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        return runCatching {
            LocalDate.parse(trimmed, isoDateFormatter).format(isoDateFormatter)
        }.getOrElse {
            runCatching {
                LocalDate.parse(trimmed, displayDateFormatter).format(isoDateFormatter)
            }.getOrNull()
        }
    }

    fun summarize(movements: List<StockMovement>): StockMovementSummary {
        var entradas = 0
        var salidas = 0
        var eliminaciones = 0
        movements.forEach { mov ->
            when (resolveCategory(mov)) {
                StockMovementCategory.ENTRADA -> entradas++
                StockMovementCategory.SALIDA -> salidas++
                StockMovementCategory.ELIMINACION -> eliminaciones++
            }
        }
        return StockMovementSummary(
            total = movements.size,
            entradas = entradas,
            salidas = salidas,
            eliminaciones = eliminaciones
        )
    }

    fun formatQuantityDelta(movement: StockMovement): String {
        val qty = abs(movement.cantidadModificada)
        val formatted = formatNumber(qty)
        if (qty <= 0.0) return "0"
        return when (resolveCategory(movement)) {
            StockMovementCategory.ENTRADA -> "+$formatted"
            StockMovementCategory.SALIDA -> "-$formatted"
            StockMovementCategory.ELIMINACION -> "-$formatted"
        }
    }

    fun formatNumber(value: Double): String {
        val rounded = kotlin.math.round(value * 100.0) / 100.0
        return if (abs(rounded - rounded.toLong().toDouble()) < 0.0001) {
            rounded.toLong().toString()
        } else {
            rounded.toString()
        }
    }

    fun formatDateTimeLabel(movement: StockMovement): String {
        val iso = normalizeIsoDate(movement.fecha)
        val dateText = if (iso != null) {
            runCatching { LocalDate.parse(iso, isoDateFormatter).format(displayDateFormatter) }
                .getOrDefault(movement.fecha)
        } else {
            movement.fecha.ifBlank { "Sin fecha" }
        }
        val hora = movement.hora.trim().ifBlank { "--:--" }
        return "$dateText · $hora"
    }

    fun actionDisplayTitle(movement: StockMovement): String {
        val action = movement.accion.trim().lowercase(Locale.ROOT)
        return when (action) {
            "alta", "creacion", "entrada" -> "Alta / Entrada en inventario"
            "alta_insumo" -> "Alta de insumo en inventario"
            "uso_insumo" -> "Uso de insumo"
            "reposicion_insumo" -> "Reposición de insumo"
            "reversion_uso" -> "Deshacer uso de insumo"
            "archivo_insumo" -> "Insumo archivado"
            "reposicion", "compra_recibida" -> "Reposición de inventario"
            "restauracion" -> "Restauración en inventario"
            "consumo" -> "Salida por consumo de dosis"
            "reversion" -> "Entrada por reversión de toma"
            "no_tomado", "marcado_no_tomado" -> "Marcado como no tomado"
            "ajuste_manual" -> when (resolveCategory(movement)) {
                StockMovementCategory.ENTRADA -> "Entrada por ajuste de stock"
                StockMovementCategory.SALIDA -> "Salida por descuento de stock"
                StockMovementCategory.ELIMINACION -> "Eliminación de inventario"
            }
            "disponibilidad" -> when (resolveCategory(movement)) {
                StockMovementCategory.ENTRADA -> "Activación de disponibilidad"
                else -> "Agotamiento / sin stock"
            }
            "eliminacion", "soft_delete" -> "Eliminación de inventario"
            "desvinculacion_tratamiento", "unlink_treatment_medication" -> "Eliminación de tratamiento"
            else -> when (resolveCategory(movement)) {
                StockMovementCategory.ENTRADA -> "Entrada de stock"
                StockMovementCategory.SALIDA -> "Salida de stock"
                StockMovementCategory.ELIMINACION -> "Eliminación de inventario"
            }
        }
    }

    fun uniqueMedicationNames(movements: List<StockMovement>): List<String> {
        return movements.mapNotNull { it.medicationName.trim().takeIf { name -> name.isNotBlank() } }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sortedBy { it.lowercase(Locale.ROOT) }
    }

    fun uniqueUserNames(movements: List<StockMovement>): List<String> {
        return movements.mapNotNull { it.usuarioResponsable.trim().takeIf { u -> u.isNotBlank() } }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sortedBy { it.lowercase(Locale.ROOT) }
    }
}
