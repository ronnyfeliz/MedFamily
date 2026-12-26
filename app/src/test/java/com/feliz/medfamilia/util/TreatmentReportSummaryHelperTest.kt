package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportHistoryScope
import com.feliz.medfamilia.data.model.Treatment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class TreatmentReportSummaryHelperTest {

    @Test
    fun `tratamiento en curso con fechaFin planeada futura muestra Sin finalizar y formato DD MM AAAA`() {
        val tr = Treatment(
            treatmentId = "t1",
            patientId = "p1",
            patientName = "Carlos López",
            nombre = "Fisioterapia",
            fechaInicio = "2026-12-10",
            fechaFin = "2027-02-15",
            estado = "Activo"
        )
        val summary = TreatmentReportSummaryHelper.buildSummary(tr)
        assertTrue(summary.isValid)
        assertEquals("Carlos López", summary.patientName)
        assertEquals("Fisioterapia", summary.treatmentName)
        assertEquals("10/12/2026", summary.startDate)
        assertEquals("Sin finalizar", summary.endDate)
        assertEquals("En curso", summary.status)
    }

    @Test
    fun `tratamiento completado toma fechas reales almacenadas sin inventar`() {
        val tr = Treatment(
            treatmentId = "t2",
            patientId = "p2",
            patientName = "",
            nombre = "Terapia respiratoria",
            fechaInicio = "2026-11-01",
            completedDate = "2026-11-30",
            estado = "Completado"
        )
        val patients = mapOf("p2" to Patient(patientId = "p2", nombre = "Ana Torres"))
        val summary = TreatmentReportSummaryHelper.buildSummary(tr, patients)
        assertTrue(summary.isValid)
        assertEquals("Ana Torres", summary.patientName)
        assertEquals("01/11/2026", summary.startDate)
        assertEquals("30/11/2026", summary.endDate)
        assertEquals("Completado", summary.status)
    }

    @Test
    fun `tratamientos pendientes y cancelados reflejan estado real sin fechas ficticias`() {
        val pending = Treatment(
            treatmentId = "t3",
            patientName = "Luis Gómez",
            nombre = "Control cardiológico",
            fechaInicio = "2026-12-20",
            fechaFin = "2027-01-20",
            estado = "Pendiente"
        )
        val cancelledNoDate = Treatment(
            treatmentId = "t4",
            patientName = "María Ruiz",
            nombre = "Rehabilitación",
            fechaInicio = "2026-10-05",
            estado = "Cancelado"
        )
        val cancelledWithRealDate = Treatment(
            treatmentId = "t5",
            patientName = "Elena Díaz",
            nombre = "Vitaminoterapia",
            fechaInicio = "2026-10-05",
            finalizedAt = "2026-10-18T14:30:00",
            estado = "Cancelado"
        )

        val sPend = TreatmentReportSummaryHelper.buildSummary(pending)
        assertTrue(sPend.isValid)
        assertEquals("Pendiente", sPend.status)
        assertEquals("Sin finalizar", sPend.endDate)

        val sCancNo = TreatmentReportSummaryHelper.buildSummary(cancelledNoDate)
        assertTrue(sCancNo.isValid)
        assertEquals("Cancelado", sCancNo.status)
        assertEquals("Sin finalizar", sCancNo.endDate)

        val sCancDate = TreatmentReportSummaryHelper.buildSummary(cancelledWithRealDate)
        assertTrue(sCancDate.isValid)
        assertEquals("Cancelado", sCancDate.status)
        assertEquals("18/10/2026", sCancDate.endDate)
    }

    @Test
    fun `detecta registros incompletos sin paciente fecha de inicio o fecha de fin en completado`() {
        val badNoPatient = Treatment(
            treatmentId = "bad1",
            patientName = "",
            nombre = "Kinesiología",
            fechaInicio = "2026-12-01",
            estado = "Activo"
        )
        assertFalse(TreatmentReportSummaryHelper.buildSummary(badNoPatient).isValid)

        val badNoStart = Treatment(
            treatmentId = "bad2",
            patientName = "Carlos López",
            nombre = "Fisioterapia",
            fechaInicio = "",
            estado = "Activo"
        )
        assertFalse(TreatmentReportSummaryHelper.buildSummary(badNoStart).isValid)

        val badCompletedNoEnd = Treatment(
            treatmentId = "bad3",
            patientName = "Carlos López",
            nombre = "Fisioterapia",
            fechaInicio = "2026-11-01",
            estado = "Completado"
        )
        assertFalse(TreatmentReportSummaryHelper.buildSummary(badCompletedNoEnd).isValid)
    }

    @Test
    fun `ReportHistoryBuilder pobla treatmentSummaries multiples y propaga validacion`() {
        val now = LocalDateTime.of(2026, 12, 15, 10, 0)
        val p1 = Patient(patientId = "p1", nombre = "Carlos López")
        val p2 = Patient(patientId = "p2", nombre = "Ana Torres")
        val tr1 = Treatment(
            treatmentId = "tr1",
            familyId = "fam1",
            patientId = "p1",
            patientName = "Carlos López",
            nombre = "Fisioterapia",
            fechaInicio = "2026-12-10",
            estado = "Activo"
        )
        val tr2 = Treatment(
            treatmentId = "tr2",
            familyId = "fam1",
            patientId = "p2",
            patientName = "Ana Torres",
            nombre = "Terapia respiratoria",
            fechaInicio = "2026-11-01",
            completedDate = "2026-11-30",
            estado = "Completado"
        )
        val bundle = ReportHistorySourceBundle(
            module = ReportDataModule.TREATMENTS,
            scopeType = ReportHistoryScope.ALL,
            requestedRange = ReportPeriodCalculator.fullHistoryUnboundedRange(now),
            currentUserUid = "u1",
            currentUserName = "Ronny Feliz",
            treatments = listOf(tr1, tr2),
            patients = listOf(p1, p2),
            medicationLogs = listOf(
                MedicationLog(
                    logId = "l1",
                    treatmentId = "tr1",
                    medicationId = "m1",
                    medicationName = "Ibuprofeno",
                    familyId = "fam1",
                    fecha = "2026-12-12",
                    horaProgramada = "08:00",
                    estado = "tomado",
                    userId = "u1"
                ),
                MedicationLog(
                    logId = "l2",
                    treatmentId = "tr2",
                    medicationId = "m2",
                    medicationName = "Salbutamol",
                    familyId = "fam1",
                    fecha = "2026-11-15",
                    horaProgramada = "09:00",
                    estado = "tomado",
                    userId = "u1"
                )
            ),
            now = now
        )

        val result = ReportHistoryBuilder.build(bundle)
        assertTrue(result.validationWarnings.isEmpty())
        assertEquals(2, result.treatmentSummaries.size)
        val ana = result.treatmentSummaries.first { it.patientName == "Ana Torres" }
        assertEquals("01/11/2026", ana.startDate)
        assertEquals("30/11/2026", ana.endDate)
        assertEquals("Completado", ana.status)

        val carlos = result.treatmentSummaries.first { it.patientName == "Carlos López" }
        assertEquals("10/12/2026", carlos.startDate)
        assertEquals("Sin finalizar", carlos.endDate)
        assertEquals("En curso", carlos.status)

        val exportData = result.toExportData()
        assertTrue(ReportExporter.validateForExport(exportData).isSuccess)
    }
}
