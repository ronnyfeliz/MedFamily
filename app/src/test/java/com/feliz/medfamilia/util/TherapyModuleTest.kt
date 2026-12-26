package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AppointmentStatus
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.MedicalAppointment
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportHistoryScope
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyActivityItem
import com.feliz.medfamilia.data.model.TherapyCostMode
import com.feliz.medfamilia.data.model.TherapyPayment
import com.feliz.medfamilia.data.model.TherapyPaymentStatus
import com.feliz.medfamilia.data.model.TherapyReminderConfig
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.TherapySessionReversion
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
import java.time.YearMonth
import java.util.zip.ZipInputStream

class TherapyModuleTest {

    private fun sampleTherapy(
        costMode: TherapyCostMode = TherapyCostMode.PER_SESSION_FIXED,
        totalSessions: Int = 8,
        unlimited: Boolean = false
    ) = Therapy(
        therapyId = "th-1",
        userId = "uid-owner",
        familyId = "fam-1",
        patientId = "pat-1",
        patientName = "Sofía Feliz",
        nombre = "Terapia física integral",
        therapyType = "Terapia física",
        startDate = "2026-12-07", // Lunes
        status = TherapyStatus.ACTIVE.name,
        therapistName = "Lic. Carlos Méndez",
        specialty = "Fisioterapia",
        centerName = "Centro RehabPlus",
        unlimitedSessions = unlimited,
        totalSessionsPlanned = totalSessions,
        sessionDurationMinutes = 60,
        weeklyFrequency = 2,
        weeklySlots = listOf(
            TherapyWeeklySlot(dayOfWeek = 1, startTime = "09:00", endTime = "10:00", durationMinutes = 60),
            TherapyWeeklySlot(dayOfWeek = 3, startTime = "09:00", endTime = "10:00", durationMinutes = 60)
        ),
        costMode = costMode.name,
        costPerSession = 1500.0,
        currency = "RD$",
        chargeByIndividualActivity = costMode == TherapyCostMode.PER_ACTIVITY,
        activitiesCostList = if (costMode == TherapyCostMode.PER_ACTIVITY) {
            listOf(
                TherapyActivityItem("a1", "Electroestimulación", 20, 700.0),
                TherapyActivityItem("a2", "Ejercicios de marcha", 40, 1100.0)
            )
        } else emptyList()
    )

    @Test
    fun `modalidades economicas calculan costos correctamente`() {
        val freeTh = sampleTherapy(costMode = TherapyCostMode.FREE, totalSessions = 10)
        assertEquals(0.0, TherapyEngine.calculateSessionCost(freeTh), 0.001)
        assertEquals(0.0, TherapyEngine.calculateEstimatedTotalCost(freeTh), 0.001)

        val fixedTh = sampleTherapy(costMode = TherapyCostMode.PER_SESSION_FIXED, totalSessions = 8)
        assertEquals(1500.0, TherapyEngine.calculateSessionCost(fixedTh), 0.001)
        assertEquals(12000.0, TherapyEngine.calculateEstimatedTotalCost(fixedTh), 0.001)

        val perActTh = sampleTherapy(costMode = TherapyCostMode.PER_ACTIVITY, totalSessions = 5)
        assertEquals(1800.0, TherapyEngine.calculateSessionCost(perActTh), 0.001)
        assertEquals(9000.0, TherapyEngine.calculateEstimatedTotalCost(perActTh), 0.001)
    }

    @Test
    fun `generacion de sesiones recurrentes evita duplicados y soporta modo ilimitado`() {
        val therapy = sampleTherapy(totalSessions = 6)
        val generated1 = TherapyEngine.generateSessions(therapy)
        assertEquals(6, generated1.size)
        assertEquals("2026-12-07", generated1[0].scheduledDate) // Lunes
        assertEquals("2026-12-09", generated1[1].scheduledDate) // Miércoles
        assertEquals("2026-12-14", generated1[2].scheduledDate)

        // Si ya existen 6 sesiones (incluyendo una modificada manualmente), no duplica ni pisa
        val customized = generated1.mapIndexed { idx, s ->
            if (idx == 0) s.copy(status = TherapySessionStatus.COMPLETED.name, customModified = true) else s
        }
        val extraIfReRun = TherapyEngine.generateSessions(therapy, existingSessions = customized)
        assertEquals(0, extraIfReRun.size)

        // Modo ilimitado genera sesiones para horizonte de semanas y permite extender
        val unlimited = sampleTherapy(unlimited = true, totalSessions = 0)
        val batch1 = TherapyEngine.generateSessions(unlimited, horizonWeeksForUnlimited = 4)
        assertTrue(batch1.size >= 8)
        val batch2 = TherapyEngine.generateSessions(unlimited, existingSessions = batch1, horizonWeeksForUnlimited = 8)
        assertTrue(batch2.isNotEmpty())
        val allDates = (batch1 + batch2).map { "${it.scheduledDate}|${it.startTime}" }
        assertEquals(allDates.distinct().size, allDates.size)
    }

    @Test
    fun `calculo de progreso usa decimales reales y nunca cuenta canceladas como completadas`() {
        val therapy = sampleTherapy(totalSessions = 8)
        val base = TherapyEngine.generateSessions(therapy)
        val mutated = base.mapIndexed { idx, s ->
            when {
                idx < 3 -> s.copy(status = TherapySessionStatus.COMPLETED.name)
                idx == 3 -> s.copy(status = TherapySessionStatus.CANCELLED.name)
                idx == 4 -> s.copy(status = TherapySessionStatus.NOT_COMPLETED.name)
                else -> s
            }
        }
        val progress = TherapyEngine.calculateProgress(therapy, mutated)
        assertEquals(3, progress.completedCount)
        assertEquals(1, progress.cancelledCount)
        assertEquals(1, progress.notCompletedCount)
        assertEquals(37.5, progress.progressPercent, 0.01)
        assertEquals("37.5%", progress.progressPercentLabel)
        assertFalse(progress.hasReached100Percent)

        // Incluso si 7 realizadas y 1 cancelada sobre plan de 8 -> 87.5%, NO es 100%
        val almostDone = base.mapIndexed { idx, s ->
            if (idx < 7) s.copy(status = TherapySessionStatus.COMPLETED.name)
            else s.copy(status = TherapySessionStatus.CANCELLED.name)
        }
        val progAlmost = TherapyEngine.calculateProgress(therapy, almostDone)
        assertFalse(progAlmost.hasReached100Percent)
        assertEquals(87.5, progAlmost.progressPercent, 0.01)

        // Todas realizadas -> 100%
        val allDone = base.map { it.copy(status = TherapySessionStatus.COMPLETED.name) }
        val progDone = TherapyEngine.calculateProgress(therapy, allDone)
        assertTrue(progDone.hasReached100Percent)
        assertEquals("100%", progDone.progressPercentLabel)
    }

    @Test
    fun `finanzas diferencian sesiones realizadas de pagadas y detectan vencimiento`() {
        val therapy = sampleTherapy(costMode = TherapyCostMode.PER_SESSION_FIXED, totalSessions = 4)
        val sessions = TherapyEngine.generateSessions(therapy).mapIndexed { idx, s ->
            if (idx < 2) s.copy(status = TherapySessionStatus.COMPLETED.name) else s
        }
        // Solo se ha pagado 1 sesión de las 2 ya realizadas (y fecha pasada -> vencida)
        val partialPayment = listOf(
            TherapyPayment(
                paymentId = "p1",
                therapyId = therapy.therapyId,
                sessionId = sessions[0].sessionId,
                amountPaid = 1500.0,
                paymentDate = "2026-12-07"
            )
        )
        val fin = TherapyEngine.calculateFinancials(
            therapy = therapy,
            sessions = sessions,
            payments = partialPayment,
            today = LocalDate.of(2026, 12, 20)
        )
        assertEquals(2, fin.realizedSessionsCount)
        assertEquals(1, fin.paidSessionsCount)
        assertEquals(1, fin.realizedUnpaidSessionsCount)
        assertEquals(1500.0, fin.realizedUnpaidCost, 0.01)
        assertEquals(6000.0, fin.scheduledTotalCost, 0.01)
        assertEquals(4500.0, fin.pendingTotalCost, 0.01)
        assertEquals(TherapyPaymentStatus.OVERDUE, fin.paymentStatus)

        // Al pagar el saldo restante completo, queda PAID y 0 pendiente
        val fullPayments = partialPayment + TherapyPayment(
            paymentId = "p2",
            therapyId = therapy.therapyId,
            amountPaid = 4500.0,
            paymentDate = "2026-12-20"
        )
        val finPaid = TherapyEngine.calculateFinancials(
            therapy = therapy,
            sessions = sessions,
            payments = fullPayments,
            today = LocalDate.of(2026, 12, 20)
        )
        assertEquals(4, finPaid.paidSessionsCount)
        assertEquals(0.0, finPaid.pendingTotalCost, 0.01)
        assertEquals(0.0, finPaid.realizedUnpaidCost, 0.01)
        assertEquals(TherapyPaymentStatus.PAID, finPaid.paymentStatus)
    }

    @Test
    fun `calendario integrado combina sesiones y citas sin mezclar tipos`() {
        val th = sampleTherapy(totalSessions = 2)
        val sessions = TherapyEngine.generateSessions(th)
        val appts = listOf(
            MedicalAppointment(
                appointmentId = "ap-1",
                title = "Control Neurológico",
                specialty = "Neurología",
                doctorName = "Dra. Gómez",
                appointmentDate = "2026-12-08",
                startTime = "11:00",
                endTime = "11:45",
                status = AppointmentStatus.SCHEDULED,
                patientNameManual = "Sofía Feliz"
            )
        )
        val merged = TherapyEngine.buildIntegratedCalendarEvents(
            sessions = sessions,
            appointments = appts,
            therapiesById = mapOf(th.therapyId to th)
        )
        assertEquals(3, merged.size)
        assertTrue(merged[0].isTherapy)
        assertEquals("2026-12-07", merged[0].isoDate)
        assertFalse(merged[1].isTherapy)
        assertEquals("2026-12-08", merged[1].isoDate)
        assertTrue(merged[2].isTherapy)
        assertEquals("2026-12-09", merged[2].isoDate)

        val grid = TherapyEngine.buildMonthGrid(YearMonth.of(2026, 12))
        assertTrue(grid.size % 7 == 0)
        assertEquals(31, grid.filterNotNull().size)
    }

    @Test
    fun `recordatorios ordenan anticipaciones sin duplicados`() {
        val cfg = TherapyReminderConfig(
            oneDayBefore = true,
            twoHoursBefore = true,
            oneHourBefore = true,
            thirtyMinutesBefore = true,
            customMinutesBefore = 15
        )
        assertEquals(listOf(1440, 120, 60, 30, 15), cfg.activeMinutesOffsets())
    }

    @Test
    fun `reporte historico de terapias exporta todos los formatos y respeta privacidad de costos`() {
        val th = sampleTherapy(totalSessions = 2).copy(startDate = "2023-03-01")
        val sessions = TherapyEngine.generateSessions(th).mapIndexed { i, s ->
            if (i == 0) {
                s.copy(
                    status = TherapySessionStatus.COMPLETED.name,
                    completedDate = s.scheduledDate,
                    completedTime = "09:55",
                    recordedByUid = "u1",
                    recordedByName = "Ronny Feliz",
                    activitiesPerformed = "Ejercicios articulares",
                    evolutionObserved = "Mejoría de rango +15%"
                )
            } else {
                s.copy(
                    status = TherapySessionStatus.NOT_COMPLETED.name,
                    notCompletedReason = "Paciente ausente",
                    recordedByUid = "u1",
                    recordedByName = "Ronny Feliz"
                )
            }
        }
        val reversions = listOf(
            TherapySessionReversion(
                reversionId = "rev-1",
                therapyId = th.therapyId,
                sessionId = sessions[1].sessionId,
                sessionNumber = 2,
                familyId = th.familyId,
                previousStatus = "REALIZADA",
                newStatus = "PENDIENTE",
                revertedByUid = "u1",
                revertedByName = "Ronny Feliz",
                revertedDate = "2023-03-07",
                revertedTime = "12:00",
                reason = "Marcado por error"
            )
        )
        val payments = listOf(
            TherapyPayment(
                paymentId = "pay-1",
                therapyId = th.therapyId,
                amountPaid = 1500.0,
                paymentDate = "2023-03-01",
                paymentMethod = "Efectivo",
                recordedByUid = "u1",
                recordedByName = "Ronny Feliz"
            )
        )

        val bundleWithCosts = ReportHistorySourceBundle(
            module = ReportDataModule.THERAPIES,
            scopeType = ReportHistoryScope.THERAPY,
            requestedRange = ReportPeriodCalculator.fullHistoryUnboundedRange(),
            therapyIdFilter = th.therapyId,
            patientFilterId = "pat-1",
            currentUserUid = "u1",
            currentUserName = "Ronny Feliz",
            patients = listOf(Patient(patientId = "pat-1", nombre = "Sofía Feliz")),
            therapies = listOf(th),
            therapySessions = sessions,
            therapyPayments = payments,
            therapyReversions = reversions,
            canViewTherapyCosts = true,
            now = LocalDateTime.of(2026, 12, 14, 18, 0)
        )

        val report = ReportHistoryBuilder.build(bundleWithCosts)
        assertTrue(report.isFullHistory)
        assertEquals("2023-03-01", report.range.startDate)
        assertEquals(2, report.totalDosis)
        assertEquals(1, report.dosisTomadas)
        assertEquals(1, report.dosisOmitidas)
        assertEquals(50, report.cumplimientoGeneral)
        assertEquals(1, report.reversionsAndModifications.size)
        assertTrue(report.rows.any { it.entryType == "Pago de terapia" })

        val exportData = report.toExportData()
        val json = ReportExporter.buildJsonContent(exportData)
        val csv = ReportExporter.buildCsvContent(exportData)
        val txt = ReportExporter.buildTxtContent(exportData)
        val xlsxBytes = ReportExporter.buildExcelXlsxBytes(exportData)
        assertTrue(json.contains("Ejercicios articulares"))
        assertTrue(csv.contains("Terapia física integral"))
        assertTrue(txt.contains("Marcado por error"))

        val zipNames = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                zipNames.add(entry.name)
                zis.closeEntry()
            }
        }
        assertTrue(zipNames.contains("xl/worksheets/sheet1.xml"))
        assertTrue(zipNames.contains("xl/worksheets/sheet2.xml"))

        // Sin permiso para ver costos, no incluye pagos ni montos
        val restricted = ReportHistoryBuilder.build(bundleWithCosts.copy(canViewTherapyCosts = false))
        assertFalse(restricted.rows.any { it.entryType == "Pago de terapia" })
        assertFalse(restricted.executiveConclusions.any { it.contains("Resumen financiero") })
    }

    @Test
    fun `permisos granulares de terapias respetan roles suspension y filtro de notificaciones`() {
        val fam = Family(familyId = "fam-1", name = "Familia Pérez", createdBy = "owner", ownerId = "owner")
        val ownerCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, FamilyMember(uid = "owner", role = "admin"))
        val readOnlyCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, FamilyMember(uid = "reader", role = "readonly"))
        val careCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, FamilyMember(uid = "care", role = "cuidador"))
        val suspendedCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(
            fam,
            FamilyMember(uid = "susp", role = "cuidador", permissionsSuspended = true, permissions = FamilyPermissions.operational())
        )

        assertTrue(ownerCtx.permissions.therapyDelete)
        assertTrue(ownerCtx.permissions.therapyManagePayments)
        assertTrue(readOnlyCtx.permissions.therapyView)
        assertFalse(readOnlyCtx.permissions.therapyMarkCompleted)
        assertTrue(readOnlyCtx.permissions.therapyViewCosts)
        assertFalse(readOnlyCtx.permissions.therapyManagePayments)
        assertTrue(careCtx.permissions.therapyMarkCompleted)
        assertTrue(careCtx.permissions.therapyRevertSession)
        assertFalse(careCtx.permissions.therapyDelete)
        assertTrue(suspendedCtx.isSuspended)
        assertFalse(suspendedCtx.permissions.therapyMarkCompleted)
        assertFalse(suspendedCtx.permissions.therapyManagePayments)

        val members = listOf(
            FamilyMember(uid = "owner", role = "admin"),
            FamilyMember(uid = "reader", role = "readonly"),
            FamilyMember(
                uid = "no_cost",
                role = "custom",
                permissions = FamilyPermissions.readOnly().copy(therapyView = true, therapyViewCosts = false)
            ),
            FamilyMember(
                uid = "susp",
                role = "cuidador",
                permissionsSuspended = true,
                permissions = FamilyPermissions.operational()
            )
        )
        val th = sampleTherapy()
        val recipientsNormal = FamilyPermissionsPolicy.filterAuthorizedTherapyRecipients(
            family = fam,
            members = members,
            therapy = th,
            actorUid = "actor_other",
            requiresCostView = false
        )
        assertEquals(setOf("owner", "reader", "no_cost"), recipientsNormal.map { it.uid }.toSet())

        val recipientsCost = FamilyPermissionsPolicy.filterAuthorizedTherapyRecipients(
            family = fam,
            members = members,
            therapy = th,
            actorUid = "actor_other",
            requiresCostView = true
        )
        assertEquals(setOf("owner", "reader"), recipientsCost.map { it.uid }.toSet())

        // Validar recordatorio por usuario
        assertTrue(FamilyPermissionsPolicy.shouldReceiveTherapyReminders(fam, members[0], th, "owner"))
        assertFalse(FamilyPermissionsPolicy.shouldReceiveTherapyReminders(fam, members[3], th, "susp"))

        assertEquals(FamilyPermissionProfile.PRIMARY_ADMIN, ownerCtx.profile)
    }

    @Test
    fun `reportes de terapias filtran por paciente terapeuta tipo y exportan objetivos y notas`() {
        val thA = sampleTherapy(totalSessions = 2).copy(
            therapyId = "th-a",
            nombre = "Rehabilitación lumbar",
            therapyType = "Terapia física",
            therapistName = "Lic. Carlos Méndez",
            objectives = "Recuperar movilidad lumbar y disminuir dolor",
            patientId = "pat-1",
            patientName = "Sofía Feliz",
            startDate = "2026-11-02"
        )
        val thB = sampleTherapy(totalSessions = 2).copy(
            therapyId = "th-b",
            nombre = "Terapia del habla infantil",
            therapyType = "Terapia del habla y lenguaje",
            therapistName = "Dra. Elena Ruiz",
            objectives = "Mejorar articulación de fonemas",
            patientId = "pat-2",
            patientName = "Mateo Feliz",
            startDate = "2026-11-03"
        )
        val sA = TherapyEngine.generateSessions(thA).mapIndexed { i, s ->
            if (i == 0) {
                s.copy(
                    status = TherapySessionStatus.COMPLETED.name,
                    completedDate = s.scheduledDate,
                    completedTime = "09:50",
                    evolutionObserved = "Avance favorable sin dolor",
                    therapistObservations = "Continuar estiramientos en casa",
                    objectivesWorked = "Flexión controlada"
                )
            } else {
                s.copy(
                    status = TherapySessionStatus.NOT_COMPLETED.name,
                    notCompletedReason = "Fiebre leve"
                )
            }
        }
        val sB = TherapyEngine.generateSessions(thB).map { s ->
            s.copy(
                status = TherapySessionStatus.COMPLETED.name,
                completedDate = s.scheduledDate,
                completedTime = "10:00",
                evolutionObserved = "Pronunciación fluida",
                therapistObservations = "Buena participación"
            )
        }

        val fullBundle = ReportHistorySourceBundle(
            module = ReportDataModule.THERAPIES,
            scopeType = ReportHistoryScope.THERAPY,
            requestedRange = ReportPeriodCalculator.customRange("2026-11-01", "2026-12-31").getOrThrow(),
            patientFilterId = "pat-1",
            therapistFilter = "Lic. Carlos Méndez",
            therapyTypeFilter = "Terapia física",
            currentUserUid = "u1",
            currentUserName = "Ronny Feliz",
            patients = listOf(
                Patient(patientId = "pat-1", nombre = "Sofía Feliz"),
                Patient(patientId = "pat-2", nombre = "Mateo Feliz")
            ),
            therapies = listOf(thA, thB),
            therapySessions = sA + sB,
            therapyPayments = listOf(
                TherapyPayment(paymentId = "pa", therapyId = "th-a", patientId = "pat-1", amountPaid = 1500.0, paymentDate = "2026-11-02"),
                TherapyPayment(paymentId = "pb", therapyId = "th-b", patientId = "pat-2", amountPaid = 1500.0, paymentDate = "2026-11-03")
            ),
            canViewTherapyCosts = true,
            allowedCostTherapyIds = setOf("th-b"), // th-a sin permiso de ver costos!
            now = LocalDateTime.of(2026, 12, 15, 0, 30)
        )

        val rep = ReportHistoryBuilder.build(fullBundle)
        assertEquals(1, rep.therapySummaries.size)
        val ts = rep.therapySummaries.first()
        assertEquals("Rehabilitación lumbar", ts.therapyName)
        assertEquals("Terapia física", ts.therapyType)
        assertEquals("Lic. Carlos Méndez", ts.therapistName)
        assertEquals("Recuperar movilidad lumbar y disminuir dolor", ts.objectives)
        assertTrue(ts.evolutionSummary.contains("Avance favorable sin dolor"))
        assertTrue(ts.therapistNotesSummary.contains("Continuar estiramientos en casa"))
        assertEquals(50.0, ts.progressPercent, 0.01)
        assertEquals("", ts.costSummary) // redactado por allowedCostTherapyIds
        assertFalse(rep.rows.any { it.entryType == "Pago de terapia" })

        val exportData = rep.toExportData()
        val xlsxBytes = ReportExporter.buildExcelXlsxBytes(exportData)
        val sheet1Xml = buildString {
            ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.name == "xl/worksheets/sheet1.xml") {
                        append(zis.bufferedReader(Charsets.UTF_8).readText())
                    }
                    zis.closeEntry()
                }
            }
        }
        assertTrue(sheet1Xml.contains("RESUMEN CLÍNICO DE TERAPIAS"))
        assertTrue(sheet1Xml.contains("Recuperar movilidad lumbar y disminuir dolor"))
        assertTrue(sheet1Xml.contains("Continuar estiramientos en casa"))

        val txt = ReportExporter.buildTxtContent(exportData)
        assertTrue(txt.contains("Recuperar movilidad lumbar y disminuir dolor"))
        val csv = ReportExporter.buildCsvContent(exportData)
        assertTrue(csv.contains("Continuar estiramientos en casa"))
        val json = ReportExporter.buildJsonContent(exportData)
        assertTrue(json.contains("\"therapySummaries\""))
        assertTrue(json.contains("Recuperar movilidad lumbar y disminuir dolor"))
    }
}
