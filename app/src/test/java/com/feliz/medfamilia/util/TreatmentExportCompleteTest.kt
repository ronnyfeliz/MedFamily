package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentSuspension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class TreatmentExportCompleteTest {

    private fun buildSampleDoc(
        options: TreatmentExportOptions = TreatmentExportOptions(),
        includeBirthDate: Boolean = true,
        adminYearsSpan: Boolean = false
    ): TreatmentExportDocument {
        val medActive = ExportedTreatmentMedication(
            medicationId = "med_act",
            nombre = "Metformina",
            tipo = "pastilla",
            presentacion = "Pastilla",
            unidadMedida = "Pastillas",
            dosisPrescrita = 850.0,
            cantidadPorToma = 1.0,
            frecuencia = "Cada 12 horas",
            stockActual = 40.0,
            stockMinimo = 10.0,
            archived = false,
            modalityCode = "FIXED",
            modalityLabel = "Dosis fija",
            planVersion = 1,
            effectiveFromDate = "2024-01-10",
            effectiveUntilDate = null,
            daysOfWeekLabels = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"),
            schedules = listOf(
                ExportedScheduleSlot("s1", "08:00", "09:00", 1.0, listOf("diario")),
                ExportedScheduleSlot("s2", "20:00", "21:00", 1.0, listOf("diario"))
            ),
            phases = emptyList(),
            customEntries = emptyList(),
            prnDetails = null,
            planVersions = emptyList(),
            concentracion = "850 mg",
            viaAdministracion = "Oral",
            fechaInicio = "2024-01-10",
            fechaFin = "",
            indicaciones = "Tomar con comidas",
            observaciones = if (options.includeObservations) "Control glucémico" else "",
            estadoMedicamento = "Activo"
        )
        val medDeleted = medActive.copy(
            medicationId = "med_del",
            nombre = "Ibuprofeno Legacy",
            archived = true,
            estadoMedicamento = "Eliminado (con historial)",
            deletedAtMillis = 1710000000000L
        )
        val trActive = ExportedTreatmentRecord(
            treatmentId = "tr_act",
            familyId = "fam_1",
            userId = "uid_owner12345678901234",
            ownerId = "uid_owner12345678901234",
            patientId = "pat_1",
            patientName = "Juan Pérez",
            nombre = "Control Diabetes & Presión",
            tipoTratamiento = "Dosis fija",
            description = if (options.includeObservations) "Seguimiento continuo" else "",
            estado = "Activo",
            fechaInicio = "2024-01-10",
            fechaFin = "",
            completedDate = "",
            completedTime = "",
            completionDurationText = "",
            completionPercentage = 72,
            responsibleProfessional = if (options.includeProfessionalInfo) "Dr. Luis Gómez" else "",
            assignedMemberNames = listOf("Ronny Feliz"),
            notas = if (options.includeObservations) "Monitorear en ayunas" else "",
            suspendReason = "",
            archived = false,
            medications = listOf(medActive, medDeleted),
            patientBirthDate = if (includeBirthDate) "1960-05-14" else "",
            familyName = "Familia Feliz",
            creatorName = "Ronny Feliz",
            createdAtMillis = 1704844800000L,
            createdAtDisplay = "10/01/2024 08:00",
            duracionCalendario = "2 años y 11 meses",
            duracionEfectiva = "2 años y 10 meses",
            tiempoSuspensionAcumulado = "12 días",
            suspensionsCount = 1,
            financialSummary = if (options.includeFinancialInfo) "No aplica (sin costos registrados)" else ""
        )
        val trSuspended = trActive.copy(
            treatmentId = "tr_susp",
            nombre = "Terapia Temporal",
            estado = "Suspendido",
            suspendReason = if (options.includeObservations) "Pausa quirúrgica" else "",
            medications = listOf(medActive)
        )
        val trFinalized = trActive.copy(
            treatmentId = "tr_fin",
            nombre = "Ciclo Antibiótico 2025",
            estado = "Finalizado",
            fechaInicio = "2025-03-01",
            fechaFin = "2025-03-14",
            finalizedAt = "2025-03-14",
            finalizedByName = "Ronny Feliz",
            finalizationReason = if (options.includeObservations) "Esquema completado" else "",
            medications = listOf(medDeleted)
        )

        val admins = if (options.summaryOnly || !options.includeAdministrationHistory) {
            emptyList()
        } else if (adminYearsSpan) {
            (0 until 120).map { i ->
                val year = 2024 + (i / 40)
                val month = ((i % 12) + 1)
                val day = ((i % 27) + 1)
                ExportedAdministrationRecord(
                    logId = "log_$i",
                    sourceSystem = "medication_log",
                    treatmentId = "tr_act",
                    treatmentName = trActive.nombre,
                    patientId = "pat_1",
                    patientName = "Juan Pérez",
                    medicationId = if (i % 5 == 0) "med_del" else "med_act",
                    medicationName = if (i % 5 == 0) "Ibuprofeno Legacy" else "Metformina",
                    scheduledDate = String.format("%04d-%02d-%02d", year, month, day),
                    scheduledTime = "08:00",
                    actualTime = "08:04",
                    administeredAtMillis = 0L,
                    estado = if (i % 7 == 0) "No tomado" else "Tomado",
                    prescribedQuantity = 1.0,
                    administeredQuantity = if (i % 7 == 0) 0.0 else 1.0,
                    unitLabel = "Pastillas",
                    isDifferentDose = false,
                    isNotTaken = i % 7 == 0,
                    fueraDeHorario = false,
                    motivoORazon = if (options.includeObservations && i % 7 == 0) "Olvido" else "",
                    observaciones = if (options.includeObservations) "Registro histórico #$i" else "",
                    responsibleName = "Ronny Feliz",
                    responsibleUid = "uid_owner12345678901234",
                    planId = "",
                    planVersion = null,
                    correctsLogId = if (options.includeReversions && i == 10) "log_9" else null,
                    supersededByLogId = null
                )
            }
        } else {
            listOf(
                ExportedAdministrationRecord(
                    logId = "log_1",
                    sourceSystem = "administration_log",
                    treatmentId = "tr_act",
                    treatmentName = trActive.nombre,
                    patientId = "pat_1",
                    patientName = "Juan Pérez",
                    medicationId = "med_del",
                    medicationName = "Ibuprofeno Legacy",
                    scheduledDate = "2024-02-01",
                    scheduledTime = "08:00",
                    actualTime = "08:15",
                    administeredAtMillis = 1706775300000L,
                    estado = "Tomado según lo indicado",
                    prescribedQuantity = 1.0,
                    administeredQuantity = 1.0,
                    unitLabel = "Pastillas",
                    isDifferentDose = false,
                    isNotTaken = false,
                    fueraDeHorario = false,
                    motivoORazon = "",
                    observaciones = if (options.includeObservations) "Sin molestias" else "",
                    responsibleName = "Ronny Feliz",
                    responsibleUid = "uid_owner12345678901234",
                    planId = "p1",
                    planVersion = 1,
                    correctsLogId = null,
                    supersededByLogId = null
                )
            )
        }

        val evolution = if (options.summaryOnly) {
            emptyList()
        } else {
            buildList {
                add(
                    ExportedTreatmentEvolutionEvent(
                        eventId = "ev_susp",
                        treatmentId = "tr_susp",
                        treatmentName = trSuspended.nombre,
                        date = "2025-05-01",
                        time = "10:00",
                        category = "Suspensión",
                        entityName = trSuspended.nombre,
                        previousState = "Activo",
                        newState = "Suspendido",
                        reason = if (options.includeObservations) "Pausa quirúrgica" else "",
                        responsibleName = "Ronny Feliz",
                        source = "treatments"
                    )
                )
                if (options.includeReversions) {
                    add(
                        ExportedTreatmentEvolutionEvent(
                            eventId = "ev_rev",
                            treatmentId = "tr_act",
                            treatmentName = trActive.nombre,
                            date = "2024-02-02",
                            time = "09:00",
                            category = "Reversión",
                            entityName = "Ibuprofeno Legacy",
                            previousState = "No tomado",
                            newState = "Tomado",
                            reason = if (options.includeObservations) "Corrección confirmada" else "",
                            responsibleName = "Ronny Feliz",
                            source = "stock_movements"
                        )
                    )
                }
            }
        }

        return TreatmentExportDocument(
            documentId = "doc_complete_01",
            title = "Tratamientos seleccionados (3)",
            subtitle = "Plan terapéutico completo",
            scope = TreatmentExportScope.MULTIPLE_TREATMENTS,
            scopeLabel = TreatmentExportScope.MULTIPLE_TREATMENTS.label,
            patientFilterSummary = "3 tratamiento(s) seleccionado(s)",
            generatedAtDisplay = "22/12/2026 20:45:00",
            generatedAtIso = "2026-12-23T00:45:00Z",
            generatedByName = "Ronny Feliz",
            generatedByUid = "uid_owner12345678901234",
            appVersion = "1.0.1",
            treatments = listOf(trActive, trSuspended, trFinalized),
            options = options,
            administrations = admins,
            reversionsAndEvolution = evolution,
            financialNote = if (options.includeFinancialInfo) "Costos solo en Terapias" else ""
        )
    }

    @Test
    fun `all 6 export formats are exposed in MedicalExportFormat`() {
        val names = MedicalExportFormat.entries.map { it.name }.toSet()
        assertEquals(setOf("PDF", "PNG", "XLSX", "CSV", "JSON", "TXT"), names)
    }

    @Test
    fun `XLSX export creates valid OOXML zip with all 5 required sheets and preserves deleted medication history`() {
        val doc = buildSampleDoc(adminYearsSpan = true)
        val bytes = MedicalExportFormatter.buildTreatmentXlsxBytes(doc)
        assertTrue(bytes.isNotEmpty())

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet2.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet3.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet4.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet5.xml"))

        val workbook = entries["xl/workbook.xml"]!!
        MedicalExportFormatter.TREATMENT_XLSX_SHEETS.forEach { sheetName ->
            assertTrue("Missing sheet: $sheetName", workbook.contains(sheetName))
        }

        assertTrue(entries["xl/worksheets/sheet1.xml"]!!.contains("Control Diabetes &amp; Presión"))
        assertTrue(entries["xl/worksheets/sheet2.xml"]!!.contains("Eliminado (con historial)"))
        assertTrue(entries["xl/worksheets/sheet2.xml"]!!.contains("Ibuprofeno Legacy"))
        assertTrue(entries["xl/worksheets/sheet3.xml"]!!.contains("08:00"))
        assertTrue(entries["xl/worksheets/sheet4.xml"]!!.contains("2024-"))
        assertTrue(entries["xl/worksheets/sheet4.xml"]!!.contains("2026-"))
        assertTrue(entries["xl/worksheets/sheet5.xml"]!!.contains("Reversión"))
    }

    @Test
    fun `CSV, JSON and TXT honor pre-export toggles and separate creation, start and end dates`() {
        val fullDoc = buildSampleDoc(
            options = TreatmentExportOptions(
                summaryOnly = false,
                includeAdministrationHistory = true,
                includeReversions = true,
                includeObservations = true,
                includeProfessionalInfo = true,
                includeFinancialInfo = true
            )
        )
        val csv = MedicalExportFormatter.buildTreatmentCsv(fullDoc)
        assertTrue(csv.contains("RESUMEN DE TRATAMIENTOS"))
        assertTrue(csv.contains("MEDICAMENTOS"))
        assertTrue(csv.contains("HISTORIAL DE ADMINISTRACIONES"))
        assertTrue(csv.contains("REVERSIONES Y MODIFICACIONES"))
        assertTrue(csv.contains("Ibuprofeno Legacy"))
        assertTrue(csv.contains("10/01/2024 08:00"))
        assertTrue(csv.contains("2024-01-10"))
        assertTrue(csv.contains("Sin fecha de finalización"))
        assertTrue(csv.contains("2025-03-14"))

        val json = MedicalExportFormatter.buildTreatmentJson(fullDoc)
        assertTrue(json.contains("\"schemaVersion\": \"2.0\""))
        assertTrue(json.contains("\"calendarDuration\": \"2 años y 11 meses\""))
        assertTrue(json.contains("\"effectiveDuration\": \"2 años y 10 meses\""))
        assertTrue(json.contains("\"accumulatedSuspensionTime\": \"12 días\""))
        assertTrue(json.contains("\"medicationStatus\": \"Eliminado (con historial)\""))
        assertTrue(json.contains("\"administrations\": ["))
        assertTrue(json.contains("\"reversionsAndEvolution\": ["))

        val txt = MedicalExportFormatter.buildTreatmentTxt(fullDoc)
        assertTrue(txt.contains("Fecha de creación"))
        assertTrue(txt.contains("Fecha de inicio"))
        assertTrue(txt.contains("Fecha de finalización"))
        assertTrue(txt.contains("Dr. Luis Gómez"))
        assertTrue(txt.contains("Ibuprofeno Legacy [Eliminado (con historial)]"))

        val summaryOnlyDoc = buildSampleDoc(
            options = TreatmentExportOptions(
                summaryOnly = true,
                includeAdministrationHistory = false,
                includeReversions = false,
                includeObservations = false,
                includeProfessionalInfo = false,
                includeFinancialInfo = false
            ),
            includeBirthDate = false
        )
        val sumCsv = MedicalExportFormatter.buildTreatmentCsv(summaryOnlyDoc)
        assertFalse(sumCsv.contains("HISTORIAL DE ADMINISTRACIONES"))
        assertFalse(sumCsv.contains("REVERSIONES Y MODIFICACIONES"))
        assertFalse(sumCsv.contains("Dr. Luis Gómez"))
        assertFalse(sumCsv.contains("Monitorear en ayunas"))
        assertFalse(sumCsv.contains("1960-05-14"))
    }

    @Test
    fun `permission guard enforces birth date visibility and blocks unauthorized exports`() {
        val patient = Patient(
            patientId = "pat_fam",
            familyId = "fam_x",
            userId = "owner_1",
            nombre = "Ana",
            fechaNacimiento = "1985-08-20"
        )
        val allowedCtx = EffectiveFamilyPermissionContext(
            familyId = "fam_x",
            uid = "u_reader",
            profile = FamilyPermissionProfile.CUSTOM,
            effectiveRole = "cuidador",
            isPrimaryAdmin = false,
            isSuspended = false,
            permissions = FamilyPermissions(patientsView = true, treatView = true, reportsExportAndSchedule = false)
        )
        val suspendedCtx = allowedCtx.copy(isSuspended = true)
        assertTrue(ExportPermissionGuard.canViewPatientBirthDate(patient, mapOf("fam_x" to allowedCtx), "u_reader"))
        assertFalse(ExportPermissionGuard.canViewPatientBirthDate(patient, mapOf("fam_x" to suspendedCtx), "u_reader"))
        assertFalse(
            ExportPermissionGuard.canExportTreatment(
                Treatment(treatmentId = "t1", familyId = "fam_x", userId = "owner_1"),
                mapOf("fam_x" to allowedCtx),
                "u_reader"
            )
        )
    }
}
