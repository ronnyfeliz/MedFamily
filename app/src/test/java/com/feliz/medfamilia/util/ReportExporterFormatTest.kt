package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ReportTreatmentSummary
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportExporterFormatTest {

    private fun sampleData() = ReportExportData(
        title = "Seguimiento Amoxicilina",
        period = "Semana 50 · 2026 (07 dic 2026 - 13 dic 2026)",
        generatedAt = "14/12/2026 22:15:00",
        scope = "Tratamiento: Amoxicilina | Paciente: Juan Pérez",
        filters = "Estado: Todos",
        totalScheduled = 4,
        completed = 3,
        pending = 1,
        missed = 0,
        outOfSchedule = 1,
        compliancePercent = 75,
        notes = "Buen cumplimiento \"general\".",
        startDate = "2026-12-07",
        endDate = "2026-12-13",
        periodModality = "Semanal",
        module = "Tratamientos",
        generatedBy = "Ronny Feliz",
        rows = listOf(
            ReportExportRow(
                date = "07 dic 2026",
                time = "08:05",
                patient = "Juan Pérez",
                treatment = "Amoxicilina",
                medication = "Amoxicilina 500mg",
                status = "Tomado",
                responsible = "Ronny Feliz",
                observation = "Sin novedades"
            )
        )
    )

    @Test
    fun `json exporta estructura valida y escapa caracteres correctamente`() {
        val raw = ReportExporter.buildJsonContent(sampleData())

        assertTrue(raw.startsWith("{"))
        assertTrue(raw.endsWith("}"))
        assertTrue(raw.contains("\"schemaVersion\": \"2.0\""))
        assertTrue(raw.contains("\"developer\": \"Innovatech\""))
        assertTrue(raw.contains("\"startDate\": \"2026-12-07\""))
        assertTrue(raw.contains("\"endDate\": \"2026-12-13\""))
        assertTrue(raw.contains("\"compliancePercent\": 75"))
        assertTrue(raw.contains("\"medication\": \"Amoxicilina 500mg\""))
        assertTrue(raw.contains("\\\"general\\\""))
    }

    @Test
    fun `txt, csv y excel xml conservan identificacion institucional y datos reales`() {
        val data = sampleData()

        val txt = ReportExporter.buildTxtContent(data)
        assertTrue(txt.contains("MEDFAMILY"))
        assertTrue(txt.contains("INNOVATECH"))
        assertTrue(txt.contains("75%"))
        assertTrue(txt.contains("Juan Pérez"))

        val csv = ReportExporter.buildCsvContent(data)
        assertTrue(csv.contains("\"Juan Pérez\""))
        assertTrue(csv.contains("Cumplimiento (%),75"))

        val xls = ReportExporter.buildExcelXmlContent(data)
        assertTrue(xls.contains("<Workbook"))
        assertTrue(xls.contains("ss:Name=\"Resumen\""))
        assertTrue(xls.contains("ss:Name=\"Detalle\""))
        assertTrue(xls.contains("Amoxicilina 500mg"))
    }

    @Test
    fun `generacion consecutiva y grandes volumenes en todos los formatos de texto y hojas`() {
        val largeRows = (1..500).map { i ->
            ReportExportRow(
                date = "01 dic 2026",
                time = String.format("%02d:00", i % 24),
                patient = "Paciente $i",
                treatment = "Tratamiento Largo",
                medication = "Medicamento $i & Especial <tag>",
                status = if (i % 3 == 0) "Omitido" else "Tomado",
                responsible = "Cuidador $i",
                observation = "Obs #$i"
            )
        }
        val base = sampleData().copy(totalScheduled = 500, completed = 334, missed = 166, pending = 0, rows = largeRows)

        repeat(5) { idx ->
            val iterData = base.copy(title = "Reporte Consecutivo #$idx")
            val json = ReportExporter.buildJsonContent(iterData)
            val txt = ReportExporter.buildTxtContent(iterData)
            val csv = ReportExporter.buildCsvContent(iterData)
            val xls = ReportExporter.buildExcelXmlContent(iterData)

            assertTrue(json.contains("\"totalRecords\": 500"))
            assertTrue(txt.contains("Paciente 500"))
            assertTrue(csv.contains("\"Medicamento 500 & Especial <tag>\""))
            assertTrue(xls.contains("Medicamento 500 &amp; Especial &lt;tag&gt;"))
        }
    }

    @Test
    fun `xlsx real empaqueta libro OOXML valido con tres hojas sin perder registros`() {
        val data = sampleData().copy(
            isFullHistory = true,
            reportSubtitle = "REPORTE COMPLETO – TODO EL HISTORIAL"
        )
        val bytes = ReportExporter.buildExcelXlsxBytes(data)
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entries[entry.name] = zis.bufferedReader(Charsets.UTF_8).readText()
                zis.closeEntry()
            }
        }
        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet2.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet3.xml"))
        assertTrue(entries["xl/workbook.xml"]!!.contains("Historial_Completo"))
        assertTrue(entries["xl/worksheets/sheet2.xml"]!!.contains("Amoxicilina 500mg"))
    }

    @Test
    fun `todos los formatos textuales y xlsx incluyen tabla obligatoria de tratamientos con paciente inicio fin y estado`() {
        val treatments = listOf(
            ReportTreatmentSummary(
                treatmentId = "tr-1",
                patientName = "Carlos López",
                treatmentName = "Fisioterapia",
                startDate = "10/12/2026",
                endDate = "Sin finalizar",
                status = "En curso"
            ),
            ReportTreatmentSummary(
                treatmentId = "tr-2",
                patientName = "Ana Torres",
                treatmentName = "Terapia respiratoria",
                startDate = "01/11/2026",
                endDate = "30/11/2026",
                status = "Completado"
            ),
            ReportTreatmentSummary(
                treatmentId = "tr-3",
                patientName = "Luis Pérez",
                treatmentName = "Rehabilitación",
                startDate = "20/12/2026",
                endDate = "Sin finalizar",
                status = "Pendiente"
            )
        )
        val data = sampleData().copy(
            treatmentSummaries = treatments,
            rows = listOf(
                ReportExportRow(
                    date = "10 dic 2026",
                    time = "09:00",
                    patient = "Carlos López",
                    treatment = "Fisioterapia",
                    medication = "Sesión matutina",
                    status = "Tomado",
                    responsible = "Ronny Feliz"
                ),
                ReportExportRow(
                    date = "15 nov 2026",
                    time = "11:00",
                    patient = "Ana Torres",
                    treatment = "Terapia respiratoria",
                    medication = "Broncodilatador",
                    status = "Tomado",
                    responsible = "Ronny Feliz"
                )
            )
        )

        assertTrue(ReportExporter.validateForExport(data).isSuccess)

        val csv = ReportExporter.buildCsvContent(data)
        assertTrue(csv.contains("Identificación y seguimiento de tratamientos"))
        assertTrue(csv.contains("Paciente,Tratamiento,Fecha de inicio,Fecha de finalización,Estado"))
        assertTrue(csv.contains("\"Carlos López\",\"Fisioterapia\",\"10/12/2026\",\"Sin finalizar\",\"En curso\""))
        assertTrue(csv.contains("\"Ana Torres\",\"Terapia respiratoria\",\"01/11/2026\",\"30/11/2026\",\"Completado\""))
        assertTrue(csv.contains("\"Luis Pérez\",\"Rehabilitación\",\"20/12/2026\",\"Sin finalizar\",\"Pendiente\""))

        val json = ReportExporter.buildJsonContent(data)
        assertTrue(json.contains("\"treatmentSummaries\": ["))
        assertTrue(json.contains("\"patient\": \"Carlos López\""))
        assertTrue(json.contains("\"treatment\": \"Fisioterapia\""))
        assertTrue(json.contains("\"startDate\": \"10/12/2026\""))
        assertTrue(json.contains("\"endDate\": \"Sin finalizar\""))
        assertTrue(json.contains("\"status\": \"En curso\""))
        assertTrue(json.contains("\"endDate\": \"30/11/2026\""))
        assertTrue(json.contains("\"status\": \"Completado\""))

        val txt = ReportExporter.buildTxtContent(data)
        assertTrue(txt.contains("IDENTIFICACIÓN Y SEGUIMIENTO DE TRATAMIENTOS (3)"))
        assertTrue(txt.contains("Paciente"))
        assertTrue(txt.contains("Tratamiento"))
        assertTrue(txt.contains("Carlos López"))
        assertTrue(txt.contains("10/12/2026"))
        assertTrue(txt.contains("Sin finalizar"))
        assertTrue(txt.contains("Ana Torres"))
        assertTrue(txt.contains("30/11/2026"))
        assertTrue(txt.contains("Completado"))

        val xml = ReportExporter.buildExcelXmlContent(data)
        assertTrue(xml.contains("IDENTIFICACIÓN Y SEGUIMIENTO DE TRATAMIENTOS"))
        assertTrue(xml.contains("Fecha de finalización"))
        assertTrue(xml.contains("Carlos López"))
        assertTrue(xml.contains("Terapia respiratoria"))
        assertTrue(xml.contains("Fecha inicio tratamiento"))

        val xlsxBytes = ReportExporter.buildExcelXlsxBytes(data)
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entries[entry.name] = zis.bufferedReader(Charsets.UTF_8).readText()
                zis.closeEntry()
            }
        }
        val sheet1 = entries["xl/worksheets/sheet1.xml"]!!
        val sheet2 = entries["xl/worksheets/sheet2.xml"]!!
        assertTrue(sheet1.contains("IDENTIFICACIÓN Y SEGUIMIENTO DE TRATAMIENTOS"))
        assertTrue(sheet1.contains("Paciente"))
        assertTrue(sheet1.contains("Tratamiento"))
        assertTrue(sheet1.contains("Fecha de inicio"))
        assertTrue(sheet1.contains("Fecha de finalización"))
        assertTrue(sheet1.contains("Carlos López"))
        assertTrue(sheet1.contains("10/12/2026"))
        assertTrue(sheet1.contains("Sin finalizar"))
        assertTrue(sheet1.contains("Ana Torres"))
        assertTrue(sheet1.contains("30/11/2026"))
        assertTrue(sheet2.contains("Fecha inicio tratamiento"))
        assertTrue(sheet2.contains("Fecha fin tratamiento"))
        assertTrue(sheet2.contains("Estado del tratamiento"))
        assertTrue(sheet2.contains("10/12/2026"))
        assertTrue(sheet2.contains("30/11/2026"))
    }

    @Test
    fun `validateForExport rechaza tratamientos con datos incompletos o fechas ficticias`() {
        val missingPatient = sampleData().copy(
            treatmentSummaries = listOf(
                ReportTreatmentSummary(
                    treatmentId = "t-bad-1",
                    patientName = "",
                    treatmentName = "Fisioterapia",
                    startDate = "10/12/2026",
                    endDate = "Sin finalizar",
                    status = "En curso"
                )
            )
        )
        assertFalse(ReportExporter.validateForExport(missingPatient).isSuccess)

        val completedWithoutDate = sampleData().copy(
            treatmentSummaries = listOf(
                ReportTreatmentSummary(
                    treatmentId = "t-bad-2",
                    patientName = "Ana Torres",
                    treatmentName = "Terapia",
                    startDate = "01/11/2026",
                    endDate = "Sin finalizar",
                    status = "Completado"
                )
            )
        )
        assertFalse(ReportExporter.validateForExport(completedWithoutDate).isSuccess)

        val fakeEndOnActive = sampleData().copy(
            treatmentSummaries = listOf(
                ReportTreatmentSummary(
                    treatmentId = "t-bad-3",
                    patientName = "Carlos López",
                    treatmentName = "Fisioterapia",
                    startDate = "10/12/2026",
                    endDate = "31/12/2026",
                    status = "En curso"
                )
            )
        )
        assertFalse(ReportExporter.validateForExport(fakeEndOnActive).isSuccess)
    }
}
