package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyCostMode
import com.feliz.medfamilia.data.model.TherapyPaymentStatus
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.data.model.Treatment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListOrganizationEngineTest {

    private fun trItem(
        id: String,
        name: String,
        patient: String = "Juan Pérez",
        status: String = "Activo",
        start: String = "2026-12-01",
        end: String = "",
        completedDate: String = "",
        pct: Int = 50,
        meds: List<String> = listOf("Paracetamol"),
        nextKey: String = "",
        lastKey: String = "",
        prof: String = "Dr. López",
        createdAt: Long = 100L,
        archived: Boolean = false
    ) = TreatmentDisplayItem(
        treatment = Treatment(
            treatmentId = id,
            nombre = name,
            patientName = patient,
            estado = status,
            fechaInicio = start,
            fechaFin = end,
            completedDate = completedDate,
            responsibleProfessional = prof,
            createdAt = createdAt,
            archived = archived
        ),
        progress = TreatmentProgress(
            treatmentId = id,
            totalSessions = 10,
            completedSessions = pct / 10,
            pendingSessions = 10 - (pct / 10),
            percentage = pct,
            isBoundedPlan = true
        ),
        medicationNames = meds,
        medicationsCount = meds.size,
        nextActivitySortKey = nextKey,
        nextActivityLabel = if (nextKey.isNotBlank()) "Próx: $nextKey" else "",
        lastActivitySortKey = lastKey
    )

    private fun thItem(
        id: String,
        name: String,
        patient: String = "Juan Pérez",
        type: String = "Terapia física",
        therapist: String = "Lic. Méndez",
        center: String = "Centro Norte",
        status: TherapyStatus = TherapyStatus.ACTIVE,
        start: String = "2026-12-01",
        estEnd: String = "",
        actEnd: String = "",
        unlimited: Boolean = false,
        pct: Double = 50.0,
        completed: Int = 4,
        pending: Int = 4,
        costMode: TherapyCostMode = TherapyCostMode.PER_SESSION_FIXED,
        pendingCost: Double = 50.0,
        paymentStatus: TherapyPaymentStatus = TherapyPaymentStatus.PARTIAL,
        canViewCosts: Boolean = true,
        nextKey: String = "",
        lastKey: String = "",
        createdAt: Long = 100L,
        archived: Boolean = false
    ) = TherapyDisplayItem(
        therapy = Therapy(
            therapyId = id,
            nombre = name,
            patientName = patient,
            therapyType = type,
            therapistName = therapist,
            centerName = center,
            status = status.name,
            startDate = start,
            estimatedEndDate = estEnd,
            actualEndDate = actEnd,
            unlimitedSessions = unlimited,
            costMode = costMode.name,
            createdAt = createdAt,
            archived = archived
        ),
        progress = TherapyProgressSummary(
            plannedTotal = completed + pending,
            completedCount = completed,
            pendingCount = pending,
            notCompletedCount = 0,
            cancelledCount = 0,
            progressPercent = pct,
            progressPercentLabel = "${pct.toInt()}%",
            nextSession = null,
            daysRemaining = null,
            hasReached100Percent = pct >= 100.0
        ),
        financials = TherapyFinancialSummary(
            costMode = costMode,
            currency = "DOP",
            scheduledTotalCost = if (costMode == TherapyCostMode.FREE) 0.0 else 200.0,
            realizedSessionsCost = if (costMode == TherapyCostMode.FREE) 0.0 else 100.0,
            totalPaid = if (costMode == TherapyCostMode.FREE) 0.0 else (200.0 - pendingCost),
            pendingTotalCost = if (costMode == TherapyCostMode.FREE) 0.0 else pendingCost,
            realizedUnpaidCost = 0.0,
            realizedSessionsCount = completed,
            paidSessionsCount = if (pendingCost <= 0.0) completed else 1,
            realizedUnpaidSessionsCount = if (pendingCost > 0.0) 1 else 0,
            paymentStatus = paymentStatus
        ),
        canViewCosts = canViewCosts,
        nextActivitySortKey = nextKey,
        nextActivityLabel = if (nextKey.isNotBlank()) "Próx: $nextKey" else "",
        lastActivitySortKey = lastKey
    )

    @Test
    fun `treatment sorting covers all 17 modes with deterministic tie-breakers`() {
        val alpha = trItem(
            id = "t1", name = "Ácido fólico", status = "Suspendido", start = "2026-12-05",
            end = "2026-12-20", pct = 30, nextKey = "2026-12-16 09:00", lastKey = "2026-12-14 08:00"
        )
        val beta = trItem(
            id = "t2", name = "Control presión", status = "Activo", start = "2026-12-10",
            end = "", pct = 80, nextKey = "2026-12-15 08:00", lastKey = "2026-12-15 07:00"
        )
        val gamma = trItem(
            id = "t3", name = "Zinc diario", status = "Finalizado", start = "2026-11-20",
            end = "2026-12-10", pct = 100, nextKey = "", lastKey = "2026-12-10 20:00"
        )
        val delta = trItem(
            id = "t4", name = "Bajar glucosa", status = "Cancelado", start = "2026-12-01",
            end = "2026-12-30", pct = 10, nextKey = "2026-12-18 14:00", lastKey = ""
        )
        val list = listOf(alpha, beta, gamma, delta)

        fun ids(opt: CatalogSortOption) =
            ListOrganizationEngine.filterAndSortTreatments(list, TreatmentFilterState(), opt).map { it.treatment.treatmentId }

        assertEquals(listOf("t1", "t4", "t2", "t3"), ids(CatalogSortOption.NAME_ASC))
        assertEquals(listOf("t3", "t2", "t4", "t1"), ids(CatalogSortOption.NAME_DESC))
        assertEquals(listOf("t2", "t1", "t4", "t3"), ids(CatalogSortOption.START_NEWEST))
        assertEquals(listOf("t3", "t4", "t1", "t2"), ids(CatalogSortOption.START_OLDEST))
        assertEquals(listOf("t3", "t1", "t4", "t2"), ids(CatalogSortOption.END_SOONEST))
        assertEquals(listOf("t4", "t1", "t3", "t2"), ids(CatalogSortOption.END_FARTHEST))
        assertEquals(listOf("t2", "t3", "t1", "t4"), ids(CatalogSortOption.NO_END_DATE_FIRST))
        assertEquals(listOf("t3", "t2", "t1", "t4"), ids(CatalogSortOption.PROGRESS_HIGH))
        assertEquals(listOf("t4", "t1", "t2", "t3"), ids(CatalogSortOption.PROGRESS_LOW))
        assertEquals(listOf("t2", "t1", "t4", "t3"), ids(CatalogSortOption.NEXT_ACTIVITY_SOONEST))
        assertEquals(listOf("t4", "t1", "t2", "t3"), ids(CatalogSortOption.NEXT_ACTIVITY_FARTHEST))
        assertEquals(listOf("t2", "t1", "t3", "t4"), ids(CatalogSortOption.LAST_ACTIVITY_RECENT))
        assertEquals(listOf("t4", "t3", "t1", "t2"), ids(CatalogSortOption.LAST_ACTIVITY_OLDEST))
        assertEquals(listOf("t2", "t1", "t3", "t4"), ids(CatalogSortOption.STATUS_ACTIVE_FIRST))
        assertEquals(listOf("t1", "t2", "t3", "t4"), ids(CatalogSortOption.STATUS_PAUSED_FIRST))
        assertEquals(listOf("t3", "t2", "t1", "t4"), ids(CatalogSortOption.STATUS_FINISHED_FIRST))
        assertEquals(listOf("t4", "t2", "t1", "t3"), ids(CatalogSortOption.STATUS_CANCELLED_FIRST))
    }

    @Test
    fun `therapy sorting covers all 17 modes and handles unlimited end dates`() {
        val t1 = thItem(
            id = "h1", name = "Fisioterapia", status = TherapyStatus.PAUSED, start = "2026-12-03",
            estEnd = "2026-12-22", pct = 40.0, nextKey = "2026-12-16 10:00", lastKey = "2026-12-12 09:00"
        )
        val t2 = thItem(
            id = "h2", name = "Audio y lenguaje", status = TherapyStatus.ACTIVE, start = "2026-12-08",
            unlimited = true, pct = 75.0, nextKey = "2026-12-15 09:00", lastKey = "2026-12-14 15:00"
        )
        val t3 = thItem(
            id = "h3", name = "Terapia ocupacional", status = TherapyStatus.FINISHED, start = "2026-11-10",
            actEnd = "2026-12-05", pct = 100.0, nextKey = "", lastKey = "2026-12-05 11:00"
        )
        val t4 = thItem(
            id = "h4", name = "Conductual", status = TherapyStatus.CANCELLED, start = "2026-12-01",
            estEnd = "2026-12-28", pct = 20.0, nextKey = "2026-12-19 16:00", lastKey = ""
        )
        val list = listOf(t1, t2, t3, t4)

        fun ids(opt: CatalogSortOption) =
            ListOrganizationEngine.filterAndSortTherapies(list, TherapyFilterState(), opt).map { it.therapy.therapyId }

        assertEquals(listOf("h2", "h4", "h1", "h3"), ids(CatalogSortOption.NAME_ASC))
        assertEquals(listOf("h3", "h1", "h4", "h2"), ids(CatalogSortOption.NAME_DESC))
        assertEquals(listOf("h2", "h1", "h4", "h3"), ids(CatalogSortOption.START_NEWEST))
        assertEquals(listOf("h3", "h4", "h1", "h2"), ids(CatalogSortOption.START_OLDEST))
        assertEquals(listOf("h3", "h1", "h4", "h2"), ids(CatalogSortOption.END_SOONEST))
        assertEquals(listOf("h4", "h1", "h3", "h2"), ids(CatalogSortOption.END_FARTHEST))
        assertEquals(listOf("h2", "h3", "h1", "h4"), ids(CatalogSortOption.NO_END_DATE_FIRST))
        assertEquals(listOf("h3", "h2", "h1", "h4"), ids(CatalogSortOption.PROGRESS_HIGH))
        assertEquals(listOf("h4", "h1", "h2", "h3"), ids(CatalogSortOption.PROGRESS_LOW))
        assertEquals(listOf("h2", "h1", "h4", "h3"), ids(CatalogSortOption.NEXT_ACTIVITY_SOONEST))
        assertEquals(listOf("h4", "h1", "h2", "h3"), ids(CatalogSortOption.NEXT_ACTIVITY_FARTHEST))
        assertEquals(listOf("h2", "h1", "h3", "h4"), ids(CatalogSortOption.LAST_ACTIVITY_RECENT))
        assertEquals(listOf("h4", "h3", "h1", "h2"), ids(CatalogSortOption.LAST_ACTIVITY_OLDEST))
        assertEquals(listOf("h2", "h1", "h3", "h4"), ids(CatalogSortOption.STATUS_ACTIVE_FIRST))
        assertEquals(listOf("h1", "h2", "h3", "h4"), ids(CatalogSortOption.STATUS_PAUSED_FIRST))
        assertEquals(listOf("h3", "h2", "h1", "h4"), ids(CatalogSortOption.STATUS_FINISHED_FIRST))
        assertEquals(listOf("h4", "h2", "h1", "h3"), ids(CatalogSortOption.STATUS_CANCELLED_FIRST))
    }

    @Test
    fun `treatment combinable filters search accent-insensitively and keep archived isolated`() {
        val activeMatch = trItem(
            id = "a1", name = "Tratamiento neurológico", patient = "Sofía Álvarez",
            meds = listOf("Levodopa", "Vitamina B12"), status = "Activo",
            start = "2026-12-05", end = ""
        )
        val activeOtherMed = trItem(
            id = "a2", name = "Tratamiento neurológico suave", patient = "Sofía Álvarez",
            meds = listOf("Ibuprofeno"), status = "Activo",
            start = "2026-12-05", end = "2026-12-18"
        )
        val archivedItem = trItem(
            id = "a3", name = "Antiguo tratamiento", patient = "Sofía Álvarez",
            meds = listOf("Levodopa"), status = "Finalizado",
            start = "2026-10-01", end = "2026-10-30", archived = true
        )
        val catalog = listOf(activeMatch, activeOtherMed, archivedItem)

        // Default excludes archived
        val defaultRes = ListOrganizationEngine.filterAndSortTreatments(catalog, TreatmentFilterState(), CatalogSortOption.NAME_ASC)
        assertEquals(listOf("a1", "a2"), defaultRes.map { it.treatment.treatmentId })

        // Combinable accent-insensitive search + medication + no end date + date range
        val combined = TreatmentFilterState(
            query = "neurologico",
            patientName = "Sofia Alvarez",
            medicationName = "levodopa",
            statusCategory = "ACTIVO",
            onlyWithoutEndDate = true,
            startDateFrom = "2026-12-01",
            startDateTo = "2026-12-10"
        )
        val combinedRes = ListOrganizationEngine.filterAndSortTreatments(catalog, combined, CatalogSortOption.START_NEWEST)
        assertEquals(listOf("a1"), combinedRes.map { it.treatment.treatmentId })

        // Archived filter shows only archived
        val archRes = ListOrganizationEngine.filterAndSortTreatments(
            catalog,
            TreatmentFilterState(statusCategory = "ARCHIVADO"),
            CatalogSortOption.START_NEWEST
        )
        assertEquals(listOf("a3"), archRes.map { it.treatment.treatmentId })
        assertFalse(archivedItem.treatment.archived.not())
    }

    @Test
    fun `therapy combinable filters respect cost visibility permissions and session states`() {
        val visiblePaid = thItem(
            id = "y1", name = "Terapia respiratoria", patient = "José García",
            type = "Terapia respiratoria", therapist = "Dra. Ruiz", center = "Clínica Central",
            costMode = TherapyCostMode.PER_SESSION_FIXED, pendingCost = 80.0,
            paymentStatus = TherapyPaymentStatus.PARTIAL, canViewCosts = true,
            completed = 2, pending = 3, start = "2026-12-02"
        )
        val hiddenPaid = thItem(
            id = "y2", name = "Terapia privada sin permiso de costos", patient = "José García",
            type = "Terapia física", therapist = "Dr. Pérez", center = "Centro Sur",
            costMode = TherapyCostMode.PER_SESSION_FIXED, pendingCost = 100.0,
            paymentStatus = TherapyPaymentStatus.OVERDUE, canViewCosts = false,
            completed = 0, pending = 5, start = "2026-12-03"
        )
        val visibleFree = thItem(
            id = "y3", name = "Estimulación temprana", patient = "Lucía Díaz",
            type = "Terapia sensorial", therapist = "Lic. Gómez", center = "Clínica Central",
            costMode = TherapyCostMode.FREE, pendingCost = 0.0,
            paymentStatus = TherapyPaymentStatus.FREE, canViewCosts = true,
            completed = 5, pending = 0, start = "2026-12-04"
        )
        val archivedTh = thItem(id = "y4", name = "Archivada", archived = true)
        val catalog = listOf(visiblePaid, hiddenPaid, visibleFree, archivedTh)

        // Pending payments must NOT leak items where canViewCosts == false
        val pendingCostRes = ListOrganizationEngine.filterAndSortTherapies(
            catalog,
            TherapyFilterState(costFilter = "PENDING_PAYMENTS"),
            CatalogSortOption.START_NEWEST
        )
        assertEquals(listOf("y1"), pendingCostRes.map { it.therapy.therapyId })

        // Combinable accent-insensitive search + specialty + center + session status + date range
        val combo = TherapyFilterState(
            query = "jose clinic",
            specialty = "Terapia respiratoria",
            centerName = "Clinica Central",
            sessionFilter = "HAS_PENDING",
            startDateFrom = "2026-12-01",
            startDateTo = "2026-12-05"
        )
        val comboRes = ListOrganizationEngine.filterAndSortTherapies(catalog, combo, CatalogSortOption.PROGRESS_HIGH)
        assertEquals(listOf("y1"), comboRes.map { it.therapy.therapyId })

        // Free filter + completed sessions
        val freeRes = ListOrganizationEngine.filterAndSortTherapies(
            catalog,
            TherapyFilterState(costFilter = "FREE", sessionFilter = "HAS_COMPLETED"),
            CatalogSortOption.NAME_ASC
        )
        assertEquals(listOf("y3"), freeRes.map { it.therapy.therapyId })

        // Original archived item untouched
        val archOnly = ListOrganizationEngine.filterAndSortTherapies(
            catalog,
            TherapyFilterState(statusCategory = "ARCHIVED"),
            CatalogSortOption.NAME_ASC
        )
        assertEquals(listOf("y4"), archOnly.map { it.therapy.therapyId })
        assertTrue(archivedTh.therapy.archived)
    }

    @Test
    fun `view mode and sort option parsers default safely and tie breakers stay stable`() {
        assertEquals(CatalogViewMode.LIST, ListOrganizationEngine.parseViewMode("invalid"))
        assertEquals(CatalogViewMode.GRID, ListOrganizationEngine.parseViewMode("grid"))
        assertEquals(CatalogSortOption.START_NEWEST, ListOrganizationEngine.parseSortOption("unknown"))
        assertEquals(CatalogSortOption.PROGRESS_HIGH, ListOrganizationEngine.parseSortOption("PROGRESS_HIGH"))

        // Tie breaker: same progress -> sort alphabetically, then startDate, then ID
        val a = trItem(id = "2", name = "Vitamina C", start = "2026-12-05", pct = 50)
        val b = trItem(id = "1", name = "Árnica", start = "2026-12-10", pct = 50)
        val sorted = ListOrganizationEngine.filterAndSortTreatments(
            listOf(a, b),
            TreatmentFilterState(),
            CatalogSortOption.PROGRESS_HIGH
        )
        assertEquals(listOf("1", "2"), sorted.map { it.treatment.treatmentId })
    }
}
