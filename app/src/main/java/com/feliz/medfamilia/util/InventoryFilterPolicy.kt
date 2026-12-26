package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import java.text.Normalizer
import java.util.Locale

enum class InventoryAvailabilityFilter {
    ALL,
    AVAILABLE,
    LOW_STOCK,
    OUT_OF_STOCK
}

enum class InventoryVisibilityFilter {
    ALL,
    PERSONAL,
    FAMILY
}

data class InventoryFilterCriteria(
    val query: String = "",
    val categoryKey: String = "",
    val availability: InventoryAvailabilityFilter = InventoryAvailabilityFilter.ALL,
    val visibility: InventoryVisibilityFilter = InventoryVisibilityFilter.ALL,
    val treatmentId: String = InventoryFilterPolicy.TREATMENT_ALL
)

data class InventoryFilterItem(
    val id: String,
    val nombre: String,
    val tipo: String,
    val concentracion: String,
    val familyId: String,
    val disponible: Boolean,
    val stockActual: Double,
    val stockMinimo: Double,
    val associatedTreatmentIds: Set<String>
)

/**
 * Lógica pura y combinable para filtrar medicamentos en el inventario centralizado.
 */
object InventoryFilterPolicy {

    const val TREATMENT_ALL = "__ALL__"
    const val TREATMENT_UNASSIGNED = "__NONE__"

    private fun normalize(raw: String): String {
        val trimmed = raw.trim().lowercase(Locale.ROOT)
        if (trimmed.isEmpty()) return ""
        return Normalizer.normalize(trimmed, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("\\s+"), " ")
    }

    fun resolveAvailability(
        disponible: Boolean,
        stockActual: Double,
        stockMinimo: Double
    ): InventoryAvailabilityFilter = when {
        !disponible || stockActual <= 0.0 -> InventoryAvailabilityFilter.OUT_OF_STOCK
        stockMinimo > 0.0 && stockActual <= stockMinimo -> InventoryAvailabilityFilter.LOW_STOCK
        else -> InventoryAvailabilityFilter.AVAILABLE
    }

    fun matches(
        item: InventoryFilterItem,
        criteria: InventoryFilterCriteria
    ): Boolean {
        val q = normalize(criteria.query)
        if (q.isNotEmpty()) {
            val hit = normalize(item.nombre).contains(q) ||
                normalize(item.concentracion).contains(q) ||
                normalize(item.tipo).contains(q)
            if (!hit) return false
        }

        if (criteria.categoryKey.isNotBlank()) {
            val itemCat = MedicationIconCatalog.resolveCategory(item.tipo)
            if (itemCat != criteria.categoryKey) return false
        }

        if (criteria.availability != InventoryAvailabilityFilter.ALL) {
            val itemStatus = resolveAvailability(item.disponible, item.stockActual, item.stockMinimo)
            if (itemStatus != criteria.availability) return false
        }

        when (criteria.visibility) {
            InventoryVisibilityFilter.ALL -> Unit
            InventoryVisibilityFilter.PERSONAL -> if (item.familyId.isNotBlank()) return false
            InventoryVisibilityFilter.FAMILY -> if (item.familyId.isBlank()) return false
        }

        when (criteria.treatmentId) {
            TREATMENT_ALL, "" -> Unit
            TREATMENT_UNASSIGNED -> if (item.associatedTreatmentIds.isNotEmpty()) return false
            else -> if (criteria.treatmentId !in item.associatedTreatmentIds) return false
        }

        return true
    }

    fun hasAnyFilter(criteria: InventoryFilterCriteria): Boolean =
        criteria.query.isNotBlank() ||
            criteria.categoryKey.isNotBlank() ||
            criteria.availability != InventoryAvailabilityFilter.ALL ||
            criteria.visibility != InventoryVisibilityFilter.ALL ||
            (criteria.treatmentId.isNotBlank() && criteria.treatmentId != TREATMENT_ALL)

    fun activeStructuredFilterCount(criteria: InventoryFilterCriteria): Int {
        var count = 0
        if (criteria.categoryKey.isNotBlank()) count++
        if (criteria.availability != InventoryAvailabilityFilter.ALL) count++
        if (criteria.visibility != InventoryVisibilityFilter.ALL) count++
        if (criteria.treatmentId.isNotBlank() && criteria.treatmentId != TREATMENT_ALL) count++
        return count
    }

    fun buildAssociatedTreatmentIdsByMed(
        activeLinksByTreatment: Map<String, List<TreatmentMedication>>,
        visibleTreatmentIds: Set<String>
    ): Map<String, Set<String>> {
        val result = mutableMapOf<String, MutableSet<String>>()
        activeLinksByTreatment.forEach { (treatmentId, links) ->
            if (treatmentId.isBlank() || treatmentId !in visibleTreatmentIds) return@forEach
            links.forEach { tm ->
                if (!RecordVisibility.isActive(tm)) return@forEach
                val key = tm.inventoryItemId.trim().ifBlank { tm.medicationId.trim() }
                if (key.isNotEmpty()) {
                    result.getOrPut(key) { mutableSetOf() }.add(treatmentId)
                }
            }
        }
        return result
    }

    fun availableCategories(items: List<InventoryFilterItem>): List<MedicationIconSpec> {
        val presentKeys = items.map { MedicationIconCatalog.resolveCategory(it.tipo) }.toSet()
        return MedicationIconCatalog.specs.filter { it.categoryKey in presentKeys }
    }

    fun sortedTreatmentsForFilter(treatments: List<Treatment>): List<Treatment> =
        treatments
            .filter { it.treatmentId.isNotBlank() && RecordVisibility.isActive(it) }
            .sortedWith(
                compareBy<Treatment> { it.familyId.isNotBlank() }
                    .thenBy { normalize(it.nombre) }
            )
}
