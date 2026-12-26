package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AdministrationLog
import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.AdministrationStatus
import com.feliz.medfamilia.data.model.AppointmentStatus
import com.feliz.medfamilia.data.model.AuditLog
import com.feliz.medfamilia.data.model.DailyReportStat
import com.feliz.medfamilia.data.model.DoseUnit
import com.feliz.medfamilia.data.model.DosingModality
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.MedicalAppointment
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportDateRange
import com.feliz.medfamilia.data.model.ReportGapPeriod
import com.feliz.medfamilia.data.model.ReportHistoryScope
import com.feliz.medfamilia.data.model.ReportMedicationSummary
import com.feliz.medfamilia.data.model.ReportPeriodModality
import com.feliz.medfamilia.data.model.ReportReversionEvent
import com.feliz.medfamilia.data.model.ReportTherapySummary
import com.feliz.medfamilia.data.model.ReportTreatmentSummary
import com.feliz.medfamilia.data.model.ShoppingListItem
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyCostMode
import com.feliz.medfamilia.data.model.TherapyPayment
import com.feliz.medfamilia.data.model.TherapyPaymentStatus
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.TherapySessionReversion
import com.feliz.medfamilia.data.model.TherapySessionStatus
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

data class ReportHistorySourceBundle(
    val module: ReportDataModule,
    val scopeType: ReportHistoryScope = ReportHistoryScope.ALL,
    val requestedRange: ReportDateRange,
    val treatmentIdFilter: String = "",
    val therapyIdFilter: String = "",
    val therapistFilter: String = "",
    val therapyTypeFilter: String = "",
    val medicationIdFilter: String = "",
    val patientFilterId: String = "",
    val memberUidFilter: String = "",
    val familyIdFilter: String = "",
    val statusFilter: String = "todos",
    val currentUserUid: String,
    val currentUserName: String,
    val treatments: List<Treatment> = emptyList(),
    val therapies: List<Therapy> = emptyList(),
    val therapySessions: List<TherapySession> = emptyList(),
    val therapyPayments: List<TherapyPayment> = emptyList(),
    val therapyReversions: List<TherapySessionReversion> = emptyList(),
    val canViewTherapyCosts: Boolean = true,
    val allowedCostTherapyIds: Set<String>? = null,
    val treatmentMedications: List<TreatmentMedication> = emptyList(),
    val standaloneMedications: List<Medication> = emptyList(),
    val schedulesByMedication: Map<String, List<MedicationSchedule>> = emptyMap(),
    val administrationPlans: List<AdministrationPlan> = emptyList(),
    val medicationLogs: List<MedicationLog> = emptyList(),
    val administrationLogs: List<AdministrationLog> = emptyList(),
    val appointments: List<MedicalAppointment> = emptyList(),
    val stockMovements: List<StockMovement> = emptyList(),
    val shoppingItems: List<ShoppingListItem> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val patients: List<Patient> = emptyList(),
    val familyMembers: List<FamilyMember> = emptyList(),
    val userNames: Map<String, String> = emptyMap(),
    val familyName: String = "",
    val now: LocalDateTime = LocalDateTime.now(),
    val generatedAtDisplay: String = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
)

object ReportHistoryBuilder {

    private val isoDateFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val hhmmFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun build(bundle: ReportHistorySourceBundle): GeneratedReportResult {
        val zone = ZoneId.systemDefault()
        val isFullHistory = bundle.requestedRange.modality == ReportPeriodModality.FULL_HISTORY
        val isNow = bundle.requestedRange.modality == ReportPeriodModality.NOW

        val patientById = bundle.patients.associateBy { it.patientId }
        val selectedPatient = bundle.patients.firstOrNull { it.patientId == bundle.patientFilterId }
        val memberByUid = bundle.familyMembers.associateBy { it.uid }
        val selectedMember = memberByUid[bundle.memberUidFilter]
        val resolvedUserNames = bundle.userNames.toMutableMap().apply {
            if (bundle.currentUserUid.isNotBlank() && bundle.currentUserUid !in this) {
                put(bundle.currentUserUid, bundle.currentUserName)
            }
            bundle.familyMembers.forEach { m ->
                if (m.uid.isNotBlank() && m.name.isNotBlank()) put(m.uid, m.name)
            }
        }

        // 1. Scope filtering across entities (respecting family, patient, treatment, medication, member)
        val scopedTreatments = bundle.treatments
            .distinctBy { it.treatmentId }
            .filter { t ->
                val famOk = bundle.familyIdFilter.isBlank() || t.familyId == bundle.familyIdFilter
                val trOk = bundle.treatmentIdFilter.isBlank() || t.treatmentId == bundle.treatmentIdFilter
                val patOk = if (bundle.patientFilterId.isBlank()) true else {
                    t.patientId == bundle.patientFilterId ||
                        (selectedPatient != null && t.patientId.isBlank() && t.patientName.equals(selectedPatient.nombre, true))
                }
                val memOk = if (bundle.memberUidFilter.isBlank()) true else {
                    t.createdBy == bundle.memberUidFilter ||
                        t.ownerId == bundle.memberUidFilter ||
                        t.userId == bundle.memberUidFilter ||
                        bundle.memberUidFilter in t.assignedMemberUids
                }
                famOk && trOk && patOk && (memOk || bundle.medicationLogs.any { it.treatmentId == t.treatmentId && it.userId == bundle.memberUidFilter })
            }
        val scopedTreatmentIds = scopedTreatments.map { it.treatmentId }.toSet()
        val treatmentById = bundle.treatments.associateBy { it.treatmentId }

        val scopedTrMeds = bundle.treatmentMedications
            .distinctBy { it.medicationId }
            .filter { m ->
                (bundle.treatmentIdFilter.isBlank() || m.treatmentId == bundle.treatmentIdFilter) &&
                    (bundle.medicationIdFilter.isBlank() || m.medicationId == bundle.medicationIdFilter) &&
                    (bundle.familyIdFilter.isBlank() || m.familyId == bundle.familyIdFilter) &&
                    (m.treatmentId in scopedTreatmentIds || (bundle.patientFilterId.isBlank() && bundle.memberUidFilter.isBlank()))
            }

        val scopedStandaloneMeds = bundle.standaloneMedications
            .distinctBy { it.medicationId }
            .filter { m ->
                val famOk = bundle.familyIdFilter.isBlank() || m.familyId == bundle.familyIdFilter
                val patOk = bundle.patientFilterId.isBlank() || m.patientId == bundle.patientFilterId
                val medOk = bundle.medicationIdFilter.isBlank() || m.medicationId == bundle.medicationIdFilter
                val trExclusion = bundle.treatmentIdFilter.isBlank()
                famOk && patOk && medOk && trExclusion
            }

        val trMedById = bundle.treatmentMedications.associateBy { it.medicationId }
        val standaloneMedById = bundle.standaloneMedications.associateBy { it.medicationId }
        val medNames = mutableMapOf<String, String>().apply {
            bundle.treatmentMedications.forEach { if (it.nombre.isNotBlank()) put(it.medicationId, it.nombre) }
            bundle.standaloneMedications.forEach { if (it.nombre.isNotBlank()) put(it.medicationId, it.nombre) }
            bundle.medicationLogs.forEach {
                if (it.medicationName.isNotBlank() && it.medicationId !in this) put(it.medicationId, it.medicationName)
            }
        }

        val scopedMedIds: Set<String> = (scopedTrMeds.map { it.medicationId } + scopedStandaloneMeds.map { it.medicationId }).toSet()

        fun logMatchesScope(log: MedicationLog): Boolean {
            if (bundle.familyIdFilter.isNotBlank() && log.familyId != bundle.familyIdFilter) return false
            if (bundle.treatmentIdFilter.isNotBlank() && log.treatmentId != bundle.treatmentIdFilter) return false
            if (bundle.medicationIdFilter.isNotBlank() && log.medicationId != bundle.medicationIdFilter) return false
            if (bundle.memberUidFilter.isNotBlank() && log.userId != bundle.memberUidFilter) return false
            if (bundle.patientFilterId.isNotBlank()) {
                val matchesTr = log.treatmentId.isNotBlank() && log.treatmentId in scopedTreatmentIds
                val matchesStandalone = log.treatmentId.isBlank() && standaloneMedById[log.medicationId]?.patientId == bundle.patientFilterId
                if (!matchesTr && !matchesStandalone) return false
            }
            return true
        }

        val scopedMedicationLogs = bundle.medicationLogs
            .distinctBy { it.logId.ifBlank { "${it.treatmentId}_${it.medicationId}_${it.fecha}_${it.horaProgramada}" } }
            .filter { it.fecha.isNotBlank() && logMatchesScope(it) }

        val scopedAdminLogs = bundle.administrationLogs
            .distinctBy { it.logId }
            .filter { al ->
                val trOk = bundle.treatmentIdFilter.isBlank() || al.treatmentId == bundle.treatmentIdFilter
                val medOk = bundle.medicationIdFilter.isBlank() || al.medicationId == bundle.medicationIdFilter
                val patOk = bundle.patientFilterId.isBlank() || al.patientId == bundle.patientFilterId ||
                    (selectedPatient != null && al.patientId.isBlank() && al.pacienteNombre.equals(selectedPatient.nombre, true))
                val memOk = bundle.memberUidFilter.isBlank() || al.recordedByUid == bundle.memberUidFilter || al.userId == bundle.memberUidFilter
                val famOk = bundle.familyIdFilter.isBlank() || treatmentById[al.treatmentId]?.familyId == bundle.familyIdFilter
                trOk && medOk && patOk && memOk && famOk
            }

        val scopedPlans = bundle.administrationPlans
            .distinctBy { it.planId }
            .filter { p ->
                val trOk = bundle.treatmentIdFilter.isBlank() || p.treatmentId == bundle.treatmentIdFilter
                val medOk = bundle.medicationIdFilter.isBlank() || p.medicationId == bundle.medicationIdFilter
                val patOk = bundle.patientFilterId.isBlank() || p.patientId == bundle.patientFilterId ||
                    (selectedPatient != null && p.patientId.isBlank() && p.pacienteNombre.equals(selectedPatient.nombre, true))
                val famOk = bundle.familyIdFilter.isBlank() || treatmentById[p.treatmentId]?.familyId == bundle.familyIdFilter
                trOk && medOk && patOk && famOk
            }

        val scopedStockMovements = bundle.stockMovements
            .distinctBy { it.movementId.ifBlank { "${it.medicationId}_${it.fecha}_${it.hora}_${it.accion}_${it.logId}" } }
            .filter { mv ->
                val famOk = bundle.familyIdFilter.isBlank() || mv.familyId == bundle.familyIdFilter
                val trOk = bundle.treatmentIdFilter.isBlank() || mv.treatmentId == bundle.treatmentIdFilter
                val medOk = bundle.medicationIdFilter.isBlank() || mv.medicationId == bundle.medicationIdFilter
                val patOk = bundle.patientFilterId.isBlank() ||
                    mv.treatmentId in scopedTreatmentIds ||
                    standaloneMedById[mv.medicationId]?.patientId == bundle.patientFilterId
                val memOk = bundle.memberUidFilter.isBlank() ||
                    (selectedMember != null && mv.usuarioResponsable.equals(selectedMember.name, true)) ||
                    (resolvedUserNames[bundle.memberUidFilter]?.equals(mv.usuarioResponsable, true) == true)
                famOk && trOk && medOk && patOk && memOk
            }

        val scopedShopping = bundle.shoppingItems
            .distinctBy { it.itemId }
            .filter { item ->
                val famOk = bundle.familyIdFilter.isBlank() || item.familyId == bundle.familyIdFilter
                val trOk = bundle.treatmentIdFilter.isBlank() || item.linkedTreatmentId == bundle.treatmentIdFilter
                val medOk = bundle.medicationIdFilter.isBlank() || item.linkedMedicationId == bundle.medicationIdFilter
                val memOk = bundle.memberUidFilter.isBlank() || item.userId == bundle.memberUidFilter
                famOk && trOk && medOk && memOk
            }

        val scopedAppointments = bundle.appointments
            .distinctBy { it.appointmentId }
            .filter { appt ->
                val patOk = bundle.patientFilterId.isBlank() || appt.patientId == bundle.patientFilterId ||
                    (selectedPatient != null && appt.patientId.isBlank() && appt.patientNameManual.equals(selectedPatient.nombre, true))
                val trOk = bundle.treatmentIdFilter.isBlank()
                val memOk = bundle.memberUidFilter.isBlank() || appt.userId == bundle.memberUidFilter
                val famOk = bundle.familyIdFilter.isBlank() || appt.familyId == bundle.familyIdFilter
                patOk && trOk && memOk && famOk
            }

        val scopedAuditLogs = bundle.auditLogs
            .distinctBy { it.auditId }
            .filter { al ->
                val famOk = bundle.familyIdFilter.isBlank() || al.familyId == bundle.familyIdFilter
                val memOk = bundle.memberUidFilter.isBlank() || al.userId == bundle.memberUidFilter
                val trOk = if (bundle.treatmentIdFilter.isBlank()) true else {
                    al.entityId == bundle.treatmentIdFilter ||
                        al.entityId in scopedMedIds ||
                        scopedMedicationLogs.any { it.logId == al.entityId } ||
                        scopedTreatments.firstOrNull()?.nombre?.let { al.details.contains(it, true) || al.entityName.equals(it, true) } == true
                }
                val medOk = if (bundle.medicationIdFilter.isBlank()) true else {
                    al.entityId == bundle.medicationIdFilter ||
                        scopedMedicationLogs.any { it.logId == al.entityId } ||
                        (medNames[bundle.medicationIdFilter]?.let { al.entityName.equals(it, true) || al.details.contains(it, true) } == true)
                }
                famOk && memOk && trOk && medOk
            }

        val scopedTherapies = bundle.therapies
            .distinctBy { it.therapyId }
            .filter { th ->
                if (bundle.treatmentIdFilter.isNotBlank() && bundle.therapyIdFilter.isBlank()) return@filter false
                val famOk = bundle.familyIdFilter.isBlank() || th.familyId == bundle.familyIdFilter
                val thOk = bundle.therapyIdFilter.isBlank() || th.therapyId == bundle.therapyIdFilter
                val therapistOk = bundle.therapistFilter.isBlank() ||
                    PatientTherapyConsolidationEngine.allTherapistNames(th).any {
                        it.equals(bundle.therapistFilter, ignoreCase = true)
                    }
                val typeOk = bundle.therapyTypeFilter.isBlank() || th.therapyType.equals(bundle.therapyTypeFilter, ignoreCase = true)
                val patOk = bundle.patientFilterId.isBlank() ||
                    th.patientId == bundle.patientFilterId ||
                    (selectedPatient != null && th.patientId.isBlank() && th.patientName.equals(selectedPatient.nombre, true))
                val memOk = bundle.memberUidFilter.isBlank() ||
                    th.createdBy == bundle.memberUidFilter ||
                    bundle.therapySessions.any { it.therapyId == th.therapyId && it.recordedByUid == bundle.memberUidFilter }
                famOk && thOk && therapistOk && typeOk && patOk && memOk
            }
        val scopedTherapyIds = scopedTherapies.map { it.therapyId }.toSet()
        val therapyById = bundle.therapies.associateBy { it.therapyId }
        fun canShowCostForTherapy(therapyId: String): Boolean =
            bundle.canViewTherapyCosts && (bundle.allowedCostTherapyIds == null || therapyId in bundle.allowedCostTherapyIds)

        val scopedTherapySessions = bundle.therapySessions
            .distinctBy { it.sessionId }
            .filter { s ->
                val thOk = s.therapyId in scopedTherapyIds &&
                    (bundle.therapyIdFilter.isBlank() || s.therapyId == bundle.therapyIdFilter)
                val patOk = bundle.patientFilterId.isBlank() || s.patientId == bundle.patientFilterId ||
                    (selectedPatient != null && s.patientId.isBlank() && s.patientName.equals(selectedPatient.nombre, true))
                val famOk = bundle.familyIdFilter.isBlank() || s.familyId == bundle.familyIdFilter ||
                    therapyById[s.therapyId]?.familyId == bundle.familyIdFilter
                val memOk = bundle.memberUidFilter.isBlank() ||
                    s.recordedByUid == bundle.memberUidFilter ||
                    therapyById[s.therapyId]?.createdBy == bundle.memberUidFilter
                thOk && patOk && famOk && memOk
            }

        val scopedTherapyPayments = bundle.therapyPayments
            .distinctBy { it.paymentId }
            .filter { p ->
                p.therapyId in scopedTherapyIds &&
                    (bundle.therapyIdFilter.isBlank() || p.therapyId == bundle.therapyIdFilter) &&
                    (bundle.patientFilterId.isBlank() || p.patientId == bundle.patientFilterId || (p.patientId.isBlank() && p.therapyId in scopedTherapyIds)) &&
                    (bundle.familyIdFilter.isBlank() || p.familyId == bundle.familyIdFilter || (p.familyId.isBlank() && therapyById[p.therapyId]?.familyId == bundle.familyIdFilter)) &&
                    (bundle.memberUidFilter.isBlank() || p.recordedByUid == bundle.memberUidFilter)
            }

        val scopedTherapyReversions = bundle.therapyReversions
            .distinctBy { it.reversionId }
            .filter { r ->
                r.therapyId in scopedTherapyIds &&
                    (bundle.therapyIdFilter.isBlank() || r.therapyId == bundle.therapyIdFilter) &&
                    (bundle.familyIdFilter.isBlank() || r.familyId == bundle.familyIdFilter)
            }

        // 2. Resolve true effective range (for FULL_HISTORY find true earliest record across all dates)
        val effectiveRange: ReportDateRange = if (isFullHistory) {
            val candidateDates = buildList {
                if (bundle.module == ReportDataModule.TREATMENTS || bundle.module == ReportDataModule.GENERAL) {
                    scopedTreatments.forEach { t ->
                        parseIsoOrNull(t.fechaInicio)?.let { add(it) }
                    }
                }
                if (bundle.module in setOf(ReportDataModule.TREATMENTS, ReportDataModule.MEDICATIONS, ReportDataModule.GENERAL)) {
                    scopedMedicationLogs.forEach { parseIsoOrNull(it.fecha)?.let { add(it) } }
                    scopedAdminLogs.forEach {
                        val d = it.scheduledDate.ifBlank { millisToIsoDate(it.administeredAt.takeIf { ts -> ts > 0L } ?: it.createdAt, zone) }
                        parseIsoOrNull(d)?.let { add(it) }
                    }
                    scopedPlans.forEach { parseIsoOrNull(it.effectiveFromDate)?.let { add(it) } }
                    scopedStandaloneMeds.forEach { if (it.createdAt > 0L) add(millisToLocalDate(it.createdAt, zone)) }
                    scopedTrMeds.forEach { if (it.createdAt > 0L) add(millisToLocalDate(it.createdAt, zone)) }
                }
                if (bundle.module in setOf(ReportDataModule.TREATMENTS, ReportDataModule.MEDICATIONS, ReportDataModule.INVENTORY, ReportDataModule.GENERAL)) {
                    scopedStockMovements.forEach { parseIsoOrNull(it.fecha)?.let { add(it) } }
                }
                if (bundle.module in setOf(ReportDataModule.INVENTORY, ReportDataModule.GENERAL)) {
                    scopedShopping.forEach { if (it.createdAt > 0L) add(millisToLocalDate(it.createdAt, zone)) }
                }
                if (bundle.module in setOf(ReportDataModule.APPOINTMENTS, ReportDataModule.GENERAL)) {
                    scopedAppointments.forEach { parseIsoOrNull(it.appointmentDate)?.let { add(it) } }
                }
                if (bundle.module in setOf(ReportDataModule.THERAPIES, ReportDataModule.GENERAL)) {
                    scopedTherapies.forEach { th ->
                        parseIsoOrNull(th.startDate)?.let { add(it) }
                    }
                    scopedTherapySessions.forEach { parseIsoOrNull(it.scheduledDate)?.let { add(it) } }
                    scopedTherapyPayments.forEach { parseIsoOrNull(it.paymentDate)?.let { add(it) } }
                    scopedTherapyReversions.forEach { parseIsoOrNull(it.revertedDate)?.let { add(it) } }
                }
                if (bundle.module in setOf(ReportDataModule.ACTIVITIES, ReportDataModule.TREATMENTS, ReportDataModule.MEDICATIONS, ReportDataModule.THERAPIES, ReportDataModule.GENERAL)) {
                    scopedAuditLogs.forEach { if (it.timestamp > 0L) add(millisToLocalDate(it.timestamp, zone)) }
                }
            }
            val earliest = candidateDates.minOrNull()
            val endDateForFull = if (earliest != null) {
                val maxFutureOrToday = bundle.now.toLocalDate()
                maxFutureOrToday.toString()
            } else null
            val resolved = ReportPeriodCalculator.resolveFullHistoryRange(earliest?.toString(), bundle.now)
            if (endDateForFull != null) resolved.copy(endDate = endDateForFull) else resolved
        } else {
            bundle.requestedRange
        }

        fun inRange(isoDate: String): Boolean {
            if (isoDate.isBlank()) return false
            val afterStart = effectiveRange.startDate.isBlank() || isoDate >= effectiveRange.startDate
            val beforeEnd = effectiveRange.endDate.isBlank() || isoDate <= effectiveRange.endDate
            return afterStart && beforeEnd
        }

        // 3. Reversions & Modifications Events (separate from original administrations, sorted chronologically)
        val reversionsAndMods = buildReversionsAndModifications(
            scopedStockMovements = scopedStockMovements,
            scopedAdminLogs = scopedAdminLogs,
            scopedPlans = scopedPlans,
            scopedAuditLogs = scopedAuditLogs,
            scopedTherapyReversions = scopedTherapyReversions,
            medNames = medNames,
            therapyNames = bundle.therapies.associate { it.therapyId to it.nombre },
            userNames = resolvedUserNames,
            zone = zone,
            inRange = ::inRange,
            includeStockAndPlans = bundle.module in setOf(ReportDataModule.TREATMENTS, ReportDataModule.MEDICATIONS, ReportDataModule.INVENTORY, ReportDataModule.GENERAL, ReportDataModule.ACTIVITIES),
            includeTherapyReversions = bundle.module in setOf(ReportDataModule.THERAPIES, ReportDataModule.GENERAL, ReportDataModule.ACTIVITIES),
            includeAudit = bundle.module != ReportDataModule.APPOINTMENTS
        )

        // 4. Filter main chronological entries by module and date range
        val rangeMedLogs = if (bundle.module in setOf(ReportDataModule.TREATMENTS, ReportDataModule.MEDICATIONS, ReportDataModule.GENERAL)) {
            scopedMedicationLogs.filter { log ->
                val modOk = when (bundle.module) {
                    ReportDataModule.TREATMENTS -> log.treatmentId.isNotBlank() && log.treatmentId in scopedTreatmentIds
                    else -> true
                }
                modOk && inRange(log.fecha)
            }
        } else emptyList()

        // Avoid double-counting Phase 2 AdministrationLog when an identical non-revision MedicationLog exists for the same key
        val medLogCompositeKeys = rangeMedLogs.map {
            "${it.treatmentId}|${it.medicationId}|${it.fecha}|${it.horaProgramada}"
        }.toSet()

        val rangeAdminLogs = if (bundle.module in setOf(ReportDataModule.TREATMENTS, ReportDataModule.MEDICATIONS, ReportDataModule.GENERAL)) {
            scopedAdminLogs.filter { al ->
                val date = al.scheduledDate.ifBlank { millisToIsoDate(al.administeredAt.takeIf { it > 0L } ?: al.createdAt, zone) }
                val modOk = if (bundle.module == ReportDataModule.TREATMENTS) al.treatmentId in scopedTreatmentIds else true
                val key = "${al.treatmentId}|${al.medicationId}|$date|${al.scheduledTime}"
                val isRevision = !al.correctsLogId.isNullOrBlank()
                val alreadyRepresented = !isRevision && al.prnReason.isBlank() && key in medLogCompositeKeys
                modOk && inRange(date) && !alreadyRepresented
            }
        } else emptyList()

        val rangeAppointments = if (bundle.module in setOf(ReportDataModule.APPOINTMENTS, ReportDataModule.GENERAL)) {
            scopedAppointments.filter { inRange(it.appointmentDate) }
        } else emptyList()

        val rangeTherapySessions = if (bundle.module in setOf(ReportDataModule.THERAPIES, ReportDataModule.GENERAL)) {
            scopedTherapySessions.filter { inRange(it.scheduledDate) }
        } else emptyList()

        val rangeTherapyPayments = if (bundle.canViewTherapyCosts && bundle.module in setOf(ReportDataModule.THERAPIES, ReportDataModule.GENERAL)) {
            scopedTherapyPayments.filter { inRange(it.paymentDate) && canShowCostForTherapy(it.therapyId) }
        } else emptyList()

        val rangeStockMovements = if (bundle.module in setOf(ReportDataModule.INVENTORY, ReportDataModule.TREATMENTS, ReportDataModule.MEDICATIONS)) {
            scopedStockMovements.filter { mv ->
                inRange(mv.fecha) && when (bundle.module) {
                    ReportDataModule.INVENTORY -> true
                    ReportDataModule.TREATMENTS, ReportDataModule.MEDICATIONS -> mv.accion.equals("reversion", true)
                    else -> false
                }
            }
        } else emptyList()

        val rangeShopping = if (bundle.module == ReportDataModule.INVENTORY) {
            scopedShopping.filter { item ->
                val date = millisToIsoDate(item.updatedAt.takeIf { it > 0L } ?: item.createdAt, zone)
                inRange(date)
            }
        } else emptyList()

        val rangeAuditLogs = if (bundle.module == ReportDataModule.ACTIVITIES) {
            scopedAuditLogs.filter { inRange(millisToIsoDate(it.timestamp, zone)) }
        } else emptyList()

        // 5. Status Filter
        val filteredMedLogs = when (bundle.statusFilter) {
            "tomado" -> rangeMedLogs.filter { it.estado.equals("tomado", true) }
            "olvidado" -> rangeMedLogs.filter { it.estado.equals("olvidado", true) }
            "olvidado_auto" -> rangeMedLogs.filter {
                it.estado.equals("olvidado", true) && DoseAutoClosurePolicy.isAutoMissed(it)
            }
            "olvidado_manual" -> rangeMedLogs.filter {
                it.estado.equals("olvidado", true) && !DoseAutoClosurePolicy.isAutoMissed(it)
            }
            "pendiente" -> rangeMedLogs.filter { it.estado.equals("pendiente", true) }
            "fuera_horario" -> rangeMedLogs.filter { it.estado.equals("tomado", true) && it.fueraDeHorario }
            else -> rangeMedLogs
        }

        val filteredAdminLogs = when (bundle.statusFilter) {
            "tomado" -> rangeAdminLogs.filter { it.status == AdministrationStatus.TAKEN_AS_PRESCRIBED || it.status == AdministrationStatus.TAKEN_DIFFERENT_DOSE }
            "olvidado", "olvidado_manual" -> rangeAdminLogs.filter { it.status == AdministrationStatus.NOT_TAKEN || it.status == AdministrationStatus.CANCELLED }
            "olvidado_auto" -> emptyList()
            "pendiente" -> rangeAdminLogs.filter { it.status == AdministrationStatus.PENDING }
            "fuera_horario" -> emptyList()
            else -> rangeAdminLogs
        }

        val filteredAppts = when (bundle.statusFilter) {
            "tomado" -> rangeAppointments.filter { it.status == AppointmentStatus.COMPLETED }
            "olvidado", "olvidado_manual" -> rangeAppointments.filter { it.status == AppointmentStatus.CANCELLED || it.status == AppointmentStatus.NO_SHOW }
            "olvidado_auto" -> emptyList()
            "pendiente" -> rangeAppointments.filter {
                it.status == AppointmentStatus.SCHEDULED || it.status == AppointmentStatus.PENDING || it.status == AppointmentStatus.RESCHEDULED
            }
            "fuera_horario" -> emptyList()
            else -> rangeAppointments
        }

        val filteredTherapySessions = when (bundle.statusFilter) {
            "tomado" -> rangeTherapySessions.filter { TherapyEngine.parseSessionStatus(it.status) == TherapySessionStatus.COMPLETED }
            "olvidado", "olvidado_manual" -> rangeTherapySessions.filter {
                val st = TherapyEngine.parseSessionStatus(it.status)
                st == TherapySessionStatus.NOT_COMPLETED || st == TherapySessionStatus.CANCELLED
            }
            "olvidado_auto" -> emptyList()
            "pendiente" -> rangeTherapySessions.filter {
                val st = TherapyEngine.parseSessionStatus(it.status)
                st == TherapySessionStatus.PENDING || st == TherapySessionStatus.RESCHEDULED
            }
            "fuera_horario" -> rangeTherapySessions.filter {
                TherapyEngine.parseSessionStatus(it.status) == TherapySessionStatus.COMPLETED &&
                    it.completedTime.isNotBlank() &&
                    it.startTime.isNotBlank() &&
                    it.completedTime != it.startTime
            }
            else -> rangeTherapySessions
        }

        // 6. Statistics (never distort compliance with inventory/audit/reversion logs)
        val takenMedCount = filteredMedLogs.count { it.estado.equals("tomado", true) } +
            filteredAdminLogs.count { it.status == AdministrationStatus.TAKEN_AS_PRESCRIBED || it.status == AdministrationStatus.TAKEN_DIFFERENT_DOSE }
        val missedAutoMedCount = filteredMedLogs.count {
            it.estado.equals("olvidado", true) && DoseAutoClosurePolicy.isAutoMissed(it)
        }
        val missedManualMedCount = filteredMedLogs.count {
            it.estado.equals("olvidado", true) && !DoseAutoClosurePolicy.isAutoMissed(it)
        } + filteredAdminLogs.count { it.status == AdministrationStatus.NOT_TAKEN || it.status == AdministrationStatus.CANCELLED }
        val missedMedCount = missedAutoMedCount + missedManualMedCount
        val pendingMedCount = filteredMedLogs.count { it.estado.equals("pendiente", true) } +
            filteredAdminLogs.count { it.status == AdministrationStatus.PENDING }
        val outOfScheduleCount = filteredMedLogs.count { it.estado.equals("tomado", true) && it.fueraDeHorario }

        val completedAppts = filteredAppts.count { it.status == AppointmentStatus.COMPLETED }
        val missedAppts = filteredAppts.count { it.status == AppointmentStatus.CANCELLED || it.status == AppointmentStatus.NO_SHOW }
        val pendingAppts = filteredAppts.count {
            it.status == AppointmentStatus.SCHEDULED || it.status == AppointmentStatus.PENDING || it.status == AppointmentStatus.RESCHEDULED
        }

        val completedTherapyCount = filteredTherapySessions.count { TherapyEngine.parseSessionStatus(it.status) == TherapySessionStatus.COMPLETED }
        val missedTherapyCount = filteredTherapySessions.count { TherapyEngine.parseSessionStatus(it.status) == TherapySessionStatus.NOT_COMPLETED }
        val cancelledTherapyCount = filteredTherapySessions.count { TherapyEngine.parseSessionStatus(it.status) == TherapySessionStatus.CANCELLED }
        val pendingTherapyCount = filteredTherapySessions.count {
            val st = TherapyEngine.parseSessionStatus(it.status)
            st == TherapySessionStatus.PENDING || st == TherapySessionStatus.RESCHEDULED
        }
        val activeTherapyEvalCount = filteredTherapySessions.count { TherapyEngine.parseSessionStatus(it.status) != TherapySessionStatus.CANCELLED }

        val wrappers = mutableListOf<RawRowWrapper>()

        // Add MedicationLog rows (always tagged "Registro original")
        filteredMedLogs.forEach { log ->
            val tr = treatmentById[log.treatmentId]
            val trMed = trMedById[log.medicationId]
            val standalone = standaloneMedById[log.medicationId]
            val patName = when {
                tr?.patientName?.isNotBlank() == true -> tr.patientName
                standalone?.patientId?.isNotBlank() == true -> patientById[standalone.patientId]?.nombre ?: bundle.currentUserName
                else -> bundle.currentUserName
            }
            val doseStr = resolveDoseDetailForMed(
                trMed = trMed,
                standalone = standalone,
                schedules = bundle.schedulesByMedication[log.medicationId].orEmpty()
            )
            val isAutoMissed = log.estado.equals("olvidado", true) && DoseAutoClosurePolicy.isAutoMissed(log)
            val statusLabel = when {
                log.estado.equals("tomado", true) && log.fueraDeHorario -> "Tomado (fuera horario)"
                log.estado.equals("tomado", true) -> "Tomado"
                isAutoMissed -> "No tomado (automático 24 h)"
                log.estado.equals("olvidado", true) -> "No tomado (manual)"
                log.estado.equals("pendiente", true) -> "Pendiente"
                else -> log.estado
            }
            val timeStr = log.horaReal?.takeIf { it.isNotBlank() } ?: log.horaProgramada
            val obsParts = mutableListOf<String>()
            if (!log.horaReal.isNullOrBlank() && log.horaProgramada.isNotBlank() && log.horaReal != log.horaProgramada) {
                obsParts += "Prog: ${DateTimeUtils.formatTimeForDisplay(log.horaProgramada)}"
            }
            val reasonText = log.razon?.takeIf { it.isNotBlank() }
                ?: if (isAutoMissed) DoseAutoClosurePolicy.REASON_AUTO_NOT_RECORDED else null
            if (!reasonText.isNullOrBlank()) {
                obsParts += if (log.estado.equals("tomado", true) && log.fueraDeHorario) {
                    "Motivo fuera de horario: $reasonText"
                } else {
                    reasonText
                }
            }
            val responsibleText = if (isAutoMissed) {
                "Automático (24 h)"
            } else {
                resolvedUserNames[log.userId]?.ifBlank { "Sin registrar" }
                    ?: log.userId.ifBlank { "Sin registrar" }
            }

            wrappers += RawRowWrapper(
                isoDate = log.fecha,
                sortTime = normalizeTimeForSort(timeStr),
                isCompleted = log.estado.equals("tomado", true),
                isMissed = log.estado.equals("olvidado", true),
                isPending = log.estado.equals("pendiente", true),
                row = ReportExportRow(
                    date = DateTimeUtils.formatDateDisplay(log.fecha),
                    time = timeStr,
                    patient = patName,
                    treatment = tr?.nombre?.ifBlank { "Medicamento independiente" } ?: "Medicamento independiente",
                    medication = MedicationDisplay.name(log.medicationName, medNames[log.medicationId]),
                    status = statusLabel,
                    responsible = responsibleText,
                    observation = obsParts.joinToString(" · "),
                    entryType = "Registro original",
                    doseDetail = doseStr,
                    isoDate = log.fecha,
                    isRevision = false
                )
            )
        }

        // Add Phase 2 AdministrationLogs (differentiating revisions vs original PRN/dosing logs)
        filteredAdminLogs.forEach { al ->
            val dateIso = al.scheduledDate.ifBlank { millisToIsoDate(al.administeredAt.takeIf { it > 0L } ?: al.createdAt, zone) }
            val timeStr = al.scheduledTime.ifBlank { millisToTime(al.administeredAt.takeIf { it > 0L } ?: al.createdAt, zone) }
            val tr = treatmentById[al.treatmentId]
            val isRevision = !al.correctsLogId.isNullOrBlank()
            val unitLabel = if (al.unit == DoseUnit.OTHER && al.customUnit.isNotBlank()) al.customUnit else al.unit.label.lowercase()
            val doseDetail = if (al.administeredQuantity > 0.0 || al.prescribedQuantity > 0.0) {
                "Admin: ${MedicationDetailFormatter.formatNumber(al.administeredQuantity)} / Presc: ${MedicationDetailFormatter.formatNumber(al.prescribedQuantity)} $unitLabel"
            } else ""
            val statusLabel = when (al.status) {
                AdministrationStatus.TAKEN_AS_PRESCRIBED -> "Tomado"
                AdministrationStatus.TAKEN_DIFFERENT_DOSE -> "Tomado (dosis diferente)"
                AdministrationStatus.NOT_TAKEN -> "No tomado"
                AdministrationStatus.CANCELLED -> "Cancelado / Omitido"
                AdministrationStatus.PENDING -> "Pendiente"
            }
            val obs = listOfNotNull(
                al.prnReason.takeIf { it.isNotBlank() }?.let { "Motivo PRN: $it" },
                al.deviationReason.takeIf { it.isNotBlank() },
                al.notes.takeIf { it.isNotBlank() },
                al.correctsLogId?.let { "Corrige registro ${it.take(8)}" }
            ).joinToString(" · ")

            wrappers += RawRowWrapper(
                isoDate = dateIso,
                sortTime = normalizeTimeForSort(timeStr),
                isCompleted = al.status == AdministrationStatus.TAKEN_AS_PRESCRIBED || al.status == AdministrationStatus.TAKEN_DIFFERENT_DOSE,
                isMissed = al.status == AdministrationStatus.NOT_TAKEN || al.status == AdministrationStatus.CANCELLED,
                isPending = al.status == AdministrationStatus.PENDING,
                row = ReportExportRow(
                    date = DateTimeUtils.formatDateDisplay(dateIso),
                    time = timeStr,
                    patient = al.pacienteNombre.ifBlank { tr?.patientName ?: bundle.currentUserName },
                    treatment = tr?.nombre?.ifBlank { "Plan de administración" } ?: "Plan de administración",
                    medication = medNames[al.medicationId] ?: "Medicamento",
                    status = statusLabel,
                    responsible = resolvedUserNames[al.recordedByUid]?.ifBlank { resolvedUserNames[al.userId] ?: "Sin registrar" }
                        ?: "Sin registrar",
                    observation = obs,
                    entryType = if (isRevision) "Corrección" else if (al.prnReason.isNotBlank()) "Registro PRN" else "Registro original",
                    doseDetail = doseDetail,
                    isoDate = dateIso,
                    isRevision = isRevision
                )
            )
        }

        // Add Appointments
        filteredAppts.forEach { appt ->
            val statusLabel = when (appt.status) {
                AppointmentStatus.COMPLETED -> "Completada"
                AppointmentStatus.CANCELLED -> "Cancelada"
                AppointmentStatus.NO_SHOW -> "No asistió"
                AppointmentStatus.RESCHEDULED -> "Reprogramada"
                AppointmentStatus.PENDING -> "Pendiente"
                AppointmentStatus.SCHEDULED -> "Programada"
            }
            val isApptMissed = appt.status == AppointmentStatus.CANCELLED || appt.status == AppointmentStatus.NO_SHOW
            val isApptPending = appt.status == AppointmentStatus.SCHEDULED ||
                appt.status == AppointmentStatus.PENDING ||
                appt.status == AppointmentStatus.RESCHEDULED
            val apptPatientName = patientById[appt.patientId]?.nombre?.takeIf { it.isNotBlank() }
                ?: appt.patientNameManual.ifBlank { bundle.currentUserName }

            wrappers += RawRowWrapper(
                isoDate = appt.appointmentDate,
                sortTime = normalizeTimeForSort(appt.startTime),
                isCompleted = appt.status == AppointmentStatus.COMPLETED,
                isMissed = isApptMissed,
                isPending = isApptPending,
                row = ReportExportRow(
                    date = DateTimeUtils.formatDateDisplay(appt.appointmentDate),
                    time = appt.startTime,
                    patient = apptPatientName,
                    treatment = "Cita médica",
                    medication = listOf(appt.title, appt.specialty).filter { it.isNotBlank() }.joinToString(" · "),
                    status = statusLabel,
                    responsible = appt.doctorName.ifBlank { bundle.currentUserName },
                    observation = listOf(appt.location, appt.notes).filter { it.isNotBlank() }.joinToString(" · "),
                    entryType = "Cita médica",
                    doseDetail = appt.price?.let { "${appt.currency} $it" }.orEmpty(),
                    isoDate = appt.appointmentDate,
                    isRevision = appt.status == AppointmentStatus.RESCHEDULED
                )
            )
        }

        // Add Therapy Sessions
        filteredTherapySessions.forEach { session ->
            val th = therapyById[session.therapyId]
            val parsedStatus = TherapyEngine.parseSessionStatus(session.status)
            val parsedCostMode = th?.let { TherapyEngine.parseCostMode(it.costMode) } ?: TherapyCostMode.PER_SESSION_FIXED
            val patName = session.patientName.ifBlank { th?.patientName ?: bundle.currentUserName }
            val responsibleName = session.recordedByName.ifBlank {
                resolvedUserNames[session.recordedByUid]?.takeIf { it.isNotBlank() }
                    ?: th?.therapistName?.takeIf { it.isNotBlank() }
                    ?: "Sin registrar"
            }
            val durMin = session.actualDurationMinutes?.takeIf { it > 0 } ?: session.plannedDurationMinutes
            val currency = th?.currency?.ifBlank { "RD$" } ?: "RD$"
            val allowCost = canShowCostForTherapy(session.therapyId)
            val costTxt = if (allowCost && session.sessionCost > 0.0 && parsedCostMode != TherapyCostMode.FREE) {
                TherapyEngine.formatMoney(currency, session.sessionCost)
            } else ""
            val detailStr = listOf("$durMin min", costTxt).filter { it.isNotBlank() }.joinToString(" · ")
            val obsParts = mutableListOf<String>()
            if (session.objectivesWorked.isNotBlank()) obsParts += "Obj.: ${session.objectivesWorked}"
            if (session.activitiesPerformed.isNotBlank()) obsParts += "Actividades: ${session.activitiesPerformed}"
            if (session.evolutionObserved.isNotBlank()) obsParts += "Evolución: ${session.evolutionObserved}"
            if (session.therapistObservations.isNotBlank()) obsParts += "Obs. terapeuta: ${session.therapistObservations}"
            if (session.recommendations.isNotBlank()) obsParts += "Recomend.: ${session.recommendations}"
            if (session.incidents.isNotBlank()) obsParts += "Incidencias: ${session.incidents}"
            if (session.notCompletedReason.isNotBlank()) obsParts += "Ausencia / Motivo: ${session.notCompletedReason}"
            if (session.notCompletedNotes.isNotBlank()) obsParts += session.notCompletedNotes
            if (session.originalDate.isNotBlank()) {
                obsParts += "Reprogramada desde ${DateTimeUtils.formatDateDisplay(session.originalDate)} ${session.originalStartTime}"
            }
            if (allowCost && session.sessionCost > 0.0 && parsedCostMode != TherapyCostMode.FREE) {
                val paidLbl = when (session.paymentStatus) {
                    TherapyPaymentStatus.PAID.name -> "Pago: Pagada"
                    TherapyPaymentStatus.PARTIAL.name -> "Pago: Parcial"
                    TherapyPaymentStatus.OVERDUE.name -> "Pago: Vencido"
                    else -> "Pago: Pendiente"
                }
                obsParts += paidLbl
            }
            val displayTime = session.completedTime.ifBlank { session.startTime }
            wrappers += RawRowWrapper(
                isoDate = session.scheduledDate,
                sortTime = normalizeTimeForSort(displayTime),
                isCompleted = parsedStatus == TherapySessionStatus.COMPLETED,
                isMissed = parsedStatus == TherapySessionStatus.NOT_COMPLETED,
                isPending = parsedStatus == TherapySessionStatus.PENDING || parsedStatus == TherapySessionStatus.RESCHEDULED,
                row = ReportExportRow(
                    date = DateTimeUtils.formatDateDisplay(session.scheduledDate),
                    time = displayTime,
                    patient = patName,
                    treatment = th?.let { "${it.nombre} (${it.therapyType})" } ?: "Terapia",
                    medication = "Sesión #${session.sessionNumber} (${session.startTime}-${session.endTime})",
                    status = parsedStatus.label,
                    responsible = responsibleName,
                    observation = obsParts.joinToString(" · "),
                    entryType = when {
                        session.revertedCount > 0 -> "Sesión (revertida)"
                        session.originalDate.isNotBlank() -> "Sesión reprogramada"
                        else -> "Sesión de terapia"
                    },
                    doseDetail = detailStr,
                    isoDate = session.scheduledDate,
                    isRevision = session.revertedCount > 0 || session.originalDate.isNotBlank()
                )
            )
        }

        // Add Therapy Payments when user is authorized to view costs
        if (bundle.statusFilter == "todos") {
            rangeTherapyPayments.forEach { pay ->
                val th = therapyById[pay.therapyId]
                val patName = th?.patientName?.ifBlank { bundle.currentUserName } ?: bundle.currentUserName
                val amtStr = TherapyEngine.formatMoney(th?.currency?.ifBlank { "RD$" } ?: "RD$", pay.amountPaid)
                wrappers += RawRowWrapper(
                    isoDate = pay.paymentDate,
                    sortTime = pay.paymentTime.ifBlank { millisToTime(pay.createdAt, zone) },
                    isCompleted = true,
                    isMissed = false,
                    isPending = false,
                    row = ReportExportRow(
                        date = DateTimeUtils.formatDateDisplay(pay.paymentDate),
                        time = pay.paymentTime.ifBlank { millisToTime(pay.createdAt, zone) },
                        patient = patName,
                        treatment = th?.nombre?.ifBlank { "Pago de terapia" } ?: "Pago de terapia",
                        medication = "Pago (${pay.paymentMethod})",
                        status = "Pago registrado",
                        responsible = UserDisplayNameResolver.resolveDisplayName(
                            candidateName = pay.recordedByName,
                            knownUid = pay.recordedByUid,
                            resolvedProfiles = resolvedUserNames
                        ),
                        observation = listOf(
                            pay.receiptNumber.takeIf { it.isNotBlank() }?.let { "Ref: $it" },
                            pay.observations.takeIf { it.isNotBlank() }
                        ).filterNotNull().joinToString(" · "),
                        entryType = "Pago de terapia",
                        doseDetail = amtStr,
                        isoDate = pay.paymentDate,
                        isRevision = false
                    )
                )
            }
        }

        // Add Stock movements (either in INVENTORY module, or reversion lines in TREATMENTS/MEDICATIONS)
        if (bundle.statusFilter == "todos" || bundle.module == ReportDataModule.INVENTORY) {
            rangeStockMovements.forEach { mv ->
                val tr = treatmentById[mv.treatmentId]
                val isRev = mv.accion.equals("reversion", true)
                val obs = buildString {
                    if (mv.estadoAnterior.isNotBlank() || mv.estadoNuevo.isNotBlank()) {
                        append("${mv.estadoAnterior} -> ${mv.estadoNuevo}")
                    }
                    if (mv.cantidadModificada != 0.0) {
                        if (isNotEmpty()) append(" · ")
                        append("Cant: ${MedicationDetailFormatter.formatNumber(mv.cantidadModificada)}")
                    }
                }
                wrappers += RawRowWrapper(
                    isoDate = mv.fecha,
                    sortTime = normalizeTimeForSort(mv.hora),
                    isCompleted = !isRev && mv.accion != "no_tomado",
                    isMissed = mv.accion == "no_tomado",
                    isPending = false,
                    row = ReportExportRow(
                        date = DateTimeUtils.formatDateDisplay(mv.fecha),
                        time = mv.hora,
                        patient = tr?.patientName?.ifBlank { bundle.currentUserName } ?: bundle.currentUserName,
                        treatment = tr?.nombre?.ifBlank { "Inventario" } ?: "Inventario",
                        medication = mv.medicationName.ifBlank { medNames[mv.medicationId] ?: "Medicamento" },
                        status = if (isRev) "Reversión (${mv.estadoNuevo})" else mv.accion.replaceFirstChar { it.uppercaseChar() },
                        responsible = UserDisplayNameResolver.resolveDisplayName(
                            candidateName = mv.usuarioResponsable,
                            knownUid = mv.userId,
                            resolvedProfiles = resolvedUserNames
                        ),
                        observation = obs,
                        entryType = if (isRev) "Reversión" else "Movimiento inventario",
                        doseDetail = if (mv.cantidadModificada != 0.0) MedicationDetailFormatter.formatNumber(mv.cantidadModificada) else "",
                        isoDate = mv.fecha,
                        isRevision = isRev
                    )
                )
            }
        }

        // Add Shopping list items in INVENTORY module
        rangeShopping.forEach { item ->
            val ts = item.updatedAt.takeIf { it > 0L } ?: item.createdAt
            val iso = millisToIsoDate(ts, zone)
            val timeStr = millisToTime(ts, zone)
            wrappers += RawRowWrapper(
                isoDate = iso,
                sortTime = normalizeTimeForSort(timeStr),
                isCompleted = item.stockConfirmado || item.comprado,
                isMissed = false,
                isPending = !item.comprado && !item.stockConfirmado,
                row = ReportExportRow(
                    date = DateTimeUtils.formatDateDisplay(iso),
                    time = timeStr,
                    patient = bundle.currentUserName,
                    treatment = "Lista de compra",
                    medication = listOf(item.nombre, item.marcaComercial).filter { it.isNotBlank() }.joinToString(" · "),
                    status = when {
                        item.stockConfirmado -> "Recibido en stock"
                        item.comprado -> "Comprado"
                        else -> "Por comprar"
                    },
                    responsible = resolvedUserNames[item.userId]?.ifBlank { bundle.currentUserName } ?: bundle.currentUserName,
                    observation = item.descripcion,
                    entryType = "Compra / Reposición",
                    doseDetail = "${item.cantidad} ${item.purchaseUnit.ifBlank { item.medicationTipo }}",
                    isoDate = iso,
                    isRevision = false
                )
            )
        }

        // Add Audit Logs in ACTIVITIES module (preserving original event chronology + creation timestamp separation)
        rangeAuditLogs.forEach { al ->
            val iso = millisToIsoDate(al.timestamp, zone)
            val timeStr = millisToTime(al.timestamp, zone)
            val isRev = al.action.contains("revert", true) || al.action.contains("undo", true)
            val obs = buildString {
                if (al.beforeState.isNotBlank() || al.afterState.isNotBlank()) {
                    append("${al.beforeState} -> ${al.afterState}")
                }
                if (al.details.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(al.details)
                }
                if (al.reason.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append("Motivo: ${al.reason}")
                }
            }
            wrappers += RawRowWrapper(
                isoDate = iso,
                sortTime = normalizeTimeForSort(timeStr),
                isCompleted = al.result.equals("ok", true) && !isRev,
                isMissed = al.result.contains("error", true),
                isPending = false,
                row = ReportExportRow(
                    date = DateTimeUtils.formatDateDisplay(iso),
                    time = timeStr,
                    patient = bundle.familyName.ifBlank { bundle.currentUserName },
                    treatment = al.entityType.replaceFirstChar { it.uppercaseChar() },
                    medication = al.entityName.ifBlank { al.action },
                    status = actionLabelForAudit(al.action),
                    responsible = UserDisplayNameResolver.resolveDisplayName(
                        candidateName = al.userName,
                        knownUid = al.userId,
                        resolvedProfiles = resolvedUserNames
                    ),
                    observation = obs,
                    entryType = if (isRev) "Reversión auditada" else "Actividad auditada",
                    doseDetail = al.action,
                    isoDate = iso,
                    isRevision = isRev
                )
            )
        }

        // Strict chronological ascending order (oldest -> newest)
        val sortedWrappers = wrappers.sortedWith(
            compareBy<RawRowWrapper>({ it.isoDate }, { it.sortTime }, { it.row.medication }, { it.row.entryType })
        )

        val totalEvaluated = when (bundle.module) {
            ReportDataModule.INVENTORY -> rangeStockMovements.size + rangeShopping.size
            ReportDataModule.ACTIVITIES -> rangeAuditLogs.size
            ReportDataModule.THERAPIES -> activeTherapyEvalCount.coerceAtLeast(completedTherapyCount + missedTherapyCount)
            else -> filteredMedLogs.size + filteredAdminLogs.size + filteredAppts.size + activeTherapyEvalCount
        }
        val completedTotal = when (bundle.module) {
            ReportDataModule.INVENTORY -> sortedWrappers.count { it.isCompleted }
            ReportDataModule.ACTIVITIES -> sortedWrappers.count { it.isCompleted }
            ReportDataModule.THERAPIES -> completedTherapyCount
            else -> takenMedCount + completedAppts + completedTherapyCount
        }
        val missedTotal = when (bundle.module) {
            ReportDataModule.INVENTORY, ReportDataModule.ACTIVITIES -> sortedWrappers.count { it.isMissed }
            ReportDataModule.THERAPIES -> missedTherapyCount
            else -> missedMedCount + missedAppts + missedTherapyCount
        }
        val missedAutoTotal = when (bundle.module) {
            ReportDataModule.INVENTORY, ReportDataModule.ACTIVITIES, ReportDataModule.THERAPIES -> 0
            else -> missedAutoMedCount
        }
        val missedManualTotal = (missedTotal - missedAutoTotal).coerceAtLeast(0)
        val pendingTotal = when (bundle.module) {
            ReportDataModule.INVENTORY, ReportDataModule.ACTIVITIES -> sortedWrappers.count { it.isPending }
            ReportDataModule.THERAPIES -> pendingTherapyCount
            else -> pendingMedCount + pendingAppts + pendingTherapyCount
        }
        val cumplimiento = if (totalEvaluated > 0) {
            ((completedTotal.toDouble() / totalEvaluated.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else 0

        // Daily breakdown chronologically sorted
        val dailyBreakdown = sortedWrappers
            .filter { it.isoDate.isNotBlank() }
            .groupBy { it.isoDate }
            .toSortedMap()
            .map { (iso, dayItems) ->
                val shortLbl = DateTimeUtils.formatDateDisplay(iso).substringBeforeLast(" ").ifBlank { iso }
                DailyReportStat(
                    date = iso,
                    label = shortLbl,
                    total = dayItems.size,
                    completed = dayItems.count { it.isCompleted },
                    missed = dayItems.count { it.isMissed },
                    pending = dayItems.count { it.isPending }
                )
            }

        // Missed insights
        val missedMedLogs = filteredMedLogs.filter { it.estado.equals("olvidado", true) }
        val medMasOlvidado = missedMedLogs
            .groupBy { it.medicationId }
            .mapValues { it.value.size }
            .maxByOrNull { it.value }
            ?.let { (id, cnt) -> "${MedicationDisplay.name(null, medNames[id])} · $cnt" }
            .orEmpty()

        val diaPeor = missedMedLogs
            .groupBy { it.fecha }
            .mapValues { it.value.size }
            .maxByOrNull { it.value }
            ?.key
            ?.let { DateTimeUtils.formatDateDisplay(it) }
            .orEmpty()

        val horarioCritico = missedMedLogs
            .groupBy { log ->
                log.horaProgramada.split(":").firstOrNull()?.toIntOrNull()
                    ?.let { "${it.toString().padStart(2, '0')}:00" } ?: "00:00"
            }
            .mapValues { it.value.size }
            .maxByOrNull { it.value }
            ?.key
            .orEmpty()

        // 7. Per-medication summaries
        val medicationSummaries = buildMedicationSummaries(
            scopedTrMeds = scopedTrMeds,
            scopedStandaloneMeds = scopedStandaloneMeds,
            treatmentById = treatmentById,
            schedulesByMedication = bundle.schedulesByMedication,
            plans = scopedPlans,
            medLogs = filteredMedLogs,
            adminLogs = filteredAdminLogs,
            reversions = reversionsAndMods
        )

        // 8. Gap periods detection (days without any recorded data)
        val startLocal = parseIsoOrNull(effectiveRange.startDate)
        val endLocal = parseIsoOrNull(effectiveRange.endDate)
        val spanDays = if (startLocal != null && endLocal != null) ChronoUnit.DAYS.between(startLocal, endLocal) else 0L
        val gapPeriods = detectGapPeriods(
            startDateIso = effectiveRange.startDate,
            endDateIso = minOf(effectiveRange.endDate.ifBlank { bundle.now.toLocalDate().toString() }, bundle.now.toLocalDate().toString()),
            recordedIsoDates = sortedWrappers.mapNotNull { parseIsoOrNull(it.isoDate) }.toSortedSet(),
            isLongHistory = isFullHistory || spanDays > 90L
        )

        // 9. Cover & Header metadata
        val singleTreatment = if (scopedTreatments.size == 1 && bundle.treatmentIdFilter.isNotBlank()) scopedTreatments.first() else null
        val singleTherapy = if (scopedTherapies.size == 1 && (bundle.therapyIdFilter.isNotBlank() || bundle.module == ReportDataModule.THERAPIES)) scopedTherapies.first() else null
        val patientSummary = when {
            selectedPatient != null -> selectedPatient.nombre
            singleTreatment != null -> singleTreatment.patientName.trim()
                .ifBlank { patientById[singleTreatment.patientId]?.nombre?.trim().orEmpty() }
            singleTherapy != null -> singleTherapy.patientName.trim()
                .ifBlank { patientById[singleTherapy.patientId]?.nombre?.trim().orEmpty() }
            scopedTreatments.mapNotNull {
                it.patientName.trim().ifBlank { patientById[it.patientId]?.nombre?.trim().orEmpty() }.takeIf { n -> n.isNotBlank() }
            }.distinct().size == 1 ->
                scopedTreatments.firstNotNullOf {
                    it.patientName.trim().ifBlank { patientById[it.patientId]?.nombre?.trim().orEmpty() }.takeIf { n -> n.isNotBlank() }
                }
            scopedTherapies.mapNotNull { it.patientName.takeIf { n -> n.isNotBlank() } }.distinct().size == 1 ->
                scopedTherapies.firstNotNullOf { it.patientName.takeIf { n -> n.isNotBlank() } }
            selectedMember != null -> "Integrante: ${selectedMember.name}"
            bundle.familyName.isNotBlank() && bundle.scopeType == ReportHistoryScope.FULL_FAMILY -> "Familia: ${bundle.familyName}"
            else -> bundle.currentUserName
        }

        val rowTreatmentIds = buildSet {
            if (singleTreatment != null && singleTreatment.treatmentId.isNotBlank()) add(singleTreatment.treatmentId)
            filteredMedLogs.forEach { if (it.treatmentId.isNotBlank()) add(it.treatmentId) }
            filteredAdminLogs.forEach { if (it.treatmentId.isNotBlank()) add(it.treatmentId) }
        }
        val treatmentsForReport = when {
            bundle.treatmentIdFilter.isNotBlank() -> scopedTreatments.ifEmpty {
                listOfNotNull(treatmentById[bundle.treatmentIdFilter])
            }
            bundle.module == ReportDataModule.TREATMENTS -> scopedTreatments.filter { tr ->
                val inRows = tr.treatmentId in rowTreatmentIds
                val activeNonDeleted = tr.deletedAt == null && !tr.archived &&
                    treatmentOverlapsRange(tr, effectiveRange)
                inRows || (bundle.statusFilter == "todos" && activeNonDeleted)
            }
            bundle.module in setOf(ReportDataModule.GENERAL, ReportDataModule.MEDICATIONS, ReportDataModule.ACTIVITIES) -> {
                val planIdsInRange = scopedPlans
                    .filter { plan ->
                        effectiveRange.endDate.isBlank() ||
                            plan.effectiveFromDate.isBlank() ||
                            plan.effectiveFromDate <= effectiveRange.endDate
                    }
                    .mapNotNull { it.treatmentId.takeIf(String::isNotBlank) }
                val relevantIds = rowTreatmentIds + planIdsInRange
                scopedTreatments.filter { it.treatmentId in relevantIds }
            }
            else -> emptyList()
        }
        val treatmentSummaries: List<ReportTreatmentSummary> = TreatmentReportSummaryHelper.buildSummaries(
            treatments = treatmentsForReport,
            patientById = patientById,
            zone = zone
        )
        val validationWarnings = treatmentSummaries.flatMap { it.validationErrors }.distinct()
        val treatmentSummary = singleTreatment?.nombre
            ?: if (bundle.module == ReportDataModule.THERAPIES) {
                singleTherapy?.let { "${it.nombre} · ${it.therapyType}" }
                    ?: "Terapias · ${scopedTherapies.size}"
            } else {
                when {
                    scopedTreatments.size == 1 -> scopedTreatments.first().nombre
                    bundle.module == ReportDataModule.MEDICATIONS && bundle.medicationIdFilter.isNotBlank() ->
                        medNames[bundle.medicationIdFilter].orEmpty()
                    else -> "${bundle.module.label} · ${scopedTreatments.size} trat."
                }
            }

        val startDisplayIso = singleTreatment?.fechaInicio?.takeIf { it.isNotBlank() }
            ?: singleTherapy?.startDate?.takeIf { it.isNotBlank() }
            ?: effectiveRange.startDate
        val endOrStatusStr = when {
            singleTreatment != null && singleTreatment.completedDate.isNotBlank() ->
                "Finalizado el ${DateTimeUtils.formatDateDisplay(singleTreatment.completedDate)} (${singleTreatment.estado})"
            singleTreatment != null && singleTreatment.fechaFin.isNotBlank() ->
                "${DateTimeUtils.formatDateDisplay(singleTreatment.fechaFin)} (${singleTreatment.estado})"
            singleTreatment != null -> "En curso · Estado: ${singleTreatment.estado}"
            singleTherapy != null && singleTherapy.estimatedEndDate.isNotBlank() ->
                "${DateTimeUtils.formatDateDisplay(singleTherapy.estimatedEndDate)} (${TherapyEngine.parseTherapyStatus(singleTherapy.status).label})"
            singleTherapy != null -> "Estado: ${TherapyEngine.parseTherapyStatus(singleTherapy.status).label}"
            isFullHistory -> "Hasta hoy ${DateTimeUtils.formatDateDisplay(effectiveRange.endDate)}"
            else -> DateTimeUtils.formatDateDisplay(effectiveRange.endDate)
        }
        val durationLabel = when {
            singleTreatment != null && singleTreatment.completionDurationText.isNotBlank() ->
                singleTreatment.completionDurationText
            startDisplayIso.isNotBlank() && effectiveRange.endDate.isNotBlank() ->
                ReportPeriodCalculator.formatInclusiveSpan(startDisplayIso, effectiveRange.endDate)
            else -> ""
        }

        val reversionsCount = reversionsAndMods.count { it.eventType.contains("Reversión", true) || it.eventType.contains("Corrección", true) }
        val modificationsCount = reversionsAndMods.size - reversionsCount

        val therapySummaries = if (bundle.module in setOf(ReportDataModule.THERAPIES, ReportDataModule.GENERAL) && scopedTherapies.isNotEmpty()) {
            buildTherapySummaries(
                scopedTherapies = scopedTherapies,
                scopedSessions = scopedTherapySessions,
                filteredSessions = filteredTherapySessions,
                payments = rangeTherapyPayments,
                canViewCostFor = ::canShowCostForTherapy
            )
        } else emptyList()

        // 10. Statistical conclusions strictly from real data
        val baseConclusions = buildStatisticalConclusions(
            isFullHistory = isFullHistory,
            module = bundle.module,
            effectiveRange = effectiveRange,
            durationLabel = durationLabel,
            cumplimiento = cumplimiento,
            totalEvaluated = totalEvaluated,
            completedTotal = completedTotal,
            missedTotal = missedTotal,
            pendingTotal = pendingTotal,
            outOfScheduleCount = outOfScheduleCount,
            sortedWrappers = sortedWrappers,
            reversionsCount = reversionsCount,
            modificationsCount = modificationsCount,
            gapPeriods = gapPeriods,
            medicationSummaries = medicationSummaries,
            treatmentSummaries = treatmentSummaries
        )
        val therapyConclusions = if (bundle.module in setOf(ReportDataModule.THERAPIES, ReportDataModule.GENERAL) && scopedTherapies.isNotEmpty()) {
            buildTherapyConclusions(
                scopedTherapies = scopedTherapies,
                filteredSessions = filteredTherapySessions,
                cancelledCount = cancelledTherapyCount,
                payments = rangeTherapyPayments,
                canViewCosts = bundle.canViewTherapyCosts,
                allowedCostTherapyIds = bundle.allowedCostTherapyIds
            )
        } else emptyList()
        val conclusions = (baseConclusions + therapyConclusions).distinct()

        val tendencia = when {
            totalEvaluated == 0 -> "sin datos"
            cumplimiento >= 80 -> "buena"
            cumplimiento >= 50 -> "regular"
            else -> "baja"
        }
        val recomendacion = conclusions.firstOrNull()
            ?: when {
                totalEvaluated == 0 -> "No se encontraron registros reales para el período y filtros seleccionados."
                tendencia == "buena" -> "Cumplimiento óptimo ($cumplimiento%). Mantener la continuidad actual."
                tendencia == "regular" -> "Cumplimiento moderado ($cumplimiento%). Reforzar recordatorios en horarios críticos."
                else -> "Cumplimiento bajo ($cumplimiento%). Revisar adherencia, horarios y disponibilidad de stock."
            }

        val completionSummary = when {
            singleTreatment != null && singleTreatment.estado.equals("Completado", ignoreCase = true) -> buildString {
                append("COMPLETADO AL 100 %")
                if (singleTreatment.completedDate.isNotBlank()) {
                    append(" · Finalizado el ${DateTimeUtils.formatDateDisplay(singleTreatment.completedDate)}")
                    if (singleTreatment.completedTime.isNotBlank()) append(" (${singleTreatment.completedTime})")
                }
                if (singleTreatment.completionDurationText.isNotBlank()) {
                    append(" · Duración: ${singleTreatment.completionDurationText}")
                }
                if (singleTreatment.completionTotalSessions > 0) {
                    append(" · ${singleTreatment.completionCompletedSessions}/${singleTreatment.completionTotalSessions} sesiones")
                }
            }
            singleTherapy != null -> {
                val thProgress = TherapyEngine.calculateProgress(
                    singleTherapy,
                    scopedTherapySessions.filter { it.therapyId == singleTherapy.therapyId }
                )
                if (TherapyEngine.parseTherapyStatus(singleTherapy.status) == TherapyStatus.FINISHED || thProgress.hasReached100Percent) {
                    "TERAPIA FINALIZADA AL 100 % · ${thProgress.completedCount}/${thProgress.plannedTotal} sesiones"
                } else ""
            }
            else -> ""
        }

        val title = when {
            isFullHistory && singleTreatment != null -> "Histórico Completo: ${singleTreatment.nombre}"
            isFullHistory && singleTherapy != null -> "Histórico Completo de Terapia: ${singleTherapy.nombre}"
            isFullHistory -> "Reporte Completo – Todo el Historial (${bundle.module.label})"
            isNow -> "Estado Actual (${bundle.module.label})"
            bundle.module == ReportDataModule.THERAPIES -> singleTherapy?.let { "Reporte de Terapia: ${it.nombre}" } ?: "Reporte de Terapias"
            bundle.module == ReportDataModule.APPOINTMENTS -> "Reporte de Citas Médicas"
            bundle.module == ReportDataModule.MEDICATIONS -> "Reporte de Medicamentos"
            bundle.module == ReportDataModule.INVENTORY -> "Reporte de Inventario y Compras"
            bundle.module == ReportDataModule.ACTIVITIES -> "Reporte de Actividades y Auditoría"
            bundle.module == ReportDataModule.GENERAL -> "Reporte Integral de Salud"
            else -> singleTreatment?.let { "Seguimiento: ${it.nombre}" } ?: "Reporte de Tratamientos y Medicamentos"
        }

        val scopeLabel = buildString {
            append(bundle.scopeType.label)
            if (singleTreatment != null) append(" · Tratamiento: ${singleTreatment.nombre} (${singleTreatment.estado})")
            if (singleTherapy != null) append(" · Terapia: ${singleTherapy.nombre} (${TherapyEngine.parseTherapyStatus(singleTherapy.status).label})")
            if (selectedPatient != null) append(" · Paciente: ${selectedPatient.nombre}")
            if (bundle.therapistFilter.isNotBlank()) append(" · Terapeuta: ${bundle.therapistFilter}")
            if (bundle.therapyTypeFilter.isNotBlank()) append(" · Tipo: ${bundle.therapyTypeFilter}")
            if (selectedMember != null) append(" · Integrante: ${selectedMember.name}")
            if (bundle.familyName.isNotBlank()) append(" · Familia: ${bundle.familyName}")
        }

        val filterLabel = "Estado: " + when (bundle.statusFilter) {
            "tomado" -> "Tomadas / Realizadas"
            "olvidado" -> "Omitidas / No realizadas"
            "olvidado_auto" -> "Omitidas (automático 24 h)"
            "olvidado_manual" -> "Omitidas (manual)"
            "pendiente" -> "Pendientes"
            "fuera_horario" -> "Fuera de horario"
            else -> "Todos"
        }

        val isEmpty = sortedWrappers.isEmpty() && reversionsAndMods.isEmpty() && medicationSummaries.isEmpty() && therapySummaries.isEmpty()

        return GeneratedReportResult(
            title = title,
            module = bundle.module,
            range = effectiveRange,
            cumplimientoGeneral = cumplimiento,
            totalDosis = totalEvaluated,
            dosisTomadas = completedTotal,
            dosisOmitidas = missedTotal,
            dosisPendientes = pendingTotal,
            dosisFueraDeHorario = outOfScheduleCount,
            dosisOmitidasAuto = missedAutoTotal,
            dosisOmitidasManual = missedManualTotal,
            medicamentoMasOlvidado = medMasOlvidado,
            diaMasIncumplimiento = diaPeor,
            horarioMasAfectado = horarioCritico,
            tendencia = tendencia,
            recomendacion = recomendacion,
            scope = scopeLabel,
            filters = filterLabel,
            completionSummary = completionSummary,
            generatedBy = bundle.currentUserName,
            generatedAt = bundle.generatedAtDisplay,
            isEmptyData = isEmpty,
            dailyBreakdown = dailyBreakdown,
            rows = sortedWrappers.map { it.row },
            isFullHistory = isFullHistory,
            reportSubtitle = if (isFullHistory) "REPORTE COMPLETO – TODO EL HISTORIAL" else if (isNow) "ESTADO ACTUAL DEL SISTEMA" else "",
            patientSummaryName = patientSummary,
            treatmentSummaryName = treatmentSummary,
            treatmentStartDate = if (startDisplayIso.isNotBlank()) DateTimeUtils.formatDateDisplay(startDisplayIso) else "",
            treatmentEndDateOrStatus = endOrStatusStr,
            totalDurationLabel = durationLabel,
            reversionsCount = reversionsCount,
            modificationsCount = modificationsCount,
            reversionsAndModifications = reversionsAndMods,
            medicationSummaries = medicationSummaries,
            therapySummaries = therapySummaries,
            treatmentSummaries = treatmentSummaries,
            gapPeriods = gapPeriods,
            executiveConclusions = conclusions,
            validationWarnings = validationWarnings
        )
    }

    private fun buildReversionsAndModifications(
        scopedStockMovements: List<StockMovement>,
        scopedAdminLogs: List<AdministrationLog>,
        scopedPlans: List<AdministrationPlan>,
        scopedAuditLogs: List<AuditLog>,
        scopedTherapyReversions: List<TherapySessionReversion>,
        medNames: Map<String, String>,
        therapyNames: Map<String, String>,
        userNames: Map<String, String>,
        zone: ZoneId,
        inRange: (String) -> Boolean,
        includeStockAndPlans: Boolean,
        includeTherapyReversions: Boolean,
        includeAudit: Boolean
    ): List<ReportReversionEvent> {
        val events = mutableListOf<ReportReversionEvent>()

        if (includeStockAndPlans) {
            scopedStockMovements
                .filter { it.accion.equals("reversion", true) && inRange(it.fecha) }
                .forEach { mv ->
                    events += ReportReversionEvent(
                        date = DateTimeUtils.formatDateDisplay(mv.fecha),
                        time = mv.hora,
                        isoDate = mv.fecha,
                        eventType = "Reversión",
                        entityName = mv.medicationName.ifBlank { medNames[mv.medicationId] ?: "Medicamento" },
                        previousState = mv.estadoAnterior.ifBlank { "-" },
                        newState = mv.estadoNuevo.ifBlank { "pendiente" },
                        responsible = UserDisplayNameResolver.resolveDisplayName(
                            candidateName = mv.usuarioResponsable,
                            knownUid = mv.userId,
                            resolvedProfiles = userNames
                        ),
                        reasonOrDetail = "Reversión registrada sobre movimiento de toma (${mv.logId.take(8)})",
                        source = "stock_movements"
                    )
                }

            scopedAdminLogs
                .filter { !it.correctsLogId.isNullOrBlank() }
                .forEach { al ->
                    val isoStr = if (al.scheduledDate.isNotBlank()) {
                        al.scheduledDate
                    } else {
                        millisToIsoDate(al.administeredAt.takeIf { it > 0L } ?: al.createdAt, zone)
                    }
                    if (inRange(isoStr)) {
                        events += ReportReversionEvent(
                            date = DateTimeUtils.formatDateDisplay(isoStr),
                            time = millisToTime(al.createdAt, zone),
                            isoDate = isoStr,
                            eventType = "Corrección",
                            entityName = medNames[al.medicationId] ?: "Medicamento",
                            previousState = "Log original ${al.correctsLogId?.take(8)}",
                            newState = al.status.name,
                            responsible = userNames[al.recordedByUid] ?: userNames[al.userId] ?: "Sin registrar",
                            reasonOrDetail = al.deviationReason.ifBlank { al.notes.ifBlank { "Corrección de administración" } },
                            source = "administration_logs"
                        )
                    }
                }

            scopedPlans
                .filter { it.version > 1 || it.changeReason.isNotBlank() || !it.effectiveUntilDate.isNullOrBlank() }
                .forEach { plan ->
                    val isoStr = plan.effectiveFromDate.ifBlank { millisToIsoDate(plan.createdAt, zone) }
                    if (inRange(isoStr)) {
                        val unitText = if (plan.unit == DoseUnit.OTHER && plan.customUnit.isNotBlank()) plan.customUnit else plan.unit.label.lowercase()
                        val qtyText = plan.defaultQuantity?.let { "${MedicationDetailFormatter.formatNumber(it)} $unitText" } ?: "Según fases/calendario"
                        val modalityText = when (plan.modality) {
                            DosingModality.FIXED -> "Dosis fija"
                            DosingModality.PROGRESSIVE -> "Progresiva"
                            DosingModality.INTERMITTENT -> "Intermitente"
                            DosingModality.CUSTOM_CALENDAR -> "Calendario personalizado"
                            DosingModality.PRN -> "PRN"
                            DosingModality.PHASED -> "Por fases"
                        }
                        events += ReportReversionEvent(
                            date = DateTimeUtils.formatDateDisplay(isoStr),
                            time = millisToTime(plan.createdAt, zone),
                            isoDate = isoStr,
                            eventType = "Cambio de programación",
                            entityName = medNames[plan.medicationId] ?: "Plan v${plan.version}",
                            previousState = if (plan.version > 1) "Versión v${plan.version - 1}" else "Versión inicial",
                            newState = "v${plan.version} · $modalityText ($qtyText)",
                            responsible = userNames[plan.createdByUid] ?: userNames[plan.userId] ?: "Sin registrar",
                            reasonOrDetail = plan.changeReason.ifBlank {
                                if (!plan.effectiveUntilDate.isNullOrBlank()) "Vigente hasta ${DateTimeUtils.formatDateDisplay(plan.effectiveUntilDate)}" else "Actualización de plan"
                            },
                            source = "administration_plans"
                        )
                    }
                }
        }

        if (includeTherapyReversions) {
            scopedTherapyReversions
                .filter { r -> inRange(r.revertedDate) }
                .forEach { r ->
                    events += ReportReversionEvent(
                        date = DateTimeUtils.formatDateDisplay(r.revertedDate),
                        time = r.revertedTime,
                        isoDate = r.revertedDate,
                        eventType = "Reversión de sesión",
                        entityName = "${therapyNames[r.therapyId]?.ifBlank { "Terapia" } ?: "Terapia"} · Sesión #${r.sessionNumber}",
                        previousState = r.previousStatus,
                        newState = r.newStatus,
                        responsible = UserDisplayNameResolver.resolveDisplayName(
                            candidateName = r.revertedByName,
                            knownUid = r.revertedByUid,
                            resolvedProfiles = userNames
                        ),
                        reasonOrDetail = r.reason.ifBlank { "Reversión de estado de sesión" },
                        source = "therapy_session_reversions"
                    )
                }
        }

        if (includeAudit) {
            scopedAuditLogs.forEach { al ->
                val actionLower = al.action.lowercase()
                val isRev = actionLower.contains("revert") || actionLower.contains("undo")
                val isMod = actionLower.contains("update") || actionLower.contains("edit") ||
                    actionLower.contains("plan") || actionLower.contains("suspend") ||
                    actionLower.contains("finalize") || actionLower.contains("reopen") ||
                    actionLower.contains("restore") || actionLower.contains("reschedule")
                if (isRev || isMod) {
                    val iso = millisToIsoDate(al.timestamp, zone)
                    if (inRange(iso)) {
                        events += ReportReversionEvent(
                            date = DateTimeUtils.formatDateDisplay(iso),
                            time = millisToTime(al.timestamp, zone),
                            isoDate = iso,
                            eventType = if (isRev) "Reversión" else "Modificación",
                            entityName = al.entityName.ifBlank { al.entityType },
                            previousState = al.beforeState.ifBlank { "-" },
                            newState = al.afterState.ifBlank { actionLabelForAudit(al.action) },
                            responsible = UserDisplayNameResolver.resolveDisplayName(
                                candidateName = al.userName,
                                knownUid = al.userId,
                                resolvedProfiles = userNames
                            ),
                            reasonOrDetail = listOf(al.reason, al.details).filter { it.isNotBlank() }.joinToString(" · "),
                            source = "audit_logs"
                        )
                    }
                }
            }
        }

        return events
            .distinctBy { "${it.isoDate}|${it.time}|${it.eventType}|${it.entityName}|${it.newState}|${it.source}" }
            .sortedWith(compareBy({ it.isoDate }, { normalizeTimeForSort(it.time) }))
    }

    private fun buildMedicationSummaries(
        scopedTrMeds: List<TreatmentMedication>,
        scopedStandaloneMeds: List<Medication>,
        treatmentById: Map<String, Treatment>,
        schedulesByMedication: Map<String, List<MedicationSchedule>>,
        plans: List<AdministrationPlan>,
        medLogs: List<MedicationLog>,
        adminLogs: List<AdministrationLog>,
        reversions: List<ReportReversionEvent>
    ): List<ReportMedicationSummary> {
        val summaries = mutableListOf<ReportMedicationSummary>()
        val plansByMed = plans.groupBy { it.medicationId }
        val logsByMed = medLogs.groupBy { it.medicationId }
        val adminLogsByMed = adminLogs.groupBy { it.medicationId }

        fun assembleForMed(
            medId: String,
            name: String,
            tipo: String,
            sourceLabel: String,
            trStart: String,
            trEndOrStatus: String,
            rawFreq: String,
            cantidadPorToma: Double?,
            stockActual: Double,
            stockMinimo: Double,
            invUnit: String,
            dispUnit: String,
            archived: Boolean
        ): ReportMedicationSummary {
            val mLogs = logsByMed[medId].orEmpty()
            val aLogs = adminLogsByMed[medId].orEmpty()
            val scheds = schedulesByMedication[medId].orEmpty().filter { !it.archived && !it.archivedByMedication && it.deletedAt == null }
            val mPlans = plansByMed[medId].orEmpty()

            val earliestLogDate = (mLogs.mapNotNull { it.fecha.takeIf { d -> d.isNotBlank() } } +
                aLogs.mapNotNull { it.scheduledDate.takeIf { d -> d.isNotBlank() } }).minOrNull()
            val startDateDisplay = trStart.takeIf { it.isNotBlank() }?.let { DateTimeUtils.formatDateDisplay(it) }
                ?: earliestLogDate?.let { DateTimeUtils.formatDateDisplay(it) }
                ?: "Sin registro inicial"

            val endStatus = when {
                archived -> "Archivado"
                trEndOrStatus.isNotBlank() -> trEndOrStatus
                else -> "Activo"
            }

            val scheduleStr = when {
                scheds.isNotEmpty() -> scheds.sortedBy { it.horaProgramada }.joinToString(", ") { s ->
                    if (s.ventanaFin.isNotBlank() && s.ventanaFin != s.horaProgramada) {
                        "${DateTimeUtils.formatTimeForDisplay(s.horaProgramada)}-${DateTimeUtils.formatTimeForDisplay(s.ventanaFin)}"
                    } else DateTimeUtils.formatTimeForDisplay(s.horaProgramada)
                }
                mPlans.isNotEmpty() -> {
                    val latestPlan = mPlans.maxByOrNull { it.version }!!
                    when {
                        latestPlan.modality == DosingModality.PRN -> "Según necesidad (PRN)"
                        latestPlan.phases.isNotEmpty() -> "${latestPlan.phases.size} fases"
                        latestPlan.customEntries.isNotEmpty() -> "${latestPlan.customEntries.size} fechas personalizadas"
                        else -> latestPlan.schedules.joinToString(", ") { DateTimeUtils.formatTimeForDisplay(it) }
                    }
                }
                else -> "Sin horario fijo"
            }

            val unit = dispUnit.ifBlank { tipo }
            val qtyText = cantidadPorToma?.takeIf { it > 0.0 }
                ?.let { "${MedicationDetailFormatter.formatNumber(it)} $unit" }
                ?: scheds.firstOrNull { it.dosis > 0.0 }?.let { "${MedicationDetailFormatter.formatNumber(it.dosis)} $unit" }
                ?: ""

            val doseScheduleSummary = listOf(qtyText, scheduleStr).filter { it.isNotBlank() }.joinToString(" · ")
            val freq = rawFreq.ifBlank {
                if (scheds.any { s -> s.diasSemana.any { it.equals("diario", true) } }) "Diario" else "Según plan"
            }

            val completed = mLogs.count { it.estado.equals("tomado", true) } +
                aLogs.count { it.status == AdministrationStatus.TAKEN_AS_PRESCRIBED || it.status == AdministrationStatus.TAKEN_DIFFERENT_DOSE }
            val missed = mLogs.count { it.estado.equals("olvidado", true) } +
                aLogs.count { it.status == AdministrationStatus.NOT_TAKEN || it.status == AdministrationStatus.CANCELLED }
            val pending = mLogs.count { it.estado.equals("pendiente", true) } +
                aLogs.count { it.status == AdministrationStatus.PENDING }

            val revCount = reversions.count { it.entityName.equals(name, true) && (it.eventType.contains("Reversión", true) || it.eventType.contains("Corrección", true)) }
            val schedChangeCount = mPlans.count { it.version > 1 || it.changeReason.isNotBlank() }

            val stockStr = "${MedicationDetailFormatter.formatNumber(stockActual)} ${invUnit.ifBlank { tipo }} (mín. ${MedicationDetailFormatter.formatNumber(stockMinimo)})"

            return ReportMedicationSummary(
                medicationId = medId,
                medicationName = name,
                medicationTipo = tipo,
                sourceLabel = sourceLabel,
                startDate = startDateDisplay,
                endDateOrStatus = endStatus,
                doseScheduleSummary = doseScheduleSummary,
                frequency = freq,
                totalRecorded = mLogs.size + aLogs.size,
                completedCount = completed,
                missedCount = missed,
                pendingCount = pending,
                reversionsCount = revCount,
                scheduleChangesCount = schedChangeCount,
                currentStockLabel = stockStr
            )
        }

        scopedTrMeds.forEach { m ->
            val tr = treatmentById[m.treatmentId]
            val trEnd = when {
                tr == null -> ""
                tr.completedDate.isNotBlank() -> "Completado (${DateTimeUtils.formatDateDisplay(tr.completedDate)})"
                tr.fechaFin.isNotBlank() -> "Hasta ${DateTimeUtils.formatDateDisplay(tr.fechaFin)} (${tr.estado})"
                else -> tr.estado
            }
            summaries += assembleForMed(
                medId = m.medicationId,
                name = m.nombre.ifBlank { "Medicamento" },
                tipo = m.tipo,
                sourceLabel = tr?.nombre?.ifBlank { "Tratamiento" } ?: "Tratamiento",
                trStart = tr?.fechaInicio.orEmpty(),
                trEndOrStatus = trEnd,
                rawFreq = m.frecuencia,
                cantidadPorToma = m.cantidadPorToma,
                stockActual = m.stockActual,
                stockMinimo = m.stockMinimo,
                invUnit = m.inventoryUnit,
                dispUnit = m.dispenseUnit,
                archived = m.archived
            )
        }

        scopedStandaloneMeds.forEach { m ->
            summaries += assembleForMed(
                medId = m.medicationId,
                name = m.nombre.ifBlank { "Medicamento" },
                tipo = m.tipo,
                sourceLabel = "Medicamento independiente",
                trStart = "",
                trEndOrStatus = if (m.activo) "Activo" else "Archivado",
                rawFreq = "",
                cantidadPorToma = null,
                stockActual = m.stockCantidad,
                stockMinimo = m.stockMinimo,
                invUnit = m.inventoryUnit,
                dispUnit = m.dispenseUnit,
                archived = !m.activo
            )
        }

        return summaries.sortedBy { it.medicationName.lowercase(Locale.ROOT) }
    }

    private fun detectGapPeriods(
        startDateIso: String,
        endDateIso: String,
        recordedIsoDates: Set<LocalDate>,
        isLongHistory: Boolean
    ): List<ReportGapPeriod> {
        val start = parseIsoOrNull(startDateIso) ?: return emptyList()
        val end = parseIsoOrNull(endDateIso) ?: return emptyList()
        if (start.isAfter(end)) return emptyList()

        if (recordedIsoDates.isEmpty()) {
            val days = ChronoUnit.DAYS.between(start, end) + 1L
            return listOf(
                ReportGapPeriod(
                    startDate = DateTimeUtils.formatDateDisplay(start.toString()),
                    endDate = DateTimeUtils.formatDateDisplay(end.toString()),
                    missingDays = days,
                    description = "Sin registros durante todo el período ($days días)."
                )
            )
        }

        val sortedDates = recordedIsoDates.filter { !it.isBefore(start) && !it.isAfter(end) }.sorted()
        if (sortedDates.isEmpty()) return emptyList()

        val minGapThreshold = if (isLongHistory) 2L else 1L
        val gaps = mutableListOf<ReportGapPeriod>()

        val firstRecorded = sortedDates.first()
        if (firstRecorded.isAfter(start)) {
            val days = ChronoUnit.DAYS.between(start, firstRecorded)
            if (days >= minGapThreshold) {
                gaps += ReportGapPeriod(
                    startDate = DateTimeUtils.formatDateDisplay(start.toString()),
                    endDate = DateTimeUtils.formatDateDisplay(firstRecorded.minusDays(1).toString()),
                    missingDays = days,
                    description = "Período inicial sin registros ($days días) previo al primer evento."
                )
            }
        }

        for (i in 0 until sortedDates.size - 1) {
            val cur = sortedDates[i]
            val next = sortedDates[i + 1]
            val missingDays = ChronoUnit.DAYS.between(cur, next) - 1L
            if (missingDays >= minGapThreshold) {
                gaps += ReportGapPeriod(
                    startDate = DateTimeUtils.formatDateDisplay(cur.plusDays(1).toString()),
                    endDate = DateTimeUtils.formatDateDisplay(next.minusDays(1).toString()),
                    missingDays = missingDays,
                    description = "Intervalo sin registros durante $missingDays ${if (missingDays == 1L) "día" else "días"}."
                )
            }
        }

        val lastRecorded = sortedDates.last()
        if (lastRecorded.isBefore(end)) {
            val days = ChronoUnit.DAYS.between(lastRecorded, end)
            if (days >= minGapThreshold) {
                gaps += ReportGapPeriod(
                    startDate = DateTimeUtils.formatDateDisplay(lastRecorded.plusDays(1).toString()),
                    endDate = DateTimeUtils.formatDateDisplay(end.toString()),
                    missingDays = days,
                    description = "Período reciente sin registros ($days días) desde el último evento hasta la fecha del reporte."
                )
            }
        }

        return gaps
    }

    private fun buildStatisticalConclusions(
        isFullHistory: Boolean,
        module: ReportDataModule,
        effectiveRange: ReportDateRange,
        durationLabel: String,
        cumplimiento: Int,
        totalEvaluated: Int,
        completedTotal: Int,
        missedTotal: Int,
        pendingTotal: Int,
        outOfScheduleCount: Int,
        sortedWrappers: List<RawRowWrapper>,
        reversionsCount: Int,
        modificationsCount: Int,
        gapPeriods: List<ReportGapPeriod>,
        medicationSummaries: List<ReportMedicationSummary>,
        treatmentSummaries: List<ReportTreatmentSummary> = emptyList()
    ): List<String> {
        val list = mutableListOf<String>()
        if (module in setOf(ReportDataModule.TREATMENTS, ReportDataModule.GENERAL) && treatmentSummaries.isNotEmpty()) {
            val activeCount = treatmentSummaries.count { it.status.equals("Activo", ignoreCase = true) }
            val finishedCount = treatmentSummaries.count {
                it.status.equals("Completado", ignoreCase = true) ||
                    it.status.equals("Finalizado", ignoreCase = true)
            }
            val suspendedCount = treatmentSummaries.count { it.status.equals("Suspendido", ignoreCase = true) }
            val statusParts = buildList {
                add("$activeCount activos")
                add("$finishedCount finalizados/completados")
                if (suspendedCount > 0) add("$suspendedCount suspendidos")
            }
            list += "Tratamientos en el período: ${statusParts.joinToString(", ")}."
        }
        if (totalEvaluated == 0 && reversionsCount == 0 && modificationsCount == 0) {
            list += "No se encontraron registros reales para los filtros y rango seleccionados."
            return list
        }

        if (isFullHistory && effectiveRange.startDate.isNotBlank()) {
            val spanInfo = if (durationLabel.isNotBlank()) " ($durationLabel)" else ""
            list += "Cobertura histórica real del ${DateTimeUtils.formatDateDisplay(effectiveRange.startDate)} al ${DateTimeUtils.formatDateDisplay(effectiveRange.endDate)}$spanInfo."
        }

        if (totalEvaluated > 0) {
            val labelNoun = when (module) {
                ReportDataModule.APPOINTMENTS -> "citas"
                ReportDataModule.THERAPIES -> "sesiones activas"
                ReportDataModule.INVENTORY -> "operaciones"
                else -> "registros"
            }
            list += "Cumplimiento global verificado del $cumplimiento% ($completedTotal completados, $missedTotal omitidos/cancelados, $pendingTotal pendientes sobre $totalEvaluated $labelNoun)."
        }

        if (outOfScheduleCount > 0) {
            list += "Se documentaron $outOfScheduleCount administraciones tomadas fuera del horario originalmente programado."
        }

        // Longitudinal trend across chronological halves
        if (sortedWrappers.size >= 6) {
            val mid = sortedWrappers.size / 2
            val firstHalf = sortedWrappers.subList(0, mid)
            val secondHalf = sortedWrappers.subList(mid, sortedWrappers.size)
            val p1 = if (firstHalf.isNotEmpty()) (firstHalf.count { it.isCompleted } * 100) / firstHalf.size else 0
            val p2 = if (secondHalf.isNotEmpty()) (secondHalf.count { it.isCompleted } * 100) / secondHalf.size else 0
            val diff = p2 - p1
            val trendMsg = when {
                diff >= 5 -> "Tendencia histórica positiva: el cumplimiento subió de $p1% en la primera mitad del historial a $p2% en la segunda (+${diff} pp)."
                diff <= -5 -> "Tendencia histórica descendente: el cumplimiento pasó de $p1% en la primera mitad del historial a $p2% en la segunda (${diff} pp)."
                else -> "Estabilidad longitudinal: cumplimiento consistente entre la primera mitad ($p1%) y la segunda mitad ($p2%) del historial."
            }
            list += trendMsg
        }

        if (reversionsCount > 0 || modificationsCount > 0) {
            list += "Trazabilidad de cambios: $reversionsCount reversiones/correcciones y $modificationsCount modificaciones o actualizaciones de programación registradas."
        }
        if (module in setOf(ReportDataModule.TREATMENTS, ReportDataModule.GENERAL) &&
            (missedTotal > 0 || outOfScheduleCount > 0 || reversionsCount > 0)
        ) {
            list += "Incidencias relevantes: ${
                ReportScheduleEvaluator.formatIncidentsSummary(
                    missedDoses = missedTotal,
                    outOfScheduleDoses = outOfScheduleCount,
                    reversionsCount = reversionsCount,
                    modificationsCount = modificationsCount
                )
            }."
        }

        if (medicationSummaries.size >= 2) {
            val withLogs = medicationSummaries.filter { it.totalRecorded > 0 }
            val worst = withLogs.minByOrNull { (it.completedCount.toDouble() / it.totalRecorded) }
            if (worst != null) {
                val pct = ((worst.completedCount.toDouble() / worst.totalRecorded) * 100).toInt()
                list += "Medicamento con menor adherencia relativa: ${worst.medicationName} ($pct%, ${worst.completedCount}/${worst.totalRecorded})."
            }
        }

        if (gapPeriods.isNotEmpty()) {
            val totalGapDays = gapPeriods.sumOf { it.missingDays }
            list += "Se identificaron ${gapPeriods.size} períodos sin registros reales (${totalGapDays} días calendario sin actividad registrada en el intervalo)."
        }

        return list
    }

    private fun buildTherapySummaries(
        scopedTherapies: List<Therapy>,
        scopedSessions: List<TherapySession>,
        filteredSessions: List<TherapySession>,
        payments: List<TherapyPayment>,
        canViewCostFor: (String) -> Boolean
    ): List<ReportTherapySummary> {
        return scopedTherapies.map { th ->
            val allThSessions = scopedSessions.filter { it.therapyId == th.therapyId }
            val periodSessions = filteredSessions.filter { it.therapyId == th.therapyId }
            val evalSessions = periodSessions.ifEmpty { allThSessions }
            val progress = TherapyEngine.calculateProgress(th, evalSessions)
            val statusEnum = TherapyEngine.parseTherapyStatus(th.status)
            val endStr = when {
                th.actualEndDate.isNotBlank() -> "${DateTimeUtils.formatDateDisplay(th.actualEndDate)} (${statusEnum.label})"
                th.estimatedEndDate.isNotBlank() -> "${DateTimeUtils.formatDateDisplay(th.estimatedEndDate)} (${statusEnum.label})"
                else -> statusEnum.label
            }
            val evolutionList = evalSessions.sortedWith(compareBy({ it.scheduledDate }, { it.startTime }))
                .mapNotNull { s ->
                    val evo = listOfNotNull(
                        s.evolutionObserved.takeIf { it.isNotBlank() },
                        s.objectivesWorked.takeIf { it.isNotBlank() }?.let { "Obj: $it" }
                    ).joinToString("; ")
                    evo.takeIf { it.isNotBlank() }?.let { "S#${s.sessionNumber} (${DateTimeUtils.formatDateDisplay(s.scheduledDate)}): $it" }
                }
            val notesList = evalSessions.sortedWith(compareBy({ it.scheduledDate }, { it.startTime }))
                .mapNotNull { s ->
                    val note = listOfNotNull(
                        s.therapistObservations.takeIf { it.isNotBlank() },
                        s.recommendations.takeIf { it.isNotBlank() }?.let { "Rec: $it" },
                        s.incidents.takeIf { it.isNotBlank() }?.let { "Inc: $it" }
                    ).joinToString("; ")
                    note.takeIf { it.isNotBlank() }?.let { "S#${s.sessionNumber}: $it" }
                }
            val costStr = if (canViewCostFor(th.therapyId)) {
                val thPayments = payments.filter { it.therapyId == th.therapyId }
                val fin = TherapyEngine.calculateFinancials(th, evalSessions, thPayments)
                if (fin.costMode == TherapyCostMode.FREE) "Gratuita"
                else "${fin.paymentStatus.label} · Pagado: ${TherapyEngine.formatMoney(fin.currency, fin.totalPaid)} / Pend.: ${TherapyEngine.formatMoney(fin.currency, fin.pendingTotalCost)}"
            } else ""

            ReportTherapySummary(
                therapyId = th.therapyId,
                therapyName = th.nombre,
                therapyType = th.therapyType,
                patientName = th.patientName.ifBlank { "No asignado" },
                therapistName = PatientTherapyConsolidationEngine.allTherapistsDisplay(th),
                centerName = th.centerName,
                statusLabel = statusEnum.label,
                startDate = if (th.startDate.isNotBlank()) DateTimeUtils.formatDateDisplay(th.startDate) else "-",
                endDateOrStatus = endStr,
                objectives = th.objectives.ifBlank { th.description },
                plannedCount = progress.plannedTotal,
                completedCount = progress.completedCount,
                missedCount = progress.notCompletedCount,
                cancelledCount = progress.cancelledCount,
                pendingCount = progress.pendingCount,
                progressPercent = progress.progressPercent,
                progressLabel = progress.progressPercentLabel,
                evolutionSummary = evolutionList.joinToString(" | "),
                therapistNotesSummary = notesList.joinToString(" | "),
                costSummary = costStr,
                scheduleSummary = PatientTherapyConsolidationEngine.formatScheduleSummary(th)
            )
        }
    }

    private fun buildTherapyConclusions(
        scopedTherapies: List<Therapy>,
        filteredSessions: List<TherapySession>,
        cancelledCount: Int,
        payments: List<TherapyPayment>,
        canViewCosts: Boolean,
        allowedCostTherapyIds: Set<String>? = null
    ): List<String> {
        val list = mutableListOf<String>()
        val activeThCount = scopedTherapies.count { TherapyEngine.parseTherapyStatus(it.status) == TherapyStatus.ACTIVE && !it.archived }
        val finishedThCount = scopedTherapies.count { TherapyEngine.parseTherapyStatus(it.status) == TherapyStatus.FINISHED }
        if (scopedTherapies.size > 1) {
            list += "Consolidado de terapias: ${scopedTherapies.size} programas ($activeThCount activa(s), $finishedThCount finalizada(s))."
        }

        val completed = filteredSessions.count { TherapyEngine.parseSessionStatus(it.status) == TherapySessionStatus.COMPLETED }
        val missed = filteredSessions.count { TherapyEngine.parseSessionStatus(it.status) == TherapySessionStatus.NOT_COMPLETED }
        val pending = filteredSessions.count {
            val st = TherapyEngine.parseSessionStatus(it.status)
            st == TherapySessionStatus.PENDING || st == TherapySessionStatus.RESCHEDULED
        }
        val activeSessions = filteredSessions.size - cancelledCount
        list += "Sesiones en el período: $completed realizadas, $missed no realizadas, $pending pendientes, $cancelledCount canceladas (total programado activo: $activeSessions)."

        val conflicts = PatientTherapyConsolidationEngine.detectSessionConflicts(
            sessions = filteredSessions,
            therapiesById = scopedTherapies.associateBy { it.therapyId }
        )
        if (conflicts.isNotEmpty()) {
            list += "Alertas de superposición horaria: ${conflicts.size} conflicto(s) detectado(s) entre sesiones del paciente."
        }

        val profs = scopedTherapies
            .mapNotNull { th ->
                val profLbl = PatientTherapyConsolidationEngine.allTherapistsDisplay(th)
                listOf(profLbl, th.centerName).filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotBlank() }
            }
            .distinct()
        if (profs.isNotEmpty()) {
            list += "Profesionales / centros vinculados: ${profs.joinToString("; ")}."
        }

        val costPermittedTherapies = scopedTherapies.filter { th ->
            TherapyEngine.parseTherapyStatus(th.status) != TherapyStatus.CANCELLED &&
                canViewCosts && (allowedCostTherapyIds == null || th.therapyId in allowedCostTherapyIds)
        }
        if (costPermittedTherapies.isNotEmpty()) {
            val byCur = linkedMapOf<String, Triple<Double, Double, Double>>() // total, paid, unpaidRealized
            costPermittedTherapies.forEach { th ->
                if (TherapyEngine.parseCostMode(th.costMode) == TherapyCostMode.FREE) return@forEach
                val thSessions = filteredSessions.filter { it.therapyId == th.therapyId }
                val thPayments = payments.filter { it.therapyId == th.therapyId }
                val fin = TherapyEngine.calculateFinancials(th, thSessions, thPayments)
                val cur = fin.currency.ifBlank { "RD$" }
                val prev = byCur[cur] ?: Triple(0.0, 0.0, 0.0)
                byCur[cur] = Triple(
                    prev.first + fin.scheduledTotalCost,
                    prev.second + fin.totalPaid,
                    prev.third + fin.realizedUnpaidCost
                )
            }
            if (byCur.isNotEmpty()) {
                byCur.forEach { (cur, triple) ->
                    val (totalCost, totalPaid, unpaidRealized) = triple
                    if (totalCost > 0.0 || totalPaid > 0.0) {
                        val pendingBal = (totalCost - totalPaid).coerceAtLeast(0.0)
                        list += "Resumen financiero ($cur): Inversión total ${TherapyEngine.formatMoney(cur, totalCost)}, pagado ${TherapyEngine.formatMoney(cur, totalPaid)}, saldo pendiente ${TherapyEngine.formatMoney(cur, pendingBal)}."
                        if (unpaidRealized > 0.0) {
                            list += "Atención ($cur): existen sesiones ya realizadas con saldo pendiente de pago (${TherapyEngine.formatMoney(cur, unpaidRealized)})."
                        }
                    }
                }
            } else if (costPermittedTherapies.all { TherapyEngine.parseCostMode(it.costMode) == TherapyCostMode.FREE }) {
                list += "Modalidad económica: Terapia(s) gratuita(s) sin cobros asociados."
            }
        }
        return list
    }

    private fun resolveDoseDetailForMed(
        trMed: TreatmentMedication?,
        standalone: Medication?,
        schedules: List<MedicationSchedule>
    ): String {
        if (trMed != null) {
            val qty = trMed.cantidadPorToma.takeIf { it > 0.0 }
            val unit = trMed.dispenseUnit.ifBlank { trMed.tipo }
            val qtyTxt = qty?.let { "${MedicationDetailFormatter.formatNumber(it)} $unit" }.orEmpty()
            val doseTxt = if (trMed.dosis > 0.0) "Dosis ${MedicationDetailFormatter.formatNumber(trMed.dosis)}" else ""
            return listOf(qtyTxt, doseTxt).filter { it.isNotBlank() }.joinToString(" · ")
        }
        if (standalone != null) {
            val schedQty = schedules.firstOrNull { !it.archived && it.deletedAt == null }?.dosis
            val unit = standalone.dispenseUnit.ifBlank { standalone.tipo }
            return schedQty?.takeIf { it > 0.0 }
                ?.let { "${MedicationDetailFormatter.formatNumber(it)} $unit" }
                .orEmpty()
        }
        return ""
    }

    private fun actionLabelForAudit(action: String): String = when (action.lowercase()) {
        "revert", "revert_medication_log" -> "Administración revertida"
        "update_stock" -> "Actualización de inventario"
        "create_plan_version" -> "Cambio de programación"
        "update_treatment" -> "Tratamiento modificado"
        "suspend_treatment" -> "Tratamiento suspendido"
        "finalize_treatment" -> "Tratamiento finalizado"
        "reopen_treatment" -> "Tratamiento reabierto"
        "generate_report" -> "Generación de reporte"
        "export_report" -> "Exportación de reporte"
        else -> action.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }
    }

    private fun treatmentOverlapsRange(tr: Treatment, range: ReportDateRange): Boolean {
        if (range.startDate.isBlank() || range.endDate.isBlank()) return true
        val startLocal = TreatmentReportSummaryHelper.parseDatabaseDateOrNull(tr.fechaInicio) ?: return true
        val rangeStart = parseIsoOrNull(range.startDate)
        val rangeEnd = parseIsoOrNull(range.endDate)
        if (rangeEnd != null && startLocal.isAfter(rangeEnd)) return false
        val normStatus = TreatmentReportSummaryHelper.normalizeStatusLabel(tr)
        if (normStatus == "Completado" || normStatus == "Cancelado") {
            val endLocal = TreatmentReportSummaryHelper.parseDatabaseDateOrNull(tr.completedDate)
                ?: TreatmentReportSummaryHelper.parseDatabaseDateOrNull(tr.finalizedAt)
                ?: TreatmentReportSummaryHelper.parseDatabaseDateOrNull(tr.fechaFin)
            if (rangeStart != null && endLocal != null && endLocal.isBefore(rangeStart)) return false
        }
        return true
    }

    private fun normalizeTimeForSort(raw: String): String {
        val parts = raw.trim().split(":")
        val h = parts.getOrNull(0)?.filter { it.isDigit() }?.toIntOrNull()?.coerceIn(0, 23) ?: 0
        val m = parts.getOrNull(1)?.filter { it.isDigit() }?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    private fun parseIsoOrNull(raw: String?): LocalDate? = try {
        if (raw.isNullOrBlank()) null else LocalDate.parse(raw.trim(), isoDateFormatter)
    } catch (_: Exception) {
        null
    }

    private fun millisToLocalDate(millis: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(millis.coerceAtLeast(0L)).atZone(zone).toLocalDate()

    private fun millisToIsoDate(millis: Long, zone: ZoneId): String =
        millisToLocalDate(millis, zone).toString()

    private fun millisToTime(millis: Long, zone: ZoneId): String =
        Instant.ofEpochMilli(millis.coerceAtLeast(0L)).atZone(zone).toLocalTime().format(hhmmFormatter)

    private data class RawRowWrapper(
        val isoDate: String,
        val sortTime: String,
        val isCompleted: Boolean,
        val isMissed: Boolean,
        val isPending: Boolean,
        val row: ReportExportRow
    )
}
