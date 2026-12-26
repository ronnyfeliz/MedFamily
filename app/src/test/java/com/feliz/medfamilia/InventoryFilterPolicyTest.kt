package com.feliz.medfamilia

import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.util.CentralInventoryPolicy
import com.feliz.medfamilia.util.InventoryAvailabilityFilter
import com.feliz.medfamilia.util.InventoryFilterCriteria
import com.feliz.medfamilia.util.InventoryFilterItem
import com.feliz.medfamilia.util.InventoryFilterPolicy
import com.feliz.medfamilia.util.InventoryVisibilityFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryFilterPolicyTest {

    private val items = listOf(
        InventoryFilterItem(
            id = "med_losartan",
            nombre = "Losartán Potásico",
            tipo = "tableta",
            concentracion = "50 mg",
            familyId = "",
            disponible = true,
            stockActual = 20.0,
            stockMinimo = 5.0,
            associatedTreatmentIds = setOf("tr_1", "tr_2")
        ),
        InventoryFilterItem(
            id = "med_jarabe",
            nombre = "Jarabe Infantil",
            tipo = "jarabe",
            concentracion = "120 ml",
            familyId = "famA",
            disponible = true,
            stockActual = 3.0,
            stockMinimo = 5.0,
            associatedTreatmentIds = setOf("tr_2")
        ),
        InventoryFilterItem(
            id = "med_crema",
            nombre = "Crema Dermal",
            tipo = "crema",
            concentracion = "30 g",
            familyId = "famA",
            disponible = false,
            stockActual = 0.0,
            stockMinimo = 1.0,
            associatedTreatmentIds = emptySet()
        )
    )

    @Test
    fun filtersBySearchIgnoringCaseAndDiacritics() {
        val criteria = InventoryFilterCriteria(query = "losartan pot")
        val result = items.filter { InventoryFilterPolicy.matches(it, criteria) }
        assertEquals(listOf("med_losartan"), result.map { it.id })

        val byConc = InventoryFilterCriteria(query = "120 ml")
        assertEquals(
            listOf("med_jarabe"),
            items.filter { InventoryFilterPolicy.matches(it, byConc) }.map { it.id }
        )
    }

    @Test
    fun filtersByCategoryVisibilityAvailabilityAndTreatment() {
        val byCat = InventoryFilterCriteria(categoryKey = "pastilla")
        assertEquals(
            listOf("med_losartan"),
            items.filter { InventoryFilterPolicy.matches(it, byCat) }.map { it.id }
        )

        val byLow = InventoryFilterCriteria(availability = InventoryAvailabilityFilter.LOW_STOCK)
        assertEquals(
            listOf("med_jarabe"),
            items.filter { InventoryFilterPolicy.matches(it, byLow) }.map { it.id }
        )

        val byOos = InventoryFilterCriteria(availability = InventoryAvailabilityFilter.OUT_OF_STOCK)
        assertEquals(
            listOf("med_crema"),
            items.filter { InventoryFilterPolicy.matches(it, byOos) }.map { it.id }
        )

        val byPersonal = InventoryFilterCriteria(visibility = InventoryVisibilityFilter.PERSONAL)
        assertEquals(
            listOf("med_losartan"),
            items.filter { InventoryFilterPolicy.matches(it, byPersonal) }.map { it.id }
        )

        val byFam = InventoryFilterCriteria(visibility = InventoryVisibilityFilter.FAMILY)
        assertEquals(
            listOf("med_jarabe", "med_crema"),
            items.filter { InventoryFilterPolicy.matches(it, byFam) }.map { it.id }
        )

        val byTr2 = InventoryFilterCriteria(treatmentId = "tr_2")
        assertEquals(
            listOf("med_losartan", "med_jarabe"),
            items.filter { InventoryFilterPolicy.matches(it, byTr2) }.map { it.id }
        )

        val byNone = InventoryFilterCriteria(treatmentId = InventoryFilterPolicy.TREATMENT_UNASSIGNED)
        assertEquals(
            listOf("med_crema"),
            items.filter { InventoryFilterPolicy.matches(it, byNone) }.map { it.id }
        )
    }

    @Test
    fun combinesAllCriteriaDynamicallyWithAnd() {
        val combined = InventoryFilterCriteria(
            query = "jarabe",
            categoryKey = "jarabe",
            availability = InventoryAvailabilityFilter.LOW_STOCK,
            visibility = InventoryVisibilityFilter.FAMILY,
            treatmentId = "tr_2"
        )
        assertEquals(
            listOf("med_jarabe"),
            items.filter { InventoryFilterPolicy.matches(it, combined) }.map { it.id }
        )
        assertEquals(4, InventoryFilterPolicy.activeStructuredFilterCount(combined))
        assertTrue(InventoryFilterPolicy.hasAnyFilter(combined))

        val mismatch = combined.copy(visibility = InventoryVisibilityFilter.PERSONAL)
        assertTrue(items.none { InventoryFilterPolicy.matches(it, mismatch) })

        val cleared = InventoryFilterCriteria()
        assertFalse(InventoryFilterPolicy.hasAnyFilter(cleared))
        assertEquals(0, InventoryFilterPolicy.activeStructuredFilterCount(cleared))
    }

    @Test
    fun buildsAssociatedTreatmentIdsForCentralAndLegacyLinks() {
        val links = mapOf(
            "tr_1" to listOf(
                TreatmentMedication(medicationId = "tm_1", inventoryItemId = "med_losartan", treatmentId = "tr_1", archived = false),
                TreatmentMedication(medicationId = "tm_arch", inventoryItemId = "med_crema", treatmentId = "tr_1", archived = true)
            ),
            "tr_2" to listOf(
                TreatmentMedication(medicationId = "tm_2", inventoryItemId = "med_losartan", treatmentId = "tr_2", archived = false),
                TreatmentMedication(medicationId = "legacy_1", inventoryItemId = "", treatmentId = "tr_2", archived = false)
            ),
            "tr_hidden" to listOf(
                TreatmentMedication(medicationId = "tm_h", inventoryItemId = "med_losartan", treatmentId = "tr_hidden", archived = false)
            )
        )
        val map = InventoryFilterPolicy.buildAssociatedTreatmentIdsByMed(links, setOf("tr_1", "tr_2"))
        assertEquals(setOf("tr_1", "tr_2"), map["med_losartan"])
        assertEquals(setOf("tr_2"), map["legacy_1"])
        assertEquals(null, map["med_crema"])
    }

    @Test
    fun buildsDeduplicatedAssociatedTreatmentsAcrossPersonalAndFamily() {
        val trMap = mapOf(
            "tr_pers" to Treatment(treatmentId = "tr_pers", nombre = "Cardio Personal", familyId = "", estado = "Activo"),
            "tr_fam" to Treatment(treatmentId = "tr_fam", nombre = "Control Familiar", familyId = "famA", estado = "Activo"),
            "tr_fin" to Treatment(treatmentId = "tr_fin", nombre = "Previo", familyId = "", estado = "Finalizado")
        )
        val links = listOf(
            TreatmentMedication(medicationId = "tm_old", inventoryItemId = "med_1", treatmentId = "tr_pers", familyId = "", archived = true, dosis = 1.0, dosisUnidad = "tableta"),
            TreatmentMedication(medicationId = "tm_act", inventoryItemId = "med_1", treatmentId = "tr_pers", familyId = "", archived = false, dosis = 2.0, dosisUnidad = "tableta"),
            TreatmentMedication(medicationId = "tm_fam", inventoryItemId = "med_1", treatmentId = "tr_fam", familyId = "famA", archived = false, dosis = 1.0, dosisUnidad = "tableta"),
            TreatmentMedication(medicationId = "tm_fin", inventoryItemId = "med_1", treatmentId = "tr_fin", familyId = "", archived = false)
        )
        val list = CentralInventoryPolicy.buildAssociatedTreatments(
            inventoryId = "med_1",
            allLinks = links,
            treatmentsById = trMap,
            familyNamesById = mapOf("famA" to "Familia Feliz")
        )
        assertEquals(3, list.size)
        // Activos primero (personal antes que familiar), luego finalizado
        assertEquals("tr_pers", list[0].treatmentId)
        assertTrue(list[0].isPersonal)
        assertFalse(list[0].linkArchived)
        assertEquals("tm_act", list[0].linkId)
        assertEquals("tr_fam", list[1].treatmentId)
        assertFalse(list[1].isPersonal)
        assertEquals("Familia Feliz", list[1].familyName)
        assertEquals("tr_fin", list[2].treatmentId)
        assertTrue(list[2].isFinalized)
    }

    @Test
    fun hidesUnreadableTreatmentsWhenOnlyReadableFlagSetAndRestoresAllOnClear() {
        val trMap = mapOf(
            "tr_visible" to Treatment(treatmentId = "tr_visible", nombre = "Visible", familyId = "famA", estado = "Activo")
        )
        val links = listOf(
            TreatmentMedication(medicationId = "tm_vis", inventoryItemId = "med_1", treatmentId = "tr_visible", familyId = "famA"),
            TreatmentMedication(medicationId = "tm_hid", inventoryItemId = "med_1", treatmentId = "tr_hidden_no_perm", familyId = "famB")
        )
        val visibleOnly = CentralInventoryPolicy.buildAssociatedTreatments(
            inventoryId = "med_1",
            allLinks = links,
            treatmentsById = trMap,
            familyNamesById = mapOf("famA" to "Familia A"),
            onlyReadableTreatments = true
        )
        assertEquals(listOf("tr_visible"), visibleOnly.map { it.treatmentId })

        val filtered = items.filter {
            InventoryFilterPolicy.matches(
                it,
                InventoryFilterCriteria(query = "jarabe", visibility = InventoryVisibilityFilter.FAMILY)
            )
        }
        assertEquals(1, filtered.size)
        val restored = items.filter { InventoryFilterPolicy.matches(it, InventoryFilterCriteria()) }
        assertEquals(items.size, restored.size)
    }
}
