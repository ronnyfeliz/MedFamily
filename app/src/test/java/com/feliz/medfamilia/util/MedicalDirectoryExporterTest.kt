package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ContactPhone
import com.feliz.medfamilia.data.model.DoctorContact
import com.feliz.medfamilia.data.model.HealthFacilityContact
import com.feliz.medfamilia.data.model.PharmacyContact
import com.feliz.medfamilia.data.model.WorkLocationLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class MedicalDirectoryExporterTest {

    private val doctors = listOf(
        DoctorContact(
            doctorId = "doc-1",
            fullName = "Dra. Elena Ramírez",
            specialty = "Neurología",
            subspecialty = "Trastornos del movimiento",
            primaryPhone = "809-555-1111",
            additionalPhones = listOf(ContactPhone(number = "809-555-9999", label = "Consultorio")),
            email = "elena@clinica.do",
            workplaces = listOf(WorkLocationLink(facilityId = "fac-1", facilityName = "Centro Médico Moderno")),
            workplaceFacilityIds = listOf("fac-1"),
            professionalAddress = "Av. Tiradentes #45",
            isFavorite = true
        ),
        DoctorContact(
            doctorId = "doc-2",
            fullName = "Dr. Carlos Soto",
            specialty = "Cardiología",
            primaryPhone = "809-555-2222"
        )
    )

    private val facilities = listOf(
        HealthFacilityContact(
            facilityId = "fac-1",
            name = "Centro Médico Moderno",
            type = "Clínica",
            nature = "Privada",
            address = "Av. Tiradentes #45",
            locality = "Naco",
            primaryPhone = "809-555-3333",
            schedule = "24 horas"
        )
    )

    private val pharmacies = listOf(
        PharmacyContact(
            pharmacyId = "pha-1",
            commercialName = "Farmacia Carol Naco",
            address = "Calle Fantino Falco #12",
            primaryPhone = "809-555-4444",
            homeDelivery = true
        )
    )

    @Test
    fun `construye datasets por alcance completo, especialidad, centro medico y seleccion sin inventar datos`() {
        val full = MedicalDirectoryExporter.buildDataset(
            scope = DirectoryExportScope.COMPLETE_ALL,
            allDoctors = doctors,
            allFacilities = facilities,
            allPharmacies = pharmacies
        ).getOrThrow()
        assertEquals(4, full.totalCount)
        assertEquals(2, full.doctorsCount)
        assertEquals(1, full.facilitiesCount)
        assertEquals(1, full.pharmaciesCount)

        val bySpec = MedicalDirectoryExporter.buildDataset(
            scope = DirectoryExportScope.BY_SPECIALTY,
            allDoctors = doctors,
            allFacilities = facilities,
            allPharmacies = pharmacies,
            targetSpecialty = "Neurología"
        ).getOrThrow()
        assertEquals(1, bySpec.totalCount)
        assertEquals("Dra. Elena Ramírez", bySpec.records.single().name)

        val byFacility = MedicalDirectoryExporter.buildDataset(
            scope = DirectoryExportScope.BY_FACILITY,
            allDoctors = doctors,
            allFacilities = facilities,
            allPharmacies = pharmacies,
            targetFacilityId = "fac-1"
        ).getOrThrow()
        assertEquals(2, byFacility.totalCount) // Centro + Dra. Elena vinculada
        assertTrue(byFacility.records.any { it.id == "fac-1" })
        assertTrue(byFacility.records.any { it.id == "doc-1" })

        val selectedOnly = MedicalDirectoryExporter.buildDataset(
            scope = DirectoryExportScope.SELECTED_RECORDS,
            allDoctors = doctors,
            allFacilities = facilities,
            allPharmacies = pharmacies,
            selectedIds = setOf("doc-2", "pha-1")
        ).getOrThrow()
        assertEquals(listOf("doc-2", "pha-1"), selectedOnly.records.map { it.id })
        // Campos faltantes en doc-2 permanecen vacíos sin fabricación
        val soto = selectedOnly.records.first { it.id == "doc-2" }
        assertEquals("", soto.email)
        assertEquals("", soto.notesOrDescription)
    }

    @Test
    fun `falla con mensaje claro cuando no hay registros para el alcance seleccionado`() {
        val emptySpec = MedicalDirectoryExporter.buildDataset(
            scope = DirectoryExportScope.BY_SPECIALTY,
            allDoctors = doctors,
            allFacilities = facilities,
            allPharmacies = pharmacies,
            targetSpecialty = "Oftalmología"
        )
        assertTrue(emptySpec.isFailure)

        val emptySelected = MedicalDirectoryExporter.buildDataset(
            scope = DirectoryExportScope.SELECTED_RECORDS,
            allDoctors = doctors,
            allFacilities = facilities,
            allPharmacies = pharmacies,
            selectedIds = emptySet()
        )
        assertTrue(emptySelected.isFailure)
    }

    @Test
    fun `exporta csv json txt y xlsx validos con datos reales e identificacion institucional`() {
        val dataset = MedicalDirectoryExporter.buildDataset(
            scope = DirectoryExportScope.COMPLETE_ALL,
            allDoctors = doctors,
            allFacilities = facilities,
            allPharmacies = pharmacies,
            generatedBy = "Ronny Feliz"
        ).getOrThrow()

        val csvText = MedicalDirectoryExporter.buildCsvBytes(dataset).toString(Charsets.UTF_8)
        assertTrue(csvText.contains("INNOVATECH"))
        assertTrue(csvText.contains("Dra. Elena Ramírez"))
        assertTrue(csvText.contains("Farmacia Carol Naco"))

        val jsonText = MedicalDirectoryExporter.buildJsonString(dataset)
        assertTrue(jsonText.startsWith("{"))
        assertTrue(jsonText.contains("\"totalRecords\": 4"))
        assertTrue(jsonText.contains("\"name\": \"Centro Médico Moderno\""))
        assertFalse(jsonText.contains("null,\"notes"))

        val txtText = MedicalDirectoryExporter.buildTxtString(dataset)
        assertTrue(txtText.contains("MEDFAMILY"))
        assertTrue(txtText.contains("Dr. Carlos Soto"))

        val xlsxBytes = MedicalDirectoryExporter.buildXlsxBytes(dataset)
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.bufferedReader(Charsets.UTF_8).readText()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries["xl/worksheets/sheet2.xml"]?.contains("<autoFilter") == true)
        assertTrue(entries["xl/worksheets/sheet2.xml"]?.contains("Dra. Elena Ramírez") == true)
    }
}
