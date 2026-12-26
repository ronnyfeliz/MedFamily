package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AdministrationLog
import com.feliz.medfamilia.data.model.AdministrationStatus
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportDateRange
import com.feliz.medfamilia.data.model.ReportPeriodModality
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class AutoVsManualOmissionTest {

    private fun sampleLogs(): List<MedicationLog> = listOf(
        MedicationLog(
            logId = "log_taken",
            medicationId = "med1",
            treatmentId = "tr1",
            familyId = "",
            userId = "u1",
            fecha = "2026-12-24",
            horaProgramada = "08:00",
            horaReal = "08:05",
            estado = "tomado",
            medicationName = "Paracetamol"
        ),
        MedicationLog(
            logId = "log_auto",
            medicationId = "med1",
            treatmentId = "tr1",
            familyId = "",
            userId = "u1",
            fecha = "2026-12-23",
            horaProgramada = "08:00",
            estado = "olvidado",
            razon = DoseAutoClosurePolicy.REASON_AUTO_NOT_RECORDED,
            missedSource = DoseAutoClosurePolicy.MISSED_SOURCE_AUTO_24H,
            medicationName = "Paracetamol"
        ),
        MedicationLog(
            logId = "log_manual",
            medicationId = "med1",
            treatmentId = "tr1",
            familyId = "",
            userId = "u1",
            fecha = "2026-12-22",
            horaProgramada = "08:00",
            estado = "olvidado",
            razon = "No quiso tomarla",
            missedSource = DoseAutoClosurePolicy.MISSED_SOURCE_MANUAL,
            medicationName = "Paracetamol"
        )
    )

    @Test
    fun medicationDetailFormatter_distinguishesAutoAndManualOmissions() {
        val entries = MedicationDetailFormatter.buildAdministrationHistory(
            medicationId = "med1",
            unitLabel = "tableta",
            medLogs = sampleLogs(),
            adminLogs = listOf(
                AdministrationLog(
                    logId = "adm_not_taken",
                    treatmentId = "tr1",
                    medicationId = "med1",
                    scheduledDate = "2026-12-21",
                    scheduledTime = "08:00",
                    status = AdministrationStatus.NOT_TAKEN,
                    recordedByUid = "u1"
                )
            ),
            stockMovements = emptyList(),
            userNames = mapOf("u1" to "Ronny Feliz")
        )

        val autoEntry = entries.first { it.id == "ml_log_auto" }
        val manualMedEntry = entries.first { it.id == "ml_log_manual" }
        val manualAdminEntry = entries.first { it.id == "adm_adm_not_taken" }

        assertTrue(autoEntry.isAutoMissed)
        assertFalse(autoEntry.isManualMissed)
        assertEquals("NO TOMADO (automático 24 h)", autoEntry.estado)
        assertEquals("Automático (24 h)", autoEntry.responsable)

        assertFalse(manualMedEntry.isAutoMissed)
        assertTrue(manualMedEntry.isManualMissed)
        assertEquals("NO TOMADO (manual)", manualMedEntry.estado)
        assertEquals("Ronny Feliz", manualMedEntry.responsable)

        assertFalse(manualAdminEntry.isAutoMissed)
        assertTrue(manualAdminEntry.isManualMissed)
        assertEquals("NO TOMADO (manual)", manualAdminEntry.estado)
    }

    @Test
    fun reportHistoryBuilderAndExporter_splitAutoAndManualCountsAndFilters() {
        val tr = Treatment(
            treatmentId = "tr1",
            nombre = "Control",
            patientName = "Juan",
            familyId = "",
            userId = "u1",
            estado = "Activo"
        )
        val med = TreatmentMedication(
            medicationId = "med1",
            treatmentId = "tr1",
            nombre = "Paracetamol",
            familyId = ""
        )
        val range = ReportDateRange(
            modality = ReportPeriodModality.FULL_HISTORY,
            startDate = "2026-12-01",
            endDate = "2026-12-31",
            displayLabel = "Todo el historial",
            periodKey = "full_history"
        )

        fun buildWith(filter: String) = ReportHistoryBuilder.build(
            ReportHistorySourceBundle(
                module = ReportDataModule.TREATMENTS,
                requestedRange = range,
                statusFilter = filter,
                currentUserUid = "u1",
                currentUserName = "Ronny Feliz",
                treatments = listOf(tr),
                treatmentMedications = listOf(med),
                medicationLogs = sampleLogs(),
                userNames = mapOf("u1" to "Ronny Feliz"),
                now = LocalDateTime.of(2026, 12, 25, 10, 0)
            )
        )

        val all = buildWith("todos")
        assertEquals(2, all.dosisOmitidas)
        assertEquals(1, all.dosisOmitidasAuto)
        assertEquals(1, all.dosisOmitidasManual)
        assertTrue(all.rows.any { it.status == "No tomado (automático 24 h)" && it.responsible == "Automático (24 h)" })
        assertTrue(all.rows.any { it.status == "No tomado (manual)" && it.responsible == "Ronny Feliz" })

        val onlyAuto = buildWith("olvidado_auto")
        assertEquals(1, onlyAuto.rows.size)
        assertEquals(1, onlyAuto.dosisOmitidasAuto)
        assertEquals(0, onlyAuto.dosisOmitidasManual)

        val onlyManual = buildWith("olvidado_manual")
        assertEquals(1, onlyManual.rows.size)
        assertEquals(0, onlyManual.dosisOmitidasAuto)
        assertEquals(1, onlyManual.dosisOmitidasManual)

        val export = all.toExportData()
        assertEquals(1, export.missedAuto)
        assertEquals(1, export.missedManual)

        val csv = ReportExporter.buildCsvContent(export)
        assertTrue(csv.contains("Omitidas automáticas (24 h),1"))
        assertTrue(csv.contains("Omitidas manuales,1"))
        assertTrue(csv.contains("No tomado (automático 24 h)"))
        assertTrue(csv.contains("No tomado (manual)"))

        val json = ReportExporter.buildJsonContent(export)
        assertTrue(json.contains("\"missedAuto\": 1"))
        assertTrue(json.contains("\"missedManual\": 1"))

        val txt = ReportExporter.buildTxtContent(export)
        assertTrue(txt.contains("Automáticas (24 h) : 1"))
        assertTrue(txt.contains("Manuales           : 1"))
    }
}
