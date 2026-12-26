package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportHistoryScope
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyCostMode
import com.feliz.medfamilia.data.model.TherapyPayment
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.TherapySessionStatus
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.data.model.TherapyWeeklySlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.zip.ZipInputStream

class PatientTherapyConsolidationEngineTest {

    private fun therapy(
        id: String,
        patientId: String = "pat-juan",
        patientName: String = "Juan Pérez",
        name: String,
        type: String,
        therapist: String,
        extraTherapists: List<String> = emptyList(),
        status: TherapyStatus = TherapyStatus.ACTIVE,
        costPerSession: Double = 1000.0,
        currency: String = "RD$",
        totalSessions: Int = 4,
        slots: List<TherapyWeeklySlot> = listOf(TherapyWeeklySlot(1, "08:00", "09:00", 60))
    ) = Therapy(
        therapyId = id,
        patientId = patientId,
        patientName = patientName,
        nombre = name,
        therapyType = type,
        startDate = "2026-12-07",
        status = status.name,
        therapistName = therapist,
        additionalTherapists = extraTherapists,
        totalSessionsPlanned = totalSessions,
        sessionDurationMinutes = 60,
        weeklyFrequency = slots.size.coerceAtLeast(1),
        daysOfWeek = slots.map { it.dayOfWeek }.distinct(),
        weeklySlots = slots,
        costMode = if (costPerSession <= 0.0) TherapyCostMode.FREE.name else TherapyCostMode.PER_SESSION_FIXED.name,
        costPerSession = costPerSession,
        currency = currency
    )

    private fun session(
        id: String,
        therapyId: String,
        therapyName: String,
        patientId: String = "pat-juan",
        patientName: String = "Juan Pérez",
        therapist: String = "Dr. Pérez",
        dateIso: String = "2026-12-14",
        start: String = "08:00",
        end: String = "09:00",
        status: TherapySessionStatus = TherapySessionStatus.PENDING,
        cost: Double = 1000.0,
        paid: Double = 0.0
    ) = TherapySession(
        sessionId = id,
        therapyId = therapyId,
        patientId = patientId,
        patientName = patientName,
        therapyName = therapyName,
        scheduledDate = dateIso,
        startTime = start,
        endTime = end,
        plannedDurationMinutes = 60,
        therapistName = therapist,
        status = status.name,
        sessionCost = cost,
        amountPaid = paid
    )

    @Test
    fun `multiple independent therapies per patient compute panel cards and deduplicated consolidated stats`() {
        val th1 = therapy("th1", name = "Terapia física", type = "Terapia física", therapist = "Dr. Pérez", extraTherapists = listOf("Lic. Soto"), status = TherapyStatus.ACTIVE, totalSessions = 2, costPerSession = 1000.0)
        val th2 = therapy("th2", name = "Terapia ocupacional", type = "Terapia ocupacional", therapist = "Lic. Díaz", status = TherapyStatus.FINISHED, totalSessions = 2, costPerSession = 1500.0)
        val th3 = therapy("th3", name = "Terapia del habla", type = "Terapia del habla y lenguaje", therapist = "Lic. Gómez", status = TherapyStatus.PAUSED, totalSessions = 2, costPerSession = 800.0)
        val th4Cancelled = therapy("th4", name = "Terapia cancelada", type = "Conductual", therapist = "Lic. Ruiz", status = TherapyStatus.CANCELLED, totalSessions = 2, costPerSession = 2000.0)
        val otherPatientTh = therapy("thOther", patientId = "pat-ana", patientName = "Ana", name = "Otro paciente", type = "Física", therapist = "Dr. X")

        val s1 = session("s1", "th1", "Terapia física", dateIso = "2026-12-14", status = TherapySessionStatus.COMPLETED, cost = 1000.0)
        val s2 = session("s2", "th1", "Terapia física", dateIso = "2026-12-16", status = TherapySessionStatus.PENDING, cost = 1000.0)
        val s3 = session("s3", "th2", "Terapia ocupacional", dateIso = "2026-12-10", status = TherapySessionStatus.COMPLETED, cost = 1500.0)
        val s4 = session("s4", "th2", "Terapia ocupacional", dateIso = "2026-12-12", status = TherapySessionStatus.COMPLETED, cost = 1500.0)
        val s5 = session("s5", "th3", "Terapia del habla", dateIso = "2026-12-15", status = TherapySessionStatus.NOT_COMPLETED, cost = 800.0)
        val s6 = session("s6", "th3", "Terapia del habla", dateIso = "2026-12-18", status = TherapySessionStatus.PENDING, cost = 800.0)
        val s7Cancelled = session("s7", "th4", "Terapia cancelada", dateIso = "2026-12-15", status = TherapySessionStatus.PENDING, cost = 2000.0)

        // Include duplicate session and duplicate payment entries to prove deduplication
        val sessionsMap = mapOf(
            "th1" to listOf(s1, s2, s1),
            "th2" to listOf(s3, s4),
            "th3" to listOf(s5, s6),
            "th4" to listOf(s7Cancelled)
        )
        val p1 = TherapyPayment(paymentId = "pay1", therapyId = "th1", patientId = "pat-juan", amountPaid = 1000.0, paymentDate = "2026-12-14")
        val p2 = TherapyPayment(paymentId = "pay2", therapyId = "th2", patientId = "pat-juan", amountPaid = 3000.0, paymentDate = "2026-12-12")
        val paymentsMap = mapOf(
            "th1" to listOf(p1, p1),
            "th2" to listOf(p2)
        )

        val bundle = PatientTherapyConsolidationEngine.buildPatientPanelAndStats(
            patientId = "pat-juan",
            patientName = "Juan Pérez",
            therapies = listOf(th1, th2, th3, th4Cancelled, otherPatientTh),
            sessionsByTherapy = sessionsMap,
            paymentsByTherapy = paymentsMap,
            canViewCostFor = { true },
            today = LocalDate.of(2026, 12, 15)
        )

        // Must exclude thOther and th4Cancelled from valid totals/investments
        assertEquals(4, bundle.cards.size)
        assertEquals(1, bundle.stats.activeTherapiesCount)
        assertEquals(1, bundle.stats.finishedTherapiesCount)
        assertEquals(1, bundle.stats.pausedTherapiesCount)
        assertEquals(1, bundle.stats.cancelledTherapiesCount)
        assertEquals(6, bundle.stats.totalScheduledSessions)
        assertEquals(3, bundle.stats.totalCompletedSessions)
        assertEquals(1, bundle.stats.totalNotCompletedSessions)
        assertEquals(2, bundle.stats.totalPendingSessions)
        assertEquals(50.0, bundle.stats.overallCompliancePercent, 0.01)

        // Investment: (2*1000) + (2*1500) + (2*800) = 6600; Paid = 1000 + 3000 = 4000; Pending = 2600
        assertEquals(6600.0, bundle.stats.totalInvestment, 0.01)
        assertEquals(4000.0, bundle.stats.totalPaid, 0.01)
        assertEquals(2600.0, bundle.stats.totalPending, 0.01)

        // Check multiple associated professionals displayed cleanly
        val card1 = bundle.cards.first { it.therapy.therapyId == "th1" }
        assertTrue(card1.professionalDisplay.contains("Dr. Pérez"))
        assertTrue(card1.professionalDisplay.contains("Lic. Soto"))
        assertEquals("16 dic 2026 · 08:00", card1.nextSessionLabel)
    }

    @Test
    fun `detectSessionConflicts flags true overlaps on same patient and ignores adjacent or cancelled or other patients`() {
        val thA = therapy("tA", name = "Terapia física", type = "Física", therapist = "Dr. Pérez")
        val thB = therapy("tB", name = "Terapia del habla", type = "Habla", therapist = "Lic. Gómez")
        val thC = therapy("tC", patientId = "pat-other", patientName = "María", name = "Psicología", type = "Psicología", therapist = "Lic. Martínez")
        val byId = listOf(thA, thB, thC).associateBy { it.therapyId }

        val overlapA = session("sA", "tA", "Terapia física", dateIso = "2026-12-14", start = "08:00", end = "09:00")
        val overlapB = session("sB", "tB", "Terapia del habla", dateIso = "2026-12-14", start = "08:30", end = "09:30")
        val adjacent = session("sAdj", "tB", "Terapia del habla", dateIso = "2026-12-14", start = "09:00", end = "10:00")
        val cancelledOverlap = session("sCanc", "tB", "Terapia del habla", dateIso = "2026-12-14", start = "08:00", end = "09:00", status = TherapySessionStatus.CANCELLED)
        val otherPatSameTime = session("sOtherPat", "tC", "Psicología", patientId = "pat-other", patientName = "María", dateIso = "2026-12-14", start = "08:00", end = "09:00")

        val conflicts = PatientTherapyConsolidationEngine.detectSessionConflicts(
            sessions = listOf(overlapA, overlapB, adjacent, cancelledOverlap, otherPatSameTime),
            therapiesById = byId
        )

        // Only (sA vs sB) = 30 min overlap AND (sB vs sAdj) = 30 min overlap (08:30-09:30 overlaps 09:00-10:00), NOT (sA vs sAdj) nor sCanc nor otherPat
        assertEquals(2, conflicts.size)
        assertTrue(conflicts.any { it.sessionAId == "sA" && it.sessionBId == "sB" && it.overlapMinutes == 30 && it.overlapStartTime == "08:30" && it.overlapEndTime == "09:00" })
        assertTrue(conflicts.none { it.sessionAId == "sA" && it.sessionBId == "sAdj" })
        assertTrue(conflicts.none { it.sessionAId == "sCanc" || it.sessionBId == "sCanc" })
        assertTrue(conflicts.none { it.sessionAId == "sOtherPat" || it.sessionBId == "sOtherPat" })
    }

    @Test
    fun `detectProposedScheduleConflicts warns proactively when adding overlapping therapy slots`() {
        val existing = therapy(
            id = "th1", name = "Terapia física", type = "Física", therapist = "Dr. Pérez",
            slots = listOf(TherapyWeeklySlot(1, "08:00", "09:00", 60))
        )
        val proposedOverlap = listOf(
            TherapyWeeklySlot(1, "08:30", "09:30", 60),
            TherapyWeeklySlot(3, "10:00", "11:00", 60)
        )
        val warnings = PatientTherapyConsolidationEngine.detectProposedScheduleConflicts(
            patientId = "pat-juan",
            patientName = "Juan Pérez",
            candidateTherapyId = "",
            candidateTherapyName = "Terapia del habla",
            proposedSlots = proposedOverlap,
            existingTherapies = listOf(existing),
            existingSessions = emptyList()
        )
        assertEquals(1, warnings.size)
        assertEquals("Lunes", warnings.first().dayOfWeekLabel)
        assertEquals("08:30", warnings.first().overlapStartTime)
        assertEquals("09:00", warnings.first().overlapEndTime)
        assertTrue(warnings.first().isProjected)
    }

    @Test
    fun `consolidated patient agenda filters by therapy, therapist including co-therapists, day, time bucket, hour and status`() {
        val th1 = therapy("th1", name = "Terapia física", type = "Física", therapist = "Dr. Pérez", extraTherapists = listOf("Lic. Vega"))
        val th2 = therapy("th2", name = "Psicológica", type = "Psicológica", therapist = "Lic. Martínez")
        val s1 = session("s1", "th1", "Terapia física", therapist = "Dr. Pérez", dateIso = "2026-12-14", start = "08:00", end = "09:00", status = TherapySessionStatus.COMPLETED) // Lunes
        val s2 = session("s2", "th2", "Psicológica", therapist = "Lic. Martínez", dateIso = "2026-12-14", start = "08:30", end = "09:30", status = TherapySessionStatus.PENDING) // Lunes conflict
        val s3 = session("s3", "th2", "Psicológica", therapist = "Lic. Martínez", dateIso = "2026-12-17", start = "14:00", end = "15:00", status = TherapySessionStatus.PENDING) // Jueves

        val (allRows, allConflicts) = PatientTherapyConsolidationEngine.buildPatientAgendaRows(
            sessions = listOf(s1, s2, s3),
            therapies = listOf(th1, th2),
            filter = PatientTherapyAgendaFilter(patientId = "pat-juan")
        )
        assertEquals(3, allRows.size)
        assertEquals(1, allConflicts.size)
        assertTrue(allRows.first { it.session.sessionId == "s1" }.hasConflict)
        assertFalse(allRows.first { it.session.sessionId == "s3" }.hasConflict)

        // Filter by additional therapist "Lic. Vega"
        val (byCoTherapist, _) = PatientTherapyConsolidationEngine.buildPatientAgendaRows(
            sessions = listOf(s1, s2, s3),
            therapies = listOf(th1, th2),
            filter = PatientTherapyAgendaFilter(patientId = "pat-juan", therapistName = "Lic. Vega")
        )
        assertEquals(listOf("s1"), byCoTherapist.map { it.session.sessionId })

        // Filter by Thursday + Afternoon + Pending
        val (byTime, _) = PatientTherapyConsolidationEngine.buildPatientAgendaRows(
            sessions = listOf(s1, s2, s3),
            therapies = listOf(th1, th2),
            filter = PatientTherapyAgendaFilter(
                patientId = "pat-juan",
                dayOfWeek = 4,
                timeBucket = AgendaTimeBucket.AFTERNOON,
                hourQuery = "14:00",
                sessionStatus = TherapySessionStatus.PENDING.name
            )
        )
        assertEquals(listOf("s3"), byTime.map { it.session.sessionId })
    }

    @Test
    fun `panel masks financials completely when cost permission is denied`() {
        val th = therapy("th1", name = "Terapia física", type = "Física", therapist = "Dr. Pérez", costPerSession = 2000.0, totalSessions = 3)
        val sess = listOf(session("s1", "th1", "Terapia física", cost = 2000.0))
        val bundle = PatientTherapyConsolidationEngine.buildPatientPanelAndStats(
            patientId = "pat-juan",
            patientName = "Juan Pérez",
            therapies = listOf(th),
            sessionsByTherapy = mapOf("th1" to sess),
            paymentsByTherapy = emptyMap(),
            canViewCostFor = { false }
        )
        assertFalse(bundle.stats.canViewAnyCosts)
        assertEquals(0.0, bundle.stats.totalInvestment, 0.001)
        assertFalse(bundle.cards.first().canViewCosts)
    }

    @Test
    fun `consolidated patient report handles 6 therapies independently and exports all formats with schedule info`() {
        val patient = Patient(patientId = "pat-juan", nombre = "Juan Pérez")
        val types = listOf(
            "Terapia física", "Terapia ocupacional", "Terapia del habla y lenguaje",
            "Terapia psicológica", "Terapia conductual", "Terapia sensorial"
        )
        val therapies = types.mapIndexed { idx, t ->
            therapy(
                id = "th-${idx + 1}",
                name = t,
                type = t,
                therapist = "Prof. ${idx + 1}",
                slots = listOf(TherapyWeeklySlot((idx % 5) + 1, "0${8 + idx}:00", "0${9 + idx}:00", 60)),
                totalSessions = 2,
                costPerSession = 500.0
            )
        }
        val sessions = therapies.mapIndexed { idx, th ->
            session(
                id = "ses-${idx + 1}",
                therapyId = th.therapyId,
                therapyName = th.nombre,
                therapist = th.therapistName,
                dateIso = "2026-12-10",
                status = TherapySessionStatus.COMPLETED,
                cost = 500.0
            )
        }

        val bundle = ReportHistorySourceBundle(
            module = ReportDataModule.THERAPIES,
            scopeType = ReportHistoryScope.PATIENT,
            requestedRange = ReportPeriodCalculator.customRange("2026-12-01", "2026-12-31").getOrThrow(),
            patientFilterId = "pat-juan",
            currentUserUid = "u1",
            currentUserName = "Ronny Feliz",
            patients = listOf(patient),
            therapies = therapies,
            therapySessions = sessions,
            canViewTherapyCosts = true,
            now = LocalDateTime.of(2026, 12, 15, 10, 0)
        )

        val report = ReportHistoryBuilder.build(bundle)
        assertEquals(6, report.therapySummaries.size)
        assertTrue(report.therapySummaries.all { it.scheduleSummary.isNotBlank() })
        assertTrue(report.executiveConclusions.any { it.contains("Consolidado de terapias: 6 programas") })

        val exportData = report.toExportData()
        val txt = ReportExporter.buildTxtContent(exportData)
        val csv = ReportExporter.buildCsvContent(exportData)
        val json = ReportExporter.buildJsonContent(exportData)
        val xlsxBytes = ReportExporter.buildExcelXlsxBytes(exportData)

        assertTrue(txt.contains("Horarios"))
        assertTrue(txt.contains("Terapia sensorial"))
        assertTrue(csv.contains("Horarios"))
        assertTrue(csv.contains("Terapia conductual"))
        assertTrue(json.contains("\"scheduleSummary\""))
        assertTrue(json.contains("Terapia ocupacional"))

        // Verify valid multi-sheet XLSX XML contains all 6 therapy sections
        val sheetXml = buildString {
            ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entry.name == "xl/worksheets/sheet1.xml") {
                        append(zis.bufferedReader(Charsets.UTF_8).readText())
                    }
                    entry = zis.nextEntry
                }
            }
        }
        assertTrue(sheetXml.contains("Horarios"))
        assertTrue(sheetXml.contains("Terapia sensorial"))
    }
}
