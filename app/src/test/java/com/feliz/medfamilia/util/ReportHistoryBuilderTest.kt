package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AdministrationLog
import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.AdministrationStatus
import com.feliz.medfamilia.data.model.AuditLog
import com.feliz.medfamilia.data.model.DoseUnit
import com.feliz.medfamilia.data.model.DosingModality
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.MedicalAppointment
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportHistoryScope
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.zip.ZipInputStream

class ReportHistoryBuilderTest {

    private val refNow = LocalDateTime.of(2026, 12, 15, 10, 30)

    private fun buildSyntheticMultiYearTreatment(
        treatmentId: String,
        startDate: LocalDate,
        endDate: LocalDate,
        estado: String,
        totalDays: Int,
        dosesPerDay: Int = 1,
        skipGapStartIndex: Int = -1,
        skipGapLength: Int = 0
    ): ReportHistorySourceBundle {
        val medId = "med-$treatmentId"
        val patient = Patient(patientId = "pat-1", nombre = "Elena Martínez", familyId = "fam-1")
        val treatment = Treatment(
            treatmentId = treatmentId,
            familyId = "fam-1",
            userId = "u1",
            patientId = patient.patientId,
            patientName = patient.nombre,
            nombre = "Tratamiento Crónico $treatmentId",
            description = "Seguimiento continuo multianual",
            fechaInicio = startDate.toString(),
            fechaFin = if (estado == "Finalizado" || estado == "Completado") endDate.toString() else "",
            completedDate = if (estado == "Completado") endDate.toString() else "",
            estado = estado
        )
        val med = TreatmentMedication(
            medicationId = medId,
            familyId = "fam-1",
            treatmentId = treatmentId,
            nombre = "Levodopa 250mg",
            tipo = "pastilla",
            dosis = 250.0,
            frecuencia = "Diario",
            cantidadPorToma = 1.0,
            stockActual = 60.0,
            stockMinimo = 10.0
        )
        val schedules = (0 until dosesPerDay).map { slot ->
            val hour = 8 + slot * 6
            MedicationSchedule(
                scheduleId = "sch-$treatmentId-$slot",
                medicationId = medId,
                horaProgramada = String.format("%02d:00", hour),
                ventanaInicio = String.format("%02d:00", hour),
                ventanaFin = String.format("%02d:30", hour),
                dosis = 1.0,
                diasSemana = listOf("diario")
            )
        }

        val logs = mutableListOf<MedicationLog>()
        var dayOffset = 0
        while (dayOffset < totalDays) {
            if (skipGapStartIndex >= 0 && dayOffset in skipGapStartIndex until (skipGapStartIndex + skipGapLength)) {
                dayOffset++
                continue
            }
            val date = startDate.plusDays(dayOffset.toLong())
            if (date.isAfter(endDate)) break
            for (slot in 0 until dosesPerDay) {
                val hour = 8 + slot * 6
                val prog = String.format("%02d:00", hour)
                val status = when ((dayOffset + slot) % 10) {
                    0 -> "olvidado"
                    9 -> "pendiente"
                    else -> "tomado"
                }
                val fuera = status == "tomado" && (dayOffset % 7 == 0)
                val horaReal = if (status == "tomado") String.format("%02d:%02d", hour, if (fuera) 45 else 10) else null
                logs += MedicationLog(
                    logId = "log-${treatmentId}-${dayOffset}-${slot}",
                    medicationId = medId,
                    scheduleId = "sch-$treatmentId-$slot",
                    treatmentId = treatmentId,
                    familyId = "fam-1",
                    fecha = date.toString(),
                    horaProgramada = prog,
                    horaReal = horaReal,
                    estado = status,
                    fueraDeHorario = fuera,
                    userId = if (slot % 2 == 0) "u1" else "u2",
                    medicationName = med.nombre,
                    medicationType = med.tipo
                )
            }
            dayOffset++
        }

        return ReportHistorySourceBundle(
            module = ReportDataModule.TREATMENTS,
            scopeType = ReportHistoryScope.TREATMENT,
            requestedRange = ReportPeriodCalculator.fullHistoryUnboundedRange(refNow),
            treatmentIdFilter = treatmentId,
            currentUserUid = "u1",
            currentUserName = "Ronny Feliz",
            treatments = listOf(treatment),
            treatmentMedications = listOf(med),
            schedulesByMedication = mapOf(medId to schedules),
            medicationLogs = logs,
            patients = listOf(patient),
            familyMembers = listOf(
                FamilyMember(uid = "u1", name = "Ronny Feliz", role = "admin"),
                FamilyMember(uid = "u2", name = "María Feliz", role = "cuidador")
            ),
            userNames = mapOf("u1" to "Ronny Feliz", "u2" to "María Feliz"),
            familyName = "Familia Feliz",
            now = refNow,
            generatedAtDisplay = "15/12/2026 10:30:00"
        )
    }

    @Test
    fun `tratamiento de un mes completo conserva todos los registros en orden cronologico`() {
        val start = LocalDate.of(2026, 11, 15)
        val end = LocalDate.of(2026, 12, 15)
        val bundle = buildSyntheticMultiYearTreatment("tr-1m", start, end, "Activo", totalDays = 31)

        val report = ReportHistoryBuilder.build(bundle)

        assertTrue(report.isFullHistory)
        assertEquals(start.toString(), report.range.startDate)
        assertEquals(end.toString(), report.range.endDate)
        assertEquals(bundle.medicationLogs.size, report.rows.size)
        assertEquals(report.totalDosis, report.dosisTomadas + report.dosisOmitidas + report.dosisPendientes)
        assertTrue(report.rows.first().isoDate <= report.rows.last().isoDate)
    }

    @Test
    fun `tratamiento activo de un ano y finalizado de tres anos generan historial completo sin recortes`() {
        // 1 año activo
        val start1y = LocalDate.of(2025, 12, 15)
        val end1y = LocalDate.of(2026, 12, 15)
        val bundle1y = buildSyntheticMultiYearTreatment("tr-1y", start1y, end1y, "Activo", totalDays = 366)
        val report1y = ReportHistoryBuilder.build(bundle1y)
        assertEquals(366, report1y.rows.size)
        assertEquals("En curso · Estado: Activo", report1y.treatmentEndDateOrStatus)

        // 3 años finalizado con brecha sin registros de 10 días en el año 2
        val start3y = LocalDate.of(2023, 12, 15)
        val end3y = LocalDate.of(2026, 12, 14)
        val bundle3y = buildSyntheticMultiYearTreatment(
            treatmentId = "tr-3y",
            startDate = start3y,
            endDate = end3y,
            estado = "Finalizado",
            totalDays = 1096,
            skipGapStartIndex = 400,
            skipGapLength = 10
        )
        val report3y = ReportHistoryBuilder.build(bundle3y)

        assertEquals(bundle3y.medicationLogs.size, report3y.rows.size)
        assertEquals("2023-12-15", report3y.range.startDate)
        assertEquals("2026-12-15", report3y.range.endDate)
        assertTrue(report3y.totalDurationLabel.contains("3 años"))
        assertTrue(report3y.treatmentEndDateOrStatus.contains("Finalizado"))
        assertTrue(report3y.gapPeriods.any { it.missingDays == 10L })
        // Verifica paridad exacta BD vs reporte
        val expectedTaken = bundle3y.medicationLogs.count { it.estado == "tomado" }
        val expectedMissed = bundle3y.medicationLogs.count { it.estado == "olvidado" }
        val expectedPending = bundle3y.medicationLogs.count { it.estado == "pendiente" }
        assertEquals(expectedTaken, report3y.dosisTomadas)
        assertEquals(expectedMissed, report3y.dosisOmitidas)
        assertEquals(expectedPending, report3y.dosisPendientes)
    }

    @Test
    fun `tratamiento de cinco anos con cinco mil administraciones exporta 100 por ciento en XLSX, CSV, JSON y TXT`() {
        val start5y = LocalDate.of(2021, 12, 15)
        val end5y = LocalDate.of(2026, 12, 15)
        // 1,827 días * 3 tomas diarias = 5,481 registros
        val baseBundle = buildSyntheticMultiYearTreatment(
            treatmentId = "tr-5y",
            startDate = start5y,
            endDate = end5y,
            estado = "Completado",
            totalDays = 1827,
            dosesPerDay = 3
        )
        // Añadir duplicado intencional del primer log para validar protección contra duplicación
        val withDup = baseBundle.medicationLogs + baseBundle.medicationLogs.first()
        val report = ReportHistoryBuilder.build(baseBundle.copy(medicationLogs = withDup))

        assertEquals(baseBundle.medicationLogs.size, report.rows.size)
        assertTrue(report.rows.size > 5000)
        // Orden cronológico estricto del más antiguo al más reciente
        for (i in 0 until report.rows.size - 1) {
            val curKey = "${report.rows[i].isoDate}|${report.rows[i].time}"
            val nextKey = "${report.rows[i + 1].isoDate}|${report.rows[i + 1].time}"
            assertTrue("Desorden cronológico en índice $i: $curKey > $nextKey", curKey <= nextKey)
        }

        val exportData = report.toExportData()
        val xlsxBytes = ReportExporter.buildExcelXlsxBytes(exportData)
        assertTrue(xlsxBytes.isNotEmpty())

        var hasSheet1 = false
        var hasSheet2 = false
        var hasSheet3 = false
        var sheet2Xml = ""
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                when (entry.name) {
                    "xl/worksheets/sheet1.xml" -> hasSheet1 = true
                    "xl/worksheets/sheet2.xml" -> {
                        hasSheet2 = true
                        sheet2Xml = zis.bufferedReader(Charsets.UTF_8).readText()
                    }
                    "xl/worksheets/sheet3.xml" -> hasSheet3 = true
                }
                zis.closeEntry()
            }
        }
        assertTrue(hasSheet1 && hasSheet2 && hasSheet3)
        // Header row r="1" + all N data rows present up to last row index
        val expectedLastRowNum = report.rows.size + 1
        assertTrue(sheet2Xml.contains("""<row r="$expectedLastRowNum">"""))

        val csv = ReportExporter.buildCsvContent(exportData)
        assertTrue(csv.contains("Registros incluidos,${report.rows.size}"))

        val json = ReportExporter.buildJsonContent(exportData)
        assertTrue(json.contains("\"totalRecords\": ${report.rows.size}"))
        assertTrue(json.contains("\"isFullHistory\": true"))

        val txt = ReportExporter.buildTxtContent(exportData)
        assertTrue(txt.contains("REPORTE COMPLETO – TODO EL HISTORIAL"))
        assertTrue(txt.contains("Total de registros     : ${report.rows.size}"))
    }

    @Test
    fun `historial con reversiones, correcciones y cambios de programacion separa fechas originales`() {
        val base = buildSyntheticMultiYearTreatment(
            treatmentId = "tr-rev",
            startDate = LocalDate.of(2024, 6, 1),
            endDate = LocalDate.of(2024, 6, 10),
            estado = "Activo",
            totalDays = 10
        )
        val medId = "med-tr-rev"
        val plans = listOf(
            AdministrationPlan(
                planId = "pl-1",
                treatmentId = "tr-rev",
                medicationId = medId,
                version = 1,
                effectiveFromDate = "2024-06-01",
                effectiveUntilDate = "2024-06-05",
                modality = DosingModality.FIXED,
                unit = DoseUnit.TABLETS,
                defaultQuantity = 1.0,
                createdByUid = "u1"
            ),
            AdministrationPlan(
                planId = "pl-2",
                treatmentId = "tr-rev",
                medicationId = medId,
                version = 2,
                effectiveFromDate = "2024-06-06",
                modality = DosingModality.FIXED,
                unit = DoseUnit.TABLETS,
                defaultQuantity = 2.0,
                changeReason = "Ajuste clínico tras evaluación",
                createdByUid = "u1"
            )
        )
        val adminLogs = listOf(
            AdministrationLog(
                logId = "al-corr-1",
                treatmentId = "tr-rev",
                medicationId = medId,
                pacienteNombre = "Elena Martínez",
                scheduledDate = "2024-06-03",
                scheduledTime = "08:00",
                prescribedQuantity = 1.0,
                administeredQuantity = 1.0,
                status = AdministrationStatus.TAKEN_AS_PRESCRIBED,
                deviationReason = "Corrección posterior confirmada",
                correctsLogId = "log-tr-rev-2-0",
                recordedByUid = "u2"
            )
        )
        val stockMvs = listOf(
            StockMovement(
                movementId = "sm-rev-1",
                familyId = "fam-1",
                treatmentId = "tr-rev",
                medicationId = medId,
                medicationName = "Levodopa 250mg",
                fecha = "2024-06-04",
                hora = "09:15",
                accion = "reversion",
                cantidadModificada = 1.0,
                usuarioResponsable = "Ronny Feliz",
                estadoAnterior = "tomado",
                estadoNuevo = "pendiente",
                logId = "log-tr-rev-3-0"
            )
        )
        val audits = listOf(
            AuditLog(
                auditId = "aud-rev-1",
                userId = "u1",
                userName = "Ronny Feliz",
                familyId = "fam-1",
                action = "revert_medication_log",
                entityType = "medication",
                entityId = medId,
                entityName = "Levodopa 250mg",
                beforeState = "tomado",
                afterState = "pendiente",
                reason = "Marcado por error",
                timestamp = 1717500000000L // Jun 2024
            )
        )

        val report = ReportHistoryBuilder.build(
            base.copy(
                administrationPlans = plans,
                administrationLogs = adminLogs,
                stockMovements = stockMvs,
                auditLogs = audits
            )
        )

        assertTrue(report.reversionsCount >= 2)
        assertTrue(report.modificationsCount >= 1)
        assertTrue(report.reversionsAndModifications.any { it.eventType == "Reversión" && it.responsible == "Ronny Feliz" })
        assertTrue(report.reversionsAndModifications.any { it.eventType == "Corrección" })
        assertTrue(report.reversionsAndModifications.any { it.eventType == "Cambio de programación" && it.reasonOrDetail.contains("Ajuste clínico") })
        // La fila de corrección preserva la fecha original de administración (2024-06-03) y se marca como revisión
        val correctionRow = report.rows.firstOrNull { it.isRevision && it.isoDate == "2024-06-03" }
        assertTrue(correctionRow != null && correctionRow.entryType == "Corrección")
        assertTrue(report.rows.any { !it.isRevision && it.entryType == "Registro original" })
    }

    @Test
    fun `alcances por integrante familiar y citas medicas filtran con precision sin mezclar datos`() {
        val base = buildSyntheticMultiYearTreatment(
            treatmentId = "tr-scope",
            startDate = LocalDate.of(2025, 1, 1),
            endDate = LocalDate.of(2025, 1, 6),
            estado = "Activo",
            totalDays = 6,
            dosesPerDay = 2
        )
        val appts = listOf(
            MedicalAppointment(
                appointmentId = "ap-1",
                patientId = "pat-1",
                familyId = "fam-1",
                title = "Neurología control",
                appointmentDate = "2025-01-03",
                startTime = "10:00",
                status = com.feliz.medfamilia.data.model.AppointmentStatus.COMPLETED
            ),
            MedicalAppointment(
                appointmentId = "ap-2",
                patientId = "pat-2",
                familyId = "fam-1",
                title = "Pediatría otro paciente",
                appointmentDate = "2025-01-04",
                startTime = "11:00",
                status = com.feliz.medfamilia.data.model.AppointmentStatus.SCHEDULED
            )
        )

        val memberOnlyReport = ReportHistoryBuilder.build(
            base.copy(
                scopeType = ReportHistoryScope.FAMILY_MEMBER,
                treatmentIdFilter = "",
                memberUidFilter = "u2"
            )
        )
        assertTrue(memberOnlyReport.rows.isNotEmpty())
        assertTrue(memberOnlyReport.rows.all { it.responsible == "María Feliz" })
        assertFalse(memberOnlyReport.rows.any { it.responsible == "Ronny Feliz" })

        val patApptsReport = ReportHistoryBuilder.build(
            base.copy(
                module = ReportDataModule.APPOINTMENTS,
                scopeType = ReportHistoryScope.PATIENT,
                treatmentIdFilter = "",
                patientFilterId = "pat-1",
                appointments = appts
            )
        )
        assertEquals(1, patApptsReport.rows.size)
        assertTrue(patApptsReport.rows.first().medication.contains("Neurología control"))
    }
}
