package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas del principio de seguridad de datos:
 * eliminar un elemento operativo nunca pierde ni corrompe su historial médico.
 */
class MedicationHistorySafetyTest {

    // ---------- Nombres históricos ----------

    @Test
    fun `historial conserva el nombre original aunque el medicamento ya no exista`() {
        val log = MedicationLog(
            logId = "log-1",
            medicationId = "35b6d1f4-8c1a-4c6f-9a1e-0f2b3c4d5e6f",
            medicationName = "Vitamina B12",
            estado = "tomado"
        )

        val name = MedicationDisplay.name(log.medicationName, null)

        assertEquals("Vitamina B12", name)
    }

    @Test
    fun `nunca se muestra un identificador interno como nombre`() {
        val log = MedicationLog(
            medicationId = "35b6d1f4-8c1a-4c6f-9a1e-0f2b3c4d5e6f"
        )

        val name = MedicationDisplay.name(log.medicationName, null)

        assertNotEquals(log.medicationId, name)
        assertFalse(name.contains("35b6d1f4"))
        assertEquals("Medicamento", name)
    }

    @Test
    fun `nombre resuelto se usa cuando no hay copia historica`() {
        assertEquals("Vitamina B12", MedicationDisplay.name("", "Vitamina B12"))
        assertEquals("Medicamento", MedicationDisplay.name(null, null))
        assertEquals("Medicamento", MedicationDisplay.name("   ", "  "))
    }

    // ---------- Visibilidad operativa ----------

    @Test
    fun `medicamento eliminado desaparece de la lista activa`() {
        val eliminado = Medication(
            medicationId = "m1",
            nombre = "Vitamina B12",
            activo = false,
            deletedAt = 1_000L,
            deletedBy = "uid"
        )

        assertFalse(RecordVisibility.isActive(eliminado))
    }

    @Test
    fun `tratamiento archivado y sus medicamentos no aparecen como activos`() {
        val tratamiento = Treatment(treatmentId = "t1", nombre = "Tratamiento", archived = true)
        val medicamento = TreatmentMedication(
            medicationId = "tm1",
            nombre = "Vitamina B12",
            archived = true,
            archivedByTreatment = true
        )

        assertFalse(RecordVisibility.isActive(tratamiento))
        assertFalse(RecordVisibility.isActive(medicamento))
        assertTrue(RecordVisibility.archivedTreatments(listOf(tratamiento)).contains(tratamiento))
        assertTrue(RecordVisibility.archivedTreatmentMedications(listOf(medicamento)).contains(medicamento))
    }

    @Test
    fun `restaurar devuelve el registro a la lista activa sin crear otro`() {
        val restaurado = Treatment(
            treatmentId = "t1",
            nombre = "Tratamiento",
            archived = false,
            deletedAt = null,
            deletedBy = ""
        )
        val medicamentoRestaurado = TreatmentMedication(
            medicationId = "tm1",
            nombre = "Vitamina B12",
            archived = false,
            archivedByTreatment = false
        )

        assertTrue(RecordVisibility.isActive(restaurado))
        assertTrue(RecordVisibility.isActive(medicamentoRestaurado))
        assertEquals("t1", restaurado.treatmentId)
        assertEquals("tm1", medicamentoRestaurado.medicationId)
    }

    @Test
    fun `un horario archivado deja de generar tomas pero puede restaurarse`() {
        val archivado = MedicationSchedule(
            scheduleId = "s1",
            medicationId = "m1",
            horaProgramada = "08:00",
            archived = true,
            archivedByMedication = true,
            deletedAt = 1_000L,
            deletedBy = "uid"
        )
        assertFalse(RecordVisibility.isActive(archivado))

        val restaurado = archivado.copy(archived = false, archivedByMedication = false, deletedAt = null, deletedBy = "")
        assertTrue(RecordVisibility.isActive(restaurado))
        assertEquals("s1", restaurado.scheduleId)
    }

    @Test
    fun `los modelos nuevos son retrocompatibles con documentos antiguos`() {
        val medication = Medication(medicationId = "m1", nombre = "Vitamina B12")
        val log = MedicationLog(logId = "l1", medicationId = "m1")
        val treatment = Treatment(treatmentId = "t1", nombre = "Tratamiento")
        val treatmentMedication = TreatmentMedication(medicationId = "tm1", nombre = "Vitamina B12")

        assertTrue(medication.activo)
        assertEquals(null, medication.deletedAt)
        assertEquals("", medication.deletedBy)
        assertEquals("", log.medicationName)
        assertFalse(treatment.archived)
        assertFalse(treatmentMedication.archived)
        assertFalse(treatmentMedication.archivedByTreatment)
        assertFalse(MedicationSchedule(scheduleId = "s1").archived)
        assertFalse(MedicationSchedule(scheduleId = "s1").archivedByMedication)
    }

    @Test
    fun `desvincular medicamento de tratamiento conserva registro activo e intacto en inventario`() {
        val treatmentMed = TreatmentMedication(
            medicationId = "tm-stock-1",
            familyId = "fam-1",
            treatmentId = "t-1",
            nombre = "Ibuprofeno",
            tipo = "pastilla",
            stockActual = 18.0,
            stockMinimo = 4.0,
            archived = true
        )
        val preservedInventory = Medication(
            medicationId = treatmentMed.medicationId,
            patientId = "paciente_principal",
            familyId = treatmentMed.familyId,
            nombre = treatmentMed.nombre,
            activo = true,
            stockDisponible = treatmentMed.stockActual > 0.0,
            tipo = treatmentMed.tipo,
            stockCantidad = treatmentMed.stockActual,
            stockMinimo = treatmentMed.stockMinimo
        )

        assertFalse(RecordVisibility.isActive(treatmentMed))
        assertTrue(RecordVisibility.isActive(preservedInventory))
        assertEquals(18.0, preservedInventory.stockCantidad, 0.0001)
        assertTrue(preservedInventory.stockDisponible)
    }
}
