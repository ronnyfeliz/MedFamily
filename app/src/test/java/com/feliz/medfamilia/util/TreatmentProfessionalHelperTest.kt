package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.DoctorContact
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.WorkLocationLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TreatmentProfessionalHelperTest {

    private fun doctor(
        id: String,
        fullName: String,
        specialty: String = "",
        subspecialty: String = "",
        workplaces: List<String> = emptyList(),
        address: String = "",
        phone: String = "",
        email: String = "",
        favorite: Boolean = false
    ) = DoctorContact(
        doctorId = id,
        userId = "user-1",
        fullName = fullName,
        specialty = specialty,
        subspecialty = subspecialty,
        workplaces = workplaces.map { WorkLocationLink(facilityName = it) },
        professionalAddress = address,
        primaryPhone = phone,
        email = email,
        isFavorite = favorite
    )

    @Test
    fun `legacy treatment defaults to empty professionalIds without breaking compatibility`() {
        val legacy = Treatment(
            treatmentId = "t-legacy",
            nombre = "Control anual",
            responsibleProfessional = "Dr. Manual"
        )
        assertTrue(legacy.professionalIds.isEmpty())
        assertEquals("Dr. Manual", legacy.responsibleProfessional)
    }

    @Test
    fun `normalizeIds removes blanks whitespace and duplicates preserving order`() {
        val normalized = TreatmentProfessionalHelper.normalizeIds(
            listOf(" doc-2 ", "", "doc-1", "doc-2", "   ", "doc-3", "doc-1 ")
        )
        assertEquals(listOf("doc-2", "doc-1", "doc-3"), normalized)
    }

    @Test
    fun `toggleSelection supports multi-select and ignores blank ids`() {
        val step1 = TreatmentProfessionalHelper.toggleSelection(emptySet(), "d1")
        val step2 = TreatmentProfessionalHelper.toggleSelection(step1, "d2")
        val step3 = TreatmentProfessionalHelper.toggleSelection(step2, "   ")
        val step4 = TreatmentProfessionalHelper.toggleSelection(step3, "d1")

        assertEquals(setOf("d1", "d2"), step2)
        assertEquals(setOf("d1", "d2"), step3)
        assertEquals(setOf("d2"), step4)
    }

    @Test
    fun `removeAssociation removes only the treatment link and never mutates directory list`() {
        val directory = listOf(
            doctor("d1", "Dra. Ana Martínez", specialty = "Pediatría"),
            doctor("d2", "Dr. Luis Gómez", specialty = "Cardiología")
        )
        val remaining = TreatmentProfessionalHelper.removeAssociation(listOf("d1", "d2", "d1"), "d1")

        assertEquals(listOf("d2"), remaining)
        assertEquals(2, directory.size)
    }

    @Test
    fun `filterDoctors matches name specialty subspecialty center and contact ignoring accents`() {
        val docs = listOf(
            doctor(
                id = "d1",
                fullName = "Dra. Sofía Pérez",
                specialty = "Cardiología",
                subspecialty = "Electrofisiología",
                workplaces = listOf("Clínica Corazones Unidos"),
                phone = "809-555-1000"
            ),
            doctor(
                id = "d2",
                fullName = "Dr. Marcos Peña",
                specialty = "Pediatría",
                workplaces = listOf("Hospital Infantil"),
                email = "mpena@salud.org",
                favorite = true
            )
        )

        assertEquals(listOf("d1"), TreatmentProfessionalHelper.filterDoctors(docs, "sofia").map { it.doctorId })
        assertEquals(listOf("d1"), TreatmentProfessionalHelper.filterDoctors(docs, "cardiologia").map { it.doctorId })
        assertEquals(listOf("d1"), TreatmentProfessionalHelper.filterDoctors(docs, "electrofisiologia").map { it.doctorId })
        assertEquals(listOf("d1"), TreatmentProfessionalHelper.filterDoctors(docs, "corazones").map { it.doctorId })
        assertEquals(listOf("d2"), TreatmentProfessionalHelper.filterDoctors(docs, "mpena@salud").map { it.doctorId })
        // Empty query puts favorites first.
        assertEquals(listOf("d2", "d1"), TreatmentProfessionalHelper.filterDoctors(docs, "").map { it.doctorId })
    }

    @Test
    fun `resolveAssociations separates available and deleted or private doctors cleanly`() {
        val d1 = doctor("d1", "Dra. Ana Martínez", specialty = "Pediatría")
        val resolved = TreatmentProfessionalHelper.resolveAssociations(
            professionalIds = listOf("d1", "d-deleted", "d1", "d-private"),
            doctorsById = mapOf("d1" to d1)
        )

        assertEquals(listOf("d1"), resolved.found.map { it.doctorId })
        assertEquals(listOf("d-deleted", "d-private"), resolved.missingIds)
        assertTrue(resolved.hasMissing)
        assertEquals(3, resolved.totalLinkedCount)
    }

    @Test
    fun `buildResponsibleSummary keeps legacy fallback for unresolved ids and supports manual text`() {
        val d1 = doctor("d1", "Dra. Ana Martínez", specialty = "Pediatría")
        val d2 = doctor("d2", "Dr. Luis Gómez", specialty = "Cardiología")

        assertEquals(
            "Dra. Ana Martínez, Dr. Luis Gómez",
            TreatmentProfessionalHelper.buildResponsibleSummary(selectedDoctors = listOf(d1, d2))
        )

        val fallbacks = TreatmentProfessionalHelper.extractUnresolvedFallbackNames(
            responsibleSummary = "Dra. Ana Martínez, Dr. Privado",
            resolvedDoctors = listOf(d1),
            allKnownDoctors = listOf(d1, d2)
        )
        assertEquals(listOf("Dr. Privado"), fallbacks)
        assertEquals(
            "Dra. Ana Martínez, Dr. Privado",
            TreatmentProfessionalHelper.buildResponsibleSummary(
                selectedDoctors = listOf(d1),
                unresolvedFallbackNames = fallbacks
            )
        )

        assertEquals(
            "Dra. Manual",
            TreatmentProfessionalHelper.buildResponsibleSummary(
                selectedDoctors = emptyList(),
                manualText = "  Dra. Manual  "
            )
        )
    }

    @Test
    fun `doctorInitials skips honorific prefixes`() {
        assertEquals("AM", TreatmentProfessionalHelper.doctorInitials("Dra. Ana Martínez"))
        assertEquals("LG", TreatmentProfessionalHelper.doctorInitials("Dr. Luis Alberto Gómez"))
        assertEquals("C", TreatmentProfessionalHelper.doctorInitials("Lic. Carolina"))
        assertEquals("PR", TreatmentProfessionalHelper.doctorInitials("   "))
    }

    @Test
    fun `formatWorkplaces falls back to professionalAddress when workplaces list is empty`() {
        val withCenter = doctor("d1", "Dr. A", workplaces = listOf("Centro Uno", "Centro Uno", "Clínica Dos"))
        val withAddress = doctor("d2", "Dr. B", address = "Av. Salud 123")
        assertEquals("Centro Uno, Clínica Dos", TreatmentProfessionalHelper.formatWorkplaces(withCenter))
        assertEquals("Av. Salud 123", TreatmentProfessionalHelper.formatWorkplaces(withAddress))
    }

    @Test
    fun `describeAssociationChange reports add update and unlink clearly`() {
        val added = TreatmentProfessionalHelper.describeAssociationChange(
            previousIds = emptyList(),
            newIds = listOf("d1", "d2"),
            previousSummary = "",
            newSummary = "Dra. Ana, Dr. Luis"
        )
        assertTrue(added.contains("2"))

        val unlinked = TreatmentProfessionalHelper.describeAssociationChange(
            previousIds = listOf("d1"),
            newIds = emptyList(),
            previousSummary = "Dra. Ana",
            newSummary = ""
        )
        assertTrue(unlinked.contains("permanecen intactas"))

        val unchanged = TreatmentProfessionalHelper.describeAssociationChange(
            previousIds = listOf("d1"),
            newIds = listOf("d1"),
            previousSummary = "Dra. Ana",
            newSummary = "Dra. Ana"
        )
        assertFalse(unchanged.isNotEmpty())
    }

    @Test
    fun `applyAssignmentChanges keeps history on responsible change and supports period lookup`() {
        val t0 = 1_700_000_000_000L
        val t1 = 1_700_500_000_000L
        val initial = TreatmentProfessionalHelper.applyAssignmentChanges(
            existingAssignments = emptyList(),
            nextSelections = listOf(
                ProfessionalSelectionInput("d1", "Dra. Ana Martínez", "Pediatría", TreatmentProfessionalHelper.ROLE_RESPONSIBLE),
                ProfessionalSelectionInput("d2", "Dr. Luis Gómez", "Cardiología", TreatmentProfessionalHelper.ROLE_COLLABORATOR)
            ),
            actorUid = "u1",
            actorName = "Ronny",
            nowMillis = t0
        )
        assertEquals(2, initial.size)
        val proj0 = TreatmentProfessionalHelper.projectLegacyFields(initial)
        assertEquals("d1", proj0.primaryDoctorId)
        assertEquals("Dra. Ana Martínez, Dr. Luis Gómez", proj0.responsibleSummary)

        // Change responsible from d1 to d2 and remove d1 from active team
        val updated = TreatmentProfessionalHelper.applyAssignmentChanges(
            existingAssignments = initial,
            nextSelections = listOf(
                ProfessionalSelectionInput("d2", "Dr. Luis Gómez", "Cardiología", TreatmentProfessionalHelper.ROLE_RESPONSIBLE),
                ProfessionalSelectionInput("d3", "Dra. Carla Ruiz", "Neurología", TreatmentProfessionalHelper.ROLE_COLLABORATOR)
            ),
            actorUid = "u2",
            actorName = "Adalgisa",
            reason = "Interconsulta",
            nowMillis = t1
        )
        val activeNow = updated.filter { it.active }
        val former = updated.filter { !it.active }
        assertEquals(2, activeNow.size)
        assertEquals(2, former.size) // d1 closed + d2 collaborator role closed
        assertEquals("d2", TreatmentProfessionalHelper.projectLegacyFields(updated).primaryDoctorId)
        assertTrue(former.any { it.doctorId == "d1" && it.endedByName == "Adalgisa" && it.reason == "Interconsulta" })

        val atStart = TreatmentProfessionalHelper.activeProfessionalsAt(updated, t0 + 1000L)
        assertTrue(atStart.any { it.doctorId == "d1" && it.role == TreatmentProfessionalHelper.ROLE_RESPONSIBLE })
        val afterChange = TreatmentProfessionalHelper.activeProfessionalsAt(updated, t1 + 1000L)
        assertTrue(afterChange.any { it.doctorId == "d2" && it.role == TreatmentProfessionalHelper.ROLE_RESPONSIBLE })
        assertTrue(afterChange.none { it.doctorId == "d1" })
        val diff = TreatmentProfessionalHelper.describeAssignmentDiff(initial, updated)
        assertTrue(diff.contains("Dra. Ana Martínez"))
        assertTrue(diff.contains("Dr. Luis Gómez"))
    }
}
