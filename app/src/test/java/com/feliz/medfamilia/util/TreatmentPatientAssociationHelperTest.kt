package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.Treatment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TreatmentPatientAssociationHelperTest {

    private val personalPatient = Patient(
        patientId = "pat_personal",
        nombre = "María José López",
        familyId = "",
        parentesco = "Madre",
        grupoSanguineo = "O+",
        alergias = "Penicilina"
    )
    private val familyAPatient = Patient(
        patientId = "pat_fam_a",
        nombre = "Carlos Pérez",
        familyId = "fam_a",
        parentesco = "Padre",
        condicionesMedicas = "Hipertensión"
    )
    private val familyBPatient = Patient(
        patientId = "pat_fam_b",
        nombre = "Ana Gómez",
        familyId = "fam_b",
        parentesco = "Hija"
    )
    private val archivedPatient = Patient(
        patientId = "pat_archived",
        nombre = "Pedro Ruiz",
        familyId = "fam_a",
        archivado = true
    )

    @Test
    fun eligiblePatientsExcludesArchivedAndCrossFamilyUnlessCurrentlyLinked() {
        val all = listOf(personalPatient, familyAPatient, familyBPatient, archivedPatient)

        val forFamA = TreatmentPatientAssociationHelper.eligiblePatientsForTreatment(
            patients = all,
            treatmentFamilyId = "fam_a",
            currentLinkedPatientId = ""
        )
        assertEquals(listOf("pat_fam_a", "pat_personal"), forFamA.map { it.patientId })

        val forFamAEditingArchived = TreatmentPatientAssociationHelper.eligiblePatientsForTreatment(
            patients = all,
            treatmentFamilyId = "fam_a",
            currentLinkedPatientId = "pat_archived"
        )
        assertEquals(listOf("pat_archived", "pat_fam_a", "pat_personal"), forFamAEditingArchived.map { it.patientId })

        val forPersonal = TreatmentPatientAssociationHelper.eligiblePatientsForTreatment(
            patients = all,
            treatmentFamilyId = "",
            currentLinkedPatientId = ""
        )
        assertEquals(listOf("pat_personal", "pat_fam_b", "pat_fam_a"), forPersonal.map { it.patientId })
    }

    @Test
    fun filterPatientsByQueryMatchesAccentsRelationshipAndMedicalData() {
        val all = listOf(personalPatient, familyAPatient, familyBPatient)

        assertEquals(
            listOf("pat_personal"),
            TreatmentPatientAssociationHelper.filterPatientsByQuery(all, "maria jose").map { it.patientId }
        )
        assertEquals(
            listOf("pat_personal"),
            TreatmentPatientAssociationHelper.filterPatientsByQuery(all, "penicilina").map { it.patientId }
        )
        assertEquals(
            listOf("pat_fam_a"),
            TreatmentPatientAssociationHelper.filterPatientsByQuery(all, "hipertension").map { it.patientId }
        )
        assertEquals(
            listOf("pat_fam_b"),
            TreatmentPatientAssociationHelper.filterPatientsByQuery(all, "hija").map { it.patientId }
        )
    }

    @Test
    fun crossFamilyConflictBlocksNewForeignPatientOnly() {
        assertTrue(
            TreatmentPatientAssociationHelper.hasCrossFamilyConflict(
                selectedPatient = familyBPatient,
                treatmentFamilyId = "fam_a",
                existingPatientId = ""
            )
        )
        assertFalse(
            TreatmentPatientAssociationHelper.hasCrossFamilyConflict(
                selectedPatient = familyBPatient,
                treatmentFamilyId = "fam_a",
                existingPatientId = "pat_fam_b"
            )
        )
        assertFalse(
            TreatmentPatientAssociationHelper.hasCrossFamilyConflict(
                selectedPatient = personalPatient,
                treatmentFamilyId = "fam_a",
                existingPatientId = ""
            )
        )
    }

    @Test
    fun resolveAssociationAndValidationPreserveManualAndUnlinkFlows() {
        val reg = TreatmentPatientAssociationHelper.resolveAssociation(
            mode = PatientAssociationMode.REGISTERED,
            selectedPatient = personalPatient,
            fallbackLinkedPatientId = "",
            fallbackLinkedPatientName = "",
            manualPatientName = "Otro Nombre"
        )
        assertEquals("pat_personal", reg.patientId)
        assertEquals("María José López", reg.patientName)

        val unlinked = TreatmentPatientAssociationHelper.resolveAssociation(
            mode = PatientAssociationMode.MANUAL,
            selectedPatient = personalPatient,
            fallbackLinkedPatientId = "pat_personal",
            fallbackLinkedPatientName = "María José López",
            manualPatientName = "María José López"
        )
        assertEquals("", unlinked.patientId)
        assertEquals("María José López", unlinked.patientName)

        assertTrue(
            TreatmentPatientAssociationHelper.canSavePatientSelection(
                mode = PatientAssociationMode.MANUAL,
                selectedPatient = null,
                fallbackLinkedPatientId = "",
                fallbackLinkedPatientName = "",
                manualPatientName = "Paciente Sin Ficha",
                treatmentFamilyId = "fam_a"
            )
        )
        assertTrue(
            TreatmentPatientAssociationHelper.canSavePatientSelection(
                mode = PatientAssociationMode.REGISTERED,
                selectedPatient = null,
                fallbackLinkedPatientId = "pat_legacy_missing",
                fallbackLinkedPatientName = "Paciente Histórico",
                manualPatientName = "",
                treatmentFamilyId = ""
            )
        )
        assertFalse(
            TreatmentPatientAssociationHelper.canSavePatientSelection(
                mode = PatientAssociationMode.REGISTERED,
                selectedPatient = familyBPatient,
                fallbackLinkedPatientId = "",
                fallbackLinkedPatientName = "",
                manualPatientName = "",
                treatmentFamilyId = "fam_a"
            )
        )
    }

    @Test
    fun classifyAndDeduplicateNeverMixesDifferentPatientIdsWithSameName() {
        val target = Patient(patientId = "p1", nombre = "José Pérez")
        val linked = Treatment(treatmentId = "t1", patientId = "p1", patientName = "Nombre Antiguo", nombre = "A")
        val legacyManual = Treatment(treatmentId = "t2", patientId = "", patientName = "jose perez", nombre = "B")
        val otherRegistered = Treatment(treatmentId = "t3", patientId = "p2", patientName = "José Pérez", nombre = "C")

        assertEquals(
            PatientTreatmentLinkType.LINKED_BY_ID,
            TreatmentPatientAssociationHelper.classifyPatientTreatmentLink(linked, target.patientId, target.nombre)
        )
        assertEquals(
            PatientTreatmentLinkType.MATCHED_BY_NAME_LEGACY,
            TreatmentPatientAssociationHelper.classifyPatientTreatmentLink(legacyManual, target.patientId, target.nombre)
        )
        assertNull(
            TreatmentPatientAssociationHelper.classifyPatientTreatmentLink(otherRegistered, target.patientId, target.nombre)
        )

        val matched = TreatmentPatientAssociationHelper.filterAndDeduplicateTreatmentsForPatient(
            listOf(legacyManual, linked, linked, otherRegistered),
            target
        )
        assertEquals(listOf("t1", "t2"), matched.map { it.first.treatmentId })
        assertEquals(
            listOf(PatientTreatmentLinkType.LINKED_BY_ID, PatientTreatmentLinkType.MATCHED_BY_NAME_LEGACY),
            matched.map { it.second }
        )
    }

    @Test
    fun describeAssociationChangeCoversLinkUnlinkAndSwitch() {
        assertTrue(
            TreatmentPatientAssociationHelper.describeAssociationChange("", "Juan", "p1", "Juan Pérez").contains("vinculado")
        )
        assertTrue(
            TreatmentPatientAssociationHelper.describeAssociationChange("p1", "Juan Pérez", "", "Juan Pérez").contains("desvinculado")
        )
        assertTrue(
            TreatmentPatientAssociationHelper.describeAssociationChange("p1", "Juan", "p2", "Ana").contains("cambiado")
        )
        assertEquals(
            "",
            TreatmentPatientAssociationHelper.describeAssociationChange("p1", "Juan", "p1", "Juan")
        )
    }
}
