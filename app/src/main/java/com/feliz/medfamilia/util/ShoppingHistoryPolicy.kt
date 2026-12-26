package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ShoppingItemCategory
import com.feliz.medfamilia.data.model.ShoppingListItem
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

enum class ShoppingDateFilterPreset(val label: String) {
    ALL("Todas las fechas"),
    DAY("Día"),
    WEEK("Semana"),
    MONTH("Mes"),
    YEAR("Año"),
    CUSTOM_RANGE("Rango personalizado")
}

enum class ShoppingPurchaseStatus(val label: String, val code: String) {
    RECEIVED("Recibida en stock", "RECIBIDA"),
    PURCHASED("Comprada", "COMPRADA"),
    PENDING("Pendiente", "PENDIENTE"),
    CANCELLED("Cancelada", "CANCELADA"),
    REFUNDED("Reembolsada", "REEMBOLSADA")
}

enum class ShoppingHistoryStatusFilter(val label: String) {
    ALL("Todas (historial)"),
    RECEIVED("Recibidas en stock"),
    PURCHASED("Compradas sin recibir"),
    PENDING("Pendientes"),
    CANCELLED("Canceladas"),
    REFUNDED("Reembolsadas")
}

enum class ShoppingCategoryFilter(val label: String) {
    ALL("Todas"),
    MEDICATION("Medicamentos"),
    GENERAL("Productos habituales")
}

enum class ShoppingHistorySort(val label: String) {
    NEWEST("Más recientes"),
    OLDEST("Más antiguos"),
    AMOUNT_DESC("Mayor importe"),
    AMOUNT_ASC("Menor importe")
}

enum class ShoppingExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val description: String
) {
    TXT("TXT", "txt", "text/plain", "Texto sencillo y legible"),
    JSON("JSON", "json", "application/json", "Datos estructurados con relaciones"),
    PDF("PDF", "pdf", "application/pdf", "Documento con tablas y resumen")
}

enum class ShoppingExportScope(val label: String, val description: String) {
    ALL_HISTORY("Todo el historial", "Incluye todas las compras autorizadas"),
    FILTERED_RESULTS("Resultados filtrados", "Respeta búsqueda, filtros y orden activos"),
    DATE_RANGE("Rango de fechas", "Exporta solo el período que elijas")
}

/**
 * Metadatos opcionales de compra desacoplados de ShoppingListItem para no romper
 * la lista blanca estricta `hasOnly` de `firestore.rules` (`shopping_list`).
 * Cuando el esquema de Firestore se amplíe con aprobación, basta poblar este mapa.
 */
data class ShoppingPurchaseMetadata(
    val statusOverride: ShoppingPurchaseStatus? = null,
    val paymentMethod: String = "",
    val provider: String = ""
)

data class ShoppingHistoryRecord(
    val item: ShoppingListItem,
    val status: ShoppingPurchaseStatus,
    val effectiveTimestamp: Long,
    val localDate: LocalDate?,
    val subtotal: Double?,
    val paymentMethod: String,
    val provider: String,
    internal val searchBlob: String
)

data class ShoppingHistoryFilterState(
    val query: String = "",
    val datePreset: ShoppingDateFilterPreset = ShoppingDateFilterPreset.ALL,
    val referenceDateIso: String = "",
    val customFromIso: String = "",
    val customToIso: String = "",
    val statusFilter: ShoppingHistoryStatusFilter = ShoppingHistoryStatusFilter.ALL,
    val categoryFilter: ShoppingCategoryFilter = ShoppingCategoryFilter.ALL,
    val paymentMethodFilter: String = "",
    val providerFilter: String = "",
    val minPriceText: String = "",
    val maxPriceText: String = "",
    val sort: ShoppingHistorySort = ShoppingHistorySort.NEWEST
) {
    fun hasPriceFilter(): Boolean = minPriceText.isNotBlank() || maxPriceText.isNotBlank()

    fun parsedMinPrice(): Double? = ShoppingHistoryPolicy.parseAmount(minPriceText)

    fun parsedMaxPrice(): Double? = ShoppingHistoryPolicy.parseAmount(maxPriceText)

    fun priceRangeError(): String? {
        val minInvalid = minPriceText.isNotBlank() && parsedMinPrice() == null
        val maxInvalid = maxPriceText.isNotBlank() && parsedMaxPrice() == null
        if (minInvalid || maxInvalid) return "Ingresa importes válidos (ej. 150 o 250.50)."
        val minVal = parsedMinPrice()
        val maxVal = parsedMaxPrice()
        if (minVal != null && maxVal != null && minVal > maxVal) {
            return "El importe mínimo no puede ser mayor que el máximo."
        }
        return null
    }

    fun dateRangeError(): String? {
        if (datePreset != ShoppingDateFilterPreset.CUSTOM_RANGE) return null
        val from = ShoppingHistoryPolicy.parseIsoDateOrNull(customFromIso)
        val to = ShoppingHistoryPolicy.parseIsoDateOrNull(customToIso)
        if (from != null && to != null && from.isAfter(to)) {
            return "La fecha inicial no puede ser posterior a la fecha final."
        }
        return null
    }

    fun activeFilterCount(): Int {
        var count = 0
        if (datePreset != ShoppingDateFilterPreset.ALL) count++
        if (statusFilter != ShoppingHistoryStatusFilter.ALL) count++
        if (categoryFilter != ShoppingCategoryFilter.ALL) count++
        if (paymentMethodFilter.isNotBlank()) count++
        if (providerFilter.isNotBlank()) count++
        if (minPriceText.isNotBlank() || maxPriceText.isNotBlank()) count++
        return count
    }

    fun hasAnyCriteria(): Boolean = query.isNotBlank() || activeFilterCount() > 0

    fun isDefault(): Boolean = !hasAnyCriteria() && sort == ShoppingHistorySort.NEWEST

    fun clearAllFilters(): ShoppingHistoryFilterState = ShoppingHistoryFilterState(sort = sort)
}

data class ShoppingHistorySummary(
    val totalCount: Int = 0,
    val totalAmount: Double = 0.0,
    val pricedCount: Int = 0,
    val unpricedCount: Int = 0,
    val receivedCount: Int = 0,
    val purchasedPendingCount: Int = 0,
    val pendingCount: Int = 0,
    val cancelledCount: Int = 0,
    val refundedCount: Int = 0,
    val medicationCount: Int = 0,
    val generalCount: Int = 0,
    val medicationAmount: Double = 0.0,
    val generalAmount: Double = 0.0,
    val averageTicket: Double = 0.0
)

object ShoppingHistoryPolicy {

    const val UNSPECIFIED_TOKEN = "__UNSPECIFIED__"
    private val DISPLAY_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val AMOUNT_REGEX = Regex("^\\d+(?:[.,]\\d{1,2})?$")
    private val COMBINING_MARKS = Regex("\\p{InCombiningDiacriticalMarks}+")

    fun normalizeForSearch(raw: String): String {
        if (raw.isBlank()) return ""
        val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
        return COMBINING_MARKS.replace(decomposed, "").lowercase(Locale.ROOT)
    }

    fun parseIsoDateOrNull(raw: String): LocalDate? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        return runCatching { LocalDate.parse(clean) }.getOrNull()
    }

    fun parseAmount(raw: String): Double? {
        val clean = raw.trim()
        if (clean.isEmpty() || !AMOUNT_REGEX.matches(clean)) return null
        return clean.replace(",", ".").toDoubleOrNull()?.takeIf { it >= 0.0 }
    }

    fun formatMoney(value: Double): String = String.format(Locale.US, "RD$%.2f", value)

    fun formatQty(value: Double): String =
        if (abs(value - round(value)) < 1e-6) {
            round(value).toLong().toString()
        } else {
            String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
        }

    fun formatDateShort(date: LocalDate): String = date.format(DISPLAY_DATE_FMT)

    fun resolveEffectiveTimestamp(item: ShoppingListItem): Long = maxOf(item.updatedAt, item.createdAt)

    fun resolveStatus(
        item: ShoppingListItem,
        metadata: ShoppingPurchaseMetadata? = null
    ): ShoppingPurchaseStatus {
        metadata?.statusOverride?.let { return it }
        return when {
            item.stockConfirmado -> ShoppingPurchaseStatus.RECEIVED
            item.comprado -> ShoppingPurchaseStatus.PURCHASED
            else -> ShoppingPurchaseStatus.PENDING
        }
    }

    fun isHistoricalStatus(status: ShoppingPurchaseStatus): Boolean =
        status != ShoppingPurchaseStatus.PENDING

    fun toRecords(
        items: List<ShoppingListItem>,
        metadataByItemId: Map<String, ShoppingPurchaseMetadata> = emptyMap(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<ShoppingHistoryRecord> = items.map { item ->
        val meta = metadataByItemId[item.itemId]
        val status = resolveStatus(item, meta)
        val ts = resolveEffectiveTimestamp(item)
        val date = if (ts > 0L) {
            runCatching { Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate() }.getOrNull()
        } else null
        val subtotal = ShoppingListValidator.calculateSubtotal(item.cantidad, item.precioUnitario)
        val paymentMethod = meta?.paymentMethod?.trim().orEmpty()
        val provider = meta?.provider?.trim().orEmpty()
        val catLabel = if (item.isMedicationItem) "medicamento" else "producto habitual general"
        val blob = normalizeForSearch(
            listOf(
                item.nombre,
                item.marcaComercial,
                item.presentacion,
                item.descripcion,
                catLabel,
                item.categoria,
                item.purchaseUnit,
                item.inventoryUnit,
                paymentMethod,
                provider,
                status.label
            ).filter { it.isNotBlank() }.joinToString(" ")
        )
        ShoppingHistoryRecord(
            item = item,
            status = status,
            effectiveTimestamp = ts,
            localDate = date,
            subtotal = subtotal,
            paymentMethod = paymentMethod,
            provider = provider,
            searchBlob = blob
        )
    }

    fun filterAuthorized(
        records: List<ShoppingHistoryRecord>,
        canViewFamily: (String) -> Boolean
    ): List<ShoppingHistoryRecord> = records.filter { canViewFamily(it.item.familyId) }

    fun uniquePaymentMethods(records: List<ShoppingHistoryRecord>): List<String> =
        records.map { it.paymentMethod }
            .filter { it.isNotBlank() }
            .distinctBy { normalizeForSearch(it) }
            .sortedBy { normalizeForSearch(it) }

    fun uniqueProviders(records: List<ShoppingHistoryRecord>): List<String> =
        records.map { it.provider }
            .filter { it.isNotBlank() }
            .distinctBy { normalizeForSearch(it) }
            .sortedBy { normalizeForSearch(it) }

    fun resolveDateBounds(
        preset: ShoppingDateFilterPreset,
        referenceDate: LocalDate,
        customFromIso: String = "",
        customToIso: String = ""
    ): Pair<LocalDate?, LocalDate?> = when (preset) {
        ShoppingDateFilterPreset.ALL -> null to null
        ShoppingDateFilterPreset.DAY -> referenceDate to referenceDate
        ShoppingDateFilterPreset.WEEK -> {
            val start = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            start to start.plusDays(6)
        }
        ShoppingDateFilterPreset.MONTH -> {
            val start = referenceDate.withDayOfMonth(1)
            start to referenceDate.withDayOfMonth(referenceDate.lengthOfMonth())
        }
        ShoppingDateFilterPreset.YEAR -> {
            LocalDate.of(referenceDate.year, 1, 1) to LocalDate.of(referenceDate.year, 12, 31)
        }
        ShoppingDateFilterPreset.CUSTOM_RANGE -> {
            parseIsoDateOrNull(customFromIso) to parseIsoDateOrNull(customToIso)
        }
    }

    fun describeDateRange(
        preset: ShoppingDateFilterPreset,
        referenceDate: LocalDate,
        customFromIso: String = "",
        customToIso: String = ""
    ): String {
        val (from, to) = resolveDateBounds(preset, referenceDate, customFromIso, customToIso)
        return when (preset) {
            ShoppingDateFilterPreset.ALL -> "Todas las fechas"
            ShoppingDateFilterPreset.DAY -> "Día: ${formatDateShort(referenceDate)}"
            ShoppingDateFilterPreset.WEEK -> "Semana: ${from?.let(::formatDateShort)} – ${to?.let(::formatDateShort)}"
            ShoppingDateFilterPreset.MONTH -> {
                val esDo = AppLocaleManager.spanishDominicanLocale()
                val monthName = referenceDate.month.getDisplayName(
                    java.time.format.TextStyle.FULL,
                    esDo
                ).replaceFirstChar { it.titlecase(esDo) }
                "Mes: $monthName ${referenceDate.year}"
            }
            ShoppingDateFilterPreset.YEAR -> "Año: ${referenceDate.year}"
            ShoppingDateFilterPreset.CUSTOM_RANGE -> when {
                from != null && to != null -> "${formatDateShort(from)} – ${formatDateShort(to)}"
                from != null -> "Desde ${formatDateShort(from)}"
                to != null -> "Hasta ${formatDateShort(to)}"
                else -> "Rango sin definir"
            }
        }
    }

    fun describeFilters(
        filter: ShoppingHistoryFilterState,
        today: LocalDate = LocalDate.now()
    ): String {
        val parts = mutableListOf<String>()
        if (filter.query.isNotBlank()) {
            parts += "Búsqueda: \"${filter.query.trim()}\""
        }
        if (filter.datePreset != ShoppingDateFilterPreset.ALL) {
            val ref = parseIsoDateOrNull(filter.referenceDateIso) ?: today
            parts += describeDateRange(filter.datePreset, ref, filter.customFromIso, filter.customToIso)
        }
        if (filter.statusFilter != ShoppingHistoryStatusFilter.ALL) {
            parts += "Estado: ${filter.statusFilter.label}"
        }
        if (filter.categoryFilter != ShoppingCategoryFilter.ALL) {
            parts += "Categoría: ${filter.categoryFilter.label}"
        }
        if (filter.paymentMethodFilter.isNotBlank()) {
            val lbl = if (filter.paymentMethodFilter == UNSPECIFIED_TOKEN) "No especificado" else filter.paymentMethodFilter
            parts += "Pago: $lbl"
        }
        if (filter.providerFilter.isNotBlank()) {
            val lbl = if (filter.providerFilter == UNSPECIFIED_TOKEN) "No especificado" else filter.providerFilter
            parts += "Comercio: $lbl"
        }
        val minVal = filter.parsedMinPrice()
        val maxVal = filter.parsedMaxPrice()
        if (minVal != null || maxVal != null) {
            val range = when {
                minVal != null && maxVal != null -> "${formatMoney(minVal)} – ${formatMoney(maxVal)}"
                minVal != null -> "≥ ${formatMoney(minVal)}"
                else -> "≤ ${formatMoney(maxVal!!)}"
            }
            parts += "Importe: $range"
        }
        parts += "Orden: ${filter.sort.label}"
        return if (parts.isEmpty()) "Sin filtros aplicados" else parts.joinToString(" · ")
    }

    fun filterAndSort(
        records: List<ShoppingHistoryRecord>,
        filter: ShoppingHistoryFilterState,
        today: LocalDate = LocalDate.now()
    ): List<ShoppingHistoryRecord> {
        val normQuery = normalizeForSearch(filter.query)
        val tokens = if (normQuery.isBlank()) emptyList() else normQuery.split(Regex("\\s+")).filter { it.isNotBlank() }
        val refDate = parseIsoDateOrNull(filter.referenceDateIso) ?: today
        val (fromDate, toDate) = resolveDateBounds(filter.datePreset, refDate, filter.customFromIso, filter.customToIso)
        val hasPriceBound = filter.priceRangeError() == null && (filter.parsedMinPrice() != null || filter.parsedMaxPrice() != null)
        val minPrice = if (hasPriceBound) filter.parsedMinPrice() else null
        val maxPrice = if (hasPriceBound) filter.parsedMaxPrice() else null
        val normPaymentFilter = if (filter.paymentMethodFilter == UNSPECIFIED_TOKEN) {
            UNSPECIFIED_TOKEN
        } else {
            normalizeForSearch(filter.paymentMethodFilter)
        }
        val normProviderFilter = if (filter.providerFilter == UNSPECIFIED_TOKEN) {
            UNSPECIFIED_TOKEN
        } else {
            normalizeForSearch(filter.providerFilter)
        }

        val filtered = records.filter { rec ->
            // Status filter (ALL keeps only historical purchases, never unpurchased items)
            val statusMatch = when (filter.statusFilter) {
                ShoppingHistoryStatusFilter.ALL -> isHistoricalStatus(rec.status)
                ShoppingHistoryStatusFilter.RECEIVED -> rec.status == ShoppingPurchaseStatus.RECEIVED
                ShoppingHistoryStatusFilter.PURCHASED -> rec.status == ShoppingPurchaseStatus.PURCHASED
                ShoppingHistoryStatusFilter.PENDING -> rec.status == ShoppingPurchaseStatus.PENDING
                ShoppingHistoryStatusFilter.CANCELLED -> rec.status == ShoppingPurchaseStatus.CANCELLED
                ShoppingHistoryStatusFilter.REFUNDED -> rec.status == ShoppingPurchaseStatus.REFUNDED
            }
            if (!statusMatch) return@filter false

            // Category filter
            val categoryMatch = when (filter.categoryFilter) {
                ShoppingCategoryFilter.ALL -> true
                ShoppingCategoryFilter.MEDICATION -> rec.item.categoryEnum == ShoppingItemCategory.MEDICAMENTO || rec.item.isMedicationItem
                ShoppingCategoryFilter.GENERAL -> !rec.item.isMedicationItem
            }
            if (!categoryMatch) return@filter false

            // Date filter (invalid custom range returns empty to avoid misleading results)
            if (filter.dateRangeError() != null) return@filter false
            if (fromDate != null || toDate != null) {
                val d = rec.localDate ?: return@filter false
                if (fromDate != null && d.isBefore(fromDate)) return@filter false
                if (toDate != null && d.isAfter(toDate)) return@filter false
            }

            // Payment method filter
            if (normPaymentFilter.isNotEmpty()) {
                val recPay = normalizeForSearch(rec.paymentMethod)
                val match = if (normPaymentFilter == UNSPECIFIED_TOKEN) {
                    recPay.isEmpty()
                } else {
                    recPay.contains(normPaymentFilter)
                }
                if (!match) return@filter false
            }

            // Provider filter
            if (normProviderFilter.isNotEmpty()) {
                val recProv = normalizeForSearch(rec.provider)
                val match = if (normProviderFilter == UNSPECIFIED_TOKEN) {
                    recProv.isEmpty()
                } else {
                    recProv.contains(normProviderFilter)
                }
                if (!match) return@filter false
            }

            // Price range filter (applies to item subtotal)
            if (minPrice != null || maxPrice != null) {
                val amount = rec.subtotal ?: return@filter false
                if (minPrice != null && amount < minPrice - 1e-6) return@filter false
                if (maxPrice != null && amount > maxPrice + 1e-6) return@filter false
            }

            // Search query (all whitespace-separated tokens must match)
            if (tokens.isNotEmpty() && !tokens.all { rec.searchBlob.contains(it) }) {
                return@filter false
            }
            true
        }

        return sortRecords(filtered, filter.sort)
    }

    fun sortRecords(
        records: List<ShoppingHistoryRecord>,
        sort: ShoppingHistorySort
    ): List<ShoppingHistoryRecord> = when (sort) {
        ShoppingHistorySort.NEWEST -> records.sortedWith(
            compareByDescending<ShoppingHistoryRecord> { it.effectiveTimestamp }
                .thenBy { normalizeForSearch(it.item.nombre) }
        )
        ShoppingHistorySort.OLDEST -> records.sortedWith(
            compareBy<ShoppingHistoryRecord> { it.effectiveTimestamp }
                .thenBy { normalizeForSearch(it.item.nombre) }
        )
        ShoppingHistorySort.AMOUNT_DESC -> records.sortedWith(
            compareByDescending<ShoppingHistoryRecord> { it.subtotal ?: -1.0 }
                .thenByDescending { it.effectiveTimestamp }
        )
        ShoppingHistorySort.AMOUNT_ASC -> records.sortedWith(
            compareBy<ShoppingHistoryRecord> { it.subtotal ?: Double.MAX_VALUE }
                .thenByDescending { it.effectiveTimestamp }
        )
    }

    fun selectForExport(
        allAuthorizedRecords: List<ShoppingHistoryRecord>,
        filteredRecords: List<ShoppingHistoryRecord>,
        scope: ShoppingExportScope,
        rangeFromIso: String = "",
        rangeToIso: String = "",
        sort: ShoppingHistorySort = ShoppingHistorySort.NEWEST
    ): Result<List<ShoppingHistoryRecord>> {
        val allHistory = allAuthorizedRecords.filter { isHistoricalStatus(it.status) }
        return when (scope) {
            ShoppingExportScope.ALL_HISTORY -> Result.success(sortRecords(allHistory, sort))
            ShoppingExportScope.FILTERED_RESULTS -> Result.success(filteredRecords)
            ShoppingExportScope.DATE_RANGE -> {
                val from = parseIsoDateOrNull(rangeFromIso)
                val to = parseIsoDateOrNull(rangeToIso)
                if (from == null && to == null) {
                    return Result.failure(IllegalArgumentException("Selecciona al menos una fecha inicial o final para exportar."))
                }
                if (from != null && to != null && from.isAfter(to)) {
                    return Result.failure(IllegalArgumentException("La fecha inicial no puede ser posterior a la fecha final."))
                }
                val ranged = allHistory.filter { rec ->
                    val d = rec.localDate ?: return@filter false
                    if (from != null && d.isBefore(from)) return@filter false
                    if (to != null && d.isAfter(to)) return@filter false
                    true
                }
                Result.success(sortRecords(ranged, sort))
            }
        }
    }

    fun summarize(records: List<ShoppingHistoryRecord>): ShoppingHistorySummary {
        var totalAmount = BigDecimal.ZERO
        var medicationAmount = BigDecimal.ZERO
        var generalAmount = BigDecimal.ZERO
        var pricedCount = 0
        var receivedCount = 0
        var purchasedPendingCount = 0
        var pendingCount = 0
        var cancelledCount = 0
        var refundedCount = 0
        var medicationCount = 0
        var generalCount = 0

        records.forEach { rec ->
            when (rec.status) {
                ShoppingPurchaseStatus.RECEIVED -> receivedCount++
                ShoppingPurchaseStatus.PURCHASED -> purchasedPendingCount++
                ShoppingPurchaseStatus.PENDING -> pendingCount++
                ShoppingPurchaseStatus.CANCELLED -> cancelledCount++
                ShoppingPurchaseStatus.REFUNDED -> refundedCount++
            }
            val isMed = rec.item.isMedicationItem
            if (isMed) medicationCount++ else generalCount++

            val sub = rec.subtotal
            if (sub != null && sub >= 0.0) {
                val bd = BigDecimal.valueOf(sub)
                totalAmount = totalAmount.add(bd)
                if (isMed) medicationAmount = medicationAmount.add(bd) else generalAmount = generalAmount.add(bd)
                pricedCount++
            }
        }

        val totalDouble = totalAmount.setScale(2, RoundingMode.HALF_UP).toDouble()
        val avgTicket = if (pricedCount > 0) {
            totalAmount.divide(BigDecimal.valueOf(pricedCount.toLong()), 2, RoundingMode.HALF_UP).toDouble()
        } else 0.0

        return ShoppingHistorySummary(
            totalCount = records.size,
            totalAmount = totalDouble,
            pricedCount = pricedCount,
            unpricedCount = records.size - pricedCount,
            receivedCount = receivedCount,
            purchasedPendingCount = purchasedPendingCount,
            pendingCount = pendingCount,
            cancelledCount = cancelledCount,
            refundedCount = refundedCount,
            medicationCount = medicationCount,
            generalCount = generalCount,
            medicationAmount = medicationAmount.setScale(2, RoundingMode.HALF_UP).toDouble(),
            generalAmount = generalAmount.setScale(2, RoundingMode.HALF_UP).toDouble(),
            averageTicket = avgTicket
        )
    }
}
